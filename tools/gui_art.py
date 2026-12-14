"""Generador de las texturas GUI de Medieval RPG (pixel art original, dibujado por código).

Uso:
    python3 tools/gui_art.py sprites <estilo> <carpeta_destino>
    python3 tools/gui_art.py mockup <estilo> <archivo.png>

Cada sprite se dibuja píxel a píxel con un ruido determinista, así que las texturas
se pueden regenerar idénticas. No se parte de ninguna imagen de terceros.
"""
import json
import random
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFont

# ---------------------------------------------------------------- paletas
STYLES = {
    "madera": dict(
        outline=(36, 22, 14), frame=[(108, 66, 38), (122, 78, 44), (92, 56, 30), (132, 86, 50)],
        frame_hi=(156, 106, 62), frame_lo=(66, 40, 22),
        paper=(233, 212, 166), paper_dark=(214, 188, 140), paper_edge=(190, 160, 112),
        ink=(55, 37, 27), ink_soft=(112, 80, 57), accent=(142, 42, 34), accent_dark=(94, 25, 20),
        gold=(213, 168, 94), gold_hi=(244, 214, 142), gold_lo=(150, 108, 50),
        metal=(74, 74, 82), metal_hi=(164, 164, 172), metal_lo=(40, 40, 46),
        btn=(122, 76, 42), btn_hi=(158, 104, 58), btn_lo=(74, 44, 22), btn_text=(246, 228, 190),
        corner="rivet", interior="paper",
    ),
    "piedra": dict(
        outline=(24, 22, 26), frame=[(112, 110, 116), (98, 96, 104), (124, 122, 128), (90, 88, 96)],
        frame_hi=(156, 154, 160), frame_lo=(58, 56, 62),
        paper=(46, 42, 48), paper_dark=(38, 35, 40), paper_edge=(28, 26, 30),
        ink=(238, 224, 196), ink_soft=(176, 162, 140), accent=(40, 64, 128), accent_dark=(24, 38, 82),
        gold=(213, 168, 94), gold_hi=(244, 214, 142), gold_lo=(150, 108, 50),
        metal=(150, 116, 56), metal_hi=(236, 200, 120), metal_lo=(90, 66, 30),
        btn=(104, 102, 110), btn_hi=(146, 144, 152), btn_lo=(62, 60, 66), btn_text=(246, 236, 214),
        corner="stone", interior="slate",
    ),
    "codice": dict(
        outline=(52, 24, 16), frame=[(92, 44, 28), (102, 50, 32), (84, 40, 26), (110, 56, 36)],
        frame_hi=(140, 76, 48), frame_lo=(58, 26, 16),
        paper=(240, 224, 186), paper_dark=(226, 206, 160), paper_edge=(204, 178, 126),
        ink=(48, 30, 24), ink_soft=(120, 66, 50), accent=(150, 30, 30), accent_dark=(96, 18, 18),
        gold=(222, 176, 78), gold_hi=(252, 226, 140), gold_lo=(160, 112, 40),
        metal=(222, 176, 78), metal_hi=(252, 226, 140), metal_lo=(160, 112, 40),
        btn=(98, 46, 30), btn_hi=(132, 70, 44), btn_lo=(60, 26, 16), btn_text=(250, 232, 190),
        corner="knot", interior="paper",
    ),
}


def rgba(c, a=255):
    return (c[0], c[1], c[2], a)


def jitter(c, rnd, amount=6):
    d = rnd.randint(-amount, amount)
    return tuple(max(0, min(255, v + d)) for v in c)


# ---------------------------------------------------------------- sprites
def panel(p, size=32, border=8, seed=1):
    """Marco nine-slice: borde de `border` píxeles y centro repetible."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    for y in range(size):
        for x in range(size):
            edge = min(x, y, size - 1 - x, size - 1 - y)
            if edge == 0:
                c = p["outline"]
            elif edge < border - 2:
                if p["corner"] == "stone":
                    # sillares con juntas de mortero
                    row = y // 4
                    joint = (y % 4 == 0) or ((x + (row % 2) * 3) % 7 == 0)
                    c = p["frame_lo"] if joint else jitter(p["frame"][(x // 7 + row) % 4], rnd, 5)
                else:
                    # vetas de madera / cuero según la orientación del lado
                    along = x if min(y, size - 1 - y) < min(x, size - 1 - x) else y
                    across = y if along == x else x
                    c = jitter(p["frame"][(across * 3 + along // 5) % 4], rnd, 4)
                if edge == 1:
                    c = p["frame_hi"] if (x < size // 2 and y < size // 2) else c
                if edge == border - 3:
                    c = p["frame_lo"]
            elif edge == border - 2:
                c = p["gold_lo"] if p["corner"] != "stone" else p["outline"]
            elif edge == border - 1:
                c = p["paper_edge"]
            else:
                if p["interior"] == "slate":
                    c = jitter(p["paper"], rnd, 3)
                else:
                    c = p["paper_dark"] if rnd.random() < 0.08 else jitter(p["paper"], rnd, 3)
            px[x, y] = rgba(c)
    # adornos de esquina
    for cx, cy in ((1, 1), (size - 7, 1), (1, size - 7), (size - 7, size - 7)):
        corner(px, p, cx, cy)
    return img


def corner(px, p, x0, y0):
    kind = p["corner"]
    if kind == "rivet":
        for y in range(6):
            for x in range(6):
                px[x0 + x, y0 + y] = rgba(p["metal_lo"] if x in (0, 5) or y in (0, 5) else p["metal"])
        px[x0 + 2, y0 + 2] = rgba(p["metal_hi"])
        px[x0 + 3, y0 + 2] = rgba(p["metal_hi"])
        px[x0 + 2, y0 + 3] = rgba(p["metal_hi"])
        px[x0 + 3, y0 + 3] = rgba(p["metal_lo"])
    elif kind == "stone":
        for y in range(6):
            for x in range(6):
                if x in (0, 5) or y in (0, 5):
                    px[x0 + x, y0 + y] = rgba(p["metal_lo"])
                else:
                    px[x0 + x, y0 + y] = rgba(p["metal"])
        px[x0 + 2, y0 + 2] = rgba(p["metal_hi"])
        px[x0 + 3, y0 + 3] = rgba(p["gold_hi"])
    else:  # nudo dorado de códice
        shape = ["..##..", ".#..#.", "#.##.#", "#.##.#", ".#..#.", "..##.."]
        for y, row in enumerate(shape):
            for x, ch in enumerate(row):
                if ch == "#":
                    px[x0 + x, y0 + y] = rgba(p["gold_hi"] if (x + y) % 3 == 0 else p["gold"])


def inset(p, size=18, seed=2):
    """Hueco hundido para ranuras, listas y barras."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    px = img.load()
    dark = p["paper_dark"] if p["interior"] == "paper" else p["paper_edge"]
    for y in range(size):
        for x in range(size):
            if x == 0 or y == 0:
                c = p["ink_soft"] if p["interior"] == "paper" else p["outline"]
            elif x == size - 1 or y == size - 1:
                c = p["paper"] if p["interior"] == "paper" else p["frame_lo"]
            else:
                c = jitter(dark, rnd, 3)
            px[x, y] = rgba(c)
    return img


def button(p, state, w=64, h=20, seed=3):
    """state: normal, hover, disabled."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    base, hi, lo = p["btn"], p["btn_hi"], p["btn_lo"]
    grey = lambda c: tuple(int(v * 0.45 + 78 * 0.55) for v in c)
    if state == "disabled":
        base, hi, lo = grey(base), grey(hi), grey(lo)
    for y in range(h):
        for x in range(w):
            edge = min(x, y, w - 1 - x, h - 1 - y)
            if edge == 0:
                c = p["gold"] if state == "hover" else p["outline"]
            elif x == 1 or y == 1:
                c = hi
            elif x == w - 2 or y == h - 2:
                c = lo
            else:
                c = jitter(p["frame"][(y + x // 9) % 4] if p["corner"] == "rivet" else base, rnd, 3)
                if state == "disabled":
                    c = grey(c)
                elif state == "hover":
                    c = tuple(min(255, v + 14) for v in c)
                if p["corner"] == "stone" and (x + (y // 5) * 4) % 13 == 0:
                    c = lo
            px[x, y] = rgba(c)
    if p["corner"] == "knot":  # costura dorada
        for x in range(3, w - 3, 2):
            px[x, 2] = rgba(p["gold_lo"])
            px[x, h - 3] = rgba(p["gold_lo"])
    return img


def banner(p, w=48, h=16, seed=4):
    """Cinta del título: cuerpo nine-slice horizontal con extremos en cola de golondrina."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for y in range(h):
        for x in range(w):
            notch = 5 - abs(y - h // 2 + 0.5) * 0.7
            if x < notch or w - 1 - x < notch:
                continue
            if y == 0 or y == h - 1:
                c = p["outline"]
            elif y == 1 or y == h - 2:
                c = p["gold"]
            elif y == 2:
                c = p["gold_lo"]
            else:
                c = jitter(p["accent"], rnd, 4)
                if y == h - 3:
                    c = p["accent_dark"]
            px[x, y] = rgba(c)
    # sombras de los pliegues junto a las colas
    for y in range(2, h - 2):
        for x in (7, w - 8):
            if px[x, y][3]:
                px[x, y] = rgba(p["accent_dark"])
    return img


def bar(p, filled, w=32, h=6, seed=5):
    rnd = random.Random(seed)
    img = Image.new("RGBA", (w, h))
    px = img.load()
    for y in range(h):
        for x in range(w):
            if x in (0, w - 1) or y in (0, h - 1):
                c = p["outline"]
            elif filled:
                c = p["gold_hi"] if y == 1 else (p["gold_lo"] if y == h - 2 else jitter(p["gold"], rnd, 4))
            else:
                c = (40, 30, 24) if y > 1 else (24, 18, 14)
            px[x, y] = rgba(c)
    return img


def tooltip(p, size=16, seed=6):
    img = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    px = img.load()
    rnd = random.Random(seed)
    for y in range(size):
        for x in range(size):
            edge = min(x, y, size - 1 - x, size - 1 - y)
            if edge == 0:
                c, a = p["outline"], 255
            elif edge == 1:
                c, a = p["gold"], 255
            else:
                c, a = jitter((44, 30, 22), rnd, 2), 240
            px[x, y] = rgba(c, a)
    return img


def divider(p, w=32, h=5):
    img = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    px = img.load()
    for x in range(w):
        px[x, 2] = rgba(p["gold_lo"])
        px[x, 1] = rgba(p["gold"] if x % 4 else p["gold_hi"], 160)
    return img


def ornament(p):
    """Rombo central del separador."""
    img = Image.new("RGBA", (9, 5), (0, 0, 0, 0))
    px = img.load()
    for y in range(5):
        r = 2 - abs(y - 2)
        for x in range(4 - r * 2, 5 + r * 2):
            px[x, y] = rgba(p["accent"] if (x, y) == (4, 2) else p["gold"])
    return img


def hud(p, size=16, seed=7):
    """Marco fino de madera con interior de cuero oscuro translúcido para el HUD."""
    rnd = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    px = img.load()
    for y in range(size):
        for x in range(size):
            edge = min(x, y, size - 1 - x, size - 1 - y)
            if edge == 0:
                c, a = p["outline"], 255
            elif edge == 1:
                c, a = jitter(p["frame"][(x + y) % 4], rnd, 4), 255
            elif edge == 2:
                c, a = p["gold_lo"], 255
            else:
                c, a = jitter((48, 33, 25), rnd, 2), 215
            px[x, y] = rgba(c, a)
    for cx, cy in ((0, 0), (size - 3, 0), (0, size - 3), (size - 3, size - 3)):
        for y in range(3):
            for x in range(3):
                px[cx + x, cy + y] = rgba(p["metal_lo"] if (x, y) != (1, 1) else p["metal_hi"])
    return img


def slot(p):
    """Ranura extra del inventario: aro de hierro con remaches y fondo como el de vanilla."""
    img = Image.new("RGBA", (18, 18))
    px = img.load()
    for y in range(18):
        for x in range(18):
            edge = min(x, y, 17 - x, 17 - y)
            if edge == 0:
                c = p["metal_lo"]
            elif x == 1 or y == 1:
                c = (55, 55, 55)
            elif x == 16 or y == 16:
                c = (255, 255, 255)
            else:
                c = (139, 139, 139)
            px[x, y] = rgba(c)
    for x, y in ((0, 0), (17, 0), (0, 17), (17, 17)):
        px[x, y] = rgba(p["gold"])
    for x, y in ((8, 0), (9, 0), (0, 8), (0, 9), (17, 8), (17, 9), (8, 17), (9, 17)):
        px[x, y] = rgba(p["metal_hi"])
    return img


SPRITES = {
    "panel": lambda p: panel(p),
    "inset": lambda p: inset(p),
    "button": lambda p: button(p, "normal"),
    "button_highlighted": lambda p: button(p, "hover"),
    "button_disabled": lambda p: button(p, "disabled"),
    "banner": lambda p: banner(p),
    "bar_background": lambda p: bar(p, False),
    "bar_progress": lambda p: bar(p, True),
    "tooltip": lambda p: tooltip(p),
    "divider": lambda p: divider(p),
    "hud": lambda p: hud(p),
    "slot": lambda p: slot(p),
    "ornament": lambda p: ornament(p),
}


def _nine(w, h, border):
    return {"type": "nine_slice", "width": w, "height": h, "border": border}


SCALING = {
    "panel": _nine(32, 32, 8),
    "inset": _nine(18, 18, 2),
    "button": _nine(64, 20, 3),
    "button_highlighted": _nine(64, 20, 3),
    "button_disabled": _nine(64, 20, 3),
    "banner": _nine(48, 16, {"left": 9, "top": 3, "right": 9, "bottom": 3}),
    "bar_background": _nine(32, 6, 1),
    "bar_progress": _nine(32, 6, 1),
    "divider": {"type": "tile", "width": 32, "height": 5},
    "hud": _nine(16, 16, 4),
}


# ---------------------------------------------------------------- maqueta
def nine(img, w, h, b):
    out = Image.new("RGBA", (w, h), (0, 0, 0, 0))
    sw, sh = img.size
    cols = [(0, b, 0, b), (b, sw - b, b, w - b), (sw - b, sw, w - b, w)]
    rows = [(0, b, 0, b), (b, sh - b, b, h - b), (sh - b, sh, h - b, h)]
    for sx0, sx1, dx0, dx1 in cols:
        for sy0, sy1, dy0, dy1 in rows:
            piece = img.crop((sx0, sy0, sx1, sy1))
            tw, th = sx1 - sx0, sy1 - sy0
            if tw <= 0 or th <= 0 or dx1 <= dx0 or dy1 <= dy0:
                continue
            for y in range(dy0, dy1, th):
                for x in range(dx0, dx1, tw):
                    tile = piece.crop((0, 0, min(tw, dx1 - x), min(th, dy1 - y)))
                    out.paste(tile, (x, y), tile)
    return out


def mockup(style, path):
    p = STYLES[style]
    s = {k: f(p) for k, f in SPRITES.items()}
    W, H = 300, 210
    canvas = Image.new("RGBA", (W, H), (30, 46, 30, 255))
    # fondo: hierba borrosa del mundo
    rnd = random.Random(9)
    cp = canvas.load()
    for y in range(H):
        for x in range(W):
            cp[x, y] = rgba(jitter((54, 78, 48) if y > 70 else (118, 160, 210), rnd, 8))
    canvas.alpha_composite(Image.new("RGBA", (W, H), (20, 14, 10, 150)))
    left, top, pw, ph = 18, 18, 264, 182
    canvas.alpha_composite(nine(s["panel"], pw, ph, 8), (left, top))
    bw = 150
    canvas.alpha_composite(nine(s["banner"], bw, 16, 8), (left + (pw - bw) // 2, top - 6))
    font = ImageFont.truetype("/usr/share/fonts/TTF/DejaVuSans-Bold.ttf", 7) if Path(
        "/usr/share/fonts/TTF/DejaVuSans-Bold.ttf").exists() else ImageFont.load_default()
    d = ImageDraw.Draw(canvas)

    def text(x, y, t, c, shadow=True, center=False):
        if center:
            x -= d.textlength(t, font=font) / 2
        if shadow:
            d.text((x + 1, y + 1), t, font=font, fill=rgba((0, 0, 0), 140))
        d.text((x, y), t, font=font, fill=rgba(c))

    text(left + pw / 2, top - 3, "Brunilda · Herrera", (250, 236, 200), center=True)
    # pestañas
    for i, (label, state) in enumerate((("Comprar", "button_disabled"), ("Vender", "button"))):
        btn = nine(s["button_highlighted" if i == 1 else state], 64, 16, 3)
        canvas.alpha_composite(btn, (left + 12 + i * 68, top + 16))
        text(left + 44 + i * 68, top + 20, label, p["btn_text"], center=True)
    canvas.alpha_composite(nine(s["divider"], pw - 28, 5, 2), (left + 14, top + 35))
    canvas.alpha_composite(s["ornament"], (left + pw // 2 - 4, top + 35))
    items = [("Espada de hierro", "2p 5c · existencias: 3", (180, 180, 190)),
             ("Hacha de batalla", "3p · existencias: 1", (150, 110, 70)),
             ("Escudo de roble", "1p 2c · existencias: 4", (130, 90, 50)),
             ("Kit de reparación", "8c · existencias: 6", (200, 160, 90))]
    for i, (name, detail, col) in enumerate(items):
        y = top + 44 + i * 22
        canvas.alpha_composite(nine(s["inset"], 18, 18, 2), (left + 12, y))
        d.rectangle((left + 15, y + 3, left + 26, y + 14), fill=rgba(col))
        d.rectangle((left + 15, y + 3, left + 26, y + 14), outline=rgba((40, 30, 20)))
        text(left + 34, y + 1, name, p["ink"], shadow=False)
        text(left + 34, y + 10, detail, p["ink_soft"], shadow=False)
        state = "button_disabled" if i == 1 else "button"
        canvas.alpha_composite(nine(s[state], 70, 16, 3), (left + pw - 84, y + 1))
        text(left + pw - 49, y + 5, "Comprar", p["btn_text"], center=True)
    yb = top + ph - 34
    text(left + 14, yb, "Nivel 7", p["ink"], shadow=False)
    canvas.alpha_composite(nine(s["bar_background"], 110, 6, 1), (left + 14, yb + 10))
    canvas.alpha_composite(nine(s["bar_progress"], 70, 6, 1), (left + 14, yb + 10))
    text(left + 14, yb + 18, "Tus fondos: 4p 3c", p["ink"], shadow=False)
    canvas.alpha_composite(nine(s["button"], 64, 16, 3), (left + pw - 78, yb + 8))
    text(left + pw - 46, yb + 12, "Hecho", p["btn_text"], center=True)
    # tooltip
    tt = nine(s["tooltip"], 92, 22, 2)
    canvas.alpha_composite(tt, (left + 120, top + 70))
    text(left + 125, top + 73, "Hacha de batalla", (250, 236, 200))
    text(left + 125, top + 82, "No tienes fondos", (230, 120, 100))
    canvas = canvas.resize((W * 3, H * 3), Image.NEAREST)
    canvas.save(path)


def main():
    mode, style, target = sys.argv[1:4]
    if mode == "sprites":
        out = Path(target)
        out.mkdir(parents=True, exist_ok=True)
        for name, make in SPRITES.items():
            if name == "tooltip":
                continue  # en 1.21.1 el tooltip se colorea con RenderTooltipEvent.Color
            make(STYLES[style]).save(out / f"{name}.png")
            scaling = SCALING.get(name)
            meta = out / f"{name}.png.mcmeta"
            if scaling:
                meta.write_text(json.dumps({"gui": {"scaling": scaling}}, indent=2) + "\n")
            elif meta.exists():
                meta.unlink()
    else:
        mockup(style, target)


if __name__ == "__main__":
    main()
