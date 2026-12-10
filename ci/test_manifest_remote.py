import tempfile
import unittest
from pathlib import Path
from check_manifest import validate

class RemoteManifestTest(unittest.TestCase):
    def manifest(self, permission="", extra=""):
        return f'''<manifest xmlns:android="http://schemas.android.com/apk/res/android" package="pe.ruletea.app">
        <uses-permission android:name="android.permission.INTERNET"/>
        <uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>
        {permission}
        <application android:allowBackup="false" android:usesCleartextTraffic="false" android:dataExtractionRules="@xml/data_extraction_rules">
        <activity android:name=".MainActivity" android:exported="true"/>
        {extra}
        </application></manifest>'''
    def check(self, text):
        with tempfile.TemporaryDirectory() as directory:
            path=Path(directory)/"AndroidManifest.xml"
            path.write_text(text,encoding="utf-8")
            validate(path)
    def test_only_local_network_permissions_added(self):
        self.check(self.manifest())
        for name in ("ACCESS_FINE_LOCATION","ACCESS_COARSE_LOCATION","CAMERA","READ_EXTERNAL_STORAGE","NEARBY_WIFI_DEVICES","CHANGE_WIFI_STATE","INTERNET"):
            with self.subTest(name=name),self.assertRaises(ValueError):
                self.check(self.manifest(f'<uses-permission android:name="android.permission.{name}"/>'))
        with self.assertRaises(ValueError):
            self.check(self.manifest().replace('<uses-permission android:name="android.permission.ACCESS_NETWORK_STATE"/>',""))
    def test_no_exported_network_component_or_cleartext(self):
        with self.assertRaises(ValueError):
            self.check(self.manifest(extra='<service android:name=".RemoteService" android:exported="true"/>'))
        with self.assertRaises(ValueError):
            self.check(self.manifest().replace('usesCleartextTraffic="false"','usesCleartextTraffic="true"'))
