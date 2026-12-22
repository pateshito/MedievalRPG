#!/usr/bin/env python3
"""Writes the loot tables of the chests of the villages the mod builds: one per culture and kind of chest.

Run from the project root: python3 tools/village_loot.py
Each table has a common pool for its kind, a pool with the taste of the culture and coins.
"""
import json
import pathlib

OUT = pathlib.Path("src/main/resources/data/medievalrpg/loot_table/chests/village")


def item(name, weight=10, low=1, high=1, *functions):
    entry = {"type": "minecraft:item", "name": name if ":" in name else "minecraft:" + name, "weight": weight}
    applied = []
    if high > 1:
        applied.append({"function": "minecraft:set_count", "count": {"type": "minecraft:uniform", "min": low, "max": high}})
    applied.extend(functions)
    if applied:
        entry["functions"] = applied
    return entry


def nothing(weight):
    return {"type": "minecraft:empty", "weight": weight}


def pool(low, high, *entries):
    return {"rolls": {"type": "minecraft:uniform", "min": low, "max": high}, "entries": list(entries)}


def enchanted(low, high):
    return {"function": "minecraft:enchant_with_levels", "levels": {"type": "minecraft:uniform", "min": low, "max": high},
            "options": "#minecraft:on_random_loot"}


def worn(low=0.3, high=0.9):
    return {"function": "minecraft:set_damage", "damage": {"type": "minecraft:uniform", "min": low, "max": high}}


KINDS = {
    "home": [pool(2, 4, item("bread", 14, 1, 3), item("apple", 10, 1, 3), item("candle", 8, 1, 3), item("string", 8, 1, 4),
                  item("leather", 6, 1, 3), item("paper", 6, 1, 4), item("book", 4), item("clock", 1), item("shears", 2, 1, 1, worn())),
             pool(1, 1, item("medievalrpg:copper_coin", 12, 2, 9), item("medievalrpg:silver_coin", 1), nothing(8))],
    "store": [pool(3, 6, item("wheat", 12, 2, 8), item("potato", 9, 2, 6), item("carrot", 9, 2, 6), item("torch", 9, 2, 8),
                   item("coal", 8, 2, 6), item("glass_bottle", 5, 1, 4), item("lead", 3), item("saddle", 1),
                   item("medievalrpg:improved_wheat_seeds", 3, 1, 3), item("medievalrpg:repair_kit", 2)),
              pool(1, 1, item("medievalrpg:copper_coin", 12, 4, 16), item("medievalrpg:silver_coin", 2), nothing(6))],
    "pantry": [pool(3, 5, item("bread", 12, 1, 4), item("cooked_beef", 6, 1, 3), item("cooked_chicken", 6, 1, 3), item("honey_bottle", 5, 1, 2),
                    item("pumpkin_pie", 4, 1, 2), item("baked_potato", 8, 1, 4), item("medievalrpg:hearty_stew", 3),
                    item("medievalrpg:honey_mead", 4), item("medievalrpg:field_ration", 4, 1, 2)),
               pool(1, 1, item("medievalrpg:copper_coin", 10, 1, 8), nothing(8))],
    "smithy": [pool(3, 5, item("iron_ingot", 12, 1, 4), item("coal", 12, 2, 8), item("copper_ingot", 8, 2, 6), item("iron_nugget", 10, 3, 12),
                    item("gold_ingot", 3, 1, 2), item("flint", 6, 1, 4), item("medievalrpg:whetstone", 6), item("medievalrpg:repair_kit", 4)),
               pool(1, 1, item("iron_pickaxe", 4, 1, 1, worn()), item("iron_axe", 4, 1, 1, worn()), item("iron_sword", 3, 1, 1, worn()),
                    item("iron_helmet", 2, 1, 1, worn()), item("shield", 2, 1, 1, worn()), nothing(12))],
    "armory": [pool(2, 4, item("arrow", 14, 4, 16), item("bow", 5, 1, 1, worn()), item("leather_chestplate", 5, 1, 1, worn()),
                    item("chainmail_chestplate", 3, 1, 1, worn()), item("chainmail_helmet", 3, 1, 1, worn()), item("iron_sword", 4, 1, 1, worn()),
                    item("shield", 5, 1, 1, worn()), item("medievalrpg:whetstone", 6), item("medievalrpg:field_ration", 8, 1, 3)),
               pool(1, 1, item("medievalrpg:copper_coin", 10, 3, 12), item("crossbow", 2, 1, 1, enchanted(5, 14)), nothing(10))],
    "study": [pool(2, 4, item("paper", 12, 2, 8), item("book", 10, 1, 3), item("ink_sac", 8, 1, 3), item("feather", 8, 1, 4), item("map", 5),
                   item("compass", 3), item("experience_bottle", 4, 1, 3), item("lapis_lazuli", 6, 2, 6)),
              pool(1, 1, item("book", 4, 1, 1, enchanted(8, 20)), item("medievalrpg:silver_coin", 3), nothing(12))],
    "treasure": [pool(3, 5, item("gold_ingot", 10, 1, 5), item("iron_ingot", 10, 2, 6), item("emerald", 6, 1, 3), item("diamond", 3, 1, 2),
                      item("experience_bottle", 6, 1, 4), item("golden_apple", 3), item("name_tag", 3), item("lapis_lazuli", 6, 3, 9)),
                 pool(1, 1, item("book", 6, 1, 1, enchanted(15, 30)), item("iron_sword", 4, 1, 1, enchanted(10, 25)),
                      item("iron_chestplate", 3, 1, 1, enchanted(10, 25)), item("diamond_pickaxe", 1, 1, 1, worn(0.2, 0.7)), nothing(6)),
                 pool(1, 2, item("medievalrpg:copper_coin", 8, 15, 40), item("medievalrpg:silver_coin", 6, 1, 3))],
}

# What only the chests of a culture hold: {ordinary chests}, {treasure}.
CULTURES = {
    "towns": ([item("apple", 8, 1, 4), item("beetroot", 7, 1, 5), item("white_wool", 6, 1, 3), item("oak_sapling", 4, 1, 2), item("arrow", 6, 2, 8)],
              [item("iron_sword", 6, 1, 1, enchanted(12, 28)), item("ender_pearl", 4, 1, 2), item("golden_carrot", 5, 1, 4)]),
    "grove": ([item("birch_sapling", 6, 1, 2), item("glow_berries", 10, 2, 6), item("honeycomb", 6, 1, 4), item("spectral_arrow", 5, 2, 6),
               item("azure_bluet", 5, 1, 3), item("sweet_berries", 8, 2, 6)],
              [item("bow", 6, 1, 1, enchanted(12, 28)), item("spectral_arrow", 8, 6, 16), item("ender_pearl", 5, 1, 2)]),
    "camp": ([item("cooked_mutton", 8, 1, 3), item("bone", 10, 2, 6), item("leather", 8, 1, 5), item("rabbit_hide", 5, 1, 3), item("gunpowder", 5, 1, 3)],
             [item("iron_axe", 7, 1, 1, enchanted(12, 28)), item("goat_horn", 4), item("tnt", 4, 1, 3), item("chainmail_leggings", 5, 1, 1, enchanted(8, 18))]),
    "lodge": ([item("cocoa_beans", 8, 2, 6), item("melon_slice", 8, 2, 6), item("bamboo", 8, 3, 10), item("cooked_cod", 8, 1, 4), item("rabbit_foot", 2)],
              [item("crossbow", 6, 1, 1, enchanted(12, 28)), item("turtle_scute", 4, 1, 3), item("ender_pearl", 4, 1, 2)]),
    "peak": ([item("goat_horn", 1), item("snowball", 6, 4, 12), item("cooked_beef", 10, 2, 5), item("emerald", 3), item("white_wool", 6, 1, 4)],
             [item("emerald", 9, 2, 6), item("diamond", 4, 1, 2), item("iron_boots", 5, 1, 1, enchanted(12, 28))]),
    "hold": ([item("raw_iron", 9, 1, 4), item("raw_copper", 9, 2, 6), item("redstone", 7, 2, 7), item("medievalrpg:honey_mead", 7, 1, 2), item("raw_gold", 4, 1, 3)],
             [item("raw_gold", 8, 3, 8), item("iron_pickaxe", 6, 1, 1, enchanted(14, 30)), item("diamond", 5, 1, 3), item("netherite_scrap", 1)]),
    "warren": ([item("red_mushroom", 9, 1, 4), item("brown_mushroom", 9, 1, 4), item("slime_ball", 6, 1, 3), item("bone", 7, 1, 4), item("rotten_flesh", 5, 1, 4),
                item("gunpowder", 5, 1, 3), item("suspicious_stew", 4)],
               [item("tnt", 6, 1, 4), item("ender_pearl", 5, 1, 2), item("golden_carrot", 6, 1, 4), item("music_disc_cat", 2), item("golden_boots", 4, 1, 1, enchanted(10, 25))]),
    "workshop": ([item("medievalrpg:scrap", 14, 2, 8), item("copper_ingot", 9, 2, 6), item("coal", 9, 2, 8), item("redstone", 6, 1, 5),
                  item("medievalrpg:gear", 5, 1, 3), item("iron_nugget", 7, 2, 9)],
                 [item("medievalrpg:gear", 9, 2, 6), item("medievalrpg:boiler", 5), item("medievalrpg:economizer", 3), item("medievalrpg:headlamp", 3),
                  item("medievalrpg:drill", 2), item("medievalrpg:steam_cannon", 2), item("piston", 5, 1, 3)]),
    "cavern": ([item("amethyst_shard", 10, 2, 6), item("glow_ink_sac", 6, 1, 3), item("spider_eye", 7, 1, 3), item("string", 8, 2, 7), item("glowstone_dust", 6, 1, 5)],
               [item("amethyst_shard", 8, 4, 10), item("ender_pearl", 6, 1, 3), item("echo_shard", 2), item("iron_sword", 5, 1, 1, enchanted(16, 30)),
                item("phantom_membrane", 4, 1, 2)]),
}

for culture, (common, rich) in CULTURES.items():
    for kind, pools in KINDS.items():
        special = pool(1, 2, *rich) if kind == "treasure" else pool(1, 2, *common, nothing(8))
        table = {"type": "minecraft:chest", "pools": pools + [special], "random_sequence": f"medievalrpg:chests/village/{culture}/{kind}"}
        path = OUT / culture / f"{kind}.json"
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(table, indent=2) + "\n")
print("written", len(CULTURES) * len(KINDS), "tables")
