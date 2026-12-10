"""Require immutable SHA pins for external actions in repository workflows."""
import re
import sys
from pathlib import Path

USES = re.compile(r"^\s*(?:-\s*)?uses:\s*(.*?)\s*(?:#.*)?$")
PINNED = re.compile(r"[A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_./-]+)?@[a-f0-9]{40}")

def validate_text(text):
    count = 0
    for line in text.splitlines():
        match = USES.match(line)
        if not match:
            continue
        value = match.group(1).strip().strip("'\"")
        if not PINNED.fullmatch(value):
            raise ValueError("Workflow uses a non-SHA-pinned or unsupported action reference")
        count += 1
    return count

def main():
    paths = sorted(Path(".github/workflows").glob("*.y*ml"))
    if not paths:
        raise ValueError("No workflows found")
    total = sum(validate_text(path.read_text(encoding="utf-8")) for path in paths)
    if not total:
        raise ValueError("No action references found")
    print(f"Verified {total} immutable action references across {len(paths)} workflows")
    return 0

if __name__ == "__main__":
    sys.exit(main())
