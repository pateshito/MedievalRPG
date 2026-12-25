#!/usr/bin/env python3
"""Writes the loot of the strongholds of the evil peoples: their chests, their troops, their captains and their lord.

Run from the project root: python3 tools/stronghold_loot.py
The chests of the rooms are the same everywhere; those of the captains and the vault of the great fortress are the good ones.
"""
import json
import pathlib

OUT = pathlib.Path("src/main/resources/data/medievalrpg/loot_table")


def uniform(low, high):
    return {"type": "minecraft:uniform", "min": low, "max": high}


def item(name, weight=10, low=1, high=1, *functions):
    entry = {"type": "minecraft:item", "name": name if ":" in name else "minecraft:" + name, "weight": weight}
    applied = [{"function": "minecraft:set_count", "count": uniform(low, high)}] if high > 1 else []
    applied.extend(functions)
    if applied:
        entry["functions"] = applied
    return entry


def nothing(weight):
    return {"type": "minecraft:empty", "weight": weight}


def pool(low, high, *entries, **more):
    return {"rolls": uniform(low, high) if low != high else low, "entries": list(entries), **more}


def enchanted(low, high):
    return {"function": "minecraft:enchant_with_levels", "levels": uniform(low, high), "options": "#minecraft:on_random_loot"}


def worn(low=0.4, high=0.9):
    return {"function": "minecraft:set_damage", "damage": uniform(low, high)}


def potion(name):
    return {"function": "minecraft:set_potion", "id": "minecraft:" + name}


def named(key, colour, **enchantments):
    """A weapon with a name, a story and its own enchantments. Those of the lords, in gold, and that of their king, in purple, tell their power too."""
    lore = [{"translate": f"item.medievalrpg.{key}.lore", "color": "gray", "italic": True}]
    if colour in ("gold", "dark_purple"):
        lore.append({"translate": f"item.medievalrpg.{key}.power", "color": "gold", "italic": False})
    return [{"function": "minecraft:set_enchantments", "enchantments": {"minecraft:" + k: v for k, v in enchantments.items()}},
            {"function": "minecraft:set_name", "target": "item_name", "name": {"translate": f"item.medievalrpg.{key}", "color": colour}},
            {"function": "minecraft:set_lore", "mode": "append", "lore": lore},
            {"function": "minecraft:set_components", "components": {"minecraft:rarity": "epic"}}]


PLAYER = {"condition": "minecraft:killed_by_player"}


def chance(value, looting=0):
    if not looting:
        return {"condition": "minecraft:random_chance", "chance": value}
    return {"condition": "minecraft:random_chance_with_enchanted_bonus", "enchantment": "minecraft:looting", "unenchanted_chance": value,
            "enchanted_chance": {"type": "minecraft:linear", "base": value + looting, "per_level_above_first": looting}}


def looting(low=0, high=1):
    return {"function": "minecraft:enchanted_count_increase", "enchantment": "minecraft:looting", "count": uniform(low, high)}


COPPER, SILVER, GOLD = "medievalrpg:copper_coin", "medievalrpg:silver_coin", "medievalrpg:gold_coin"

CHESTS = {
    "barracks": [pool(3, 6, item("arrow", 12, 8, 24), item("bone", 8, 2, 8), item("leather", 8, 2, 6), item("iron_ingot", 9, 2, 6), item("gunpowder", 6, 2, 6),
                      item("experience_bottle", 6, 1, 4), item("medievalrpg:field_ration", 8, 1, 3), item("medievalrpg:whetstone", 6, 1, 2)),
                 pool(1, 2, item("iron_helmet", 5, 1, 1, enchanted(8, 20)), item("iron_chestplate", 4, 1, 1, enchanted(8, 20)), item("iron_leggings", 4, 1, 1, enchanted(8, 20)),
                      item("iron_boots", 5, 1, 1, enchanted(8, 20)), item("shield", 4), item("diamond", 3), nothing(8)),
                 pool(1, 1, item(COPPER, 10, 10, 30), item(SILVER, 5, 1, 2))],
    "pantry": [pool(4, 7, item("cooked_beef", 12, 2, 6), item("cooked_porkchop", 10, 2, 6), item("bread", 10, 2, 6), item("golden_carrot", 5, 2, 6), item("honey_bottle", 6, 1, 3),
                    item("medievalrpg:hearty_stew", 6, 1, 2), item("medievalrpg:honey_mead", 7, 1, 3), item("medievalrpg:field_ration", 6, 1, 3)),
               pool(1, 1, item("golden_apple", 4), item(COPPER, 8, 5, 15), nothing(4))],
    "smithy": [pool(4, 6, item("iron_ingot", 12, 3, 9), item("gold_ingot", 7, 2, 6), item("coal", 10, 4, 12), item("diamond", 4, 1, 3), item("obsidian", 6, 2, 6),
                    item("medievalrpg:whetstone", 7, 1, 3), item("medievalrpg:repair_kit", 6, 1, 2)),
               pool(1, 2, item("iron_axe", 5, 1, 1, enchanted(12, 25)), item("iron_pickaxe", 5, 1, 1, enchanted(12, 25)), item("diamond_axe", 2, 1, 1, worn()),
                    item("diamond_pickaxe", 2, 1, 1, worn()), item("netherite_scrap", 1), nothing(5))],
    "armory": [pool(2, 4, item("arrow", 10, 12, 32), item("spectral_arrow", 8, 6, 16), item("iron_ingot", 8, 3, 8), item("medievalrpg:whetstone", 6, 1, 3), item("medievalrpg:repair_kit", 5)),
               pool(2, 3, item("iron_sword", 7, 1, 1, enchanted(15, 30)), item("bow", 7, 1, 1, enchanted(15, 30)), item("crossbow", 6, 1, 1, enchanted(15, 30)),
                    item("iron_chestplate", 6, 1, 1, enchanted(15, 30)), item("diamond_sword", 3, 1, 1, enchanted(5, 15)), item("diamond_helmet", 3, 1, 1, enchanted(5, 15)),
                    item("diamond_boots", 3, 1, 1, enchanted(5, 15)), item("diamond_horse_armor", 2)),
               pool(1, 1, item(SILVER, 8, 1, 3), nothing(4))],
    "shaman": [pool(3, 5, item("lapis_lazuli", 9, 4, 12), item("blaze_powder", 7, 1, 4), item("ghast_tear", 3), item("ender_pearl", 8, 1, 4), item("experience_bottle", 10, 3, 8),
                    item("glowstone_dust", 7, 2, 8), item("nether_wart", 7, 2, 6), item("amethyst_shard", 7, 3, 9)),
               pool(1, 2, item("book", 9, 1, 1, enchanted(20, 35)), item("potion", 5, 1, 1, potion("strong_healing")), item("potion", 4, 1, 1, potion("strong_strength")),
                    item("potion", 4, 1, 1, potion("long_fire_resistance")), item("medievalrpg:scroll_of_rebirth", 1)),
               pool(1, 1, item(SILVER, 6, 1, 2), nothing(5))],
    "vault": [pool(5, 8, item("diamond", 10, 2, 6), item("emerald", 10, 4, 12), item("gold_ingot", 10, 6, 18), item("gold_block", 5, 1, 3), item("experience_bottle", 8, 6, 16),
                   item("golden_apple", 7, 1, 3), item("ender_pearl", 5, 2, 6), item("netherite_scrap", 5, 1, 2), item("ancient_debris", 3, 1, 2)),
              pool(2, 3, item("diamond_sword", 6, 1, 1, enchanted(25, 39)), item("diamond_axe", 5, 1, 1, enchanted(25, 39)), item("diamond_pickaxe", 6, 1, 1, enchanted(25, 39)),
                   item("diamond_helmet", 5, 1, 1, enchanted(25, 39)), item("diamond_chestplate", 5, 1, 1, enchanted(25, 39)), item("diamond_leggings", 5, 1, 1, enchanted(25, 39)),
                   item("diamond_boots", 5, 1, 1, enchanted(25, 39)), item("bow", 4, 1, 1, enchanted(30, 39)), item("book", 9, 1, 1, enchanted(30, 39))),
              pool(1, 1, item("enchanted_golden_apple", 3), item("totem_of_undying", 4), item("netherite_ingot", 3), item("medievalrpg:scroll_of_rebirth", 4), item("music_disc_pigstep", 2), nothing(4)),
              pool(1, 1, item(GOLD, 8, 1, 3), item(SILVER, 8, 6, 14))],
    "harbour": [pool(4, 7, item("cod", 10, 3, 9), item("salmon", 9, 2, 7), item("string", 7, 2, 8), item("oak_planks", 9, 8, 24), item("lead", 4, 1, 2), item("dried_kelp", 6, 4, 12),
                     item("medievalrpg:honey_mead", 5, 1, 2), item("medievalrpg:field_ration", 6, 1, 3), item("gunpowder", 5, 2, 8), item("nautilus_shell", 2)),
                pool(0, 1, item("fishing_rod", 5, 1, 1, enchanted(10, 25)), item("compass", 5), item("map", 5), item("spyglass", 4), item("name_tag", 2)),
                pool(1, 1, item(COPPER, 10, 8, 24), item(SILVER, 4, 1, 2))],
}

# What the captain of each people keeps by their seat.
TREASURES = {
    "orc": [item("diamond_axe", 8, 1, 1, enchanted(18, 32)), item("diamond_chestplate", 6, 1, 1, enchanted(15, 28)), item("tnt", 6, 3, 8), item("goat_horn", 4)],
    "goblin": [item("ender_pearl", 8, 3, 8), item("diamond_pickaxe", 7, 1, 1, enchanted(18, 32)), item("emerald", 8, 5, 14), item("name_tag", 5, 1, 2), item("saddle", 4)],
    "dark_elf": [item("diamond_sword", 8, 1, 1, enchanted(18, 32)), item("bow", 7, 1, 1, enchanted(20, 35)), item("echo_shard", 5, 1, 3), item("book", 9, 1, 1, enchanted(25, 39))],
    "troll": [item("heavy_core", 1), item("breeze_rod", 5, 1, 3), item("diamond_leggings", 6, 1, 1, enchanted(15, 28)), item("diamond_helmet", 6, 1, 1, enchanted(15, 28)), item("raw_gold_block", 6, 1, 3)],
    "undead": [item("netherite_sword", 3, 1, 1, enchanted(10, 20)), item("soul_lantern", 6, 2, 5), item("wither_skeleton_skull", 4), item("book", 9, 1, 1, enchanted(25, 39))],
    "ratman": [item("ender_chest", 4), item("diamond_boots", 7, 1, 1, enchanted(18, 32)), item("fermented_spider_eye", 7, 3, 8), item("raw_iron_block", 6, 1, 3)],
    "lizardman": [item("trident", 6, 1, 1, enchanted(18, 32)), item("nautilus_shell", 6, 1, 4), item("heart_of_the_sea", 2), item("diamond_chestplate", 6, 1, 1, enchanted(15, 28))],
    "demon": [item("blaze_rod", 8, 3, 8), item("magma_cream", 7, 3, 9), item("diamond_sword", 7, 1, 1, enchanted(20, 35)), item("netherite_upgrade_smithing_template", 2)],
}
for people, own in TREASURES.items():
    CHESTS[people + "_treasure"] = [
        pool(4, 6, item("diamond", 9, 1, 4), item("emerald", 9, 2, 8), item("gold_ingot", 10, 4, 12), item("iron_ingot", 8, 5, 12), item("experience_bottle", 8, 4, 10),
             item("golden_apple", 5, 1, 2), item("lapis_lazuli", 6, 6, 14), item("netherite_scrap", 2)),
        pool(1, 2, *own),
        pool(1, 1, item("totem_of_undying", 1), item("medievalrpg:scroll_of_rebirth", 2), item("enchanted_golden_apple", 1), nothing(12)),
        pool(1, 1, item(GOLD, 2), item(SILVER, 8, 2, 7))]

TROOPS = {
    "rebel_orc": [item("leather", 8, 1, 2, looting()), item("iron_nugget", 10, 2, 6, looting()), item("cooked_beef", 6, 1, 2, looting())],
    "goblin_raider": [item("gold_nugget", 10, 1, 5, looting()), item("gunpowder", 6, 1, 2, looting()), item("rotten_flesh", 6, 1, 2, looting()), item("emerald", 1)],
    "fallen_dark_elf": [item("arrow", 10, 2, 6, looting()), item("amethyst_shard", 7, 1, 3, looting()), item("spider_eye", 6, 1, 2, looting()), item("ender_pearl", 2)],
    "war_troll": [item("bone", 10, 2, 5, looting()), item("raw_gold", 5, 1, 3, looting()), item("leather", 8, 1, 4, looting()), item("raw_iron", 7, 1, 4, looting())],
    "risen_soldier": [item("bone", 10, 1, 4, looting()), item("rotten_flesh", 8, 1, 3, looting()), item("soul_sand", 5, 1, 2, looting()), item("iron_nugget", 7, 2, 6, looting())],
    "ratman_raider": [item("string", 10, 1, 4, looting()), item("rotten_flesh", 6, 1, 2, looting()), item("copper_ingot", 7, 1, 4, looting()), item("fermented_spider_eye", 4)],
    "lizardman_hunter": [item("cod", 9, 1, 3, looting()), item("turtle_scute", 2), item("prismarine_shard", 8, 1, 4, looting()), item("leather", 7, 1, 2, looting())],
    "demon_legionary": [item("blaze_powder", 8, 1, 3, looting()), item("magma_cream", 6, 1, 2, looting()), item("gold_nugget", 9, 2, 7, looting()), item("quartz", 7, 1, 4, looting())],
}
CAPTAINS = {
    "orc": item("netherite_axe", 1, 1, 1, *named("gutsplitter", "red", sharpness=5, unbreaking=3, efficiency=3)),
    "goblin": item("diamond_sword", 1, 1, 1, *named("filcher", "yellow", looting=4, sharpness=4, unbreaking=3)),
    "dark_elf": item("netherite_sword", 1, 1, 1, *named("nightfang", "light_purple", sharpness=5, sweeping_edge=3, fire_aspect=1, unbreaking=3)),
    "troll": item("mace", 1, 1, 1, *named("bonecrusher", "green", density=4, wind_burst=1, unbreaking=3)),
    "undead": item("netherite_sword", 1, 1, 1, *named("gravebrand", "aqua", smite=5, sweeping_edge=3, unbreaking=3)),
    "ratman": item("diamond_sword", 1, 1, 1, *named("gnawer", "yellow", sharpness=5, looting=2, unbreaking=3)),
    "lizardman": item("netherite_axe", 1, 1, 1, *named("jawbone", "green", sharpness=5, efficiency=3, unbreaking=3)),
    "demon": item("netherite_sword", 1, 1, 1, *named("cinderbrand", "red", sharpness=4, fire_aspect=2, unbreaking=3)),
}
# The lords always leave their weapon and two pieces of their armour.
LORDS = {
    "warlord": item("netherite_axe", 1, 1, 1, *named("worldrender", "gold", sharpness=7, unbreaking=5, looting=3, mending=1)),
    "bomb_king": item("mace", 1, 1, 1, *named("shortfuse", "gold", density=5, wind_burst=2, unbreaking=5, mending=1)),
    "night_matron": item("netherite_sword", 1, 1, 1, *named("eclipse", "gold", sharpness=7, sweeping_edge=4, unbreaking=5, mending=1)),
    "mountain_eater": item("mace", 1, 1, 1, *named("avalanche", "gold", density=6, breach=3, unbreaking=5, mending=1)),
    "lich": item("netherite_axe", 1, 1, 1, *named("reaper", "gold", sharpness=6, looting=4, unbreaking=5, mending=1)),
    "plague_king": item("netherite_sword", 1, 1, 1, *named("plaguefang", "gold", sharpness=6, looting=4, unbreaking=5, mending=1)),
    "tide_lord": item("netherite_sword", 1, 1, 1, *named("stormtide", "gold", sharpness=7, knockback=2, unbreaking=5, mending=1)),
    "archdemon": item("netherite_sword", 1, 1, 1, *named("emberfall", "gold", sharpness=7, fire_aspect=3, unbreaking=5, mending=1)),
    "dark_king": item("netherite_sword", 1, 1, 1, *named("kingsbane", "dark_purple", sharpness=9, sweeping_edge=5, looting=4, unbreaking=5, mending=1)),
}

# What is in the halls of the guilds (stronghold/HallPlans.java): the house, the rooms below, and what the traps throw.
HALLS = {
    "lodgings": [pool(2, 4, item("bread", 10, 2, 5), item("torch", 10, 6, 16), item("arrow", 8, 8, 20), item("medievalrpg:field_ration", 8, 1, 3), item("medievalrpg:honey_mead", 6, 1, 2), item("medievalrpg:whetstone", 5)),
                 pool(1, 1, item(COPPER, 10, 8, 24), item("name_tag", 2), item("map", 5))],
    "supplies": [pool(3, 5, item("cooked_beef", 10, 3, 7), item("torch", 10, 8, 20), item("medievalrpg:field_ration", 8, 1, 3), item("arrow", 9, 12, 32), item("golden_carrot", 5, 2, 5)),
                 pool(1, 1, item("potion", 6, 1, 1, potion("healing")), item("potion", 3, 1, 1, potion("regeneration")), item("shield", 3))],
    "room": [pool(3, 5, item("iron_ingot", 10, 3, 8), item("gold_ingot", 8, 2, 7), item("emerald", 7, 2, 6), item("experience_bottle", 8, 3, 8), item("diamond", 4, 1, 2), item("medievalrpg:repair_kit", 5)),
             pool(1, 1, item("golden_apple", 5), item("book", 8, 1, 1, enchanted(18, 30)), item("potion", 5, 1, 1, potion("strong_healing"))),
             pool(1, 1, item(SILVER, 8, 1, 3), item(COPPER, 8, 12, 30))],
    "trap_arrows": [pool(6, 6, item("arrow", 10, 10, 16))],
    "trap_poison": [pool(5, 5, item("splash_potion", 8, 1, 1, potion("poison")), item("splash_potion", 6, 1, 1, potion("slowness")), item("arrow", 6, 6, 12))],
    "trap_fire": [pool(6, 6, item("fire_charge", 10, 4, 8))],
    "trap_wind": [pool(6, 6, item("wind_charge", 10, 6, 10))],
}
# The vault of each guild, that opens once for each player.
HALL_VAULTS = {
    "adventurers": [item("diamond_sword", 6, 1, 1, enchanted(30, 39)), item("bow", 6, 1, 1, enchanted(30, 39)), item("diamond_chestplate", 6, 1, 1, enchanted(30, 39)), item("trident", 2, 1, 1, enchanted(25, 35))],
    "merchants": [item(GOLD, 8, 3, 6), item("emerald_block", 7, 3, 7), item("gold_block", 7, 3, 6), item("shulker_box", 2)],
    "smiths": [item("netherite_ingot", 6, 1, 2), item("netherite_upgrade_smithing_template", 5, 1, 2), item("ancient_debris", 6, 2, 4), item("diamond_pickaxe", 6, 1, 1, enchanted(35, 39))],
    "mages": [item("book", 8, 1, 1, enchanted(35, 39)), item("experience_bottle", 7, 24, 48), item("enchanted_golden_apple", 4), item("end_crystal", 2, 1, 2)],
}
for name, own in HALL_VAULTS.items():
    HALLS[name] = [pool(4, 6, item("diamond", 9, 3, 7), item("emerald", 9, 6, 14), item("gold_ingot", 9, 8, 18), item("experience_bottle", 8, 6, 14), item("golden_apple", 6, 1, 3), item("netherite_scrap", 4, 1, 2)),
                   pool(2, 2, *own), pool(1, 1, item("totem_of_undying", 3), item("medievalrpg:scroll_of_rebirth", 4), item("enchanted_golden_apple", 2)), pool(1, 1, item(GOLD, 1, 2, 4))]
# The founders are called again and again: they leave a piece of their armour, and their weapon only now and then.
FOUNDERS = {
    "fallen_champion": item("netherite_sword", 1, 1, 1, *named("last_lesson", "gold", sharpness=6, sweeping_edge=4, unbreaking=5, mending=1)),
    "smuggler_queen": item("netherite_sword", 1, 1, 1, *named("fair_share", "gold", sharpness=5, looting=5, unbreaking=5, mending=1)),
    "forge_master": item("mace", 1, 1, 1, *named("first_hammer", "gold", density=5, fire_aspect=2, unbreaking=5, mending=1)),
    "lost_archmage": item("netherite_sword", 1, 1, 1, *named("fixed_star", "gold", sharpness=5, knockback=1, unbreaking=5, mending=1)),
}


def write(path, kind, pools):
    file = OUT / f"{path}.json"
    file.parent.mkdir(parents=True, exist_ok=True)
    file.write_text(json.dumps({"type": "minecraft:" + kind, "pools": pools, "random_sequence": "medievalrpg:" + path}, indent=2) + "\n")


for name, pools in CHESTS.items():
    write("chests/stronghold/" + name, "chest", pools)
for name, entries in TROOPS.items():
    write("entities/" + name, "entity", [pool(1, 1, *entries), pool(1, 1, item(COPPER, 1, 2, 8, looting(0, 3)), conditions=[PLAYER, chance(0.5, 0.1)]),
                                         pool(1, 1, item("iron_ingot", 6), item(SILVER, 2), item("diamond", 1), item("experience_bottle", 4), conditions=[PLAYER, chance(0.1, 0.03)])])
for name, weapon in CAPTAINS.items():
    write("entities/captain/" + name, "entity", [
        pool(1, 1, item("diamond", 1, 2, 5, looting())), pool(1, 1, item(SILVER, 1, 4, 9, looting(0, 2))), pool(1, 1, item(GOLD), conditions=[PLAYER, chance(0.5, 0.1)]),
        pool(1, 1, weapon, conditions=[PLAYER, chance(0.5, 0.1)]), pool(1, 1, item("medievalrpg:black_letter"), conditions=[PLAYER, chance(0.25, 0.05)]), pool(2, 2, item("golden_apple", 4), item("experience_bottle", 6, 5, 12), item("book", 5, 1, 1, enchanted(25, 39)), item("netherite_scrap", 3))])
for name, weapon in LORDS.items():
    pieces = [item(f"medievalrpg:{name}_{piece}", 1) for piece in ("helmet", "chestplate", "leggings", "boots")]
    write("entities/" + name, "entity", [
        pool(1, 1, weapon), pool(1, 1, *pieces[:2]), pool(1, 1, *pieces[2:]), pool(1, 1, item("netherite_ingot", 1, 1, 3)), pool(1, 1, item("diamond", 1, 6, 12)),
        pool(1, 1, item(GOLD, 1, 3, 6)), pool(1, 1, item("totem_of_undying", 1), item("enchanted_golden_apple", 1), item("medievalrpg:scroll_of_rebirth", 1)),
        pool(1, 1, item("nether_star", 1), nothing(3))] if name != "dark_king" else [
        pool(1, 1, weapon), *(pool(1, 1, piece) for piece in pieces), pool(1, 1, item("netherite_ingot", 1, 4, 8)), pool(1, 1, item("diamond", 1, 16, 32)),
        pool(1, 1, item(GOLD, 1, 12, 20)), pool(1, 1, item("nether_star", 1)), pool(1, 1, item("enchanted_golden_apple", 1, 1, 2)), pool(1, 1, item("medievalrpg:scroll_of_rebirth", 1))])
for name, pools in HALLS.items():
    write("chests/stronghold/hall/" + name, "chest", pools)
# Everybody meets the Corrector once, at the end of the story: he leaves all he has.
write("entities/corrector", "entity", [
    pool(1, 1, item("netherite_sword", 1, 1, 1, *named("red_quill", "gold", sharpness=7, sweeping_edge=4, unbreaking=5, mending=1))), *(pool(1, 1, item(f"medievalrpg:corrector_{piece}", 1)) for piece in ("helmet", "chestplate", "leggings", "boots")),
    pool(1, 1, item("diamond", 1, 6, 12)), pool(1, 1, item(GOLD, 1, 3, 6)), pool(1, 1, item("netherite_ingot", 1, 1, 3))])
for name, weapon in FOUNDERS.items():
    write("entities/" + name, "entity", [
        pool(1, 1, *(item(f"medievalrpg:{name}_{piece}", 1) for piece in ("helmet", "chestplate", "leggings", "boots"))), pool(1, 1, weapon, conditions=[chance(0.4, 0.05)]),
        pool(1, 1, item("diamond", 1, 3, 7)), pool(1, 1, item(GOLD, 1, 1, 3)), pool(1, 1, item("netherite_scrap", 3, 1, 2), item("golden_apple", 5, 1, 3), item("book", 5, 1, 1, enchanted(28, 39)))])
write("spawners/guild_seal", "chest", [pool(1, 1, item("medievalrpg:guild_seal", 1)), pool(1, 1, item("golden_carrot", 6, 2, 4), item("experience_bottle", 6, 2, 6), item("arrow", 5, 8, 16), item("iron_ingot", 5, 2, 5), item("emerald", 4, 1, 4))])
# What the king of the Crown leaves when an enemy kills him.
write("entities/king", "generic", [pool(1, 1, item("netherite_ingot", 1, 4, 8)), pool(1, 1, item("diamond", 1, 16, 32)), pool(1, 1, item(GOLD, 1, 12, 20)),
                                   pool(1, 1, item("nether_star", 1)), pool(1, 1, item("enchanted_golden_apple", 1, 1, 2)), pool(1, 1, item("medievalrpg:scroll_of_rebirth", 1))])
# What the champion of a village carries, and what taking a village or setting it free is worth.
write("siege/champion", "gift", [pool(1, 1, item(SILVER, 1, 5, 10)), pool(1, 1, item("golden_apple", 3), item("diamond", 5, 1, 3), item("shield", 4, 1, 1, enchanted(20, 32)), item("iron_chestplate", 3, 1, 1, enchanted(25, 39))),
                                 pool(1, 1, item("medievalrpg:royal_pardon", 2), nothing(3))])
write("siege/conquest", "gift", [pool(1, 1, item(GOLD, 1, 2, 4)), pool(3, 5, item("emerald", 10, 6, 16), item("diamond", 6, 2, 5), item("gold_ingot", 9, 4, 12), item("iron_ingot", 9, 8, 20), item("golden_carrot", 6, 6, 14),
                                                                      item("book", 6, 1, 1, enchanted(25, 39)), item("medievalrpg:repair_kit", 5, 1, 3)), pool(1, 1, item("medievalrpg:war_banner", 1), nothing(1))])
write("siege/free", "gift", [pool(1, 1, item(GOLD, 1, 2, 4)), pool(2, 4, item("emerald", 10, 6, 16), item("diamond", 6, 2, 4), item("golden_apple", 4, 1, 2), item("medievalrpg:hearty_stew", 7, 2, 4),
                                                                  item("book", 6, 1, 1, enchanted(25, 39)), item("medievalrpg:repair_kit", 5, 1, 3))])
# What the pirates have in their holds, more the larger the ship, and what they have on them.
SPOILS = [item("medievalrpg:cutlass", 5, 1, 1, enchanted(8, 20)), item("gold_ingot", 9, 3, 8), item("emerald", 9, 3, 9), item(SILVER, 9, 3, 8), item("diamond", 4, 1, 3), item("golden_apple", 3), item("spyglass", 3), item("compass", 3), item("nautilus_shell", 4, 1, 2),
          item("prismarine_crystals", 3, 3, 8), item("experience_bottle", 6, 3, 8), item("book", 5, 1, 1, enchanted(18, 34)), item("crossbow", 3, 1, 1, enchanted(15, 30))]
STORES = [item("gunpowder", 8, 4, 12), item("cooked_cod", 8, 4, 10), item("spruce_planks", 9, 12, 32), item("arrow", 6, 8, 24), item("iron_ingot", 7, 3, 9), item("string", 5, 3, 9), item("black_wool", 4, 2, 6), item("bread", 7, 3, 8)]
for name, goods, stores, gold in (("sloop", (4, 6), (3, 5), (1, 2)), ("caravel", (7, 10), (4, 6), (2, 4)), ("galleon", (12, 16), (6, 9), (5, 8))):
    write("chests/sea/pirate_" + name, "chest", [pool(*goods, *SPOILS), pool(*stores, *STORES), pool(1, 1, item(GOLD, 1, *gold)), pool(1, 1, item("heart_of_the_sea", 1), nothing({"sloop": 9, "caravel": 5, "galleon": 2}[name])), pool(1, 1, item("medievalrpg:treasure_map", 2), nothing({"sloop": 5, "caravel": 2, "galleon": 1}[name]))])
write("entities/pirate", "entity", [pool(1, 1, item("gunpowder", 5, 1, 2), item("bread", 4), item("arrow", 5, 2, 6), item("gold_nugget", 6, 2, 6), nothing(5)), pool(1, 1, item(COPPER, 1, 3, 9, looting(0, 3)), conditions=[PLAYER, chance(0.6, 0.1)]),
                                    pool(1, 1, item("medievalrpg:cutlass", 1), conditions=[PLAYER, chance(0.06, 0.02)])])
write("entities/pirate_captain", "entity", [pool(1, 1, item("diamond", 1, 2, 5, looting())), pool(1, 1, item(GOLD, 1, 1, 2)), pool(1, 1, item("medievalrpg:captain_sabre", 1), conditions=[PLAYER, chance(0.4, 0.08)]), pool(1, 1, item("medievalrpg:tricorne", 1), conditions=[PLAYER, chance(0.4, 0.08)]),
                                            pool(1, 1, item("medievalrpg:treasure_map", 1), conditions=[PLAYER, chance(0.65, 0.1)]), pool(1, 1, item("golden_apple", 4), item("experience_bottle", 6, 5, 12), item("book", 5, 1, 1, enchanted(25, 39)))])
# What they buried on their islands: always one of the things they were famous for.
RELICS = [item("netherite_boots", 4, 1, 1, *named("boatswain_boots", "aqua", protection=5, depth_strider=3, feather_falling=6, unbreaking=5, mending=1)), item("trident", 4, 1, 1, *named("bad_blood", "aqua", impaling=7, loyalty=3, channeling=1, unbreaking=5, mending=1)),
          item("netherite_helmet", 4, 1, 1, *named("diver_helmet", "aqua", protection=5, respiration=5, aqua_affinity=1, unbreaking=5, mending=1)), item("crossbow", 4, 1, 1, *named("last_word", "aqua", quick_charge=4, multishot=1, piercing=1, unbreaking=5, mending=1)),
          item("medievalrpg:captain_sabre", 3, 1, 1, enchanted(30, 39)), item("medievalrpg:tricorne", 3)]
write("chests/stronghold/isle/treasure", "chest", [pool(1, 1, *RELICS), pool(1, 1, item(GOLD, 1, 9, 15)), pool(1, 1, item("diamond", 1, 6, 12)), pool(1, 1, item("heart_of_the_sea", 1)), pool(7, 10, *SPOILS), pool(2, 3, item("gold_block", 5, 1, 3), item("emerald_block", 4, 1, 2), item("enchanted_golden_apple", 1), item("netherite_scrap", 3, 1, 3))])
write("chests/stronghold/isle/hoard", "chest", [pool(5, 8, *SPOILS), pool(1, 1, item(GOLD, 1, 3, 6)), pool(1, 1, item("medievalrpg:treasure_map", 1), nothing(3)), pool(1, 2, item("gold_block", 5), item("diamond", 5, 2, 5), item("golden_apple", 5, 1, 2))])
write("chests/stronghold/isle/camp", "chest", [pool(5, 8, *STORES), pool(2, 4, *SPOILS), pool(1, 1, item("cocoa_beans", 3, 3, 8), item("melon_slice", 5, 4, 9), item("honey_bottle", 3, 1, 3))])
print("written", len(CHESTS), "chests,", len(TROOPS), "troops,", len(CAPTAINS), "captains and", len(LORDS), "lords")
