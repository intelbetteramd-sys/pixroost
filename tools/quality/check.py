"""Offline preflight for a Pixroost change. Never read or print file contents from the diff."""
import argparse
from collections import Counter
import json
from pathlib import Path, PurePosixPath
import posixpath
import re
import subprocess
import sys

ROOT = Path(__file__).resolve().parents[2]
GUIDES = ("AGENTS.md", "docs/process/ai-development.md")
PRIVATE = {"local.properties", "local.xcconfig", "secrets.properties", "google-services.json",
           "googleservice-info.plist", ".env"}
SUFFIXES = (".keystore", ".jks", ".p8", ".p12", ".pfx", ".mobileprovision", ".provisionprofile")


def git(*args):
    return subprocess.check_output(["git", *args], cwd=ROOT).decode("utf-8", "surrogateescape")


def private(path):
    name = PurePosixPath(path).name.lower()
    return name in PRIVATE or name.startswith(".env.") or name.endswith(SUFFIXES)


def missing_links(guide, body, tracked):
    for link in re.findall(r"\[[^\]\n]*\]\(([^)\n]+)\)", body):
        path = link.split("#", 1)[0]
        if path and not path.startswith(("https://", "http://")):
            target = posixpath.normpath(posixpath.join(posixpath.dirname(guide), path))
            if target not in tracked:
                yield target


def changes(raw):
    """Parse git diff --numstat -z. A rename has two extra NUL-delimited paths."""
    parts = iter(raw.rstrip("\0").split("\0"))
    for entry in parts:
        if not entry:
            continue
        added, removed, path = entry.split("\t", 2)
        if not path:
            next(parts)
            path = next(parts)
        yield path, None if added == "-" else int(added) + int(removed)


def category(path):
    if path.startswith("docs/") or path.endswith(".md"):
        return "docs"
    if path.startswith("shared/database/schemas/"):
        return "schemas"
    if re.search(r"/src/(?:test\w*|\w*Test)/", path) or path.startswith("tools/quality/test_"):
        return "tests"
    if path.startswith(("apps/", "shared/")) and "/src/" in path:
        return "product"
    return "other"


def report(diff):
    lines, files = Counter(), Counter()
    for path, count in diff:
        group = "binary" if count is None else category(path)
        files[group] += 1
        lines[group] += count or 0
    size = lines.total() - lines["schemas"]
    yield f"Review size: {size} text lines changed (generated Room schemas excluded)."
    for group in sorted(files):
        yield f"  {group}: {files[group]} files, {lines[group]} text lines"
    if size > 400:
        yield "ADVICE: consider independent slices or explain why these changes belong together."
    if files["product"] and not files["tests"]:
        yield "ADVICE: no test files changed. Identify existing coverage or add a regression case."
    if files["product"] and not files["docs"]:
        yield "ADVICE: check whether a behaviour change needs documentation."
    if any("/ui/" in path or "/desktop/shell/" in path for path, _ in diff):
        yield "ADVICE: check visual impact against docs/design/visual-review.md."
    if any("/cleanup/" in path or "/archive/" in path for path, _ in diff):
        yield "ADVICE: review file preservation, cancellation and storage boundaries against ADR 0011."


def index_errors():
    tracked = {}
    for entry in git("ls-files", "--stage", "-z").split("\0"):
        if entry:
            metadata, path = entry.split("\t", 1)
            mode, _, stage = metadata.split()
            tracked[path] = mode if stage == "0" else "conflict"
    for path in sorted(tracked):
        if private(path):
            yield "Private filename in Git index: " + json.dumps(path)
    for guide in GUIDES:
        if tracked.get(guide) not in {"100644", "100755"}:
            yield "Missing or non-regular project guide: " + guide
            continue
        for target in missing_links(guide, git("show", ":" + guide), tracked):
            yield "Broken path in " + guide + ": " + json.dumps(target)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--base", default="origin/main", help="base revision, normally a merge base")
    parser.add_argument("--head", help="optional end revision for the size report only")
    args = parser.parse_args()
    revisions = [git("rev-parse", "--verify", "--end-of-options", ref + "^{commit}").strip()
                 for ref in (args.base, args.head) if ref]
    if not args.head:
        revisions.insert(0, "--cached")
    diff = list(changes(git("diff", "--no-ext-diff", "--no-textconv", "--numstat", "-z", "-M", *revisions, "--")))
    print(*report(diff), sep="\n")
    if not args.head and (git("ls-files", "-z", "--others", "--exclude-standard") or git("diff", "--name-only")):
        print("ADVICE: unstaged or untracked files excluded. Stage intended files and repeat before committing.")
    errors = list(index_errors())
    for error in errors:
        print("ERROR: " + error, file=sys.stderr)
    return int(bool(errors))


if __name__ == "__main__":
    sys.exit(main())
