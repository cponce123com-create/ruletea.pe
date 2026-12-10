"""Reject new broad permissions and unexpected exported release components."""
import sys
import xml.etree.ElementTree as ET

ANDROID = "{http://schemas.android.com/apk/res/android}"
PACKAGE = "pe.ruletea.app"
def attr(node, name, default=None):
    return node.get(ANDROID+name, default)

def validate(path):
    root=ET.parse(path).getroot()
    app=root.find("application")
    if app is None:
        raise ValueError("Missing application")
    if attr(app,"allowBackup")!="false" or attr(app,"usesCleartextTraffic")!="false":
        raise ValueError("Backup/cleartext policy is missing")
    if attr(app,"debuggable")=="true":
        raise ValueError("Release application is debuggable")
    if not attr(app,"dataExtractionRules"):
        raise ValueError("Missing data extraction rules")
    allowed_permission=PACKAGE+".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION"
    allowed_permissions={allowed_permission,"android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE"}
    seen_permissions=set()
    for node in root:
        if not node.tag.startswith("uses-permission"):
            continue
        name=attr(node,"name")
        if name not in allowed_permissions or name in seen_permissions:
            raise ValueError("Unexpected or duplicate permission: "+str(name))
        seen_permissions.add(name)
    if not {"android.permission.INTERNET","android.permission.ACCESS_NETWORK_STATE"}<=seen_permissions:
        raise ValueError("Missing required local control permissions")
    signature=root.findall("permission")
    if any(attr(node,"name")!=allowed_permission or attr(node,"protectionLevel")!="signature" for node in signature):
        raise ValueError("Unexpected declared permission")
    launchers=[]
    for node in app:
        if node.tag not in {"activity","activity-alias","receiver","service","provider"}:
            continue
        name=attr(node,"name","")
        exported=attr(node,"exported")
        if exported is None and node.find("intent-filter") is not None:
            raise ValueError("Implicit export: "+name)
        if node.tag=="activity" and name in {".MainActivity",PACKAGE+".MainActivity"}:
            if exported!="true":
                raise ValueError("Launcher is not exported")
            launchers.append(name)
        elif exported=="true":
            # AndroidX profile installer receiver is restricted to privileged DUMP callers.
            if not (node.tag=="receiver" and name=="androidx.profileinstaller.ProfileInstallReceiver" and attr(node,"permission")=="android.permission.DUMP"):
                raise ValueError("Unexpected exported component: "+name)
    if len(launchers)!=1:
        raise ValueError("Expected exactly one MainActivity")

if __name__=="__main__":
    for filename in sys.argv[1:]:
        validate(filename)
        print("Manifest policy OK: "+filename)
