#!/usr/bin/env python3
"""Validate UltraDooM QA run JSON (QA D15) -- fail closed on placeholder heads.

Root cause this guards: a QA file filed *inside* the integration commit it
describes cannot know that commit's SHA, so `head` degenerated to prose
("swarm-r3 integration commit on PR #11", R2/R3). Rule: file the QA JSON in
the follow-up commit, with `head` = full 40-hex SHA of the integration
commit, and run this validator (ideally with --git-dir for lineage proof)
before pushing.

Usage:
  qa_validate.py [--git-dir REPO] [--strict] FILE [FILE...]
  qa_validate.py [--git-dir REPO] [--strict] --runs-dir docs/qa/runs

Exit 0 = no errors (warnings allowed unless --strict), 1 = errors, 2 = usage/IO.
Templates (basename contains "template") may keep
<...> placeholders in head/rollback/suite, but status/base must still be valid.
"""
import argparse, json, os, re, subprocess, sys

STATUSES = {"pass", "fail", "flaky", "quarantined"}  # QA D15
HEX40 = re.compile(r"^[0-9a-f]{40}$")
HEX7_40 = re.compile(r"^[0-9a-f]{7,40}$")
HEX64 = re.compile(r"^[0-9a-f]{64}$")
PLACEHOLDER = re.compile(r"<[A-Za-z][^<>]{0,120}>")  # not prose like byte<3
SUITE = re.compile(r"^(\d+)/(\d+)$")


def _strings(v, path=""):
    if isinstance(v, str):
        yield path, v
    elif isinstance(v, dict):
        for k, x in v.items():
            yield from _strings(x, f"{path}.{k}" if path else k)
    elif isinstance(v, list):
        for i, x in enumerate(v):
            yield from _strings(x, f"{path}[{i}]")


def validate(data, filename="", git_dir=None):
    """Return (errors, warnings) lists of strings."""
    errs, warns = [], []
    base_name = os.path.basename(filename)
    is_template = "template" in base_name  # a filed run carrying _template is an error, not a template
    has_head = "head" in data

    def legacy_issue(msg):
        # Legacy filed runs (pre-head-field) get a warning; anything filed
        # under the current template discipline is an error.
        (errs if (is_template or has_head) else warns).append(msg)

    if not is_template:
        for k in ("_template", "_notes"):
            if k in data:
                errs.append(f"filed run still carries {k!r} (delete in filed copy)")
        for path, s in _strings(data):
            if PLACEHOLDER.search(s):
                errs.append(f"{path}: placeholder {s!r} left in filed run")

    status = data.get("status")
    if status is not None and status not in STATUSES:
        legacy_issue(f"status {status!r} not in D15 enum {sorted(STATUSES)}")

    head, base = data.get("head"), data.get("base")
    if has_head and not is_template:
        if not (isinstance(head, str) and HEX40.match(head)):
            errs.append(f"head {head!r} is not a full 40-hex commit SHA "
                        "(placeholder heads are forbidden; file QA in the "
                        "follow-up commit once the head SHA exists)")
    if base is not None and not (isinstance(base, str) and HEX7_40.match(base)):
        errs.append(f"base {base!r} is not a 7-40 hex commit SHA")
    if isinstance(head, str) and isinstance(base, str) and HEX40.match(head) \
            and head.startswith(base):
        errs.append("head == base: QA describes no new commit")

    rollback = data.get("rollback")
    if rollback is not None and not is_template and isinstance(head, str) \
            and HEX40.match(head):
        if head not in rollback and head[:7] not in rollback:
            errs.append(f"rollback {rollback!r} does not name head {head[:7]}")

    suite = data.get("suite")
    if isinstance(suite, str) and not is_template:
        m = SUITE.match(suite)
        if not m:
            legacy_issue(f"suite {suite!r} is not '<passed>/<total>'")
        elif int(m.group(1)) > int(m.group(2)):
            errs.append(f"suite {suite!r}: passed > total")
        elif status == "pass" and m.group(1) != m.group(2):
            errs.append(f"status pass but suite {suite!r} is not all-green")

    # bool/int equality: demo_sync_claimed=1 must not slip
    # past the is-True check, corpus_gated=true is not a count.
    claimed, gated = data.get("demo_sync_claimed"), data.get("corpus_gated")
    if claimed is not None and not isinstance(claimed, bool):
        errs.append(f"demo_sync_claimed {claimed!r} must be bool")
    if gated is not None and (not isinstance(gated, int)
                              or isinstance(gated, bool) or gated < 0):
        errs.append(f"corpus_gated {gated!r} must be a non-negative int")
    if claimed is True and not (isinstance(gated, int)
                                and not isinstance(gated, bool)
                                and gated > 0):
        errs.append("demo_sync_claimed=true with corpus_gated=0 (never claim demo-sync)")

    anchor = data.get("anchor")
    if anchor is not None and not (isinstance(anchor, str) and HEX64.match(anchor)):
        legacy_issue(f"anchor {anchor!r} is not a 64-hex hash")
    note = data.get("anchor_note")
    if note is not None and not is_template and not (
            note == "unchanged" or str(note).startswith("moved-because:")):
        errs.append(f"anchor_note {note!r} must be 'unchanged' or 'moved-because: <reason>'")

    date = data.get("date")
    if date and not is_template and base_name[:10] != str(date):
        warns.append(f"filename date prefix {base_name[:10]!r} != date field {date!r}")

    if git_dir and not is_template and isinstance(head, str) and HEX40.match(head):
        for label, sha in (("head", head), ("base", base)):
            if sha and subprocess.run(
                    ["git", "-C", git_dir, "cat-file", "-e", f"{sha}^{{commit}}"],
                    capture_output=True).returncode != 0:
                errs.append(f"{label} {sha} is not a commit in {git_dir}")
        if base and HEX7_40.match(str(base)) and subprocess.run(
                ["git", "-C", git_dir, "merge-base", "--is-ancestor", base, head],
                capture_output=True).returncode != 0:
            errs.append(f"base {base} is not an ancestor of head {head[:7]} (lineage broken)")
    return errs, warns


def main(argv=None):
    ap = argparse.ArgumentParser(description=__doc__.splitlines()[0])
    ap.add_argument("files", nargs="*")
    ap.add_argument("--runs-dir", help="validate every *.json in this directory")
    ap.add_argument("--git-dir", help="repo to prove head/base exist + base is ancestor of head")
    ap.add_argument("--strict", action="store_true", help="warnings become errors")
    a = ap.parse_args(argv)
    files = list(a.files)
    if a.runs_dir:
        files += sorted(os.path.join(a.runs_dir, f)
                        for f in os.listdir(a.runs_dir) if f.endswith(".json"))
    if not files:
        ap.error("give FILE... or --runs-dir")
    n_err = n_warn = 0
    for f in files:
        try:
            with open(f) as fh:
                data = json.load(fh)
        except (OSError, json.JSONDecodeError) as e:
            print(f"ERROR {f}: unreadable/invalid JSON: {e}"); n_err += 1; continue
        errs, warns = validate(data, f, a.git_dir)
        for e in errs:
            print(f"ERROR {f}: {e}")
        for w in warns:
            print(f"{'ERROR' if a.strict else 'WARN'} {f}: {w}")
        n_err += len(errs) + (len(warns) if a.strict else 0)
        n_warn += 0 if a.strict else len(warns)
    print(f"qa_validate: {len(files)} file(s), {n_err} error(s), {n_warn} warning(s) "
          f"-> {'FAIL' if n_err else 'OK'}")
    return 1 if n_err else 0


if __name__ == "__main__":
    sys.exit(main())
