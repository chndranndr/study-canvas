"""Prepare the Android version for a manual GitHub release."""
import re
import sys
from pathlib import Path


def bump(source, latest, kind):
    name = re.search(r'(?m)^        versionName = "(\d+)\.(\d+)\.(\d+)"$', source)
    code = re.search(r"(?m)^        versionCode = (\d+)$", source)
    if not name or not code or latest != "v" + ".".join(name.groups()):
        raise ValueError("Gradle must match the latest published release before bumping")
    parts = list(map(int, name.groups()))
    index = ("major", "minor", "patch").index(kind)
    parts[index] += 1
    parts[index + 1:] = [0] * (2 - index)
    version = ".".join(map(str, parts))
    number = int(code[1]) + 1
    updated = source.replace(name[0], f'        versionName = "{version}"')
    return updated.replace(code[0], f"        versionCode = {number}"), version, number


if __name__ == "__main__":
    path = Path("android/app/build.gradle.kts")
    updated, version, number = bump(path.read_text(), sys.argv[1], sys.argv[2])
    path.write_text(updated)
    print(f"NEXT_VERSION={version}")
    print(f"NEXT_CODE={number}")
