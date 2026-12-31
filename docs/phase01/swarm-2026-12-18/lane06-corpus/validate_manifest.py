#!/usr/bin/env python3
"""Stdlib-only D5 corpus manifest checker (structural + intake rules).

Usage: validate_manifest.py corpus-manifest.example.json
Exit 0 = structurally valid (probes allowed); exit 1 = violations listed.
A 'gated' entry additionally requires a verified oracle + checkpoints:
that is the sync-claim gate, enforced here so it cannot be faked by
editing status alone.
"""
import json, re, sys

SHA = re.compile(r"^[0-9a-f]{64}$")
TIERS = {"T0-synthetic", "T1-freedoom", "T2-shareware", "T3-community", "T4-commercial-local"}
REDIST = {"repo-ok", "local-only", "hash-only"}

def check(m):
    errs, warns = [], []
    if m.get("manifest_version") != 1:
        errs.append("manifest_version must be 1")
    if not m.get("claim_scope"):
        errs.append("claim_scope required (verbatim scope for any sync claim)")
    ids = set()
    for e in m.get("entries", []):
        eid = e.get("id", "<missing-id>")
        if eid in ids: errs.append(f"{eid}: duplicate id")
        ids.add(eid)
        if e.get("tier") not in TIERS: errs.append(f"{eid}: bad tier {e.get('tier')!r}")
        d, h = e.get("demo", {}), e.get("demo", {}).get("header", {})
        if not SHA.match(d.get("sha256", "")): errs.append(f"{eid}: demo sha256 malformed")
        players = h.get("players", [])
        active = sum(1 for x in players if x)
        if len(players) != 4 or active == 0:
            errs.append(f"{eid}: players must be 4 booleans with >=1 active")
        # v109 intake: 13-byte header, 4 bytes/player/tic, 0x80 terminator
        if h.get("version") == 109 and active:
            payload = d.get("bytes", 0) - 13
            if d.get("terminator") == "0x80":
                if (payload - 1) % (4 * active) != 0:
                    errs.append(f"{eid}: length not tic-aligned for {active} player(s)")
                elif d.get("tics") != (payload - 1) // (4 * active):
                    errs.append(f"{eid}: tics field disagrees with length congruence")
            elif d.get("terminator") == "missing":
                warns.append(f"{eid}: terminator missing; tics must be null, oracle must establish end behaviour")
                if d.get("tics") is not None:
                    errs.append(f"{eid}: tics must be null when terminator missing/non-aligned")
        if h.get("version") != 109:
            warns.append(f"{eid}: version {h.get('version')} is not vanilla v109; separate corpus/gate")
        deps = e.get("dependencies", [])
        if not deps or deps[0].get("role") != "iwad":
            errs.append(f"{eid}: first dependency must be the IWAD (load order)")
        for dep in deps:
            if not SHA.match(dep.get("sha256", "")):
                errs.append(f"{eid}: dependency {dep.get('filename')} sha256 malformed")
            if dep.get("redistribution") not in REDIST:
                errs.append(f"{eid}: dependency {dep.get('filename')} bad redistribution")
        prov = e.get("provenance", {})
        for k in ("source", "licence", "redistribution", "acquired"):
            if not prov.get(k): errs.append(f"{eid}: provenance.{k} required")
        if e.get("tier") in ("T3-community", "T4-commercial-local") and prov.get("redistribution") == "repo-ok":
            errs.append(f"{eid}: T3/T4 entries can never be repo-ok (rights reserved / commercial)")
        if e.get("tier") == "T2-shareware" and d.get("container") != "iwad-lump":
            errs.append(f"{eid}: shareware demos stay inside the unmodified WAD; no extracted lumps")
        status, oracle = e.get("status"), e.get("oracle")
        if status in ("verified", "gated"):
            if not oracle or oracle.get("status") != "verified":
                errs.append(f"{eid}: status {status} requires oracle.status=verified")
            if not e.get("checkpoints"):
                errs.append(f"{eid}: status {status} requires checkpoint hashes")
        if status == "probe" and oracle is not None:
            warns.append(f"{eid}: probe with oracle present; promote status after verification")
    return errs, warns

if __name__ == "__main__":
    m = json.load(open(sys.argv[1]))
    errs, warns = check(m)
    for w in warns: print("WARN:", w)
    for e in errs: print("ERROR:", e)
    gated = sum(1 for e in m["entries"] if e.get("status") == "gated")
    print(f"entries={len(m['entries'])} gated={gated} errors={len(errs)} warnings={len(warns)}")
    print("NO SYNC CLAIM unless gated == entries and harness passes exact oracle comparison.")
    sys.exit(1 if errs else 0)
