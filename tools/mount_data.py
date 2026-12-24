#!/usr/bin/env python3
"""Writes what the mounts need besides their bodies (tools/mount_art.py): where each lives, what it leaves, the models of
their eggs and the recipes of saddles and armour.

Run from the project root: python3 tools/mount_data.py, and then tools/advancements.py for the recipe book.
"""
import json
import pathlib

MOD = "medievalrpg"
DATA = pathlib.Path("src/main/resources/data") / MOD
MODELS = pathlib.Path("src/main/resources/assets") / MOD / "models/item"

# Kind: (weight, how many at once, biomes, loot).
MOUNTS = {
    "war_horse": (3, (2, 4), ["plains", "sunflower_plains", "meadow"], ["leather"]),
    "stag": (5, (1, 3), ["forest", "birch_forest", "old_growth_birch_forest", "flower_forest", "cherry_grove"], ["leather", "stick"]),
    "spider": (4, (1, 2), ["dark_forest", "old_growth_pine_taiga"], ["string", "spider_eye"]),
    "goat": (5, (1, 3), ["windswept_hills", "windswept_gravelly_hills", "stony_peaks", "jagged_peaks", "snowy_slopes", "grove"], ["leather", "white_wool"]),
    "dire_wolf": (4, (2, 3), ["savanna_plateau", "windswept_savanna", "badlands", "eroded_badlands", "wooded_badlands"], ["bone", "leather"]),
    "boar": (4, (2, 4), ["windswept_forest", "sparse_jungle", "forest", "taiga"], ["porkchop", "leather"]),
    "mammoth": (3, (1, 2), ["snowy_plains", "ice_spikes", "snowy_taiga"], ["leather", "bone"]),
    "goose": (4, (2, 4), ["beach", "stony_shore", "snowy_beach", "desert"], ["feather"]),
    "spectral_steed": (5, (1, 2), ["soul_sand_valley", "warped_forest"], ["bone"]),
    "giant_rat": (4, (2, 4), ["old_growth_spruce_taiga", "dripstone_caves", "mushroom_fields"], ["leather"]),
    "crocodile": (6, (1, 3), ["swamp", "mangrove_swamp"], ["leather"]),
    "hellbeast": (4, (1, 2), ["nether_wastes", "crimson_forest", "basalt_deltas"], ["leather", "coal"]),
    "rhino": (3, (1, 2), ["savanna", "savanna_plateau"], ["leather", "bone"]),
    "runner_bird": (5, (2, 4), ["jungle", "bamboo_jungle", "sparse_jungle", "savanna"], ["feather", "chicken"]),
}
# Those made instead of found: only the egg and what they leave.
MADE = {"steam_car": ["medievalrpg:scrap", "copper_ingot"]}


def full(item):
    return item if ":" in item else f"minecraft:{item}"


def write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8")


def loot(items):
    return {"type": "minecraft:entity", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": full(item), "functions": [
        {"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": 0, "max": 3}}]}]} for item in items]}


def shaped(pattern, key, result):
    return {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": pattern, "key": {sign: {"item": full(item)} for sign, item in key.items()},
            "result": {"id": full(result), "count": 1}}


def main():
    for kind, (weight, (least, most), biomes, items) in MOUNTS.items():
        write(DATA / f"tags/worldgen/biome/mounts/{kind}.json", {"values": [f"minecraft:{biome}" for biome in biomes]})
        write(DATA / f"neoforge/biome_modifier/{kind}.json", {"type": "neoforge:add_spawns", "biomes": f"#{MOD}:mounts/{kind}", "spawners": {
            "type": f"{MOD}:{kind}", "weight": weight, "minCount": least, "maxCount": most}})
        write(DATA / f"loot_table/entities/{kind}.json", loot(items))
        write(MODELS / f"{kind}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
    for kind, items in MADE.items():
        write(DATA / f"loot_table/entities/{kind}.json", loot(items))
        write(MODELS / f"{kind}_spawn_egg.json", {"parent": "minecraft:item/template_spawn_egg"})
        write(MODELS / f"{kind}.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/{kind}"}})
    write(DATA / "recipe/steam_car.json", shaped(["lbl", "scs", "gig"], {"l": "leather", "b": f"{MOD}:boiler", "s": f"{MOD}:scrap", "c": "copper_ingot", "g": f"{MOD}:gear", "i": "iron_ingot"}, f"{MOD}:steam_car"))
    write(MODELS / "netherite_mount_armor.json", {"parent": "minecraft:item/generated", "textures": {"layer0": f"{MOD}:item/netherite_mount_armor"}})
    write(DATA / "recipe/saddle.json", shaped(["lll", "l l", "i i"], {"l": "leather", "i": "iron_ingot"}, "saddle"))
    for metal, item in (("iron", "iron_ingot"), ("golden", "gold_ingot"), ("diamond", "diamond")):
        write(DATA / f"recipe/{metal}_mount_armor.json", shaped(["m m", "mlm", "m m"], {"m": item, "l": "leather"}, f"{metal}_horse_armor"))
    write(DATA / "recipe/netherite_mount_armor.json", {
        "type": "minecraft:smithing_transform", "template": {"item": "minecraft:netherite_upgrade_smithing_template"}, "base": {"item": "minecraft:diamond_horse_armor"},
        "addition": {"tag": "c:ingots/netherite"}, "result": {"id": f"{MOD}:netherite_mount_armor", "count": 1}})


if __name__ == "__main__":
    main()
