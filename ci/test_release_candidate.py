import json
import tempfile
import unittest
from pathlib import Path
from types import SimpleNamespace
from unittest.mock import patch
from release_candidate import (APK_NAME, apk_identity, check, gradle_identity,
                               sha256, signed, validate_revision, verify_identity, verify_signer)

class ReleaseCandidateTest(unittest.TestCase):
    def setUp(self):
        self.expected = gradle_identity('    versionName = "0.17.0"\n    versionCode = 19\n')
        self.badging = ("package: name='pe.ruletea.app' versionCode='19' versionName='0.17.0' platformBuildVersionName='16'\n"
                        "sdkVersion:'26'\ntargetSdkVersion:'36'\n")
    def test_identity(self):
        self.assertEqual(self.expected, verify_identity(self.badging, self.expected))
        for data in (self.badging.replace("pe.ruletea.app", "other.app"),
                     self.badging.replace("versionCode='19'", "versionCode='18'"),
                     self.badging.replace("targetSdkVersion:'36'", "targetSdkVersion:'35'"),
                     self.badging.replace("sdkVersion:'26'", "sdkVersion:'25'")):
            with self.assertRaises(ValueError):
                verify_identity(data, self.expected)
        with self.assertRaises(ValueError):
            apk_identity(self.badging + "application-debuggable\n")
        with self.assertRaises(ValueError):
            gradle_identity('versionName = "0.17.0"\nversionName = "0.18.0"\nversionCode = 19')
    def test_signer(self):
        digest = "ab" * 32
        output = "Signer #1 certificate SHA-256 digest: " + digest + "\n"
        self.assertEqual(digest, verify_signer(output, ":".join(["AB"] * 32)))
        for invalid in ("", "00" * 32, "abc"):
            with self.assertRaises(ValueError):
                verify_signer(output, invalid)
        with self.assertRaises(ValueError):
            verify_signer(output + "Signer #2 certificate SHA-256 digest: " + digest + "\n", digest)
    def test_revision(self):
        validate_revision("a" * 40)
        with self.assertRaises(ValueError):
            validate_revision("main")

    def test_v1_candidate_binds_version_commit_and_apk_bytes(self):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            gradle = root / "build.gradle.kts"
            gradle.write_text('versionName = "1.0.0"\nversionCode = 28\n', encoding="utf-8")
            candidate = root / "candidate"
            candidate.mkdir()
            apk = candidate / APK_NAME
            apk.write_bytes(b"test unsigned APK bytes")
            revision = "b" * 40
            identity = gradle_identity(gradle.read_text(encoding="utf-8"))
            meta = {**identity, "revision": revision, "sha256": sha256(apk)}
            metadata = candidate / "candidate.json"
            metadata.write_text(json.dumps(meta), encoding="utf-8")
            badging = (self.badging.replace("versionCode='19'", "versionCode='28'")
                       .replace("versionName='0.17.0'", "versionName='1.0.0'"))
            args = SimpleNamespace(candidate=candidate, gradle=gradle,
                                   revision=revision, tools=root)
            with patch("release_candidate.run", return_value=badging) as tool:
                check(args)
                tool.assert_called_once_with(root, "aapt", "dump", "badging", apk)
                for changed in ({"revision": "c" * 40}, {"versionName": "0.24.0"},
                                {"versionCode": 27}, {"sha256": "0" * 64}):
                    metadata.write_text(json.dumps({**meta, **changed}), encoding="utf-8")
                    with self.assertRaises(ValueError):
                        check(args)
                metadata.write_text(json.dumps(meta), encoding="utf-8")
                apk.write_bytes(b"altered candidate")
                with self.assertRaises(ValueError):
                    check(args)
                apk.write_bytes(b"test unsigned APK bytes")
            with patch("release_candidate.run", return_value=self.badging):
                with self.assertRaises(ValueError):
                    check(args)

    def test_v1_signed_evidence_only_after_certificate_and_alignment(self):
        with tempfile.TemporaryDirectory() as root:
            root = Path(root)
            gradle = root / "build.gradle.kts"
            gradle.write_text('versionName = "1.0.0"\nversionCode = 28\n', encoding="utf-8")
            candidate = root / "candidate"
            candidate.mkdir()
            unsigned = candidate / APK_NAME
            unsigned.write_bytes(b"test candidate")
            revision = "d" * 40
            identity = gradle_identity(gradle.read_text(encoding="utf-8"))
            (candidate / "candidate.json").write_text(
                json.dumps({**identity, "revision": revision, "sha256": sha256(unsigned)}),
                encoding="utf-8")
            output = root / "signed"
            output.mkdir()
            apk = output / "Ruletea.pe-v1.0.0.apk"
            apk.write_bytes(b"test signed APK bytes")
            certificate = "ab" * 32
            args = SimpleNamespace(candidate=candidate, gradle=gradle,
                                   revision=revision, tools=root, apk=apk,
                                   certificate=certificate)
            badging = (self.badging.replace("versionCode='19'", "versionCode='28'")
                       .replace("versionName='0.17.0'", "versionName='1.0.0'"))
            valid_signer = "Signer #1 certificate SHA-256 digest: " + certificate + "\n"
            with patch("release_candidate.run", side_effect=[
                    badging, badging, "Signer #1 certificate SHA-256 digest: " + "00" * 32]):
                with self.assertRaises(ValueError):
                    signed(args)
            self.assertFalse((output / "release.json").exists())
            self.assertFalse((output / "SHA256SUMS").exists())
            with patch("release_candidate.run", side_effect=[
                    badging, badging, valid_signer, RuntimeError("alignment failed")]):
                with self.assertRaises(RuntimeError):
                    signed(args)
            self.assertFalse((output / "release.json").exists())
            self.assertFalse((output / "SHA256SUMS").exists())
            with patch("release_candidate.run", side_effect=[
                    badging, badging, valid_signer, ""]) as tool:
                signed(args)
                tool.assert_called_with(root, "zipalign", "-c", "-P", "16", "4", apk)
            self.assertEqual({**identity, "revision": revision, "sha256": sha256(apk),
                              "certificateSha256": certificate},
                             json.loads((output / "release.json").read_text(encoding="utf-8")))
            self.assertEqual(f"{sha256(apk)}  {apk.name}\n",
                             (output / "SHA256SUMS").read_text(encoding="utf-8"))
