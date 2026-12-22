#!/usr/bin/env python3
"""Strong manifest create/verify with a structured, auditable log.

Replaces one-line "manifest sha256 OK" Drive-verify notes: every verify run
emits a JSON log with per-file expected/actual bytes+sha256, missing/extra/
mismatch lists, totals, the manifest's own sha256, and a pass/fail verdict.
Fail closed: extras, symlinks, duplicate/traversing manifest paths, and any
byte/hash drift all fail (extras may be downgraded only via --allow-extra,
and are still logged).

Drive flow: create manifest locally -> push files + manifest to Drive ->
download to a scratch dir -> `verify` that dir against the manifest ->
keep the JSON log with the QA record. Nothing here talks to Drive itself.

Usage:
  manifest_verify.py create DIR --out MANIFEST.json [--label NAME]
  manifest_verify.py verify DIR MANIFEST.json [--log VERIFY-LOG.json] [--allow-extra]
Exit 0 = pass/created, 1 = verify failed, 2 = usage/IO/malformed manifest.
"""
import argparse, hashlib, json, os, sys

SCHEMA = "sovereign-manifest/1"


def _sha256_file(path):
    h = hashlib.sha256()
    with open(path, "rb") as fh:
        for chunk in iter(lambda: fh.read(1 << 20), b""):
            h.update(chunk)
    return h.hexdigest()


def _walk(root):
    """Sorted relative POSIX paths of regular files; reject symlinks."""
    out = []
    for dirpath, dirnames, filenames in os.walk(root):
        dirnames.sort()
        for d in dirnames:
            if os.path.islink(os.path.join(dirpath, d)):
                raise ValueError(f"symlinked directory not allowed: {d}")
        for f in sorted(filenames):
            p = os.path.join(dirpath, f)
            if os.path.islink(p) or not os.path.isfile(p):
                raise ValueError(f"non-regular file not allowed: {p}")
            out.append(os.path.relpath(p, root).replace(os.sep, "/"))
    return sorted(out)


def _root_hash(entries):
    h = hashlib.sha256()
    for e in entries:  # entries pre-sorted by path
        h.update(f"{e['sha256']}  {e['bytes']}  {e['path']}\n".encode())
    return h.hexdigest()


def create_manifest(root, label=""):
    entries = [{"path": rel, "bytes": os.path.getsize(os.path.join(root, rel)),
                "sha256": _sha256_file(os.path.join(root, rel))}
               for rel in _walk(root)]
    return {"schema": SCHEMA, "label": label, "file_count": len(entries),
            "total_bytes": sum(e["bytes"] for e in entries),
            "root_sha256": _root_hash(entries), "entries": entries}


def _check_manifest(m):
    if not isinstance(m, dict) or m.get("schema") != SCHEMA:
        raise ValueError(f"manifest schema must be {SCHEMA!r}")
    entries = m.get("entries")
    if not isinstance(entries, list):
        raise ValueError("manifest entries must be a list")
    seen = set()
    for e in entries:
        p = e.get("path", "")
        if not p or p.startswith("/") or ".." in p.split("/") or "\\" in p:
            raise ValueError(f"unsafe manifest path: {p!r}")
        if p in seen:
            raise ValueError(f"duplicate manifest path: {p!r}")
        seen.add(p)
        # bool is not a byte count (True == 1).
        if not isinstance(e.get("bytes"), int) or \
                isinstance(e.get("bytes"), bool) or e["bytes"] < 0:
            raise ValueError(f"{p}: bytes must be a non-negative int")
        s = e.get("sha256", "")
        if len(s) != 64 or any(c not in "0123456789abcdef" for c in s):
            raise ValueError(f"{p}: sha256 must be 64 lowercase hex")
    if [e["path"] for e in entries] != sorted(seen):
        raise ValueError("manifest entries must be sorted by path")
    if not isinstance(m.get("file_count"), int) or \
            isinstance(m.get("file_count"), bool) or \
            m.get("file_count") != len(entries):
        raise ValueError("manifest file_count != len(entries)")
    if not isinstance(m.get("total_bytes"), int) or \
            isinstance(m.get("total_bytes"), bool) or \
            m.get("total_bytes") != sum(e["bytes"] for e in entries):
        raise ValueError("manifest total_bytes != sum of entry bytes")
    if m.get("root_sha256") != _root_hash(entries):
        raise ValueError("manifest root_sha256 does not match entries (tampered?)")


def verify(root, manifest, manifest_sha256="", allow_extra=False):
    """Return the structured verify log dict (verdict pass|fail)."""
    _check_manifest(manifest)
    expected = {e["path"]: e for e in manifest["entries"]}
    actual_paths = _walk(root)
    rows, missing, mismatched = [], [], []
    for rel in sorted(expected):
        e, p = expected[rel], os.path.join(root, rel)
        if rel not in actual_paths:
            missing.append(rel)
            rows.append({"path": rel, "status": "missing",
                         "expected_bytes": e["bytes"], "expected_sha256": e["sha256"]})
            continue
        ab, ah = os.path.getsize(p), _sha256_file(p)
        ok = ab == e["bytes"] and ah == e["sha256"]
        if not ok:
            mismatched.append(rel)
        rows.append({"path": rel, "status": "ok" if ok else "mismatch",
                     "expected_bytes": e["bytes"], "actual_bytes": ab,
                     "expected_sha256": e["sha256"], "actual_sha256": ah})
    extra = sorted(set(actual_paths) - set(expected))
    for rel in extra:
        p = os.path.join(root, rel)
        rows.append({"path": rel, "status": "extra",
                     "actual_bytes": os.path.getsize(p),
                     "actual_sha256": _sha256_file(p)})
    rows.sort(key=lambda r: r["path"])
    failed = bool(missing or mismatched or (extra and not allow_extra))
    return {"schema": "sovereign-manifest-verify-log/1",
            "label": manifest.get("label", ""),
            "manifest_sha256": manifest_sha256,
            "root_sha256": manifest["root_sha256"],
            "verdict": "fail" if failed else "pass",
            "allow_extra": allow_extra,
            "summary": {"expected_files": len(expected),
                        "actual_files": len(actual_paths),
                        "ok": sum(r["status"] == "ok" for r in rows),
                        "missing": len(missing), "mismatched": len(mismatched),
                        "extra": len(extra),
                        "expected_total_bytes": manifest["total_bytes"],
                        "actual_total_bytes": sum(r.get("actual_bytes", 0) for r in rows)},
            "missing": missing, "mismatched": mismatched, "extra": extra,
            "files": rows}


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    sub = ap.add_subparsers(dest="cmd", required=True)
    c = sub.add_parser("create"); c.add_argument("dir")
    c.add_argument("--out", required=True); c.add_argument("--label", default="")
    v = sub.add_parser("verify"); v.add_argument("dir"); v.add_argument("manifest")
    v.add_argument("--log"); v.add_argument("--allow-extra", action="store_true")
    a = ap.parse_args(argv)
    try:
        if a.cmd == "create":
            m = create_manifest(a.dir, a.label)
            with open(a.out, "w") as fh:
                json.dump(m, fh, indent=2, sort_keys=True); fh.write("\n")
            print(f"manifest: {m['file_count']} file(s), {m['total_bytes']} bytes, "
                  f"root_sha256={m['root_sha256']} -> {a.out}")
            return 0
        with open(a.manifest, "rb") as fh:
            raw = fh.read()
        log = verify(a.dir, json.loads(raw),
                     hashlib.sha256(raw).hexdigest(), a.allow_extra)
    except (OSError, ValueError, json.JSONDecodeError) as e:
        print(f"ERROR: {e}", file=sys.stderr); return 2
    if a.log:
        with open(a.log, "w") as fh:
            json.dump(log, fh, indent=2, sort_keys=True); fh.write("\n")
    s = log["summary"]
    print(f"verify {log['verdict'].upper()}: ok={s['ok']}/{s['expected_files']} "
          f"missing={s['missing']} mismatched={s['mismatched']} extra={s['extra']} "
          f"bytes {s['actual_total_bytes']}/{s['expected_total_bytes']} "
          f"root={log['root_sha256'][:12]} manifest_sha256={log['manifest_sha256'][:12]}"
          + (f" log={a.log}" if a.log else ""))
    for kind in ("missing", "mismatched", "extra"):
        for p in log[kind]:
            print(f"  {kind}: {p}")
    return 0 if log["verdict"] == "pass" else 1


if __name__ == "__main__":
    sys.exit(main())
