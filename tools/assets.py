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


def analytics(text=None):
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
