"""The icons of the power of each race and beast species (the G key): textures/gui/power/<race>.png, one of 16 x 16 for each.

They are made like those of the skills, with the pieces of skill_icons.py (grids of letters, lines with volume, layers that
are cut out from the one behind), but on a tile of their own: the colour tells the race, the corners are cut and there is an
ivory stud in the middle of each side, so that they are not taken for an active, a passive or an ultimate.

Run from the project root: python3 tools/power_icons.py
It also writes a sheet with all of them, larger and with their names, in build/previews/power_icons.png.
"""
import math, os
from PIL import Image, ImageDraw, ImageFont

import brush, skill_icons
from skill_icons import arc, ball, beam, blob, comet, cracks, disk, grid, group, half, marks, path, rays, spark, speed, star

OUT = skill_icons.ASSETS + '/textures/gui/power'
SHEET = 'build/previews/power_icons.png'
RACES = {'human': (204, 152, 48), 'elf': (112, 178, 84), 'dark_elf': (124, 66, 176), 'dwarf': (178, 112, 62), 'orc': (112, 140, 50), 'goblin': (166, 186, 44),
         'giant': (112, 150, 196), 'gnome': (54, 168, 176), 'undead': (108, 164, 132), 'ratman': (158, 140, 66), 'lizardman': (40, 152, 136), 'demon': (196, 40, 36),
         'troll': (116, 124, 134), 'fox': (168, 112, 160), 'wolf': (88, 112, 172), 'cat': (232, 112, 156), 'tiger': (64, 136, 84), 'lion': (204, 84, 50),
         'panther': (134, 108, 206), 'bear': (156, 98, 60), 'boar': (170, 74, 52), 'rabbit': (126, 192, 98), 'raccoon': (84, 132, 128), 'frog': (58, 138, 190)}
STUD = brush.ramp((232, 220, 188))


def tile(color, kind):
    """The background and the frame of a power."""
    out, tones = Image.new('RGBA', (16, 16)), brush.ramp(color)
    mix = lambda a, b, t: tuple(int(p + (q - p) * t) for p, q in zip(a, b))
    for x in range(16):
        for y in range(16):
            corner, edge = min(x, 15 - x) + min(y, 15 - y), min(x, 15 - x, y, 15 - y)
            lit = x + y < 15
            if corner < 2:
                continue
            if edge == 0 and (x in (7, 8) or y in (7, 8)):
                c = STUD[4 if lit else 2]
            elif edge == 0 or corner == 2:
                c = tones[4 if x + y < 11 else 3 if lit else 2]
            else:
                far = math.hypot(x - 7.5, y - 7.5) / 9
                c = mix(tones[1], tones[0], min(1, 0.1 + far * 0.9))
            out.putpixel((x, y), tuple(c) + (255,))
    return out


def double_axe(a, b, at, reach, blade='i', shaft='w'):
    """An axe with two heads from {a} (the end of the shaft) to {b}, with the heads at the distance {at} from {a}."""
    size = math.hypot(b[0] - a[0], b[1] - a[1])
    ux, uy = (b[0] - a[0]) / size, (b[1] - a[1]) / size

    def paint(art):
        cells, edge = set(), set()
        for x in range(16):
            for y in range(16):
                along, off = (x - a[0]) * ux + (y - a[1]) * uy - at, abs((x - a[0]) * -uy + (y - a[1]) * ux)
                if off <= reach - along * along * 0.09 and abs(along) <= 0.9 + off * 0.62:
                    cells.add((x, y))
                    if off > reach - along * along * 0.09 - 1:
                        edge.add((x, y))
        art.relief(cells, blade, 2, 0.6)
        art.set(edge, blade, 4)
        beam(a, b, 0.8, shaft)(art)
    return paint


ELF = """
    ...hhh
    ..hhHh
    ..hHhh
    .hhhmm
    mhhmmm
    mmmyxm
    .mhmmm
    ..h.mm
    ..kkmm
    .kKkkm
    kkkkkk
    kkkkkk"""

ALL = {
    'human': [group(grid('''
        .aaa.......
        aAAAaa...a.
        aAaaaaaaaaa
        aaagagagaaa
        aaagggggaa.
        aaagggggaaa
        aaaaaaaaaaa
        a,,aaaaaaa.
        ...,aaa.aaa''', dx=2, dy=0), beam((3, 2), (3, 14), 0.5, 'b', level=4), blob({(2, 14), (4, 14)}, 'u', 4), blob({(3, 1), (2, 2), (4, 2)}, 'y', 4))],
    'elf': [grid('''
        ......Y......
        .....YYY.....
        ....YYYYy....
        YYY...P...YYY
        YYy...P...YYy
        Y.P...P...P.y
        ...P..P..P...
        ...P..P..P...
        ....P.P.P....
        ....P.P.P....
        .....PPP.....
        ......P......
        .............
        ....p.p.p....''')],
    'dark_elf': [half(ELF, dx=-3, dy=-1, swap='kvmvhv'), half(ELF, dx=2, dy=1)],
    'dwarf': [grid('''
        ....tt.tttt...
        ..ttTt.tTttt..
        .tTTttt.tttttt
        .tTttt.tttTttt
        ttTttt.ttttttt
        tttttt..tttttt''', dy=5), beam((14, 1), (6, 7.6), 0.8, 'w'), arc(12, 1.5, 8.2, 88, 182, 1.05, 'i')],
    'orc': [arc(7.5, 7.5, 6.7, 190, 300, 0.9, 'r', thin=True), arc(7.5, 7.5, 6.7, 10, 120, 0.9, 'r', thin=True), double_axe((2.5, 13), (12, 3), 9.3, 5.2)],
    'goblin': [path([(6.5, 5), (6.5, 2), (9, 1.5), (12, 2.5)], 0.6, 'q'), grid('''
        ....uuuu....
        ..wwwwwwww..
        .iIIiiiiiii.
        .wWw,ww,www.
        wWWw,www,www
        wWww,www,www
        wWww,www,www
        wwww,www,www
        .www,ww,www.
        .iIiiiiiiii.
        ..wwwwwwww..
        ....uuuu....''', dy=2), star(12, 3, 2.9, 1.2, 8, 'f'), spark(12, 3, 'y')],
    'giant': [grid('''
        s..fff..s
        s.fffff.s
        a.sxsxs.a
        aa.sss.aa
        .aaaaaaa.
        ..aaaaa..
        ..aaaaa..''', dx=-1, dy=-3), grid('''
        .sSSSSs.......
        sSSssssssss...
        ,,,,,,,sssss..
        sSSSsssssssss.
        ssssssssssssss
        ,,,,,,,sssssss
        sSSSssssssssss
        .sssssssssssss''', dy=3)],
    'gnome': [blob({(x, y) for x in range(10, 15) for y in range(16) if abs(y - 7.5) <= (x - 8) * 0.8}, 'e', 2), marks('.u. .s. rrr .r. b.b', 12, 5), grid('''
        ..zZz....
        .gzzzg...
        GGGGGGGi.
        gggggggiE
        gggggggiE
        GgggggGi.
        .www,k...
        .wWw.k...
        .wwwk....
        .www.....''', dx=-2, dy=1)],
    'undead': [disk(7.5, 6.5, 6.6, 'n', 3), grid('''
        ....b..b......
        .b..b..b......
        .b..B..B..b...
        .B..b..b..b...
        .b..b..b..B..b
        .bb.bb.b.bb..b
        ..b.Bb.Bbb.bb.
        ..bbbbbbbbbb..
        ...bBBbbbbb...
        ....bbbbbb....
        .....bxxb.....
        .....bxxb.....
        .....bxxb.....'''), grid('''
        ....uuUuu.....
        uuuUUuuuuuuuuu''', dy=6)],
    'ratman': [path([(3, 10), (1.5, 7), (2.5, 4), (6, 3.5), (8, 1.5)], 0.6, 'j'), grid('''
        .........jj...
        ....ttttjJjt..
        ..ttTTTtjjttt.
        .tTTttttttt*rt
        .tTttttttttttt
        ttttttttttttt.
        tttttttttt....
        .jj.....jj....''', dy=3)],
    'lizardman': [grid('''
        .....hhhh.....
        ...hhaaaahh...
        ..haaaaaaaah..
        .haaeeaaahhah.
        .haeeaah...hh.
        haaeeah.....h.
        haeeaa........
        haeeaa........
        haaeeaa.....hh
        aaaaeeaa..hhaa
        aaaaaeeeaaaaaa
        eeaaaaaeeeeaaa
        aaeeeaaaaaaaee
        aaaaaaeeeeaaaa''')],
    'demon': [comet((15, 0), (6.5, 9), 5, 'f', 'y'), grid('''
        q........q
        qq......qq
        .qqrrrrqq.
        ..rRRrrr..
        .rRrrrrrr.
        .rxxrrxxr.
        .rrywwyrr.
        .rrrrrrrr.
        ..rqxxqr..
        ...rrrr...'''.replace('w', 'r'), dx=-2, dy=2)],
    'troll': [group(grid('''
        ....dddttt....
        ...dDDdtTttt..
        ..dDDdddttttt.
        d.dDddddtttt.t
        dddxxddttxxttt
        ddd*xddttx*ttt
        .dddddDtttttt.
        ..ddddDDtttt..
        ..dqdddtttqt..
        ..dqxxxxxxqt..
        ..ddddtttttt..
        ...ddddtttt...
        ....dddttt....'''), blob({(9, 2), (10, 3), (10, 4), (11, 5), (12, 8), (11, 9), (12, 10), (9, 12), (10, 13)}, 't', 1))],
    'fox': [half('''
        f.....
        ff....
        fxf...
        fxxfff
        fFffff
        fFffff
        fxxfff
        qqxfff
        qqqqff
        .qqqqf
        ..qqqq
        ....qx''', dx=-1, dy=-1), ball(12.6, 12.4, 2.2, 'h', False), ball(9.6, 13.6, 1.4, 'h', False), ball(13.6, 9, 1.2, 'h', False)],
    'wolf': [disk(5, 5, 4.6, 'q', 4), grid('''
        ...........i..
        ..........iii.
        .........iIi.i
        ........iIiii.
        ..ii...iIiiii.
        ..iiiiiIixii..
        ...iiIIiiii...
        ...iIIiiii....
        ..iIIiiiii....
        ..iIiiiiiii...
        .iIiiiiiiii...
        .iiiiiiiiiii..''', dx=1, dy=1)],
    'cat': [half('''
        o.....
        oo....
        ojo...
        ojoooo
        oooooo
        oOoooo
        oxxooo
        opxooo
        oooqqj
        .oqqqx
        ..qqqq''', dx=-1, dy=-1), grid('''
        .rr.rr.
        rRrrrrr
        rrrrrrr
        .rrrrr.
        ..rrr..
        ...r...''', dx=4, dy=4)],
    'tiger': [beam((3, 6), (0, 15), 0.9, 'h', 0.7), beam((8, 6), (4.5, 15), 0.9, 'h', 0.7), beam((12.5, 6), (9.5, 15), 0.9, 'h', 0.7), grid('''
        ...fFFfffff
        ..xxxfFffff
        ..fFFfffxxx
        .fFFfffffff
        .xxxffffxxx
        ffffffffff.
        fFf,fFf,fFf
        fff,fff,fff''', dx=1, dy=-3)],
    'lion': [arc(7.5, 8, 7.2, -32, 32, 0.6, 'y'), arc(7.5, 8, 7.2, 148, 212, 0.6, 'y'), group(star(7.5, 7, 7, 5.2, 12, 'w'), disk(7.5, 7.5, 5.4, 'w', 2)), half('''
        gg...
        gGggg
        .gGgg
        gxxgg
        ggyxg
        ggggk
        gqqqk
        qhrrr
        qrrxx
        qrrxx
        qhrhr
        .qqqq''', dy=1)],
    'panther': [speed((0, 6, 6), (0, 9, 6), (0, 12, 6), name='v'), disk(9, 7, 5.8, 'v', 3), grid('''
        k.............
        kk.......k.k..
        .k.......kkkk.
        .kkkkkkkkkkykk
        ..kKKKkkkkkkkk
        ..kKkkkkkkkk..
        .kkkk..kkkkkk.
        kkk......kk.kk
        kk.......k...k
        k.............''')],
    'bear': [rays(7.5, 12, 6, 9, 14, 'y', 0.5), cracks(), grid('''
        ...wwwwwww....
        ...wWWwwww....
        ..wwWWwwwww...
        ..wWWwwwwwww..
        .wWWwwwwwwwww.
        wWWwwwwwwwwwww
        wWWw,wWWw,wWWw
        wWww,wWww,wWww
        wwww,wwww,wwww
        .hh...hh...hh.
        .hh...hh...hh.
        .h....h....h..''', dy=-1)],
    'boar': [half('''
        uu..kkk
        uuu.kkk
        .uuuukk
        ..uUuuk
        .uUuuuu
        .urruuu
        .uuuruu
        h.uuuuu
        h.uusss
        hhusSss
        .hhsxxs
        ..hsxxs
        ...ssss''')],
    'rabbit': [cracks(13, 'n'), grid('''
        .....qq.......
        ....qQjq.qq...
        .....qjjqjq...
        .......qqqqq..
        ........qQxqq.
        ..qqqqqqqqqqj.
        .qQQQqqqqqqq..
        hqQqqqqqqqq...
        hqqqqqqqqqqq..
        .qqqq....q.qq.
        qqq...........
        qq............''')],
    'raccoon': [half('''
        tt....
        tkt...
        tkkttt
        tTttTk
        TTTttk
        hhhhtk
        kkkkhk
        k*xkkt
        kkkkhh
        hkkhhh
        .hhhhx
        ..hhhh''', dx=-1, dy=-1), ball(12, 12, 2.7, 'g')],
    'frog': [grid('''
        ...nn.......
        ..nh*n......
        ..nhxnnn....
        .nnnnnnnnn..
        .nNNnnnnnnn.
        nNNnnnxxxxx.
        nNnnnppppp..
        nnNnnnppp...
        nnnnnnnnn...
        .nnn..nnnn..''', dx=-1, dy=2), path([(9, 9), (12, 8.5), (13.2, 6), (12.6, 3.5)], 0.8, 'j'), blob({(12, 2), (13, 2), (12, 3), (13, 3)}, 'j', 4)],
}


def sheet(made):
    wide, tall, columns = 124, 118, 8
    page = Image.new('RGB', (columns * wide + 8, -(-len(made) // columns) * tall + 8), (222, 202, 160))
    draw, font = ImageDraw.Draw(page), ImageFont.truetype(skill_icons.FONT, 11)  # Any font will do.
    for i, (name, image) in enumerate(made.items()):
        x, y = 8 + i % columns * wide, 6 + i // columns * tall
        big = image.resize((96, 96), Image.NEAREST)
        page.paste(big, (x, y), big)
        page.paste(image, (x + 98, y), image)
        draw.text((x, y + 97), name, (50, 34, 24), font)
    return page


def main():
    assert list(ALL) == list(RACES), 'races without a picture or pictures of no race'
    skill_icons.tile = tile  # compose() takes the background from there.
    made = {name: skill_icons.compose(RACES[name], 'power', layers) for name, layers in ALL.items()}
    os.makedirs(OUT, exist_ok=True)
    for name, image in made.items():
        image.save('%s/%s.png' % (OUT, name))
    os.makedirs(os.path.dirname(SHEET), exist_ok=True)
    sheet(made).save(SHEET)
    print(len(made), 'icons')


if __name__ == '__main__':
    main()
