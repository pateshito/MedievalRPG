#!/usr/bin/env python3
"""Writes the advancements: the hidden ones that put each recipe in the recipe book, and the tab that guides the player.

Run from the project root: python3 tools/advancements.py
Those of the tab give nothing by themselves (a few are rewarded with an accessory: accessory/TrinketSources.java). Their texts are in the lang files, as advancement.medievalrpg.<name>.title and .description.
The ones without a trigger here are granted by rpg.medievalrpg.player.Milestones.
"""
import json
import pathlib

MOD = "medievalrpg"
PEOPLES = ("orc", "goblin", "dark_elf", "troll", "undead", "ratman", "lizardman", "demon")
LORDS = ("warlord", "bomb_king", "night_matron", "mountain_eater", "lich", "plague_king", "tide_lord", "archdemon", "dark_king")
DATA = pathlib.Path("src/main/resources/data") / MOD
OUT = DATA / "advancement"

# ---- the recipe book

# What tells that a recipe is within reach: the first group of which it has something, the rarest first.
DEFINING = [
    [f"{MOD}:rivet_gun", f"{MOD}:wrench"],
    [f"{MOD}:boiler"],
    [f"{MOD}:silver_quarterstaff"],
    [f"{MOD}:chitin", f"{MOD}:dense_bone", f"{MOD}:tough_hide", f"{MOD}:volatile_gland"],
    [f"{MOD}:runestone"],
    ["minecraft:black_banner"],
    [f"{MOD}:gear"],
    [f"{MOD}:scrap"],
    ["minecraft:bone", "minecraft:paper"],
    ["minecraft:feather"],
    ["minecraft:copper_ingot"],
    ["minecraft:brick"],
    ["minecraft:rabbit_foot"],
    ["minecraft:vine"],
    ["minecraft:spider_eye"],
    ["minecraft:diamond"],
    ["minecraft:gold_ingot"],
    ["minecraft:iron_ingot", "minecraft:leather"],
    # The weapons and their metals (tools/arsenal_data.py).
    *[[f"#c:ingots/{metal}"] for metal in ("mithril", "silver", "steel", "bronze", "gold", "iron", "copper")],
    ["#c:gems/diamond"],
    *[[f"{MOD}:{metal}_ingot"] for metal in ("mithril", "silver", "steel", "bronze")],
    *[[f"{MOD}:{metal}_block"] for metal in ("mithril", "silver", "steel", "bronze")],
    ["minecraft:netherite_ingot"],
    ["#minecraft:stone_tool_materials"],
    ["#minecraft:planks"],
]
SHOWN = {"minecraft:crafting_shaped", "minecraft:crafting_shapeless"}


def ingredients(recipe):
    """The ids, or #tags, a recipe asks for."""
    found = []
    for one in list(recipe.get("key", {}).values()) + recipe.get("ingredients", []):
        for option in one if isinstance(one, list) else [one]:
            name = option["item"] if "item" in option else "#" + option["tag"]
            if name not in found:
                found.append(name)
    return found


def defining(name, recipe):
    asked = ingredients(recipe)
    for group in DEFINING:
        chosen = [item for item in group if item in asked]
        if chosen:
            return chosen
    raise SystemExit(f"{name}: nothing in DEFINING tells when to unlock it, it asks for {asked}")


def unlocking(name, recipe):
    criteria = {"has_" + item.split(":")[1]: {"conditions": {"items": [{"items": item}]}, "trigger": "minecraft:inventory_changed"}
                for item in defining(name, recipe)}
    criteria["has_the_recipe"] = {"conditions": {"recipe": f"{MOD}:{name}"}, "trigger": "minecraft:recipe_unlocked"}
    return {
        "parent": "minecraft:recipes/root",
        "criteria": criteria,
        "requirements": [["has_the_recipe"] + [key for key in criteria if key != "has_the_recipe"]],
        "rewards": {"recipes": [f"{MOD}:{name}"]},
    }


# ---- the tab

def this(predicate):
    return [{"condition": "minecraft:entity_properties", "entity": "this", "predicate": predicate}]


def inside(*structures):
    names = [f"{MOD}:{structure}" for structure in structures]
    return {"inside": {"conditions": {"player": this({"location": {"structures": names if len(names) > 1 else names[0]}})},
                       "trigger": "minecraft:location"}}


def killed(*types, **more):
    return {kind: {"conditions": {"entity": this({"type": f"{MOD}:{kind}", **more})}, "trigger": "minecraft:player_killed_entity"}
            for kind in types}


def crafted(*recipes):
    return {recipe: {"conditions": {"recipe_id": f"{MOD}:{recipe}"}, "trigger": "minecraft:recipe_crafted"} for recipe in recipes}


GRANTED = {"done": {"trigger": "minecraft:impossible"}}
TASK, GOAL, CHALLENGE = "task", "goal", "challenge"

# Name, parent, icon, frame and criteria, any of which is enough.
TAB = [
    # Nobody enters the world without a character, so being in it is enough.
    ("root", None, f"{MOD}:adventurers_manual", TASK, {"in_the_world": {"trigger": "minecraft:tick"}}),
    ("first_trade", "root", f"{MOD}:copper_coin", TASK, GRANTED),
    ("profession", "first_trade", "minecraft:anvil", TASK, GRANTED),
    ("first_errand", "root", f"{MOD}:errand_parcel", TASK, GRANTED),
    ("join_guild", "first_errand", f"{MOD}:guild_board", TASK, GRANTED),
    ("guild_rank_b", "join_guild", "minecraft:shield", GOAL, GRANTED),
    ("enter_guild_hall", "join_guild", "minecraft:lantern", TASK, inside(*(f"guild_{guild}" for guild in ("adventurers", "merchants", "smiths", "mages")))),
    ("beat_founder", "enter_guild_hall", f"{MOD}:guild_seal", CHALLENGE, GRANTED),
    ("story_begins", "root", f"{MOD}:lost_page", TASK, GRANTED),
    ("story_founders", "story_begins", "minecraft:writable_book", GOAL, GRANTED),
    ("story_corrector", "story_founders", f"{MOD}:blank_ink", CHALLENGE, GRANTED),
    ("story_end", "story_corrector", f"{MOD}:chronicle_quill", CHALLENGE, GRANTED),
    ("festival", "root", f"{MOD}:festival_token", TASK, GRANTED),
    ("family_home", "root", f"{MOD}:family_hearth", TASK, GRANTED),
    ("wedding", "family_home", f"{MOD}:wedding_ring", GOAL, GRANTED),
    ("first_child", "wedding", "minecraft:cake", GOAL, GRANTED),
    ("grown_child", "first_child", "minecraft:iron_sword", CHALLENGE, GRANTED),
    ("found_village", "root", f"{MOD}:founding_table", TASK, GRANTED),
    ("first_neighbour", "found_village", "minecraft:red_bed", TASK, GRANTED),
    ("hold_built", "first_neighbour", f"{MOD}:building_plan", TASK, GRANTED),
    ("hold_feast", "first_neighbour", "minecraft:firework_rocket", TASK, GRANTED),
    ("hold_village", "first_neighbour", "minecraft:oak_door", GOAL, GRANTED),
    ("hold_charge", "hold_village", "minecraft:writable_book", GOAL, GRANTED),
    ("hold_defended", "hold_village", "minecraft:shield", CHALLENGE, GRANTED),
    ("hold_town", "hold_village", "minecraft:bell", GOAL, GRANTED),
    ("hold_city", "hold_town", "minecraft:beacon", CHALLENGE, GRANTED),
    ("mount", "root", "minecraft:saddle", TASK, GRANTED),
    ("mount_bred", "mount", "minecraft:hay_block", GOAL, GRANTED),
    ("mount_master", "mount", f"{MOD}:netherite_mount_armor", CHALLENGE, GRANTED),
    ("enter_lair", "root", f"{MOD}:fire_dragon_scale", TASK, inside(*(f"lair_{kind}{stage}" for kind in ("fire", "ice", "venom", "storm") for stage in ("", "_1", "_2", "_3")))),
    ("talk_dragon", "enter_lair", "minecraft:gold_block", TASK, GRANTED),
    ("fool_dragon", "talk_dragon", "minecraft:feather", GOAL, GRANTED),
    ("dragon_raised", "talk_dragon", f"{MOD}:ice_dragon_egg", CHALLENGE, GRANTED),
    ("dragon_tamed", "enter_lair", "minecraft:golden_carrot", CHALLENGE, GRANTED),
    ("dragon_elder", "dragon_raised", "minecraft:dragon_egg", CHALLENGE, GRANTED),
    ("drive_dragon", "enter_lair", "minecraft:crossbow", GOAL, GRANTED),
    ("slay_dragon", "drive_dragon", "minecraft:dragon_head", CHALLENGE, GRANTED),
    ("dragon_gear", "enter_lair", f"{MOD}:storm_dragon_scale", GOAL, GRANTED),
    ("enter_harbour", "root", "minecraft:lantern", TASK, inside("harbour")),
    ("own_ship", "enter_harbour", f"{MOD}:ship_wheel", GOAL, GRANTED),
    ("read_bottle", "enter_harbour", f"{MOD}:message_bottle", TASK, GRANTED),
    ("beat_pirates", "own_ship", f"{MOD}:captain_sabre", CHALLENGE, GRANTED),
    ("enter_isle", "enter_harbour", f"{MOD}:treasure_map", TASK, inside(*(f"isle_{isle}" for isle in ("palms", "skull", "reef", "fire")))),
    ("isle_treasure", "enter_isle", "minecraft:chest", GOAL, GRANTED),
    ("royal_pass", "guild_rank_b", "minecraft:paper", GOAL, GRANTED),
    ("kings_duel", "royal_pass", "minecraft:golden_sword", CHALLENGE, GRANTED),
    ("ultimate_skill", "kings_duel", "minecraft:nether_star", CHALLENGE, GRANTED),
    ("first_skill", "root", "minecraft:enchanted_book", TASK, GRANTED),
    ("level_10", "first_skill", "minecraft:experience_bottle", TASK, GRANTED),
    ("level_30", "level_10", "minecraft:diamond_chestplate", GOAL, GRANTED),
    ("pick_lock", "root", f"{MOD}:lockpick", TASK, GRANTED),
    ("enter_fort", "root", "minecraft:iron_axe", TASK, inside(*(f"{people}_fort" for people in PEOPLES))),
    ("kill_captain", "enter_fort", "minecraft:netherite_axe", GOAL,
     killed("rebel_orc", "goblin_raider", "fallen_dark_elf", "war_troll", "risen_soldier", "ratman_raider", "lizardman_hunter", "demon_legionary", nbt='{Role:"CAPTAIN"}')),
    ("enter_bastion", "kill_captain", "minecraft:iron_bars", GOAL, inside(*(f"{people}_bastion" for people in PEOPLES))),
    ("kill_warlord", "enter_bastion", "minecraft:wither_skeleton_skull", CHALLENGE, killed(*LORDS)),
    ("enter_fortress", "kill_warlord", "minecraft:polished_blackstone_bricks", GOAL, inside("dark_fortress")),
    ("kill_dark_king", "enter_fortress", f"{MOD}:dark_king_helmet", CHALLENGE, killed("dark_king")),
    # Only for those who fight for the Legion.
    ("conquer_village", "root", f"{MOD}:war_banner", GOAL, GRANTED),
    ("defend_village", "root", "minecraft:shield", GOAL, GRANTED),
    ("free_village", "root", "minecraft:bell", GOAL, GRANTED),
    ("betrayal", "root", f"{MOD}:black_letter", GOAL, GRANTED),
    ("kill_king", "root", "minecraft:golden_helmet", CHALLENGE, GRANTED),
    # Only for gnomes.
    ("gnome_robot", "root", f"{MOD}:robot_frame", TASK, GRANTED),
    ("gnome_gadget", "gnome_robot", f"{MOD}:jetpack", TASK, GRANTED),
    ("engineer_specialty", "gnome_robot", f"{MOD}:gear", GOAL, GRANTED),
    # Only for humans.
    ("hunter_gear", "root", f"{MOD}:hunter_sword", TASK,
     crafted("hunter_sword", "hunter_bow", "hunter_staff", "hunter_helmet", "hunter_chestplate", "hunter_leggings", "hunter_boots")),
    ("hunter_essence", "hunter_gear", f"{MOD}:essence_zombie", TASK, GRANTED),
    ("hunter_level_3", "hunter_essence", f"{MOD}:bestiary", GOAL, GRANTED),
    # Only for dwarves.
    ("rune_engraved", "root", f"{MOD}:rune_forge", TASK, GRANTED),
    ("forge_level_3", "rune_engraved", f"{MOD}:rune_ember", GOAL, GRANTED),
]


def milestone(name, parent, icon, frame, criteria):
    display = {
        "icon": {"count": 1, "id": icon},
        "title": {"translate": f"advancement.{MOD}.{name}.title"},
        "description": {"translate": f"advancement.{MOD}.{name}.description"},
    }
    if frame != TASK:
        display["frame"] = frame
    if parent is None:
        display.update(background="minecraft:textures/block/deepslate_bricks.png", announce_to_chat=False, show_toast=False)
    return {**({"parent": f"{MOD}:{parent}"} if parent else {}), "criteria": criteria, "display": display, "requirements": [list(criteria)]}


def main():
    files, left_out = {}, []
    for path in sorted((DATA / "recipe").rglob("*.json")):
        name = path.relative_to(DATA / "recipe").with_suffix("").as_posix()
        recipe = json.loads(path.read_text(encoding="utf-8"))
        if recipe["type"] in SHOWN:
            files[OUT / "recipes" / recipe.get("category", "misc") / f"{name}.json"] = unlocking(name, recipe)
        else:
            left_out.append(f"{name} ({recipe['type']})")
    recipes = len(files)
    for row in TAB:
        files[OUT / f"{row[0]}.json"] = milestone(*row)
    # Everything in the folder is written here: what is no longer made goes.
    for old in OUT.rglob("*.json"):
        if old not in files:
            old.unlink()
    for path, content in files.items():
        path.parent.mkdir(parents=True, exist_ok=True)
        path.write_text(json.dumps(content, indent=2) + "\n", encoding="utf-8")
    print(f"{recipes} recipes unlocked, {len(TAB)} advancements in the tab")
    if left_out:
        print("Not for the recipe book:", ", ".join(left_out))


if __name__ == "__main__":
    main()
