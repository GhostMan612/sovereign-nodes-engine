#!/usr/bin/env python3
"""REVIEW-PACKET: integrator-emitted, machine-readable review evidence.

R4 RSI (swarm-r4/REVIEW.md): the independent reviewer hand-derived ~10
checks (diff shape, per-lane patch coverage, @Test delta, BYO/payload
grep, suite split, QA-validator result, Drive verify, ...). This tool
moves that derivation to integration time:

  review_packet.py generate --repo . --base <sha> --head <sha> \
      [--qa-head <sha>] [--lanes-dir ~/workspace/swarm-r5] \
      [--qa-json docs/qa/runs/<file>.json] \
      [--suite-log core=build/test.log --suite-log tools=build/tools-test.log] \
      [--drive-log drive-verify-log.json] --round swarm-r5 \
      --out REVIEW-PACKET.json

  review_packet.py validate REVIEW-PACKET.json [--repo .] \
      [--lanes-dir ...] [--qa-json ...] [--drive-log ...] [--strict]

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
import argparse, hashlib, json, os, re, subprocess, sys

SCHEMA_VERSION = 1
HEX40 = re.compile(r"^[0-9a-f]{40}$")
PAYLOAD_EXTS = [".wad", ".pk3", ".zip", ".ogg", ".mp3", ".wav", ".mid",
                ".mus", ".apk", ".aab", ".bin", ".dat"]
BYO_PATTERNS = ["OpenDocument", "ACTION_OPEN_DOCUMENT", "importWad",
                "loadWad", "ActivityResultContracts",
                "takePersistableUriPermission"]
TEST_RULE = "lines matching ^\\s*@Test\\b in *.kt at the revision"
PROD_RULE = "*.kt under a src/main/ directory at the revision"
# The 10 hand derivations enumerated from swarm-r4/REVIEW.md.
BASELINE = [
    ("diff-shape", "diff file/insertion/deletion shape, QA follow-up, linear chain"),
    ("lane-coverage", "every lane-patch file present in the integration diff"),
    ("conflict-semantics-a", "overlap conflict A: both lane intents survive (judgment)"),
    ("conflict-semantics-b", "overlap conflict B: both lane intents survive (judgment)"),
    ("payload-byo-hygiene", "no payload binaries; no BYO/import/SAF surface in production"),
    ("suite-and-test-delta", "suite split counts + @Test reconciliation base->head"),
    ("anchor-and-corpus", "anchor unchanged; corpus/demo-sync claims not overstated"),
    ("qa-validator", "QA JSON validator result over the runs dir"),
    ("drive-verify", "Drive verify summary: counts, shared=false, hash match"),
    ("counting-rules-and-check", "production_sources counting rule; git diff --check"),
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
    """[{path,status,insertions,deletions,binary}] via name-status + numstat."""
    status = {}
    for line in git(repo, "diff", "--name-status", "-M", f"{base}..{head}").stdout.splitlines():
        parts = line.split("\t")
        status[parts[-1]] = parts[0]
    files = []
    for line in git(repo, "diff", "--numstat", "-M", f"{base}..{head}").stdout.splitlines():
        ins, dele, path = line.split("\t", 2)
        if " => " in path:  # rename: keep destination path
            path = path.split(" => ")[-1].strip("{}")
        binary = ins == "-"
        files.append({"path": path, "status": status.get(path, "?"),
                      "insertions": None if binary else int(ins),
                      "deletions": None if binary else int(dele),
                      "binary": binary})
    return sorted(files, key=lambda f: f["path"])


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


def parse_patch_files(text):
    files = []
    for line in text.splitlines():
        if line.startswith("diff --git "):
            m = re.match(r"diff --git a/(.+?) b/(.+)$", line)
            if m:
                files.append(m.group(2))
        elif line.startswith("+++ b/"):
            p = line[6:].split("\t")[0].strip()
            if p not in files:
                files.append(p)
    return sorted(set(files))


def discover_lanes(lanes_dir, explicit):
    lanes = []
    if lanes_dir:
        for name in sorted(os.listdir(lanes_dir)):
            d = os.path.join(lanes_dir, name)
            if os.path.isdir(d) and name.startswith("lane"):
                for f in sorted(os.listdir(d)):
                    if f.endswith(".patch"):
                        lanes.append((name, os.path.join(d, f)))
    for item in explicit or []:
        name, _, path = item.partition("=")
        lanes.append((name, path))
    return lanes


def lane_entries(lanes, integration_paths):
    entries, seen = [], {}
    for name, path in lanes:
        with open(path, "rb") as fh:
            raw = fh.read()
        files = parse_patch_files(raw.decode("utf-8", "replace"))
        missing = [f for f in files if f not in integration_paths]
        entries.append({"lane": name, "patch": os.path.basename(path),
                        "patch_sha256": sha256_bytes(raw), "patch_bytes": len(raw),
                        "files": files, "missing_from_integration": missing})
        for f in files:
            seen.setdefault(f, []).append(name)
    overlaps = [{"path": p, "lanes": sorted(set(ls))}
                for p, ls in sorted(seen.items()) if len(set(ls)) > 1]
    return entries, overlaps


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
            "demo_sync_claimed", "flag_tripped", "production_sources")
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
    lanes, overlaps = lane_entries(
        discover_lanes(args.lanes_dir, args.lane_patch),
        {f["path"] for f in files})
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
    qa_head = None
    if args.qa_head:
        qh = resolve(repo, args.qa_head)
        qa_head = {"sha": qh,
                   "files": [f["path"] for f in diff_files(repo, head, qh)]}
    automated = [i for i, _ in BASELINE
                 if i not in {m for m, _ in MANUAL}]
    # A baseline item with no evidence source is unverified, not automated:
    # it drops out of `automated` and the reduction honestly shrinks.
    if not lanes:
        automated.remove("lane-coverage")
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
        "diff": {"files_changed": len(files),
                 "insertions": sum(f["insertions"] or 0 for f in files),
                 "deletions": sum(f["deletions"] or 0 for f in files),
                 "files": files,
                 "check": {"clean": check.returncode == 0,
                           "findings": check.stdout.splitlines()}},
        "lanes": lanes,
        "lane_coverage": {
            "status": "verified" if lanes else "unverified",
            "lanes": len(lanes),
            "patch_files_total": sum(len(l["files"]) for l in lanes),
            "missing_total": sum(len(l["missing_from_integration"])
                                 for l in lanes),
            "all_present": bool(lanes) and all(
                not l["missing_from_integration"] for l in lanes)},
        "overlaps": overlaps,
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
          "counting-rules-and-check": "production_sources"}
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


def validate(packet, repo=None, lanes_dir=None, lane_patch=None,
             qa_json=None, drive_log=None, suite_logs=None, strict=False):
    errs, warns = [], []

    def err(m):
        errs.append(m)

    if packet.get("schema_version") != SCHEMA_VERSION:
        err(f"schema_version {packet.get('schema_version')!r} != {SCHEMA_VERSION}")
    if packet.get("packet") != "REVIEW-PACKET":
        err("packet field is not REVIEW-PACKET")
    for k in ("base", "head", "lineage", "diff", "lanes", "lane_coverage",
              "overlaps", "test_annotations", "suite", "hygiene",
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
    paths = {f["path"] for f in d["files"]}
    for lane in packet["lanes"]:
        missing = [f for f in lane["files"] if f not in paths]
        if missing != lane["missing_from_integration"]:
            err(f"{lane['lane']}: missing_from_integration inconsistent")
    cov = packet["lane_coverage"]
    if cov["missing_total"] != sum(len(l["missing_from_integration"])
                                   for l in packet["lanes"]):
        err("lane_coverage.missing_total inconsistent")
    if cov["status"] == "verified" and cov["missing_total"]:
        err(f"lane coverage: {cov['missing_total']} patch file(s) absent "
            "from integration diff (lane silently dropped?)")
    seen = {}
    for lane in packet["lanes"]:
        for f in lane["files"]:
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
                   ("drive", dr)) if sec.get("status") != "verified"]
    if qa["status"] == "verified" and qa["validator"]["status"] != "verified":
        unverified.append("qa.validator")
    for name in unverified:
        (errs if strict else warns).append(f"{name} unverified in packet")
    if repo:
        errs += verify_against_repo(packet, repo, lanes_dir, lane_patch,
                                    qa_json, drive_log, suite_logs)
    return errs, warns


def verify_against_repo(packet, repo, lanes_dir, lane_patch, qa_json,
                        drive_log, suite_logs):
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
    bt, ht = test_counts(repo, base), test_counts(repo, head)
    ta = packet["test_annotations"]
    if (sum(bt.values()), sum(ht.values())) != (ta["base_total"], ta["head_total"]):
        errs.append("@Test totals do not match repo")
    if hygiene(repo, head, packet["diff"]["files"]) != packet["hygiene"]:
        errs.append("hygiene does not match repo")
    for rev, key in ((base, "base"), (head, "head")):
        if production_sources(repo, rev) != packet["production_sources"][key]:
            errs.append(f"production_sources.{key} does not match repo")
    if lanes_dir or lane_patch:
        lanes, overlaps = lane_entries(
            discover_lanes(lanes_dir, lane_patch),
            {f["path"] for f in packet["diff"]["files"]})
        if lanes != packet["lanes"]:
            errs.append("lanes do not match patch files on disk")
        if overlaps != packet["overlaps"]:
            errs.append("overlaps do not match patch files on disk")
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
    g.add_argument("--lanes-dir")
    g.add_argument("--lane-patch", action="append")
    g.add_argument("--qa-json")
    g.add_argument("--qa-validator")
    g.add_argument("--suite-log", action="append")
    g.add_argument("--drive-log")
    g.add_argument("--out", required=True)
    v = sub.add_parser("validate")
    v.add_argument("packet")
    v.add_argument("--repo")
    v.add_argument("--lanes-dir")
    v.add_argument("--lane-patch", action="append")
    v.add_argument("--qa-json")
    v.add_argument("--suite-log", action="append")
    v.add_argument("--drive-log")
    v.add_argument("--strict", action="store_true")
    a = ap.parse_args(argv)
    try:
        if a.cmd == "generate":
            packet = generate(a)
            with open(a.out, "w") as fh:
                json.dump(packet, fh, indent=1, sort_keys=True)
                fh.write("\n")
            plan = packet["review_plan"]
            print(f"REVIEW-PACKET {a.out}: diff {packet['diff']['files_changed']} "
                  f"files +{packet['diff']['insertions']}/"
                  f"-{packet['diff']['deletions']}, lanes "
                  f"{packet['lane_coverage']['lanes']} missing "
                  f"{packet['lane_coverage']['missing_total']}, @Test "
                  f"{packet['test_annotations']['base_total']}->"
                  f"{packet['test_annotations']['head_total']}, manual "
                  f"{plan['manual_count']}/{plan['baseline_hand_derivations']} "
                  f"({plan['reduction_pct']}% fewer, target "
                  f"{'met' if plan['target_met'] else 'NOT met'})")
            return 0
        with open(a.packet) as fh:
            packet = json.load(fh)
        errs, warns = validate(packet, a.repo, a.lanes_dir, a.lane_patch,
                               a.qa_json, a.drive_log, a.suite_log, a.strict)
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
