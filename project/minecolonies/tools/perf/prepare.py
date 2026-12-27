"""Compile isolated Fabric 1.20.1 probes using only the dependencies already cached by Loom."""
from __future__ import annotations

import argparse
import json
import os
from pathlib import Path
import shutil
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZIP_DEFLATED

SOURCE = Path(__file__).resolve().parent
BUILD = SOURCE.parents[1] / "build"
PROBES = ("ColonyLoadProbe", "RouteProbe", "ColonyScenarioProbe", "ColonyClientProbe")


def tool(name):
    home = os.environ.get("JAVA_HOME")
    binary = name + (".exe" if os.name == "nt" else "")
    candidate = str(Path(home) / "bin" / binary) if home else shutil.which(binary)
    if not candidate or not Path(candidate).is_file():
        raise FileNotFoundError(f"Set JAVA_HOME to a full JDK 17. Missing {name}")
    return candidate


def run(tool_name, options, args, tmp):
    argfile = tmp / f"{tool_name}.args"
    argfile.write_text("".join('"' + str(x).replace("\\", "/") + '"\n' for x in args), encoding="utf-8")
    subprocess.run([tool(tool_name), *options, "@" + str(argfile)], check=True)


def dependencies(cache):
    repo = cache / "modules-2/files-2.1"

    def artifact(group, name, version):
        folder = repo / group / name / version
        result = sorted(folder.glob(f"*/{name}-{version}.jar"))
        if not result:
            raise FileNotFoundError(f"Missing {name} in {folder}. Run the normal Gradle build first.")
        return result[0]

    asm = [artifact("org.ow2.asm", name, "9.6") for name in ("asm", "asm-tree", "asm-commons", "asm-analysis", "asm-util")]
    return [artifact("net.fabricmc", "tiny-remapper", "0.10.3"), artifact("net.fabricmc", "mapping-io", "0.6.1"), *asm]


def package(path, classes, names, metadata=None, manifest=None):
    with ZipFile(path, "w", compression=ZIP_DEFLATED) as jar:
        if manifest:
            jar.writestr("META-INF/MANIFEST.MF", "Manifest-Version: 1.0\r\n" + manifest + "\r\n\r\n")
        for name in names:
            base = classes / "probe"
            for entry in sorted(base.glob(name + "*.class")):
                if entry.stem.split("$")[0] == name:
                    jar.write(entry, entry.relative_to(classes).as_posix())
        if metadata:
            jar.writestr("fabric.mod.json", json.dumps({"schemaVersion": 1, "version": "1.0.0", **metadata}))


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--gradle-home", type=Path, default=Path(os.getenv("GRADLE_USER_HOME", Path.home() / ".gradle")))
    parser.add_argument("--mappings", type=Path, help="Loom 1.20.1 Tiny mappings with named and intermediary namespaces")
    args = parser.parse_args()
    cache = args.gradle_home / "caches"
    cp = (BUILD / "perf-runtime.txt").read_text(encoding="utf-8").strip().split(os.pathsep)
    maps = args.mappings
    if not maps:
        candidates = sorted((cache / "fabric-loom/1.20.1").glob("loom.mappings.1_20_1.layered*/mappings.tiny"))
        if len(candidates) > 1:
            candidates = [m for m in candidates if any(p.endswith(m.parent.name + ".jar") and "minecraft-merged" in p for p in cp)]
        if len(candidates) != 1:
            parser.error("Provide --mappings from the project's own official Mojang mappings cache")
        maps = candidates[0]
    with maps.open(encoding="utf-8") as f:
        header = f.readline().strip().split("\t")
        if not {"named", "intermediary"}.issubset(header):
            parser.error(f"Incorrect mappings {maps}")
    jars = dependencies(cache)
    output = BUILD / "perf"
    output.mkdir(exist_ok=True)
    with TemporaryDirectory(dir=output) as work:
        tmp = Path(work)
        classes = tmp / "classes"
        classes.mkdir()
        sources = [SOURCE.parent / "EventDispatchBench.java", *sorted(SOURCE.glob("*.java"))]
        run("javac", ["-J-Xmx384m", "-J-XX:ActiveProcessorCount=1"],
            ["--release", "17", "-encoding", "UTF-8", "-proc:none", "-d", classes,
             "-cp", os.pathsep.join([*cp, *map(str, jars)]), *sources], tmp)
        package(tmp / "agent.jar", classes, ["TickAgent"], manifest="Premain-Class: probe.TickAgent")
        package(tmp / "rec.jar", classes, ["TickRecorder"], metadata={"id": "colony_probe", "environment": "*"})
        package(tmp / "probe-named.jar", classes, PROBES, metadata={
            "id": "colonybench", "entrypoints": {
                "main": ["probe." + name for name in PROBES[:-1]],
                "client": ["probe.ColonyClientProbe"]
            }
        })
        relevant = [p for p in cp if "minecraft-merged" in p or "fabric-lifecycle-events" in p
                    or "structurize" in p or "blockui" in p or Path(p).as_posix().endswith(("/classes/java/main", "/classes/java/api"))]
        run("java", ["-Xmx480m", "-XX:ActiveProcessorCount=1"], [
            "-cp", os.pathsep.join(map(str, jars)), "net.fabricmc.tinyremapper.Main",
            tmp / "probe-named.jar", tmp / "probe.jar", maps, "named", "intermediary", *relevant
        ], tmp)
        # Older ports do not have every path job referenced by the server-only scenarios.
        # Keep the exact same client code and suppress all three server entry points.
        with ZipFile(tmp / "probe.jar") as source, ZipFile(tmp / "probe-client.jar", "w") as stripped:
            for entry in source.infolist():
                data = source.read(entry)
                if entry.filename == "fabric.mod.json":
                    metadata = json.loads(data)
                    del metadata["entrypoints"]["main"]
                    data = json.dumps(metadata).encode()
                stripped.writestr(entry, data)
        with ZipFile(tmp / "benches.jar", "w", compression=ZIP_DEFLATED) as jar:
            for entry in sorted(classes.rglob("*.class")):
                if entry.stem.split("$")[0].endswith("Bench") or entry.stem == "JfrSummary":
                    jar.write(entry, entry.relative_to(classes).as_posix())
        for artifact in ("rec.jar", "agent.jar", "probe.jar", "probe-client.jar", "benches.jar"):
            (tmp / artifact).replace(output / artifact)
            print(output / artifact)


if __name__ == "__main__":
    main()
