#!/usr/bin/env python3
"""Clean-room D5 corpus oracle prototype (stdlib only).

Black-box only: this module parses demo *bytes* (documented v109 header /
ticcmd stream / 0x80 terminator), a trailing demo footer whose grammar was
inferred from one Freedoom (BSD-3-Clause) lump's bytes, and manifest JSON.
It can *plan* and, only on explicit request, *execute* an external
reference-port binary as a subprocess. It contains no reference-port code
and was written without consulting any Doom source port.

Subcommands:
  classify DEMO.lmp            intake classification + footer extraction
  validate MANIFEST.json       manifest v1/v2 structural + intake rules
  plan MANIFEST.json ENTRY_ID --port {chocolate,crispy,dsda}
                               --binary PATH --demo PATH [--dep NAME=PATH]
                               [--execute]   (default: dry-run, runs nothing)

Exit codes: 0 ok, 1 validation/blocked, 2 usage/IO error.
No output of this tool is, by itself, a demo-sync claim.
"""
import argparse, hashlib, json, os, re, shlex, struct, subprocess, sys

SHA = re.compile(r"^[0-9a-f]{64}$")
TIERS = {"T0-synthetic", "T1-freedoom", "T2-shareware",
         "T3-community", "T4-commercial-local"}
REDIST = {"repo-ok", "local-only", "hash-only"}
STATUSES = {"probe", "oracle-pending", "verified", "gated"}


def sha256_bytes(b): return hashlib.sha256(b).hexdigest()
def sha256_file(p):
    h = hashlib.sha256()
    with open(p, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


# ---------------------------------------------------------------- intake
def parse_footer(trailing: bytes):
    """Parse trailing bytes after the 0x80 quit byte.

    Grammar inferred black-box from freedoom2.wad DEMO3 (MAP22), the only
    footer-bearing lump in the current corpus:
      'PWAD' u32le count, u32le index_offset (from footer start),
      value region (newline-separated), then count index entries of
      {u32le value_offset, u32le value_len, 8-byte NUL-padded key}.
    Returns (footer_dict, errors). Unknown trailing bytes are reported,
    never silently absorbed.
    """
    errs = []
    if len(trailing) < 12 or trailing[:4] != b"PWAD":
        return None, [f"trailing {len(trailing)} bytes after quit byte, "
                      "not a PWAD footer (trailing-junk)"]
    count, index_off = struct.unpack_from("<II", trailing, 4)
    if count > 64:
        errs.append(f"footer entry count {count} implausible")
    if index_off + count * 16 != len(trailing):
        errs.append(f"footer index_offset {index_off} + {count}*16 != "
                    f"footer length {len(trailing)}")
        return None, errs
    entries = {}
    for i in range(count):
        off, ln = struct.unpack_from("<II", trailing, index_off + i * 16)
        raw_key = trailing[index_off + i * 16 + 8: index_off + i * 16 + 16]
        try:
            key = raw_key.split(b"\0")[0].decode("ascii")
        except UnicodeDecodeError:
            errs.append(f"footer entry {i}: non-ASCII key {raw_key!r}")
            continue
        if off + ln > index_off:
            errs.append(f"footer {key}: value [{off},{off+ln}) overruns "
                        f"index at {index_off}")
            continue
        value = trailing[off:off + ln].rstrip(b"\0")
        try:
            entries[key] = value.decode("ascii")
        except UnicodeDecodeError:
            errs.append(f"footer {key}: non-ASCII value")
    footer = {"bytes": len(trailing), "entries": entries,
              "portname": entries.get("PORTNAME"),
              "cmdline": entries.get("CMDLINE"),
              "features": entries.get("FEATURES")}
    return footer, errs


def classify_demo(data: bytes):
    """Classify one v109 demo lump/file. Never raises on malformed input."""
    out = {"bytes": len(data), "sha256": sha256_bytes(data), "header": None,
           "tics": None, "terminator": None, "quit_offset": None,
           "trailing_bytes": 0, "remainder_bytes": 0, "footer": None,
           "errors": [], "warnings": []}
    if len(data) < 13:
        out["errors"].append(f"demo too small: {len(data)} bytes (<13 header)")
        out["terminator"] = "truncated"
        return out
    h = {"version": data[0], "skill_byte": data[1], "episode": data[2],
         "map": data[3], "deathmatch": data[4], "respawn": bool(data[5]),
         "fast": bool(data[6]), "nomonsters": bool(data[7]),
         "pov_player": data[8],
         "players": [bool(x) for x in data[9:13]]}
    out["header"] = h
    if h["version"] != 109:
        out["warnings"].append(
            f"version {h['version']} != 109: separate corpus/gate, "
            "length rules below assume v109 shorttics")
    active = sum(h["players"])
    if active == 0:
        out["errors"].append("no players present")
        out["terminator"] = "truncated"
        return out
    if not (0 <= h["pov_player"] < 4) or not h["players"][h["pov_player"]]:
        out["errors"].append(f"pov_player {h['pov_player']} not present")
    per_tic = 4 * active
    pos = 13
    while pos < len(data):
        if data[pos] == 0x80:  # quit byte at a tic boundary
            out["quit_offset"] = pos
            out["tics"] = (pos - 13) // per_tic
            trailing = data[pos + 1:]
            out["trailing_bytes"] = len(trailing)
            if not trailing:
                out["terminator"] = "0x80"
            else:
                footer, ferrs = parse_footer(trailing)
                out["footer"] = footer
                out["errors"] += ferrs
                out["terminator"] = "footer" if footer else "trailing-junk"
            return out
        if pos + per_tic > len(data):
            break
        pos += per_tic
    # No quit byte found.
    out["tics"] = (len(data) - 13) // per_tic
    out["remainder_bytes"] = (len(data) - 13) % per_tic
    if out["remainder_bytes"]:
        out["terminator"] = "truncated-tic"
        out["errors"].append(
            f"no quit byte; {out['remainder_bytes']} remainder byte(s) "
            f"after {out['tics']} full tics (truncated final tic)")
    else:
        out["terminator"] = "missing"
        out["warnings"].append(
            f"no quit byte; stream ends tic-aligned after {out['tics']} "
            "tics (missing terminator: end behaviour is oracle-defined)")
    return out


def footer_cmdline_deps(cmdline):
    """Extract declared dependencies from a footer CMDLINE string.

    The footer is evidence about the recording environment, not authority:
    callers must cross-check every extracted file against the manifest.
    """
    deps = {"iwad": None, "files": [], "complevel": None, "other": []}
    if not cmdline:
        return deps
    try:
        toks = shlex.split(cmdline)
    except ValueError:
        toks = cmdline.split()
    i = 0
    while i < len(toks):
        t = toks[i].lower()
        if t == "-iwad" and i + 1 < len(toks):
            deps["iwad"] = toks[i + 1]; i += 2
        elif t in ("-file", "-deh", "-bex") and i + 1 < len(toks):
            # -file may take several following non-flag arguments.
            i += 1
            while i < len(toks) and not toks[i].startswith("-"):
                deps["files"].append(toks[i]); i += 1
        elif t == "-complevel" and i + 1 < len(toks):
            try: deps["complevel"] = int(toks[i + 1])
            except ValueError: deps["other"].append(toks[i + 1])
            i += 2
        else:
            deps["other"].append(toks[i]); i += 1
    return deps


# ------------------------------------------------------------- validation
def _is_int(x): return isinstance(x, int) and not isinstance(x, bool)


def validate_manifest(m):
    """Return (errors, warnings, blocked_ids). v1 and v2 manifests.

    'blocked' = structurally sound probe that cannot be verified/gated yet
    (unresolved footer dependency, missing/truncated terminator, no oracle).
    Blocked is not an error; promoting a blocked entry IS an error.
    """
    errs, warns, blocked = [], [], set()
    if m.get("manifest_version") not in (1, 2):
        errs.append("manifest_version must be 1 or 2")
    if not m.get("claim_scope"):
        errs.append("claim_scope required (verbatim scope for any sync claim)")
    entries = m.get("entries")
    if not isinstance(entries, list) or not entries:
        errs.append("entries must be a non-empty list")
        return errs, warns, blocked
    ids = set()
    for e in entries:
        eid = e.get("id", "<missing-id>")
        if eid in ids: errs.append(f"{eid}: duplicate id")
        ids.add(eid)
        if e.get("tier") not in TIERS: errs.append(f"{eid}: bad tier {e.get('tier')!r}")
        status = e.get("status")
        if status not in STATUSES: errs.append(f"{eid}: bad status {status!r}")
        if "checkpoints" in e:
            errs.append(f"{eid}: checkpoints belong inside oracle "
                        "(v1 example bug; entry-level key is invalid)")
        d = e.get("demo", {}); h = d.get("header", {})
        if not SHA.match(str(d.get("sha256", ""))):
            errs.append(f"{eid}: demo sha256 malformed")
        if not _is_int(d.get("bytes")) or d["bytes"] < 14:
            errs.append(f"{eid}: demo.bytes must be int >= 14")
        players = h.get("players", [])
        active = sum(1 for x in players if x) if isinstance(players, list) else 0
        if len(players) != 4 or active == 0:
            errs.append(f"{eid}: players must be 4 booleans with >=1 active")
        # Header ranges (raw bytes; skill_byte is 0-based).
        for field, lo, hi in (("skill_byte", 0, 4), ("episode", 1, 4),
                              ("map", 1, 32), ("deathmatch", 0, 2),
                              ("pov_player", 0, 3)):
            v = h.get(field)
            if not _is_int(v) or not (lo <= v <= hi):
                errs.append(f"{eid}: header.{field}={v!r} outside {lo}..{hi}")
        if _is_int(h.get("pov_player")) and len(players) == 4 \
                and not players[h["pov_player"]]:
            errs.append(f"{eid}: pov_player not present in players mask")
        complevel = d.get("complevel")
        if h.get("version") == 109:
            if complevel not in (2, 3, 4):
                errs.append(f"{eid}: v109 complevel must be 2, 3 or 4, got {complevel!r}")
            elif complevel == 2 and not (h.get("episode") == 1 and 1 <= h.get("map", 0) <= 32):
                errs.append(f"{eid}: complevel 2 requires episode 1, MAP01-32")
            elif complevel in (3, 4) and not (1 <= h.get("episode", 0) <= 4
                                              and 1 <= h.get("map", 0) <= 9):
                errs.append(f"{eid}: complevel {complevel} requires E1-4 M1-9")
        elif h.get("version") is not None:
            warns.append(f"{eid}: version {h.get('version')} is not vanilla "
                         "v109; separate corpus/gate")
        # Length congruence, terminator-aware (the MAP22 fix).
        term, tics = d.get("terminator"), d.get("tics")
        if term not in ("0x80", "footer", "missing", "truncated-tic",
                        "trailing-junk"):
            errs.append(f"{eid}: bad terminator {term!r}")
        if not _is_int(tics) or tics < 0:
            # v2: tics is always the exact/floor tic count. The v1
            # "missing terminator => tics null" rule hid MAP22's footer.
            errs.append(f"{eid}: tics must be int >=0 (floor tics for "
                        "missing/truncated), never null")
        if d.get("footer") and term != "footer":
            errs.append(f"{eid}: demo.footer present but terminator={term!r}")
        if _is_int(d.get("bytes")) and active:
            base = 13 + 4 * active * tics if _is_int(tics) else None
            if term == "0x80" and base is not None and d["bytes"] != base + 1:
                errs.append(f"{eid}: bytes {d['bytes']} != 13+{4*active}*{tics}+1")
            if term == "footer":
                fb = (d.get("footer") or {}).get("bytes")
                if not _is_int(fb) or fb <= 0:
                    errs.append(f"{eid}: footer terminator requires demo.footer.bytes")
                elif base is not None and d["bytes"] != base + 1 + fb:
                    errs.append(f"{eid}: bytes {d['bytes']} != 13+{4*active}*{tics}"
                                f"+1+footer {fb}")
                if tics is None:
                    errs.append(f"{eid}: footer demo has exact tics; tics must not be null")
            if term in ("missing", "truncated-tic", "trailing-junk"):
                blocked.add(eid)
                warns.append(f"{eid}: terminator {term}; cannot verify/gate "
                             "until oracle establishes end behaviour")
            if term == "missing" and base is not None and d["bytes"] != base:
                errs.append(f"{eid}: missing-terminator bytes must be tic-aligned")
            if term == "truncated-tic":
                rem = d.get("remainder_bytes")
                if not _is_int(rem) or not (1 <= rem < 4 * active):
                    errs.append(f"{eid}: truncated-tic requires remainder_bytes "
                                f"in 1..{4*active-1}")
                elif base is not None and d["bytes"] != base + rem:
                    errs.append(f"{eid}: bytes != 13+{4*active}*{tics}+remainder {rem}")
        # Dependencies, load order, unresolved (footer-declared) deps.
        deps = e.get("dependencies", [])
        if not deps or deps[0].get("role") != "iwad":
            errs.append(f"{eid}: first dependency must be the IWAD (load order)")
        dep_names = []
        for dep in deps:
            dep_names.append(dep.get("filename"))
            if not SHA.match(str(dep.get("sha256", ""))):
                errs.append(f"{eid}: dependency {dep.get('filename')} sha256 malformed")
            if not _is_int(dep.get("bytes")) or dep["bytes"] <= 0:
                errs.append(f"{eid}: dependency {dep.get('filename')} bytes must be >0")
            if dep.get("redistribution") not in REDIST:
                errs.append(f"{eid}: dependency {dep.get('filename')} bad redistribution")
        if len(set(dep_names)) != len(dep_names):
            errs.append(f"{eid}: duplicate dependency filename")
        unresolved = e.get("unresolved_dependencies", [])
        for u in unresolved:
            if not u.get("filename") or not u.get("reason"):
                errs.append(f"{eid}: unresolved dependency needs filename+reason")
            if u.get("filename") in dep_names:
                errs.append(f"{eid}: {u.get('filename')} both resolved and unresolved")
        if unresolved:
            blocked.add(eid)
            warns.append(f"{eid}: BLOCKED unresolved dependencies "
                         f"{[u.get('filename') for u in unresolved]}")
        # Footer cross-check: recording environment vs manifest.
        footer = d.get("footer") or {}
        if footer.get("cmdline"):
            fd = footer_cmdline_deps(footer["cmdline"])
            if fd["iwad"] and deps and fd["iwad"] != deps[0].get("filename"):
                errs.append(f"{eid}: footer -iwad {fd['iwad']} != manifest "
                            f"IWAD {deps[0].get('filename')}")
            if fd["complevel"] is not None and fd["complevel"] != complevel:
                errs.append(f"{eid}: footer complevel {fd['complevel']} != "
                            f"manifest complevel {complevel}")
            declared = set(dep_names) | {u.get("filename") for u in unresolved}
            for fn in fd["files"]:
                if fn not in declared:
                    errs.append(f"{eid}: footer -file {fn} not declared as "
                                "dependency or unresolved_dependency")
        prov = e.get("provenance", {})
        for k in ("source", "licence", "redistribution", "acquired"):
            if not prov.get(k): errs.append(f"{eid}: provenance.{k} required")
        if e.get("tier") in ("T3-community", "T4-commercial-local") \
                and prov.get("redistribution") == "repo-ok":
            errs.append(f"{eid}: T3/T4 entries can never be repo-ok")
        if e.get("tier") == "T2-shareware" and d.get("container") != "iwad-lump":
            errs.append(f"{eid}: shareware demos stay inside the unmodified WAD")
        # Oracle / status gate. Status alone can never fake sync.
        oracle = e.get("oracle")
        if status in ("verified", "gated"):
            if eid in blocked:
                errs.append(f"{eid}: status {status} but entry is blocked "
                            "(unresolved dep / malformed terminator)")
            if not oracle or oracle.get("status") != "verified":
                errs.append(f"{eid}: status {status} requires oracle.status=verified")
            else:
                if not oracle.get("port") or not oracle.get("argv"):
                    errs.append(f"{eid}: oracle requires port + argv")
                if not _is_int(oracle.get("run_count")) or oracle["run_count"] < 2:
                    errs.append(f"{eid}: oracle requires run_count>=2 identical runs")
                cps = oracle.get("checkpoints") or []
                if not cps:
                    errs.append(f"{eid}: status {status} requires oracle.checkpoints")
                cp_tics = [c.get("tic") for c in cps]
                if cp_tics != sorted(cp_tics) or len(set(cp_tics)) != len(cp_tics):
                    errs.append(f"{eid}: checkpoint tics must strictly increase")
                for c in cps:
                    if not SHA.match(str(c.get("state_sha256", ""))):
                        errs.append(f"{eid}: checkpoint tic {c.get('tic')} hash malformed")
                exp = oracle.get("expected") or {}
                if exp.get("outcome") not in ("exit", "death",
                        "survives-to-terminator", "demo-ends-mid-map"):
                    errs.append(f"{eid}: oracle.expected.outcome required")
                if not exp.get("maps"):
                    errs.append(f"{eid}: oracle.expected.maps required (statdump)")
                if not oracle.get("statdump_sha256") and not exp.get("final_players"):
                    errs.append(f"{eid}: oracle requires statdump_sha256 or final_players")
        if status == "probe" and oracle is not None:
            warns.append(f"{eid}: probe with oracle present; promote after verification")
        # probe/oracle-pending without oracle is normal (not "blocked");
        # blocked is reserved for unresolved deps / malformed terminator.
    gated = sum(1 for e in entries if e.get("status") == "gated")
    if gated < len(entries) and "NO SYNC CLAIM" not in str(m.get("claim_scope", "")):
        errs.append("claim_scope must contain 'NO SYNC CLAIM' while "
                    f"gated {gated}/{len(entries)}")
    return errs, warns, blocked


# ---------------------------------------------------------- oracle port
# Port adapters: argv templates only. Flags -playdemo/-statdump/
# -strictdemos/-complevel/-iwad/-file are from public documentation
# (manpages / Doom Wiki, cited in REPORT.md); every template is UNTESTED
# against a real binary until the acquisition step in REPORT.md runs.
PORTS = {
    "chocolate": {"strict": ["-strictdemos"], "complevel": False},
    "crispy":    {"strict": ["-strictdemos"], "complevel": False},
    "dsda":      {"strict": [], "complevel": True},
}


def plan_oracle(entry, port, binary, demo_path, dep_paths, sandbox,
                timeout_s=120):
    """Build (never run) a black-box oracle invocation. Fail-closed:
    any precondition failure lands in plan['blocked'], argv still shown
    for review but run_oracle refuses to execute a blocked plan."""
    if port not in PORTS:
        raise ValueError(f"unknown port {port!r}; choose {sorted(PORTS)}")
    blocked = []
    if not os.path.isfile(binary):
        blocked.append(f"reference binary not found: {binary} "
                       "(acquisition step not done; see REPORT.md)")
    for u in entry.get("unresolved_dependencies", []):
        blocked.append(f"unresolved dependency {u.get('filename')}: "
                       f"{u.get('reason')}")
    if entry["demo"].get("terminator") in ("missing", "truncated-tic",
                                           "trailing-junk"):
        blocked.append(f"terminator {entry['demo'].get('terminator')}: "
                       "end behaviour not oracle-established")
    if not os.path.isfile(demo_path):
        blocked.append(f"demo file not found: {demo_path}")
    elif sha256_file(demo_path) != entry["demo"]["sha256"]:
        blocked.append("demo file sha256 != manifest demo sha256")
    argv = [binary]
    for dep in entry.get("dependencies", []):
        path = dep_paths.get(dep["filename"])
        if not path or not os.path.isfile(path):
            blocked.append(f"dependency not resolved to a file: {dep['filename']}")
            path = path or dep["filename"]
        elif sha256_file(path) != dep["sha256"]:
            blocked.append(f"dependency {dep['filename']} sha256 mismatch "
                           "(fail closed; wrong WAD version desyncs silently)")
        argv += (["-iwad", path] if dep["role"] == "iwad"
                 else ["-file", path])
    if PORTS[port]["complevel"] and entry["demo"].get("complevel") is not None:
        argv += ["-complevel", str(entry["demo"]["complevel"])]
    statdump = os.path.join(sandbox, f"{entry['id']}.{port}.statdump.txt")
    argv += ["-playdemo", demo_path, "-statdump", statdump]
    argv += PORTS[port]["strict"]
    return {"entry": entry["id"], "port": port, "argv": argv,
            "statdump_path": statdump, "timeout_s": timeout_s,
            "env": {"HOME": sandbox, "SDL_VIDEODRIVER": "dummy",
                    "SDL_AUDIODRIVER": "dummy"},
            "binary_sha256": sha256_file(binary) if os.path.isfile(binary) else None,
            "blocked": blocked}


def run_oracle(plan, execute=False):
    """Dry-run by default. execute=True runs the binary black-box with a
    scrubbed environment and timeout; outputs are hashed, not interpreted
    beyond statdump text capture."""
    if not execute:
        return {"executed": False, "plan": plan,
                "note": "dry-run; pass execute=True / --execute to run"}
    if plan["blocked"]:
        return {"executed": False, "plan": plan,
                "error": "blocked plan refused: " + "; ".join(plan["blocked"])}
    os.makedirs(plan["env"]["HOME"], exist_ok=True)
    env = {**os.environ, **plan["env"]}
    proc = subprocess.run(plan["argv"], capture_output=True, timeout=plan["timeout_s"],
                          env=env, cwd=plan["env"]["HOME"], check=False)
    stat = ""
    if os.path.isfile(plan["statdump_path"]):
        with open(plan["statdump_path"], errors="replace") as fh:
            stat = fh.read()
    return {"executed": True, "returncode": proc.returncode,
            "stdout_sha256": sha256_bytes(proc.stdout),
            "stderr_sha256": sha256_bytes(proc.stderr),
            "statdump": stat, "statdump_sha256": sha256_bytes(stat.encode()),
            "plan": plan}


def parse_statdump(text):
    """Tolerant statdump reader: 'key value' / 'key: value' integer lines.
    Exact statdump grammar is UNTESTED until a real port produces one;
    the raw text + hash are always retained alongside this parse."""
    out = {}
    for line in text.splitlines():
        m = re.match(r"\s*([A-Za-z][\w ]*?)\s*[:=]?\s+(-?\d+)\s*$", line)
        if m:
            out[m.group(1).strip().lower().replace(" ", "_")] = int(m.group(2))
    return out


def runs_identical(results):
    """Oracle verification rule: >=2 executed runs, byte-identical statdump."""
    done = [r for r in results if r.get("executed")]
    return len(done) >= 2 and len({r["statdump_sha256"] for r in done}) == 1 \
        and all(r["returncode"] == 0 for r in done)


# ------------------------------------------------------------------- CLI
def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    p = sub.add_parser("classify"); p.add_argument("demo")
    p = sub.add_parser("validate"); p.add_argument("manifest")
    p = sub.add_parser("plan")
    p.add_argument("manifest"); p.add_argument("entry_id")
    p.add_argument("--port", choices=sorted(PORTS), required=True)
    p.add_argument("--binary", required=True); p.add_argument("--demo", required=True)
    p.add_argument("--dep", action="append", default=[],
                   help="NAME=PATH for each manifest dependency")
    p.add_argument("--sandbox", default="oracle-sandbox")
    p.add_argument("--execute", action="store_true",
                   help="actually run the reference binary (default dry-run)")
    a = ap.parse_args(argv)
    try:
        if a.cmd == "classify":
            with open(a.demo, "rb") as fh:
                print(json.dumps(classify_demo(fh.read()), indent=2))
            return 0
        with open(a.manifest) as fh:
            m = json.load(fh)
        if a.cmd == "validate":
            errs, warns, blocked = validate_manifest(m)
            for w in warns: print("WARN:", w)
            for e in errs: print("ERROR:", e)
            gated = sum(1 for e in m["entries"] if e.get("status") == "gated")
            print(f"entries={len(m['entries'])} gated={gated} "
                  f"blocked={sorted(blocked)} errors={len(errs)} warnings={len(warns)}")
            print("NO SYNC CLAIM unless gated == entries and harness passes "
                  "exact oracle comparison.")
            return 1 if errs else 0
        entry = next((e for e in m["entries"] if e["id"] == a.entry_id), None)
        if entry is None:
            print(f"no entry {a.entry_id!r}", file=sys.stderr); return 2
        dep_paths = dict(kv.split("=", 1) for kv in a.dep)
        plan = plan_oracle(entry, a.port, a.binary, a.demo, dep_paths, a.sandbox)
        result = run_oracle(plan, execute=a.execute)
        print(json.dumps(result, indent=2))
        return 1 if plan["blocked"] else 0
    except (OSError, json.JSONDecodeError) as exc:
        print(f"error: {exc}", file=sys.stderr); return 2


if __name__ == "__main__":
    sys.exit(main())
