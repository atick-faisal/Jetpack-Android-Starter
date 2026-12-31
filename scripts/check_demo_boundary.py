"""Fail when a test or a doc uses demo code without being listed in demo_boundary.toml."""

from fnmatch import fnmatchcase
from pathlib import Path
import re
import subprocess
import tomllib

BOUNDARY = "scripts/demo_boundary.toml"
RULE = """\
Demo code may appear in tests and docs only as a worked example of a template pattern. The demo's
own behaviour gets no tests and no docs. Nothing that survives deleting the demo may depend on it."""
# Any test source set: src/test, src/testDebug, src/androidTest, ...
TEST_SOURCE = re.compile(r"(^|/)src/(test|\w+Test)\w*/.+\.(kt|java)$")


def check(files, root, boundary):
    """Return one error for each of the files, given relative to root, that breaks the rule."""
    demo_type = re.compile(rf"\b(?:{'|'.join(map(re.escape, boundary['types']))})\b")

    def listed(file, key):
        return any(fnmatchcase(file, pattern) for pattern in boundary[key])

    errors = []
    for file in files:
        is_test = bool(TEST_SOURCE.search(file))
        if not (is_test or file.endswith(".md")) or listed(file, "allowed"):
            continue
        if is_test and listed(file, "paths"):
            errors.append(f"{file}: tests demo code")
            continue
        names = sorted(set(demo_type.findall((root / file).read_text(encoding="utf-8"))))
        if names:
            errors.append(f"{file}: names demo code ({', '.join(names)})")
    return errors


def main():
    root = Path.cwd()
    if not (root / BOUNDARY).exists():
        # An adopter deletes the list together with the demo.
        print(f"No {BOUNDARY}, so there is no demo code to check")
        return
    boundary = tomllib.loads((root / BOUNDARY).read_text(encoding="utf-8"))
    # Include new files before they are staged, so the check fails before the commit.
    output = subprocess.check_output(
        ["git", "ls-files", "-z", "--cached", "--others", "--exclude-standard"], text=True
    )
    files = sorted({name for name in output.split("\0") if name and (root / name).is_file()})
    errors = check(files, root, boundary)
    for error in errors:
        print(error)
    if errors:
        print(f"\n{RULE}\n")
        print(f"Use template code instead. If the file really shows a pattern, add it to {BOUNDARY}.")
    print(f"Checked the demo boundary; {len(errors)} errors")
    raise SystemExit(bool(errors))


if __name__ == "__main__":
    main()
