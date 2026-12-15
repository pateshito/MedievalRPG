"""Second generation of Medieval RPG GUI art: carved walnut, iron fittings and aged parchment.

Usage:
    python3 tools/gui_art2.py sprites <target_folder>
    python3 tools/gui_art2.py mockups <minecraft_resources.jar> <target_folder>

Every sprite is drawn pixel by pixel with deterministic noise, so the textures can be regenerated identically.
Mockups use Minecraft's own bitmap font (read from the resources jar, never copied into the repository) so that
text sizes match the game.
"""
import io
import json
import random
import sys
import unicodedata
import zipfile
from pathlib import Path

from PIL import Image

# ------------------------------------------------------------------ palette
P = dict(
    outline=(28, 17, 11),
    wood=[(96, 58, 33), (104, 63, 36), (88, 53, 30), (112, 69, 40)],
    wood_hi=(146, 98, 58), wood_lo=(58, 34, 19), wood_dark=(46, 27, 15),
    paper=(236, 219, 178), paper_mid=(226, 205, 158), paper_dark=(205, 178, 128), paper_burn=(172, 136, 88),
    ink=(55, 37, 27), ink_soft=(118, 86, 60), red=(150, 38, 30), red_dark=(98, 22, 18), red_hi=(186, 64, 48),
    gold=(214, 170, 92), gold_hi=(250, 222, 150), gold_lo=(148, 104, 46),
    iron=(86, 86, 94), iron_hi=(176, 176, 186), iron_lo=(44, 44, 50),
    leather=(64, 42, 30), leather_hi=(92, 62, 44),
    mana=(70, 120, 222), mana_hi=(150, 190, 255), mana_lo=(36, 66, 150),
    stamina=(104, 172, 64), stamina_hi=(170, 226, 120), stamina_lo=(56, 104, 32),
    xp=(222, 178, 70), xp_hi=(255, 232, 140), xp_lo=(150, 104, 30),
    health=(184, 36, 34), health_hi=(236, 96, 84), health_lo=(110, 16, 18),
    poison=(110, 140, 30), poison_hi=(170, 200, 70), poison_lo=(64, 84, 14),
    wither=(52, 46, 46), wither_hi=(100, 94, 94), wither_lo=(24, 20, 20),
    absorption=(220, 172, 40), absorption_hi=(255, 226, 110), absorption_lo=(150, 108, 20),
    armor=(150, 156, 168), armor_hi=(214, 220, 230), armor_lo=(88, 92, 104),
)


def rgba(c, a=255):
    return (c[0], c[1], c[2], a)


def jitter(c, rnd, amount=5):
    d = rnd.randint(-amount, amount)
    return tuple(max(0, min(255, v + d)) for v in c)


def mix(a, b, t):
    return tuple(int(a[i] + (b[i] - a[i]) * t) for i in range(3))


# ------------------------------------------------------------------ sprites
WINDOW_BORDER = 11


def window(size=48, seed=1):
    """Window: carved walnut frame, a gold fillet, then parchment whose edges are burnt. Nine-slice, border 11."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    grain = [rnd.randint(0, 3) for _ in range(size * 2)]
    for y in range(size):
        for x in range(size):
            edge = min(x, y, size - 1 - x, size - 1 - y)
            horizontal = min(y, size - 1 - y) <= min(x, size - 1 - x)
            along, across = (x, y) if horizontal else (y, x)
            if edge == 0:
                c = P["outline"]
            elif edge == 1:
                c = P["wood_hi"] if (x <= y if x < size // 2 else True) and (y < size // 2 or x < size // 2) and (x == 1 or y == 1) else P["wood_lo"]
                if x == 1 or y == 1:
                    c = P["wood_hi"]
                else:
                    c = P["wood_lo"]
            elif edge <= 5:
                # wood grain runs along each side
                c = jitter(P["wood"][(grain[along % len(grain)] + edge) % 4], rnd, 4)
                if (along + edge * 7) % 11 == 0:
                    c = P["wood_dark"]
                if edge == 3 and along % 6 == 0:
                    c = mix(c, P["wood_hi"], 0.35)
            elif edge == 6:
                c = P["wood_dark"]
            elif edge == 7:
                c = P["gold_lo"] if (x + y) % 2 else P["gold"]
            elif edge == 8:
                c = P["outline"]
            else:
                # parchment: burnt next to the frame, fading to the plain sheet
                t = {9: 0.0, 10: 0.45}.get(edge, 1.0)
                c = jitter(mix(P["paper_burn"], P["paper"], t), rnd, 3)
            px[x, y] = rgba(c)
    # iron corner brackets with a rivet
    for cx, cy, fx, fy in ((0, 0, 1, 1), (size - 1, 0, -1, 1), (0, size - 1, 1, -1), (size - 1, size - 1, -1, -1)):
        for i in range(9):
            for j in range(3):
                for (dx, dy) in ((i, j), (j, i)):
                    x, y = cx + fx * (dx + 1), cy + fy * (dy + 1)
                    shade = P["iron_hi"] if j == 0 else P["iron"] if j == 1 else P["iron_lo"]
                    px[x, y] = rgba(shade)
        for dx, dy, c in ((3, 3, P["iron_lo"]), (4, 3, P["iron"]), (3, 4, P["iron"]), (4, 4, P["iron_hi"])):
            px[cx + fx * dx, cy + fy * dy] = rgba(c)
    return img


def sheet(size=24, seed=2):
    """Plain parchment area (sunken list background), nine-slice border 3."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            if x == 0 or y == 0:
                c = P["paper_burn"]
            elif x == size - 1 or y == size - 1:
                c = mix(P["paper"], (255, 255, 255), 0.25)
            elif x == 1 or y == 1:
                c = P["paper_dark"]
            else:
                c = jitter(P["paper_mid"], rnd, 3)
            px[x, y] = rgba(c)
    return img


def slot(seed=3):
    """Item frame: dark leather with an iron rim. 18x18."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (18, 18))
    px = img.load()
    for y in range(18):
        for x in range(18):
            edge = min(x, y, 17 - x, 17 - y)
            if edge == 0:
                c = P["iron_lo"]
            elif edge == 1:
                c = P["iron"] if x > y else P["iron_hi"] if (x == 1 or y == 1) else P["iron"]
            else:
                c = jitter(P["leather"], rnd, 4)
                if x == 2 or y == 2:
                    c = P["wood_dark"]
            px[x, y] = rgba(c)
    return img


def button(state, w=64, h=20, seed=4):
    """Oak plank with iron bands at both ends (state: normal, hover, disabled). Nine-slice border 5."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    planks = [(122, 80, 46), (132, 88, 52), (116, 74, 42)]
    dull = lambda c: tuple(int(v * 0.4 + 90 * 0.6) for v in c)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            if edge == 0:
                c = P["gold"] if state == "hover" else P["outline"]
            elif y == 1:
                c = P["wood_hi"]
            elif y == h - 2:
                c = P["wood_lo"]
            elif x in (2, 3) or x in (w - 4, w - 3):
                c = P["iron_hi"] if y == 2 else P["iron_lo"] if y == h - 3 else P["iron"]
            elif x in (1, w - 2):
                c = P["wood_lo"]
            else:
                c = jitter(planks[(y // 6) % 3], rnd, 3)
                if (x * 3 + y * 7) % 23 == 0:
                    c = P["wood"][2]
                if y % 6 == 0:
                    c = P["wood_lo"]
            if state == "disabled":
                c = dull(c)
            elif state == "hover" and edge > 0:
                c = tuple(min(255, v + 18) for v in c)
            px[x, y] = rgba(c)
    # rivets on the bands
    for x in (2, w - 4):
        for y in (4, h - 6):
            px[x + 1, y] = rgba(P["iron_hi"] if state != "disabled" else dull(P["iron_hi"]))
    return img


def tab(selected, w=48, h=16, seed=5):
    """Ribbon bookmark above the window; the selected one is parchment that merges into the sheet. Border 4."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    body = P["paper"] if selected else P["red"]
    for y in range(h):
        for x in range(w):
            if (x < 2 and y < 2 - x) or (w - 1 - x < 2 and y < 2 - (w - 1 - x)):
                continue
            edge = min(x, y, w - 1 - x)
            if edge == 0:
                c = P["outline"]
            elif edge == 1:
                c = P["gold"] if selected else P["gold_lo"]
            else:
                c = jitter(body, rnd, 3)
                if not selected and y >= h - 3:
                    c = P["red_dark"]
                if not selected and y == 2:
                    c = P["red_hi"]
            if selected and y == h - 1 and 0 < x < w - 1:
                c = jitter(P["paper"], rnd, 2)
            px[x, y] = rgba(c)
    return img


def banner(w=64, h=18, seed=6):
    """Title cloth: red with gold trim and swallow-tail ends. Nine-slice border 10 horizontally."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for y in range(h):
        for x in range(w):
            notch = 6 - abs(y - (h - 1) / 2) * 0.75
            if x < notch or w - 1 - x < notch:
                continue
            if y in (0, h - 1):
                c = P["outline"]
            elif y in (1, h - 2):
                c = P["gold_hi"] if x % 3 == 0 else P["gold"]
            elif y in (2, h - 3):
                c = P["gold_lo"]
            else:
                c = jitter(P["red"], rnd, 4)
                if y == 3:
                    c = P["red_hi"]
                if y == h - 4:
                    c = P["red_dark"]
            px[x, y] = rgba(c)
    for y in range(3, h - 3):
        for x in (8, w - 9):
            if px[x, y][3]:
                px[x, y] = rgba(P["red_dark"])
    return img


def hud(size=16, seed=7):
    """HUD plate: dark leather, a thin gold line and wooden rim. Nine-slice border 4."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            edge = min(x, y, size - 1 - x, size - 1 - y)
            if edge == 0:
                c, a = P["outline"], 230
            elif edge == 1:
                c, a = jitter(P["wood"][(x + y) % 4], rnd, 3), 235
            elif edge == 2:
                c, a = P["gold_lo"], 235
            else:
                c, a = jitter((40, 27, 20), rnd, 2), 200
            px[x, y] = rgba(c, a)
    for cx, cy in ((0, 0), (size - 1, 0), (0, size - 1), (size - 1, size - 1)):
        px[cx, cy] = (0, 0, 0, 0)
    return img


def bar_frame(w=32, h=5):
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            if x in (0, w - 1) or y in (0, h - 1):
                c = P["outline"]
            else:
                c = (30, 22, 18) if y == 1 else (44, 32, 26)
            px[x, y] = rgba(c)
    return img


def bar_fill(kind, w=32, h=5):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    base, hi, lo = P[kind], P[kind + "_hi"], P[kind + "_lo"]
    for y in range(1, h - 1):
        for x in range(1, w - 1):
            c = hi if y == 1 else lo if y == h - 2 else base
            if x % 8 == 0 and y > 1:
                c = mix(c, lo, 0.4)
            px[x, y] = rgba(c)
    return img


def big_bar_frame(w=32, h=9):
    """Frame of the health and armour bars: 9 high, nine-slice border 2."""
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            if x in (0, w - 1) or y in (0, h - 1):
                c, a = P["outline"], 255
            elif y == 1:
                c, a = (22, 16, 13), 230
            else:
                c, a = (40, 29, 24), 215
            px[x, y] = rgba(c, a)
    return img


def big_bar_fill(kind, w=32, h=9):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    base, hi, lo = P[kind], P[kind + "_hi"], P[kind + "_lo"]
    for y in range(1, h - 1):
        for x in range(1, w - 1):
            c = hi if y == 1 else lo if y >= h - 3 else base
            if y == 2:
                c = mix(base, hi, 0.4)
            px[x, y] = rgba(c)
    return img


ICONS = {
    # 9x9 icons; letters map to palette entries
    "level": ["..ggggg..", ".gGGGGGg.", ".gGrrrGg.", ".gGrRrGg.", ".gGrrrGg.", ".gGGrGGg.", "..gGGGg..", "...gGg...", "....g...."],
    "mana": ["....b....", "....b....", "...bBb...", "..bBWBb..", "..bBBBb..", ".bBBBBBb.", ".bBBBBbb.", "..bbbbb..", "........."],
    "stamina": ["......y..", ".....yY..", "....yY...", "...yYYYy.", "..yYYYy..", "....Yy...", "...Yy....", "..yy.....", "..y......"],
    "xp": ["....Y....", "....Y....", "...YWY...", "YYYWWWYYY", ".YYWWWYY.", "..YYYYY..", "..YY.YY..", ".YY...YY.", ".Y.....Y."],
    "stock": [".........", "ooooooooo", "oOOOOOOOo", "oOoOoOoOo", "ooooooooo", "oOOOOOOOo", "oOoOoOoOo", "ooooooooo", "........."],
    "heart": [".........", ".rr...rr.", "rRRr.rRRr", "rRWRrRRRr", "rRRRRRRRr", ".rRRRRRr.", "..rRRRr..", "...rRr...", "....r...."],
    "armor": [".........", ".ii...ii.", "iIIiiiIIi", "iIIIIIIIi", ".iIIWIIi.", ".iIIIIIi.", ".iIIIIIi.", ".iiIIIii.", "...iii..."],
    "hint": ["...ggg...", "..gGGGg..", "..gG.Gg..", ".....Gg..", "....Gg...", "....g....", ".........", "....g....", "........."],
}
ICON_COLORS = {
    "g": P["gold_lo"], "G": P["gold"], "r": P["red_dark"], "R": P["red_hi"], "b": P["mana_lo"], "B": P["mana"],
    "W": (240, 248, 255), "y": P["stamina_lo"], "Y": P["xp"], "o": P["wood_dark"], "O": P["wood"][3],
    "i": P["armor_lo"], "I": P["armor"],
}


def icon(name):
    rows = ICONS[name]
    img = Image.new("RGBA", (9, 9), (0, 0, 0, 0))
    px = img.load()
    palette = dict(ICON_COLORS)
    if name == "stamina":
        palette["Y"] = P["stamina_hi"]
    if name == "heart":
        palette["r"], palette["R"] = P["health_lo"], P["health_hi"]
    for y, row in enumerate(rows):
        for x, ch in enumerate(row):
            if ch != ".":
                px[x, y] = rgba(palette[ch])
    return img


NINE = {  # sprite: (border left/right, border top/bottom)
    "window": (WINDOW_BORDER, WINDOW_BORDER), "sheet": (3, 3), "button": (5, 4), "button_highlighted": (5, 4),
    "button_disabled": (5, 4), "tab": (4, 4), "tab_selected": (4, 4), "banner": (10, 4), "hud": (4, 4),
    "bar_background": (1, 1), "bar_xp": (1, 1), "bar_mana": (1, 1), "bar_stamina": (1, 1),
    "bar_large": (2, 2), "bar_health": (2, 3), "bar_poison": (2, 3), "bar_wither": (2, 3), "bar_absorption": (2, 3),
    "bar_armor": (2, 3),
}
# Names of the files in the mod: the window and sheet keep the names the Java code already uses.
FILES = {"window": "panel", "sheet": "inset", "slot": "item_frame", "bar_xp": "bar_progress"}


def all_sprites():
    sprites = {
        "window": window(), "sheet": sheet(), "slot": slot(),
        "button": button("normal"), "button_highlighted": button("hover"), "button_disabled": button("disabled"),
        "tab": tab(False), "tab_selected": tab(True), "banner": banner(), "hud": hud(),
        "bar_background": bar_frame(), "bar_xp": bar_fill("xp"), "bar_mana": bar_fill("mana"),
        "bar_stamina": bar_fill("stamina"), "bar_large": big_bar_frame(),
        "bar_health": big_bar_fill("health"), "bar_poison": big_bar_fill("poison"),
        "bar_wither": big_bar_fill("wither"), "bar_absorption": big_bar_fill("absorption"),
        "bar_armor": big_bar_fill("armor"),
    }
    for name in ICONS:
        sprites["icon/" + name] = icon(name)
    return sprites


def write_sprites(target):
    target = Path(target)
    for name, img in all_sprites().items():
        path = target / (FILES.get(name, name) + ".png")
        path.parent.mkdir(parents=True, exist_ok=True)
        img.save(path)
        meta = path.with_name(path.name + ".mcmeta")
        if name in NINE:
            bx, by = NINE[name]
            border = bx if bx == by else {"left": bx, "right": bx, "top": by, "bottom": by}
            meta.write_text(json.dumps({"gui": {"scaling": {"type": "nine_slice", "width": img.width,
                                                            "height": img.height, "border": border}}}, indent=2) + "\n")
        elif meta.exists():
            meta.unlink()


# ------------------------------------------------------------------ mockups
class Font:
    def __init__(self, jar):
        with zipfile.ZipFile(jar) as archive:
            self.atlas = Image.open(io.BytesIO(archive.read("assets/minecraft/textures/font/ascii.png"))).convert("RGBA")
        self.widths = {}
        for code in range(256):
            cx, cy = (code % 16) * 8, (code // 16) * 8
            width = 0
            for x in range(8):
                if any(self.atlas.getpixel((cx + x, cy + y))[3] for y in range(8)):
                    width = x + 1
            self.widths[code] = width

    @staticmethod
    def plain(text):
        return "".join(ch for ch in unicodedata.normalize("NFD", text) if unicodedata.category(ch) != "Mn")

    def width(self, text):
        total = 0
        for ch in self.plain(text):
            code = ord(ch)
            total += 4 if ch == " " else (self.widths.get(code, 5) + 1)
        return total

    def draw(self, img, x, y, text, color, shadow=False):
        if shadow:
            self.draw(img, x + 1, y + 1, text, tuple(v // 4 for v in color[:3]))
        for ch in self.plain(text):
            code = ord(ch)
            if ch == " ":
                x += 4
                continue
            if code < 256:
                glyph = self.atlas.crop(((code % 16) * 8, (code // 16) * 8, (code % 16) * 8 + 8, (code // 16) * 8 + 8))
                tinted = Image.new("RGBA", glyph.size, rgba(color))
                img.paste(tinted, (x, y), glyph)
            x += self.widths.get(code, 5) + 1
        return x


def nine(img, w, h, border):
    bx, by = border
    out = Image.new("RGBA", (w, h))
    sw, sh = img.size
    xs = [(0, bx, 0, bx), (bx, sw - bx, bx, w - bx), (sw - bx, sw, w - bx, w)]
    ys = [(0, by, 0, by), (by, sh - by, by, h - by), (sh - by, sh, h - by, h)]
    for sx0, sx1, dx0, dx1 in xs:
        for sy0, sy1, dy0, dy1 in ys:
            if dx1 <= dx0 or dy1 <= dy0:
                continue
            piece = img.crop((sx0, sy0, sx1, sy1))
            # tile the middle parts like Minecraft does
            for ty in range(dy0, dy1, sy1 - sy0):
                for tx in range(dx0, dx1, sx1 - sx0):
                    part = piece.crop((0, 0, min(sx1 - sx0, dx1 - tx), min(sy1 - sy0, dy1 - ty)))
                    out.paste(part, (tx, ty))
    return out


class Canvas:
    def __init__(self, font, w, h, sprites, items):
        self.font, self.sprites, self.items = font, sprites, items
        self.img = Image.new("RGBA", (w, h))
        px = self.img.load()
        rnd = random.Random(9)
        for y in range(h):
            for x in range(w):
                g = 50 + (y * 30) // h + rnd.randint(-3, 3)
                px[x, y] = (g // 2 + 10, g, g // 2 + 6, 255)

    def blit(self, name, x, y, w=None, h=None):
        img = self.sprites[name]
        if w is not None and name in NINE:
            img = nine(img, w, h, NINE[name])
        elif w is not None:
            img = img.resize((w, h), Image.NEAREST)
        self.img.alpha_composite(img, (x, y))

    def item(self, name, x, y, scale=1.0):
        img = self.items[name]
        size = int(16 * scale)
        self.img.alpha_composite(img.resize((size, size), Image.NEAREST), (x, y))

    def text(self, x, y, text, color, shadow=False):
        return self.font.draw(self.img, x, y, text, color, shadow)

    def centered(self, cx, y, text, color, shadow=False):
        self.text(cx - self.font.width(text) // 2, y, text, color, shadow)

    def fill(self, x0, y0, x1, y1, color):
        layer = Image.new("RGBA", (x1 - x0, y1 - y0), color)
        self.img.alpha_composite(layer, (x0, y0))

    def coins(self, x, y, copper, color):
        gold, silver, rest = copper // 10_000, (copper // 100) % 100, copper % 100
        for amount, item in ((gold, "gold_coin"), (silver, "silver_coin"), (rest, "copper_coin")):
            if amount or (item == "copper_coin" and not gold and not silver):
                self.item(item, x, y - 2, 0.75)
                x = self.text(x + 13, y, str(amount), color) + 3
        return x

    def button(self, x, y, w, h, label, state="normal"):
        self.blit({"normal": "button", "hover": "button_highlighted", "disabled": "button_disabled"}[state], x, y, w, h)
        color = (255, 236, 180) if state == "hover" else (246, 228, 190) if state == "normal" else (170, 160, 150)
        self.centered(x + w // 2, y + (h - 8) // 2, label, color, shadow=state != "disabled")

    def window(self, x, y, w, h, title):
        self.blit("window", x, y, w, h)
        tw = self.font.width(title) + 30
        self.blit("banner", x + (w - tw) // 2, y - 8, tw, 18)
        self.centered(x + w // 2, y - 3, title, (250, 236, 200), shadow=True)

    def save(self, path, scale=3):
        self.img.resize((self.img.width * scale, self.img.height * scale), Image.NEAREST).save(path)


def load_items(jar, mod_items):
    items = {}
    with zipfile.ZipFile(jar) as archive:
        for name in ("iron_ingot", "coal", "flint", "paper", "emerald", "iron_sword", "iron_axe", "iron_chestplate",
                     "goat_horn", "feather", "book", "writable_book"):
            items[name] = Image.open(io.BytesIO(archive.read(f"assets/minecraft/textures/item/{name}.png"))).convert("RGBA")
    for path in Path(mod_items).glob("*.png"):
        items[path.stem] = Image.open(path).convert("RGBA")
    return items


INK, INK_SOFT, RED = P["ink"], P["ink_soft"], P["red"]


def tabs(c, x, y, labels, selected):
    """Bookmark ribbons in a row; the selected one is parchment. Returns the bottom y."""
    tx = x
    for index, label in enumerate(labels):
        tw = c.font.width(label) + 16
        chosen = index == selected
        c.blit("tab_selected" if chosen else "tab", tx, y, tw, 15)
        c.centered(tx + tw // 2, y + 4, label, INK if chosen else (246, 228, 190), shadow=not chosen)
        tx += tw + 3
    return y + 15


def trade_mockup(font, sprites, items, path):
    c = Canvas(font, 300, 226, sprites, items)
    w, h = 240, 200
    x, y = (300 - w) // 2, 16
    c.window(x, y, w, h, "Bertrand, herrero")
    ix, iw = x + 12, w - 24
    top = y + 14
    tabs(c, ix, top, ["Comprar", "Vender", "Oficio"], 0)
    c.fill(ix, top + 15, ix + iw, top + 16, rgba(P["gold_lo"]))
    c.text(ix, top + 20, "Lo que vende. Pagas en monedas.", INK_SOFT)
    # quantity selector
    qy = top + 32
    c.text(ix, qy + 2, "Cantidad", INK)
    c.button(ix + 48, qy, 12, 12, "-")
    c.blit("sheet", ix + 62, qy, 22, 12)
    c.centered(ix + 73, qy + 2, "1", INK)
    c.button(ix + 86, qy, 12, 12, "+")
    c.text(ix + 103, qy + 2, "Mayus+clic: 10", INK_SOFT)
    # list
    ly = qy + 16
    c.blit("sheet", ix, ly, iw, 3 * 24 + 4)
    rows = [("whetstone", "Piedra de afilar", 40, 2, "hover"), ("repair_kit", "Kit de reparacion", 60, 1, "normal"),
            ("iron_ingot", "Lingote de hierro", 26, 0, "disabled")]
    for i, (item, name, price, stock, state) in enumerate(rows):
        ry = ly + 2 + i * 24
        if i % 2 == 0:
            c.fill(ix + 2, ry, ix + iw - 2, ry + 24, (90, 58, 30, 26))
        c.blit("slot", ix + 3, ry + 3)
        c.item(item, ix + 4, ry + 4)
        c.text(ix + 25, ry + 4, name, INK)
        end = c.coins(ix + 25, ry + 14, price, INK_SOFT)
        c.blit("icon/stock", ix + 78, ry + 13)
        c.text(ix + 89, ry + 14, f"quedan {stock}" if stock else "agotado", INK_SOFT if stock else RED)
        c.button(ix + iw - 58, ry + 4, 54, 16, "Comprar", state)
    # footer: money, then a hint
    fy = ly + 3 * 24 + 8
    c.fill(ix, fy, ix + iw, fy + 1, rgba(P["gold_lo"]))
    c.text(ix, fy + 5, "Tus monedas", INK_SOFT)
    c.coins(ix, fy + 16, 12_345, INK)
    c.text(ix + 92, fy + 5, "Su caja", INK_SOFT)
    c.coins(ix + 92, fy + 16, 620, INK)
    c.button(ix + iw - 44, fy + 8, 44, 16, "Cerrar")
    c.blit("icon/hint", ix, fy + 31)
    c.text(ix + 11, fy + 32, "Tu Carisma abarata lo que compras.", INK_SOFT)
    c.save(path)


def hud_plate(c, ox, oy, scale=1.0):
    """The compact HUD: level shield, XP percentage, then XP, mana and stamina bars."""
    layer = Canvas(c.font, 92, 44, c.sprites, c.items)
    layer.img = Image.new("RGBA", (92, 44), (0, 0, 0, 0))
    w = 92
    layer.blit("hud", 0, 0, w, 44)
    layer.blit("icon/level", 4, 4)
    layer.text(15, 5, "Nivel 12", (250, 236, 200), shadow=True)
    layer.text(w - 5 - c.font.width("62%"), 5, "62%", (214, 190, 140), shadow=True)
    for i, (kind, value) in enumerate((("xp", 0.62), ("mana", 0.4), ("stamina", 0.85))):
        by = 17 + i * 8
        layer.blit("icon/" + kind, 4, by - 2)
        layer.blit("bar_background", 15, by, w - 20, 5)
        layer.blit("bar_" + kind, 15, by, int((w - 22) * value) + 2, 5)
    img = layer.img
    if scale != 1.0:
        img = img.resize((int(92 * scale), int(44 * scale)), Image.BILINEAR)
    c.img.alpha_composite(img, (ox, oy))


def hud_mockup(font, sprites, items, path):
    c = Canvas(font, 300, 70, sprites, items)
    x = 6
    for scale, label in ((0.5, "50%"), (0.75, "75% (predeterminado)"), (1.0, "100%")):
        hud_plate(c, x, 6, scale)
        c.text(x, 56, label, (235, 235, 235), shadow=True)
        x += max(int(92 * scale), c.font.width(label)) + 12
    c.save(path)


def character_mockup(font, sprites, items, path):
    c = Canvas(font, 320, 240, sprites, items)
    w, h = 272, 220
    x, y = (320 - w) // 2, 16
    c.window(x, y, w, h, "Aldric - Humano, Guerrero")
    ix, iw = x + 12, w - 24
    top = y + 14
    tabs(c, ix, top, ["Atributos", "Estadisticas", "Habilidades"], 0)
    c.fill(ix, top + 15, ix + iw, top + 16, rgba(P["gold_lo"]))
    # level line
    c.blit("icon/level", ix, top + 21)
    c.text(ix + 11, top + 22, "Nivel 12", INK)
    c.blit("bar_background", ix + 58, top + 23, 100, 5)
    c.blit("bar_xp", ix + 58, top + 23, 64, 5)
    c.text(ix + iw - font.width("2310/3726 XP"), top + 22, "2310/3726 XP", INK_SOFT)
    # points badge
    c.blit("sheet", ix, top + 34, iw, 14)
    c.text(ix + 4, top + 37, "Puntos por repartir:", INK)
    c.text(ix + 4 + font.width("Puntos por repartir: "), top + 37, "3", RED)
    c.blit("icon/hint", ix + 122, top + 36)
    c.text(ix + 133, top + 37, "Raton encima: que hace", INK_SOFT)
    # attribute table
    ty = top + 52
    c.text(ix + 4, ty, "Atributo", RED)
    for label, cx in (("Base", ix + 128), ("Puntos", ix + 160), ("Total", ix + 196)):
        c.centered(cx, ty, label, RED)
    rows = [("Fuerza", 10, 4, "14.0", "+1.4 dano"), ("Agilidad", 10, 2, "12.0", ""), ("Vitalidad", 10, 5, "15.0", ""),
            ("Resistencia", 10, 0, "10.0", ""), ("Inteligencia", 10, 0, "9.0", ""), ("Sabiduria", 10, 1, "11.0", ""),
            ("Carisma", 10, 0, "10.0", ""), ("Suerte", 10, 0, "10.0", "")]
    for i, (name, base, spent, total, _) in enumerate(rows):
        ry = ty + 11 + i * 14
        if i % 2 == 0:
            c.fill(ix, ry - 2, ix + iw, ry + 12, (90, 58, 30, 26))
        c.text(ix + 4, ry + 1, name, INK)
        c.centered(ix + 128, ry + 1, str(base), INK_SOFT)
        c.centered(ix + 160, ry + 1, str(spent), INK)
        c.centered(ix + 196, ry + 1, total, INK if i else RED)
        c.button(ix + iw - 30, ry - 1, 13, 12, "-", "disabled" if spent == 0 else "normal")
        c.button(ix + iw - 15, ry - 1, 13, 12, "+")
    by = ty + 11 + 8 * 14 + 4
    c.button(ix, by, 64, 16, "Confirmar")
    c.button(ix + 68, by, 64, 16, "Deshacer", "disabled")
    c.button(ix + iw - 50, by, 50, 16, "Cerrar")
    c.save(path)


# ------------------------------------------------------------------ character menu: skills tab options
SKILLS = [  # (item, name, kind, state) for a warrior; state: equipped key, "on", "off", "locked", "future"
    ("iron_sword", "Golpe potente", "active", "Z"),
    ("iron_axe", "Torbellino", "active", "locked"),
    ("iron_chestplate", "Curtido en batalla", "passive", "locked"),
]
GREEN = (47, 107, 42)


def tooltip(c, x, y, lines):
    w = max(c.font.width(text) for text, _ in lines) + 8
    h = len(lines) * 10 + 6
    c.fill(x, y, x + w, y + h, (44, 30, 22, 240))
    c.fill(x, y, x + w, y + 1, rgba(P["gold_hi"]))
    c.fill(x, y + h - 1, x + w, y + h, (138, 95, 44, 255))
    c.fill(x, y, x + 1, y + h, rgba(P["gold_hi"]))
    c.fill(x + w - 1, y, x + w, y + h, (138, 95, 44, 255))
    for i, (text, color) in enumerate(lines):
        c.text(x + 4, y + 4 + i * 10, text, color, shadow=True)


def outline(c, x, y, w, h, color):
    c.fill(x, y, x + w, y + 1, color)
    c.fill(x, y + h - 1, x + w, y + h, color)
    c.fill(x, y, x + 1, y + h, color)
    c.fill(x + w - 1, y, x + w, y + h, color)


def skill_slot(c, x, y, item=None, state="on", size=20, key=None, selected=False):
    c.blit("slot", x, y, size, size)
    if item:
        c.item(item, x + (size - 16) // 2, y + (size - 16) // 2)
        if state in ("locked", "off"):
            c.fill(x + 1, y + 1, x + size - 1, y + size - 1, (20, 12, 8, 150 if state == "locked" else 90))
        if state == "locked":
            c.fill(x + size - 7, y + size - 8, x + size - 2, y + size - 4, (200, 170, 90, 255))
            c.fill(x + size - 6, y + size - 10, x + size - 3, y + size - 8, (200, 170, 90, 255))
    if key:
        c.text(x + size - 1 - c.font.width(key), y + size - 8, key, (246, 228, 190), shadow=True)
    if selected:
        outline(c, x - 1, y - 1, size + 2, size + 2, rgba(P["gold_hi"]))


def menu_frame(c, x, y, w, h, selected=3):
    c.window(x, y, w, h, "Aldric - Humano, Guerrero")
    ix, iw = x + 12, w - 24
    top = y + 14
    tabs(c, ix, top, ["Resumen", "Atributos", "Estadisticas", "Habilidades"], selected)
    c.fill(ix, top + 15, ix + iw, top + 16, rgba(P["gold_lo"]))
    return ix, iw, top + 20


def key_bar(c, x, y, keys=("iron_sword", None, None)):
    """The three equipped slots, labelled Z, X and C."""
    for i, (key, item) in enumerate(zip("ZXC", keys)):
        skill_slot(c, x + i * 23, y, item, key=key)
    return x + 3 * 23


def skills_option_a(font, sprites, items, path):
    """Libro: grid of every skill of the class (actives and passives) and a detail page for the selected one."""
    c = Canvas(font, 340, 254, sprites, items)
    x, y, w, h = 20, 18, 300, 228
    ix, iw, top = menu_frame(c, x, y, w, h)
    c.text(ix, top, "Activas  1/10", RED)
    for i in range(10):
        sx, sy = ix + (i % 5) * 23, top + 10 + (i // 5) * 23
        if i < 2:
            item, name, kind, state = SKILLS[i]
            skill_slot(c, sx, sy, item, "locked" if state == "locked" else "on", selected=i == 0)
        else:
            c.blit("slot", sx, sy, 20, 20)
            c.fill(sx + 1, sy + 1, sx + 19, sy + 19, (60, 40, 24, 70))
    c.text(ix, top + 60, "Pasivas  0/10", RED)
    for i in range(10):
        sx, sy = ix + (i % 5) * 23, top + 70 + (i // 5) * 23
        if i == 0:
            skill_slot(c, sx, sy, "iron_chestplate", "locked")
        else:
            c.blit("slot", sx, sy, 20, 20)
            c.fill(sx + 1, sy + 1, sx + 19, sy + 19, (60, 40, 24, 70))
    # detail page
    dx, dw = ix + 122, iw - 122
    c.blit("sheet", dx, top - 2, dw, 120)
    c.blit("slot", dx + 4, top + 2)
    c.item("iron_sword", dx + 5, top + 3)
    c.text(dx + 26, top + 3, "Golpe potente", INK)
    c.text(dx + 26, top + 13, "Activa - en Z", GREEN)
    lines = [("6 estamina, recarga 6 s", INK_SOFT), ("", INK), ("Un golpe brutal con todo", INK),
             ("el peso del arma.", INK), ("", INK), ("Dano: 13.2 al objetivo", INK), ("que miras (4 bloques)", INK),
             ("4 + 0.3 por punto de Fuerza", INK_SOFT), ("+ 100 % del dano del arma", INK_SOFT)]
    for i, (text, color) in enumerate(lines):
        c.text(dx + 5, top + 25 + i * 10, text, color)
    # equipped keys and hint
    by = top + 124
    c.fill(ix, by - 3, ix + iw, by - 2, rgba(P["gold_lo"]))
    c.text(ix, by + 6, "Teclas", RED)
    key_bar(c, ix + 40, by)
    c.blit("icon/hint", ix + 112, by + 5)
    c.text(ix + 123, by + 6, "Arrastra a Z, X o C", INK_SOFT)
    c.blit("icon/hint", ix, by + 28)
    c.text(ix + 11, by + 29, "Bloqueada: mision del instructor del gremio", INK_SOFT)
    c.button(ix + iw - 46, by + 40, 46, 16, "Cerrar")
    c.save(path)


def skills_option_b(font, sprites, items, path):
    """Lista: the keys on top, then one row per skill with its effect and state; a tooltip has the numbers."""
    c = Canvas(font, 340, 254, sprites, items)
    x, y, w, h = 20, 18, 300, 228
    ix, iw, top = menu_frame(c, x, y, w, h)
    c.blit("sheet", ix, top, iw, 26)
    c.text(ix + 4, top + 9, "Teclas", RED)
    key_bar(c, ix + 44, top + 3)
    c.text(ix + 118, top + 5, "Arrastra una habilidad", INK_SOFT)
    c.text(ix + 118, top + 15, "activa a una casilla", INK_SOFT)
    sub = top + 30
    tabs(c, ix, sub, ["Activas", "Pasivas"], 0)
    c.fill(ix, sub + 15, ix + iw, sub + 16, rgba(P["gold_lo"]))
    rows = [("iron_sword", "Golpe potente", "13.2 de dano - 6 estamina - 6 s", "En Z", GREEN),
            ("iron_axe", "Torbellino", "Mision: Limpiar los caminos", "Nivel 5", RED),
            (None, "Mas habilidades", "llegaran con nuevas misiones", "", INK_SOFT)]
    for i, (item, name, line, state, color) in enumerate(rows):
        ry = sub + 20 + i * 30
        if i % 2 == 0:
            c.fill(ix, ry, ix + iw, ry + 28, (90, 58, 30, 26))
        if item:
            skill_slot(c, ix + 3, ry + 4, item, "locked" if state == "Nivel 5" else "on")
        else:
            c.blit("slot", ix + 3, ry + 4, 20, 20)
        c.text(ix + 28, ry + 5, name, INK if item else INK_SOFT)
        c.text(ix + 28, ry + 16, line, INK_SOFT)
        c.text(ix + iw - 6 - c.font.width(state), ry + 10, state, color)
    tooltip(c, ix + 40, sub + 36, [("Golpe potente", (255, 200, 80)), ("Activa - 6 estamina - recarga 6 s", (120, 220, 230)),
                                   ("13.2 de dano al objetivo que miras", (255, 255, 255)),
                                   ("+0.3 por punto de Fuerza (ahora 4)", (130, 130, 130))])
    c.fill(ix, top + 144, ix + iw, top + 145, rgba(P["gold_lo"]))
    c.button(ix + iw - 46, top + 152, 46, 16, "Cerrar")
    c.blit("icon/hint", ix, top + 156)
    c.text(ix + 11, top + 157, "Raton encima: numeros exactos", INK_SOFT)
    c.save(path)


def skills_option_c(font, sprites, items, path):
    """Senda: the class quests as a path of nodes, from the first skill to the last, beside a detail page."""
    c = Canvas(font, 340, 254, sprites, items)
    x, y, w, h = 20, 18, 300, 228
    ix, iw, top = menu_frame(c, x, y, w, h)
    c.text(ix, top, "Senda del guerrero", RED)
    nodes = [("iron_sword", "Golpe potente", "Nivel 2", "on", 0), ("iron_axe", "Torbellino", "Nivel 5", "locked", 1),
             ("iron_chestplate", "Curtido", "Nivel 8", "locked", 2)]
    for i, (item, name, level, state, col) in enumerate(nodes):
        nx, ny = ix + 8, top + 12 + i * 36
        if i > 0:
            c.fill(nx + 11, ny - 13, nx + 13, ny, rgba(P["gold_lo"]) if state == "locked" else rgba(P["gold_hi"]))
        skill_slot(c, nx, ny, item, state, size=24, selected=i == 0)
        c.text(nx + 30, ny + 3, name, INK if state != "locked" else INK_SOFT)
        c.text(nx + 30, ny + 13, "Aprendida" if state == "on" else level, GREEN if state == "on" else INK_SOFT)
    c.text(ix + 8, top + 122, "...", INK_SOFT)
    dx, dw = ix + 128, iw - 128
    c.blit("sheet", dx, top - 2, dw, 120)
    c.text(dx + 5, top + 3, "Torbellino", INK)
    c.text(dx + 5, top + 13, "Activa - bloqueada", RED)
    lines = [("10 estamina, recarga 12 s", INK_SOFT), ("", INK), ("Giras y golpeas a todos", INK),
             ("los enemigos cercanos.", INK), ("Dano: 7.6 a 3.5 bloques", INK), ("", INK),
             ("Como se consigue:", RED), ("Mision Limpiar los caminos", INK), ("Instructor, desde nivel 5", INK_SOFT)]
    for i, (text, color) in enumerate(lines):
        c.text(dx + 5, top + 25 + i * 10, text, color)
    by = top + 140
    c.fill(ix, by - 3, ix + iw, by - 2, rgba(P["gold_lo"]))
    c.text(ix, by + 6, "Teclas", RED)
    key_bar(c, ix + 40, by)
    c.blit("icon/hint", ix + 112, by + 5)
    c.text(ix + 123, by + 6, "Arrastra a Z, X o C", INK_SOFT)
    c.button(ix + iw - 46, by + 30, 46, 16, "Cerrar")
    c.save(path)


def summary_mockup(font, sprites, items, path):
    """Resumen: who the character is, level and XP, the main numbers and how far along the skills are."""
    c = Canvas(font, 340, 254, sprites, items)
    x, y, w, h = 20, 18, 300, 228
    ix, iw, top = menu_frame(c, x, y, w, h, selected=0)
    c.blit("sheet", ix, top, 70, 96)
    c.fill(ix + 24, top + 10, ix + 46, top + 32, (120, 90, 64, 255))
    c.fill(ix + 20, top + 32, ix + 50, top + 66, (70, 90, 120, 255))
    c.fill(ix + 22, top + 66, ix + 48, top + 88, (60, 50, 40, 255))
    c.text(ix + 78, top + 2, "Aldric", INK)
    c.text(ix + 78, top + 12, "Humano - Guerrero", INK_SOFT)
    c.blit("icon/level", ix + 78, top + 25)
    c.text(ix + 89, top + 26, "Nivel 12", INK)
    c.blit("bar_background", ix + 78, top + 37, iw - 78, 5)
    c.blit("bar_xp", ix + 78, top + 37, int((iw - 80) * 0.62) + 2, 5)
    c.text(ix + 78, top + 45, "2310 / 3726 XP", INK_SOFT)
    for i, line in enumerate(["Combatiente de primera linea:", "mucha Fuerza, Vitalidad y", "Resistencia."]):
        c.text(ix + 78, top + 59 + i * 10, line, INK)
    sy = top + 102
    c.fill(ix, sy - 3, ix + iw, sy - 2, rgba(P["gold_lo"]))
    stats = [("Vida", "26 / 26"), ("Mana", "20 / 20"), ("Estamina", "34 / 34"), ("Armadura", "6")]
    for i, (label, value) in enumerate(stats):
        cx = ix + (i % 2) * (iw // 2)
        cy = sy + (i // 2) * 12
        c.text(cx + 2, cy, label, INK_SOFT)
        c.text(cx + iw // 2 - 8 - c.font.width(value), cy, value, INK)
    c.text(ix + 2, sy + 28, "Habilidades", INK_SOFT)
    c.text(ix + iw // 2 - 8 - c.font.width("1 / 3"), sy + 28, "1 / 3", INK)
    c.text(ix + iw // 2 + 2, sy + 28, "Profesiones", INK_SOFT)
    c.text(ix + iw - 8 - c.font.width("Mineria"), sy + 28, "Mineria", INK)
    c.text(ix + 2, sy + 44, "Mision en curso", RED)
    c.item("book", ix + 2, sy + 54, 0.75)
    c.text(ix + 16, sy + 56, "Limpiar los caminos  7/12", INK)
    c.button(ix + iw - 46, sy + 76, 46, 16, "Cerrar")
    c.save(path)


def main():
    if len(sys.argv) >= 3 and sys.argv[1] == "sprites":
        write_sprites(sys.argv[2])
    elif len(sys.argv) >= 4 and sys.argv[1] == "mockups":
        font = Font(sys.argv[2])
        sprites = all_sprites()
        items = load_items(sys.argv[2], Path(__file__).resolve().parent.parent
                           / "src/main/resources/assets/medievalrpg/textures/item")
        target = Path(sys.argv[3])
        target.mkdir(parents=True, exist_ok=True)
        trade_mockup(font, sprites, items, target / "trade.png")
        hud_mockup(font, sprites, items, target / "hud.png")
        character_mockup(font, sprites, items, target / "character.png")
        skills_option_a(font, sprites, items, target / "skills_a_libro.png")
        skills_option_b(font, sprites, items, target / "skills_b_lista.png")
        skills_option_c(font, sprites, items, target / "skills_c_senda.png")
        summary_mockup(font, sprites, items, target / "summary.png")
    else:
        print(__doc__)


if __name__ == "__main__":
    main()
