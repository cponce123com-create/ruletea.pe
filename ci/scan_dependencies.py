"""Query OSV for Gradle's resolved Maven coordinates. No application data is sent."""
import json
import sys
import time
import urllib.error
import urllib.request
import urllib.parse
from concurrent.futures import ThreadPoolExecutor
from pathlib import Path

URL = "https://api.osv.dev/v1/querybatch"

def query_batch(queries):
    payload = json.dumps({"queries": queries}).encode("utf-8")
    request = urllib.request.Request(URL, data=payload, headers={"Content-Type": "application/json"})
    for attempt in range(3):
        try:
            with urllib.request.urlopen(request, timeout=45) as response:
                result = json.load(response)
            values = result["results"]
            if not isinstance(values, list) or len(values) != len(queries):
                raise ValueError("Unexpected OSV result shape")
            return values
        except (urllib.error.URLError, TimeoutError):
            if attempt == 2:
                raise
            time.sleep(5 * (attempt + 1))
    raise RuntimeError("OSV request failed")

def scan(coordinates, fetch=query_batch):
    findings = set()
    pending = [(item, {"package": {"ecosystem": "Maven", "name": item[0]+":"+item[1]}, "version": item[2]}) for item in sorted(set(coordinates))]
    if not pending:
        raise ValueError("Empty dependency inventory")
    for _ in range(20):
        followup = []
        for start in range(0, len(pending), 100):
            batch = pending[start:start+100]
            results = fetch([query for _, query in batch])
            if len(results) != len(batch):
                raise ValueError("Invalid OSV result count")
            for (item, query), result in zip(batch, results):
                for vulnerability in result.get("vulns", []):
                    findings.add((*item, vulnerability["id"]))
                token = result.get("next_page_token")
                if token:
                    followup.append((item, {**query, "page_token": token}))
        if not followup:
            return sorted(findings)
        pending = followup
    raise ValueError("OSV pagination limit exceeded")

def read_scopes(path, coordinates):
    scope_map = {}
    allowed = {"runtime-debug", "runtime-release", "android-test", "jvm-runtime", "jvm-test", "build-tool"}
    for line in path.read_text(encoding="utf-8").splitlines():
        parts = line.split("\t")
        if len(parts) != 7 or not all(parts) or parts[3] not in allowed:
            raise ValueError("Malformed dependency graph")
        scope_map.setdefault(tuple(parts[:3]), set()).add(tuple(parts[3:]))
    if set(scope_map) != set(coordinates):
        raise ValueError("Incomplete dependency provenance")
    return scope_map

def advisory_metadata(advisory):
    url = "https://api.osv.dev/v1/vulns/" + urllib.parse.quote(advisory, safe="")
    try:
        with urllib.request.urlopen(url, timeout=15) as response:
            value = json.load(response)
        if value.get("id") != advisory:
            raise ValueError("Unexpected advisory identity")
        severity = str(value.get("database_specific", {}).get("severity", "UNKNOWN")).upper()
        if severity == "MEDIUM":
            severity = "MODERATE"
        if severity not in {"LOW","MODERATE","HIGH","CRITICAL"}:
            severity = "UNKNOWN"
        return {"severity": severity, "cvss": value.get("severity", []), "metadata_available": True}
    except (OSError, ValueError, TypeError, AttributeError):
        # Severity enriches triage only. An unavailable detail never suppresses a finding.
        return {"severity": "UNKNOWN", "cvss": [], "metadata_available": False}

def classify(findings, scopes, metadata=None):
    metadata = metadata or {}
    report = []
    for group, artifact, version, advisory in findings:
        origins = sorted(scopes[(group, artifact, version)])
        report.append({
            "coordinate": f"{group}:{artifact}:{version}",
            "advisory": advisory,
            **metadata.get(advisory, {"severity": "UNKNOWN", "cvss": [], "metadata_available": False}),
            "scopes": sorted({origin[0] for origin in origins}),
            "origins": [dict(zip(("scope","project","configuration","requested_by"), origin)) for origin in origins]
        })
    return report

def main():
    coordinates=[]
    for line in Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
        parts=line.split("\t")
        if len(parts)!=3 or not all(parts):
            raise ValueError("Malformed Gradle inventory")
        coordinates.append(tuple(parts))
    inventory = Path(sys.argv[1])
    scopes = read_scopes(inventory.with_name("resolved-dependency-scopes.tsv"), coordinates)
    findings=scan(coordinates)
    ids=sorted({item[3] for item in findings})
    with ThreadPoolExecutor(max_workers=6) as pool:
        metadata=dict(zip(ids,pool.map(advisory_metadata,ids)))
    report=classify(findings, scopes,metadata)
    inventory.with_name("dependency-findings.json").write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    print(f"Scanned {len(set(coordinates))} resolved Maven coordinates")
    for item in report:
        print(f'{item["coordinate"]} {item["advisory"]} {item["severity"]} [{", ".join(item["scopes"])}]')
    if findings:
        print(f"OSV found {len(findings)} dependency/advisory matches; review and remediate.")
        return 1
    print("No known OSV matches in this inventory.")
    return 0

if __name__=="__main__":
    try:
        sys.exit(main())
    except (OSError, ValueError, KeyError, TypeError, RuntimeError):
        print("Dependency scan unavailable or invalid; no clean result can be asserted.", file=sys.stderr)
        sys.exit(2)
