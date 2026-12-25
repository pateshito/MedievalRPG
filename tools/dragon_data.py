#!/usr/bin/env python3
"""Writes what the dragons need besides their bodies (tools/dragon_art.py): where their lairs stand, what these hold and what they leave.

Run from the project root: python3 tools/dragon_data.py
"""
import json
import pathlib

from stronghold_loot import enchanted, item, nothing, pool

MOD = "medievalrpg"
DATA = pathlib.Path("src/main/resources/data")
OWN = DATA / MOD
BIOMES = {
    "fire": ["#minecraft:is_badlands", "#minecraft:is_savanna", "minecraft:desert", "minecraft:windswept_gravelly_hills"],
    "ice": ["minecraft:snowy_plains", "minecraft:ice_spikes", "minecraft:snowy_taiga", "minecraft:grove", "minecraft:snowy_slopes", "minecraft:frozen_peaks"],
    "venom": ["minecraft:swamp", "minecraft:mangrove_swamp", "minecraft:dark_forest", "#minecraft:is_jungle", "minecraft:mushroom_fields"],
    "storm": ["minecraft:jagged_peaks", "minecraft:stony_peaks", "minecraft:meadow", "minecraft:cherry_grove", "minecraft:windswept_hills", "minecraft:windswept_forest", "minecraft:old_growth_pine_taiga"],
}
MODDED = {"fire": ["#c:is_badlands", "#c:is_desert"], "ice": ["#c:is_snowy/overworld"], "venom": ["#c:is_swamp"], "storm": ["#c:is_mountain/peak"]}
# What each has more of than the others: (item, weight, least, most).
OWN_THINGS = {
    "fire": [("blaze_rod", 10, 3, 8), ("magma_cream", 8, 4, 9), ("netherite_scrap", 4, 1, 2), ("fire_charge", 8, 6, 14)],
    "ice": [("blue_ice", 10, 6, 16), ("amethyst_shard", 10, 8, 20), ("diamond", 5, 2, 5), ("lapis_lazuli", 8, 12, 30)],
    "venom": [("emerald", 9, 5, 14), ("fermented_spider_eye", 8, 3, 7), ("golden_apple", 6, 1, 3), ("slime_ball", 8, 8, 20)],
    "storm": [("lightning_rod", 8, 3, 8), ("phantom_membrane", 9, 3, 8), ("breeze_rod", 7, 2, 6), ("amethyst_shard", 8, 8, 20)],
}


# The stages before the last one: how often each is found beside the others, and how much less it leaves and guards.
WEIGHT = {1: 4, 2: 3, 3: 2, 4: 1}
LEAVES = {1: dict(scales=(2, 3), egg=0.1, coins=(1, 2), gems=(1, 1)), 2: dict(scales=(4, 6), egg=0.25, coins=(2, 4), gems=(1, 2)), 3: dict(scales=(6, 9), egg=0.5, coins=(3, 6), gems=(2, 2))}
GUARDS = {1: dict(coins=(1, 1), rolls=(2, 3), own=(1, 2), scales=(1, 1)), 2: dict(coins=(1, 3), rolls=(3, 4), own=(1, 3), scales=(1, 2)), 3: dict(coins=(2, 4), rolls=(3, 6), own=(2, 3), scales=(2, 3))}


def plan(kind, stage):
    return f"lair_{kind}" + ("" if stage == 4 else f"_{stage}")


def write(path, content):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8")


def coins(low, high):
    return item(f"{MOD}:gold_coin", 10, low, high)


def table(kind, *pools):
    return {"type": f"minecraft:{kind}", "pools": list(pools)}


def main():
    calm = {"bounding_box": "full", "spawns": []}
    for kind, biomes in BIOMES.items():
        write(OWN / f"tags/worldgen/biome/has_structure/{kind}_lair.json", {"values": biomes + [{"id": one, "required": False} for one in MODDED[kind]]})
        for stage in WEIGHT:
            write(OWN / f"worldgen/structure/{plan(kind, stage)}.json", {
                "type": f"{MOD}:stronghold", "biomes": f"#{MOD}:has_structure/{kind}_lair",
                "spawn_overrides": {who: calm for who in ("monster", "creature", "ambient", "underground_water_creature", "axolotls")},
                "step": "surface_structures", "terrain_adaptation": "none", "plan": plan(kind, stage), "from_origin": 450, "steepest": 52})
        scale = f"{MOD}:{kind}_dragon_scale"
        write(OWN / f"loot_table/chests/stronghold/lair/hoard_{kind}.json", table("chest", pool(2, 4, *(item(*one) for one in OWN_THINGS[kind])), pool(1, 1, item(scale, 1, 2, 4)),
              pool(1, 2, item("book", 3, 1, 1, enchanted(24, 34)), item("diamond_sword", 1, 1, 1, enchanted(18, 28)), item("diamond_chestplate", 1, 1, 1, enchanted(18, 28)), nothing(3))))
        write(OWN / f"loot_table/entities/wild_{kind}_dragon.json", table("entity", pool(1, 1, item(scale, 1, 9, 13)), pool(1, 1, item(f"{MOD}:{kind}_dragon_egg")), pool(1, 1, coins(5, 8)),
              pool(2, 3, item("diamond", 6, 3, 6), item("emerald", 6, 8, 16), item("netherite_scrap", 2, 1, 3), item("experience_bottle", 5, 8, 16), item("enchanted_golden_apple", 1))))
        for stage, has in LEAVES.items():
            egg = pool(1, 1, item(f"{MOD}:{kind}_dragon_egg"))
            egg["conditions"] = [{"condition": "minecraft:random_chance", "chance": has["egg"]}]
            write(OWN / f"loot_table/entities/wild_{kind}_dragon_{stage}.json", table("entity", pool(1, 1, item(scale, 1, *has["scales"])), egg, pool(1, 1, coins(*has["coins"])),
                  pool(*has["gems"], item("diamond", 6, 1, stage + 1), item("emerald", 6, 2 * stage, 4 * stage), *([item("netherite_scrap", 2, 1, 2)] if stage == 3 else []), item("experience_bottle", 5, 3 * stage, 5 * stage))))
        for stage, has in GUARDS.items():
            write(OWN / f"loot_table/chests/stronghold/lair/hoard_{kind}_{stage}.json", table("chest", pool(*has["own"], *(item(*one) for one in OWN_THINGS[kind])), pool(1, 1, item(scale, 1, *has["scales"])),
                  *([pool(1, 1, item("book", 3, 1, 1, enchanted(12 + 4 * stage, 18 + 4 * stage)), nothing(5 - stage))] if stage > 1 else [])))
        write(OWN / f"loot_table/entities/{kind}_dragon.json", table("entity", pool(1, 1, item(scale, 1, 1, 3))))
        write(OWN / f"loot_table/blocks/{kind}_dragon_egg.json", {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{kind}_dragon_egg"}]}]})
    write(OWN / "loot_table/chests/stronghold/lair/hoard.json", table("chest", pool(1, 1, coins(2, 5)),
          pool(4, 7, item("gold_ingot", 12, 4, 12), item("emerald", 9, 3, 9), item("diamond", 6, 1, 4), item("gold_block", 3, 1, 2), item("golden_apple", 4, 1, 2), item("ancient_debris", 2), item("saddle", 3),
               item("diamond_horse_armor", 3), item("golden_helmet", 3, 1, 1, enchanted(10, 20)), item("golden_sword", 3, 1, 1, enchanted(10, 20)), item("clock", 3), item("experience_bottle", 6, 4, 10))))
    for stage, has in GUARDS.items():
        write(OWN / f"loot_table/chests/stronghold/lair/hoard_{stage}.json", table("chest", pool(1, 1, coins(*has["coins"])),
              pool(*has["rolls"], item("gold_ingot", 12, 2, 3 * stage), item("emerald", 9, 2, 2 + 2 * stage), item("diamond", 2 + stage, 1, stage), item("golden_apple", 3), item("saddle", 3), item("golden_carrot", 5, 2, 3 + stage),
                   item("golden_horse_armor", 2), item("clock", 3), item("experience_bottle", 6, 2, 3 * stage))))
    write(OWN / "tags/item/dragon_feast.json", {"values": ["minecraft:golden_carrot", "minecraft:golden_apple", "minecraft:enchanted_golden_apple", f"{MOD}:hearty_stew"]})
    write(OWN / "loot_table/gifts/dragon.json", table("gift", pool(1, 1, item(f"{MOD}:silver_coin", 1, 12, 24)), pool(2, 2, item("emerald", 8, 3, 8), item("gold_ingot", 8, 4, 10), item("diamond", 4, 1, 3), item("experience_bottle", 5, 4, 8), item("golden_apple", 3))))
    write(OWN / "loot_table/siege/dragon.json", table("gift", pool(1, 1, coins(2, 4)), pool(1, 1, *(item(f"{MOD}:{kind}_dragon_scale", 1, 2, 3) for kind in BIOMES)),
          pool(2, 3, item("emerald", 10, 6, 14), item("diamond", 6, 2, 4), item("experience_bottle", 6, 6, 12), item("golden_apple", 4, 1, 2))))
    write(OWN / "worldgen/structure_set/lairs.json", {"structures": [{"structure": f"{MOD}:{plan(kind, stage)}", "weight": WEIGHT[stage]} for kind in BIOMES for stage in WEIGHT],
          "placement": {"type": "minecraft:random_spread", "spacing": 36, "separation": 16, "salt": 770151305}})
    path = OWN / "tags/worldgen/structure/stronghold.json"
    tag = json.loads(path.read_text())
    tag["values"] += [one for kind in BIOMES for stage in WEIGHT for one in [f"{MOD}:{plan(kind, stage)}"] if one not in tag["values"]]
    write(path, tag)
    path = DATA / "c/tags/entity_type/bosses.json"
    tag = json.loads(path.read_text()) if path.exists() else {"values": []}
    tag["values"] += [f"{MOD}:wild_{kind}_dragon" for kind in BIOMES if f"{MOD}:wild_{kind}_dragon" not in tag["values"]]
    write(path, tag)


if __name__ == "__main__":
    main()
