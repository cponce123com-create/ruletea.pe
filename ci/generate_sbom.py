"""Generate scoped CycloneDX 1.6 component inventories from Gradle resolution.
No extra Python packages, no network, no invented dependency graph or licenses.
"""
import argparse
import json
import re
from pathlib import Path
from urllib.parse import quote

from scan_dependencies import read_scopes

def coordinates_from(path):
    items = set()
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = tuple(line.split("\t"))
        if len(parts) != 3 or not all(parts) or any(
            not re.fullmatch(r"[A-Za-z0-9_.+~-]+", part) for part in parts
        ):
            raise ValueError("Invalid Maven coordinate")
        items.add(parts)
    if not items:
        raise ValueError("Empty Maven inventory")
    return sorted(items)

def purl(coordinate):
    group, artifact, version = coordinate
    return "pkg:maven/" + quote(group, safe="") + "/" + quote(artifact, safe="") + "@" + quote(version, safe="")

def create_bom(coordinates, scopes, version, revision, release_only=False):
    if not re.fullmatch(r"[0-9]+\.[0-9]+\.[0-9]+(?:[-+][A-Za-z0-9.-]+)?", version):
        raise ValueError("Invalid app version")
    if not re.fullmatch(r"[a-f0-9]{40}", revision):
        raise ValueError("Invalid source revision")
    components = []
    for coordinate in sorted(set(coordinates)):
        origins = sorted(scopes[coordinate])
        if release_only:
            origins = [origin for origin in origins if origin[0] == "runtime-release"]
        if not origins:
            continue
        group, name, selected_version = coordinate
        reference = purl(coordinate)
        properties = [{"name": "ruletea:scope", "value": scope}
                      for scope in sorted({origin[0] for origin in origins})]
        properties += [{"name": "ruletea:configuration", "value": project + ":" + configuration}
                       for project, configuration in sorted({(origin[1], origin[2]) for origin in origins})]
        components.append({"type": "library", "bom-ref": reference, "group": group,
                           "name": name, "version": selected_version, "purl": reference,
                           "properties": properties})
    if not components:
        raise ValueError("Empty SBOM scope")
    if len({item["bom-ref"] for item in components}) != len(components):
        raise ValueError("Duplicate SBOM reference")
    return {
        "$schema": "https://cyclonedx.org/schema/bom-1.6.schema.json",
        "bomFormat": "CycloneDX", "specVersion": "1.6", "version": 1,
        "metadata": {
            "component": {"type": "application", "name": "Ruletea.pe", "version": version},
            "properties": [
                {"name": "ruletea:source-revision", "value": revision},
                {"name": "ruletea:inventory-scope", "value": "release-runtime" if release_only else "all-inspected-maven"},
                {"name": "ruletea:limitations", "value": "Resolved Maven coordinates only; no APK file analysis, licenses, artifact hashes or complete dependency topology."}
            ]
        },
        "components": components
    }

def generate(directory, version, revision):
    coordinates = coordinates_from(directory / "resolved-dependencies.tsv")
    scopes = read_scopes(directory / "resolved-dependency-scopes.tsv", coordinates)
    all_bom = create_bom(coordinates, scopes, version, revision)
    runtime_bom = create_bom(coordinates, scopes, version, revision, release_only=True)
    for filename, bom in (("sbom-all.cdx.json", all_bom), ("sbom-release-runtime.cdx.json", runtime_bom)):
        (directory / filename).write_text(json.dumps(bom, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
        print(filename + ": " + str(len(bom["components"])) + " resolved components")
    return len(all_bom["components"]), len(runtime_bom["components"])

def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("directory", type=Path)
    parser.add_argument("--version", required=True)
    parser.add_argument("--revision", required=True)
    args = parser.parse_args()
    generate(args.directory, args.version, args.revision)

if __name__ == "__main__":
    main()
