import unittest
from release_candidate import gradle_identity, apk_identity, verify_identity, verify_signer, validate_revision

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
