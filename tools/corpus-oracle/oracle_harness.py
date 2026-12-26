#!/usr/bin/env python3
"""VM-side oracle install/run harness (R4, stdlib only, clean-room).

Black-box only: reference ports are installed from the signed distro
archive at pinned versions and executed as subprocesses; no Doom source
port is read, copied, or built. Demo/WAD payload lives only in a sandbox
outside any git tree and is hash-verified against the manifest before
and after every step. Nothing here can gate an entry or support a sync
claim: the ceiling of this harness is `oracle-pending` via ingest.

Subcommands:
  probe [--binary PORT=PATH]      presence + sha256 + dpkg version pins;
                                  executes nothing
  install-plan                    pinned apt commands (dry-run, default)
  install --execute --confirm     pinned install, fail-closed on any
                                  candidate != pin (never apt-get update)
  extract MANIFEST ENTRY --wad NAME=PATH --sandbox DIR
                                  DEMO lump -> sandbox .lmp, hash-checked,
                                  refused inside a git tree
  run MANIFEST ENTRY --port P --binary PATH --version V
      --wad NAME=PATH [--dep NAME=PATH] --sandbox DIR
      [--runs N] [--execute] [--runs-out RUNS.json]
                                  N>=2 identical-statdump runs or refusal;
                                  dry-run unless --execute
  resolve-dep MANIFEST ENTRY --file PATH --source URL --licence L
      --out MANIFEST2.json [--allow-no-map-lump REASON]
                                  pin an acquired unresolved dependency
                                  (map22fix.wad route a) into a manifest
                                  copy; input never overwritten
  preflight                       R5: read-only install readiness
                                  diagnosis (apt lists/sources/
                                  candidates/root/probe); mutates
                                  nothing; rc=1 unless install-ready
  audit-equivalence MANIFEST ENTRY --iwad PATH --candidate PATH
                                  R5 route b: candidate PWAD map lumps
                                  vs IWAD map section, hash-by-hash;
                                  declaration only, unblocks nothing
  resolve-dep-equivalence MANIFEST ENTRY --iwad PATH --candidate PATH
      --source S --licence L --accept-equivalence WHO --out M2.json
                                  R5: explicit acceptance of a proven
                                  lump-equivalence declaration into a
                                  manifest copy; status never promoted

Exit codes: 0 ok, 1 blocked/refused, 2 usage/IO error.
"""
import argparse, json, os, re, shutil, subprocess, sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import corpus_oracle as co

# Pinned distro packages. Versions are the R3-verified apt candidates
# (2026-12-19, acquisition-plan.json oracle-port-install). They are pins,
# not facts: install refuses if the live candidate differs, so a stale
# pin fails closed instead of silently installing something else.
PINNED_PACKAGES = {
    "crispy":    {"package": "crispy-doom",    "version": "6.0-2build2",
                  "binary": "crispy-doom"},
    "dsda":      {"package": "dsda-doom",      "version": "0.27.5+dfsg-1build2",
                  "binary": "dsda-doom"},
    "chocolate": {"package": "chocolate-doom",
                  "version": "3.0.1+really3.0.0+git1548-1build2",
                  "binary": "chocolate-doom"},
}


def inside_git_tree(path):
    """True if path or any ancestor contains a .git entry."""
    p = os.path.abspath(path)
    while True:
        if os.path.exists(os.path.join(p, ".git")):
            return True
        parent = os.path.dirname(p)
        if parent == p:
            return False
        p = parent


def dpkg_version(package, runner=subprocess.run):
    """Installed package version via dpkg-query, or None. No execution
    of the reference binary itself."""
    try:
        r = runner(["dpkg-query", "-W", "-f=${Version}", package],
                   capture_output=True, text=True, timeout=15)
    except (OSError, subprocess.TimeoutExpired):
        return None
    return r.stdout.strip() if r.returncode == 0 and r.stdout.strip() else None


def probe_port(port, binary=None, runner=subprocess.run):
    pin = PINNED_PACKAGES[port]
    path = binary or shutil.which(pin["binary"])
    rec = {"port": port, "package": pin["package"],
           "pinned_version": pin["version"], "binary": path,
           "present": bool(path and os.path.isfile(path)),
           "binary_sha256": None, "installed_version": None,
           "version_matches_pin": False}
    if rec["present"]:
        rec["binary_sha256"] = co.sha256_file(path)
        rec["installed_version"] = dpkg_version(pin["package"], runner)
        rec["version_matches_pin"] = (
            rec["installed_version"] == pin["version"])
    return rec


def parse_apt_candidate(policy_text, package):
    """Extract Candidate: for one package from `apt-cache policy` text."""
    current = None
    for line in policy_text.splitlines():
        m = re.match(r"^(\S+):$", line)
        if m:
            current = m.group(1)
            continue
        m = re.match(r"^\s+Candidate:\s+(\S+)", line)
        if m and current == package:
            return None if m.group(1) == "(none)" else m.group(1)
    return None


def install_commands(ports):
    pkgs = [f"{PINNED_PACKAGES[p]['package']}={PINNED_PACKAGES[p]['version']}"
            for p in ports]
    return [["apt-get", "install", "-y", "--no-install-recommends"] + pkgs]


def install_ports(ports, execute=False, confirm=False, runner=subprocess.run):
    """Pinned install. Dry-run default. Execute requires confirm=True,
    root, and every live apt candidate exactly equal to its pin;
    apt-get update is deliberately NOT run (archive state is the
    integrator's explicit step, and an empty/stale list must refuse,
    not improvise). Returns (ok, report_dict)."""
    if not ports or any(p not in PINNED_PACKAGES for p in ports):
        return False, {"ports": ports, "commands": [],
                       "executed": False,
                       "refusals": ["no/unknown ports; pinned install "
                                    "refused (never unpinned)"]}
    report = {"ports": ports, "commands": install_commands(ports),
              "executed": False, "refusals": []}
    if not execute:
        report["note"] = "dry-run; pass --execute --confirm to install"
        return True, report
    if not confirm:
        report["refusals"].append("--execute without --confirm refused")
        return False, report
    if os.geteuid() != 0:
        report["refusals"].append("install requires root")
        return False, report
    for p in ports:
        pin = PINNED_PACKAGES[p]
        try:
            r = runner(["apt-cache", "policy", pin["package"]],
                       capture_output=True, text=True, timeout=30)
            cand = parse_apt_candidate(r.stdout, pin["package"])
        except (OSError, subprocess.TimeoutExpired) as exc:
            cand = None
            report["refusals"].append(f"{pin['package']}: apt-cache failed: {exc}")
        if cand != pin["version"]:
            report["refusals"].append(
                f"{pin['package']}: candidate {cand!r} != pin "
                f"{pin['version']!r} (fail closed; refresh pin via "
                "acquisition plan, never install unpinned)")
    if report["refusals"]:
        return False, report
    for cmd in report["commands"]:
        r = runner(cmd, capture_output=True, text=True, timeout=900)
        if r.returncode != 0:
            report["refusals"].append(
                f"{' '.join(cmd)} -> rc {r.returncode}: {r.stderr[-500:]}")
            return False, report
    report["executed"] = True
    report["probe"] = [probe_port(p, runner=runner) for p in ports]
    for rec in report["probe"]:
        if not rec["present"] or not rec["version_matches_pin"]:
            report["refusals"].append(
                f"{rec['port']}: post-install probe mismatch {rec}")
    return not report["refusals"], report


def extract_demo(entry, wad_path, sandbox):
    """Extract the entry's DEMO lump into sandbox. Hash-verified against
    the manifest before anything is written; refused inside a git tree
    (demo payload never enters a repo, even transiently)."""
    if inside_git_tree(sandbox):
        raise ValueError(f"sandbox {sandbox} is inside a git tree; "
                         "demo payload must stay outside any repo")
    d = entry["demo"]
    if d.get("container") != "iwad-lump" or not d.get("lump_name"):
        raise ValueError("extract only supports container=iwad-lump entries")
    dep = entry["dependencies"][0]
    if not os.path.isfile(wad_path):
        raise ValueError(f"IWAD not found: {wad_path}")
    with open(wad_path, "rb") as fh:
        data = fh.read()
    if len(data) != dep["bytes"] or co.sha256_bytes(data) != dep["sha256"]:
        raise ValueError(f"{dep['filename']} bytes/sha256 != manifest "
                         "(wrong IWAD version; fail closed)")
    lumps, errs = co.parse_wad_directory(data)
    if errs:
        raise ValueError(f"WAD directory errors: {errs}")
    hits = [l for l in lumps if l["name"] == d["lump_name"]]
    if len(hits) != 1:
        raise ValueError(f"lump {d['lump_name']} found {len(hits)}x")
    lump = data[hits[0]["offset"]:hits[0]["offset"] + hits[0]["size"]]
    if co.sha256_bytes(lump) != d["sha256"] or len(lump) != d["bytes"]:
        raise ValueError("extracted lump != manifest demo hash/bytes; "
                         "nothing written")
    os.makedirs(sandbox, exist_ok=True)
    out = os.path.join(sandbox, f"{entry['id']}.lmp")
    with open(out, "wb") as fh:
        fh.write(lump)
    return out


def run_entry(manifest, entry_id, port, binary, version, wad_paths,
              dep_paths, sandbox, runs=2, execute=False):
    """Orchestrate >=2 oracle runs for one entry. Returns run records in
    ingest format. Dry-run (default) builds plans and executes nothing.
    Refuses (ValueError): invalid manifest, blocked entry (MAP22 rule),
    unpinned/unknown version, missing statdump, divergent statdumps."""
    errs, _, blocked = co.validate_manifest(manifest)
    if errs:
        raise ValueError(f"manifest invalid: {errs}")
    entry = next((e for e in manifest["entries"] if e["id"] == entry_id), None)
    if entry is None:
        raise ValueError(f"no entry {entry_id!r}")
    if entry_id in blocked:
        raise ValueError(f"{entry_id} is blocked (unresolved dependency / "
                         "malformed terminator); oracle run refused")
    if runs < 2:
        raise ValueError("runs must be >=2 (identical-statdump rule)")
    if port not in PINNED_PACKAGES:
        raise ValueError(f"unknown port {port!r}; no pin exists")
    # R9: version must be the pin, not merely a plausible string. A
    # run recorded against an unpinned build is not oracle evidence
    # for the pinned acquisition plan.
    if version != PINNED_PACKAGES[port]["version"]:
        raise ValueError(f"version {version!r} != pinned "
                         f"{PINNED_PACKAGES[port]['version']!r} for "
                         f"{port} (probe first; refresh pin via "
                         "acquisition plan, never record unpinned)")
    if not binary or not os.path.isfile(binary):
        raise ValueError(f"reference binary not found: {binary}")
    dep_names = {d["filename"] for d in entry["dependencies"]}
    supplied = set(wad_paths) | set(dep_paths)
    if not supplied <= dep_names:
        raise ValueError(f"supplied WAD keys {sorted(supplied - dep_names)} "
                         "are not manifest dependencies (wrong-WAD "
                         "evidence refused)")
    if inside_git_tree(sandbox):
        raise ValueError("sandbox inside a git tree refused")
    iwad = entry["dependencies"][0]["filename"]
    demo_path = extract_demo(entry, wad_paths.get(iwad, ""), sandbox)
    all_deps = {**wad_paths, **dep_paths}
    records = []
    for i in range(runs):
        run_sandbox = os.path.join(sandbox, f"run{i}")
        plan = co.plan_oracle(entry, port, binary, demo_path, all_deps,
                              run_sandbox)
        if plan["blocked"]:
            raise ValueError(f"plan blocked: {plan['blocked']}")
        result = co.run_oracle(plan, execute=execute)
        if not execute:
            records.append({"executed": False, "port": port,
                            "entry_id": entry_id,
                            "demo_sha256": entry["demo"]["sha256"],
                            "dependency_sha256": {
                                d["filename"]: d["sha256"]
                                for d in entry["dependencies"]},
                            "version": version, "argv": plan["argv"],
                            "binary_sha256": plan["binary_sha256"],
                            "note": "dry-run; nothing executed"})
            continue
        if result["returncode"] != 0:
            raise ValueError(f"run {i} returncode {result['returncode']}")
        if not result["statdump"].strip():
            raise ValueError(f"run {i} produced no statdump at "
                             f"{plan['statdump_path']} (argv template "
                             "untested against this binary; refusing "
                             "to record an empty oracle)")
        records.append({"executed": True, "port": port,
                        "entry_id": entry_id,
                        "demo_sha256": entry["demo"]["sha256"],
                        "dependency_sha256": {
                            d["filename"]: d["sha256"]
                            for d in entry["dependencies"]},
                        "version": version,
                        "binary_sha256": plan["binary_sha256"],
                        "argv": plan["argv"], "returncode": 0,
                        "statdump": result["statdump"],
                        "statdump_sha256": result["statdump_sha256"]})
    if execute:
        hashes = {r["statdump_sha256"] for r in records}
        if len(hashes) != 1:
            raise ValueError(f"statdumps diverge across {runs} runs "
                             f"({len(hashes)} hashes); not recorded")
    return records


def resolve_dependency(manifest, entry_id, filename, file_path, source,
                       licence, redistribution="repo-ok",
                       allow_no_map_lump=None):
    """Route-(a) resolution: pin an acquired file as a declared
    dependency and clear its unresolved entry, in a manifest COPY.
    Fail-closed: source+licence required, file outside git trees, PWAD
    magic + parseable directory, expected map lump present (MAP22 for
    map22fix.wad) unless an explicit reason overrides. The copy must
    re-validate clean or nothing is returned. Status is never promoted:
    resolving a dependency unblocks oracle work, it gates nothing."""
    if not str(source or "").strip() or not str(licence or "").strip():
        raise ValueError("source and licence required non-blank (lawful "
                         "acquisition must be recorded, not assumed)")
    source, licence = str(source).strip(), str(licence).strip()
    if redistribution not in co.REDIST:
        raise ValueError(f"bad redistribution {redistribution!r}")
    if inside_git_tree(file_path):
        raise ValueError("dependency payload inside a git tree refused; "
                         "hashes go in git, payload does not")
    if not os.path.isfile(file_path):
        raise ValueError(f"file not found: {file_path}")
    with open(file_path, "rb") as fh:
        data = fh.read()
    if data[:4] != b"PWAD":
        raise ValueError(f"expected PWAD magic, got {data[:4]!r}")
    lumps, errs = co.parse_wad_directory(data)
    if errs:
        raise ValueError(f"WAD directory errors: {errs}")
    names = [l["name"] for l in lumps]
    m = re.match(r"map(\d\d)fix\.wad$", filename.lower())
    expected = f"MAP{m.group(1)}" if m else None
    # R9: duplicate map markers make load order ambiguous; an empty
    # map lump is not a map. Both refuse even with the override,
    # which only excuses absence with a recorded reason.
    if expected and names.count(expected) > 1:
        raise ValueError(f"{filename} has {names.count(expected)}x "
                         f"{expected} lumps; ambiguous, refuse")
    if expected and expected in names:
        # The map data is the 10 lumps after the marker; a marker
        # alone (or with a partial set) is not a loadable map.
        following = names[names.index(expected) + 1:
                          names.index(expected) + 11]
        if following != MAP_LUMPS:
            raise ValueError(f"{filename} {expected} marker not "
                             f"followed by the 10 map lumps "
                             f"(found {following}); incomplete map, "
                             "refuse")
    if expected and expected not in names and not allow_no_map_lump:
        raise ValueError(f"{filename} has no {expected} lump "
                         f"(lumps: {names[:20]}); wrong file or pass "
                         "--allow-no-map-lump with a recorded reason")
    import copy
    new = copy.deepcopy(manifest)
    entry = next((e for e in new["entries"] if e["id"] == entry_id), None)
    if entry is None:
        raise ValueError(f"no entry {entry_id!r}")
    unresolved = entry.get("unresolved_dependencies", [])
    hit = [u for u in unresolved if u.get("filename") == filename]
    if len(hit) != 1:
        raise ValueError(f"{filename} is not an unresolved dependency "
                         f"of {entry_id}")
    dep = {"role": hit[0].get("role", "pwad"), "filename": filename,
           "bytes": len(data), "sha256": co.sha256_bytes(data),
           "redistribution": redistribution, "source": source,
           "licence": licence}
    if expected and expected not in names:
        dep["source"] += f" [no {expected} lump: {allow_no_map_lump}]"
    entry["dependencies"].append(dep)
    entry["unresolved_dependencies"] = [
        u for u in unresolved if u.get("filename") != filename]
    if not entry["unresolved_dependencies"]:
        del entry["unresolved_dependencies"]
    errs, _, _ = co.validate_manifest(new)
    if errs:
        raise ValueError(f"resolved manifest invalid: {errs}")
    return new, dep


# -------------------------------------- R5: install preflight (read-only)
def apt_lists_state(lists_dir="/var/lib/apt/lists"):
    """Count real archive list files (excl. lock/partial/auxfiles).
    Empty lists are the proven R4/R5 install blocker on this VM:
    apt-cache policy then returns no candidate for any package, and
    install refuses candidate None != pin. Diagnosis only."""
    try:
        names = [n for n in os.listdir(lists_dir)
                 if n not in ("lock", "partial", "auxfiles")]
    except OSError:
        names = []
    return {"lists_dir": lists_dir, "list_files": len(names),
            "populated": bool(names)}


def apt_sources_state(sources_dir="/etc/apt/sources.list.d"):
    """Parse deb822 .sources for suites/components (read-only). The
    oracle packages live in Ubuntu universe; preflight proves the
    configured archive could serve them once lists are populated,
    without running apt-get update (integrator's explicit step)."""
    suites, components, files = set(), set(), []
    try:
        names = sorted(os.listdir(sources_dir))
    except OSError:
        names = []
    for n in names:
        if not n.endswith(".sources"):
            continue
        files.append(n)
        try:
            with open(os.path.join(sources_dir, n)) as fh:
                text = fh.read()
        except OSError:
            continue
        # R9: deb822 stanza-aware. A stanza with `Enabled: no` or
        # Types without `deb` (e.g. deb-src only) cannot serve binary
        # packages; counting its universe component would make
        # preflight claim install-readiness apt cannot honour.
        for stanza in re.split(r"\n\s*\n", text):
            fields = {}
            for line in stanza.splitlines():
                if ":" in line and not line[0].isspace():
                    k, v = line.split(":", 1)
                    fields[k.strip()] = v.split()
            if [x.lower() for x in fields.get("Enabled", ["yes"])] == ["no"]:
                continue
            if "deb" not in fields.get("Types", ["deb"]):
                continue
            suites.update(fields.get("Suites", []))
            components.update(fields.get("Components", []))
    return {"files": files, "suites": sorted(suites),
            "components": sorted(components),
            "universe_configured": "universe" in components}


def preflight(ports=("crispy", "dsda"), runner=subprocess.run,
              lists_dir="/var/lib/apt/lists",
              sources_dir="/etc/apt/sources.list.d", euid=None):
    """Read-only install-readiness report. Mutates nothing, executes
    no reference binary, never apt-get update/install. install_ready
    only when: root, lists populated, universe configured, and every
    live candidate exactly equals its pin. Otherwise blockers name
    the precise integrator step; a moved candidate means refresh the
    pin through the acquisition plan, never install unpinned."""
    lists = apt_lists_state(lists_dir)
    sources = apt_sources_state(sources_dir)
    blockers, candidates = [], {}
    # R9: vacuous readiness is a lie: no ports (or unknown ports)
    # can never be install_ready.
    if not ports:
        blockers.append("no ports requested; nothing to be ready for")
    for p in ports:
        if p not in PINNED_PACKAGES:
            blockers.append(f"unknown port {p!r}; no pin exists")
    ports = tuple(p for p in ports if p in PINNED_PACKAGES)
    if (os.geteuid() if euid is None else euid) != 0:
        blockers.append("not root: pinned install requires root")
    if not lists["populated"]:
        blockers.append(
            "apt lists empty (%s has no archive lists): apt-cache "
            "policy yields no candidate; integrator step: apt-get "
            "update (explicit, archive-mutating, never implicit here)"
            % lists_dir)
    if not sources["universe_configured"]:
        blockers.append("universe component not configured in "
                        "apt sources; oracle packages unavailable")
    for p in ports:
        pin = PINNED_PACKAGES[p]
        cand = None
        if lists["populated"]:
            try:
                r = runner(["apt-cache", "policy", pin["package"]],
                           capture_output=True, text=True, timeout=30)
                cand = parse_apt_candidate(r.stdout, pin["package"])
            except (OSError, subprocess.TimeoutExpired):
                cand = None
        candidates[p] = {"package": pin["package"], "candidate": cand,
                         "pin": pin["version"],
                         "matches_pin": cand == pin["version"]}
        if lists["populated"] and cand != pin["version"]:
            blockers.append(
                f"{pin['package']}: candidate {cand!r} != pin "
                f"{pin['version']!r}; refresh pin via acquisition "
                "plan with recorded candidate+date, never unpinned")
    return {"install_ready": not blockers, "blockers": blockers,
            "apt_lists": lists, "apt_sources": sources,
            "candidates": candidates,
            "probe": [probe_port(p, runner=runner) for p in ports],
            "integrator_sequence": [
                "apt-get update  # explicit integrator step only",
                "python3 oracle_harness.py preflight  # must be ready; "
                "else refresh pins in acquisition-plan.json first",
                "python3 oracle_harness.py install --execute --confirm",
                "python3 oracle_harness.py probe  # pin binary sha256s",
                "first oracle run on ONE unblocked entry, >=2 runs, "
                "ingest to oracle-pending (never gated)"],
            "note": "preflight mutates nothing; corpus stays 0/8, "
                    "NO SYNC CLAIM"}


# --------------------------- R5: route-b lump-equivalence (map22fix)
MAP_LUMPS = ["THINGS", "LINEDEFS", "SIDEDEFS", "VERTEXES", "SEGS",
             "SSECTORS", "NODES", "SECTORS", "REJECT", "BLOCKMAP"]


def _lump_hashes(data, lumps):
    return {l["name"]: {"bytes": l["size"],
                         "sha256": co.sha256_bytes(
                             data[l["offset"]:l["offset"] + l["size"]])}
            for l in lumps}


def audit_equivalence(manifest, entry_id, iwad_path, candidate_path,
                      map_name="MAP22"):
    """Route-b proof, declaration only: candidate PWAD's map lump set
    vs the manifest IWAD's map section, hash-by-hash. IWAD bytes must
    match the manifest dependency pin first. Candidate must contain
    ONLY the map marker + the 10 standard map lumps (extra lumps =
    unknown recording environment, refuse). Returns declaration dict;
    unblocks nothing by itself (see resolve_dep_equivalence)."""
    errs, _, _ = co.validate_manifest(manifest)
    if errs:
        raise ValueError(f"manifest invalid: {errs}")
    entry = next((e for e in manifest["entries"] if e["id"] == entry_id),
                 None)
    if entry is None:
        raise ValueError(f"no entry {entry_id!r}")
    for p in (iwad_path, candidate_path):
        if inside_git_tree(p):
            raise ValueError(f"{p} inside a git tree refused; payload "
                             "stays outside repos, hashes only in git")
        if not os.path.isfile(p):
            raise ValueError(f"file not found: {p}")
    with open(iwad_path, "rb") as fh:
        iwad = fh.read()
    dep = entry["dependencies"][0]
    if len(iwad) != dep["bytes"] or co.sha256_bytes(iwad) != dep["sha256"]:
        raise ValueError("IWAD bytes/sha256 != manifest pin; fail closed")
    with open(candidate_path, "rb") as fh:
        cand = fh.read()
    if cand[:4] != b"PWAD":
        raise ValueError(f"candidate expected PWAD magic, got {cand[:4]!r}")
    clumps, cerrs = co.parse_wad_directory(cand)
    ilumps, ierrs = co.parse_wad_directory(iwad)
    if cerrs or ierrs:
        raise ValueError(f"WAD directory errors cand={cerrs} iwad={ierrs}")
    cnames = [l["name"] for l in clumps]
    if cnames != [map_name] + MAP_LUMPS:
        raise ValueError(
            f"candidate lumps {cnames} != exactly [{map_name}] + 10 map "
            "lumps; extra/missing lumps mean unknown environment, refuse")
    idx = [i for i, l in enumerate(ilumps) if l["name"] == map_name]
    if len(idx) != 1:
        raise ValueError(f"IWAD {map_name} marker found {len(idx)}x")
    section = ilumps[idx[0]:idx[0] + 11]
    if [l["name"] for l in section] != [map_name] + MAP_LUMPS:
        raise ValueError(f"IWAD {map_name} section malformed")
    # R9 structural strictness: lump data must not overlap the WAD
    # header, the directory, or other lump data. Aliased/overlapping
    # ranges can make hash equality describe bytes the engine would
    # not load as that lump set. Zero-size markers share an offset
    # legitimately and do not overlap.
    def _structure(data, lumps, label):
        count, dir_off = __import__("struct").unpack_from("<II", data, 4)
        ranges = [(0, 12, "header"),
                  (dir_off, dir_off + count * 16, "directory")]
        for l in lumps:
            if l["size"]:
                ranges.append((l["offset"], l["offset"] + l["size"],
                               l["name"]))
        ranges.sort()
        for (a0, a1, an), (b0, b1, bn) in zip(ranges, ranges[1:]):
            if b0 < a1:
                raise ValueError(f"{label} WAD ranges overlap: {an} "
                                 f"[{a0},{a1}) vs {bn} [{b0},{b1}); "
                                 "crafted container refused")
    _structure(cand, clumps, "candidate")
    _structure(iwad, section, "IWAD map section")
    ch, ih = _lump_hashes(cand, clumps), _lump_hashes(iwad, section)
    rows = [{"lump": n, "bytes": ch[n]["bytes"],
             "sha256": ch[n]["sha256"], "match": ch[n] == ih[n]}
            for n in [map_name] + MAP_LUMPS]
    return {"entry": entry_id, "map": map_name,
            "iwad": {"filename": dep["filename"], "bytes": dep["bytes"],
                     "sha256": dep["sha256"]},
            "candidate": {"bytes": len(cand),
                          "sha256": co.sha256_bytes(cand)},
            "lumps": rows, "lumps_matched": sum(r["match"] for r in rows),
            "lumps_total": len(rows),
            "all_match": all(r["match"] for r in rows),
            "claim": "lump-equivalence only: candidate map lumps are "
                     "byte-identical to the release IWAD map section; "
                     "this does NOT prove candidate container bytes "
                     "equal the footer-declared file, which was never "
                     "published. Acceptance is an explicit integrator/"
                     "Glenn decision (resolve-dep-equivalence).",
            "unblocks": False, "gates": False}


def resolve_dep_equivalence(manifest, entry_id, filename, iwad_path,
                            candidate_path, source, licence, accepted_by):
    """Explicit acceptance of a route-b equivalence declaration.
    Fail-closed: audit must all-match, source+licence+accepted_by
    required, manifest copy only, status never promoted, dependency
    pinned by candidate hash with equivalence provenance in source.
    Playback may then use the candidate as the -file PWAD (identical
    map environment) or the IWAD alone; oracle still owed."""
    source = str(source or "").strip()
    licence = str(licence or "").strip()
    accepted_by = str(accepted_by or "").strip()
    if not source or not licence or not accepted_by:
        raise ValueError("source, licence and --accept-equivalence WHO "
                         "required non-blank; equivalence is never "
                         "auto-accepted")
    if accepted_by.lower() in ("who", "tbd", "unknown", "none",
                               "placeholder", "n/a"):
        raise ValueError(f"acceptor {accepted_by!r} is a placeholder, "
                         "not a named acceptor; refuse")
    # R9: acceptance binds to the declaration already in the manifest.
    # Without this, any lump-identical candidate from any source
    # could be accepted under a declaration that pinned different
    # bytes/provenance -- the declaration would be decoration.
    entry0 = next((e for e in manifest["entries"]
                   if e["id"] == entry_id), None)
    if entry0 is None:
        raise ValueError(f"no entry {entry_id!r}")
    hit0 = [u for u in entry0.get("unresolved_dependencies", [])
            if u.get("filename") == filename]
    if len(hit0) != 1:
        raise ValueError(f"{filename} is not an unresolved dependency "
                         f"of {entry_id}")
    eq = (hit0[0].get("acquisition") or {}).get("equivalence")
    if not eq:
        raise ValueError("no equivalence declaration in manifest for "
                         f"{filename}; audit + declare first, acceptance "
                         "cannot invent its own evidence")
    if eq.get("accepted") is not False or eq.get("lumps_matched") != 11 \
            or eq.get("lumps_total") != 11:
        raise ValueError("equivalence declaration is not an unaccepted "
                         "11/11 proof; refuse")
    # Footer/header binding where the manifest carries that evidence:
    # the accepted file must be the footer-declared one, for the map
    # the demo header names (complevel 2 = MAPxx).
    footer = (entry0["demo"].get("footer") or {}).get("cmdline")
    if footer and filename not in \
            co.footer_cmdline_deps(footer)["files"]:
        raise ValueError(f"{filename} not declared in demo footer "
                         "cmdline; equivalence acceptance refused")
    hdr = entry0["demo"].get("header") or {}
    if entry0["demo"].get("complevel") == 2 and hdr.get("map"):
        map_name = f"MAP{hdr['map']:02d}"
    else:
        map_name = "MAP22"
    decl = audit_equivalence(manifest, entry_id, iwad_path,
                             candidate_path, map_name=map_name)
    if not decl["all_match"]:
        raise ValueError(f"equivalence audit {decl['lumps_matched']}/"
                         f"{decl['lumps_total']} lumps match; refuse")
    if decl["candidate"]["sha256"] != eq.get("candidate_sha256") or \
            decl["candidate"]["bytes"] != eq.get("candidate_bytes"):
        raise ValueError("candidate bytes/sha256 != declared "
                         "candidate pin "
                         f"({eq.get('candidate_bytes')} B / "
                         f"{str(eq.get('candidate_sha256'))[:12]}...); "
                         "acceptance binds to the declared candidate, "
                         "refuse")
    import copy
    new = copy.deepcopy(manifest)
    entry = next(e for e in new["entries"] if e["id"] == entry_id)
    unresolved = entry.get("unresolved_dependencies", [])
    hit = [u for u in unresolved if u.get("filename") == filename]
    if len(hit) != 1:
        raise ValueError(f"{filename} is not an unresolved dependency "
                         f"of {entry_id}")
    dep = {"role": hit[0].get("role", "pwad"), "filename": filename,
           "bytes": decl["candidate"]["bytes"],
           "sha256": decl["candidate"]["sha256"],
           "redistribution": "hash-only",
           "source": (f"{source} [declared candidate_source: "
                      f"{eq['candidate_source']}; route-b "
                      f"lump-equivalence: candidate "
                      f"map lumps {decl['lumps_matched']}/"
                      f"{decl['lumps_total']} byte-identical to release "
                      f"IWAD {decl['map']} section; container identity "
                      f"with footer file NOT claimed; accepted by "
                      f"{accepted_by}]"),
           "licence": licence}
    entry["dependencies"].append(dep)
    entry["unresolved_dependencies"] = [
        u for u in unresolved if u.get("filename") != filename]
    if not entry["unresolved_dependencies"]:
        del entry["unresolved_dependencies"]
    errs, _, _ = co.validate_manifest(new)
    if errs:
        raise ValueError(f"resolved manifest invalid: {errs}")
    return new, dep, decl



def _kv(pairs):
    return dict(kv.split("=", 1) for kv in pairs)


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("probe")
    p.add_argument("--binary", action="append", default=[],
                   help="PORT=PATH override")
    p = sub.add_parser("install-plan")
    p.add_argument("--port", action="append", choices=sorted(PINNED_PACKAGES))
    p = sub.add_parser("install")
    p.add_argument("--port", action="append", choices=sorted(PINNED_PACKAGES))
    p.add_argument("--execute", action="store_true")
    p.add_argument("--confirm", action="store_true")
    p = sub.add_parser("extract")
    p.add_argument("manifest"); p.add_argument("entry_id")
    p.add_argument("--wad", action="append", default=[])
    p.add_argument("--sandbox", required=True)
    p = sub.add_parser("run")
    p.add_argument("manifest"); p.add_argument("entry_id")
    p.add_argument("--port", choices=sorted(PINNED_PACKAGES), required=True)
    p.add_argument("--binary", required=True)
    p.add_argument("--version", required=True)
    p.add_argument("--wad", action="append", default=[])
    p.add_argument("--dep", action="append", default=[])
    p.add_argument("--sandbox", required=True)
    p.add_argument("--runs", type=int, default=2)
    p.add_argument("--execute", action="store_true")
    p.add_argument("--runs-out")
    p = sub.add_parser("preflight")
    p.add_argument("--port", action="append", choices=sorted(PINNED_PACKAGES))
    p = sub.add_parser("audit-equivalence")
    p.add_argument("manifest"); p.add_argument("entry_id")
    p.add_argument("--iwad", required=True)
    p.add_argument("--candidate", required=True)
    p.add_argument("--map", default="MAP22")
    p = sub.add_parser("resolve-dep-equivalence")
    p.add_argument("manifest"); p.add_argument("entry_id")
    p.add_argument("--filename", default="map22fix.wad")
    p.add_argument("--iwad", required=True)
    p.add_argument("--candidate", required=True)
    p.add_argument("--source", required=True)
    p.add_argument("--licence", required=True)
    p.add_argument("--accept-equivalence", required=True)
    p.add_argument("--out", required=True)
    p = sub.add_parser("resolve-dep")
    p.add_argument("manifest"); p.add_argument("entry_id")
    p.add_argument("--filename", default="map22fix.wad")
    p.add_argument("--file", required=True)
    p.add_argument("--source", required=True)
    p.add_argument("--licence", required=True)
    p.add_argument("--redistribution", default="repo-ok")
    p.add_argument("--allow-no-map-lump")
    p.add_argument("--out", required=True)
    a = ap.parse_args(argv)
    try:
        if a.cmd == "probe":
            overrides = _kv(a.binary)
            print(json.dumps([probe_port(p, overrides.get(p))
                              for p in sorted(PINNED_PACKAGES)], indent=2))
            return 0
        if a.cmd in ("install-plan", "install"):
            ports = a.port or ["crispy", "dsda"]
            ok, report = install_ports(
                ports, execute=getattr(a, "execute", False),
                confirm=getattr(a, "confirm", False))
            print(json.dumps(report, indent=2))
            return 0 if ok else 1
        if a.cmd == "preflight":
            rep = preflight(tuple(a.port or ["crispy", "dsda"]))
            print(json.dumps(rep, indent=2))
            return 0 if rep["install_ready"] else 1
        with open(a.manifest) as fh:
            m = json.load(fh)
        if a.cmd == "extract":
            entry = next(e for e in m["entries"] if e["id"] == a.entry_id)
            iwad = entry["dependencies"][0]["filename"]
            print(extract_demo(entry, _kv(a.wad).get(iwad, ""), a.sandbox))
            return 0
        if a.cmd == "run":
            records = run_entry(m, a.entry_id, a.port, a.binary, a.version,
                                _kv(a.wad), _kv(a.dep), a.sandbox,
                                runs=a.runs, execute=a.execute)
            if a.runs_out:
                if inside_git_tree(a.runs_out):
                    print("runs-out inside git tree refused", file=sys.stderr)
                    return 1
                with open(a.runs_out, "w") as fh:
                    json.dump(records, fh, indent=2); fh.write("\n")
                print(f"wrote {a.runs_out}: {len(records)} records "
                      f"({'executed' if a.execute else 'dry-run'}; "
                      "ceiling oracle-pending, NO SYNC CLAIM)")
            else:
                print(json.dumps(records, indent=2))
            return 0
        if a.cmd == "audit-equivalence":
            decl = audit_equivalence(m, a.entry_id, a.iwad, a.candidate,
                                     a.map)
            print(json.dumps(decl, indent=2))
            return 0 if decl["all_match"] else 1
        if a.cmd == "resolve-dep-equivalence":
            if os.path.abspath(a.out) == os.path.abspath(a.manifest):
                print("refusing to overwrite input manifest", file=sys.stderr)
                return 2
            new, dep, decl = resolve_dep_equivalence(
                m, a.entry_id, a.filename, a.iwad, a.candidate,
                a.source, a.licence, a.accept_equivalence)
            with open(a.out, "w") as fh:
                json.dump(new, fh, indent=2); fh.write("\n")
            print(f"wrote {a.out}: {a.filename} equivalence-accepted "
                  f"candidate sha256={dep['sha256']} lumps "
                  f"{decl['lumps_matched']}/{decl['lumps_total']}; entry "
                  "unblocked for oracle, NOT gated, NO SYNC CLAIM")
            return 0
        if a.cmd == "resolve-dep":
            if os.path.abspath(a.out) == os.path.abspath(a.manifest):
                print("refusing to overwrite input manifest", file=sys.stderr)
                return 2
            new, dep = resolve_dependency(
                m, a.entry_id, a.filename, a.file, a.source, a.licence,
                a.redistribution, a.allow_no_map_lump)
            with open(a.out, "w") as fh:
                json.dump(new, fh, indent=2); fh.write("\n")
            print(f"wrote {a.out}: {a.filename} pinned "
                  f"sha256={dep['sha256']} bytes={dep['bytes']}; "
                  "entry unblocked for oracle, NOT gated, NO SYNC CLAIM")
            return 0
    except (ValueError, StopIteration) as exc:
        print(f"refused: {exc}", file=sys.stderr); return 1
    except (OSError, json.JSONDecodeError) as exc:
        print(f"error: {exc}", file=sys.stderr); return 2


if __name__ == "__main__":
    sys.exit(main())
