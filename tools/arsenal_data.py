#!/usr/bin/env python3
"""Writes the data of the weapons: the metals and their ores, the recipes, the tags, the loot and the arcs of Better Combat.

Run from the project root: python3 tools/arsenal_data.py   (and then tools/advancements.py, for the recipe book)
Only the weapons of wood and stone come out of the crafting table: the rest are made from parts at a table of their own, by arsenal/Forging.java.
The sorts, the metals and the weapons with a name are those of arsenal/Kind.java, Make.java and Relic.java. The shops and the deeds that give
some of those with a name are in arsenal/RelicSources.java, and all the words in tools/arsenal_words.py.
"""
import json
import pathlib
import re
import shutil

import arsenal_words
import loot_index

MOD = "medievalrpg"
DATA = pathlib.Path("src/main/resources/data")
OURS = DATA / MOD
JAVA = pathlib.Path("src/main/java/rpg/medievalrpg/arsenal")


def names(file, pattern):
    return re.findall(pattern, (JAVA / file).read_text(), re.M)


KINDS = [name.lower() for name in names("Kind.java", r"^    ([A-Z_]+)\(Family")]
MAKES = [{"WOOD": "wooden"}.get(name, name.lower()) for name in names("Make.java", r"^    ([A-Z]+)\((?:Tiers|BlockTags)") if name != "RELIC"]
RELICS = {name.lower(): kind.lower() for name, kind in names("Relic.java", r"^    ([A-Z_]+)\(([A-Z_]+), [A-Z]+")}
OWN = ["copper", "bronze", "silver", "steel", "mithril"]
SWORDS = ["dagger", "rapier", "katana", "scimitar", "greatsword"]
THROWN = ["throwing_knife", "throwing_axe"]
BOWS = ["longbow", "shortbow"]

MATERIAL = {"wooden": "#minecraft:planks", "stone": "#minecraft:stone_tool_materials", "copper": "#c:ingots/copper", "bronze": "#c:ingots/bronze", "silver": "#c:ingots/silver",
            "steel": "#c:ingots/steel", "mithril": "#c:ingots/mithril"}
AT_HAND = ["wooden", "stone"]
# x is the metal, s a stick, t string and h a tripwire hook. No two alike, nor like anything of Minecraft made of the same.
PATTERNS = {
    "dagger": (" x", "s "), "rapier": ("  x", " x ", "s  "), "katana": ("  x", " x ", "st "), "scimitar": (" xx", " x ", "s  "),
    "greatsword": (" x ", "xxx", " s "), "battleaxe": ("xxx", "xsx", " s "), "warhammer": ("xx ", "xxs", "xx "),
    "spear": ("  x", " s ", "s  "), "halberd": (" xx", " sx", "s  "), "scythe": ("xxx", " s ", "s  "), "quarterstaff": ("  x", " s ", "x  "),
    "longbow": (" st", "x t", " st"), "shortbow": ("st", "xt"), "heavy_crossbow": ("xxx", "tht", " s "), "throwing_knife": ("xs", "x "), "throwing_axe": ("xx", "xs"),
    "sword": ("x", "x", "s"), "axe": ("xx", "xs", " s")}
MANY = {"throwing_knife": 4, "throwing_axe": 3}
WITH = {"s": "minecraft:stick", "t": "minecraft:string", "h": "minecraft:tripwire_hook"}

CRAFTED = {
    "steam_halberd": ((" gx", " wb", "g  "), {"x": "#c:ingots/steel", "g": f"{MOD}:gear", "b": f"{MOD}:boiler", "w": f"{MOD}:steel_halberd"}),
    "thorn_staff": ((" br", "bwb", "rb "), {"r": "minecraft:rose_bush", "w": f"{MOD}:silver_quarterstaff", "b": "minecraft:sweet_berries"}),
}

LAIR = lambda kind: [f"{MOD}:chests/stronghold/lair/hoard_{kind}"]
YOUNG = lambda kind: [f"{MOD}:chests/stronghold/lair/hoard_{kind}_{stage}" for stage in (1, 2, 3)]
TREASURE = lambda people: [f"{MOD}:chests/stronghold/{people}_treasure"]
# What: (loot tables, chance, only if a player killed it, in place of the rest)
FOUND = {
    # The fortresses, one for each people, and the villages of some.
    "widow_kiss": (TREASURE("dark_elf"), 0.3), "pilferer": (TREASURE("goblin"), 0.3), "plague_needle": (TREASURE("ratman"), 0.3), "hellbrand": (TREASURE("demon"), 0.3),
    "skullsplitter": (TREASURE("orc"), 0.3), "troll_femur": (TREASURE("troll"), 0.3), "coral_spear": (TREASURE("lizardman"), 0.3), "soul_scythe": (TREASURE("undead"), 0.3),
    "tree_trunk": ([f"{MOD}:chests/village/peak/treasure"], 0.25), "fang_spear": ([f"{MOD}:chests/village/lodge/treasure"], 0.25), "moonbow": ([f"{MOD}:chests/village/grove/treasure"], 0.2),
    # The halls under the guilds and the sieges.
    "shadowstep": ([f"{MOD}:chests/stronghold/hall/merchants"], 0.3), "archmage_staff": ([f"{MOD}:chests/stronghold/hall/mages"], 0.3), "siege_crossbow": ([f"{MOD}:siege/defend"], 0.3),
    # The dragons' hoards.
    "glacier": (LAIR("ice"), 0.5), "dragonfang": (LAIR("fire"), 0.5), "venom_fang": (LAIR("venom"), 0.5), "stormcaller": (LAIR("storm"), 0.5),
    # The world.
    "ender_fang": (["minecraft:chests/end_city_treasure"], 0.12), "echo_blade": (["minecraft:chests/ancient_city"], 0.1), "dawnblade": (["minecraft:chests/desert_pyramid"], 0.15),
    "fallen_star": (["minecraft:chests/ruined_portal"], 0.08), "gale_glaive": (["minecraft:chests/trial_chambers/reward_ominous"], 0.2), "tide_bow": (["minecraft:chests/buried_treasure"], 0.4),
    "repeater": (["minecraft:chests/pillager_outpost"], 0.25), "forgotten_spear": (["minecraft:archaeology/trail_ruins_rare"], 0.15, False, True),
    "swordfish": (["minecraft:gameplay/fishing"], 0.02, False, True), "gilded_cleaver": (["minecraft:gameplay/piglin_bartering"], 0.02),
    # Its monsters.
    "blood_oath": (["minecraft:entities/evoker"], 0.15, True), "gallows_axe": (["minecraft:entities/vindicator"], 0.05, True), "blaze_staff": (["minecraft:entities/blaze"], 0.04, True),
    "marrow_bow": (["minecraft:entities/stray"], 0.04, True),
}
YOUNG_ONES = {"glacier": "ice", "dragonfang": "fire", "venom_fang": "venom", "stormcaller": "storm"}

VILLAGES = ["camp", "cavern", "grove", "hold", "lodge", "peak", "towns", "warren", "workshop"]
# Any sort of weapon among the rest: (metals, chance, loot tables).
SCATTERED = {
    "mines": (["copper", "bronze", "iron"], 0.25, ["minecraft:chests/abandoned_mineshaft"]),
    "dungeons": (["copper", "bronze", "iron", "silver"], 0.35, ["minecraft:chests/simple_dungeon", "minecraft:chests/igloo_chest", "minecraft:chests/underwater_ruin_big"]),
    "temples": (["golden", "bronze", "silver"], 0.35, ["minecraft:chests/jungle_temple", "minecraft:chests/desert_pyramid"]),
    "smiths": (["copper", "bronze", "iron"], 0.5, ["minecraft:chests/village/village_weaponsmith"] + [f"{MOD}:chests/village/{village}/{room}" for village in VILLAGES for room in ("armory", "smithy")]),
    "outposts": (["iron", "steel"], 0.4, ["minecraft:chests/pillager_outpost", f"{MOD}:chests/stronghold/barracks", f"{MOD}:chests/stronghold/harbour"]),
    "armories": (["iron", "bronze", "steel"], 0.6, [f"{MOD}:chests/stronghold/armory", f"{MOD}:chests/stronghold/smithy"]),
    "castles": (["steel", "silver", "iron"], 0.4, ["minecraft:chests/stronghold_corridor", "minecraft:chests/stronghold_crossing", "minecraft:chests/woodland_mansion"]),
    "ships": (["steel", "silver", "golden"], 0.4, ["minecraft:chests/shipwreck_treasure"] + [f"{MOD}:chests/sea/pirate_{ship}" for ship in ("sloop", "caravel", "galleon")] + [f"{MOD}:chests/stronghold/isle/treasure"]),
    "nether": (["golden", "steel"], 0.3, ["minecraft:chests/nether_bridge", "minecraft:chests/bastion_other", "minecraft:chests/ruined_portal"]),
    "treasures": (["steel", "silver", "diamond"], 0.4, [table for people in ("dark_elf", "demon", "goblin", "lizardman", "orc", "ratman", "troll", "undead") for table in TREASURE(people)]
                  + [f"{MOD}:chests/village/{village}/treasure" for village in VILLAGES]),
    "halls": (["silver", "steel", "mithril"], 0.3, [f"{MOD}:chests/stronghold/hall/{guild}" for guild in ("adventurers", "merchants", "mages", "smiths")]),
    "trials": (["steel", "silver", "diamond"], 0.3, ["minecraft:chests/trial_chambers/reward"]),
    "depths": (["mithril", "diamond", "silver"], 0.3, ["minecraft:chests/ancient_city", "minecraft:chests/end_city_treasure", "minecraft:chests/bastion_treasure"]),
    "hoards": (["mithril", "diamond", "golden"], 0.6, [table for kind in ("fire", "ice", "venom", "storm") for table in LAIR(kind)]),
}

# How each sort is held and swung with Better Combat, that has these ready.
ARCS = {"dagger": "dagger", "rapier": "rapier", "katana": "katana", "scimitar": "cutlass", "greatsword": "claymore", "battleaxe": "heavy_axe", "warhammer": "hammer", "spear": "trident",
        "halberd": "halberd", "scythe": "scythe", "quarterstaff": "battlestaff", "longbow": "bow_two_handed_heavy", "shortbow": "bow_two_handed_light",
        "heavy_crossbow": "crossbow_two_handed_heavy", "throwing_knife": "dagger", "throwing_axe": "axe", "sword": "sword", "axe": "axe"}
OLDER = {"cutlass": "cutlass", "captain_sabre": "cutlass", "hunter_sword": "sword", "hunter_staff": "staff", "hunter_bow": "bow_two_handed_light"}


def write(path, value):
    path.parent.mkdir(parents=True, exist_ok=True)
    path.write_text(json.dumps(value, indent=2) + "\n")


def add(path, values):
    """Puts ours in a tag that others may also have written in, once each and in the same place."""
    path = DATA / path
    kept = json.loads(path.read_text())["values"] if path.exists() else []
    mine = set(everything())
    write(path, {"values": [value for value in kept if value not in mine and value not in values] + values})


def everything():
    return [f"{MOD}:{make}_{kind}" for kind in KINDS + ["sword", "axe"] for make in MAKES] + [f"{MOD}:{relic}" for relic in RELICS]


def of(*kinds, relics=True):
    """The weapons of some sorts."""
    found = []
    for kind in kinds:
        found += [f"{MOD}:{make}_{kind}" for make in (OWN if kind in ("sword", "axe") else MAKES)]
        if relics:
            found += [f"{MOD}:{relic}" for relic, of_kind in RELICS.items() if of_kind == kind]
    return found


def ingredient(what):
    return {"tag": what[1:]} if what[0] == "#" else {"item": what}


def shaped(name, pattern, key, result, count=1, category="equipment"):
    write(OURS / "recipe" / f"{name}.json", {"type": "minecraft:crafting_shaped", "category": category, "pattern": list(pattern),
                                             "key": {letter: ingredient(what) for letter, what in key.items() if any(letter in row for row in pattern)},
                                             "result": {"id": result, "count": count}})


def shapeless(name, what, result, count, category="misc"):
    write(OURS / "recipe" / f"{name}.json", {"type": "minecraft:crafting_shapeless", "category": category, "ingredients": [ingredient(one) for one in what], "result": {"id": result, "count": count}})


def cooked(name, what, result, xp, time, *ways):
    for way in ways:
        write(OURS / "recipe" / f"{name}_from_{way}.json", {"type": f"minecraft:{way}", "category": "misc", "ingredient": ingredient(what), "result": {"id": result},
                                                          "experience": xp, "cookingtime": time // 2 if way == "blasting" and time < 400 else time})


def recipes():
    for make, what in MATERIAL.items():
        for kind in KINDS if make in AT_HAND else ["sword", "axe"]:
            shaped(f"{make}_{kind}", PATTERNS[kind], {"x": what, **WITH}, f"{MOD}:{make}_{kind}", MANY.get(kind, 1))
    for make in MAKES:
        for kind in KINDS if make not in AT_HAND else []:
            (OURS / "recipe" / f"{make}_{kind}.json").unlink(missing_ok=True)
    shaped("weapon_table", ("iii", "psp", "p p"), {"i": "minecraft:iron_ingot", "p": "#minecraft:planks", "s": "minecraft:smithing_table"}, f"{MOD}:weapon_table", 1, "building")
    for what, (pattern, key) in CRAFTED.items():
        shaped(what, pattern, key, f"{MOD}:{what}")
    for metal in ("silver", "mithril"):
        cooked(f"{metal}_ingot", f"#c:raw_materials/{metal}", f"{MOD}:{metal}_ingot", 0.7 if metal == "silver" else 1.2, 200, "smelting", "blasting")
        cooked(f"{metal}_ingot_ore", f"#c:ores/{metal}", f"{MOD}:{metal}_ingot", 0.7 if metal == "silver" else 1.2, 200, "smelting", "blasting")
    shapeless("bronze_blend", ["#c:ingots/copper"] * 3 + ["minecraft:flint"], f"{MOD}:bronze_blend", 3)
    cooked("bronze_ingot", f"{MOD}:bronze_blend", f"{MOD}:bronze_ingot", 0.3, 200, "smelting", "blasting")
    # Only the blast furnace is hot enough, and it takes its time.
    cooked("steel_ingot", "#c:ingots/iron", f"{MOD}:steel_ingot", 0.5, 400, "blasting")
    for metal in ("silver", "bronze", "steel", "mithril"):
        shaped(f"{metal}_block", ("xxx",) * 3, {"x": f"#c:ingots/{metal}"}, f"{MOD}:{metal}_block", 1, "building")
        shapeless(f"{metal}_ingot_from_block", [f"{MOD}:{metal}_block"], f"{MOD}:{metal}_ingot", 9)


def metals():
    ores = {"silver_ore": "raw_silver", "deepslate_silver_ore": "raw_silver", "mithril_ore": "raw_mithril"}
    for ore, raw in ores.items():
        write(OURS / "loot_table/blocks" / f"{ore}.json", {"type": "minecraft:block", "random_sequence": f"{MOD}:blocks/{ore}", "pools": [{"rolls": 1, "bonus_rolls": 0, "entries": [
            {"type": "minecraft:alternatives", "children": [
                {"type": "minecraft:item", "name": f"{MOD}:{ore}", "conditions": [{"condition": "minecraft:match_tool", "predicate": {"predicates": {"minecraft:enchantments": [
                    {"enchantments": "minecraft:silk_touch", "levels": {"min": 1}}]}}}]},
                {"type": "minecraft:item", "name": f"{MOD}:{raw}", "functions": [{"function": "minecraft:apply_bonus", "enchantment": "minecraft:fortune", "formula": "minecraft:ore_drops"},
                                                                               {"function": "minecraft:explosion_decay"}]}]}]}]})
    blocks = [f"{metal}_block" for metal in ("silver", "bronze", "steel", "mithril")]
    for block in blocks + ["weapon_table"]:
        write(OURS / "loot_table/blocks" / f"{block}.json", {"type": "minecraft:block", "random_sequence": f"{MOD}:blocks/{block}", "pools": [
            {"rolls": 1, "bonus_rolls": 0, "entries": [{"type": "minecraft:item", "name": f"{MOD}:{block}"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    ours = lambda *all_of: [f"{MOD}:{one}" for one in all_of]
    add("minecraft/tags/block/mineable/pickaxe.json", ours(*ores, *blocks))
    add("minecraft/tags/block/mineable/axe.json", ours("weapon_table"))
    write(OURS / "tags/item/dragon_scales.json", {"values": ours(*(f"{kind}_dragon_scale" for kind in ("fire", "ice", "venom", "storm")))})
    add("minecraft/tags/block/needs_iron_tool.json", ours("silver_ore", "deepslate_silver_ore", "silver_block", "steel_block"))
    add("minecraft/tags/block/needs_diamond_tool.json", ours("mithril_ore", "mithril_block"))
    add("minecraft/tags/block/needs_stone_tool.json", ours("bronze_block"))
    for sort in ("block", "item"):
        add(f"c/tags/{sort}/ores.json", ["#c:ores/silver", "#c:ores/mithril"])
        add(f"c/tags/{sort}/ores/silver.json", ours("silver_ore", "deepslate_silver_ore"))
        add(f"c/tags/{sort}/ores/mithril.json", ours("mithril_ore"))
        add(f"c/tags/{sort}/storage_blocks.json", [f"#c:storage_blocks/{block[:-6]}" for block in blocks])
        for block in blocks:
            add(f"c/tags/{sort}/storage_blocks/{block[:-6]}.json", ours(block))
    add("c/tags/item/ingots.json", [f"#c:ingots/{metal}" for metal in ("silver", "bronze", "steel", "mithril")])
    for metal in ("silver", "bronze", "steel", "mithril"):
        add(f"c/tags/item/ingots/{metal}.json", ours(f"{metal}_ingot"))
    add("c/tags/item/raw_materials.json", ["#c:raw_materials/silver", "#c:raw_materials/mithril"])
    for metal in ("silver", "mithril"):
        add(f"c/tags/item/raw_materials/{metal}.json", ours(f"raw_{metal}"))

    def vein(name, size, count, low, high, hidden, stones):
        write(OURS / "worldgen/configured_feature" / f"{name}.json", {"type": "minecraft:ore", "config": {"size": size, "discard_chance_on_air_exposure": hidden, "targets": [
            {"target": {"predicate_type": "minecraft:tag_match", "tag": f"minecraft:{stone}_ore_replaceables"}, "state": {"Name": f"{MOD}:{ore}"}} for stone, ore in stones.items()]}})
        write(OURS / "worldgen/placed_feature" / f"{name}.json", {"feature": f"{MOD}:{name}", "placement": [
            {"type": "minecraft:count", "count": count}, {"type": "minecraft:in_square"},
            {"type": "minecraft:height_range", "height": {"type": "minecraft:trapezoid", "min_inclusive": {"absolute": low}, "max_inclusive": {"absolute": high}}}, {"type": "minecraft:biome"}]})
        write(OURS / "neoforge/biome_modifier" / f"{name}.json", {"type": "neoforge:add_features", "biomes": "#minecraft:is_overworld", "features": f"{MOD}:{name}", "step": "underground_ores"})

    vein("ore_silver", 6, 6, -48, 40, 0.0, {"stone": "silver_ore", "deepslate": "deepslate_silver_ore"})
    vein("ore_mithril", 4, 4, -80, -16, 0.4, {"deepslate": "mithril_ore"})


def tags():
    add("minecraft/tags/item/swords.json", of(*SWORDS, "sword"))
    add("minecraft/tags/item/axes.json", of("battleaxe", "axe"))
    held = of("warhammer", "spear", "halberd", "scythe", "quarterstaff")
    for tag in ("sharp_weapon", "fire_aspect"):
        add(f"minecraft/tags/item/enchantable/{tag}.json", held)
    add("minecraft/tags/item/enchantable/bow.json", of(*BOWS))
    add("minecraft/tags/item/enchantable/crossbow.json", of("heavy_crossbow"))
    add("minecraft/tags/item/enchantable/durability.json", held + of(*BOWS, "heavy_crossbow"))
    add("minecraft/tags/item/piglin_loved.json", [f"{MOD}:golden_{kind}" for kind in KINDS])
    add("c/tags/item/tools/bow.json", of(*BOWS))
    add("c/tags/item/tools/crossbow.json", of("heavy_crossbow"))
    add("c/tags/item/tools/melee_weapon.json", [one for one in everything() if one in set(of(*(kind for kind in KINDS if kind not in THROWN + BOWS + ["heavy_crossbow"]), "sword", "axe"))])
    add("c/tags/item/tools/ranged_weapon.json", of(*BOWS, "heavy_crossbow", *THROWN))
    write(OURS / "damage_type/bleeding.json", {"message_id": f"{MOD}.bleeding", "exhaustion": 0, "scaling": "never"})
    for tag in ("bypasses_armor", "no_knockback", "bypasses_shield"):
        add(f"minecraft/tags/damage_type/{tag}.json", [f"{MOD}:bleeding"])


def conditions(tables, chance, killed=False):
    each = [{"condition": "neoforge:loot_table_id", "loot_table_id": table} for table in tables]
    return (each if len(each) == 1 else [{"condition": "minecraft:any_of", "terms": each}]) + ([{"condition": "minecraft:killed_by_player"}] if killed else []) \
        + ([{"condition": "minecraft:random_chance", "chance": chance}] if chance < 1 else [])


def loot():
    folder = OURS / "loot_modifiers/arsenal"
    shutil.rmtree(folder, ignore_errors=True)

    def found(name, what, tables, chance, killed=False, replace=False):
        write(folder / f"{name}.json", {"type": f"{MOD}:found", "conditions": conditions(tables, chance, killed), "item": f"{MOD}:{what}", **({"replace": True} if replace else {})})

    for what, how in FOUND.items():
        found(what, what, *how)
    for what, kind in YOUNG_ONES.items():
        found(what + "_young", what, YOUNG(kind), 0.25)
    for name, (makes, chance, tables) in SCATTERED.items():
        for table in tables:
            assert not table.startswith(MOD) or (OURS / "loot_table" / (table.split(":")[1] + ".json")).exists(), table
        write(folder / f"any_{name}.json", {"type": f"{MOD}:arsenal", "conditions": conditions(tables, chance), "makes": makes})
    print(loot_index.write(), "loot modifiers")


def arcs():
    folder = OURS / "weapon_attributes"
    shutil.rmtree(folder, ignore_errors=True)
    for what in everything():
        name = what.split(":")[1]
        kind = RELICS.get(name) or next(kind for kind in sorted(ARCS, key=len, reverse=True) if name.endswith("_" + kind))
        if kind in ("sword", "axe") and name.rsplit("_", 1)[0] not in OWN:
            continue
        write(folder / f"{name}.json", {"parent": f"bettercombat:{ARCS[kind]}"})
    for name, arc in OLDER.items():
        write(folder / f"{name}.json", {"parent": f"bettercombat:{arc}"})


def main():
    assert len(KINDS) == 16 and len(MAKES) == 11 and set(PATTERNS) == set(KINDS) | {"sword", "axe"}, (KINDS, MAKES)
    assert not (set(FOUND) | set(CRAFTED)) - set(RELICS)
    recipes()
    metals()
    tags()
    loot()
    arcs()
    arsenal_words.write(KINDS, MAKES, [make for make in MAKES if make not in AT_HAND + ["netherite"]], OWN, RELICS)
    elsewhere = set(RELICS) - set(FOUND) - set(CRAFTED)
    print(len(KINDS) * len(MAKES) + 2 * len(OWN), "weapons and", len(RELICS), "with a name; of these come from RelicSources:", ", ".join(sorted(elsewhere)))


if __name__ == "__main__":
    main()
