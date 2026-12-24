"""The picture of each skill, as layers from the back to the front. The pieces they are made of are in skill_icons.py."""
from skill_icons import arc, arrow, ball, beam, blob, comet, cracks, disk, grid, group, half, net, path, plus, rays, spark, speed, star, sword, white, zigzag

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

FIGURE = '..mm.. .mMmm. .mMmm. ..mm.. ...... .mmmm. mMmmmm mMmmmm m.mm.m ..mm.. .mm.mm .mm.mm'

OPEN_BOOK = '.vvvvv vqqqqq vqxxq, vqqqq, vqxxq, vqqqq, vvqqq, ..vvvv'

WINGS = 'h...... hhh.... hHhhh.. hhHhhh. .hhHhhh hhhHhhh .hhhhhh ..hhhhh .hhhhh. ..hhh.. ...h...'

warrior = {
    'power_strike': [star(11, 4, 5.4, 1.8, 8, 'y'), sword((2, 13.5), (11.5, 4), 1.25)],
    'whirlwind': [arc(7.5, 7.5, 6.2, 190, 330, 0.9, 'h', thin=True), arc(7.5, 7.5, 6.2, 10, 150, 0.9, 'h', thin=True), beam((4, 11.5), (10.5, 5), 0.6, 'w'), grid('.iii.. iIiii. iIiiii iiiiii ..iiii ...ii.', dx=1, dy=-2)],
    'battle_hardened': [half(HEART), beam((2, 9.5), (13, 5.5), 1.1, 'b'), blob({(6, 8), (9, 7)}, 'r', 2)],
    'earthshaker': [cracks(), rays(7.5, 11, 3.5, 6.5, 8, 'y', 0.5), grid(FIST.replace('...sssssss.. ...sssssss..', ''), dy=-1, down=True)],
    'berserker_blood': [grid(DROP), white((5, 8), (5, 9))],
    'iron_skin': [grid('..iii....... .iiIii...... .iIiii...... .iiiii...... ..iii....... .iiii..iii.. .iIi..iiiii. .iIiiiiIiiii .iiiIIIiiiii .iiiiiiiiiii ..iiiiiiiiii ....iiiiiii.')],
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
    'fleet_shadow': [speed((0, 4, 4), (0, 7, 3), (0, 11, 4), name='v'), grid('......vv.. .....vVvv. ..vvvvv... .vv.vVvvvv ....vVv..v ...vvvv... .vvv..vv.. vv....vv.. ......vv.. .......vv.', dx=1)],
    'garrote': [path([(3, 4), (4, 10), (7.5, 12.5), (11, 10), (12, 4)], 0.42, 'h', 4), beam((1, 5), (5, 1.5), 1.1, 'w'), beam((10, 1.5), (14, 5), 1.1, 'w')],
    'vital_points': [half('...sss ...sss ....ss .sssss ssssss ssssss s.ssss s.ssss s.ssss ..ssss ..ssss'), blob({(7, 3), (8, 7), (9, 7), (8, 8), (9, 8), (6, 11)}, 'r', 4)],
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
    'celerity': [half('.gggg .hhhh .hyyy ..hyy ...hy ...hh ..hhh .hhyy .hyyy .gggg', dx=2), speed((0, 4, 4), (1, 7, 4), (0, 10, 4), name='z')],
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
    'flame_wave': [grid('.....ff..... ...ffffff... ..ffyyyfff.. .ffyyfffyff. .ffyyf...ff. .ffyyff...f. fffhyyff.... ffyhhyyfffff fyyhhhyyyyff fyyyhhhhyyyf ffffffffffff', dx=0, dy=0)],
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

ALL = {name: layers for group in (warrior, knight, archer, ranger, assassin, mage, sorcerer, paladin, cleric, druid, engineer) for name, layers in group.items()}
