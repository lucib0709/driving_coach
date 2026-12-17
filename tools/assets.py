"""Check canonical inputs without resolving schemas over the network."""

import hashlib
import json
import math
from pathlib import Path
import sys
from zipfile import ZipFile

from offline import APKS, require


def read_json(text):
    def unique(entries):
        result = dict(entries)
        require(len(result) == len(entries), "Duplicate JSON property")
        return result

    def finite(value):
        number = float(value)
        require(math.isfinite(number), "Non-finite number")
        return number

    return json.loads(text, object_pairs_hook=unique, parse_constant=finite, parse_float=finite)


def schema(path):
    from jsonschema import Draft202012Validator

    definition = read_json(path.read_text())
    require('"$ref"' not in json.dumps(definition) and '"$dynamicRef"' not in json.dumps(definition),
            "External or indirect schema resolution forbidden")
    Draft202012Validator.check_schema(definition)
    return Draft202012Validator(definition)


def profiles(folder=Path("vehicle-profiles")):
    validator = schema(folder / "profile.schema.json")
    ids = set()
    for path in sorted(folder.glob("*.json")):
        if path.name == "profile.schema.json":
            continue
        data = read_json(path.read_text())
        validator.validate(data)
        key = data["id"]
        require(key == path.stem and key not in ids, "Invalid profile identity")
        require(data["standardDiscovery"] and not data["verifiedOemSignals"], "Unapproved discovery or binding")
        require(data["verification"] == ("generic" if key == "generic-obd2" else "unverified"), "Unverified seed")
        require(data["make"].strip() and data["model"].strip(), "Missing vehicle label")
        ids.add(key)
    require("generic-obd2" in ids and len(ids) == 9, "Initial catalog must contain generic and eight seeds")
    print(f"Validated {len(ids)} local profiles")


def connection(polling=None):
    schema(Path("config/connection.schema.json")).validate(read_json(Path("config/connection-v1.json").read_text()))
    plan = read_json(polling if polling is not None else Path("config/polling-v1.json").read_text())
    signals = {
        "010D": "SPEED",
        "0149": "PEDAL_D",
        "014A": "PEDAL_E",
        "014B": "PEDAL_F",
        "010C": "RPM",
        "0104": "LOAD",
        "0111": "THROTTLE",
        "0110": "MAF",
        "010B": "MAP",
        "015E": "FUEL_RATE",
        "0105": "COOLANT",
        "010F": "INTAKE_TEMP",
        "0142": "ECU_VOLTAGE",
        "015C": "OIL_TEMP",
        "0106": "SHORT_TRIM_B1",
        "0107": "LONG_TRIM_B1",
        "012F": "FUEL_LEVEL",
    }
    for key, lower, upper in (("failureLimit", 1, 5), ("rateWindow", 2, 32), ("staleIntervals", 1, 4)):
        require(type(plan[key]) is int and lower <= plan[key] <= upper, "Invalid polling budget")
    require(plan["version"] == "0.2.0" and len(plan["signals"]) == len(signals), "Polling inventory")
    for row in plan["signals"]:
        require(row["pid"] in signals and signals.pop(row["pid"]) == row["signal"], "Unknown or duplicate signal")
        require(type(row["intervalMillis"]) is int and 250 <= row["intervalMillis"] <= 60000, "Polling interval")
        require(type(row["priority"]) is int and 1 <= row["priority"] <= 100, "Polling priority")
    fixture = read_json(Path("config/synthetic-connection-v1.json").read_text())
    require(fixture["version"] == 1 and fixture["origin"] == "SYNTHETIC", "Unlabeled replay")
    require(len(fixture["replies"]) == 4 and all(len(row) < 32 and row.startswith("41 ")
            and set(row) <= set("0123456789ABCDEF ") for row in fixture["replies"]), "Invalid synthetic fixture")


def diagnostic_replay():
    fixture = read_json(Path("config/synthetic-diagnostics-v1.json").read_text())
    require(set(fixture) == {"version", "origin", "format", "reply"}, "Invalid diagnostic fixture fields")
    require(fixture["version"] == 1 and fixture["origin"] == "SYNTHETIC", "Diagnostic fixture must be synthetic")
    require(fixture["format"] == "ISO_15765", "Unreviewed diagnostic format")
    reply = fixture["reply"]
    require(isinstance(reply, str) and 4 <= len(reply) <= 16 and len(reply) % 2 == 0
            and set(reply) <= set("0123456789ABCDEF"), "Invalid diagnostic fixture payload")
    payload = bytes.fromhex(reply)
    require(payload[0] == 0x43 and len(payload) == 2 + payload[1] * 2, "Invalid stored-code response")

def recording(text=None):
    data = read_json(Path("config/recording-v1.json").read_text() if text is None else text)
    schema(Path("config/recording.schema.json")).validate(data)
    wake = data["wake"]
    # The lock must always expire on its own, and renewal must leave time to run before expiry.
    require(wake["renewAfterMillis"] + wake["tickMillis"] < wake["timeoutMillis"], "Wake renewal window")
    require(data["heartbeatMaxAgeMillis"] >= 2 * 5000, "Heartbeat shorter than two checkpoints")
    backoff = data["reconnect"]["backoffMillis"]
    require(backoff == sorted(backoff), "Reconnect delays must be nondecreasing")
    print(f"Validated recording {data['version']}")


def fusion(text=None):
    data = read_json(Path("config/fusion-v1.json").read_text() if text is None else text)
    schema(Path("config/fusion.schema.json")).validate(data)
    quality = read_json(Path("config/analytics-v1.json").read_text())["quality"]
    # The GNSS gap must not be tighter than the OBD gap, and reordering must stay under the OBD gap.
    require(data["gnssMaxGapMillis"] >= quality["speedMaxGapSeconds"] * 1000, "GNSS gap shorter than OBD gap")
    require(data["reorderMillis"] < quality["speedMaxGapSeconds"] * 1000, "Reorder allowance reaches the gap limit")
    print(f"Validated fusion {data['version']}")


def diagnostics(text=None):
    data = read_json(Path("config/diagnostics-v1.json").read_text() if text is None else text)
    schema(Path("config/diagnostics.schema.json")).validate(data)
    # The hard safety caps live in code too. A validated status needs measured stillness evidence.
    require(data["status"] != "validated" or data["imuStillVarianceLimit"] is not None, "Validated without stillness calibration")
    print(f"Validated diagnostics {data['version']}")


def analytics(text=None):
    connection()
    diagnostics()
    fusion()
    diagnostic_replay()
    recording()
    schema(Path("config/storage.schema.json")).validate(read_json(Path("config/storage-v1.json").read_text()))
    data = read_json(Path("config/analytics-v1.json").read_text() if text is None else text)
    schema(Path("config/analytics.schema.json")).validate(data)
    rules = data["rules"]
    brake = rules["E01"]
    require(brake["highIntensityMaxAcceleration"] < brake["maxAcceleration"] < brake["releaseAcceleration"],
            "Deceleration hysteresis")
    require(rules["E02"]["releaseAcceleration"] < rules["E02"]["minAcceleration"], "Acceleration hysteresis")
    require(rules["E04"]["releaseAbsLateralAcceleration"] < rules["E04"]["minAbsLateralAcceleration"],
            "Lateral hysteresis")
    require(data["eventMergeGapSeconds"] < data["eventRearmSeconds"], "Invalid rearm window")
    require(math.isclose(sum(data["score"]["overallWeights"].values()), 1, rel_tol=1e-12), "Score weights")
    print(f"Validated analytics {data['version']}")


def packaged():
    expected = {f"assets/{path.as_posix()}": hashlib.sha256(path.read_bytes()).digest()
                for folder in ("vehicle-profiles", "config") for path in Path(folder).glob("*.json")}
    for apk in APKS.values():
        with ZipFile(apk) as archive:
            names = [name for name in archive.namelist() if name.startswith(("assets/config/", "assets/vehicle-profiles/"))]
            require(sorted(names) == sorted(expected), "Wrong APK catalog/config inventory")
            for name in names:
                require(hashlib.sha256(archive.read(name)).digest() == expected[name], f"Changed asset: {name}")
        print(f"Verified {len(expected)} packaged JSON files in {apk.name}")


if __name__ == "__main__":
    {"profiles": profiles, "analytics": analytics, "packaged": packaged}[sys.argv[1]]()
