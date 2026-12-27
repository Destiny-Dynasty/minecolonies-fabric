"""Create one fresh offline 1.20.1 profiling world. Requires nbtlib."""
import argparse
import json
from pathlib import Path
import zipfile

import nbtlib as nbt


def level_data():
    data = nbt.parse_nbt("""{Data:{
        DataVersion:3465,Version:{Name:"1.20.1",Id:3465,Series:main,Snapshot:0b},
        version:19133,LevelName:Probe,GameType:3,allowCommands:1b,initialized:1b,
        SpawnX:0,SpawnY:65,SpawnZ:0,Difficulty:0b,Time:6000L,DayTime:6000L,
        GameRules:{doDaylightCycle:"false",doMobSpawning:"false",doWeatherCycle:"false",
                   randomTickSpeed:"0",doFireTick:"false",doPatrolSpawning:"false"},
        DataPacks:{Enabled:["vanilla","file/probe"],Disabled:[]},
        WorldGenSettings:{seed:10987654L,generate_features:0b,bonus_chest:0b,dimensions:{
            "minecraft:overworld":{type:"minecraft:overworld",generator:{
                type:"minecraft:flat",settings:{biome:"minecraft:plains",
                features:0b,lakes:0b,structure_overrides:[],layers:[
                    {height:1,block:"minecraft:bedrock"},{height:125,block:"minecraft:stone"},
                    {height:2,block:"minecraft:dirt"},{height:1,block:"minecraft:grass_block"}]}}}
        }}
    }}""")
    dims = data["Data"]["WorldGenSettings"]["dimensions"]
    for name, terrain, source in [
        ("the_nether", "nether", '{type:"minecraft:multi_noise",preset:"minecraft:nether"}'),
        ("the_end", "end", '{type:"minecraft:the_end"}'),
    ]:
        dims["minecraft:" + name] = nbt.parse_nbt(
            '{type:"minecraft:' + name + '",generator:{type:"minecraft:noise",settings:"minecraft:'
            + terrain + '",biome_source:' + source + '}}'
        )
    data["Data"]["DragonFight"] = nbt.Compound()
    data["Data"]["confirmedExperimentalSettings"] = nbt.Byte(1)
    return data


def objects(ids):
    blocks = (
        'create:brass_casing',
        'create:depot',
        'create:basin',
        'create:cogwheel',
        'aeroworks:gyroscope',
        'aeroworks:control_desk',
        'aeroworks:joystick',
        'chipped:acacia_crate',
        'chipped:amethyst_block_bricks',
        'destinycraft:forja',
        'destinycraft:mejora',
        'destinycraft:encantamiento',
        'aeronautics:propeller_bearing',
    )
    pieces = [
        f"setblock {i * 2 - 12} 65 {z} {block}"
        for i, block in enumerate(blocks) for z in (14, 0, -12)
        if block.split(":")[0] in ids
    ]
    if "aeroworks" in ids:
        pieces.append("execute if block -4 65 14 aeroworks:gyroscope run say AEROWORKS_OK")
    for mob, positions, z in [
        ("companions:croissant_dragon", [-13, -8, -3, 3, 8, 13], 11),
        ("saintsdragons:raevyx", [-8, 8], 1),
    ]:
        if mob.split(":")[0] in ids:
            pieces.extend(f"summon {mob} {x} 65 {z} " + "{NoAI:1b,Silent:1b,PersistenceRequired:1b}" for x in positions)
    return pieces + ["say CUSTOM_OK"]


def commands(ids, population):
    initial = ["tag @s add probe", "gamemode spectator @s"]
    scripts = {"tick": ["execute as @a[tag=!probe] at @s run function probe:start"]}
    if population:
        scripts["start"] = initial + [
            "tp @s 0.5 84.5 43.5 180 24", "say PERF_WARM", "schedule function probe:field 120t"
        ]
        scripts["field"] = [
            "fill -48 64 -48 48 64 48 minecraft:stone",
            "fill -48 65 -48 48 66 -48 minecraft:stone",
            "fill -48 65 48 48 66 48 minecraft:stone",
            "fill -48 65 -47 -48 66 47 minecraft:stone",
            "fill 48 65 -47 48 66 47 minecraft:stone",
            "schedule function probe:ready 200t",
        ]
        scripts["ready"] = ["say PERF_FIELD"]
        return scripts
    build = ["say PERF_BUILD", "fill -22 64 -32 22 64 15 minecraft:stone_bricks"]
    for x in [-17, -8, 1, 10]:
        for z in [-24, -11, 2]:
            build.extend([
                f'fill {x} 65 {z} {x+6} 69 {z+6} minecraft:spruce_planks hollow',
                f'fill {x} 70 {z} {x+6} 70 {z+6} minecraft:deepslate_tiles',
                f'fill {x+1} 66 {z+6} {x+5} 67 {z+6} minecraft:glass',
                f'fill {x+3} 65 {z+6} {x+3} 66 {z+6} minecraft:air',
                f'fill {x+1} 69 {z+6} {x+5} 69 {z+6} minecraft:bookshelf',
                f'setblock {x} 66 {z+7} minecraft:lantern[hanging=true]',
                f'setblock {x+5} 65 {z+7} minecraft:chest[facing=south]',
                f'setblock {x} 65 {z+7} minecraft:barrel',
                f'setblock {x+2} 65 {z+7} minecraft:oak_sign',
                f'setblock {x+4} 65 {z+7} minecraft:campfire',
            ])
    mobs = ["say PERF_SPAWN"]
    for k in range(48):
        x = -13 + 2.4 * (k % 12)
        z = [12, 10, -3, -16][k // 12]
        mob = ["villager", "cow", "sheep", "armor_stand"][k % 4]
        tag = ('{NoGravity:1b,ShowArms:1b,ArmorItems:[{},{},{id:"minecraft:diamond_chestplate",Count:1b},{}]}'
               if mob == "armor_stand" else "{Silent:1b,NoAI:1b,PersistenceRequired:1b}")
        mobs.append(f"summon minecraft:{mob} {x:.1f} 65 {z} {tag}")
    scripts.update({
        "start": initial + ["tp @s 0 75 25 180 19", "say PERF_WARM", "schedule function probe:empty 400t"],
        "empty": ["say PERF_EMPTY", "schedule function probe:build 480t"],
        "build": build + ["schedule function probe:town 200t"],
        "town": ["say PERF_TOWN", "schedule function probe:mobs 480t"],
        "mobs": mobs + ["schedule function probe:crowd 180t"],
        "crowd": ["say PERF_CROWD", "schedule function probe:back 520t"],
        "back": ["say PERF_BACK", "execute as @a run tp @s 0 75 25 0 19", "schedule function probe:away 100t"],
        "away": ["say PERF_AWAY", "schedule function probe:populate 400t"],
        "populate": ["say PERF_POPULATE", "execute as @a run tp @s 0 75 25 180 19",
                     "schedule function probe:extra 260t", "function probe:custom"],
        "custom": objects(ids),
        "extra": ["say PERF_EXTRA", "schedule function probe:extraend 500t"],
        "extraend": ["say PERF_EXTRAEND", "schedule function probe:end 80t"],
        "end": ["say PERF_FINISHED"],
    })
    return scripts


def create(folder, population=False):
    folder = Path(folder).resolve(strict=True)
    if (folder / "codex-perf-temporary").read_text(encoding="utf8") != str(folder):
        raise ValueError("The working directory must be a marked disposable instance")
    ids = set()
    for jar in (folder / "mods").glob("*.jar"):
        with zipfile.ZipFile(jar) as archive:
            if "fabric.mod.json" in archive.namelist():
                ids.add(json.loads(archive.read("fabric.mod.json").decode("utf-8-sig"), strict=False)["id"])
    world = folder / "saves" / "Probe"
    if world.resolve() != world:
        raise ValueError("Expected a local save directory")
    world.mkdir(parents=True, exist_ok=False)
    nbt.File(level_data(), gzipped=True).save(world / "level.dat")
    pack = world / "datapacks" / "probe"

    def put(name, body):
        path = pack / name
        path.parent.mkdir(exist_ok=True, parents=True)
        path.write_text(body, encoding="utf8")

    put("pack.mcmeta", json.dumps({"pack": {"pack_format": 15, "description": "Destiny offline test"}}))
    put("data/minecraft/tags/functions/tick.json", '{"values":["probe:tick"]}')
    for name, lines in commands(ids, population).items():
        put("data/probe/functions/" + name + ".mcfunction", "\n".join(lines))


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("folder", type=Path)
    parser.add_argument("--population", action="store_true")
    args = parser.parse_args()
    create(args.folder, args.population)
