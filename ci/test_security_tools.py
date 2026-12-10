import tempfile
import unittest
from pathlib import Path
from scan_dependencies import scan, read_scopes, classify
from check_manifest import validate

class SecurityToolsTest(unittest.TestCase):
    def test_osv_pagination_and_duplicates(self):
        calls=[]
        def fetch(queries):
            calls.append(queries)
            if len(calls)==1:
                return [{"vulns":[{"id":"OSV-test"}],"next_page_token":"next"}]
            return [{"vulns":[{"id":"OSV-test"},{"id":"OSV-other"}]}]
        item=("example","module","1.0")
        self.assertEqual(scan([item,item],fetch),[(*item,"OSV-other"),(*item,"OSV-test")])
        self.assertEqual(calls[1][0]["page_token"],"next")
    def test_scoped_classification_keeps_all_origins(self):
        item=("example","lib","1")
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"scopes.tsv"
            path.write_text("example\tlib\t1\tbuild-tool\t:\tclasspath\tplugin\n"
                            "example\tlib\t1\truntime-release\t:app\treleaseRuntimeClasspath\tparent\n")
            scopes=read_scopes(path,[item])
            result=classify([(*item,"GHSA-test")],scopes,{"GHSA-test":{"severity":"HIGH","cvss":[],"metadata_available":True}})
            self.assertEqual(result[0]["severity"],"HIGH")
            self.assertEqual(classify([(*item,"GHSA-other")],scopes)[0]["severity"],"UNKNOWN")
            self.assertEqual(result[0]["scopes"],["build-tool","runtime-release"])
            self.assertEqual(len(result[0]["origins"]),2)
            with self.assertRaises(ValueError):
                read_scopes(path,[item,("missing","lib","2")])
    def test_empty_inventory_fails(self):
        with self.assertRaises(ValueError):
            scan([],lambda _: [])
    def test_manifest_rejects_unapproved_network_permission(self):
        manifest=Path("app/src/main/AndroidManifest.xml").read_text()
        validate("app/src/main/AndroidManifest.xml")
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"AndroidManifest.xml"
            path.write_text(manifest.replace("<application","<uses-permission android:name=\"android.permission.CHANGE_WIFI_STATE\"/><application",1))
            with self.assertRaises(ValueError):
                validate(path)

if __name__=="__main__":
    unittest.main()
