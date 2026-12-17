import unittest
import xml.etree.ElementTree as ET
from unittest.mock import patch

from architecture import verify_graph, verify_source, DOMAIN, APPLICATION, REPLAY, EDGES
from offline import ANDROID, verify_manifest


def module(*targets, resolved=()):
    return {"declared": [{"target": t, "name": t, "config": "implementation", "version": None}
                         for t in targets], "resolved": list(resolved)}


class ArchitectureTest(unittest.TestCase):
    def test_allowed(self):
        verify_graph({DOMAIN: module(), APPLICATION: module(DOMAIN)})
        verify_source(APPLICATION, "import ro.drivingcoach.core.domain.Signal")

    def test_forbidden_edges(self):
        for target in [":data:storage", REPLAY]:
            with self.subTest(target=target), self.assertRaisesRegex(ValueError, "forbidden edge"):
                verify_graph({":feature:trip": module(target)})
        with self.assertRaisesRegex(ValueError, "transitive"):
            verify_graph({APPLICATION: module(resolved=[":data:obd"])})
        graph = {APPLICATION: module(DOMAIN)}
        graph[APPLICATION]["declared"][0]["version"] = "1.+"
        with self.assertRaisesRegex(ValueError, "unpinned"):
            verify_graph(graph)

    def test_cycle_even_if_rules_are_relaxed(self):
        with patch.dict(EDGES, {DOMAIN: {APPLICATION}}), self.assertRaisesRegex(ValueError, "cycle"):
            verify_graph({APPLICATION: module(DOMAIN), DOMAIN: module(APPLICATION)})

    def test_only_checked_classic_transport(self):
        for source in ["import android.bluetooth.BluetoothSocket", "wire.write(frame)", "radio.startDiscovery()"]:
            with self.assertRaises(ValueError):
                verify_source(":data:obd", source, "PollScheduler.kt")
        with self.assertRaises(ValueError):
            verify_source(":data:obd", "radio.cancelDiscovery()", "ClassicSocket.kt")

    def test_imports_and_qualified_access(self):
        for source in ["import androidx.room.Dao as Local", "android.bluetooth.BluetoothSocket()",
                       "val db = ro.drivingcoach.data.storage.TripDao()"]:
            with self.subTest(source=source), self.assertRaises(ValueError):
                verify_source(":feature:garage", source)
        with self.assertRaises(ValueError):
            verify_source(DOMAIN, "import android.os.Bundle")


class OfflineTest(unittest.TestCase):
    def setUp(self):
        self.root = ET.parse("app/src/main/AndroidManifest.xml").getroot()
        self.root.set("package", "ro.drivingcoach")
        verify_manifest(self.root, "ro.drivingcoach")

    def test_forbidden_permission(self):
        ET.SubElement(self.root, "uses-permission", {ANDROID + "name": "android.permission.INTERNET"})
        with self.assertRaisesRegex(ValueError, "Unexpected permission"):
            verify_manifest(self.root, "ro.drivingcoach")

    def test_no_discovery_or_unbounded_legacy_bluetooth(self):
        for name in ("BLUETOOTH_SCAN", "BLUETOOTH_ADMIN", "BLUETOOTH", "ACCESS_FINE_LOCATION"):
            item = ET.SubElement(self.root, "uses-permission", {ANDROID + "name": "android.permission." + name})
            with self.assertRaises(ValueError):
                verify_manifest(self.root, "ro.drivingcoach")
            self.root.remove(item)

    def test_backup(self):
        self.root.find("application").set(ANDROID + "allowBackup", "true")
        with self.assertRaisesRegex(ValueError, "allowBackup"):
            verify_manifest(self.root, "ro.drivingcoach")

    def test_exported_service(self):
        ET.SubElement(self.root.find("application"), "service", {ANDROID + "exported": "true"})
        with self.assertRaisesRegex(ValueError, "Unexpected exported"):
            verify_manifest(self.root, "ro.drivingcoach")

class ResourceTest(unittest.TestCase):
    def test_romanian_covers_all_display_strings(self):
        def keys(folder):
            root = ET.parse(f"app/src/main/res/{folder}/strings.xml").getroot()
            return {node.get("name") for node in root
                    if node.get("translatable") != "false" and (node.text or "").strip()}

        self.assertEqual(keys("values"), keys("values-ro"))

    def test_backup_excludes_user_data_for_both_android_generations(self):
        directory = "app/src/main/res/xml/"
        legacy = ET.parse(directory + "backup_rules.xml").getroot()
        modern = ET.parse(directory + "data_extraction_rules.xml").getroot()
        domains = {"root", "file", "database", "sharedpref", "external",
                   "device_root", "device_file", "device_database", "device_sharedpref"}
        for rules in [legacy, modern.find("cloud-backup"), modern.find("device-transfer")]:
            self.assertIsNotNone(rules)
            self.assertEqual(domains, {entry.get("domain") for entry in rules.findall("exclude")
                                       if entry.get("path") == "."})
            self.assertFalse(rules.findall("include"))
