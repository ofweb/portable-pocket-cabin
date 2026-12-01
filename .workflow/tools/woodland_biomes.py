"""Writes the arboretum woodland biomes (B-0023 part 2) from the vanilla forest biomes.

Run from the repository root with the path to the Minecraft jar:
    python3 .workflow/tools/woodland_biomes.py ~/.gradle/caches/fabric-loom/26.2/minecraft-merged.jar

Each woodland biome copies a vanilla forest's colours, vegetation and lakes, but has no hostile mobs, wolves, goats or
slimes, no monster rooms, lava lakes, lava springs, geodes or carvers. The grove and orchard biomes are written whole.
"""
import json
import os
import sys
import zipfile

OUT = "src/main/resources/data/portable_pocket_cabin/worldgen/biome"
FORESTS = ["forest", "birch_forest", "flower_forest", "dark_forest", "old_growth_birch_forest", "cherry_grove",
           "taiga", "old_growth_pine_taiga", "snowy_taiga"]
PASSIVE = {"minecraft:cow", "minecraft:pig", "minecraft:sheep", "minecraft:chicken", "minecraft:rabbit", "minecraft:fox"}
DROPPED = {"minecraft:lake_lava_underground", "minecraft:lake_lava_surface", "minecraft:amethyst_geode",
           "minecraft:monster_room", "minecraft:monster_room_deep", "minecraft:spring_lava", "minecraft:underwater_magma"}
EMPTY_SPAWNERS = {key: [] for key in ["ambient", "axolotls", "creature", "misc", "monster", "underground_water_creature",
                                       "water_ambient", "water_creature"]}


def write(name, biome):
    os.makedirs(OUT, exist_ok=True)
    with open(f"{OUT}/{name}.json", "w") as f:
        json.dump(biome, f, indent=2)
        f.write("\n")


def woodland(jar, forest):
    biome = json.loads(jar.read(f"data/minecraft/worldgen/biome/{forest}.json"))
    biome["carvers"] = []
    biome["features"] = [[feature for feature in step if feature not in DROPPED] for step in biome["features"]]
    spawners = dict(EMPTY_SPAWNERS)
    spawners["creature"] = [entry for entry in biome["spawners"].get("creature", []) if entry["type"] in PASSIVE]
    spawners["ambient"] = biome["spawners"].get("ambient", [])
    biome["spawners"] = spawners
    biome["spawn_costs"] = {}
    write("woodland_" + forest, biome)


def plain(jar, name, temperature, downfall, creatures):
    """A grassy biome with no trees of its own: the grove, or an orchard whose rows the generator plants."""
    biome = json.loads(jar.read("data/minecraft/worldgen/biome/plains.json"))
    biome["carvers"] = []
    vegetation = ["minecraft:patch_grass_plain", "minecraft:flower_plains"] if creatures else []
    biome["features"] = [[] for _ in range(9)] + [vegetation]
    spawners = dict(EMPTY_SPAWNERS)
    spawners["creature"] = [entry for entry in biome["spawners"].get("creature", []) if entry["type"] in PASSIVE] if creatures else []
    biome["spawners"] = spawners
    biome["spawn_costs"] = {}
    biome["temperature"] = temperature
    biome["downfall"] = downfall
    biome["has_precipitation"] = True
    write(name, biome)


def main():
    with zipfile.ZipFile(sys.argv[1]) as jar:
        for forest in FORESTS:
            woodland(jar, forest)
        plain(jar, "arboretum_grove", 0.8, 0.4, False)
        plain(jar, "apple_orchard", 0.7, 0.8, True)
        plain(jar, "citrus_orchard", 1.6, 0.8, True)


if __name__ == "__main__":
    main()


def vanilla_tag(jar, name):
    """The vanilla biomes a vanilla biome tag lists, following nested tags."""
    values = json.loads(jar.read(f"data/minecraft/tags/worldgen/biome/{name}.json"))["values"]
    result = set()
    for value in values:
        value = value["id"] if isinstance(value, dict) else value
        if value.startswith("#minecraft:"):
            result |= vanilla_tag(jar, value[len("#minecraft:"):])
        else:
            result.add(value)
    return result


# The woodland's own fruit, after the direction's table: the mod's trees stand in for pear, fig, kiwi and persimmon.
WOODLAND_FRUIT = {"apple": ["forest", "flower_forest"], "plum": ["forest", "flower_forest", "birch_forest", "old_growth_birch_forest"],
                  "elder": ["dark_forest"], "sweet_cherry": ["cherry_grove"]}


def wild_tags(jar):
    """Puts each woodland biome in every wild-plant tag that holds its vanilla forest, and adds the woodland fruit."""
    folder = "src/main/resources/data/portable_pocket_cabin/tags/worldgen/biome/grows_wild"
    for file in sorted(os.listdir(folder)):
        path = f"{folder}/{file}"
        tag = json.load(open(path))
        listed = set()
        for value in tag["values"]:
            value = value["id"] if isinstance(value, dict) else value
            if value.startswith("#minecraft:"):
                try:
                    listed |= vanilla_tag(jar, value[len("#minecraft:"):])
                except KeyError:
                    pass
            elif value.startswith("minecraft:"):
                listed.add(value)
        plant = file[:-len(".json")]
        forests = [forest for forest in FORESTS if "minecraft:" + forest in listed] + WOODLAND_FRUIT.get(plant, [])
        values = [value for value in tag["values"] if not str(value).startswith("portable_pocket_cabin:woodland_")]
        for forest in dict.fromkeys(forests):
            values.append("portable_pocket_cabin:woodland_" + forest)
        tag["values"] = values
        with open(path, "w") as f:
            json.dump(tag, f, indent=2)
            f.write("\n")


if __name__ == "__main__":
    with zipfile.ZipFile(sys.argv[1]) as jar:
        wild_tags(jar)
