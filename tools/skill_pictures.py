"""The picture of each skill, as layers from the back to the front. The pieces they are made of are in skill_icons.py."""
import math

from skill_icons import arc, arrow, ball, beam, blob, bone, comet, cracks, disk, grid, group, half, marks, net, path, plus, rays, spark, speed, star, sword, white, zigzag

HEART = '.rrrr. rRRrrr rRrrrr rrrrrr rrrrrr .rrrrr ..rrrr ...rrr ....rr .....r'
SHIELD = 'iiiiii iccccc icCccc iccccc iccccc iccccc iccccc .icccc .icccc ..iccc ...icc ....ii'
SKULL = '.bbbb bbBbb bbbbb bxxbb bxxbb bbbbx .bbbb ..bbb ..bxb ..bxb'
BOOT = '..lllll.... ..lLlll.... ..lllll.... ..lllll.... ..lLlll.... ..lllll.... ..llllll... .lllllllll. .lLllllllll .llllllllll .xxx.xxxxxx'
EYE = '...qqqqqq... .qqqqqqqqqq. qqqqaaaaqqqq qqqaaxxaaqqq qqqaaxxaaqqq qqqqaaaaqqqq .qqqqqqqqqq. ...qqqqqq...'
FLAME = '......f..... .....ff..... .....fff.f.. ..f..ffffff. .ff.fffffff. .ffffyffffff ffffyyyfffff ffffyyyyffff ffyyyhyyyfff .fyyhhhyyff. ..fyyhhyyf.. ...ffyyff...'
HAND = '.....ss..... ..ss.sS.ss.. ..sS.sS.sS.. ..sS.sS.sS.. ..sS.sS.sSss ..sSssSssSsS s.ssssssssss ssssssssssss .sSssssssss. ..ssssssss.. ...sssssss.. ...ssssss...'
FIST = '..ss.ss.ss.. .sSssSssSss. .sSssSssSsss .ssxssxssxss .ssxssxssxss sSssssssssss sSSSSSsssss. xxxxxxssssss .sssssssssss ..sssssssss. ...sssssss.. ...sssssss..'
CLOUD = '....hhhh.... ..hhHHhhhh.. .hhHHhhhhhh. hhhhhhhhhhhh hhhhhhhhhhhh .hhhhhhhhhh.'
TOWER = 'tt.tt. tttttt tTtttt .ttttt .tTttt .ttttx .tTttx .ttttt .ttttt .tTtxx .tttxx ttttxx'
DROP = '.....r..... .....r..... ....rrr.... ....rRr.... ...rrRrr... ..rrRrrrr.. ..rRRrrrr.. .rrRrrrrrr. .rrrrrrrrr. .rrrrrrrrr. ..rrrrrrr.. ...rrrrr...'
HORN = '.........bb. ........bbbg .......bBbbg ......bBbbbg .....bBbbbbg gg..bBbbbbb. ggbbBbbbbb.. .gbBbbbgb... ..bbbbg..... ...bb.......'
AXE = '....iii..... ..iiiiiww... .iIiiiiwwii. iIiiiiiwwiii .iiiiiiwwiii ...iiiiwwii. .....iiww... .......ww... .......ww... .......ww... .......ww... .......ll...'
SPROUT = '.nnn....nnn. nnNnn..nnNnn nNnnnnnnnnNn .nnnnnnnnnn. ...nnnnnn... .....nn..... .....nn..... .....nn.....'
VIAL = '...llll... ...hhhh... ....hh.... ....hh.... ...hhhh... ..haaaah.. .haaAaaah. .haAaaaah. .haaaaaah. .hhaaaahh. ..hhhhhh..'
BREAST = 'ii.... iiii.. iIiiii iiiiii iiiiii .iiiii .iiiii .iiiii .iiiii ..iiii ..iiii'
SNOW = '.....hh..... .h...hh...h. .hh..hh..hh. ..hh.hh.hh.. ...hhhhhh... hhhhhhhhhhhh hhhhhhhhhhhh ...hhhhhh... ..hh.hh.hh.. .hh..hh..hh. .h...hh...h. .....hh.....'
STAR = '.....y ....yy ....yY ...yyY yyyyyY .yyyYY ..yyyY ..yyyy .yyyyy .yyy.. yy....'
LANTERN = '...kk .kk.. kkkkk .kkkk .kyyy .kyYh .kyhh .kyYh .kyyy .kkkk kkkkk'
SUN = [rays(7.5, 7.5, 4.5, 7, 12, 'g', 0.5, 4, 1.2), ball(7.5, 7.5, 3.6, 'y')]
FOOT = '.kk. kkkk kkkk kkkk .kk. .... .kk. .kk.'
MASK = '.hhhhh hhHhhh hhhhhh hxxxhh hhxxhh hhhhhh hhhhhh .hhhhx .hhhxx ..hhhh ...hhh'

ARM = '..iii....... .iiIii...... .iIiii...... .iiiii...... ..iii....... .iiii..iii.. .iIi..iiiii. .iIiiiiIiiii .iiiIIIiiiii .iiiiiiiiiii ..iiiiiiiiii ....iiiiiii.'
TORSO = '...sss ...sss ....ss .sssss ssssss ssssss s.ssss s.ssss s.ssss ..ssss ..ssss'
RUNNER = '......vv.. .....vVvv. ..vvvvv... .vv.vVvvvv ....vVv..v ...vvvv... .vvv..vv.. vv....vv.. ......vv.. .......vv.'
HOURGLASS = '.gggg .hhhh .hyyy ..hyy ...hy ...hh ..hhh .hhyy .hyyy .gggg'
WAVE = '.....ff..... ...ffffff... ..ffyyyfff.. .ffyyfffyff. .ffyyf...ff. .ffyyff...f. fffhyyff.... ffyhhyyfffff fyyhhhyyyyff fyyyhhhhyyyf ffffffffffff'
FIGURE = '..mm.. .mMmm. .mMmm. ..mm.. ...... .mmmm. mMmmmm mMmmmm m.mm.m ..mm.. .mm.mm .mm.mm'

OPEN_BOOK = '.vvvvv vqqqqq vqxxq, vqqqq, vqxxq, vqqqq, vvqqq, ..vvvv'

WINGS = 'h...... hhh.... hHhhh.. hhHhhh. .hhHhhh hhhHhhh .hhhhhh ..hhhhh .hhhhh. ..hhh.. ...h...'

warrior = {
    'power_strike': [star(11, 4, 5.4, 1.8, 8, 'y'), sword((2, 13.5), (11.5, 4), 1.25)],
    'whirlwind': [arc(7.5, 7.5, 6.2, 190, 330, 0.9, 'h', thin=True), arc(7.5, 7.5, 6.2, 10, 150, 0.9, 'h', thin=True), beam((4, 11.5), (10.5, 5), 0.6, 'w'), grid('.iii.. iIiii. iIiiii iiiiii ..iiii ...ii.', dx=1, dy=-2)],
    'battle_hardened': [half(HEART), beam((2, 9.5), (13, 5.5), 1.1, 'b'), blob({(6, 8), (9, 7)}, 'r', 2)],
    'earthshaker': [cracks(), rays(7.5, 11, 3.5, 6.5, 8, 'y', 0.5), grid(FIST.replace('...sssssss.. ...sssssss..', ''), dy=-1, down=True)],
    'berserker_blood': [grid(DROP), white((5, 8), (5, 9))],
    'iron_skin': [grid(ARM)],
    'rending_blow': [beam((4.5, 1.5), (1.5, 9.5), 0.9, 'r', 0.5, 0.5), beam((9.5, 1.5), (5, 13.5), 1.1, 'r', 0.5, 0.5), beam((14, 4), (10, 13.5), 0.9, 'r', 0.5, 0.5), white((8, 6), (7, 8), (3, 5), (12, 8))],
    'warlords_vigor': [beam((9, 9), (13, 13), 0.8, 'b'), blob({(13, 12), (12, 13), (14, 13), (13, 14)}, 'b', 4), grid('..oooooo... .ooOOoooo.. oOOoooooooo oOooooooooo ooooooooooo ooooooooooo ooooooooooo .ooooooooo. ..ooooooo.. ...ooooo...', dx=-1, dy=-1), blob({(4, 9), (6, 10), (9, 7), (7, 5)}, 'o', 1)],
    'war_stomp': [cracks(), arc(7.5, 13, 7, 190, 235, 0.6, 'y'), arc(7.5, 13, 7, 305, 350, 0.6, 'y'), grid(BOOT, dy=-1)],
    'unbreakable': [grid('...kkkkk.... ..kiiiiik... .kii...iik.. .kii...iik.. .kii...iik.. ..kiiiiik... ...kkkkk....', dx=-2, dy=-3, swap='ki'), grid('..iiiii.. .iIiiiii. .iI...ii. .iI...ii. .iI...ii. .iiiiiii. ..iiiii..', dx=2, dy=3)],
    'cleaving_rage': [arc(6, 9, 7.2, 235, 385, 1.2, 'r', thin=True), arc(6, 9, 5.4, 250, 370, 0.5, 'y'), grid('...iii.... ..iIiiww.. .iIiiwwi.. .iiiwwii.. ..iwwii... ..ww.i.... .ww....... ww........', dx=-1, dy=1)],
    'iron_hide': [grid('.iiii..iiii. iIIiiiiIIiii iIiiiiiIiiii iiiiiiiiiiii xiixixxiixix .xxiiiixxx.. ..iIIiii.... ..iIiiii.... iixiiiixiiii iIixiixiIiii iiiixxiiiiii .iiii..iiii.')],
    'executioner': [grid(AXE, dx=-1), blob({(2, 8), (3, 9), (3, 10), (6, 9), (6, 10), (6, 11), (2, 6), (3, 7), (5, 8)}, 'r', 3)],
    'scarred_veteran': [half('.sssss sSssss sSssss ssssss sxxsss ssaxss ssssss sssssS ssssss .ssxxx .sssss ..ssss'), path([(12, 1.5), (10, 5), (11, 9)], 0.5, 'r', 2)],
    'berserk': [half('x..... rx.... rrxrrr rrrrrr rRrrrr xxxrrr r**xrr rr*rrr rrrrrx rx*x*x rrx*x* .rrrrr'), ],
    'relentless': [sword((13, 13), (2.5, 2.5), 0.9), sword((2, 13), (12.5, 2.5), 0.9)],
    'ground_slam': [cracks(), rays(7.5, 12, 4, 7, 10, 'f', 0.5, 4, 1), half('.tttt tTTtt ttttt ttttt ttttt .tttt', dy=2), beam((7.5, 5.5), (7.5, 1.5), 0.8, 'w')],
    'titans_grip': [beam((7.5, 14), (7.5, 1.5), 1, 'l'), ball(7.5, 2, 1.3, 'g', False), grid('.ssssssss.. sSSSSSSssss xxxxxxxssss sSSSSSSssss xxxxxxxssss sSSSSSSssss .xxxxxxsss. ..sssssss..', dy=1)],
    'war_cry': [grid(HORN, dx=-2, dy=1), arc(10, 5, 3.4, 270, 370, 0.6, 'y'), arc(10, 5, 5.4, 275, 365, 0.6, 'y')],
    'colossus': [half('..tttt .ttttt .tTttt .tyyxt .ttttt ..txxx ..tttt ttttt. tttttt tTtttt tttttt tt.ttt'), blob({(6, 9), (9, 11), (4, 10)}, 't', 1)],
    'titans_wrath': [grid(FLAME, dx=0, dy=-1), beam((7.5, 14), (7.5, 1), 0.8, 'k'), half('i.... iii.. iIiii iIiii iIiii iIiii iii.. i....', dy=-2)],
}

knight = {
    'iron_guard': [half(SHIELD), beam((7, 3), (7, 12), 1, 'i'), beam((3, 6), (12, 6), 0.9, 'i')],
    'shield_bash': [star(10.5, 7.5, 5.4, 2.4, 9, 'y'), speed((0, 3, 3), (0, 7, 2), (0, 11, 3)), half('iiii iCcc iCcc iccc iccc iccc .icc .icc ..ii', dx=-1), blob({(7, 5), (7, 6), (7, 7), (7, 8), (6, 6), (6, 7), (5, 6), (8, 6)}, 'i', 4)],
    'rallying_cry': [beam((3.5, 14), (3.5, 1.5), 0.6, 'w'), grid('ccccc.cccc cCccccccc. cCcyycccc. ccyyyyccc. cccyycccc. ccccccccc. ccccc.cccc', dx=2, dy=-2), blob({(3, 1), (4, 1)}, 'g', 4)],
    'guardian_charge': [speed((1, 3, 5), (0, 6, 5), (1, 9, 5), (0, 12, 6)), half('iiii iccc iCcc iccc iccc iccc .icc .icc ..ii', dx=3), blob({(10, 4), (10, 5), (10, 6), (10, 7), (10, 8), (10, 9), (9, 6), (11, 6)}, 'g')],
    'fortitude': [half(TOWER)],
    'unyielding': [half(BREAST), beam((7, 4), (7, 12), 0.5, 'i', level=2), blob({(5, 7), (10, 7)}, 'g')],
    'lance_charge': [speed((8, 11, 6), (10, 14, 4), (1, 2, 5), (0, 5, 4)), beam((0.6, 14.4), (4, 11), 0.8, 'w'), beam((4.6, 10.4), (14.6, 0.4), 2.7, 'i', tip=1), beam((6.2, 6.4), (8.8, 9), 0.5, 'r'), beam((9.2, 4.4), (10.8, 6), 0.5, 'r'), beam((2.4, 9), (6.2, 12.8), 0.9, 'g')],
    'plate_mastery': [grid('...ii.ii.ii. ..iIiiIiiIi. ..iIiiIiiIi. ..xxixxixxi. iiiIiiIiiIi. iIiiiiiiiii. .iiIiiiiiii. ..iiiiiiiii. ..ggggggggg. ..iIiiiiii.. ..iIiiiiiii. .iiiiiiiiii.')],
    'valiant_strike': [star(7.5, 4, 6.5, 2.5, 10, 'y', 0.5), sword((7.5, 14), (7.5, 0.8), 1.4, 'i', 'g', wide=3.4)],
    'steadfast': [half('...... ....ii ...ii. ...ii. ....ii ..iiii .....i i....i ii...i iii..i .iiiii ...iii'), blob({(7, 2), (8, 2)}, 'i', 4)],
    'shield_wall': [half('iiii iccc iccc iccc iccc .icc ..ii', dx=-4, dy=-1), half('iiii iccc iccc iccc iccc .icc ..ii', dx=4, dy=-1), half('iiii iCcc iccc iccc iccc iccc .icc .icc ..ii', dy=1), beam((7, 5), (7, 11), 1, 'g'), ],
    'heavy_plate': [half('...rr ..iii .iiii iiIii iiIii xxxxi xxxxi iiiii iixix iixix .iiii ..iii'), beam((7.5, 3.5), (7.5, 10), 0.6, 'g')],
    'heroic_leap': [grid(BOOT, dx=2, dy=-1, swap='li'), grid('...yyyy. .yyYyyyy yyYyyyy. .yyyyy.. ..yyy...', dx=-2, dy=-2), arc(7, 7, 7.2, 60, 120, 0.6, 'h')],
    'bulwark': [grid('tttxtttttxtt tTtxtTtttxtT tttxtttttxtt xxxxxxxxxxxx tttttxtttttt tTtttxtTtttt tttttxtttttt xxxxxxxxxxxx ttxtttttxttt tTxtTtttxtTt ttxtttttxttt')],
    'crushing_blow': [rays(4.5, 11, 2, 4.2, 10, 'y', 0, 4, 1), beam((13.5, 1.8), (7, 8), 0.8, 'w'), ball(5.5, 9.5, 2.9, 'i', False), blob({(2, 9), (3, 12), (6, 13), (8, 11), (4, 6), (8, 7), (5, 5)}, 'i', 4), white((4, 8))],
    'rooted_stance': [grid('.iiii.iiii. .iIii.iIii. .iiii.iiii. .iiii.iiii. .iIii.iIii. .iiii.iiii. iiiii.iiiii iIiii.iiiii', dy=-2), cracks(12, 'w'), blob({(3, 14), (5, 13), (6, 14), (10, 13), (12, 14)}, 'w', 4)],
    'challenge': [grid('..rrrrrrrr.. .rRRrrrrrrr. rRrrrrrrrrrr rrrrrrrrrrrr rrrrrrrrrrrr rrrrrrrrrrrr rrrrrrrrrrrr .rrrrrrrrrr. ..rrrrrrrr.. ..rrrr...... ..rr........ ..r.........'), blob({(7, 4), (8, 4), (7, 5), (8, 5), (7, 6), (8, 6), (7, 7), (8, 7), (7, 9), (8, 9), (7, 10), (8, 10)} - {(7, 10), (8, 10)}, 'h', 4)],
    'vigilance': [half(SHIELD, swap='cicI'), grid('..qqqq.. .qqaaqq. qqaxxaqq qqaxxaqq .qqaaqq. ..qqqq..', dy=-1)],
    'oathkeeper': [grid('.qqqqqqqqqq. qqqqqqqqqqqq .qQqqqqqqq.. .qxxxxxxqq.. .qqqqqqqqq.. .qxxxxxqqq.. .qqqqqqqqq.. .qxxxxqqqq.. .qqqqqqqqq.. qqqqqqqqqqqq .qqqqqqqqqq.'), ball(10.5, 10, 2.2, 'r', False), blob({(9, 13), (12, 13)}, 'r', 2), blob({(10, 10)}, 'g', 4)],
    'iron_bastion': [half('.ttttt tttttt ttxxxx txxixx txiiii txxixx txxixx txiiii txxixx txxixx txxixx'), ],
    'aegis_of_the_realm': [half(WINGS, dy=-1), half('ggg gCc gcc gcc gcc gcc .gc .gc ..g', dy=1), blob({(7, 6), (8, 6), (7, 7), (8, 7), (7, 8), (8, 8), (7, 9), (8, 9), (6, 7), (9, 7)}, 'y', 4)],
}

BOW = [path([(4, 1.5), (9.5, 3), (12, 7.5), (9.5, 12), (4, 13.5)], 0.75, 'w')]
archer = {
    'steady_aim': [beam((4, 1.8), (2, 7.5), 0.3, 'h'), beam((2, 7.5), (4, 13.2), 0.3, 'h')] + BOW + [arrow((1.5, 7.5), (14.3, 7.5))],
    'piercing_shot': [beam((9, 1), (9, 14), 1.4, 'i'), arrow((0.5, 7.5), (14.5, 7.5), 'z', 'z', 'h', 3), blob({(11, 4), (12, 11), (13, 4), (11, 10), (12, 3)}, 'i', 4)],
    'disengage': [arc(8, 8, 6, 180, 320, 0.9, 'z'), blob({(1, 8), (2, 8), (3, 8), (4, 8), (1, 7), (5, 8), (2, 9), (3, 9), (4, 9), (3, 10)}, 'z', 4), grid('.lll.... .lLl.... .lll.... .lLll... .lllllll .xxxxxxx', dx=2, dy=2)],
    'volley': [arrow((5, 2), (2, 9.5), big=1.6), arrow((9.5, 3), (6.5, 12), big=1.6), arrow((13.3, 5), (11, 13.5), big=1.6)],
    'eagle_eye': [grid('...hhhhh.... ..hHHhhhhh.. .hHhhhhhhhh. .hhhhxxhhhh. .hhhhyxhhggg hhhhhhhhggGg hhhhhhhhgggg hhhhhhhhh.gg whhhhhhh...g wwhhwhhw.... wwwwwwww.... .wwwwwww....')],
    'light_feet': [grid(BOOT, dx=1), grid('...hhhh. .hhHhhhh hhHhhhh. .hhhhh.. ..hhh...', dx=-3, dy=-1)],
    'power_shot': [arc(7.5, 7.5, 3, 0, 360, 0.5, 'y'), arc(11.5, 3.5, 2.6, 0, 360, 0.5, 'f'), arrow((1, 14), (14, 1), 'y', 'r', 'w', 4)],
    'quick_draw': [arrow((6, 9), (4, 1), 'r', 'r', 'w'), beam((5, 2), (6.5, 9), 0.6, 'w'), blob({(3, 1), (4, 1), (4, 2), (3, 3), (5, 3)}, 'r'), blob({(7, 0), (8, 1), (7, 2), (8, 3), (8, 1), (7, 1)}, 'z'), blob({(11, 1), (12, 2), (11, 3), (12, 4), (10, 2)}, 'y'), beam((8, 3), (7.5, 9), 0.6, 'w'), beam((11, 3), (8.5, 9), 0.6, 'w'), beam((8.8, 4.8), (5.5, 14), 2.9, 'l'), beam((5.3, 5.5), (11.5, 7.3), 0.6, 'g'), beam((3.5, 11), (8.8, 12.7), 0.6, 'g')],
    'arrow_storm': [arrow((4, 5), (3, 12), 'i', 'r', big=1.4), arrow((8, 6), (7.5, 14), 'i', 'r', big=1.4), arrow((12, 5), (12, 12), 'i', 'r', big=1.4), grid(CLOUD, dy=-3, swap='hk')],
    'deadeye': [group(disk(7, 8, 6.3, 'r'), disk(7, 8, 4.8, 'q'), disk(7, 8, 3.3, 'r'), disk(7, 8, 1.6, 'y', 4)), beam((7, 8), (13, 2), 0.5, 'w'), blob({(12, 1), (13, 1), (14, 2), (14, 3), (12, 2), (13, 3)}, 'z', 4)],
    'multishot': [arrow((4, 13.5), (2, 3), 'y', big=2.2), arrow((11, 13.5), (13, 3), 'y', big=2.2), arrow((7.5, 14), (7.5, 1), 'y', big=2.2)],
    'keen_sight': [beam((2, 13), (7, 8), 1.2, 'g'), beam((6, 9), (10.5, 4.5), 1.7, 'l'), beam((9.5, 5.5), (12.5, 2.5), 2.3, 'g'), beam((11.8, 3.2), (13, 2), 1.6, 'e', level=4)],
    'explosive_arrow': [group(star(10, 5.5, 6.4, 3, 9, 'f'), star(10, 5.5, 4, 2, 9, 'y', 0.5), white((10, 5), (10, 6), (11, 5))), arrow((1, 14.5), (8, 7.5), 'k', 'r', big=2.6)],
    'fleet_footed': [speed((0, 4, 4), (1, 7, 3), (0, 10, 4), (1, 13, 3)), grid('.llll..... .lLll..... ..lLll.... ..lLll.... ..lllll... ..lLllllll ..llllllll ..xxxx.xxx', dx=2)],
    'crippling_shot': [group(beam((3.5, 11.5), (6.5, 8.5), 1, 'b'), ball(2.6, 10.6, 1.3, 'b', False), ball(4.4, 12.6, 1.3, 'b', False)), group(beam((8.5, 6.5), (11.5, 3.5), 1, 'b'), ball(10.6, 2.4, 1.3, 'b', False), ball(12.6, 4.4, 1.3, 'b', False)), blob({(6, 5), (5, 4), (10, 9), (4, 6)}, 'y', 4), arrow((14.3, 14.3), (9, 9), 'm', 'm')],
    'swift_nock': [beam((14, 1), (5.5, 9.5), 0.7, 'w'), grid('.....zzzz ....zZzz. ...zZzz.. ..zZzz... ..zzz....', dx=-1, dy=-3), grid('....zz ...zzz ..zZz. .zZzz. zZzz.. zzz...', dx=3, dy=2), beam((1, 6), (9.5, 14.5), 0.5, 'h', level=4)],
    'rain_of_arrows': [cracks(13, 'd'), arrow((2.5, 7), (2.5, 14), 'i', 'z', big=0), arrow((12.5, 7), (12.5, 14), 'i', 'z', big=0), arrow((7.5, 1), (7.5, 11.5), big=2.4), blob({(3, 1), (3, 2), (3, 3), (12, 1), (12, 2), (12, 3), (12, 4)}, 'h', 3)],
    'calm_aim': [arc(7.5, 7.5, 4.6, 0, 360, 0.7, 'z'), beam((7.5, 1), (7.5, 4.5), 0.6, 'h'), beam((7.5, 10.5), (7.5, 14), 0.6, 'h'), beam((1, 7.5), (4.5, 7.5), 0.6, 'h'), beam((10.5, 7.5), (14, 7.5), 0.6, 'h'), blob({(7, 7), (8, 7), (7, 8), (8, 8)}, 'r', 4)],
    'evasive_roll': [arc(7.5, 7.5, 5.6, 200, 480, 0.95, 'z', thin=True), blob({(2, 11), (3, 11), (4, 11), (5, 11), (3, 12), (4, 12), (3, 13), (3, 10), (4, 10), (4, 13), (5, 12), (5, 13), (5, 14), (4, 14)}, 'z', 4), grid('..ss.. .ssss. lllss. llllll .lllll ..lll.')],
    'marksmans_focus': [grid(EYE), arc(7.5, 7.5, 5, 0, 360, 0.45, 'r', 4), blob({(7, 1), (8, 1), (7, 2), (8, 2), (7, 13), (8, 13), (7, 14), (8, 14), (1, 7), (1, 8), (14, 7), (14, 8)}, 'r', 4)],
    'skyfall': [rays(7.5, 0, 2, 13, 10, 'y', 0.5, 2, 3), beam((2.5, 1), (2.5, 10), 0.5, 'z', tail=1), beam((12.5, 1), (12.5, 10), 0.5, 'z', tail=1), blob({(2, 10), (3, 10), (2, 11), (12, 10), (13, 10), (13, 11)}, 'h', 4), arrow((7.5, 1), (7.5, 14.4), 'y', 'r', 'h', 4.4)],
}

PAW = '..nn..nn.. ..nN..nN.. nn.n..n.nn nNn....nNn nnn.nn.nnn ...nNnn... ..nNnnnn.. .nnnnnnnn. .nnnnnnnn. ..nn..nn..'
ranger = {
    'trailcraft': [grid(FOOT, dx=-3, dy=3, swap='kl'), grid(FOOT, dx=3, dy=-2, swap='kl')],
    'hunters_mark': [arc(7.5, 7.5, 6.3, 20, 70, 0.7, 'r'), arc(7.5, 7.5, 6.3, 110, 160, 0.7, 'r'), arc(7.5, 7.5, 6.3, 200, 250, 0.7, 'r'), arc(7.5, 7.5, 6.3, 290, 340, 0.7, 'r'), grid('.bb..bb. .bB..bB. ........ bb....bb bB.bb.bB ..bBbb.. .bBbbbb. .bbbbbb.', depth=1)],
    'natures_balm': [grid('...wwwwww.. ...wwwwww.. ..ttttttttt .tTnnnnnntt .tNnnnnnnnt .ttnnnnnntt .tTtttttttt .tTtttttttt ..ttttttttt ...tttttttt', dx=-1, dy=2), grid('....nnn ..nnNnn .nnNnn. .nNnn.. n......', dx=2, dy=-4), plus(12, 11)],
    'trap_shot': [arc(7.5, 8, 5.7, 0, 360, 0.8, 'i'), blob({(5, 4), (7, 4), (9, 4), (11, 6), (11, 8), (11, 10), (9, 12), (7, 12), (5, 12), (4, 10), (4, 8), (4, 6)}, 'h', 4), disk(7.5, 8, 1.8, 'g'), arrow((13.8, 0.5), (8.5, 7), 'k', 'r')],
    'beast_lore': [grid('.uuuuuuuuuu. uuUUuuuuuuuq uUuyyuyyuuuq uuuyyuyyuuuq uyyuuuuyyuuq uyyuyyuyyuuq uuuyyyyuuuuq uuuyyyyuuuuq uuuuuuuuuuuq uuuuuuuuuuuq .qqqqqqqqqqq .uuuuuuuuuu.', depth=1)],
    'wild_vigor': [half(HEART, swap='rn'), blob({(7, 6), (7, 7), (7, 8), (7, 9), (7, 10), (7, 11), (6, 7), (5, 6), (8, 9), (9, 8), (10, 7)}, 'n', 4), white((4, 4), (3, 5))],
    'pinning_shot': [cracks(12, 'd'), grid('.lll.... .lLl.... .lll.... .lLll... .lllllll .lLlllll .xxxxxxx', dx=-1, dy=1), arrow((11.5, 0.5), (8.5, 13), 'i', 'y', 'h', big=0)],
    'pathfinder': [grid('.........ttt .........tTt ......tttttt ......tTtttt ...ttttttttt ...tTttttttt tttttttttttt tTtttttttttt', dy=3), beam((2, 8), (8, 2), 0.7, 'y'), blob({(8, 1), (9, 1), (7, 1), (9, 2), (9, 3), (8, 2)}, 'y', 4)],
    'wild_hunt': [half('b...b. bb..b. .bb.bb ..bbb. ...bb. ....ww .wwwww ...wxw ...www ....ww ....xx'), ],
    'survivalist': [beam((2, 13.5), (13, 11), 0.9, 'w'), beam((2, 11), (13, 13.5), 0.9, 'w'), grid('....f.... ...ff.... ...fff.f. .f.fffff. .ffffyfff fffyyyfff ffyyhyyff .fyhhhyf. ..yyhyy..', dy=-2)],
    'thornshot': [arrow((1.5, 13.5), (14, 1), 'p', 'n', 'n', 3.4), path([(3.5, 11.5), (11, 4)], 0.75, 'n'), blob({(5, 7), (4, 8), (8, 4), (7, 5), (7, 11), (8, 10), (10, 8), (11, 7)}, 'p', 4)],
    'trailblazer': [ball(7.5, 7.5, 6.3, 'g', False), ball(7.5, 7.5, 4.8, 'q', False), beam((7.5, 7.5), (10.8, 4.2), 1, 'r', tip=1), beam((7.5, 7.5), (4.2, 10.8), 1, 'k', tip=1), blob({(7, 7), (8, 8)}, 'g', 4)],
    'camouflage': [grid('....nn..n... ..nnNnnnnn.. .nNnnnnNnnn. nnnnnNnnnnnn nNnxxxxxxnnn nnx*axxa*xnN .nxx*xx*xxnn nnnxxxxxxnnn nNnnnnnnNnn. .nnNnnnnnnnn ..nnnnNnnn.. ...nn..nn...')],
    'herbalist': [beam((13, 1.5), (8, 8), 1.1, 'b'), grid('.n.n...... nNnnn..... .nNnn.n... tttttttttt tTtttttttt .tTttttttt ..tTttttt. ...tttttt. ....tttt.. ..tttttttt', dy=2)],
    'hawk_strike': [grid('....wwww.... ...wWwwww... ...wWwwww... ....wwww.... ....yYyy.... ..yyyYyyyy.. .yyYy.yyYyy. .yy..yy..yy. .yy..yy..yy. kk...kk...kk k....kk....k k.....k....k', swap='kb'), speed((0, 2, 3), (12, 3, 3), name='h')],
    'hardy_wanderer': [grid('..rrrrrrrr.. .rRRrrrrrrr. ..rrrrrrrr.. ..lLluulll.. .llLluullll. .lLlluullll. .lLllggllll. ll,,,gg,,,ll lLlllllllll, lLl,llll,ll, ll,,llll,,l, .llllllllll.')],
    'entangling_snare': [net(7.5, 7.5, 6.8, 'b', 5), blob({(7, 1), (2, 4), (13, 4), (1, 9), (14, 9), (4, 13), (11, 13)}, 'k', 4), blob({(7, 7), (8, 7), (7, 8), (8, 8)}, 'r')],
    'wild_reflexes': [half('o..... oo.... ooo... oOoooo oOoooo ooyyoo oyyxoo oooooo qqoooo .qqqox ..qqqx ...qqq')],
    'second_wind': [path([(1.5, 5), (8, 5), (10.5, 3.5), (9, 1.8)], 0.6, 'z'), path([(1.5, 12), (10, 12), (12.5, 13), (11, 14.2)], 0.6, 'z'), path([(1, 8.5), (5, 8.5)], 0.6, 'z'), half('.rr. rRrr rrrr .rrr ..rr ...r', dx=2, dy=1)],
    'sure_footing': [grid('.lll.... .lLl.... .lll.... .lLll... .lllllll .llLllll .xxx.xxx', dy=-3), arc(7.5, 5, 7, 45, 135, 0.6, 'y'), blob({(7, 14), (8, 14)}, 'y', 3), blob({(2, 9), (13, 9), (3, 10), (12, 10)}, 'y', 4)],
    'spirit_of_the_wild': [grid('h......h.... hh....hh.... hHh..hHh.... hHHhhHHhh... hHhhhhhhhhh. zxxhhxxhhhhh zhxhhxhhhhhx zhhhhhhhhhhh zzhhhhhxxxx. .zzhhhh*h*h. .zzzhhhhhh.. ..zzzhhh....'), ],
}

DAGGER = lambda a, b, blade='i', guard='g': sword(a, b, 1.15, blade, guard, 'k', 1.9, 0.38)
assassin = {
    'shadow_step': [grid(BOOT, dx=-3, dy=0, swap='lm'), grid(BOOT, dx=2, swap='lv'), blob({(2, 12), (1, 9), (3, 2), (13, 3), (13, 6)}, 'v', 4)],
    'backstab': [half('...kkk ..kkkk ..kkkk ...kkk .kkkkk kkkkkk kKkkkk kkkkkk kkkkkk kkkkkk', dy=2), DAGGER((12, 1), (6.5, 10.5)), blob({(6, 10), (6, 11), (6, 12), (7, 11)}, 'r', 4)],
    'deadly_edge': [beam((2, 13), (13, 2), 2.6, 'i', level=2), beam((1, 11), (11, 1), 0.7, 'h', level=4), spark(4, 5, 'h', 3)],
    'poison_blade': [DAGGER((2, 13.5), (12.5, 3), 'p', 'k'), blob({(10, 8), (10, 9), (10, 10), (7, 11), (7, 12), (13, 6), (13, 7)}, 'p', 4)],
    'evasion': [grid(FIGURE, dx=4), grid(FIGURE, dx=-3, swap='mh'), blob({(8, 2), (9, 3), (8, 4)}, 'y', 4)],
    'swift_strikes': [beam((1, 6), (9, 1), 0.8, 'h', 0.7, 0.3), beam((2, 11), (14, 3), 1, 'h', 0.7, 0.3), beam((6, 14), (14, 8.5), 0.8, 'h', 0.7, 0.3), white((6, 8), (9, 6))],
    'smoke_bomb': [ball(5, 5, 3.4, 'h', False), ball(10, 4.6, 3, 'h', False), ball(12, 8, 2.4, 'h', False), ball(3.5, 9, 2.4, 'h', False), ball(7.5, 10, 3.6, 'k'), beam((9, 7), (11, 5), 0.5, 'w'), spark(11, 5, 'f')],
    'lethality': [half(SKULL, dy=-1), beam((2, 14), (13, 11.5), 0.6, 'b'), beam((2, 11.5), (13, 14), 0.6, 'b')],
    'fan_of_knives': [sword((6, 13.5), (1.5, 6.5), 0.8, 'i', 'k', 'r', 1.2), sword((9, 13.5), (13.5, 6.5), 0.8, 'i', 'k', 'r', 1.2), sword((7, 13.5), (4.2, 2.8), 0.8, 'i', 'k', 'r', 1.2), sword((8, 13.5), (10.8, 2.8), 0.8, 'i', 'k', 'r', 1.2), sword((7.5, 14.4), (7.5, 1), 0.95, 'i', 'g', 'r', 1.6)],
    'fleet_shadow': [speed((0, 4, 4), (0, 7, 3), (0, 11, 4), name='v'), grid(RUNNER, dx=1)],
    'garrote': [path([(3, 4), (4, 10), (7.5, 12.5), (11, 10), (12, 4)], 0.42, 'h', 4), beam((1, 5), (5, 1.5), 1.1, 'w'), beam((10, 1.5), (14, 5), 1.1, 'w')],
    'vital_points': [half(TORSO), blob({(7, 3), (8, 7), (9, 7), (8, 8), (9, 8), (6, 11)}, 'r', 4)],
    'vanish': [grid(FIGURE, dx=-2, swap='mk'), blob({(7, 3), (8, 5), (9, 8), (10, 6), (9, 11), (8, 13), (11, 10), (12, 7), (12, 12), (13, 4), (11, 3), (13, 9), (14, 6), (10, 13)}, 'v', 4), blob({(7, 7), (7, 9), (6, 11)}, 'v', 3)],
    'slippery': [path([(3, 13), (9, 13), (11.5, 11), (9, 8.8), (5, 8), (4, 5.5), (7, 3.5), (11, 3.5)], 1.15, 'n'), blob({(5, 13), (8, 12), (11, 10), (7, 8), (4, 7), (6, 4)}, 'y', 4), blob({(11, 3), (13, 4), (14, 3), (14, 5)}, 'r', 4)],
    'deadly_venom': [half('.mmmm. mmmmmm mrrrrr rrrrrr rhrrrr .hh... .hh... .hh... ..h...', dy=-2), blob({(4, 10), (4, 12), (4, 13), (3, 13), (11, 11), (11, 13), (12, 13), (11, 14)}, 'p', 4)],
    'nimble': [half('k..... kk.... kkk... kKkkkk kKkkkk kkkkkk kppxkk kppxkk kkkkkk .kkkkj ..kkkx ...kkk')],
    'blade_dance': [arc(7.5, 7.5, 6.3, 100, 200, 0.6, 'v', thin=True), arc(7.5, 7.5, 6.3, 280, 380, 0.6, 'v', thin=True), path([(2, 13), (8, 10), (12, 6), (13, 2)], 0.95, 'i', 3), path([(13, 13), (7, 10), (3, 6), (2, 2)], 0.95, 'i', 3), blob({(2, 13), (3, 13), (13, 13), (12, 13)}, 'r')],
    'cold_blood': [grid(DROP, swap='re'), white((5, 8), (5, 9)), blob({(8, 6), (8, 7), (8, 8), (8, 9), (8, 10), (6, 8), (7, 8), (9, 8), (10, 8), (7, 7), (9, 9), (9, 7), (7, 9)}, 'a', 2)],
    'assassinate': [half('....kk ..kkkk .kkkkk .kkxxx kkxxxx kkxRxx kkxxxx kkkxxx .kkkkk kkkkkk kKkkkk kkkkkk'), sword((13, 14), (13, 4), 0.8, 'i', 'r', 'k', 1.3)],
    'shadow_veil': [half(MASK, swap='hm'), blob({(4, 6), (11, 6)}, 'y', 4)],
    'death_sentence': [half(SKULL, dx=-1, dy=2), beam((12, 14.5), (12, 1), 0.6, 'w'), path([(12, 2), (8, 1.2), (4, 2.5), (2, 5)], 0.9, 'i', 3), blob({(4, 9), (9, 9)}, 'r', 4)],
}

mage = {
    'arcane_bolt': [comet((1, 14), (10, 5), 3.3, 'v', 'j')],
    'frost_nova': [grid(SNOW, swap='he'), white((7, 7), (8, 7), (7, 8), (8, 8))],
    'mana_flow': [path([(1, 5), (4, 3.5), (7.5, 5), (11, 6.5), (14, 5)], 0.95, 'a'), path([(1, 9), (4, 7.5), (7.5, 9), (11, 10.5), (14, 9)], 0.95, 'z'), path([(1, 13), (4, 11.5), (7.5, 13), (11, 14), (14, 13)], 0.95, 'a')],
    'arcane_shield': [arc(7.5, 7.5, 5.9, 0, 360, 0.85, 'v'), half('..c .cc ccc ccc .cc ..c', swap='cv'), arc(7.5, 7.5, 4.6, 190, 260, 0.45, 'h', 4)],
    'arcane_mastery': [half(OPEN_BOOK, dy=3), spark(7, 4, 'v', 3), blob({(3, 2), (11, 2), (4, 5), (11, 5)}, 'j', 4)],
    'deep_reserves': [grid(VIAL.replace('....hh.... ....hh....', '....hh....')), white((5, 8)), blob({(8, 10), (6, 11), (9, 8)}, 'z', 4)],
    'arcane_barrage': [beam((1, 6), (5.5, 3), 0.6, 'j'), ball(6.5, 3, 1.8, 'v'), beam((4, 10), (9.5, 6.5), 0.6, 'j'), ball(11, 6, 2.2, 'v'), beam((2, 14.5), (6, 11.8), 0.6, 'j'), ball(7.5, 11.5, 1.9, 'v')],
    'spellweaver': [path([(2, 3), (6, 2), (9, 5), (6, 8), (3, 10), (6, 13.5), (11, 12.5)], 0.6, 'v'), beam((13.5, 1.5), (6, 11), 0.7, 'i', tip=0.4), blob({(12, 3)}, 'k', 0), spark(12, 12, 'j')],
    'blizzard': [grid(CLOUD, dy=-3), spark(4, 11, 'e'), spark(11, 11, 'e'), spark(8, 13, 'e'), blob({(7, 9), (13, 9), (2, 13)}, 'h', 4)],
    'archmage': [grid('.......aa... ......aaaa.. .....aAaaaa. ....aAaaa.a. ....aAaaa... ...aAayaaa.. ...aAyyyaa.. ..aAaayaaaa. ..gggggggggg .aaaaaaaaaaa aaAAaaaaaaaa ..aaaaaaaaa.')],
    'arcane_missiles': [path([(1.5, 13), (3, 6), (9, 2.5)], 0.5, 'j'), path([(1.5, 13), (6, 8.5), (11, 7)], 0.5, 'j'), path([(1.5, 13), (8, 13.5), (11.5, 12)], 0.5, 'j'), beam((8, 3), (13.5, 2.2), 1.1, 'v', 0.7), beam((9, 7.5), (14.3, 6.5), 1.1, 'v', 0.7), beam((9, 13), (14, 11), 1.1, 'v', 0.7), spark(2, 13, 'j')],
    'mana_attunement': [arc(7.5, 7.5, 6.1, 130, 230, 0.6, 'z'), arc(7.5, 7.5, 6.1, 310, 410, 0.6, 'z'), half('..a .aa aaA aAa aAa aAa aAa aaa .aa ..a')],
    'ice_lance': [beam((1.5, 13.5), (14.3, 0.7), 2.3, 'e', tip=0.6, tail=0.35), beam((4, 11), (12, 3), 0.4, 'h', level=4), beam((5, 14), (8, 11), 0.9, 'e', tail=0.6), beam((1.5, 10), (4.5, 7), 0.9, 'e', tail=0.6), blob({(12, 9), (6, 2)}, 'e', 4)],
    'arcane_scholar': [grid('.aaaaaaaaaa. aaAAAaaaaaaq aaAaaaaaaaaq aaaaavvaaaaq aaaavVvvaaaq aaaavvvvaaaq aaaaavvaaaaq aaaaaaaaaaaq aagaaaaaagaq aaaaaaaaaaaq .qqqqqqqqqqq .aaaaaaaaaa.')],
    'blink': [half('.vv vvv vv. vv. vv. vvv .vv', dx=-4), half('.jj jjj jj. jj. jj. jjj .jj', dx=4), blob({(6, 7), (7, 7), (8, 7), (9, 7)}, 'h', 4)],
    'mana_shield': [half(SHIELD, swap='iaca'), half('...h ..hh ..hh .hhh .hhh ..hh', dy=-1, swap='he')],
    'meteor': [beam((13.5, 1), (6, 9), 2.8, 'f', tail=0.9), beam((14, 3), (7, 10), 1.3, 'y', tail=0.9), ball(5.5, 9.8, 3.6, 't', False), blob({(4, 9), (6, 11), (7, 9)}, 't', 1), blob({(2, 12), (3, 13), (8, 12)}, 'f', 4)],
    'quickened_mind': [grid('...jjjjjj... ..jJJ,jJjjj. .jJjj,jjjJjj .jj,,jj,,jjj jJjjj,jjjj,j jj,jj,,jj,jj jjj,jjjjjjjj .jjj,,jj,,j. ..jjjj,jjj.. .....jjjj... ......jjj...')],
    'celerity': [half(HOURGLASS, dx=2), speed((0, 4, 4), (1, 7, 4), (0, 10, 4), name='z')],
    'grand_magus': [beam((3, 14), (9.5, 6), 0.85, 'w'), ball(10.8, 4.4, 2.6, 'v'), path([(8, 7.5), (7.4, 4), (9, 1.4)], 0.5, 'g'), path([(9, 8), (12.5, 7.7), (14, 5.5)], 0.5, 'g'), blob({(4, 4), (5, 2), (13, 11), (3, 7)}, 'j', 4)],
    'falling_star': [beam((14, 0.5), (7, 8), 3, 'a', tail=0.9), beam((14, 1), (7, 8), 1.5, 'e', tail=0.9), half(STAR, dx=-2, dy=2)],
}

sorcerer = {
    'wild_magic': [arc(7.5, 7.5, 5, 0, 120, 1.3, 'f', thin=True), arc(7.5, 7.5, 5, 120, 240, 1.3, 'z', thin=True), arc(7.5, 7.5, 5, 240, 360, 1.3, 'v', thin=True), spark(7, 7, 'y', 2)],
    'fire_bolt': [comet((1, 14), (10, 5), 3.8, 'f', 'y', 1)],
    'chaos_burst': [group(star(7.5, 7.5, 8, 3.4, 7, 'v'), star(7.5, 7.5, 6.4, 2.6, 7, 'f', 0.5), star(7.5, 7.5, 4.2, 2, 7, 'y'), white((7, 7), (8, 7), (7, 8), (8, 8))), blob({(2, 2), (13, 13)}, 'z', 4)],
    'lightning_lash': [beam((1.5, 14), (4.5, 11), 1, 'l'), zigzag([(4.5, 11), (3.5, 6), (7, 7.5), (7, 2.5), (10.5, 5), (13.5, 1.5)], 'y', 0.7), blob({(10, 9), (12, 7), (9, 12)}, 'y', 4)],
    'volatile_power': [ball(7.5, 7.5, 5.8, 'v', False), zigzag([(4, 3), (7, 6), (6, 8.5), (10, 10), (10, 13)], 'y', 0.55), zigzag([(7, 6), (11, 4)], 'y', 0.4), white((4, 5))],
    'quickened_casting': [grid(HAND, dy=1), spark(7, 2, 'j', 1), spark(3, 3, 'z'), spark(12, 3, 'y')],
    'inferno': [grid(FLAME)],
    'soul_siphon': [path([(3, 13.5), (6, 13), (5, 11)], 0.8, 'z'), half('.zzzz zzZzz zZzzz zxxzz zxxzz zzzzz zzzxx .zzzz ..zzz', dy=-1)],
    'hex': [half('...uuu ..uuuu ..uxuu ..uuuu ...uxx .uuuuu uUuuuu ...uuu ..uuuu ..uuu. ..uu..', swap='ub'), beam((13.5, 2.5), (8.5, 8), 0.35, 'i', level=2), ball(13, 3, 1, 'r', False), beam((1.5, 5), (6, 9), 0.35, 'i', level=2), ball(2, 5, 1, 'v', False)],
    'overload': [arc(7.5, 7.5, 6, 0, 360, 0.5, 'a'), zigzag([(9.5, 1.5), (5, 8), (9.5, 8), (5.5, 14)], 'y', 1.1)],
    'flame_wave': [grid(WAVE, dx=0, dy=0)],
    'pyromancy': [grid('ss........ss sSs......sss .sSssssssss. ..ssssssss.. ...ssssss...', dy=4), grid('....f... ..f.ff.. ..ffff.. .ffyfff. .fyyyff. .fyhyyf. ..fyyf..', dy=-2)],
    'shadow_bolt': [comet((0.5, 14.5), (9, 6), 3.8, 'm', 'k', 0.9), half('.bbbb bbBbb bxxbb bxxbb bbbbx .bbbb .bxbx', dx=2, dy=-2)],
    'dark_pact': [grid('.qqqqqqqqqq. qqqqqqqqqqqq .qQqqqqqqqq. .qxxxxxxxqq. .qqqqqqqqqq. .qxxxxxqqqq. .qqqqqqqqqq. .qqqqqqrrqq. .qqqqqqrrqq. qqqqqqqqqqqq .qqqqqqqqqq.', swap='qb'), blob({(9, 9), (10, 9), (9, 10), (10, 10), (8, 10), (9, 11), (11, 11), (9, 13), (9, 14), (11, 13)}, 'r', 3)],
    'chain_lightning': [zigzag([(2.5, 3), (6, 4.5), (6.5, 2.5), (12, 4.5)], 'y', 0.5), zigzag([(12, 4.5), (9, 7.5), (11, 9), (7, 12.5)], 'y', 0.5), zigzag([(7, 12.5), (6, 9), (4, 9), (2.5, 3)], 'y', 0.5), ball(2.8, 3, 1.7, 'a'), ball(12.5, 4.5, 1.7, 'a'), ball(7, 12.5, 1.7, 'a')],
    'soul_harvest': [half(LANTERN, swap='yzhh')],
    'curse_of_frailty': [grid('iiiii iccc. icccc iccc. icc.. iccc. .icc. .icc. ..ic. ...i.', dx=-3, dy=-1, swap='cm'), grid('.iiii ...ci ..cci .ccci ..cci ...ci ..ci. .cci. .ci.. .i...', dx=3, dy=1, swap='cm'), blob({(8, 4), (7, 9), (7, 12), (5, 14)}, 'v', 4)],
    'unstable_magic': [grid(VIAL.replace('...llll... ', ''), dy=2, swap='ajAJ'), ball(6, 2.6, 1.3, 'j', False), ball(9.5, 1.8, 1, 'j', False), blob({(7, 5), (8, 4), (11, 4), (4, 4)}, 'j', 4), white((5, 10))],
    'infernal_step': [grid('...f....... .f.ff...f.. .ffff..fff. ffyyfffyyff fyyyyyyyyyf .yyhhyyhyy.', dy=5), grid(BOOT, dy=-1, swap='lk')],
    'eldritch_focus': [grid('....qqqq.... ..qqqqqqqq.. .qqqppppqqq. qqqppxxppqqq qqqppxxppqqq .qqqppppqqq. ..qqqqqqqq.. .mm.mmmm.mm. mm..mm.mm.mm m..mm...mm.m mm..mm..m.mm .m...m.mm.m.', swap='mv')],
    'cataclysm': [group(star(7.5, 7.5, 8.5, 5, 11, 'f'), disk(7.5, 7.5, 5.2, 'y', 4), disk(7.5, 7.5, 4.2, 'k', 1)), zigzag([(5, 4.5), (8, 6.5), (6.5, 9), (9.5, 11)], 'r', 0.5)],
}

paladin = {
    'beacon_of_light': [grid('yyyy.... yyyyyyyy yyyyyyyy yyyy....', dx=-4, dy=-4, flip=True), grid('yyyy.... yyyyyyyy yyyyyyyy yyyy....', dx=4, dy=-4), half('..rr .rrr hhhh .hyy hhhh .hhh .rrr .hhh .hhh .rrr .hhh hhhh')],
    'holy_smite': [star(11, 4, 7, 2.4, 10, 'y'), sword((1.5, 14), (11.5, 4), 1.3, 'h', 'g')],
    'devotion': [grid('.....ss..... ....sSss.... ....sS,s.... ....sS,ss... ...ssS,ss... ...sSs,ss... ..ssSs,sss.. ..sSss,sss.. ..sSss,ssss. ..ssss,ssss. .hhsss,sshh. .hhhh..hhhh.')],
    'divine_shield': [half(SHIELD, swap='igcg'), rays(7.5, 6.5, 1, 3.6, 8, 'h', 0, 4, 0.6), ball(7.5, 6.5, 1.8, 'h', False)],
    'righteous_might': [grid(FIST, swap='sg')],
    'aura_of_faith': [group(arc(7.5, 6.5, 5.9, 0, 360, 0.75, 'y'), rays(7.5, 6.5, 6, 7.6, 8, 'y', 0.5)), half('..ii .iIi iiIi xxxi xxxi iiii iixi .iii ..ii', dy=1)],
    'consecration': [rays(7.5, 12, 3, 9.5, 14, 'y', 0.5, 4, 2), half('...ggg .ggggg gggGGG .ggggg ...ggg', dy=4), blob({(6, 12), (7, 12), (8, 12), (9, 12), (7, 11), (8, 11)}, 'h', 4)],
    'crusaders_resolve': [half(SHIELD, swap='ihch'), group(beam((7.5, 3), (7.5, 11.5), 0.6, 'r'), beam((4, 6), (11, 6), 0.6, 'r'))],
    'lay_on_hands': [rays(7.5, 5, 3, 7, 12, 'y', 0.5), grid('.........ss. ........sSss .......sSssq ssssssssssqq sSSSssssssqq .xxxxsssssqq ..sSssssssqq ..xxxxssss.. ...sSSss....', dy=2), plus(4, 3, 'y')],
    'sacred_vow': [arc(7.5, 9, 4.4, 0, 360, 1.05, 'g'), half('hhh hhh .hh ..h', dy=-5), white((6, 2)), blob({(8, 3), (9, 2)}, 'e', 3)],
    'judgement': [grid('......gg...... ..gggggggggg.. .g....gg....g. .g....gg....g. g.g...gg...g.g g.g...gg...g.g ggggg.gg.ggggg .ggg..gg..ggg. ......gg...... ......gg...... .....gggg..... ...gggggggg...', depth=1), ball(7.5, 2, 1, 'r', False)],
    'aura_of_devotion': [arc(7.5, 7.5, 6, 0, 360, 0.6, 'y'), half('.rr. rRrr rrrr .rrr ..rr ...r', swap='rg')],
    'holy_light': SUN,
    'oath_of_mercy': [grid('........hh.. .......hhh.. h.....hhhh.. hh...hhhh... hHhh.hhh.hh. hhHhhhhhhhxh .hhhhhhhhhhg ..hhHhhhhh.. ...hhhhhh... ..hhhh...... .hhh........'), blob({(13, 9), (13, 10), (14, 9)}, 'n', 4)],
    'hammer_of_wrath': [beam((1.5, 6), (7, 3), 0.5, 'y'), beam((1, 10), (5, 8), 0.5, 'y'), beam((3, 14), (10, 6), 0.8, 'w'), beam((7, 2.5), (13.5, 8.5), 2.3, 'g')],
    'zealotry': [grid('.....f..... ..f.fff.f.. ..fffyfff.. .fffyyyfff. ..ffyyyff..', dy=-4), half('.rrr rRrr rrrr rrrr .rrr ..rr ...r', dy=3), ],
    'avenging_wrath': [star(7.5, 6, 7.5, 3, 8, 'r'), half(WINGS, swap='hy'), beam((7.5, 3), (7.5, 11), 0.6, 'h', 0.4, 0.4)],
    'blessed_armor': [half(BREAST, swap='ig'), group(beam((7.5, 5), (7.5, 11), 0.5, 'h', level=4), beam((5, 7), (10, 7), 0.4, 'h', level=4))],
    'hallowed_ground': [rays(7.5, 3, 2, 6, 9, 'y', 0), half('....gg ...ggg ..gggg hhhhhh .hh..h .hh..h .hh..h .hh..h .hh..h hhhhhh hhhhhh', dy=1)],
    'divine_bastion': [half(TOWER, swap='tg'), beam((4, 5), (4, 8.5), 0.5, 'r'), beam((11, 5), (11, 8.5), 0.5, 'r'), star(7.5, 7, 2.2, 1.2, 4, 'h')],
    'divine_judgement': [rays(7.5, 3, 4, 13, 8, 'y', 0.5, 4, 3), disk(7.5, 3, 4.6, 'y'), sword((7.5, 1.4), (7.5, 14.8), 1.5, 'h', 'r', 'w', 3.6, 0.3)],
}

cleric = {
    'mending_prayer': [half('ss.... ssss.. sSssss .sSsss ..ssss ..hhhh ..hhhh', dy=4), half('.rr. rRrr rrrr .rrr ..rr ...r', dy=-3)],
    'sanctuary': [half('.....g ....gg .....g ....hh ...hhh ..hhhh .hhhhh hhhhhh .hhaah .hhahh .hhhhx .hhhxx .hhhxx')],
    'serenity': [half('.....j ....jj ....jJ .j..jJ .jj.jJ jjjjjJ jJjjjj .jJjjj ..jjjj'), beam((2, 13.5), (13, 13.5), 0.5, 'z')],
    'purifying_light': [half('......h ......h ......h .....hh ....hhh ..hhhhh hhhhhhh ..hhhhh ....hhh .....hh ......h ......h ......h', swap='hy'), white((7, 7), (8, 7), (7, 6), (8, 6), (7, 8), (8, 8)), spark(3, 3, 'h'), spark(12, 12, 'h')],
    'blessed_hands': [grid(HAND, dy=1), spark(7, 10, 'y', 2)],
    'spirit_well': [half('.....w ...www .wwwww wwwwww .w.... .w.... tttttt tTzzzz tttttt tTtttt tttttt'), beam((7, 5), (7, 9), 0.4, 'q')],
    'divine_hymn': [half('.gg... ggg... gg.... gg...h gg...h .gg..h .gg..h ..gg.h ..gg.h ...ggg ....gg ...ggg'), beam((3, 4), (12, 4), 0.6, 'g'), blob({(13, 9), (13, 8), (12, 10)}, 'y', 4)],
    'inner_light': [half(LANTERN, swap='kg')],
    'blessing': [rays(7.5, 3.5, 1, 5, 8, 'y', 0.5), half('ggggg gGrrr gGggg gGggg .gGgg ..ggg ....g ....g ...gg ..ggg', dy=2)],
    'faithful_ward': [arc(7.5, 4.5, 4.4, 160, 380, 0.45, 'g'), ball(7.5, 9.5, 4.2, 'g', False), ball(7.5, 9.5, 2.7, 'z')],
    'renew': [arc(7.5, 7.5, 5.8, 200, 335, 0.85, 'n', thin=True), arc(7.5, 7.5, 5.8, 20, 155, 0.85, 'n', thin=True), blob({(12, 6), (13, 6), (14, 6), (11, 6), (12, 7), (13, 7), (1, 9), (2, 9), (3, 9), (4, 9), (2, 8), (3, 8)}, 'n', 4), plus(7, 7, 'h')],
    'pious_heart': [half(HEART, swap='rj'), group(beam((7.5, 4.5), (7.5, 11), 0.6, 'h'), beam((5, 7), (10, 7), 0.6, 'h'))],
    'smite': [beam((7.5, 0), (7.5, 12), 2.1, 'y'), beam((7.5, 0), (7.5, 12), 0.9, 'h', level=4), rays(7.5, 12, 2, 6.5, 14, 'y', 0, 4, 1), ball(7.5, 12, 2, 'h', False)],
    'inner_peace': [half('hhhh hhhh hHhh hhhh hhhh hhhh hhhh gggg'.replace('hhhh', '.hhh').replace('hHhh', '.hHh'), dy=3), grid('..f. .ff. .fyf fyyf fyhf .ff.', dy=-3)],
    'greater_heal': [half('...nn ...nN ...nN nnnnN nNNNn nnnnn nnnnn ...nn ...nn ...nn'), spark(3, 3, 'y'), spark(12, 12, 'y'), spark(12, 3, 'h')],
    'ward_of_faith': [half(SHIELD, swap='ihce'), star(7.5, 6.5, 4.4, 1.6, 4, 'g')],
    'holy_nova': [arc(7.5, 7.5, 6.2, 0, 360, 0.7, 'y'), arc(7.5, 7.5, 3.8, 0, 360, 0.55, 'h'), spark(7, 7, 'y', 2)],
    'clarity': [half('.eeee eeEee eEeee xxxxx .eeee .eEee ..eee ..eee ...ee ....e'), white((5, 4), (4, 5))],
    'guardian_angel': [half(WINGS.replace('.hhhhh. ..hhh.. ...h...', '.hhhhhh ..hhhhh'), dy=0), half('.s ss ss .h eh eh eh eh eh', dy=1), half('.yy y.. .yy', dy=-6)],
    'saintly': [arc(7.5, 6, 5.4, 0, 360, 0.8, 'y'), half('.www wwww wsss wsxs ssss .sss ..ss .hhh hhhh hhhh', dy=1)],
    'miracle': [star(7.5, 6, 8.5, 4, 12, 'y'), half(WINGS, dy=0), half('.rr rRr rrr .rr ..r', dy=1), half('.yy y.. .yy', dy=-5)],
}

druid = {
    'roots_grasp': [cracks(13, 'd'), path([(7.5, 13), (7, 8), (8, 3), (7, 1.5)], 0.9, 'w'), path([(5, 13), (4, 9), (2, 7), (2.5, 4)], 0.8, 'w'), path([(10, 13), (11, 9), (13, 7), (12.5, 4)], 0.8, 'w'), path([(6, 13), (5, 8), (4.7, 4)], 0.5, 'w'), path([(9, 13), (10.5, 7), (10.3, 4)], 0.5, 'w')],
    'thorn_whip': [path([(2, 14), (3, 10), (8, 9.5), (11.5, 7.5), (10, 4), (6, 4), (5, 2)], 0.95, 'n'), blob({(1, 11), (6, 11), (11, 10), (13, 6), (8, 2), (3, 4), (8, 7)}, 'p', 4)],
    'barkskin': [grid('.wW,wWww,wW. wwW,wWww,wWw wWw,wWww,,Ww wWw,,Wwww,Ww wWww,wWww,Ww w,ww,wWw,,ww w,Ww,,ww,wWw w,Ww,,Ww,wWw wwWww,Ww,,ww wWw,,wWww,Ww wWw,wwWww,Ww .Ww,wWww,wW.'), grid('.nnn nNn. nn..', dx=4, dy=-4)],
    'rejuvenation': [grid(SPROUT, dy=0), grid('.uuuuuuuu. uuuuuuuuuu', dy=5), plus(12, 3, 'y'), blob({(3, 1), (7, 2)}, 'y', 4)],
    'natures_wrath': [half('.n..nn nnnnnn nNnnnn nnnnnn xxnnnn n**xnn nn**nn nnnnnx nnxxxx .nx*x* .nnxxx ..nnnn')],
    'verdant_growth': [path([(7.5, 9), (8, 12), (10, 14)], 0.5, 'n'), group(ball(4.4, 8.4, 2.3, 'n', False), ball(3.6, 6.6, 1.6, 'n', False)), group(ball(10.6, 8.4, 2.3, 'n', False), ball(11.6, 6.6, 1.6, 'n', False)), group(ball(6.3, 3.6, 2, 'n', False), ball(8.8, 3.6, 2, 'n', False), ball(7.5, 5.4, 1.8, 'n', False)), blob({(7, 6), (8, 6), (7, 7), (8, 7), (6, 7), (9, 7), (7, 8), (5, 8), (10, 8)}, 'p', 4)],
    'insect_swarm': [grid('.k.k. .kkk. pNnn, nNnn, nnnn, .n,n.', dx=-4, dy=-3, swap='pn'), grid('.k.k. .kkk. nNnn, nNnn, nnnn, .n,n.', dx=4, dy=-1, swap='nf'), grid('.k.k. .kkk. nNnn, nNnn, nnnn, .n,n.', dx=-1, dy=4, swap='nz')],
    'oakheart': [beam((7.5, 4), (9, 1), 0.6, 'w'), half('..llll .lLlll llllll llllll .xxxxx .ooooo .oOooo .oOooo ..oooo ...ooo ....oo', dy=1)],
    'storm_call': [zigzag([(8.5, 6), (5.5, 9.5), (9, 10), (6.5, 14)], 'y', 1), grid(CLOUD, dy=-3, swap='ht'), blob({(3, 10), (2, 12), (12, 9), (11, 12)}, 'a', 4)],
    'lifebloom': [ball(7.5, 3.6, 2.5, 'j', False), ball(11.3, 6.5, 2.5, 'j', False), ball(9.9, 11, 2.5, 'j', False), ball(5.1, 11, 2.5, 'j', False), ball(3.7, 6.5, 2.5, 'j', False), ball(7.5, 7.7, 2.1, 'y')],
    'wrath_of_nature': [grid('....nnn ..nnNnn .nnNnn. .nNnn.. nn.....', dx=4, dy=-4), grid('....nnn ..nnNnn .nnNnn. .nNnn.. nn.....', dx=-2, dy=-1), grid('....nnn ..nnNnn .nnNnn. .nNnn.. nn.....', dx=3, dy=4), speed((1, 3, 4), (0, 13, 5), name='p')],
    'ironbark': [group(disk(7.5, 7.5, 6.6, 'i'), disk(7.5, 7.5, 4.9, 'o'), arc(7.5, 7.5, 3.2, 0, 360, 0.42, 'w', 2), disk(7.5, 7.5, 1.2, 'w', 2)), blob({(7, 1), (1, 7), (14, 8), (8, 14), (3, 3), (12, 3), (3, 12), (12, 12)}, 'g', 4)],
    'regrowth': [arc(7.5, 7.5, 5, 0, 360, 0.5, 'w'), *[grid('.nn nNn nn.', dx=x, dy=y) for x, y in ((-5, -2), (-2, -5), (3, -5), (5, -1), (4, 4), (0, 5), (-4, 3))], half('.rr rRr rrr .rr ..r', dy=0)],
    'natures_gift': [beam((7.5, 4), (8.5, 1), 0.5, 'w'), grid('.nnn nnN. nn..', dx=4, dy=-5), half('.rrr. rrrrr rRrrr rRrrr rrrrr rrrrr .rrrr .rrrr ..rr.', dy=2), white((4, 6))],
    'hurricane': [grid('hhhhhhhhhhhh .hHhhhhhhhh. ............ .hHhhhhhhh.. ..hhhhhhhh.. ............ ...hHhhhh... ....hhhh.... ............ ....hhh..... .....hh..... .....h......'), blob({(2, 9), (12, 10), (11, 13), (3, 12)}, 'n', 4)],
    'wild_growth': [grid('...rrrrr.... ..rRhrrrr... .rRrrrhrrr.. .rhrrrrrhr.. ....bb...... ....bB..rrr. ....bb.rRrrr ....bb.rrhrr ....bb...b.. ...bbb...b.. .nnnnnnnnnn. nnNnnNnnnNnn')],
    'swarm_of_bees': [grid('.hhh..hhh... hhHhhhHhh... hhhhhhhhh... .hhhhhhhkk.. ..yxyyxyykk. .yYxyyxyykxk xyyxyyxyykkk .yyxyyxyykk. ..yxyyxyy... ....k..k....')],
    'earthen_ward': [half('tttttt tTtttt tttttt tttttt tttttt tttttt tttttt .ttttt .ttttt ..tttt ...ttt ....tt'), path([(2, 3), (6, 3.4), (5, 6), (3, 6)], 0.8, 'n'), path([(12, 7), (9, 9), (10, 11)], 0.7, 'n'), blob({(9, 4), (10, 5), (6, 9), (6, 10)}, 't', 1)],
    'feral_leap': [speed((0, 5, 3), (0, 9, 3), (0, 13, 4), name='p'), grid(PAW, dx=2, dy=0, swap='no')],
    'archdruid': [half('.w...w ww.w.w .wwww. ...ww. ....ww ....ww', dy=-3), grid('...nn... ..nNnn.. .nNnnnn. .nNnnnn. .nnnnnn. ..nnnn.. ...nn...', dy=3), beam((7.5, 8), (7.5, 14), 0.35, 'p', level=4)],
    'wrath_of_the_ancients': [half('...nnn .nnnnn nnNnnn nNnnnn nnnnnn nnnnnn ..n.ww ....ww ...www ...yxw ...www ..wwxx .ww.ww ww..w.', dy=0), ],
}

engineer = {
    'steam_whistle': [ball(10, 3, 2, 'h', False), ball(12.5, 5, 1.6, 'h', False), ball(12, 1.8, 1.3, 'h', False), grid('...gggg... ..gGgggg.. ..gGgggg.. ..gGxxgg.. ..gGggxg.. ..gGgggg.. ...oooo... ...oOoo... ..oooooo..', dx=-1, dy=2)],
    'steam_vent': [ball(3.5, 4, 2, 'h', False), ball(11.5, 3.6, 2.2, 'h', False), ball(7.5, 2.8, 2.3, 'h', False), half('.o oO oo oo', dy=5), group(arc(7.5, 9, 3.9, 0, 360, 0.75, 'r'), beam((4, 9), (11, 9), 0.5, 'r'), beam((7.5, 6), (7.5, 12), 0.5, 'r')), disk(7.5, 9, 1.2, 'g', 4)],
    'stoke': [beam((13.5, 1.5), (7.5, 8), 0.7, 'w'), grid('...ii.. ..iIii. .iIiiii iIiiii. iiiii.. .iii...', dx=-2, dy=3), grid('...f.. .f.ff. .fffff ffyyff fyyhyf .fyyf.', dx=-4, dy=-2), blob({(10, 11), (12, 12), (11, 14)}, 'f', 4)],
    'bigger_gauge': [group(disk(7.5, 7.5, 6.4, 'g'), disk(7.5, 7.5, 4.9, 'q', 4)), arc(7.5, 7.5, 3.9, 290, 380, 0.6, 'r'), beam((7.5, 8), (10.5, 5), 0.5, 'k', level=1), blob({(4, 8), (4, 5), (7, 4)}, 'k', 1)],
    'soot_bomb': [ball(4, 10.5, 3, 'k', False), ball(11.5, 10.5, 2.9, 'k', False), ball(3.5, 6.5, 2, 'k', False), ball(12, 6, 2.2, 'k', False), ball(7.5, 9, 4.1, 'o'), beam((4, 9), (11, 9), 0.7, 'g'), beam((9, 5), (10.5, 2.5), 0.5, 'q'), spark(11, 2, 'f')],
    'banked_fire': [grid('...f....f... ..ff...ff... ..fyf.ffyf.. .kkkfykkkff. kkKkkkKkkkk. kkkkffkkkkkk .kkfyyfkKkkk kkkkffkkkkkk kKkkkkfykkkk kkkkkkkfkkk.')],
    'brace_plates': [grid('iiiiiiii.... iIiiiiii.... iiiiiiii.... iiiiiiii.... iiiiiiii.... iiiiiiii.... iiiiiiii....', dx=0, dy=-2), grid('oooooooo oOoooooo oooooooo oooooooo oooooooo oooooooo oooooooo', dx=2, dy=3), blob({(3, 3), (8, 3), (3, 8), (7, 8), (12, 8), (7, 12), (12, 12)}, 'g', 4)],
    'light_tools': [beam((13, 13.5), (5, 5), 0.8, 'w'), beam((2.5, 7), (7.5, 2), 1.7, 'i'), grid('........hhh .....hhhHhh ....hhhHhh. ...hhhHhh.. ..hhhHhhh.. ..hhHhhh... ..hHhhh.... ..Hhh...... .h......... h..........', dy=1)],
    'field_workshop': [grid('.....rr..... ...rrqqrr... .rrrrqqrrrr. rrrrqqqqrrrr qqrrqqqqrrqq .w........w. .w..iiii..w. .w...ii...w. .wwwwwwwwww. .wWwwwwwwww. .ww......ww. .ww......ww.')],
}

# ---- the special classes, each of a few races

SMALL_SKULL = '.bbb bbBb bbbb bxxb bxxb bbbx .bbb .bxb'
TOMB = '.ttt. tTttt txxxt ttttt txxtt ttttt'
TOME = '.kkkkkkkkkk. kkKKkkkkkkkq kKkkkkkkkkkq kkkkkkkkkkkq kkkkkkkkkkkq kkkkkkkkkkkq kkkkkkkkkkkq kkkkkkkkkkkq kkkkkkkkkkkq kkkkkkkkkkkq .qqqqqqqqqqq .kkkkkkkkkk.'
MOUND = '..uuuuuuuu.. .uUuuuUuuuu. uuuuuuuuuuuu'
DEAD_HAND = '...b..b..... ...B..B..b.. ...b..b..B.. b..B..B..b.. B..b..b.bb.. bb.B..B.b... .bbbbbbbb... ..bBbbbbb... ...bbbbb.... ....bBb..... ....bBb.....'

def moon(x, y, r, name, dx=2.6, dy=-1.4, hole=None):
    """A crescent: a disc bitten by another, moved by {dx}, {dy}."""
    return blob({(a, b) for a in range(16) for b in range(16) if math.hypot(a - x, b - y) <= r and math.hypot(a - x - dx, b - y - dy) > (hole or r * 0.85)}, name)


def slash(a, b, bend, width, name):
    """The trail of a blade: a curve that is a point at both ends."""
    size = math.hypot(b[0] - a[0], b[1] - a[1])
    nx, ny = -(b[1] - a[1]) / size * bend, (b[0] - a[0]) / size * bend
    line = [(a[0] + (b[0] - a[0]) * t + nx * math.sin(math.pi * t), a[1] + (b[1] - a[1]) * t + ny * math.sin(math.pi * t), max(0.45, width * math.sin(math.pi * t)))
            for t in (i / 40 for i in range(41))]
    return blob({(x, y) for x in range(16) for y in range(16) if any(math.hypot(x - p, y - q) <= r for p, q, r in line)}, name)


def rock(x, y, r):
    """A boulder: more contrast than a ball, and no glint."""
    near = lambda p, q, s: {(a, b) for a in range(16) for b in range(16) if math.hypot(a - x, b - y) <= r and math.hypot(a - p, b - q) <= s}
    all_ = near(x, y, r)
    return group(blob(all_, 't', 3), blob(all_ - near(x - r * 0.35, y - r * 0.35, r * 0.95), 't', 2), blob(near(x - r * 0.45, y - r * 0.45, r * 0.35), 't', 4))


necromancer = {
    'raise_dead': [disk(7, 6, 6.2, 'z', 1), grid(DEAD_HAND, dy=-1), grid(MOUND, dy=6), blob({(2, 5), (12, 9), (11, 2)}, 'z', 4)],
    'soul_drain': [comet((13, 3), (4.5, 10.5), 3.4, 'z', 'h', 0.8), marks('x.x x.x ... .x.', 3, 9), half('.rr. rRrr rrrr .rrr ..rr ...r', dx=3, dy=-4)],
    'bone_army': [half('....rr ...iii .iiIii .iIiii iiiiii iiiiii ibbbbb ixxbbb ixxbbb ibbbbx .bbbbb ..bxbb')],
    'corpse_burst': [group(star(7.5, 7.5, 8.4, 4.6, 9, 'p'), star(7.5, 7.5, 6.4, 3.6, 9, 'y', 0.5)), half(SMALL_SKULL), bone((2.5, 12), (4, 13.5), 0.6, 0.8), bone((12, 13.5), (13.5, 12), 0.6, 0.8), bone((12, 1.8), (13.5, 3.2), 0.6, 0.8)],
    'third_grave': [grid(TOMB, dy=-4), grid(TOMB, dx=-3, dy=3), grid(TOMB, dx=4, dy=3)],
    'cold_flesh': [half('..kkkk .kkkkk .kkddd dddddd dDdddd dxxddd dyxddd dddddd dddddx .ddxxx .ddddd ..dddd', dx=-1), marks('x.x .x. x.x', 3, 5), sword((14, 0.6), (8.5, 6), 0.9, 'i', 'g', 'l', 1.6, 0.4), marks('EE', 9, 13)],
    'bone_spear': [bone((2.5, 13), (8, 7.5), 0.8, 1.1), beam((6.5, 9), (14.8, 0.7), 2.5, 'b', tip=0.75, tail=0.2), beam((8.5, 7), (13, 2.5), 0.3, 'b', level=2), blob({(14, 1), (14, 2), (13, 1)}, 'r', 3)],
    'grave_strength': [grid(FIST, swap='sb')],
    'unholy_frenzy': [grid(FLAME, swap='fryf', dy=-1), half(SMALL_SKULL, dy=2), marks('rR..Rr Rr..rR', 5, 9)],
    'long_night': [half(SMALL_SKULL, dy=3), grid('hhhh hHhh hhhh hh.h', dy=-3), grid('.f. .yf fy. .f.', dy=-6)],
    'mass_grave': [*[grid('.bbb. bBbbb bzbzb bbbbb .bxb. .bbb.', dx=x, dy=y) for x, y in ((0, -4), (-4, -1), (5, -1))], blob({(1, 3), (2, 1), (13, 2), (14, 4)}, 'z', 4), grid('..uuuuuuuu.. .uUuuuUuuuu. uuuuuuuuuuuu uuuUuuuuUuuu', dy=5)],
    'soul_thirst': [grid('...z.. ..zz.. .zZz.. .zZzz. zzZhzz', dy=-4), half('bbbzz bBbbb bBbbb .bBbb ..bbb ....b ....b ...bb ..bbb', dy=3)],
    'bone_prison': [grid('.kk. kkkk rkrk kkkk .kk. kkkk kkkk kkkk', dy=1), group(path([(1.5, 13), (1, 7), (3, 3), (6, 1.5)], 0.8, 'b'), path([(13.5, 13), (14, 7), (12, 3), (9, 1.5)], 0.8, 'b'), path([(4.7, 13), (4.3, 8), (5.5, 5), (7, 4)], 0.6, 'b'), path([(10.3, 13), (10.7, 8), (9.5, 5), (8, 4)], 0.6, 'b')), cracks(13, 'u')],
    'fourth_grave': [grid(TOMB, dx=x, dy=y) for x in (-3, 4) for y in (-4, 3)],
    'dark_offering': [bone((3, 12.5), (12, 12.5), 1, 1.3), grid('....r... ....r... ...rRr.. ..rRrr.. ..rRrrr. .rRrrrr. .rrrrrr. ..rrrr..', dx=-1, dy=-3), plus(12, 4, 'n')],
    'death_lore': [grid(TOME), grid('.bbbb. bBbbbb bxbbxb bbbbbb .bxxb. .b..b.', dx=-1, dy=-1)],
    'withering_cloud': [path([(7, 14), (7, 11.5), (8, 10), (10.5, 10)], 0.5, 'd'), grid('.uu. uUuu uuuu u.uu', dx=4, dy=4), blob({(4, 12), (5, 13), (4, 13)}, 'u', 4), group(ball(4, 5.5, 2.8, 'm', False), ball(8, 4, 3, 'm', False), ball(12, 5.5, 2.4, 'm', False), beam((3, 7), (12.5, 7), 1.3, 'm')), marks('xx.xx xx.xx', 5, 4)],
    'pale_lord': [half(SKULL, dy=2), half('g..gg gg.gg gGggg ggrgg', dy=-4)],
    'reap': [arc(7.5, 7.5, 6, 0, 170, 1, 'z', thin=True), beam((3, 14), (11, 2.5), 0.7, 'w'), path([(11.5, 3), (8, 1.5), (4.5, 2), (2.5, 4), (1.5, 6.5)], 0.95, 'i'), blob({(3, 4), (2, 5), (4, 3), (6, 2)}, 'h', 4)],
    'lich_heart': [half(HEART, swap='rm'), beam((2, 4), (13, 11), 0.6, 'i'), beam((2, 11), (13, 4), 0.6, 'i'), grid('.gg. g..g gGgg gxxg gggg')],
    'legion_of_the_dead': [rays(7.5, 8, 4, 9, 14, 'z', 0.5, 3), *[grid('.ttt. tTttt tztzt ttttt .t.t.', dx=x, dy=y) for x, y in ((-3, -5), (4, -5), (-4, 1), (5, 1))], half(SMALL_SKULL, dy=3), marks('zz..zz zZ..Zz', 5, 9)],
}

SMALL_VIAL = '.ll. .hh. haah haAh hhhh'
RAT = 'jjj... jkkj.. jjjkkk .jkkkk ..kkkk ..kykk ..kkkk ...kkk ....kj ....hh'
GERM = lambda x, y, r, name: group(rays(x, y, r, r + 2, 8, name, 0, 3), ball(x, y, r, name))

plague_alchemist = {
    'plague_flask': [grid(VIAL, swap='ap'), marks('x.x x.x ... .x.', 7, 8), blob({(2, 4), (13, 6), (12, 3), (3, 7)}, 'p', 4)],
    'fire_flask': [grid('.f...... .ff..f.. ..ffff.. .ffyff.. .ffyyf.. ..fyf...', dy=-5), grid('...hhhh... ....hh.... ...hhhh... ..haaaah.. .haaAaaah. .haAaaaah. .haaaaaah. .hhaaaahh. ..hhhhhh..', dy=3, swap='afAy')],
    'rat_stomach': [path([(6, 1.5), (6, 4), (8, 5)], 1, 'j'), grid('....jjjjjj.. ...jjJJjjjj. ..jjJjjjjjjj ..jJjjjjjjjj ..jjjjjjjjjj jj.jjjjjjjj. jjjjjjjjjjj. .jjjjjjjjj.. ...jjjjj....', dy=2), blob({(6, 9), (7, 9), (8, 9), (9, 9), (10, 9), (11, 9), (7, 10), (8, 10), (9, 10), (10, 10), (8, 7), (10, 6)}, 'p', 4)],
    'miasma': [group(ball(4, 6, 2.9, 'n', False), ball(8.5, 4.6, 3.4, 'n', False), ball(12, 7.5, 2.4, 'n', False), ball(3.5, 10.5, 2.3, 'n', False), ball(7.5, 9.5, 3.6, 'n', False), ball(11.5, 11, 2.2, 'n', False)), marks('xx..xx xx..xx ...... ..xx.. x....x .xxxx.', 5, 5)],
    'virulence': [GERM(7.5, 7.5, 4, 'p'), marks('nn..... nn...n. ......nn ...n....', 6, 6)],
    'nimble_fingers': [arc(7.5, 7.5, 6, 200, 335, 0.8, 'y', thin=True), arc(7.5, 7.5, 6, 20, 155, 0.8, 'y', thin=True), blob({(11, 5), (12, 5), (13, 5), (13, 4), (13, 3), (2, 10), (3, 10), (4, 10), (2, 11), (2, 12)}, 'y', 4), grid('..ll.. ..hh.. .hhhh. haaaah haAaah .hhhh.', swap='ap')],
    'acid_flask': [grid('iii....iiiii iIii..iiIiii iiii..iiiiii', dy=5), blob({(4, 9), (5, 9), (5, 10), (6, 10), (6, 11), (7, 11), (6, 12), (7, 12), (6, 13)}, 'p', 4), group(beam((9, 5.5), (4.5, 7.4), 1.2, 'h'), ball(10.3, 4.6, 3.7, 'h', False)), ball(10.6, 4.8, 2.3, 'p')],
    'potent_mix': [half('...ll ...hh ...hh ...hh ..hhv ..hvv .hhvV .hvVv hhvvv hvvvv hhhhh', dy=1), blob({(6, 9), (9, 8), (7, 11), (10, 11)}, 'j', 4), ball(7, 1.6, 0.9, 'v', False), ball(11.5, 4, 1.4, 'v', False), ball(3.5, 3, 1.1, 'v', False)],
    'burst_pustules': [grid('...dddddd... .ddDDdddddd. ddDddddddddd dddddddddddd', dy=6), group(star(7.5, 7, 7, 2.6, 9, 'p'), ball(7.5, 7.5, 2.8, 'y', False)), ball(2.6, 12, 1.4, 'y', False), ball(12.6, 12, 1.4, 'y', False)],
    'contagion': [path([(4, 7.5), (11, 3.5)], 0.45, 'p', 4), path([(4, 7.5), (11, 11.5)], 0.45, 'p', 4), ball(4.5, 7.5, 3.4, 'p', False), marks('x.x ... xxx', 3, 7), ball(11.6, 3.6, 2.3, 's', False), marks('x.x', 11, 4), ball(11.6, 11.6, 2.3, 's', False), marks('x.x', 11, 12)],
    'cluster_bomb': [layer for x, y in ((4, 5), (11, 4.6), (4.2, 12), (11.4, 11.6)) for layer in (beam((x, y), (x + 1.5, y - 3.4), 0.4, 'q'), ball(x, y, 2.6, 'k'), blob({(round(x + 1.5), round(y - 3.4))}, 'f', 4))],
    'sewer_life': [half(RAT)],
    'murky_tonic': [half('..ll ..ll .hhh ..hh .hhh huuu huUu huuu huuu huuu .hhh', dx=-2), marks('qqqqqq qxxxxq qqqqqq', 3, 9), plus(12, 4, 'n'), speed((11, 9, 3), (11, 12, 3), name='y')],
    'lasting_fumes': [half(HOURGLASS, swap='yp', dy=2), ball(5.5, 2.6, 1.8, 'n', False), ball(8.5, 2, 1.5, 'n', False), ball(11, 3.2, 1.2, 'n', False)],
    'blinding_powder': [grid(EYE, dy=1, swap='ar'), *[blob({(x, y)}, 'y', 4) for x, y in ((2, 3), (4, 2), (6, 4), (8, 2), (10, 3), (12, 2), (13, 5), (3, 7), (5, 9), (9, 6), (11, 9), (7, 11), (12, 11), (4, 12))]],
    'black_death': [half(SKULL, swap='bk'), marks('pp....pp pP....Pp', 4, 6)],
    'toxic_rain': [layer for x, y in ((-5, -4), (5, -4), (0, 0), (-5, 4), (5, 4)) for layer in (blob({(7 + x, 2 + y), (8 + x, 4 + y)}, 'n', 4), grid(SMALL_VIAL, dx=x, dy=y, swap='ap'))],
    'old_brewer': [ball(5, 3, 1.4, 'p'), ball(9.5, 2, 1.2, 'p'), half('...ppp .ppPPp kkkkkk .kkkkk kkKkkk kkKkkk kkkkkk .kkkkk ..k...', dy=2), blob({(4, 14), (7, 14), (8, 14), (11, 14)}, 'f', 4)],
    'mutagen': [grid(ARM, swap='in'), marks('P.P.PP .PP..P', 5, 9), grid(SMALL_VIAL, dx=4, dy=-4, swap='av')],
    'plague_lord': [grid('....kkkkk... ....kKkkk... ....ppppp... .kkkkkkkkkkk ....bbbbbkk. ...bbxxbbkk. ..bbxpPxbkk. .bbBbxxbbkk. bbBbbbbbbkk. bBbbb.bbkkk. bbb...kkkkkk b....kkkkkkk')],
    'pandemic': [group(*[ball(x, y, r, 'd', False) for x, y, r in ((2.5, 5, 2.4), (5, 2.5, 2.4), (10, 2.5, 2.4), (12.5, 5, 2.4), (2.6, 10, 2.2), (12.4, 10, 2.2), (5, 13, 1.8), (10, 13, 1.8))]), half(SKULL, swap='bp'), marks('Y....Y', 5, 7)],
}

WOLF = 'w..... ww.... wWw... wWwwww wWwwww wwwwww wyxwww wwwwww wwwwbb .wwbbx ..wbbx ...bbb'
LEAP = '...........o.o w.........oooo oo.......ooxoo .oo.oooooooook ..ooOOOOOoobb. ...ooooooooo.. ..oooooooooo.. .ooo......ooo. ooo........oo. o...........oo'
SMALL_PAW = '.o.o. oo.oo .ooo. ooooo .ooo.'

beast_master = {
    'call_beast': [half('rrrrrr .rrrgg ....gg', dy=5), half(WOLF, dy=-1), blob({(1, 11), (14, 11), (2, 13), (13, 13)}, 'y', 4)],
    'savage_leap': [speed((0, 4, 3), (0, 7, 3), (0, 14, 5)), grid(LEAP, dy=-1)],
    'thick_hide': [beam((2.5, 1), (2.5, 14), 0.7, 'u'), beam((12.5, 1), (12.5, 14), 0.7, 'u'), beam((1, 2.5), (14, 2.5), 0.7, 'u'), beam((1, 12.5), (14, 12.5), 0.7, 'u'), half('o..o oooo .ooO .oOo .ooo .ooo oooo o..o')],
    'mend_beast': [grid(PAW, dy=-2, swap='no'), half('.hhhh hhHhh hhhhh .hhhh', dy=4), marks('i.....i. .i.....i', 4, 11), plus(13, 3, 'n')],
    'sharp_fangs': [half('.rrrrr rrRRrr rrrrrr .hhr.h .hhh.. .hHh.. ..Hh.. ..hh.. ..hh.. ...h..')],
    'pack_runner': [speed((0, 5, 4), (0, 9, 3), (0, 13, 4)), grid(SMALL_PAW, dx=-3, dy=4, swap='ob'), grid(SMALL_PAW, dx=1, swap='ob'), grid(SMALL_PAW, dx=5, dy=-4, swap='ob')],
    'claw_swipe': [*[arc(14, 1, r, 95, 168, 1, 'h', thin=True) for r in (5.6, 8.8, 12)], grid(PAW, dx=4, dy=-3, swap='no')],
    'wild_bond': [half(SHIELD, swap='iwcl'), grid(PAW, dy=-1, swap='nb')],
    'primal_roar': [arc(7.5, 8, 7.2, -30, 30, 0.6, 'y'), arc(7.5, 8, 7.2, 150, 210, 0.6, 'y'), half('.ww.. wwwww wWwww wyyww wwyww wwwkk wrrkk rhrhr rxxxx rxxxx rhxhx .wwww')],
    'beast_teacher': [half(WOLF, dy=2), grid('.....kk..... ..kkKKkkkk.. kkKKkkkkkkkk ..kkkkkkkkg. .....kk...g. ..........g.', dy=-5)],
    'hunting_frenzy': [grid(FLAME, swap='fryr', dy=-1), half(WOLF.replace('b', 'k'), dy=1, swap='wkkk'), marks('Rr..rR', 5, 9)],
    'iron_fur': [arc(7.5, 7.5, 4.8, 0, 360, 1.2, 'l'), *[beam((7.5 + math.cos(a) * 5, 7.5 + math.sin(a) * 5), (7.5 + math.cos(a) * 7.6, 7.5 + math.sin(a) * 7.6), 1, 'h', tip=0.9) for a in (math.pi * (0.75 + i * 0.25) for i in range(7))], grid('.gg. gGgg gggg .gg.', dy=5)],
    'pounce': [speed((0, 3, 3), (0, 6, 2), (0, 9, 3)), grid(RUNNER, dx=-1, swap='vo'), *[beam((11.5 + i, 3 + i * 3), (14.5, 7.5 + i * 3), 0.6, 'h', 0.5) for i in range(-1, 3)]],
    'keen_nose': [grid('.wwwwwwwwww. wwWWwwwwwwww wWkkkkkkkkww wkkKKkkkkkkw wkKkkkkkkkkw wkxxkkkkxxkw wwkkkkkkkkww .wwwkkkkwww. .bbbbkkbbbb. ..bbbxxbbb..', dy=2), path([(3, 3), (5, 2), (7, 3), (9, 2)], 0.4, 'p', 4), path([(10, 4), (12, 3), (14, 4)], 0.4, 'p', 4)],
    'throat_bite': [grid('rrrrrrrrrrrr rRRRrrrrrrrr hhrhhrrhhrhh hh.hh..hh.hh .h..h..h..h.', dy=-4), grid('.h..h..h..h. hh.hh..hh.hh hhrhhrrhhrhh rrrrrrrrrrrr rRrrrrrrrrrr', dy=4), blob({(7, 6), (7, 7), (8, 7), (7, 8), (8, 8)}, 'r', 4)],
    'tireless_pack': [arc(7.5, 7.5, 6, 200, 335, 0.8, 'g', thin=True), arc(7.5, 7.5, 6, 20, 155, 0.8, 'g', thin=True), blob({(11, 5), (12, 5), (13, 5), (13, 4), (13, 3), (2, 10), (3, 10), (4, 10), (2, 11), (2, 12)}, 'g', 4), grid(SMALL_PAW)],
    'spirit_pack': [half('z.... zz... zZzzz zZzzz zxxzz zzzzz .zzzx ..zzz', dx=-3, dy=-3), half('z.... zz... zZzzz zZzzz zxxzz zzzzz .zzzx ..zzz', dx=2, dy=2, swap='ze')],
    'alpha': [disk(9.5, 5.5, 5.2, 'q', 4), grid('......k.. .....kk.. ....kkk.. ...kkkk.. ..kkkk... ..kKkk... .kkKkk... .kkKkkk.. kkkkkkk.. kkkkkkk..', dx=-1), grid('...tttttt... .tTTtttttt.. tttttttttttt', dy=6)],
    'call_of_the_wild': [arc(7.5, 7.5, 5.4, 0, 360, 0.5, 'w'), *[grid('.nn nNn nn.', dx=x, dy=y) for x, y in ((-5, -2), (-2, -5), (3, -5), (5, -1), (5, 4), (0, 5), (-4, 4))], grid(SMALL_PAW, swap='ob')],
    'old_friends': [half(HEART), grid(SMALL_PAW, swap='ob')],
    'king_of_beasts': [group(star(7.5, 9, 7.6, 6, 12, 'l'), disk(7.5, 9, 5.8, 'l')), half('.ggg gGgg gggg gxgg gggg ggbb .gbx ..bb', dy=2), half('g.gg gGgg ggrg', dy=-6)],
}

BOULDER = '....ttttt... ..ttTTTttt.. .ttTTttttttt .tTTtttttttt ttTttttttttt tttttttttttt tttttttttttt tttttttttttt tttttttttttt .ttttttttttt ..tttttttt.. ...ttttt....'
STONE = '..ttt. .tTttt tTtttt tttttt tttttt .tttt.'
SOLE = 'S.s.s. ....... Sssss. sSssss sSssss .ssss. .sss.. .sSss. .ssss. ..ss..'
PALM = 'ss........ss sSs......sss .sSssssssss. ..ssssssss.. ...ssssss...'

colossus = {
    'hurl_rock': [speed((0, 6, 3), (0, 9, 4)), beam((0.5, 14.5), (8, 7), 1.6, 'u', tail=0.8), rock(9.5, 5.5, 5), marks('k... .kk. ..k. ..kk', 9, 5)],
    'seize': [grid('r.yyyyyy.r r.yssssy.r r.sxssxs.r rr.ssss.rr .rrrrrrrr.', dy=-4), grid(FIST.replace('..ss.ss.ss.. ', '').replace(' ...sssssss.. ...sssssss..', ''), dy=3, swap='st')],
    'stone_flesh': [grid(ARM, swap='it'), marks('k.... .k... .kk.. k..k.', 4, 4), marks('.k..k kk.k. ..kk.', 7, 9)],
    'earth_wave': [grid(WAVE, swap='fuywhb', dy=-1), cracks(13, 't')],
    'heavy_hands': [rock(7.5, 5, 4.3), marks('k.. .kk ..k', 7, 4), grid(PALM, dy=4)],
    'mountain_heart': [half(HEART, swap='rt'), half('.hhhh hhHHh hhhhh h.hh. ...h.', dy=-3), zigzag([(7, 7), (9, 9), (7, 10.5), (8, 13)], 'f', 0.4)],
    'crush': [rays(7.5, 12, 4, 8.5, 12, 'y', 0.5), cracks(12), beam((7.5, 0), (7.5, 5), 2.4, 't'), grid('.ttttttttt. tTTtTTtTTtt ttttttttttt ttxttxttxtt ttxttxttxtt .tt.tt.tt..', dx=1, dy=2)],
    'immovable': [half('.tttt tTTtt tTttt ttttt xxxtt txxtt ttttt ttttt txxxx ttttt .tttt'), blob({(7, 6), (8, 6), (7, 7), (8, 7), (7, 8), (8, 8), (6, 8), (9, 8)}, 't', 4), grid('nn.nnnn.nnnn', dy=6)],
    'stone_rain': [layer for x, y in ((-4, 0), (4, -2), (0, 4)) for layer in (beam((6 + x, 0), (6 + x, 5 + y), 0.4, 'h', level=2), beam((9 + x, 0), (9 + x, 5 + y), 0.4, 'h'), grid(STONE, dx=x, dy=y))],
    'thick_bones': [bone((4, 11.5), (11.5, 4), 1.9, 2.1), blob({(6, 8), (8, 8), (7, 9), (9, 7)}, 'b', 2)],
    'colossal_leap': [cracks(13), rays(7.5, 13, 5, 8, 10, 'y', 0), grid('...ssss..... ...sSss..... ...sSss..... ...sSsss.... ..ssSssssss. ..sSssssssss .sSsssssssss .ssssss,s,s,'), speed((1, 2, 3), (12, 2, 3), (12, 5, 3))],
    'quarry_eye': [grid(BOULDER.replace(',', 't')), grid('..qqqq.. .qqaaqq. qqaxxaqq .qqaaqq. ..qqqq..')],
    'great_throw': [arc(6, 12, 8.4, 185, 330, 0.7, 'h', thin=True), star(12, 11.5, 4.8, 2, 8, 'f'), grid('ll...... llaaas.. .laaAass ..aaaass .ll..s.. ll......', dx=-2, dy=-3)],
    'second_stomach': [grid('.ooo. oOooo oOooo oOooo ooooo ooooo .ooo. ..o.. ..b.. ..b.. .bbb. .b.b.', dx=x) for x in (-3, 4)],
    'stone_skin': [grid('.ssssstttt.. ssSssstttttt sSssssttTttt sssssstttttt sxxxssxxxttt ssaxssxytttt ssssssttt,tt ssssSStttttt sssssstt,ttt .sxxxxxxxtt. .ssssstttt.. ..ssssttt...')],
    'huge_strides': [grid(SOLE.replace('.......', '......'), dx=-4, dy=2), grid(SOLE.replace('.......', '......'), dx=3, dy=-2, flip=True)],
    'fissure': [grid('.tTttttttTt. tttttttttttt tTttttttTttt ttttTttttttt tttttttttttt tTttttttttTt tttttTtttttt tttttttttttt ttTttttttTtt tttttttttttt tttttTtttttt .tttttttttt.'), zigzag([(11.5, 1), (8, 4.5), (10, 7), (5, 10), (6.5, 12), (3, 14.5)], 'f', 1.1)],
    'avalanche_fury': [grid('t........... tt.......... tTt......... tTtt........ ttTtt....... tttTtt...... ttttTtt..... tttttTtt.... ttttttttt... tttttttttttt', dy=1), ball(5, 3.4, 1.8, 'h', False), ball(9, 6, 2.7, 'h', False), ball(12.6, 11, 1.9, 'h', False), blob({(8, 2), (12, 5), (13, 8)}, 'h', 4)],
    'great_boulder': [rock(7.5, 7.5, 6.9), marks('...k... ...kk.. ....k.. ..kkkk. .k...kk ......k', 5, 4), marks('k.. kk. .k.', 3, 10)],
    'living_mountain': [half('.....h ....hh ...hhh ...hth ..tttt .ttTtt .tTttt tttttt tttttt tttttt', dy=1), marks('y..y', 6, 8), marks('.n...... nNn...n. .n...nNn', 2, 11), marks('H.H .H.', 2, 3), marks('H.H .H.', 11, 2)],
    'mountainfall': [rays(7.5, 13, 3, 9, 14, 'f', 0.5, 4, 2), cracks(13), *[layer for x in (3, 12) for layer in (beam((x, 1), (x, 7), 1.3, 't'), grid('ttttt tTtTt ttttt txtxt .t.t.', dx=x - 7, dy=4))], beam((7.5, 0), (7.5, 5), 2.2, 'f'), rock(7.5, 4.8, 3), marks('k. kk .k', 8, 4)],
}

SLAB = '..tttt .tTttt tttttt tttttt .ttttt ..tttt'
RUNE_STONE = '.ttt. tTttt ttttt ttttt ttttt ttttt'
LITTLE_RUNES = 'Z.Z .Z. Z.Z', 'F.. .F. F..', '.N. NNN .N.', 'YY. .Y. .YY'

def rune_stones(*places):
    return [layer for (x, y), rune in zip(places, LITTLE_RUNES) for layer in (grid(RUNE_STONE, dx=x, dy=y), marks(rune, 6 + x, 7 + y))]

rune_guardian = {
    'fire_rune': [grid(FLAME, dy=-2), half(SLAB, dy=4), marks('..FF .F.. .F.. ..FF', 6, 10)],
    'ward_rune': [arc(7.5, 9, 6.6, 180, 360, 0.7, 'y'), half('iiii icCc iccc iccc .icc ..ii', dy=-1, swap='ca'), half(SLAB, dy=4), marks('Y.YY.Y .YYYY. ..YY.. ..YY..', 5, 10)],
    'carved_shield': [half(SHIELD, swap='cikI'), marks('..ZZ.. .Z..Z. Z....Z .Z..Z. ..ZZ.. .Z..Z. Z....Z', 5, 4)],
    'frost_rune': [group(beam((7.5, 11), (7.5, 0.6), 1.8, 'e', tip=0.5), beam((5, 11), (2.4, 3.5), 1.2, 'e', tip=0.5), beam((10, 11), (12.6, 3.5), 1.2, 'e', tip=0.5)), half(SLAB, dy=4), marks('E..E EEEE E..E E..E', 6, 10)],
    'third_rune': rune_stones((0, -4), (-3, 3), (4, 3)),
    'deep_carving': [half('tttttt tTtttt tttttt tttttt tttttt', dy=4), marks('ZZ..... ..ZZ... ....ZZ.', 3, 11), beam((8.5, 9.5), (11, 5.5), 0.9, 'i'), beam((11, 5.5), (13.5, 1.5), 1.2, 'w'), spark(6, 7, 'y'), blob({(9, 11), (4, 8)}, 'y', 4)],
    'rune_strike': [comet((0.5, 14.5), (9.5, 5.5), 4.2, 'z', 'a', 0.8), marks('H..H HH.H H.HH H..H', 8, 4)],
    'lasting_carving': [half('..tt .ttt tTtt tTtt tttt tTtt tttt tttt tttt tttt', dy=-1), marks('.ZZ. Z..Z .ZZ. .... Z.Z. .Z.Z', 6, 4), half('.nnnnn nnNnnn', dy=5), blob({(4, 9), (5, 10), (4, 10), (11, 6), (11, 7)}, 'n')],
    'mending_rune': [plus(3, 5, 'n'), plus(12, 4, 'n'), half('.rr. rRrr rrrr .rrr ..rr ...r', dy=-3), half(SLAB, dy=4), marks('.NN. N..N N..N .NN.', 6, 10)],
    'stone_oath': [grid(HAND), marks('..ZZ.. .Z..Z. ..ZZ.. .Z..Z.', 5, 8)],
    'shatter_runes': [group(star(7.5, 7.5, 8.4, 3.4, 9, 'f'), star(7.5, 7.5, 5.4, 2.6, 9, 'y', 0.5)), grid('ttt. tTtt tttt ttt. tt.. t...', dx=-3, dy=-2), grid('..tt .ttt tttt tttt .ttt', dx=4, dy=-2), grid('...t. .ttt. ttttt .tttt', dx=1, dy=4), marks('Z ZZ Z', 5, 5), marks('.Z ZZ', 11, 6), marks('ZZ .Z', 8, 11)],
    'wide_circle': [arc(7.5, 7.5, 6, 0, 360, 0.8, 'z'), marks('ZZ ZZ', 7, 7), blob({(7, 3), (8, 3), (6, 4), (7, 4), (8, 4), (9, 4), (7, 12), (8, 12), (6, 11), (7, 11), (8, 11), (9, 11), (3, 7), (3, 8), (4, 6), (4, 7), (4, 8), (4, 9), (12, 7), (12, 8), (11, 6), (11, 7), (11, 8), (11, 9)}, 'y', 4)],
    'thunder_rune': [zigzag([(10, 0.5), (5.5, 5), (9.5, 5.5), (6.5, 10.5)], 'y', 1.1), half(SLAB, dy=4), marks('.YYY .Y.. ..Y. YYY.', 6, 10), blob({(3, 7), (12, 8)}, 'y', 4)],
    'fourth_rune': rune_stones((-3, -4), (4, -4), (-3, 3), (4, 3)),
    'rune_armor': [half(BREAST), marks('Z.ZZ.Z ZZZZZZ ..ZZ.. ..ZZ.. ..ZZ..', 5, 6)],
    'ancestral_wisdom': [half('..hhhh .hsssS hhssss hhhhss hsaxss hsssss hhhsss hhhhhh hhHhxx .hhHhh ..hhHh ...hhh')],
    'anchor_rune': [grid('...vv... ..v..v.. ...vv... .vvvvvv. ...vv... v..vv..v vv.vv.vv .vvvvvv. ...vv...', dy=-3), half(SLAB, dy=4), marks('V..V .VV. .VV. V..V', 6, 10)],
    'master_carver': [beam((13, 13.5), (5, 4.5), 0.8, 'w'), beam((2.4, 7), (7.2, 2), 1.9, 'i'), beam((2.5, 13.5), (6, 9.5), 1.2, 'w'), beam((6, 9.5), (12.5, 2), 1, 'g', tip=0.15)],
    'ancestors_hammer': [rays(7.5, 11, 3, 8, 12, 'y', 0.5), beam((7.5, 7), (7.5, 0.6), 0.8, 'z'), half('zzzzz zZZzz zZzzz zzzzz zzzzz', dy=3), marks('H..H .HH. H..H', 6, 9)],
    'unbroken_rune': [beam((2.5, 1.5), (6, 5.5), 0.6, 'g'), beam((12.5, 1.5), (9, 5.5), 0.6, 'g'), ball(7.5, 9.3, 4.9, 'g', False), disk(7.5, 9.3, 3.5, 'k', 2), marks('.ZZ. Z..Z .ZZ. Z..Z', 6, 7)],
    'citadel_of_runes': [rays(7.5, 4, 3, 6.5, 10, 'z', 0.5, 3), half('t.tt tttt tTtt tTtt tttt tTtt tttt tTtt tttt tttt tttt tttt'), *[grid('t.tt tttt tTtt tTtt tttt tttt tTtt tttt tttt', dx=x, dy=3) for x in (-5, 5)], marks('Z..Z ZZ.Z Z.ZZ Z..Z', 6, 5), marks('YY .Y YY', 2, 9), marks('Y. YY Y.', 12, 9), marks('.xx. xxxx xxxx', 6, 11)],
}


moon_dancer = {
    'twin_cuts': [slash((1.5, 1.5), (13.5, 13.5), 2.4, 1.6, 'e'), slash((13.5, 1.5), (1.5, 13.5), -2.4, 1.6, 'h'), spark(7, 10, 'y', 2)],
    'crescent_step': [arc(9, 7.5, 6.6, 100, 260, 1.4, 'h'), grid(RUNNER, dx=2)],
    'silver_grace': [arc(7, 9, 5.5, 40, 140, 0.5, 'e'), grid('..........hh. .........vhHh ........vvhHh ......hvvhhHh ....hhHhhhhh. ..hhHHhhhhhh. .hHHhhhh..hh. hhhhhh.....h. ...........h.', dy=-2), spark(4, 3, 'y')],
    'waning_cut': [arc(7.5, 7.5, 5.9, 20, 330, 1.4, 'h', thin=True), moon(7.5, 7.5, 3, 'q', 1.6, -1, 2.6), blob({(13, 4), (12, 3), (13, 6)}, 'v', 4)],
    'moon_blood': [moon(6.4, 7.5, 5.9, 'r', 3, -1.8, 4.9), grid('.r. .r. rRr rrr rrr', dx=4)],
    'second_blade': [sword((4.5, 14), (4.5, 1), 1.1, 'v', 'm', 'k', 2), sword((10.5, 14), (10.5, 1), 1.1, 'h', 'g', 'l', 2)],
    'moonbeam': [beam((4, 4), (14.5, 14.5), 3.4, 'e', level=2), beam((4, 4), (14.5, 14.5), 1.6, 'h', level=4), ball(4.5, 4.5, 3.6, 'q')],
    'long_dance': [path([(5.5, 3), (9, 1.8), (13, 3), (12.5, 5.8), (8, 6.4), (4, 7.2), (3.5, 10), (8, 10.4), (12, 11), (11, 13.6), (7, 13.6)], 0.8, 'v'), beam((1, 7), (5.5, 2.5), 0.6, 'g')],
    'veil_of_stars': [half('....mm ..mmmm .mmmMm .mmxxx .mxxxx mmxxxx mMmxxx mMmmmm mMmmmm mmmmmm mmmmmm .mmmmm'), blob({(3, 9), (5, 11), (10, 10), (12, 8), (8, 12), (11, 13), (4, 13)}, 'h', 4)],
    'sharp_rhythm': [beam((9.5, 11), (9.5, 0.8), 0.9, 'i', tip=0.15), path([(10.5, 2), (13, 4), (12.5, 7)], 0.7, 'v'), group(ball(6.8, 11.5, 2.7, 'v'))],
    'whirling_moon': [ball(7.5, 7.5, 3, 'q'), arc(5, 7.5, 6, 200, 320, 1, 'h', thin=True), arc(10, 7.5, 6, 20, 140, 1, 'h', thin=True)],
    'light_foot': [grid('.........hhh .......hhhHh .....hhhHHh. ....hhhHhhh. ...hhhHhhh.. ..hhhHhhhh.. ..hhHhhhh... ..hHhhhh.... ..Hhhh...... .H.......... h...........')],
    'hundred_cuts': [slash((x + 4, y), (x, y + 6), 0.6, 1, n) for y, n in ((1.2, 'h'), (8.2, 'e')) for x in (1, 5.4, 9.8)],
    'moonlit_edge': [moon(6.3, 7.5, 5.7, 'q', 3, -0.6, 4.7), sword((10.5, 14.5), (10.5, 1), 1.1, 'i', 'v', 'k', 2.2), spark(10, 4, 'h', 2)],
    'silver_tide': [grid(WAVE, swap='fiyehh', dy=1), ball(11.6, 3.6, 2.4, 'q')],
    'quick_wrists': [arc(7.5, 6, 6.6, 145, 215, 0.6, 'h'), arc(7.5, 6, 6.6, -35, 35, 0.6, 'h'), grid('..s.ss.s.. ..s.sS.s.. .ss.sS.ss. .sS.sS.sS. .sSssSssSs .ssssssss. ..ssssss.. ...ssss... ..gggggg.. ..gGgggg.. ...ssss... ...ssss...')],
    'eclipse': [group(rays(7.5, 7.5, 5, 7.6, 16, 'v', 0, 4, 1.2), disk(7.5, 7.5, 6, 'h', 4)), disk(8.3, 8.3, 4.7, 'k', 1)],
    'full_moon': [ball(7.5, 7.5, 6, 'q', False), marks('.bb..... bbb...b. .b....bb ........ ...bb... ..bbbb.. ...bb...', 4, 4)],
    'starlit_step': [spark(2, 12, 'e'), spark(4, 7, 'h'), beam((0.5, 14), (7, 10), 1, 'e', tail=0.8), beam((0, 10), (6, 5.5), 0.9, 'h', tail=0.8), grid(BOOT, dx=3, swap='li'), marks('.Y. YYY .Y.', 9, 3)],
    'last_dance': [path([(12, 5), (13, 2)], 0.8, 'v'), path([(10, 5), (10, 1.5)], 0.8, 'j'), half('h..... hhhh.. hHhhhh hxxxhh hhxxhh .hhhhh ..hhh.', dy=2, swap='hi'), blob({(7, 7), (8, 7)}, 'v', 4)],
    'dance_of_the_full_moon': [ball(7.5, 7.5, 6.8, 'q', False), marks('bb bb', 10, 4), grid('.....kk..... .....kk..... i..kkkk...i. .ikk.kkkki.. ..i..kk..... ....kkkk.... ...kk..kk... ..kk....k... .k......kk..', dy=1)],
}

TOTEM = 'wwww wWww wyxw wwww wwwx wxxb wwww rrrr wWww wyxw wwww wxbx wwww'
SMALL_TOTEM = 'ww Ww yw ww wx rr Ww yw wx ww'
GHOST = '.zzz zZZz zxxz zxxz zzzz zzxx zzxx .zzz'

totem_shaman = {
    'healing_totem': [plus(2, 5, 'n'), plus(13, 5, 'n'), plus(13, 11, 'n'), plus(2, 11, 'n'), half(TOTEM, dy=1, swap='rn'), grid('.nn..nn. nNnnnNnn ..nnnn..', dy=-6)],
    'storm_totem': [zigzag([(2, 1), (3.5, 4.5), (0.8, 6.5), (2.5, 12)], 'y', 0.7), zigzag([(13, 1), (11.5, 4.5), (14.2, 6.5), (12.5, 12)], 'y', 0.7), half(TOTEM, dy=1, swap='waWArhyh')],
    'sturdy_carving': [half('.wwww wWwww wwwww iiiii wyyxw wwyxw wwwww wwwwx iiiii wxxxx wxbxb .wwww'), blob({(3, 5), (12, 5), (3, 10), (12, 10)}, 'g', 4)],
    'war_totem': [beam((1.5, 14), (3.5, 1), 0.6, 'l'), beam((13.5, 14), (11.5, 1), 0.6, 'l'), grid('.ii iIi iIi iii .ii', dx=-6, dy=-3), grid('ii. iIi iIi iii ii.', dx=7, dy=-3), half(TOTEM, dy=1, swap='wrryWR')],
    'third_totem': [half(SMALL_TOTEM, dx=x, dy=y, swap=s) for x, y, s in ((-5, 1, 'waWAryyh'), (0, -1, ''), (5, 1, 'wdWD'))],
    'spirit_skin': [half(TORSO, swap='sd'), marks('Z....Z .Z..Z. ..ZZ.. ...... Z.ZZ.Z .Z..Z.', 5, 6)],
    'call_lightning': [beam((7.5, 14.5), (7.5, 6), 0.8, 'w'), blob({(5, 7), (6, 8), (10, 7), (9, 8), (5, 6), (10, 6)}, 'w'), zigzag([(1.5, 0.5), (4.5, 1.5), (3, 3.5), (7, 5)], 'y', 0.7), zigzag([(13.5, 0.5), (10.5, 1.5), (12, 3.5), (8, 5)], 'y', 0.7), ball(7.5, 5.5, 2, 'z'), blob({(9, 10), (10, 11), (10, 12)}, 'r'), blob({(5, 10), (5, 11)}, 'h')],
    'louder_spirits': [arc(7.5, 8, 6.8, -40, 40, 0.6, 'y'), arc(7.5, 8, 6.8, 140, 220, 0.6, 'y'), half('.www wWWw wrrw wyxw wwww wxxx wxxx wxxx wxxx wwww .www')],
    'earth_totem': [half(TOTEM, swap='wtrn'), group(*[beam((x, 14), (a, b), 1.3, 'w', tip=0.7) for x, a, b in ((1.5, 3.5, 5), (13.5, 11.5, 5), (4, 6, 9), (11, 9, 9))]), cracks(13, 'w')],
    'ancestors_favor': [grid(PALM, dy=4, swap='sz'), group(beam((7.5, 1), (7.5, 8.4), 1.3, 'n'), beam((3.8, 4.7), (11.2, 4.7), 1.3, 'n')), marks('NN NN', 6, 2)],
    'spirit_pulse': [arc(7.5, 7.5, 6.6, 0, 360, 0.55, 'z'), arc(7.5, 7.5, 4.4, 0, 360, 0.5, 'z', 4), half(SMALL_TOTEM)],
    'wide_song': [beam((2, 13.5), (9, 6.5), 1.3, 'b'), marks('x', 4, 11), marks('x', 6, 9), marks('x', 8, 7), arc(8, 7.5, 4, 280, 350, 0.5, 'y'), arc(8, 7.5, 6.4, 275, 355, 0.5, 'y')],
    'fire_totem': [grid(FLAME, dy=-2), half(TOTEM.split(' ', 2)[2], dy=2, swap='wkWKrfbf')],
    'fourth_totem': [half('www Www yxw wwx rrr wxx', dx=x, dy=y, swap=s) for (x, y), s in zip(((-4, -4), (4, -4), (-4, 4), (4, 4)), ('', 'waWAryyh', 'wdWD', 'wrWRrg'))],
    'ancestral_howl': [half(GHOST, dx=x, dy=y, swap=s) for x, y, s in ((-3, -3, 'za'), (3, -3, 'ze'), (0, 2, ''))],
    'deep_trance': [half('.ddddd ddDddd dDdddd dddddz ddddzz ddddzz dxxxdz ddxxdd dddddd ddhddd .dhxxx ..dddd')],
    'wind_totem': [half(WINGS), half(SMALL_TOTEM, dy=1, swap='rz')],
    'thunder_voice': [zigzag([(3, 0.5), (1.5, 3), (4, 3.5), (3, 6)], 'y', 0.5), zigzag([(12, 0.5), (13.5, 3), (11, 3.5), (12, 6)], 'y', 0.5), half('..qqqq qqqqqq rqqqqq rrrrrr wrwwrw wwrwwr wWwrww wwrwwr rrrrrr ..rrrr', dy=2)],
    'ancestors_shield': [half('...ll .lwww lwWww lwrrw lwyxw lwwww lwwwx lwwww lwxxx lwbxb .lwww ...ll'), blob({(3, 12), (2, 13), (3, 13)}, 'r'), blob({(12, 12), (13, 13), (12, 13)}, 'z')],
    'elder_shaman': [grid('r..z..z..r rr.zZZz.rr .rrzZZzrr.', dy=-5), half('.wwwww dddddd dDdddd dyxddd dddddd dddddx hddddd hhxxxx .hhhhh ..hhhh ...hhh', dy=2)],
    'council_of_ancestors': [*[half('ww Ww yw ww wx rr Ww yw wx ww ww', dx=x, dy=2, swap=s) for x, s in ((-5, 'waWAryyh'), (5, 'wrWRrg'))], half('.www wWww wyyw wyyw wwwx wxxx wbxb wwww rrrr zZzz wWww wyxw wwxx wwww'), spark(2, 2, 'z'), spark(13, 2, 'z')],
}

NOOSE = [path([(11, 1), (10, 5)], 0.8, 'q'), arc(7, 9.5, 4.3, 0, 360, 0.95, 'q')]
JAWS = 'ih.... iih.h. .iihih ..iiii kkkkgg kKkkkk'
SMALL_TRAP = 'h....h ih..hi .ihhi. .iiii. kkggkk'
MONSTER = 'b..... bb.... .bb... .bbddd ..dDdd .ddddd .dyydd .ddyxd .ddddd ..dddx ..dxbx ...ddd'

TRAP = '...iiiiii... .iiIIiiiiii. iIih.hh.hiii iih......hii ih........hi kkkkkggkkkkk ih..kggk..hi iih......hii iiih.hh.hiii .iiiiiiiiii. ...iiiiii...'

monster_hunter = {
    'mark_prey': [half(MONSTER), *[arc(7.5, 7.5, 6.8, a + 15, a + 75, 0.6, 'r', 4) for a in (0, 90, 180, 270)]],
    'snare_trap': NOOSE + [grid('.uu. uUuu uuuu .uu.', dx=3, dy=-3, swap='uq')],
    'hunters_notes': [half(OPEN_BOOK, dy=2, swap='vl'), beam((13.5, 1.5), (8, 9), 1.1, 'h', tip=0.5)],
    'silver_oil': [sword((2, 14), (13, 3), 1.3, 'h', 'i', 'l'), grid('..i.. ..i.. .iIi. iIiii iiiii .iii.', dx=-3, dy=-3), spark(12, 10, 'h', 2)],
    'steady_hands': [grid(TRAP, dy=2), marks('rr rr', 7, 9), grid('ssss sSss sSss .Sss .ss. .ss.', dx=1, dy=-4)],
    'tough_coat': [half('...uux .llluu lLllux lllLlx llxLlx lLxllx llxllx llxlLx ssxllx ..xllx ..lLlx ..lllx'), marks('ooo oOo', 4, 11), marks('nn Nn', 9, 6)],
    'heart_shot': [half(HEART), arrow((14.5, 0.8), (3, 12.3), 'i', 'y', 'w', 2.4)],
    'third_trap': [grid(SMALL_TRAP, dx=x, dy=y) for x, y in ((0, -4), (-4, 3), (4, 3))],
    'fire_trap': [grid(FLAME, dy=-3), half(JAWS, dy=4)],
    'weak_points': [beam((13.5, 13.5), (10, 10), 1.1, 'w'), disk(6.5, 6.5, 5.6, 'g'), disk(6.5, 6.5, 4.2, 'd', 3), marks('.D..D.. D..D..D .D..D.. D..D..D .D..D..', 3, 4), grid('.rr. rRrr rrrr .rr.', dx=-1, dy=-1), white((6, 6))],
    'venom_oil': [blob({(4, 13), (5, 13), (6, 13), (7, 13), (8, 13), (9, 13), (10, 13), (11, 13), (5, 14), (6, 14), (7, 14), (8, 14), (9, 14), (10, 14)}, 'p'), sword((7.5, 0.5), (7.5, 13), 1.4, 'p', 'k', 'l', 2.6), blob({(5, 8), (5, 9), (10, 7), (10, 10), (10, 11), (4, 11)}, 'p', 4)],
    'thick_oils': [half('..ll ..ll .hhh hggg hgGg hggg hggg hhhh', dx=-1, dy=-2), grid('..g.. ..g.. .gGg. ggGgg .ggg.', dx=3, dy=4)],
    'hunters_roll': [arc(5, 8.5, 5, 170, 330, 0.8, 'h', thin=True), grid('..uuu.. .uussu. .ussss. nnsss.. nNnnnll .nnnnll ..nnll.', dx=-2, dy=2), grid('.rrrr rrrrr rh.h. rh... ..... ..... rh... rh.h. rrrrr .rrrr', dx=5, flip=True)],
    'old_scars': [grid(ARM, swap='is'), *[beam((6.5 + i * 2.4, 6.5 + i * 0.6), (4.5 + i * 2.4, 11 + i * 0.6), 0.4, 'r', level=3) for i in range(3)]],
    'spike_trap': [group(*[beam((x, 13), (x, y), 1.5, 'i', tip=0.8) for x, y in ((2.5, 5), (7.5, 0.8), (12.5, 5))]), group(*[beam((x, 13), (x, y), 1.3, 'i', tip=0.8) for x, y in ((5, 6), (10, 6))]), half('wwwwww wWwwww', dy=5), blob({(7, 1), (7, 2)}, 'r', 4)],
    'practiced_hands': [grid(HAND.replace('S', 'L').replace('s', 'l')), marks('gggggggg', 4, 12)],
    'finish_prey': [half(MONSTER, dy=2), sword((7.5, 0.5), (7.5, 9), 1.1, 'i', 'g', 'l')],
    'fourth_trap': [grid(SMALL_TRAP, dx=x, dy=y) for x in (-4, 4) for y in (-4, 3)],
    'fire_oil': [grid(FLAME, dy=-1), sword((7.5, 14.5), (7.5, 1.5), 1.2, 'h', 'g', 'l')],
    'legend_of_the_hunt': [half('...www ..wWww .wwwww .wwwww .wwwww .wwwww .wwwww ..wwww ...www ....ww', dy=1), half(MONSTER.replace('d', 'u').replace('D', 'U'))],
    'great_hunt': [disk(7.5, 7, 6.6, 'q', 4), sword((1.5, 1), (13, 14), 0.9, 'i', 'g', 'l'), sword((13.5, 1), (2, 14), 0.9, 'i', 'g', 'l'), half(MONSTER, dy=1, swap='drDRbkBK')],
}

ALL = {name: layers for group in (warrior, knight, archer, ranger, assassin, mage, sorcerer, paladin, cleric, druid, engineer, necromancer, plague_alchemist, beast_master,
                                                   colossus, rune_guardian, moon_dancer, totem_shaman, monster_hunter) for name, layers in group.items()}
