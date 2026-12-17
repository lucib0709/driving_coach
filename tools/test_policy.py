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

    def test_exported_or_unknown_service(self):
        ET.SubElement(self.root.find("application"), "service", {ANDROID + "exported": "true"})
        with self.assertRaisesRegex(ValueError, "Unexpected service"):
            verify_manifest(self.root, "ro.drivingcoach")
        self.root.find("application").remove(self.root.find("application").findall("service")[-1])
        self.service(exported="true")
        with self.assertRaisesRegex(ValueError, "must not be exported"):
            verify_manifest(self.root, "ro.drivingcoach")

    def service(self, **attributes):
        values = {"name": "ro.drivingcoach.platform.recording.RecordingForegroundService", "exported": "false",
                  "foregroundServiceType": "connectedDevice", **attributes}
        return ET.SubElement(self.root.find("application"), "service",
                             {ANDROID + k: v for k, v in values.items() if v is not None})

    def test_recorder_service_is_private_typed_and_unfiltered(self):
        valid = self.service()
        library = self.service(name="androidx.room.MultiInstanceInvalidationService", foregroundServiceType=None)
        verify_manifest(self.root, "ro.drivingcoach")
        self.root.find("application").remove(valid)
        self.root.find("application").remove(library)
        for attributes in [{"foregroundServiceType": "location"}, {"foregroundServiceType": "connectedDevice|location"},
                           {"exported": "true"}, {"name": "ro.drivingcoach.Other"},
                           {"name": "androidx.room.MultiInstanceInvalidationService"},
                           {"foregroundServiceType": None}]:
            item = self.service(**attributes)
            with self.subTest(attributes=attributes), self.assertRaises(ValueError):
                verify_manifest(self.root, "ro.drivingcoach")
            self.root.find("application").remove(item)
        item = self.service()
        ET.SubElement(item, "intent-filter")
        with self.assertRaisesRegex(ValueError, "intent filters"):
            verify_manifest(self.root, "ro.drivingcoach")

    def test_background_privileges_stay_out_until_a_gate_justifies_them(self):
        for name in ("WAKE_LOCK", "RECEIVE_BOOT_COMPLETED", "FOREGROUND_SERVICE_LOCATION", "ACCESS_BACKGROUND_LOCATION",
                     "REQUEST_IGNORE_BATTERY_OPTIMIZATIONS", "SCHEDULE_EXACT_ALARM", "INTERNET"):
            item = ET.SubElement(self.root, "uses-permission", {ANDROID + "name": "android.permission." + name})
            with self.subTest(name=name), self.assertRaisesRegex(ValueError, "Unexpected permission"):
                verify_manifest(self.root, "ro.drivingcoach")
            self.root.remove(item)

    def test_boot_receiver(self):
        receiver = ET.SubElement(self.root.find("application"), "receiver", {ANDROID + "exported": "false"})
        ET.SubElement(ET.SubElement(receiver, "intent-filter"), "action",
                      {ANDROID + "name": "android.intent.action.BOOT_COMPLETED"})
        with self.assertRaisesRegex(ValueError, "Boot receiver"):
            verify_manifest(self.root, "ro.drivingcoach")

class ResourceTest(unittest.TestCase):
    def test_romanian_covers_all_display_strings(self):
        def keys(folder):
            root = ET.parse(f"app/src/main/res/{folder}/strings.xml").getroot()
            return {node.get("name") for node in root
                    if node.get("translatable") != "false" and (node.text or "").strip()}

        self.assertEqual(keys("values"), keys("values-ro"))

    def test_romanian_covers_every_module_string(self):
        for module in ("feature/trip", "feature/garage", "feature/connection", "platform/recording"):
            def keys(folder):
                root = ET.parse(f"{module}/src/main/res/{folder}/strings.xml").getroot()
                return {node.get("name") for node in root
                        if node.get("translatable") != "false" and (node.text or "").strip()}

            with self.subTest(module=module):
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
