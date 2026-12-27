"""Produce a lab-only copy of a remapped MineColonies JAR, changing only MinecraftForge*.class."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import subprocess
from tempfile import TemporaryDirectory
from zipfile import ZipFile, ZIP_DEFLATED, ZipInfo

BUS = "com/minecolonies/fabric/common/MinecraftForge"


def is_bus(name):
    return name == BUS + ".class" or (name.startswith(BUS + "$") and name.endswith(".class"))


def digest(path):
    with path.open("rb") as f:
        h = hashlib.sha256()
        for block in iter(lambda: f.read(1 << 20), b""):
            h.update(block)
        return h.hexdigest()


def legacy_bus(base, log_api):
    # 1.0.1 has no SubscribeEvent.receiveCanceled. Its original post always delivered
    # canceled events. Compile this one class against that exact API, with that policy.
    source = Path(__file__).resolve().parents[2] / "src/main/java" / (BUS + ".java")
    code = source.read_text(encoding="utf-8")
    if code.count("annotation.receiveCanceled()") != 1:
        raise ValueError("Check the legacy adapter against the current source.")
    javac = Path(os.environ["JAVA_HOME"]) / "bin" / ("javac.exe" if os.name == "nt" else "javac")
    with TemporaryDirectory(prefix="bench-dispatch-") as tmp:
        copy = Path(tmp) / "MinecraftForge.java"
        copy.write_text(code.replace("annotation.receiveCanceled()", "true"), encoding="utf-8")
        subprocess.run([str(javac), "-J-Xmx128m", "-J-XX:ActiveProcessorCount=1", "-encoding", "UTF-8",
                        "--release", "17", "-proc:none", "-classpath", os.pathsep.join(map(str, (base, log_api))),
                        "-d", tmp, str(copy)], check=True)
        return {p.relative_to(tmp).as_posix(): p.read_bytes() for p in Path(tmp).rglob("*.class")}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("base", type=Path)
    parser.add_argument("output", type=Path)
    source = parser.add_mutually_exclusive_group(required=True)
    source.add_argument("--candidate", type=Path, help="Same event API as base, e.g. 1.0.22 and 1.0.23")
    source.add_argument("--legacy-log-api", type=Path, help="Cached log4j-api JAR. Only for the 1.0.1 baseline")
    args = parser.parse_args()
    if args.output.exists():
        raise FileExistsError(args.output)
    with ZipFile(args.base) as base:
        meta = json.loads(base.read("fabric.mod.json"))
        if meta["id"] != "minecolonies" or any(p.upper().endswith((".SF", ".RSA", ".DSA", ".EC")) for p in base.namelist()):
            raise ValueError("Expected an unsigned local port build")
        if len(base.namelist()) != len(set(base.namelist())):
            raise ValueError("Ambiguous archive")
        if args.candidate:
            with ZipFile(args.candidate) as candidate:
                for name in ("SubscribeEvent", "EventPriority", "Event"):
                    event = "com/minecolonies/fabric/event/" + name + ".class"
                    if base.read(event) != candidate.read(event):
                        raise ValueError(f"Event API differs in {event}")
                classes = {p: candidate.read(p) for p in candidate.namelist() if is_bus(p)}
        else:
            if meta["version"] != "1.0.1-port":
                raise ValueError("Expected 1.0.1-port")
            classes = legacy_bus(args.base, args.legacy_log_api)
        if BUS + "$EventBus.class" not in classes or not all(map(is_bus, classes)):
            raise ValueError("Unexpected bus classes")

        unchanged = {name for name in base.namelist() if not is_bus(name)}
        with ZipFile(args.output, "x", compression=ZIP_DEFLATED) as out:
            for item in base.infolist():
                if item.filename in unchanged:
                    entry = ZipInfo(item.filename, item.date_time)
                    entry.compress_type = item.compress_type
                    entry.external_attr = item.external_attr
                    out.writestr(entry, base.read(item))
            for name in sorted(classes):
                out.writestr(ZipInfo(name), classes[name], compress_type=ZIP_DEFLATED)
        with ZipFile(args.output) as actual:
            if set(actual.namelist()) != unchanged.union(classes):
                raise ValueError("Unexpected output entries")
            for name in unchanged:
                if base.read(name) != actual.read(name):
                    raise ValueError(f"Unexpected change to {name}")
            for name, data in classes.items():
                if data != actual.read(name):
                    raise ValueError(f"Incorrect replacement of {name}")
        print(json.dumps(dict(version=meta["version"], base=digest(args.base), isolated=digest(args.output),
                              entries_verified=len(unchanged), replaced=sorted(classes)), indent=2))


if __name__ == "__main__":
    main()
