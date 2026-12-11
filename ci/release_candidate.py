"""Validate the exact APK identity before and after signing; no secrets handled here."""
import argparse
import hashlib
import json
import re
import shutil
import subprocess
from pathlib import Path

PACKAGE = "pe.ruletea.app"
MIN_SDK = 26
TARGET_SDK = 36
APK_NAME = "ruletea-release-unsigned.apk"

def sha256(path):
    with path.open("rb") as stream:
        return hashlib.file_digest(stream, "sha256").hexdigest()

def validate_revision(revision):
    if not re.fullmatch(r"[0-9a-f]{40}", revision):
        raise ValueError("Invalid commit SHA")

def gradle_identity(text):
    version = re.findall(r'^\s*versionName\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+)"\s*$', text, re.M)
    code = re.findall(r'^\s*versionCode\s*=\s*([1-9][0-9]*)\s*$', text, re.M)
    if len(version) != 1 or len(code) != 1:
        raise ValueError("Expected exactly one release versionName and versionCode")
    return {"package": PACKAGE, "versionName": version[0], "versionCode": int(code[0]),
            "minSdk": MIN_SDK, "targetSdk": TARGET_SDK}

def apk_identity(badging):
    package = re.search(r"^package: name='([^']+)' versionCode='([0-9]+)' versionName='([^']+)'", badging, re.M)
    minimum = re.search(r"^sdkVersion:'([0-9]+)'", badging, re.M)
    target = re.search(r"^targetSdkVersion:'([0-9]+)'", badging, re.M)
    if not package or not minimum or not target or re.search(r"^application-debuggable\b", badging, re.M):
        raise ValueError("Invalid or debuggable release APK")
    return {"package": package[1], "versionName": package[3], "versionCode": int(package[2]),
            "minSdk": int(minimum[1]), "targetSdk": int(target[1])}

def verify_identity(badging, expected):
    actual = apk_identity(badging)
    if actual != expected:
        raise ValueError("APK identity does not match the expected release")
    return actual

def normalize_digest(value):
    result = value.strip().replace(":", "").lower()
    if not re.fullmatch(r"[0-9a-f]{64}", result):
        raise ValueError("Expected SHA-256 certificate fingerprint")
    return result

def verify_signer(output, expected):
    digests = re.findall(r"^Signer #[0-9]+ certificate SHA-256 digest:\s*([0-9A-Fa-f:]+)\s*$", output, re.M)
    if len(digests) != 1 or normalize_digest(digests[0]) != normalize_digest(expected):
        raise ValueError("Release signer does not match the owner's certificate")
    return normalize_digest(digests[0])

def run(tools, name, *args):
    return subprocess.run([str(tools / name), *map(str, args)], check=True,
                          capture_output=True, text=True).stdout

def expected_identity(gradle):
    return gradle_identity(gradle.read_text(encoding="utf-8"))

def prepare(args):
    validate_revision(args.revision)
    identity = expected_identity(args.gradle)
    verify_identity(run(args.tools, "aapt", "dump", "badging", args.apk), identity)
    result = subprocess.run([str(args.tools / "apksigner"), "verify", str(args.apk)],
                            capture_output=True)
    if result.returncode == 0:
        raise ValueError("Release candidate must be unsigned")
    args.output.mkdir(parents=True, exist_ok=False)
    apk = args.output / APK_NAME
    shutil.copyfile(args.apk, apk)
    meta = {**identity, "revision": args.revision, "sha256": sha256(apk)}
    (args.output / "candidate.json").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")

def check(args):
    validate_revision(args.revision)
    meta = json.loads((args.candidate / "candidate.json").read_text(encoding="utf-8"))
    identity = expected_identity(args.gradle)
    apk = args.candidate / APK_NAME
    if meta != {**identity, "revision": args.revision, "sha256": sha256(apk)}:
        raise ValueError("Candidate revision, identity or checksum mismatch")
    verify_identity(run(args.tools, "aapt", "dump", "badging", apk), identity)

def signed(args):
    check(args)
    identity = expected_identity(args.gradle)
    verify_identity(run(args.tools, "aapt", "dump", "badging", args.apk), identity)
    fingerprint = verify_signer(run(args.tools, "apksigner", "verify", "--verbose", "--print-certs", args.apk), args.certificate)
    run(args.tools, "zipalign", "-c", "-P", "16", "4", args.apk)
    meta = {**identity, "revision": args.revision, "sha256": sha256(args.apk), "certificateSha256": fingerprint}
    (args.apk.parent / "release.json").write_text(json.dumps(meta, indent=2) + "\n", encoding="utf-8")
    (args.apk.parent / "SHA256SUMS").write_text(f"{meta['sha256']}  {args.apk.name}\n", encoding="utf-8")
    print("Signed release identity, certificate, alignment and SHA-256 verified.")

def main():
    parser = argparse.ArgumentParser()
    sub = parser.add_subparsers(dest="command", required=True)
    for name in ("prepare", "check", "signed"):
        action = sub.add_parser(name)
        action.add_argument("--gradle", type=Path, required=True)
        action.add_argument("--tools", type=Path, required=True)
        action.add_argument("--revision", required=True)
        if name != "prepare":
            action.add_argument("--candidate", type=Path, required=True)
        if name != "check":
            action.add_argument("--apk", type=Path, required=True)
        if name == "prepare":
            action.add_argument("--output", type=Path, required=True)
        if name == "signed":
            action.add_argument("--certificate", required=True)
    args = parser.parse_args()
    {"prepare": prepare, "check": check, "signed": signed}[args.command](args)

if __name__ == "__main__":
    main()
