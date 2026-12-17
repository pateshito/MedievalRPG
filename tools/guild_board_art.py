"""Draws the guild notice board, three blocks wide and two high (a 48x32 picture on a 48x48 block texture, split
into 6 parts, plus a 16x16 item icon) and writes its 6 block models, item model and blockstate. Run from the project
root: python3 tools/guild_board_art.py"""
import json, os, random
from PIL import Image

ROOT = 'src/main/resources/assets/medievalrpg/'
rng = random.Random(7)
WIDTH, HEIGHT = 3, 2  # in blocks
W, H = WIDTH * 16, HEIGHT * 16  # in pixels
SIDE = max(W, H)  # the texture is square, the board uses its top W x H pixels

FRAME_DARK = (46, 29, 16); FRAME = (74, 48, 27); FRAME_LIGHT = (104, 70, 40)
CORK = [(150, 104, 62), (140, 96, 56), (158, 112, 68), (133, 90, 52)]
PAPER = [(236, 221, 182), (226, 208, 164), (214, 194, 150)]
INK = (66, 44, 30); INK_SOFT = (120, 92, 66)
RED = (150, 32, 30); RED_DARK = (104, 20, 22); GOLD = (232, 186, 74); GOLD_DARK = (170, 120, 40)
IRON = (120, 120, 126); IRON_DARK = (70, 70, 76); STEEL = (200, 204, 210)

img = Image.new('RGBA', (SIDE, SIDE), (0, 0, 0, 0))
px = img.load()

def rect(x0, y0, x1, y1, color):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            px[x, y] = color + (255,) if len(color) == 3 else color

# cork-like planks background with vertical boards
for y in range(H):
    for x in range(W):
        board = x // 8
        c = CORK[(board + (y * 7 + x * 3) // 23) % 4] if rng.random() < 0.25 else CORK[board % 2]
        if x % 8 == 0:
            c = tuple(max(0, v - 28) for v in CORK[1])
        px[x, y] = c + (255,)

# outer frame, 3 px, with a light inner bevel
for i in range(3):
    col = [FRAME_DARK, FRAME, FRAME_LIGHT][i]
    rect(i, i, W - 1 - i, i, col); rect(i, H - 1 - i, W - 1 - i, H - 1 - i, col)
    rect(i, i, i, H - 1 - i, col); rect(W - 1 - i, i, W - 1 - i, H - 1 - i, col)
# iron corner brackets
for cx, cy, sx, sy in ((0, 0, 1, 1), (W - 1, 0, -1, 1), (0, H - 1, 1, -1), (W - 1, H - 1, -1, -1)):
    for k in range(5):
        px[cx + sx * k, cy] = IRON_DARK + (255,); px[cx, cy + sy * k] = IRON_DARK + (255,)
        px[cx + sx * k, cy + sy] = IRON + (255,); px[cx + sx, cy + sy * k] = IRON + (255,)
    px[cx + sx * 2, cy + sy * 2] = STEEL + (255,)

# red banner across the top with a gold crest (shield and crossed swords)
MID = W // 2
rect(4, 3, W - 5, 11, RED); rect(4, 11, W - 5, 11, RED_DARK); rect(4, 3, W - 5, 3, (176, 52, 46))
for x in range(4, W - 4, 4):  # notched lower edge
    px[x, 11] = CORK[1] + (255,)
rect(4, 4, W - 5, 4, GOLD_DARK); rect(4, 10, W - 5, 10, GOLD_DARK)
for y in range(5, 10):  # shield in the middle
    half = 3 if y < 8 else 3 - (y - 7)
    for x in range(MID - half, MID + half):
        px[x, y] = (GOLD if x < MID else GOLD_DARK) + (255,)
rect(MID - 1, 5, MID, 8, RED_DARK); rect(MID - 2, 6, MID + 1, 6, RED_DARK)
for side in (-1, 1):  # crossed swords either side
    base = MID + side * 9
    for k in range(5):
        y = 5 + k
        px[base + side * (k - 2), y] = STEEL + (255,)
        px[base - side * (k - 2), y] = (176, 180, 188, 255)
    px[base, 9] = GOLD + (255,)

def notice(x0, y0, w, h, paper, pin, lines, icon=None):
    # shadow
    rect(x0 + 1, y0 + 1, x0 + w, y0 + h, (96, 64, 38))
    rect(x0, y0, x0 + w - 1, y0 + h - 1, paper)
    # slightly darker bottom/right edge and a curled corner
    rect(x0, y0 + h - 1, x0 + w - 1, y0 + h - 1, tuple(max(0, c - 22) for c in paper))
    rect(x0 + w - 1, y0, x0 + w - 1, y0 + h - 1, tuple(max(0, c - 22) for c in paper))
    px[x0 + w - 1, y0 + h - 1] = (96, 64, 38, 255)
    ty = y0 + 3
    if icon:
        icon(x0 + w // 2, y0 + 3)
        ty = y0 + 9
    for i in range(lines):
        if ty + 1 >= y0 + h - 1:
            break
        length = w - 4 - rng.randint(0, max(1, w // 3)) if i else w - 4
        rect(x0 + 2, ty, x0 + 1 + max(2, length), ty, INK if i == 0 else INK_SOFT)
        ty += 2
    # pin or wax seal at the top
    if pin == 'seal':
        rect(x0 + w // 2 - 1, y0 + h - 4, x0 + w // 2 + 1, y0 + h - 2, RED)
        px[x0 + w // 2, y0 + h - 3] = (190, 60, 50, 255)
    px[x0 + w // 2, y0] = (pin if pin != 'seal' else IRON_DARK) + (255,)
    px[x0 + w // 2, y0 + 1] = tuple(max(0, c - 40) for c in (pin if pin != 'seal' else IRON_DARK)) + (255,)

def skull(cx, y):
    for dx in range(-2, 3):
        for dy in range(0, 3):
            px[cx + dx, y + dy] = (220, 220, 210, 255)
    px[cx - 1, y + 1] = INK + (255,); px[cx + 1, y + 1] = INK + (255,)
    px[cx - 1, y + 3] = (220, 220, 210, 255); px[cx + 1, y + 3] = (220, 220, 210, 255)

def treasure_map(cx, y):
    for dx in range(-3, 4):
        px[cx + dx, y + 1 + (dx % 2)] = (150, 120, 80, 255)
    px[cx + 2, y] = RED + (255,); px[cx + 3, y + 1] = RED + (255,); px[cx + 2, y + 2] = RED + (255,); px[cx + 3, y - 1 + 0] = RED + (255,)
    px[cx + 1, y + 1] = RED + (255,)

def coin(cx, y):
    for dx in range(-2, 3):
        for dy in range(0, 4):
            if abs(dx) + abs(dy - 1.5) <= 3:
                px[cx + dx, y + dy] = GOLD + (255,)
    px[cx, y + 1] = GOLD_DARK + (255,); px[cx, y + 2] = GOLD_DARK + (255,)

def sword(cx, y):
    for dy in range(0, 5):
        px[cx, y + dy] = STEEL + (255,)
    px[cx - 1, y + 4] = GOLD_DARK + (255,); px[cx + 1, y + 4] = GOLD_DARK + (255,); px[cx, y + 5] = FRAME + (255,)

notice(5, 14, 10, 14, PAPER[0], RED, 4, skull)
notice(17, 13, 8, 12, PAPER[1], (60, 90, 160), 3, treasure_map)
notice(27, 14, 9, 15, PAPER[0], 'seal', 4, sword)
notice(38, 13, 6, 14, PAPER[2], GOLD_DARK, 4, coin)

os.makedirs(ROOT + 'textures/block', exist_ok=True)
img.save(ROOT + 'textures/block/guild_board.png')

# item icon: the board in miniature
icon = Image.new('RGBA', (16, 16), (0, 0, 0, 0))
ip = icon.load()
small = img.crop((0, 0, W, H)).resize((14, 10), Image.BOX)
for y in range(10):
    for x in range(14):
        ip[1 + x, 1 + y] = small.getpixel((x, y))
for x in range(1, 15):
    ip[x, 1] = FRAME_DARK + (255,); ip[x, 10] = FRAME_DARK + (255,)
for y in range(1, 11):
    ip[1, y] = FRAME_DARK + (255,); ip[14, y] = FRAME_DARK + (255,)
for y in range(11, 16):  # two legs
    ip[3, y] = FRAME + (255,); ip[12, y] = FRAME + (255,)
icon.save(ROOT + 'textures/item/guild_board.png')

# models: one per part, the front face shows its 16x16 piece of the texture
os.makedirs(ROOT + 'models/block', exist_ok=True)
for old in os.listdir(ROOT + 'models/block'):
    if old.startswith('guild_board'):
        os.remove(ROOT + 'models/block/' + old)
for column in range(WIDTH):
    for row in range(HEIGHT):
        u0, v0 = column * 256 / SIDE, (HEIGHT - 1 - row) * 256 / SIDE
        u, v, u1, v1 = (round(n, 4) for n in (u0, v0, u0 + 256 / SIDE, v0 + 256 / SIDE))
        wood = {"texture": "#wood"}
        elements = [{
            "from": [0, 0, 6], "to": [16, 16, 10],
            "faces": {
                "north": {"uv": [u, v, u1, v1], "texture": "#board"},
                "south": {"uv": [0, 0, 16, 16], "texture": "#back"},
                "east": {"uv": [6, 0, 10, 16], **wood}, "west": {"uv": [6, 0, 10, 16], **wood},
                "up": {"uv": [0, 6, 16, 10], **wood}, "down": {"uv": [0, 6, 16, 10], **wood},
            }}]
        if row == HEIGHT - 1:
            elements.append({
                "from": [0, 14, 3], "to": [16, 16, 13],
                "faces": {f: {"uv": uv, **wood} for f, uv in {
                    "north": [0, 0, 16, 2], "south": [0, 0, 16, 2], "east": [3, 0, 13, 2], "west": [3, 0, 13, 2],
                    "up": [0, 3, 16, 13], "down": [0, 3, 16, 13]}.items()}})
        model = {"parent": "minecraft:block/block",
                 "textures": {"particle": "minecraft:block/dark_oak_planks", "board": "medievalrpg:block/guild_board",
                              "wood": "minecraft:block/dark_oak_planks", "back": "minecraft:block/spruce_planks"},
                 "elements": elements}
        with open(ROOT + f'models/block/guild_board_{column}_{row}.json', 'w') as f:
            json.dump(model, f, indent=1); f.write('\n')

with open(ROOT + 'models/item/guild_board.json', 'w') as f:
    json.dump({"parent": "minecraft:item/generated", "textures": {"layer0": "medievalrpg:item/guild_board"}}, f, indent=2)
    f.write('\n')

rotation = {"north": 0, "east": 90, "south": 180, "west": 270}
variants = {}
for facing, y in rotation.items():
    for column in range(WIDTH):
        for row in range(HEIGHT):
            variant = {"model": f"medievalrpg:block/guild_board_{column}_{row}"}
            if y:
                variant["y"] = y
            variants[f"column={column},facing={facing},row={row}"] = variant
with open(ROOT + 'blockstates/guild_board.json', 'w') as f:
    json.dump({"variants": variants}, f, indent=1); f.write('\n')
print('ok')
