#!/usr/bin/env python3
"""Patch MockBukkit 26.1.2 registry data for the Paper 26.2 API.

MockBukkit has no 26.2 release yet. Paper API classes with registry-backed
static constants (GameEvent, Sound, ...) initialise ALL their constants, so a
single missing key in MockBukkit's keyed/<registry>.json aborts test boot.
This script diffs the 26.2 API constant keys against MockBukkit's data file
and writes a patched copy to src/test/resources/keyed/, which shadows the jar
copy on the test classpath.

Usage: patch_mockbukkit_registry.py <registry> <ApiClassPath> [template-json]
e.g.:  patch_mockbukkit_registry.py game_event org/bukkit/GameEvent.class
"""
import json, subprocess, sys, zipfile, glob, os, re

MBK_JAR = os.path.expanduser(
    "~/.m2/repository/org/mockbukkit/mockbukkit/mockbukkit-v26.1.2/4.113.4/mockbukkit-v26.1.2-4.113.4.jar")
PAPER_DIR = "/tmp/paperapi"  # unzipped paper-api 26.2 jar

def api_keys(class_path):
    """Extract string constants that look like registry keys from a class."""
    out = subprocess.run(["javap", "-c", os.path.join(PAPER_DIR, class_path)],
                         capture_output=True, text=True).stdout
    keys = set()
    for m in re.finditer(r"// String (\S+)$", out, re.M):
        s = m.group(1)
        # registry keys are lowercase [a-z0-9_./]
        if re.fullmatch(r"[a-z0-9_.\/]+", s) :
            keys.add(s)
    return keys

def main():
    registry, class_path = sys.argv[1], sys.argv[2]
    with zipfile.ZipFile(MBK_JAR) as zf:
        data = json.loads(zf.read(f"keyed/{registry}.json"))
    values = data["values"]
    existing = {v["key"] for v in values}
    template = dict(values[0])
    missing = sorted("minecraft:" + k for k in api_keys(class_path)
                     if "minecraft:" + k not in existing)
    # Some ldc strings are not keys (e.g. namespaces); filter obvious noise
    missing = [k for k in missing if not k.endswith(":minecraft")]
    for key in missing:
        entry = dict(template)
        entry["key"] = key
        values.append(entry)
    os.makedirs("src/test/resources/keyed", exist_ok=True)
    out = f"src/test/resources/keyed/{registry}.json"
    json.dump(data, open(out, "w"), indent=1)
    print(f"{registry}: +{len(missing)} entries -> {out}")
    for k in missing:
        print("  ", k)

if __name__ == "__main__":
    main()
