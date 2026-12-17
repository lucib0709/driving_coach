import json
from pathlib import Path
import shutil
import tempfile
import unittest

from jsonschema import ValidationError

from assets import analytics, connection, fusion, profiles, read_json, recording


class AssetTest(unittest.TestCase):
    def test_invalid_json(self):
        for text in ['{"id": 1, "id": 2}', '1e1000', 'NaN']:
            with self.assertRaises(ValueError):
                read_json(text)

    def test_untrusted_catalog(self):
        with tempfile.TemporaryDirectory() as d:
            folder = Path(d) / "vehicle-profiles"
            shutil.copytree("vehicle-profiles", folder)
            generic = folder / "generic-obd2.json"
            original = json.loads(generic.read_text())
            for key, value in [("id", "other"), ("verifiedOemSignals", ["fake"]),
                               ("service", "unapproved"), ("verification", "verified")]:
                generic.write_text(json.dumps({**original, key: value}))
                with self.assertRaises((ValueError, ValidationError)):
                    profiles(folder)

    def test_invalid_defaults(self):
        for group, key, value in [("quality", "scoreMinMovingTimeCoverage", 2),
                                  ("units", "speed", "mph"), ("rules", "E00", {})]:
            data = json.loads(Path("config/analytics-v1.json").read_text())
            data[group][key] = value
            with self.assertRaises(ValidationError):
                analytics(json.dumps(data))
        data["rules"].pop("E00")
        data["score"]["overallWeights"]["smoothness"] = 0.8
        with self.assertRaisesRegex(ValueError, "Score weights"):
            analytics(json.dumps(data))

    def test_polling_requires_exact_inventory_and_bounded_rates(self):
        for key, value in [("pid", "0149"), ("pid", "2200"), ("signal", "RPM"),
                           ("intervalMillis", 0), ("priority", True)]:
            plan = json.loads(Path("config/polling-v1.json").read_text())
            plan["signals"][0][key] = value
            with self.assertRaises(ValueError):
                connection(json.dumps(plan))


    def test_recording_wake_policy_must_expire_and_renew_in_time(self):
        for group, key, value in [("wake", "renewAfterMillis", 58000), ("wake", "timeoutMillis", 500000),
                                  ("wake", "enabled", "yes"), ("heartbeat", "heartbeatMaxAgeMillis", 6000)]:
            data = json.loads(Path("config/recording-v1.json").read_text())
            if group == "wake":
                data["wake"][key] = value
            else:
                data[key] = value
            with self.assertRaises((ValueError, ValidationError)):
                recording(json.dumps(data))
        data = json.loads(Path("config/recording-v1.json").read_text())
        data["extra"] = 1
        with self.assertRaises(ValidationError):
            recording(json.dumps(data))

    def test_fusion_gaps_and_reordering_stay_consistent_with_quality_limits(self):
        for key, value in [("gnssMaxGapMillis", 900), ("reorderMillis", 1000), ("maxSpeedKmh", 50), ("gnssMaxSpeedAccuracyMps", 0)]:
            data = json.loads(Path("config/fusion-v1.json").read_text())
            data[key] = value
            with self.assertRaises((ValueError, ValidationError)):
                fusion(json.dumps(data))
        data = json.loads(Path("config/fusion-v1.json").read_text())
        data["extra"] = 1
        with self.assertRaises(ValidationError):
            fusion(json.dumps(data))
