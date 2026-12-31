#!/usr/bin/env python3
"""REVIEW-PACKET: integrator-emitted, machine-readable review evidence.

R4 RSI (swarm-r4/REVIEW.md): the independent reviewer hand-derived ~10
checks (diff shape, per-lane patch coverage, @Test delta, BYO/payload
grep, suite split, QA-validator result, Drive verify, ...). This tool
moves that derivation to integration time:

  review_packet.py generate --repo . --base <sha> --head <sha> \
      [--qa-head <sha>] --lanes-dir ~/workspace/swarm-r7 \
      [--lanes-dir ~/workspace/swarm-b] \
      --expect-lane lane01-q5 --expect-lane lane02-android ... \
      [--separate-lane lane09-harness=path/to.patch] \
      [--loose-file lane04-save-fuzz=engine-core/src/test/.../XTest.kt] \
      [--qa-json docs/qa/runs/<file>.json] \
      [--suite-log core=build/test.log --suite-log tools=build/tools-test.log] \
      [--drive-log drive-verify-log.json] --round swarm-r7 \
      --out REVIEW-PACKET.json

  review_packet.py validate REVIEW-PACKET.json [--repo .] \
      [--lanes-dir ...] [--qa-json ...] [--drive-log ...] [--strict]

  review_packet.py prep --repo . --base <sha> \
      --lanes-dir ~/workspace/swarm-r7 [--lanes-dir ...] [--out prep.json]

  review_packet.py counts --repo . --base <sha> --head <sha> [--json]
      Derive the QA numeric fields (production_sources, @Test totals)
      BEFORE filing the QA JSON, instead of hand-counting them.

R8 fix (R7 review MINOR): QA claimed production_sources 59 while the
packet itself computed 60 (base 58 + BoomLumps.kt + SvulBoomProof.kt),
and strict validate passed because qa.claims were copied, never
cross-checked. validate() now cross-checks every QA numeric claim
(production_sources, suite, suite_base, corpus/corpus_gated,
review_packet diff counts/lanes) against the packet's computed
sections -- which verify_against_repo re-derives from git, so the
check is transitive to the repo. A missing/null numeric claim is
unverified: warning, error under --strict. The anchor hash has no
computed counterpart in the packet; only its 64-hex form and
anchor_note discipline are checked, the value stays manual evidence.

R7 fixes (R6 review findings 2/3/5): --lanes-dir is repeatable so lane
coverage spans every lane dir of the round (R6 packet covered lane09
only; Swarm B was invisible and the overlap claims vacuous), and
--expect-lane/--expect-lanes makes a short discovery a validation
error instead of a silent pass (no expectation at all fails --strict).
Separate-track lanes (own repo, e.g. harness) and loose files placed
outside a patch are modeled explicitly. The diff section is labeled
base..head (integration only); with --qa-head the packet also carries
pr_diff base..qa-head, the only count quotable as the PR delta (R6:
46 integration files vs 47 PR files). `prep` greps base tests for
assertions of constants/literals the lane patches change, flagging
untouched test files before the suite gate (R6: 4 first-run failures,
all expectation drift, 0 code defects).

The reviewer runs `validate --repo .` instead of re-deriving: the
validator re-derives every git-backed field from the repo and fails on
any mismatch, so a stale or hand-edited packet cannot silently pass
(even if its internal hash was recomputed). What remains manual is
semantic judgment on lane overlaps (the packet supplies the overlap
matrix; it cannot decide whether both intents survived) plus an
optional suite re-run spot check. Metric: review_plan in the packet
accounts for all 10 R4 baseline hand derivations, automated vs manual;
target >=50% fewer manual derivations, zero missed claims (every
baseline item is either automated-and-reverified or listed manual).

Clean-room, stdlib only, read-only git plumbing. Missing optional
inputs are recorded as "unverified", never invented; --strict turns
unverified claims into validation errors. Exit 0 ok, 1 invalid, 2 usage/IO.
"""
import argparse, hashlib, json, os, pathlib, re, subprocess, sys

SCHEMA_VERSION = 2  # v2: all-lane coverage, pr_diff, expectation_drift
HEX40 = re.compile(r"^[0-9a-f]{40}$")
PAYLOAD_EXTS = [".wad", ".pk3", ".zip", ".ogg", ".mp3", ".wav", ".mid",
                ".mus", ".apk", ".aab", ".bin", ".dat"]
BYO_PATTERNS = ["OpenDocument", "ACTION_OPEN_DOCUMENT", "importWad",
                "loadWad", "ActivityResultContracts",
                "takePersistableUriPermission"]
TEST_RULE = "lines matching ^\\s*@Test\\b in *.kt at the revision"
PROD_RULE = "*.kt under a src/main/ directory at the revision"
# The 10 hand derivations from swarm-r4/REVIEW.md + R7 prep grep
# (swarm-r6/REVIEW.md finding 5).
BASELINE = [
    ("diff-shape", "diff shape base..head AND pr_diff base..qa-head, linear chain"),
    ("lane-coverage", "ALL expected lanes (every lanes-dir, loose files, "
     "separate-track named) present in the integration diff"),
    ("conflict-semantics-a", "overlap conflict A: both lane intents survive (judgment)"),
    ("conflict-semantics-b", "overlap conflict B: both lane intents survive (judgment)"),
    ("payload-byo-hygiene", "no payload binaries; no BYO/import/SAF surface in production"),
    ("suite-and-test-delta", "suite split counts + @Test reconciliation base->head"),
    ("anchor-and-corpus", "anchor unchanged; corpus/demo-sync claims not overstated"),
    ("qa-validator", "QA JSON validator result over the runs dir"),
    ("drive-verify", "Drive verify summary: counts, shared=false, hash match"),
    ("counting-rules-and-check", "production_sources counting rule; git diff --check"),
    ("expectation-drift-prep", "base tests asserting changed constants/literals "
     "flagged pre-integration (prep grep); untouched flagged files dispositioned"),
]
MANUAL = [
    ("conflict-semantics-a", "packet supplies overlap matrix; intent survival is judgment"),
    ("conflict-semantics-b", "packet supplies overlap matrix; intent survival is judgment"),
    ("suite-rerun-spot", "optional: re-run suite once; packet supplies split + log hashes"),
]


def git(repo, *args, check=True):
    r = subprocess.run(["git", "-C", repo, *args], capture_output=True, text=True)
    if check and r.returncode != 0:
        raise ValueError(f"git {' '.join(args)}: {r.stderr.strip()}")
    return r


def resolve(repo, rev):
    sha = git(repo, "rev-parse", "--verify", f"{rev}^{{commit}}").stdout.strip()
    if not HEX40.match(sha):
        raise ValueError(f"{rev!r} did not resolve to a commit")
    return sha


def sha256_bytes(b):
    return hashlib.sha256(b).hexdigest()


def canonical_sha(packet):
    body = {k: v for k, v in packet.items() if k != "packet_sha256"}
    return sha256_bytes(json.dumps(body, sort_keys=True,
                                   separators=(",", ":")).encode())


def diff_files(repo, base, head):
    """[{path,status,insertions,deletions,binary}] via -z name-status+numstat.

    -z keeps paths verbatim (spaces, non-ASCII, rename braces): the old
    text parse turned dir/{old => new}.kt into "new}.kt"-stripped
    fragments, corrupting paths and therefore lane-coverage matching.
    Rename/copy entries carry old+new paths; the entry path is the
    destination, with renamed_from recording the source.
    """
    status, renamed_from = {}, {}
    toks = git(repo, "diff", "--name-status", "-z", "-M",
               f"{base}..{head}").stdout.split("\0")
    i = 0
    while i < len(toks) and toks[i]:
        code = toks[i]; i += 1
        if code[0] in "RC":
            old, new = toks[i], toks[i + 1]; i += 2
            status[new] = code
            renamed_from[new] = old
        else:
            status[toks[i]] = code; i += 1
    files = []
    toks = git(repo, "diff", "--numstat", "-z", "-M",
               f"{base}..{head}").stdout.split("\0")
    i = 0
    while i < len(toks) and toks[i]:
        ins, dele, path = toks[i].split("\t", 2); i += 1
        if not path:  # rename/copy: old and new paths follow as tokens
            path = toks[i + 1]; i += 2
        binary = ins == "-"
        entry = {"path": path, "status": status.get(path, "?"),
                 "insertions": None if binary else int(ins),
                 "deletions": None if binary else int(dele),
                 "binary": binary}
        if path in renamed_from:
            entry["renamed_from"] = renamed_from[path]
        files.append(entry)
    return sorted(files, key=lambda f: f["path"])


def diff_section(repo, base, head, scope):
    files = diff_files(repo, base, head)
    return {"scope": scope, "files_changed": len(files),
            "insertions": sum(f["insertions"] or 0 for f in files),
            "deletions": sum(f["deletions"] or 0 for f in files),
            "files": files}


def tree_files(repo, rev):
    return git(repo, "ls-tree", "-r", "--name-only", rev).stdout.splitlines()


def test_counts(repo, rev):
    """Per-file @Test counts; git grep -c counts matching lines per file."""
    out = git(repo, "grep", "-c", "-E", r"^[[:space:]]*@Test([[:space:](]|$)",
              rev, "--", "*.kt", check=False).stdout
    counts = {}
    for line in out.splitlines():
        # format: <rev>:<path>:<count>
        path, _, n = line.rpartition(":")
        path = path.split(":", 1)[1] if ":" in path else path
        counts[path] = int(n)
    return counts


def production_sources(repo, rev):
    by_module = {}
    for p in tree_files(repo, rev):
        if p.endswith(".kt") and "/src/main/" in f"/{p}":
            mod = p.split("/src/main/")[0]
            by_module[mod] = by_module.get(mod, 0) + 1
    return {"counting_rule": PROD_RULE, "total": sum(by_module.values()),
            "by_module": dict(sorted(by_module.items()))}


def module_of(path):
    return path.split("/src/")[0] if "/src/" in path else path.split("/")[0]


def _patch_path(raw):
    p = raw.split("\t")[0].strip().strip('"')
    if p == "/dev/null":
        return None
    return p[2:] if p[:2] in ("a/", "b/") else p


def parse_patch_files(text):
    """Destination paths of a git or plain unified diff.

    Plain diffs (no `diff --git`, e.g. Swarm B lanes 03/06/07/08) are
    read from ---/+++ pairs; a deletion (+++ /dev/null) yields the ---
    path, which the old +++-only parse silently dropped from coverage.
    """
    files, pending_old = [], None
    for line in text.splitlines():
        if line.startswith("diff --git "):
            m = re.match(r"diff --git a/(.+?) b/(.+)$", line)
            if m:
                files.append(m.group(2).strip())
            pending_old = None
        elif line.startswith("--- "):
            pending_old = _patch_path(line[4:])
        elif line.startswith("+++ "):
            dest = _patch_path(line[4:]) or pending_old
            if dest:
                files.append(dest)
            pending_old = None
    return sorted(set(files))


def discover_lanes(lanes_dirs, explicit, separate=None):
    """All lanes from every lanes-dir (repeatable), plus explicit patches.

    Each lanes-dir may be a round dir (lane*/ *.patch children), a
    single lane dir (lane* with patches directly inside), or a flat
    patch dir (*.patch directly inside, lane = patch stem). Only the
    lane root is scanned -- never work/ clones or class trees.
    Returns [{lane, patch_path, source, track}]; track is
    "integration" or "separate" (own repo/track, coverage-exempt but
    still hashed and listed, so no lane is invisible).
    """
    if isinstance(lanes_dirs, str):
        lanes_dirs = [lanes_dirs]
    lanes = []
    for lanes_dir in lanes_dirs or []:
        source = os.path.basename(os.path.abspath(lanes_dir))
        names = sorted(os.listdir(lanes_dir))
        patches = [f for f in names if f.endswith(".patch")
                   and os.path.isfile(os.path.join(lanes_dir, f))]
        children = [n for n in names if n.startswith("lane")
                    and os.path.isdir(os.path.join(lanes_dir, n))]
        if source.startswith("lane") and patches:
            lanes += [{"lane": source, "patch_path": os.path.join(lanes_dir, f),
                       "source": source, "track": "integration"}
                      for f in patches]
        elif children:
            for name in children:
                d = os.path.join(lanes_dir, name)
                lanes += [{"lane": name, "patch_path": os.path.join(d, f),
                           "source": source, "track": "integration"}
                          for f in sorted(os.listdir(d))
                          if f.endswith(".patch")
                          and os.path.isfile(os.path.join(d, f))]
        else:
            lanes += [{"lane": os.path.splitext(f)[0],
                       "patch_path": os.path.join(lanes_dir, f),
                       "source": source, "track": "integration"}
                      for f in patches]
    for item in explicit or []:
        name, _, path = item.partition("=")
        lanes.append({"lane": name, "patch_path": path,
                      "source": "explicit", "track": "integration"})
    for item in separate or []:
        name, _, path = item.partition("=")
        # A separate-track lane sitting inside a lanes-dir is first
        # discovered as integration; the explicit separate declaration
        # overrides that discovery instead of duplicating the lane.
        lanes = [l for l in lanes if l["lane"] != name]
        lanes.append({"lane": name, "patch_path": path,
                      "source": "explicit", "track": "separate"})
    # Same lane name from two rounds (swarm-b lane09 vs swarm-r6 lane09)
    # must not merge in overlaps/coverage: qualify duplicates by source.
    counts = {}
    for l in lanes:
        counts[l["lane"]] = counts.get(l["lane"], 0) + 1
    for l in lanes:
        if counts[l["lane"]] > 1:
            l["lane"] = f"{l['source']}/{l['lane']}"
    return lanes


def lane_entries(lanes, integration_paths, loose_files=None,
                 dropped_files=None):
    """loose_files: ["lane=dest/path", ...] placed outside any patch
    (R6 B04/B06 loose tests: forgetting one silently lost 15/11 tests
    while the suite still looked green). Unknown lane = hard error."""
    loose, dropped = {}, {}
    for item in loose_files or []:
        name, _, dest = item.partition("=")
        loose.setdefault(name, []).append(dest)
    for item in dropped_files or []:
        # Intentionally not integrated (R6 B07 MediaPlayerDeck, deleted
        # in R5): named here so coverage missing stays a real alarm.
        name, _, dest = item.partition("=")
        dropped.setdefault(name, []).append(dest)
    entries, seen = [], {}
    for spec in lanes:
        name, path = spec["lane"], spec["patch_path"]
        with open(path, "rb") as fh:
            raw = fh.read()
        files = parse_patch_files(raw.decode("utf-8", "replace"))
        separate = spec["track"] == "separate"
        lane_dropped = sorted(dropped.pop(name, []))
        missing = [] if separate else [f for f in files
                                       if f not in integration_paths
                                       and f not in lane_dropped]
        lane_loose = sorted(loose.pop(name, []))
        entries.append({"lane": name, "source": spec["source"],
                        "track": spec["track"],
                        "patch": os.path.basename(path),
                        "patch_sha256": sha256_bytes(raw),
                        "patch_bytes": len(raw), "files": files,
                        "missing_from_integration": missing,
                        "loose_files": lane_loose,
                        "dropped_files": lane_dropped,
                        "missing_loose_files": [f for f in lane_loose
                                                if f not in integration_paths]})
        if not separate:
            for f in files + lane_loose:
                seen.setdefault(f, []).append(name)
    if loose or dropped:
        raise ValueError("--loose-file/--dropped-file for unknown lane(s): "
                         f"{sorted(set(loose) | set(dropped))} "
                         "(name must match a discovered/expected lane)")
    overlaps = [{"path": p, "lanes": sorted(set(ls))}
                for p, ls in sorted(seen.items()) if len(set(ls)) > 1]
    return entries, overlaps


KT_DEF = re.compile(r"^(\s*)(.*?\b)?(const\s+val|val|var)\s+([A-Za-z_]\w*)"
                    r"\s*(?::[^=]+)?=\s*(.+?)\s*$")
PY_DEF = re.compile(r"^([A-Z][A-Z0-9_]{2,})\s*=\s*(.+?)\s*$")
NUMBER = re.compile(r"\b\d+\.\d+\b|\b\d{2,}\b")
KT_FUN = re.compile(r"\bfun\s+(?:[A-Za-z_]\w*\.)?([a-z][A-Za-z0-9_]{5,})\s*\(")


def _is_production(path):
    return (path.endswith(".kt") and "/src/main/" in f"/{path}") or \
           (path.endswith(".py") and "/test" not in path
            and not os.path.basename(path).startswith("test_"))


def _is_test(path):
    return (path.endswith(".kt") and "/src/test/" in f"/{path}") or \
           (os.path.basename(path).startswith("test_")
            and path.endswith(".py")
            and (path.startswith("tools/") or "/tests/" in f"/{path}"))


def changed_constants(lanes):
    """Constants/literals lane patches change in production code.

    A definition counts when its value differs between - and + lines
    (or it is removed outright); a brand-new constant cannot be
    asserted by a base test. Removed numeric literals (>=10 or
    decimal, absent from the file's + lines) are collected too: R6
    drift was mostly computed expectations (mercy/tranche/budget),
    not named-constant references. Advisory, capped, never invented.
    """
    constants, literals, functions = {}, {}, {}
    for spec in lanes:
        if spec["track"] == "separate":
            continue
        with open(spec["patch_path"], encoding="utf-8", errors="replace") as fh:
            text = fh.read()
        # Split into per-file sections by ---/+++ or diff --git headers.
        sections, cur_path, cur = [], None, []
        for line in text.splitlines():
            if line.startswith("diff --git "):
                if cur_path:
                    sections.append((cur_path, cur))
                m = re.match(r"diff --git a/(.+?) b/(.+)$", line)
                cur_path, cur = (m.group(2).strip() if m else None), []
            elif line.startswith("+++ "):
                dest = _patch_path(line[4:])
                if dest and not cur_path:
                    cur_path = dest
            elif cur_path:
                cur.append(line)
        if cur_path:
            sections.append((cur_path, cur))
        for path, lines in sections:
            if not _is_production(path):
                continue
            removed = [l[1:] for l in lines
                       if l.startswith("-") and not l.startswith("---")]
            added = [l[1:] for l in lines
                     if l.startswith("+") and not l.startswith("+++")]
            defs, def_lines = {}, {"-": [], "+": []}
            for sign, group in (("-", removed), ("+", added)):
                for l in group:
                    m = KT_DEF.match(l)
                    if m:
                        indent, prefix, kind, name, val = m.groups()
                        distinctive = "const" in kind or \
                            (name.upper() == name and len(name) >= 3) or \
                            (not prefix and len(indent) <= 4
                             and len(name) >= 5)
                        if not distinctive:
                            continue
                    else:
                        m = PY_DEF.match(l)  # column 0 only, no locals
                        if not m:
                            continue
                        name, val = m.groups()
                    defs.setdefault(name, {})[sign] = val.rstrip(",")
                    def_lines[sign].append(l)
            for name, vals in defs.items():
                if "-" in vals and vals.get("-") != vals.get("+"):
                    e = constants.setdefault(
                        name, {"name": name, "lanes": [], "files": [],
                               "old": vals["-"], "new": vals.get("+")})
                    if spec["lane"] not in e["lanes"]:
                        e["lanes"].append(spec["lane"])
                    if path not in e["files"]:
                        e["files"].append(path)
            for l in removed:
                for name in KT_FUN.findall(l):
                    e = functions.setdefault(
                        name, {"name": name, "lanes": [], "files": []})
                    if spec["lane"] not in e["lanes"]:
                        e["lanes"].append(spec["lane"])
                    if path not in e["files"]:
                        e["files"].append(path)
            added_nums = {n for l in def_lines["+"]
                          for n in NUMBER.findall(l)}
            for l in def_lines["-"]:
                for n in NUMBER.findall(l):
                    if n not in added_nums and float(n) >= 100:
                        e = literals.setdefault(
                            n, {"literal": n, "lanes": [], "files": []})
                        if spec["lane"] not in e["lanes"]:
                            e["lanes"].append(spec["lane"])
                        if path not in e["files"]:
                            e["files"].append(path)
    return (sorted(constants.values(), key=lambda e: e["name"]),
            sorted(literals.values(), key=lambda e: float(e["literal"]))[:50],
            sorted(functions.values(), key=lambda e: e["name"]))


def expectation_drift(repo, base, lanes, touched_paths):
    """Grep base tests for changed constants/literals (prep gate).

    Hits in test files a lane already touches are counted separately;
    hits in untouched test files are flagged for disposition before
    the suite gate -- they are the R6 first-run failure class.
    """
    constants, literals, functions = changed_constants(lanes)
    tokens = [c["name"] for c in constants] + [l["literal"] for l in literals] \
        + [f["name"] for f in functions]
    flagged, touched_hits = [], 0
    if tokens:
        pat = "|".join(re.escape(t) for t in tokens)
        out = git(repo, "grep", "-n", "-w", "-E", pat, base, "--",
                  "*.kt", "*.py", check=False).stdout
        for line in out.splitlines():
            m = re.match(r"[^:]+:(.+?):(\d+):(.*)$", line)
            if not m or not _is_test(m.group(1)):
                continue
            path, lineno, text = m.group(1), int(m.group(2)), m.group(3)
            hit_tokens = [t for t in tokens
                          if re.search(rf"\b{re.escape(t)}\b", text)]
            if path in touched_paths:
                touched_hits += len(hit_tokens)
                continue
            for t in hit_tokens:
                flagged.append({"path": path, "line": lineno, "token": t,
                                "text": text.strip()[:160]})
    flagged.sort(key=lambda h: (h["path"], h["line"], h["token"]))
    # Computed-expectation drift (R6 CombatTest fixture) asserts no
    # constant by name: also list untouched tests exercising a changed
    # production class, for integrator disposition. File-level only.
    classes = sorted({os.path.splitext(os.path.basename(f))[0]
                      for c in constants + functions for f in c["files"]}
                     | {os.path.splitext(os.path.basename(f))[0]
                        for s in lanes if s["track"] != "separate"
                        for f in parse_patch_files(
                            pathlib.Path(s["patch_path"]).read_text(
                                encoding="utf-8", errors="replace"))
                        if _is_production(f) and f.endswith(".kt")})
    classes = [c for c in classes if len(c) >= 5]
    exercising = {}
    if classes:
        pat = "|".join(re.escape(c) for c in classes)
        out = git(repo, "grep", "-l", "-w", "-E", pat, base, "--",
                  "*.kt", check=False).stdout
        for line in out.splitlines():
            path = line.split(":", 1)[1] if ":" in line else line
            if _is_test(path) and path not in touched_paths:
                exercising[path] = classes  # refined below per file
        # refine: which classes each file actually mentions
        for path in list(exercising):
            text = git(repo, "show", f"{base}:{path}",
                       check=False).stdout
            exercising[path] = [c for c in classes
                                if re.search(rf"\b{re.escape(c)}\b", text)]
            if not exercising[path]:
                del exercising[path]
    return {"status": "verified" if lanes else "unverified",
            "rule": "distinctive production constants (const val / "
                    "UPPER_SNAKE / class-level) whose value changes in a "
                    "lane patch + numeric literals on those definition "
                    "lines, "
                    "word-grepped in base tests; lane-touched tests "
                    "excluded from flagged",
            "changed_constants": constants, "removed_literals": literals,
            "changed_functions": functions,
            "flagged_tests": flagged[:200],
            "flagged_files": sorted({h["path"] for h in flagged}),
            "touched_test_hits": touched_hits,
            "changed_classes": classes,
            "exercising_untouched_tests": [
                {"path": pth, "classes": exercising[pth]}
                for pth in sorted(exercising)]}


def hygiene(repo, head, files):
    payload_diff = [f["path"] for f in files
                    if os.path.splitext(f["path"])[1].lower() in PAYLOAD_EXTS]
    payload_tree = [p for p in tree_files(repo, head)
                    if os.path.splitext(p)[1].lower() in PAYLOAD_EXTS]
    hits, forbidden = [], []
    pat = "|".join(BYO_PATTERNS)
    out = git(repo, "grep", "-n", "-E", pat, head, "--", "*.kt",
              check=False).stdout
    for line in out.splitlines():
        m = re.match(r"[^:]+:(.+?):(\d+):(.*)$", line)
        if not m:
            continue
        path, lineno, text = m.group(1), int(m.group(2)), m.group(3)
        if "/src/main/" not in f"/{path}":
            continue
        stripped = text.strip()
        kind = "comment" if stripped.startswith(("//", "/*", "*")) else "code"
        hit = {"path": path, "line": lineno, "classification": kind,
               "text": stripped[:160]}
        hits.append(hit)
        if kind == "code":
            forbidden.append(hit)
    return {"payload_extensions": PAYLOAD_EXTS,
            "payload_in_diff": payload_diff, "payload_in_tree_head": payload_tree,
            "byo_patterns": BYO_PATTERNS, "byo_production_hits": hits,
            "byo_forbidden_hits": forbidden}


def parse_suite_log(label, path):
    with open(path, "rb") as fh:
        raw = fh.read()
    text = raw.decode("utf-8", "replace")
    entry = {"label": label, "source_log": os.path.basename(path),
             "log_sha256": sha256_bytes(raw), "passed": None,
             "failed": None, "skipped": None}
    m = {k: re.search(rf"(\d+) tests {k}", text)
         for k in ("successful", "failed", "skipped")}
    if m["successful"]:
        entry.update(passed=int(m["successful"].group(1)),
                     failed=int(m["failed"].group(1)) if m["failed"] else 0,
                     skipped=int(m["skipped"].group(1)) if m["skipped"] else 0)
    else:
        ran = re.search(r"Ran (\d+) tests", text)
        if ran:
            fails = re.search(r"failures=(\d+)", text)
            errs = re.search(r"errors=(\d+)", text)
            entry["failed"] = (int(fails.group(1)) if fails else 0) + \
                              (int(errs.group(1)) if errs else 0)
            entry["passed"] = int(ran.group(1)) - entry["failed"]
            entry["skipped"] = 0
    return entry


def drive_summary(path):
    with open(path, "rb") as fh:
        raw = fh.read()
    data = json.loads(raw)
    files = data.get("files", [])
    return {"status": "verified", "log_sha256": sha256_bytes(raw),
            "top_id": data.get("top_id"), "top_shared": data.get("top_shared"),
            "files": len(files),
            "ok": sum(1 for f in files if f.get("ok")),
            "shared_true": sum(1 for f in files if f.get("shared")),
            "md5_mismatch": sum(1 for f in files
                                if f.get("md5_local") and
                                f.get("md5_local") != f.get("md5_drive")),
            "bytes_total": sum(f.get("bytes", 0) for f in files)}


def qa_section(qa_path, qa_validator):
    with open(qa_path, "rb") as fh:
        raw = fh.read()
    qa = json.loads(raw)
    keep = ("run", "date", "status", "base", "head", "suite", "suite_base",
            "anchor", "anchor_note", "corpus", "corpus_gated",
            "demo_sync_claimed", "flag_tripped", "production_sources",
            "review_packet")
    sec = {"status": "verified", "path": os.path.basename(qa_path),
           "sha256": sha256_bytes(raw),
           "claims": {k: qa.get(k) for k in keep if k in qa},
           "validator": {"status": "unverified", "errors": None, "warnings": None}}
    validator = qa_validator or os.path.join(
        os.path.dirname(os.path.abspath(__file__)), "qa_validate.py")
    if os.path.exists(validator):
        r = subprocess.run([sys.executable, validator, qa_path],
                           capture_output=True, text=True)
        m = re.search(r"(\d+) error\(s\), (\d+) warning\(s\)", r.stdout)
        if m:
            sec["validator"] = {"status": "verified",
                                "errors": int(m.group(1)),
                                "warnings": int(m.group(2))}
    return sec


def generate(args):
    repo = args.repo
    base, head = resolve(repo, args.base), resolve(repo, args.head)
    if git(repo, "merge-base", "--is-ancestor", base, head,
           check=False).returncode != 0:
        raise ValueError("base is not an ancestor of head; refusing packet")
    chain = git(repo, "rev-list", "--reverse", f"{base}..{head}").stdout.split()
    merges = git(repo, "rev-list", "--merges", f"{base}..{head}").stdout.split()
    parents = git(repo, "rev-list", "--parents", "-n", "1", head).stdout.split()[1:]
    files = diff_files(repo, base, head)
    check = git(repo, "diff", "--check", f"{base}..{head}", check=False)
    lane_specs = discover_lanes(args.lanes_dir, args.lane_patch,
                                getattr(args, "separate_lane", None))
    lanes, overlaps = lane_entries(
        lane_specs, {f["path"] for f in files},
        getattr(args, "loose_file", None),
        getattr(args, "dropped_file", None))
    discovered = sorted(l["lane"] for l in lanes)
    expect_names = sorted(getattr(args, "expect_lane", None) or [])
    expect_count = getattr(args, "expect_lanes", None)
    missing_lanes = [n for n in expect_names if n not in discovered]
    unexpected = [n for n in discovered
                  if expect_names and n not in expect_names]
    coverage_complete = bool(lanes) and not missing_lanes and \
        (expect_count is None or expect_count == len(lanes))
    touched = {f for l in lanes if l["track"] != "separate"
               for f in l["files"] + l["loose_files"]}
    drift = expectation_drift(repo, base, lane_specs, touched)
    base_tests, head_tests = test_counts(repo, base), test_counts(repo, head)
    by_file = [{"path": p, "base": base_tests.get(p, 0),
                "head": head_tests.get(p, 0),
                "delta": head_tests.get(p, 0) - base_tests.get(p, 0)}
               for p in sorted(set(base_tests) | set(head_tests))
               if base_tests.get(p, 0) != head_tests.get(p, 0)]
    by_module = {}
    for counts, key in ((base_tests, "base"), (head_tests, "head")):
        for p, n in counts.items():
            by_module.setdefault(module_of(p), {"base": 0, "head": 0})[key] += n
    for v in by_module.values():
        v["delta"] = v["head"] - v["base"]
    splits = [parse_suite_log(*s.split("=", 1)) for s in args.suite_log or []]
    suite_ok = bool(splits) and all(s["passed"] is not None for s in splits)
    qa = qa_section(args.qa_json, args.qa_validator) if args.qa_json else \
        {"status": "unverified", "path": None, "sha256": None, "claims": {},
         "validator": {"status": "unverified", "errors": None, "warnings": None}}
    drive = drive_summary(args.drive_log) if args.drive_log else \
        {"status": "unverified", "files": None, "ok": None,
         "shared_true": None, "md5_mismatch": None}
    qa_head, pr_diff = None, None
    if args.qa_head:
        qh = resolve(repo, args.qa_head)
        follow = diff_section(repo, head, qh, "head..qa_head (QA follow-up)")
        qa_head = {"sha": qh, "files_changed": follow["files_changed"],
                   "insertions": follow["insertions"],
                   "deletions": follow["deletions"],
                   "files": [f["path"] for f in follow["files"]]}
        # The only count quotable as the PR delta (R6 finding 2).
        pr_diff = diff_section(repo, base, qh,
                               "base..qa_head (PR total incl. QA follow-up)")
    automated = [i for i, _ in BASELINE
                 if i not in {m for m, _ in MANUAL}]
    # A baseline item with no evidence source is unverified, not automated:
    # it drops out of `automated` and the reduction honestly shrinks.
    if not lanes or not (expect_names or expect_count is not None):
        # Coverage without a stated expectation cannot prove no lane
        # was missed (the R6 lane09-only packet "verified" fine).
        automated.remove("lane-coverage")
    if drift["status"] != "verified":
        automated.remove("expectation-drift-prep")
    if not suite_ok:
        automated.remove("suite-and-test-delta")
    if qa["status"] != "verified":
        automated.remove("anchor-and-corpus")
    if qa["validator"]["status"] != "verified":
        automated.remove("qa-validator")
    if drive["status"] != "verified":
        automated.remove("drive-verify")
    manual_ids = [m for m, _ in MANUAL]
    manual_count = len(BASELINE) - len(automated)
    packet = {
        "schema_version": SCHEMA_VERSION, "packet": "REVIEW-PACKET",
        "round": args.round, "generated_by": "tools/qa/review_packet.py",
        "base": {"sha": base}, "head": {"sha": head, "parents": parents},
        "qa_head": qa_head,
        "lineage": {"base_ancestor_of_head": True, "chain": chain,
                    "merge_commits": merges, "linear": not merges},
        "diff": {"scope": "base..head (integration only; excludes QA "
                          "follow-up -- quote pr_diff as the PR delta)",
                 "files_changed": len(files),
                 "insertions": sum(f["insertions"] or 0 for f in files),
                 "deletions": sum(f["deletions"] or 0 for f in files),
                 "files": files,
                 "check": {"clean": check.returncode == 0,
                           "findings": check.stdout.splitlines()}},
        "pr_diff": pr_diff,
        "lanes": lanes,
        "lane_coverage": {
            "status": "verified" if lanes else "unverified",
            "lanes": len(lanes),
            "discovered_lanes": discovered,
            "expected_lanes": expect_names or None,
            "expected_count": expect_count,
            "missing_lanes": missing_lanes,
            "unexpected_lanes": unexpected,
            "complete": coverage_complete,
            "integration_lanes": sum(1 for l in lanes
                                     if l["track"] != "separate"),
            "separate_track_lanes": [l["lane"] for l in lanes
                                     if l["track"] == "separate"],
            "patch_files_total": sum(len(l["files"]) for l in lanes
                                     if l["track"] != "separate"),
            "loose_files_total": sum(len(l["loose_files"]) for l in lanes),
            "dropped_files_total": sum(len(l["dropped_files"])
                                       for l in lanes),
            "missing_total": sum(len(l["missing_from_integration"]) +
                                 len(l["missing_loose_files"])
                                 for l in lanes),
            "all_present": bool(lanes) and all(
                not l["missing_from_integration"] and
                not l["missing_loose_files"] for l in lanes)},
        "overlaps": overlaps,
        "expectation_drift": drift,
        "test_annotations": {
            "counting_rule": TEST_RULE,
            "base_total": sum(base_tests.values()),
            "head_total": sum(head_tests.values()),
            "delta": sum(head_tests.values()) - sum(base_tests.values()),
            "by_file": by_file,
            "by_module": dict(sorted(by_module.items()))},
        "suite": {"status": "verified" if suite_ok else "unverified",
                  "splits": splits,
                  "passed": sum(s["passed"] for s in splits) if suite_ok else None,
                  "failed": sum(s["failed"] for s in splits) if suite_ok else None,
                  "skipped": sum(s["skipped"] for s in splits) if suite_ok else None,
                  "total": sum(s["passed"] + s["failed"] + s["skipped"]
                               for s in splits) if suite_ok else None},
        "hygiene": hygiene(repo, head, files),
        "production_sources": {"base": production_sources(repo, base),
                               "head": production_sources(repo, head)},
        "qa": qa, "drive": drive,
        "review_plan": {
            "baseline_hand_derivations": len(BASELINE),
            "baseline_items": [{"id": i, "check": c} for i, c in BASELINE],
            "automated": automated,
            "manual": [{"id": i, "why": w} for i, w in MANUAL] +
                      [{"id": i, "why": "no evidence source supplied; unverified"}
                       for i, _ in BASELINE
                       if i not in automated and i not in manual_ids],
            "manual_count": manual_count,
            "reduction_pct": round(100 * (len(BASELINE) - manual_count)
                                   / len(BASELINE), 1),
            "target_pct": 50,
            "target_met": manual_count * 2 <= len(BASELINE)},
    }
    packet["claims"] = build_claims(packet)
    packet["packet_sha256"] = canonical_sha(packet)
    return packet


def build_claims(p):
    """One claim per baseline item; evidence is a dotted path into packet."""
    ev = {"diff-shape": "diff", "lane-coverage": "lane_coverage",
          "conflict-semantics-a": "overlaps",
          "conflict-semantics-b": "overlaps",
          "payload-byo-hygiene": "hygiene",
          "suite-and-test-delta": "suite",
          "anchor-and-corpus": "qa.claims", "qa-validator": "qa.validator",
          "drive-verify": "drive",
          "counting-rules-and-check": "production_sources",
          "expectation-drift-prep": "expectation_drift"}
    manual = {m["id"] for m in p["review_plan"]["manual"]}
    return [{"id": i, "check": c, "evidence": ev[i],
             "status": "manual" if i in manual else "automated"}
            for i, c in BASELINE]


def dig(packet, dotted):
    cur = packet
    for part in dotted.split("."):
        if not isinstance(cur, dict) or part not in cur:
            return None, False
        cur = cur[part]
    return cur, True


RATIO = re.compile(r"^(\d+)/(\d+)$")
HEX64 = re.compile(r"^[0-9a-f]{64}$")


def _ratio(claim):
    m = RATIO.match(claim) if isinstance(claim, str) else None
    return (int(m.group(1)), int(m.group(2))) if m else None


def qa_numeric_crosscheck(packet, strict=False):
    """Cross-check qa.claims numeric fields vs computed packet sections.

    R7 hole: production_sources claim 59 sat next to computed head
    total 60 and strict validate passed. Every numeric claim the QA
    makes must now agree with the section the packet derived (and
    verify_against_repo re-derives from git). Missing/null claims are
    unverified -- warning, error under --strict -- never silently OK.
    Derive the values pre-filing with the `counts` subcommand.
    """
    errs, warns = [], []

    def missing(field):
        (errs if strict else warns).append(
            f"qa.claims.{field} missing/null: numeric claim unverified "
            "(derive it with `review_packet.py counts`, do not hand-count)")

    qa = packet["qa"]
    if qa.get("status") != "verified":
        return errs, warns
    c = qa.get("claims") or {}
    prod = packet["production_sources"]
    ta = packet["test_annotations"]
    suite = packet["suite"]

    claim = c.get("production_sources")
    if claim is None:
        missing("production_sources")
    elif not isinstance(claim, int) or isinstance(claim, bool):
        errs.append(f"qa.claims.production_sources {claim!r} is not an "
                    f"integer count (computed head total "
                    f"{prod['head']['total']}, rule: {PROD_RULE})")
    elif claim != prod["head"]["total"]:
        errs.append(
            f"qa.claims.production_sources {claim} != computed head "
            f"total {prod['head']['total']} (base "
            f"{prod['base']['total']} -> head {prod['head']['total']}, "
            f"by_module {prod['head']['by_module']}; rule: {PROD_RULE})")

    claim = c.get("suite")
    if claim is None:
        missing("suite")
    else:
        r = _ratio(claim)
        if r is None:
            errs.append(f"qa.claims.suite {claim!r} is not "
                        "'<passed>/<total>'")
        else:
            passed, total = r
            if passed > total:
                errs.append(f"qa.claims.suite {claim}: passed > total")
            if c.get("status") == "pass" and passed != total:
                errs.append(f"qa status pass but suite {claim} is not "
                            "all-green")
            # QA suite is the JVM suite: its total must match the
            # @Test head count or the supplied suite-log total
            # (splits may add python tools tests on top of @Test).
            computed = {ta["head_total"]}
            if suite.get("status") == "verified" and suite.get("total") is not None:
                computed.add(suite["total"])
            if total not in computed:
                errs.append(
                    f"qa.claims.suite total {total} matches neither "
                    f"@Test head_total {ta['head_total']} nor suite-log "
                    f"total {suite.get('total')}")
            elif suite.get("status") == "verified" and \
                    total == suite.get("total") and \
                    passed != suite.get("passed"):
                errs.append(
                    f"qa.claims.suite passed {passed} != suite-log "
                    f"passed {suite.get('passed')} (total {total})")

    claim = c.get("suite_base")
    if claim is None:
        missing("suite_base")
    else:
        r = _ratio(claim)
        if r is None:
            errs.append(f"qa.claims.suite_base {claim!r} is not "
                        "'<passed>/<total>'")
        elif r[0] > r[1]:
            errs.append(f"qa.claims.suite_base {claim}: passed > total")
        elif r[1] != ta["base_total"]:
            errs.append(f"qa.claims.suite_base total {r[1]} != @Test "
                        f"base_total {ta['base_total']}")

    corpus, gated = c.get("corpus"), c.get("corpus_gated")
    if corpus is None and gated is None:
        missing("corpus/corpus_gated")
    elif corpus is None or gated is None:
        missing("corpus" if corpus is None else "corpus_gated")
    else:
        r = _ratio(corpus)
        if r is None:
            errs.append(f"qa.claims.corpus {corpus!r} is not "
                        "'<gated>/<total>'")
        elif not isinstance(gated, int) or isinstance(gated, bool):
            errs.append(f"qa.claims.corpus_gated {gated!r} is not an "
                        "integer")
        elif r[0] != gated or gated > r[1]:
            errs.append(f"qa.claims.corpus {corpus} inconsistent with "
                        f"corpus_gated {gated}")

    anchor = c.get("anchor")
    if anchor is not None and not (isinstance(anchor, str)
                                   and HEX64.match(anchor)):
        errs.append(f"qa.claims.anchor {anchor!r} is not a 64-hex hash "
                    "(value itself has no computed counterpart; manual)")
    note = c.get("anchor_note")
    if note is not None and not (note == "unchanged"
                                 or str(note).startswith("moved-because:")):
        errs.append(f"qa.claims.anchor_note {note!r} must be 'unchanged' "
                    "or 'moved-because: <reason>'")

    # review_packet summary block is optional in older QA: absent/null
    # fields warn only, but every stated value must match computed.
    rp_claim = c.get("review_packet")
    if not isinstance(rp_claim, dict):
        warns.append("qa.claims.review_packet missing: diff-count claims "
                     "unverified (regenerate packet with current tool)")
    else:
        cov = packet["lane_coverage"]
        checks = [
            ("diff_files_integration", packet["diff"]["files_changed"]),
            ("diff_files_pr_total",
             packet["pr_diff"]["files_changed"]
             if packet.get("pr_diff") else None),
            ("schema_version", packet["schema_version"]),
        ]
        for field, computed in checks:
            v = rp_claim.get(field)
            if v is None:
                if computed is not None:
                    warns.append(f"qa.claims.review_packet.{field} "
                                 "missing/null: claim unverified")
            elif computed is None:
                warns.append(
                    f"qa.claims.review_packet.{field} {v} unverified: "
                    "packet has no pr_diff (generate with --qa-head)")
            elif v != computed:
                errs.append(f"qa.claims.review_packet.{field} {v} != "
                            f"computed {computed}")
        for field, computed in (
                ("lanes_expected", cov.get("expected_lanes")),
                ("lanes_discovered", cov.get("discovered_lanes")),
                ("missing_lanes", cov.get("missing_lanes"))):
            v = rp_claim.get(field)
            if v is not None and computed is not None and \
                    sorted(v) != sorted(computed):
                errs.append(f"qa.claims.review_packet.{field} {v} != "
                            f"packet lane_coverage {computed}")
    return errs, warns


def validate(packet, repo=None, lanes_dir=None, lane_patch=None,
             qa_json=None, drive_log=None, suite_logs=None, strict=False,
             separate_lane=None, loose_file=None, dropped_file=None):
    errs, warns = [], []

    def err(m):
        errs.append(m)

    if packet.get("schema_version") != SCHEMA_VERSION:
        err(f"schema_version {packet.get('schema_version')!r} != {SCHEMA_VERSION}")
    if packet.get("packet") != "REVIEW-PACKET":
        err("packet field is not REVIEW-PACKET")
    for k in ("base", "head", "lineage", "diff", "pr_diff", "lanes",
              "lane_coverage", "overlaps", "expectation_drift",
              "test_annotations", "suite", "hygiene",
              "production_sources", "qa", "drive", "claims", "review_plan"):
        if k not in packet:
            err(f"missing required section {k}")
    if errs:
        return errs, warns
    base, head = packet["base"].get("sha", ""), packet["head"].get("sha", "")
    for label, sha in (("base", base), ("head", head)):
        if not HEX40.match(sha or ""):
            err(f"{label} sha {sha!r} is not 40-hex")
    if base == head:
        err("base == head: packet describes no integration")
    if packet.get("packet_sha256") != canonical_sha(packet):
        err("packet_sha256 mismatch: packet edited after generation")
    d = packet["diff"]
    if d["files_changed"] != len(d["files"]):
        err("diff.files_changed != len(diff.files)")
    if d["insertions"] != sum(f["insertions"] or 0 for f in d["files"]):
        err("diff.insertions != sum of per-file insertions")
    if d["deletions"] != sum(f["deletions"] or 0 for f in d["files"]):
        err("diff.deletions != sum of per-file deletions")
    if "base..head" not in d.get("scope", ""):
        err("diff.scope must label the integration-only base..head scope")
    pr = packet["pr_diff"]
    if packet.get("qa_head"):
        if not pr:
            err("qa_head present but pr_diff missing: PR delta unquotable")
        else:
            if pr["files_changed"] != len(pr["files"]):
                err("pr_diff.files_changed != len(pr_diff.files)")
            if pr["insertions"] != sum(f["insertions"] or 0
                                       for f in pr["files"]):
                err("pr_diff.insertions != sum of per-file insertions")
            if pr["deletions"] != sum(f["deletions"] or 0
                                      for f in pr["files"]):
                err("pr_diff.deletions != sum of per-file deletions")
            if packet["qa_head"].get("files_changed") != \
                    len(packet["qa_head"].get("files", [])):
                err("qa_head.files_changed != len(qa_head.files)")
    elif pr:
        err("pr_diff present without qa_head")
    paths = {f["path"] for f in d["files"]}
    for lane in packet["lanes"]:
        if lane.get("track") == "separate":
            if lane["missing_from_integration"]:
                err(f"{lane['lane']}: separate-track lane must not "
                    "report integration misses")
            continue
        missing = [f for f in lane["files"] if f not in paths
                   and f not in lane.get("dropped_files", [])]
        if missing != lane["missing_from_integration"]:
            err(f"{lane['lane']}: missing_from_integration inconsistent")
        missing_loose = [f for f in lane.get("loose_files", [])
                         if f not in paths]
        if missing_loose != lane.get("missing_loose_files"):
            err(f"{lane['lane']}: missing_loose_files inconsistent")
    cov = packet["lane_coverage"]
    if cov["missing_total"] != sum(
            len(l["missing_from_integration"]) +
            len(l.get("missing_loose_files", []))
            for l in packet["lanes"]):
        err("lane_coverage.missing_total inconsistent")
    if cov["status"] == "verified" and cov["missing_total"]:
        err(f"lane coverage: {cov['missing_total']} patch/loose file(s) "
            "absent from integration diff (lane silently dropped?)")
    discovered = sorted(l["lane"] for l in packet["lanes"])
    if cov.get("discovered_lanes") != discovered:
        err("lane_coverage.discovered_lanes inconsistent with lanes")
    if cov.get("missing_lanes"):
        err(f"expected lane(s) not discovered: {cov['missing_lanes']} "
            "(point --lanes-dir at EVERY lane dir of the round)")
    if cov.get("expected_count") is not None and \
            cov["expected_count"] != len(packet["lanes"]):
        err(f"expected {cov['expected_count']} lanes, discovered "
            f"{len(packet['lanes'])}: {discovered}")
    if not cov.get("expected_lanes") and cov.get("expected_count") is None:
        (errs if strict else warns).append(
            "lane expectation unspecified (--expect-lane/--expect-lanes): "
            "coverage cannot prove no lane was missed")
    drift = packet["expectation_drift"]
    if drift.get("flagged_files") != sorted(
            {h["path"] for h in drift.get("flagged_tests", [])}):
        err("expectation_drift.flagged_files inconsistent")
    seen = {}
    for lane in packet["lanes"]:
        if lane.get("track") == "separate":
            continue
        for f in lane["files"] + lane.get("loose_files", []):
            seen.setdefault(f, set()).add(lane["lane"])
    expect_ov = [{"path": p, "lanes": sorted(ls)}
                 for p, ls in sorted(seen.items()) if len(ls) > 1]
    if packet["overlaps"] != expect_ov:
        err("overlaps inconsistent with lane file lists")
    ta = packet["test_annotations"]
    if ta["delta"] != ta["head_total"] - ta["base_total"]:
        err("test_annotations delta arithmetic")
    if sum(f["delta"] for f in ta["by_file"]) != ta["delta"]:
        err("test_annotations by_file deltas do not sum to delta")
    if sum(v["head"] for v in ta["by_module"].values()) != ta["head_total"]:
        err("test_annotations by_module head does not sum to head_total")
    s = packet["suite"]
    if s["status"] == "verified":
        if s["total"] != s["passed"] + s["failed"] + s["skipped"]:
            err("suite total arithmetic")
        if s["passed"] != sum(x["passed"] for x in s["splits"]):
            err("suite passed != sum of splits")
        if s["total"] != ta["head_total"]:
            warns.append(f"suite total {s['total']} != @Test head_total "
                         f"{ta['head_total']} (parameterized/dynamic tests?)")
    h = packet["hygiene"]
    if h["payload_in_diff"] or h["payload_in_tree_head"]:
        err(f"payload binaries present: diff={h['payload_in_diff']} "
            f"tree={h['payload_in_tree_head']}")
    if h["byo_forbidden_hits"]:
        err(f"BYO/import/SAF code hits in production: {h['byo_forbidden_hits']}")
    qa = packet["qa"]
    if qa["status"] == "verified":
        c = qa["claims"]
        if c.get("head") and c["head"] != head:
            err("qa.claims.head != packet head")
        if c.get("base") and c["base"] != base:
            err("qa.claims.base != packet base")
        if c.get("demo_sync_claimed") and not (c.get("corpus_gated") or 0) > 0:
            err("demo_sync_claimed with corpus_gated=0 (never claim demo-sync)")
        if qa["validator"]["status"] == "verified" and qa["validator"]["errors"]:
            err(f"qa validator reported {qa['validator']['errors']} error(s)")
        # R7 MINOR: copied QA claims must agree with computed sections.
        x_errs, x_warns = qa_numeric_crosscheck(packet, strict)
        errs += x_errs
        warns += x_warns
    for key in ("base", "head"):
        sec = packet["production_sources"][key]
        if sec["total"] != sum(sec["by_module"].values()):
            err(f"production_sources.{key} total != sum of by_module")
    if sum(v["base"] for v in ta["by_module"].values()) != ta["base_total"]:
        err("test_annotations by_module base does not sum to base_total")
    dr = packet["drive"]
    if dr["status"] == "verified":
        if dr["ok"] != dr["files"]:
            err(f"drive ok {dr['ok']} != files {dr['files']}")
        if dr["shared_true"] or dr.get("top_shared"):
            err("drive material is shared; expected private")
        if dr["md5_mismatch"]:
            err(f"drive md5 mismatches: {dr['md5_mismatch']}")
    plan = packet["review_plan"]
    accounted = set(plan["automated"]) | {m["id"] for m in plan["manual"]}
    baseline_ids = {i for i, _ in BASELINE}
    if accounted != baseline_ids | {"suite-rerun-spot"}:
        err(f"review_plan does not account for every baseline item: "
            f"missing={sorted(baseline_ids - accounted)}")
    if plan["manual_count"] != len(BASELINE) - len(plan["automated"]):
        err("review_plan manual_count arithmetic")
    expect_pct = round(100 * (len(BASELINE) - plan["manual_count"])
                       / len(BASELINE), 1)
    if plan["reduction_pct"] != expect_pct:
        err("review_plan reduction_pct arithmetic")
    if plan["target_met"] != (plan["manual_count"] * 2 <= len(BASELINE)):
        err("review_plan target_met inconsistent")
    if not plan["target_met"]:
        (errs if strict else warns).append(
            f"reduction {plan['reduction_pct']}% below 50% target")
    for claim in packet["claims"]:
        _, ok = dig(packet, claim["evidence"])
        if not ok:
            err(f"claim {claim['id']}: evidence {claim['evidence']} unresolved")
    unverified = [name for name, sec in
                  (("lane_coverage", cov), ("suite", s), ("qa", qa),
                   ("drive", dr), ("expectation_drift", drift))
                  if sec.get("status") != "verified"]
    if qa["status"] == "verified" and qa["validator"]["status"] != "verified":
        unverified.append("qa.validator")
    for name in unverified:
        (errs if strict else warns).append(f"{name} unverified in packet")
    if repo:
        errs += verify_against_repo(packet, repo, lanes_dir, lane_patch,
                                    qa_json, drive_log, suite_logs,
                                    separate_lane, loose_file, dropped_file)
    return errs, warns


def verify_against_repo(packet, repo, lanes_dir, lane_patch, qa_json,
                        drive_log, suite_logs, separate_lane=None,
                        loose_file=None, dropped_file=None):
    """Re-derive git-backed fields; any mismatch = stale/tampered packet."""
    errs = []
    base, head = packet["base"]["sha"], packet["head"]["sha"]
    try:
        resolve(repo, base); resolve(repo, head)
    except ValueError as e:
        return [str(e)]
    if git(repo, "merge-base", "--is-ancestor", base, head,
           check=False).returncode != 0:
        errs.append("base is not an ancestor of head in repo")
    chain = git(repo, "rev-list", "--reverse", f"{base}..{head}").stdout.split()
    if chain != packet["lineage"]["chain"]:
        errs.append("lineage.chain does not match repo")
    if diff_files(repo, base, head) != packet["diff"]["files"]:
        errs.append("diff.files does not match repo (stale/tampered packet)")
    if packet.get("qa_head") and packet.get("pr_diff"):
        qh = packet["qa_head"]["sha"]
        try:
            resolve(repo, qh)
            if diff_files(repo, base, qh) != packet["pr_diff"]["files"]:
                errs.append("pr_diff.files does not match repo")
            follow = [f["path"] for f in diff_files(repo, head, qh)]
            if follow != packet["qa_head"]["files"]:
                errs.append("qa_head.files does not match repo")
        except ValueError as e:
            errs.append(str(e))
    bt, ht = test_counts(repo, base), test_counts(repo, head)
    ta = packet["test_annotations"]
    if (sum(bt.values()), sum(ht.values())) != (ta["base_total"], ta["head_total"]):
        errs.append("@Test totals do not match repo")
    if hygiene(repo, head, packet["diff"]["files"]) != packet["hygiene"]:
        errs.append("hygiene does not match repo")
    for rev, key in ((base, "base"), (head, "head")):
        if production_sources(repo, rev) != packet["production_sources"][key]:
            errs.append(f"production_sources.{key} does not match repo")
    if lanes_dir or lane_patch or separate_lane:
        specs = discover_lanes(lanes_dir, lane_patch, separate_lane)
        lanes, overlaps = lane_entries(
            specs, {f["path"] for f in packet["diff"]["files"]}, loose_file,
            dropped_file)
        if lanes != packet["lanes"]:
            errs.append("lanes do not match patch files on disk")
        if overlaps != packet["overlaps"]:
            errs.append("overlaps do not match patch files on disk")
        touched = {f for l in lanes if l["track"] != "separate"
                   for f in l["files"] + l["loose_files"]}
        if expectation_drift(repo, base, specs, touched) != \
                packet["expectation_drift"]:
            errs.append("expectation_drift does not match repo/patches")
    if qa_json and packet["qa"]["status"] == "verified":
        with open(qa_json, "rb") as fh:
            if sha256_bytes(fh.read()) != packet["qa"]["sha256"]:
                errs.append("qa json hash does not match packet")
    if drive_log and packet["drive"]["status"] == "verified":
        if drive_summary(drive_log) != packet["drive"]:
            errs.append("drive summary does not match log on disk")
    for item in suite_logs or []:
        label, _, path = item.partition("=")
        match = [x for x in packet["suite"]["splits"] if x["label"] == label]
        if not match or parse_suite_log(label, path) != match[0]:
            errs.append(f"suite split {label} does not match log on disk")
    return errs


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    g = sub.add_parser("generate")
    g.add_argument("--repo", default=".")
    g.add_argument("--base", required=True)
    g.add_argument("--head", required=True)
    g.add_argument("--qa-head")
    g.add_argument("--round", default="unspecified")
    g.add_argument("--lanes-dir", action="append",
                   help="repeatable: EVERY lane dir of the round")
    g.add_argument("--lane-patch", action="append")
    g.add_argument("--separate-lane", action="append",
                   help="name=patch on its own track/repo")
    g.add_argument("--loose-file", action="append",
                   help="lane=dest/path placed outside the lane patch")
    g.add_argument("--dropped-file", action="append",
                   help="lane=path intentionally not integrated")
    g.add_argument("--expect-lane", action="append",
                   help="repeatable: lane that must be discovered")
    g.add_argument("--expect-lanes", type=int)
    g.add_argument("--qa-json")
    g.add_argument("--qa-validator")
    g.add_argument("--suite-log", action="append")
    g.add_argument("--drive-log")
    g.add_argument("--out", required=True)
    v = sub.add_parser("validate")
    v.add_argument("packet")
    v.add_argument("--repo")
    v.add_argument("--lanes-dir", action="append")
    v.add_argument("--lane-patch", action="append")
    v.add_argument("--separate-lane", action="append")
    v.add_argument("--loose-file", action="append")
    v.add_argument("--dropped-file", action="append")
    v.add_argument("--qa-json")
    v.add_argument("--suite-log", action="append")
    v.add_argument("--drive-log")
    v.add_argument("--strict", action="store_true")
    p = sub.add_parser("prep", help="grep base tests asserting constants/"
                       "literals the lane patches change (pre-integration)")
    p.add_argument("--repo", default=".")
    p.add_argument("--base", required=True)
    p.add_argument("--lanes-dir", action="append")
    p.add_argument("--lane-patch", action="append")
    p.add_argument("--separate-lane", action="append")
    p.add_argument("--loose-file", action="append")
    p.add_argument("--dropped-file", action="append")
    p.add_argument("--out")
    p.add_argument("--fail-on-flag", action="store_true")
    n = sub.add_parser("counts", help="derive QA numeric fields "
                       "(production_sources, @Test totals) pre-filing")
    n.add_argument("--repo", default=".")
    n.add_argument("--base", required=True)
    n.add_argument("--head", required=True)
    n.add_argument("--json", action="store_true")
    a = ap.parse_args(argv)
    try:
        if a.cmd == "counts":
            base, head = resolve(a.repo, a.base), resolve(a.repo, a.head)
            prod_b = production_sources(a.repo, base)
            prod_h = production_sources(a.repo, head)
            tests_b = sum(test_counts(a.repo, base).values())
            tests_h = sum(test_counts(a.repo, head).values())
            out = {"base": base, "head": head,
                   "production_sources": prod_h["total"],
                   "production_sources_base": prod_b["total"],
                   "production_sources_by_module_head": prod_h["by_module"],
                   "counting_rule": PROD_RULE,
                   "test_annotations_base_total": tests_b,
                   "test_annotations_head_total": tests_h,
                   "suite_base_total": tests_b,
                   "suite_total_expected": tests_h}
            if a.json:
                print(json.dumps(out, indent=1, sort_keys=True))
            else:
                print(f"counts base {base[:7]} -> head {head[:7]}: "
                      f"production_sources {prod_b['total']} -> "
                      f"{prod_h['total']} (QA field: "
                      f"{prod_h['total']}; by_module head "
                      f"{prod_h['by_module']}; rule: {PROD_RULE}), "
                      f"@Test {tests_b} -> {tests_h} (QA suite_base "
                      f"total {tests_b}, suite total {tests_h})")
            return 0
        if a.cmd == "prep":
            base = resolve(a.repo, a.base)
            specs = discover_lanes(a.lanes_dir, a.lane_patch,
                                   a.separate_lane)
            if not specs:
                raise ValueError("prep: no lanes discovered")
            entries, _ = lane_entries(specs, set(), a.loose_file,
                                      a.dropped_file)
            touched = {f for l in entries if l["track"] != "separate"
                       for f in l["files"] + l["loose_files"]}
            drift = expectation_drift(a.repo, base, specs, touched)
            report = {"prep": "expectation-drift", "base": base,
                      "lanes": [s["lane"] for s in specs], **drift}
            if a.out:
                with open(a.out, "w") as fh:
                    json.dump(report, fh, indent=1, sort_keys=True)
                    fh.write("\n")
            print(f"prep: {len(specs)} lane(s), "
                  f"{len(drift['changed_constants'])} changed constant(s), "
                  f"{len(drift['removed_literals'])} removed literal(s), "
                  f"{len(drift['flagged_tests'])} flagged assertion(s) in "
                  f"{len(drift['flagged_files'])} untouched test file(s), "
                  f"{len(drift['exercising_untouched_tests'])} untouched "
                  f"test(s) exercising changed classes "
                  f"{drift['changed_classes']}")
            for h in drift["flagged_tests"]:
                print(f"  FLAG {h['path']}:{h['line']} [{h['token']}] "
                      f"{h['text']}")
            return 1 if a.fail_on_flag and drift["flagged_tests"] else 0
        if a.cmd == "generate":
            packet = generate(a)
            with open(a.out, "w") as fh:
                json.dump(packet, fh, indent=1, sort_keys=True)
                fh.write("\n")
            plan = packet["review_plan"]
            pr = packet["pr_diff"]
            print(f"REVIEW-PACKET {a.out}: integration diff "
                  f"{packet['diff']['files_changed']} files "
                  f"+{packet['diff']['insertions']}/"
                  f"-{packet['diff']['deletions']}"
                  + (f", PR diff {pr['files_changed']} files "
                     f"+{pr['insertions']}/-{pr['deletions']}"
                     if pr else ", no qa_head (PR diff = integration)")
                  + f", lanes {packet['lane_coverage']['lanes']} "
                  f"missing {packet['lane_coverage']['missing_total']} "
                  f"missing_lanes {packet['lane_coverage']['missing_lanes']}, "
                  f"qa-numeric-crosscheck "
                  f"{len(qa_numeric_crosscheck(packet)[0])} mismatch(es), "
                  f"drift-flagged "
                  f"{len(packet['expectation_drift']['flagged_files'])} "
                  f"test file(s), @Test "
                  f"{packet['test_annotations']['base_total']}->"
                  f"{packet['test_annotations']['head_total']}, manual "
                  f"{plan['manual_count']}/{plan['baseline_hand_derivations']} "
                  f"({plan['reduction_pct']}% fewer, target "
                  f"{'met' if plan['target_met'] else 'NOT met'})")
            return 0
        with open(a.packet) as fh:
            packet = json.load(fh)
        errs, warns = validate(packet, a.repo, a.lanes_dir, a.lane_patch,
                               a.qa_json, a.drive_log, a.suite_log, a.strict,
                               a.separate_lane, a.loose_file, a.dropped_file)
    except (OSError, ValueError, json.JSONDecodeError, KeyError) as e:
        print(f"ERROR: {e}")
        return 2
    for w in warns:
        print(f"WARN {w}")
    for e in errs:
        print(f"ERROR {e}")
    print(f"review_packet validate: {len(errs)} error(s), {len(warns)} "
          f"warning(s) -> {'FAIL' if errs else 'OK'}")
    return 1 if errs else 0


if __name__ == "__main__":
    sys.exit(main())
