"""Audit both merged and binary APK manifests. Run from repository root."""

import os
from pathlib import Path
import re
import subprocess
import xml.etree.ElementTree as ET
from zipfile import ZipFile

ANDROID = "{http://schemas.android.com/apk/res/android}"
AAPT = Path(os.environ.get("ANDROID_HOME", "")) / "build-tools/35.0.0/aapt2"
APKS = {
    "debug": Path("app/build/outputs/apk/debug/app-debug.apk"),
    "release": Path("app/build/outputs/apk/release/app-release-unsigned.apk")
}


def require(condition, reason):
    if not condition:
        raise ValueError(reason)


def verify_manifest(root, package):
    require(root.get("package") == package, "Wrong application ID")
    for item in root:
        if item.tag.startswith("uses-permission"):
            name = item.get(ANDROID + "name")
            require(name == package + ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION", f"Unexpected permission {name}")
    app = root.find("application")
    for key in ["allowBackup", "usesCleartextTraffic"]:
        require(app.get(ANDROID + key) == "false", key)
    for key in ["fullBackupContent", "dataExtractionRules"]:
        require(app.get(ANDROID + key), key)
    for component in app:
        if component.get(ANDROID + "exported") == "true":
            name = component.get(ANDROID + "name")
            if name == "androidx.profileinstaller.ProfileInstallReceiver":
                require(component.get(ANDROID + "permission") == "android.permission.DUMP", "Unsafe profile receiver")
            else:
                require(name == "ro.drivingcoach.MainActivity", f"Unexpected exported component {name}")


def check_apk(variant, apk):
    package = "ro.drivingcoach" + (".debug" if variant == "debug" else "")
    base = Path("app/build/intermediates/merged_manifests") / variant
    (merged,) = base.glob("*/AndroidManifest.xml")
    verify_manifest(ET.parse(merged).getroot(), package)
    tree = subprocess.check_output([AAPT, "dump", "xmltree", apk, "--file", "AndroidManifest.xml"], text=True)
    require(f'package="{package}"' in tree, "Packaged ID mismatch")
    require("android.permission.INTERNET" not in tree, "Network permission")
    require(re.search(r":allowBackup\([^)]+\)=false", tree), "Backup allowed")
    require(re.search(r":usesCleartextTraffic\([^)]+\)=false", tree), "Cleartext enabled")
    require(tree.count("E: uses-permission") == 1, "Unexpected APK permissions")
    with ZipFile(apk) as archive:
        for path in archive.namelist():
            require(not path.lower().endswith((".jks", ".keystore", ".p12", ".pem", ".key", ".db", ".csv")),
                    f"Forbidden APK member {path}")
    print(f"{variant}: offline manifest and APK checked")


if __name__ == "__main__":
    for variant, apk in APKS.items():
        check_apk(variant, apk)
