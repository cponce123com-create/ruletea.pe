"""Record checked coverage and test results without assuming empty reports passed."""
import argparse
import json
from pathlib import Path
import xml.etree.ElementTree as ET

def coverage(path):
    root=ET.parse(path).getroot()
    result={}
    for counter in root.findall("counter"):
        covered=int(counter.attrib["covered"])
        missed=int(counter.attrib["missed"])
        if covered<0 or missed<0 or covered+missed==0:
            raise ValueError("Invalid coverage counter")
        kind=counter.attrib["type"]
        if kind in result:
            raise ValueError("Duplicate coverage counter")
        result[kind]={"covered":covered,"missed":missed,"ratio":covered/(covered+missed)}
    if "LINE" not in result or "BRANCH" not in result:
        raise ValueError("Missing line/branch coverage")
    return result

def tests(directory):
    result=dict(tests=0,failures=0,errors=0,skipped=0)
    paths=sorted(directory.glob("TEST-*.xml"))
    if not paths:
        raise ValueError("No test reports")
    for path in paths:
        suite=ET.parse(path).getroot()
        if suite.tag!="testsuite":
            raise ValueError("Unexpected test report")
        counts={key:int(suite.attrib[key]) for key in result}
        if any(value<0 for value in counts.values()) or counts["failures"]+counts["errors"]+counts["skipped"]>counts["tests"]:
            raise ValueError("Invalid test count")
        for key,value in counts.items():
            result[key]+=value
    if result["tests"]-result["skipped"]<=0 or result["failures"] or result["errors"]:
        raise ValueError("Tests failed or none executed")
    return result

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("--coverage",type=Path,required=True)
    parser.add_argument("--tests",type=Path,required=True)
    parser.add_argument("--output",type=Path,required=True)
    parser.add_argument("--summary",type=Path,required=True)
    args=parser.parse_args()
    report={"coreCoverage":coverage(args.coverage),"coreTests":tests(args.tests)}
    line=report["coreCoverage"]["LINE"]["ratio"]
    branch=report["coreCoverage"]["BRANCH"]["ratio"]
    if line<0.75 or branch<0.60:
        raise ValueError("Core coverage threshold failed")
    args.output.parent.mkdir(parents=True,exist_ok=True)
    args.output.write_text(json.dumps(report,indent=2)+"\n",encoding="utf-8")
    count=report["coreTests"]
    passed=count["tests"]-count["skipped"]
    message=f"Core: {passed} executed successfully; {count['skipped']} skipped. Lines {line:.1%}; branches {branch:.1%}.\n"
    print(message.strip())
    with args.summary.open("a",encoding="utf-8") as stream:
        stream.write("## Core quality evidence\n\n"+message)

if __name__ == "__main__":
    main()
