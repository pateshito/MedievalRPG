#!/usr/bin/env python3
"""Writes the data of the accessories: the slot of each, where those that are found are, and the recipes of those that are crafted.

Run from the project root: python3 tools/accessory_data.py   (and then tools/advancements.py, for the recipe book)
The accessories are those of accessory/Trinket.java. The shops and the deeds that give the others are in accessory/TrinketSources.java.
"""
import json
import pathlib
import re

MOD = "medievalrpg"
DATA = pathlib.Path("src/main/resources/data")
OURS = DATA / MOD
SOURCE = pathlib.Path("src/main/java/rpg/medievalrpg/accessory/Trinket.java").read_text()
SLOTS = {name.lower(): slot.lower() for name, slot in re.findall(r"^    ([A-Z_]+)\(Slots\.([A-Z]+),", SOURCE, re.M)}

# How many of each there are, one unless it is said.
SIZES = {"curio": 1, "head": 1, "necklace": 1, "back": 1, "body": 1, "bracelet": 1, "hands": 1, "ring": 2, "belt": 1, "charm": 1}
OLD = {"back": ["#medievalrpg:back_accessories"], "belt": ["medievalrpg:coin_pouch"]}

KILLED = [{"condition": "minecraft:killed_by_player"}]
HOARDS = lambda kind: [f"{MOD}:chests/stronghold/lair/hoard_{kind}"]
YOUNG = lambda kind: [f"{MOD}:chests/stronghold/lair/hoard_{kind}_{stage}" for stage in (1, 2, 3)]

# What: (loot tables, chance, only if a player killed it, in place of the rest)
FOUND = {
    # The world.
    "ember_ring": (["minecraft:chests/nether_bridge"], 0.2),
    "gladiator_bracelet": (["minecraft:chests/trial_chambers/reward", "minecraft:chests/trial_chambers/reward_ominous"], 0.12),
    "echo_charm": (["minecraft:chests/ancient_city"], 0.2),
    "runner_sash": (["minecraft:chests/pillager_outpost"], 0.4),
    "sun_amulet": (["minecraft:archaeology/desert_pyramid"], 0.2, False, True),
    "fisher_ring": (["minecraft:gameplay/fishing"], 0.03, False, True),
    "piglin_ring": (["minecraft:gameplay/piglin_bartering"], 0.03),
    # Its monsters.
    "pearl_necklace": (["minecraft:entities/elder_guardian"], 1, True),
    "moon_amulet": (["minecraft:entities/witch"], 0.08, True),
    "cloud_feather": (["minecraft:entities/phantom"], 0.08, True),
    # The dragons' hoards.
    "frost_ring": (HOARDS("ice"), 0.55), "venom_ring": (HOARDS("venom"), 0.55), "storm_bracelet": (HOARDS("storm"), 0.55), "everflame_pendant": (HOARDS("fire"), 0.55),
    # The villages of two peoples, their fortresses and the halls under the guilds.
    "giant_ring": ([f"{MOD}:chests/village/peak/treasure"], 0.3),
    "silk_gloves": ([f"{MOD}:chests/stronghold/dark_elf_treasure"], 0.35),
    "feathered_cap": ([f"{MOD}:chests/stronghold/hall/adventurers"], 0.35),
    "gliding_cape": ([f"{MOD}:chests/stronghold/hall/mages"], 0.35),
    "militia_tabard": ([f"{MOD}:siege/defend"], 0.4),
    # The captains.
    "blood_ring": ([f"{MOD}:entities/captain/dark_elf"], 0.15, True),
    "bone_trophy": ([f"{MOD}:entities/captain/orc"], 0.15, True),
    "captain_coat": ([f"{MOD}:entities/pirate_captain"], 0.25, True),
}
# The lords always have theirs.
FOUND.update({what: ([f"{MOD}:entities/{who}"], 1) for what, who in {
    "champion_belt": "warlord", "goblin_firecracker": "bomb_king", "night_cloak": "night_matron", "troll_hide": "mountain_eater", "soul_lantern": "lich",
    "plague_mask": "plague_king", "tide_conch": "tide_lord", "molten_gloves": "archdemon", "fallen_crown": "dark_king", "champion_relic": "fallen_champion",
    "lucky_coin": "smuggler_queen", "forge_apron": "forge_master", "hourglass": "lost_archmage"}.items()})
# A young dragon has had less time to gather things.
YOUNG_ONES = {"frost_ring": "ice", "venom_ring": "venom", "storm_bracelet": "storm", "everflame_pendant": "fire"}

CRAFTED = {
    "tooth_necklace": (["sss", "b b", "beb"], {"s": "string", "b": "bone", "e": "spider_eye"}),
    "flower_crown": (["fff", "fvf"], {"f": "#minecraft:small_flowers", "v": "vine"}),
    "archer_bracer": (["lil", "s s", "lil"], {"l": "leather", "i": "iron_nugget", "s": "string"}),
    "rabbit_charm": (["s", "g", "r"], {"s": "string", "g": "gold_ingot", "r": "rabbit_foot"}),
    "fur_mantle": (["wlw", "wlw", "w w"], {"w": "#minecraft:wool", "l": "leather"}),
    "pocket_magnet": (["i i", "g g", "scs"], {"i": "iron_ingot", "g": f"{MOD}:gear", "s": f"{MOD}:scrap", "c": "copper_ingot"}),
    "rune_belt": (["lrl", "ogo"], {"l": "leather", "r": f"{MOD}:runestone", "o": "gold_ingot", "g": "diamond"}),
}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


def modifier(name, what, tables, chance, killed=False, replace=False):
    each = [{"condition": "neoforge:loot_table_id", "loot_table_id": table} for table in tables]
    conditions = each if len(each) == 1 else [{"condition": "minecraft:any_of", "terms": each}]
    if killed:
        conditions += KILLED
    if chance < 1:
        conditions.append({"condition": "minecraft:random_chance", "chance": chance})
    value = {"type": f"{MOD}:found", "conditions": conditions, "item": f"{MOD}:{what}"}
    if replace:
        value["replace"] = True
    write(OURS / "loot_modifiers" / f"{name}.json", value)
    return f"{MOD}:{name}"


def main():
    assert SLOTS and not (set(FOUND) | set(CRAFTED)) - set(SLOTS), "an accessory that is not in Trinket.java"
    for slot in SIZES:
        if slot != "curio":
            write(DATA / "curios/tags/item" / f"{slot}.json", {"values": OLD.get(slot, []) + [f"{MOD}:{what}" for what, where in SLOTS.items() if where == slot]})
    write(OURS / "curios/entities/player.json", {"entities": ["player"], "slots": list(SIZES)})
    for slot, size in SIZES.items():
        if size > 1:
            write(OURS / "curios/slots" / f"{slot}.json", {"size": size})
    for old in (OURS / "loot_modifiers").glob("*.json"):
        old.unlink()
    names = [modifier(what, what, *how) for what, how in FOUND.items()]
    names += [modifier(what + "_young", what, YOUNG(kind), 0.3) for what, kind in YOUNG_ONES.items()]
    write(DATA / "neoforge/loot_modifiers/global_loot_modifiers.json", {"replace": False, "entries": names})
    for what, (pattern, key) in CRAFTED.items():
        full = lambda i: {"tag": i[1:]} if i[0] == "#" else {"item": i if ":" in i else "minecraft:" + i}
        write(OURS / "recipe" / f"{what}.json", {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": pattern,
                                                 "key": {k: full(v) for k, v in key.items()}, "result": {"id": f"{MOD}:{what}", "count": 1}})
    print(len(SLOTS), "accessories,", len(FOUND), "found,", len(CRAFTED), "crafted")


if __name__ == "__main__":
    main()
