"""Check the explicit primary hut anchors in a released MineColonies JAR using nbtlib."""

import argparse
from collections import Counter
import gzip
import hashlib
from io import BytesIO
import json
from pathlib import Path, PurePosixPath
from zipfile import ZipFile

ROOT = "blueprints/minecolonies/"
HUT = "minecolonies:colonybuilding"


def xyz(tag):
    return tuple(int(tag[key]) for key in "xyz")


def inspect(path, data, counts, level_zero):
    huts = [tile for tile in data.get("tile_entities", ()) if tile.get("id") == HUT]
    if not huts:
        return
    counts["withHuts"] += 1
    origin = data.get("optional_data", {}).get("structurize", {}).get("primary_offset")
    if origin is None:
        # Structurize may infer an origin when loading older plans. This check only covers explicit anchors.
        counts["inferred"] += 1
        return
    position = xyz(origin)
    anchors = [tile for tile in huts if xyz(tile) == position]
    if not anchors:
        counts["nestedOnly"] += 1
        return
    if len(anchors) != 1:
        raise ValueError(f"{path} has duplicate hut anchors")
    x, y, z = position
    width, height, length = (int(data["size_" + axis]) for axis in "xyz")
    if not (0 <= x < width and 0 <= y < height and 0 <= z < length):
        raise ValueError(f"{path} has an out-of-bounds anchor")
    index = (y * length + z) * width + x
    packed = int(data["blocks"][index // 2])
    block = str(data["palette"][(packed >> (0 if index % 2 else 16)) & 65535]["Name"])
    quarries = {"minecolonies:mediumquarry", "minecolonies:simplequarry"}
    if not block.startswith("minecolonies:blockhut") and block not in quarries:
        raise ValueError(f"{path} has an unexpected anchor block {block}")

    stem = PurePosixPath(path).stem
    raw = str(anchors[0].get("blueprintDataProvider", {}).get("schematicName", ""))
    schematic = raw.removesuffix(".blueprint")
    if not schematic or not stem or stem[-1] not in "0123456789" or schematic[-1] != stem[-1]:
        raise ValueError(f"{path} has inconsistent tier in anchor {raw!r}")
    counts["primaryHuts"] += 1
    counts["aliases"] += int(schematic != stem)
    counts["withExtension"] += int(raw != schematic)
    counts["aboveOne"] += int(stem[-1] > "1")
    if stem.endswith("0"):
        level_zero.append(path)


def check(jar):
    import nbtlib

    digest = hashlib.sha256()
    counts = Counter(inferred=0, nestedOnly=0)
    level_zero = []
    with jar.open("rb") as stream:
        for chunk in iter(lambda: stream.read(256 * 1024), b""):
            digest.update(chunk)
        with ZipFile(stream) as archive:
            for entry in archive.infolist():
                if not entry.filename.startswith(ROOT) or not entry.filename.endswith(".blueprint"):
                    continue
                counts["plans"] += 1
                raw = gzip.decompress(archive.read(entry))
                if HUT.encode() in raw:
                    inspect(entry.filename[len(ROOT):], nbtlib.File.parse(BytesIO(raw)), counts, level_zero)
    if not counts["primaryHuts"]:
        raise ValueError("No explicit primary MineColonies huts in the JAR")
    return dict(jarSHA256=digest.hexdigest(), counts=dict(counts), levelZero=sorted(level_zero))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("--output", type=Path)
    args = parser.parse_args()
    result = json.dumps(check(args.jar), indent=2) + "\n"
    if args.output:
        args.output.write_text(result, encoding="utf-8", newline="\n")
    else:
        print(result, end="")
