"""Audit the Nether worker tags and obsidian frames in unrotated 1.20.1 plans (nbtlib)."""
import argparse
from pathlib import Path

import nbtlib

OBSIDIAN = "minecraft:obsidian"
OPEN = {"minecraft:air", "minecraft:fire", "minecraft:nether_portal", "minecraft:cave_air"}


def xyz(compound):
    return tuple(int(compound[axis]) for axis in "xyz")


def check(path):
    plan = nbtlib.load(str(path))
    width, height, length = (int(plan["size_" + axis]) for axis in "xyz")
    palette = [str(entry["Name"]) for entry in plan["palette"]]

    def at(x, y, z):
        if not (0 <= x < width and 0 <= y < height and 0 <= z < length):
            return None
        index = (y * length + z) * width + x
        packed = int(plan["blocks"][index // 2])
        return palette[(packed >> (0 if index % 2 else 16)) & 65535]

    tags = {}
    for block in plan["tile_entities"]:
        data = block.get("blueprintDataProvider", {})
        for entry in data.get("posTagMap", []):
            for tag in entry["tagNameList"]:
                name = str(tag["tagName"])
                if name in ("portal", "vault"):
                    tags.setdefault(name, set()).add(tuple(x + y for x, y in zip(xyz(block), xyz(entry["tagPos"]))))
    if not tags.get("portal") or not tags.get("vault"):
        return "missing portal or vault"

    def valid_frame(px, py, pz, dx, dz):
        def cell(horizontal, y):
            return at(px + dx * horizontal, py + 1 + y, pz + dz * horizontal)

        def extent(sign):
            return next((n for n in range(22) if cell(n * sign, 0) not in OPEN), 22)

        left, right = -extent(-1), extent(1)
        inside = range(left + 1, right)
        if not 2 <= len(inside) <= 21 or any(cell(i, -1) != OBSIDIAN for i in inside):
            return False
        for y in range(22):
            if y >= 3 and all(cell(i, y) == OBSIDIAN for i in inside):
                return True
            if cell(left, y) != OBSIDIAN or cell(right, y) != OBSIDIAN or any(cell(i, y) not in OPEN for i in inside):
                return False
        return False

    for anchor in tags["portal"]:
        if at(*anchor) != OBSIDIAN or not any(valid_frame(*anchor, *axis) for axis in ((1, 0), (0, 1))):
            return f"no valid obsidian frame at {anchor}"
    return None


def main():
    default = Path(__file__).resolve().parents[2] / "src/main/resources/blueprints/minecolonies"
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("root", nargs="?", type=Path, default=default)
    root = parser.parse_args().root
    plans = sorted(path for path in root.rglob("*nether*.blueprint") if "mystic" in path.parts)
    if not plans:
        parser.error("No Nether worker plans found")
    failures = 0
    for path in plans:
        reason = check(path)
        if reason:
            print(path.relative_to(root), reason)
            failures += 1
    print(f"Checked {len(plans)} plans, {failures} errors")
    if failures:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
