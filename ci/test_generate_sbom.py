import json
import tempfile
import unittest
from pathlib import Path

from generate_sbom import coordinates_from, generate, create_bom, purl

class SbomTest(unittest.TestCase):
    def test_inventory_is_deterministic_and_runtime_does_not_include_test_only_tools(self):
        with tempfile.TemporaryDirectory() as directory:
            path = Path(directory)
            (path / "resolved-dependencies.tsv").write_text("g\tb\t2.0\ng\ta\t1.0\ng\ta\t1.0\n", encoding="utf-8")
            (path / "resolved-dependency-scopes.tsv").write_text(
                "g\ta\t1.0\truntime-release\t:app\treleaseRuntimeClasspath\tproject :app\n"
                "g\ta\t1.0\tandroid-test\t:app\tdebugAndroidTestRuntimeClasspath\tproject :app\n"
                "g\tb\t2.0\tjvm-test\t:core:engine\ttestRuntimeClasspath\tproject :core:engine\n", encoding="utf-8")
            self.assertEqual((2, 1), generate(path, "0.16.0", "a"*40))
            file = path / "sbom-all.cdx.json"
            first = file.read_bytes()
            self.assertEqual((2, 1), generate(path, "0.16.0", "a"*40))
            self.assertEqual(first, file.read_bytes())
            all_bom = json.loads(first)
            runtime = json.loads((path / "sbom-release-runtime.cdx.json").read_text())
            self.assertEqual("CycloneDX", runtime["bomFormat"])
            self.assertEqual("1.6", runtime["specVersion"])
            self.assertEqual(["pkg:maven/g/a@1.0"], [x["purl"] for x in runtime["components"]])
            self.assertEqual(["android-test", "runtime-release"], [x["value"] for x in all_bom["components"][0]["properties"] if x["name"]=="ruletea:scope"])
            self.assertNotIn("dependencies", all_bom)

    def test_missing_provenance_and_empty_inventory_fail_closed(self):
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)
            inventory=path / "resolved-dependencies.tsv"
            inventory.write_text("", encoding="utf-8")
            with self.assertRaises(ValueError):
                coordinates_from(inventory)
            inventory.write_text("g\ta\t1.0\n", encoding="utf-8")
            (path / "resolved-dependency-scopes.tsv").write_text("", encoding="utf-8")
            with self.assertRaises(ValueError):
                generate(path,"0.16.0","a"*40)
            with self.assertRaises(ValueError):
                create_bom([("g","a","1.0")],{("g","a","1.0"):{("jvm-test",":core:engine","testRuntimeClasspath","root")}},"0.16.0","a"*40,True)

    def test_purl_encoding_and_version_validation(self):
        self.assertEqual("pkg:maven/org.demo/lib@1.0%2Bbuild",purl(("org.demo","lib","1.0+build")))
        with self.assertRaises(ValueError):
            create_bom([],{},"bad","a"*40)
        with self.assertRaises(ValueError):
            create_bom([],{},"0.16.0","bad")

if __name__ == "__main__":
    unittest.main()
