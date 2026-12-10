"""Query OSV for Gradle's resolved Maven coordinates. No application data is sent."""
import json
import sys
import time
import urllib.error
import urllib.request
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

def main():
    coordinates=[]
    for line in Path(sys.argv[1]).read_text(encoding="utf-8").splitlines():
        parts=line.split("\t")
        if len(parts)!=3 or not all(parts):
            raise ValueError("Malformed Gradle inventory")
        coordinates.append(tuple(parts))
    findings=scan(coordinates)
    print(f"Scanned {len(set(coordinates))} resolved Maven coordinates")
    for group, artifact, version, osv in findings:
        print(f"{group}:{artifact}:{version} {osv}")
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
