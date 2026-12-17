"""Verify the Gradle graph and reject direct platform access across layer boundaries."""

import json
from pathlib import Path
import re
import sys

DOMAIN = ":core:domain"
APPLICATION = ":core:application"
DESIGN = ":core:designsystem"
REPLAY = ":test:replay"
EDGES = {
    DOMAIN: set(), DESIGN: set(), REPLAY: {DOMAIN},
    APPLICATION: {DOMAIN}, ":core:analytics": {DOMAIN},
    ":platform:recording": {DOMAIN, APPLICATION},
    **{":data:" + name: {DOMAIN} for name in ("obd", "sensors", "storage", "vehiclecatalog")},
    **{":feature:" + name: {DOMAIN, APPLICATION, DESIGN} for name in (
        "garage", "connection", "trip", "history", "developer", "settings"
    )},
}
EDGES[":app"] = set(EDGES) - {REPLAY}
JVM = {DOMAIN, APPLICATION, ":core:analytics", REPLAY, ":data:vehiclecatalog"}
COMMON = {"org.jetbrains.kotlin", "org.jetbrains.kotlinx", "org.jetbrains", "org.jetbrains.kotlin.plugin.compose"}
UI = {"androidx.activity", "androidx.lifecycle", "androidx.navigation", "androidx.core",
      "androidx.compose", "androidx.compose.ui", "androidx.compose.runtime",
      "androidx.compose.material3", "androidx.compose.foundation", "androidx.compose.material"}
PLATFORM = {
    ":data:storage": {"androidx.room", "androidx.sqlite", "androidx.core"},
    ":platform:recording": {"androidx.core"},
    ":data:sensors": {"androidx.core"},
    ":data:obd": {"androidx.core"},
}


def verify_graph(graph):
    edges = {}
    for module, data in graph.items():
        if module not in EDGES:
            raise ValueError(f"Unregistered module {module}")
        edges[module] = set()
        for dep in data["declared"]:
            config = dep["config"].lower()
            version = dep["version"] or ""
            if re.search(r"\+|latest\.|snapshot|[\[\](,)]", version, re.I):
                raise ValueError(f"{module} unpinned {dep['name']} {version}")
            if "test" in config:
                if dep["target"] not in EDGES[module] | {REPLAY, None, module}:
                    raise ValueError(f"{module} forbidden test edge {dep['target']}")
                continue
            if dep["target"]:
                edges[module].add(dep["target"])
                if dep["target"] not in EDGES[module] or config.endswith("api"):
                    raise ValueError(f"{module} forbidden edge {config} -> {dep['target']}")
            elif config.endswith(("implementation", "api", "compileonly", "runtimeonly")):
                groups = COMMON | PLATFORM.get(module, set())
                if module == ":app" or module == DESIGN or module.startswith(":feature:"):
                    groups |= UI
                if dep["group"] not in groups:
                    raise ValueError(f"{module} forbidden external dependency {dep}")
                if module in (DOMAIN, APPLICATION, ":core:analytics") and dep["group"] == "org.jetbrains.kotlinx":
                    if not dep["name"].startswith("kotlinx-coroutines-core"):
                        raise ValueError(f"{module} framework dependency {dep}")
        for target in data["resolved"]:
            if target not in EDGES[module]:
                raise ValueError(f"{module} forbidden transitive edge -> {target}")

    def visit(module, path):
        if module in path:
            raise ValueError(f"cycle {path} -> {module}")
        for child in edges[module]:
            visit(child, path + [module])

    for module in edges:
        visit(module, [])


def verify_source(module, source, filename=None):
    forbidden = []
    if module in JVM:
        forbidden += [r"androidx?\.", r"java\.(sql|net)\.", r"javax\.sql\."]
    if module in {DOMAIN, APPLICATION, ":core:analytics"}:
        forbidden += [r"java\.(io|nio\.file)\.", r"kotlin\.io\.path\."]
    if module.startswith(":feature:") or module == DESIGN:
        forbidden += [r"android\.(bluetooth|database|hardware|location|provider)\.",
                      r"androidx\.room\.", r"java\.(io|net|nio\.file)\.", r"kotlin\.io\.path\.",
                      r"(getSharedPreferences|openFileOutput|getDatabasePath|contentResolver)\b"]
    if module == ":data:obd":
        if filename != "ClassicSocket.kt":
            forbidden.append(r"android\.bluetooth\.|createRfcommSocket|outputStream\b")
        if filename not in {"CheckedTransport.kt", "SessionArbiter.kt", "ClassicSocket.kt"}:
            forbidden.append(r"\w+\s*\.\s*write\s*\(")
        forbidden.append(r"startDiscovery|cancelDiscovery|createInsecureRfcommSocketToServiceRecord|createBond|BluetoothLeScanner")
    if module != ":data:obd":
        forbidden.append(r"android\.bluetooth\.")
    if module != ":data:storage":
        forbidden.append(r"androidx\.(room|sqlite)\.")
    for target in set(EDGES) - EDGES[module] - {module}:
        forbidden.append(re.escape("ro.drivingcoach." + target[1:].replace(":", ".")) + r"\b")
    match = re.search(r"\b(?:" + "|".join(forbidden) + ")", source.replace("`", ""))
    if match:
        raise ValueError(f"{module} forbidden reference {match.group()}")


if __name__ == "__main__":
    graph = json.loads(Path(sys.argv[1]).read_text())
    verify_graph(graph)
    for module in graph:
        root = Path(*module.split(":")[1:]) / "src"
        for file in root.glob("**/*"):
            if file.suffix in {".kt", ".java"} and file.relative_to(root).parts[0] not in {"test", "androidTest"}:
                try:
                    verify_source(module, file.read_text(), file.name)
                except ValueError as error:
                    raise SystemExit(f"{file}: {error}") from error
    print(f"Checked {len(graph)} modules")
