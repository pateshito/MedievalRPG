"""The list of loot modifiers the game reads: those of the accessories and those of the weapons, whichever tool wrote last."""
import json
import pathlib

MOD = "medievalrpg"
DATA = pathlib.Path("src/main/resources/data")


def write():
    folder = DATA / MOD / "loot_modifiers"
    names = [f"{MOD}:{path.relative_to(folder).with_suffix('').as_posix()}" for path in sorted(folder.rglob("*.json"))]
    (DATA / "neoforge/loot_modifiers/global_loot_modifiers.json").write_text(json.dumps({"replace": False, "entries": names}, indent=2) + "\n")
    return len(names)
