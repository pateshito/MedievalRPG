"""What the weapons are called and what is told of them, in Spanish and English. tools/arsenal_data.py puts it in the language files."""
import json
import pathlib

LANG = pathlib.Path("src/main/resources/assets/medievalrpg/lang")

KIND = {"dagger": ("Daga", "Dagger"), "rapier": ("Estoque", "Rapier"), "katana": ("Katana", "Katana"), "scimitar": ("Cimitarra", "Scimitar"), "greatsword": ("Mandoble", "Greatsword"),
        "battleaxe": ("Hacha de guerra", "Battleaxe"), "warhammer": ("Martillo de guerra", "Warhammer"), "spear": ("Lanza", "Spear"), "halberd": ("Alabarda", "Halberd"),
        "scythe": ("Guadaña", "Scythe"), "quarterstaff": ("Bastón", "Quarterstaff"), "longbow": ("Arco largo", "Longbow"), "shortbow": ("Arco corto", "Shortbow"),
        "heavy_crossbow": ("Ballesta pesada", "Heavy Crossbow"), "throwing_knife": ("Cuchillo arrojadizo", "Throwing Knife"), "throwing_axe": ("Hacha arrojadiza", "Throwing Axe"),
        "sword": ("Espada", "Sword"), "axe": ("Hacha", "Axe")}
MAKE = {"wooden": ("madera", "Wooden"), "stone": ("piedra", "Stone"), "copper": ("cobre", "Copper"), "bronze": ("bronce", "Bronze"), "iron": ("hierro", "Iron"), "silver": ("plata", "Silver"),
        "steel": ("acero", "Steel"), "golden": ("oro", "Golden"), "diamond": ("diamante", "Diamond"), "mithril": ("mithril", "Mithril"), "netherite": ("netherita", "Netherite")}

# The part of each that is made of metal.
HEAD = {"dagger": ("Hoja de daga", "Dagger Blade"), "rapier": ("Hoja de estoque", "Rapier Blade"), "katana": ("Hoja de katana", "Katana Blade"), "scimitar": ("Hoja de cimitarra", "Scimitar Blade"),
        "greatsword": ("Hoja de mandoble", "Greatsword Blade"), "battleaxe": ("Cabeza de hacha de guerra", "Battleaxe Head"), "warhammer": ("Cabeza de martillo de guerra", "Warhammer Head"),
        "spear": ("Punta de lanza", "Spearhead"), "halberd": ("Cabeza de alabarda", "Halberd Head"), "scythe": ("Hoja de guadaña", "Scythe Blade"), "quarterstaff": ("Conteras de bastón", "Quarterstaff Caps"),
        "longbow": ("Palas de arco largo", "Longbow Limbs"), "shortbow": ("Palas de arco corto", "Shortbow Limbs"), "heavy_crossbow": ("Palas de ballesta pesada", "Heavy Crossbow Limbs"),
        "throwing_knife": ("Hojas de cuchillo arrojadizo", "Throwing Knife Blades"), "throwing_axe": ("Cabezas de hacha arrojadiza", "Throwing Axe Heads")}

DOES = {
    "dagger": ("Por la espalda hace el doble de daño.", "Strikes twice as hard from behind."),
    "rapier": ("Atraviesa la mitad de la armadura.", "Goes through half of the armour."),
    "katana": ("El primer golpe tras 3 segundos sin atacar hace un 50 % más de daño.", "The first blow after 3 seconds without attacking deals 50% more damage."),
    "scimitar": ("Sus cortes hacen sangrar.", "Its cuts bleed."),
    "greatsword": ("Corta de lado a lado a todos los que tengas delante.", "Cuts from side to side through all in front of you."),
    "battleaxe": ("Aparta los escudos y agrieta la armadura con cada golpe. También tala.", "Knocks shields aside and cracks armour a little more with each blow. It also fells trees."),
    "warhammer": ("Un golpe completo aturde un segundo. Los jefes aguantan.", "A full blow stuns for a second. Bosses stand it."),
    "spear": ("La de más alcance, y atraviesa a los que estén en fila. Si vas montado, o tu enemigo lo va, hace un 40 % más de daño.", "The longest reach, and goes through all in a row. Deals 40% more damage if you or your enemy are mounted."),
    "halberd": ("Mucho alcance: primero cae desde arriba y luego pincha. Derriba a los jinetes.", "Long reach: first it falls from above, then it stabs. Brings riders down."),
    "scythe": ("Siega a todos los enemigos que tengas alrededor.", "Reaps every enemy around you."),
    "quarterstaff": ("Empuja a cada golpe. Con el clic derecho paras más de la mitad del daño que venga de frente.", "Each blow pushes back. Right click stops more than half of the damage from the front."),
    "longbow": ("Tarda más en tensarse, pero dispara más lejos y más fuerte.", "Takes longer to draw, but shoots further and harder."),
    "shortbow": ("Se tensa en medio segundo.", "Drawn in half a second."),
    "heavy_crossbow": ("El virote atraviesa a un enemigo y sigue. Necesita un respiro entre disparos.", "The bolt goes through one enemy and on. It needs a breather between shots."),
    "throwing_knife": ("Clic derecho para lanzarlo. Se recupera donde caiga.", "Right click to throw it. Pick it up where it falls."),
    "throwing_axe": ("Clic derecho para lanzarla. Vuela menos y pega mucho más. Se recupera donde caiga.", "Right click to throw it. Flies less far and hits much harder. Pick it up where it falls."),
}

# Name, what it does and where it comes from, first in Spanish and then in English.
RELIC = {
    "widow_kiss": (("Beso de la viuda", "Envenena, y cada golpe hace más fuerte el veneno.", "En el tesoro de una fortaleza de elfos oscuros."),
                   ("Widow's Kiss", "Poisons, and each blow makes the poison stronger.", "In the treasure of a dark elf stronghold.")),
    "pilferer": (("La Ratera", "A veces le saca monedas del bolsillo a quien golpea.", "En el tesoro de una fortaleza goblin."),
                 ("The Pilferer", "Now and then it picks coins from the pocket of whoever it hits.", "In the treasure of a goblin stronghold.")),
    "shadowstep": (("Paso de sombra", "Clic derecho: desapareces 5 segundos y corres más. El golpe que des entonces hace el doble de daño.", "En los cofres de la sede del gremio de mercaderes."),
                   ("Shadowstep", "Right click: you vanish for 5 seconds and run faster. Your next blow then deals twice the damage.", "In the chests of the merchants' guild hall.")),
    "plague_needle": (("Aguja de la peste", "Envenena. Si el enemigo muere, el veneno pasa a los que tenga cerca.", "En el tesoro de una fortaleza de hombres rata."),
                      ("Plague Needle", "Poisons. If the enemy dies, the poison spreads to those nearby.", "In the treasure of a ratman stronghold.")),
    "swordfish": (("Pez espada", "Hace un 60 % más de daño a quien esté mojado. En la mano, nadas como un delfín.", "Pescando, muy de vez en cuando."),
                  ("Swordfish", "Deals 60% more damage to anyone who is wet. In your hand, you swim like a dolphin.", "Fishing, once in a long while.")),
    "ender_fang": (("Colmillo del End", "Clic derecho: apareces detrás del enemigo al que miras, hasta a 14 bloques.", "En los cofres de las ciudades del End."),
                   ("Ender Fang", "Right click: you appear behind the enemy you look at, up to 14 blocks away.", "In the chests of end cities.")),
    "echo_blade": (("Hoja del eco", "Cada golpe se repite solo un segundo después, con la mitad de fuerza.", "En los cofres de una ciudad antigua."),
                   ("Echo Blade", "Each blow repeats itself a second later, half as hard.", "In the chests of an ancient city.")),
    "hellbrand": (("Tizón infernal", "Prende fuego, y hace un 30 % más de daño a quien ya arde.", "En el tesoro de una fortaleza de demonios."),
                  ("Hellbrand", "Sets on fire, and deals 30% more damage to those already burning.", "In the treasure of a demon stronghold.")),
    "dawnblade": (("Filo del alba", "De día hace un 40 % más de daño. Quema a los no muertos.", "En los cofres de una pirámide del desierto."),
                  ("Dawnblade", "Deals 40% more damage by day. Burns the undead.", "In the chests of a desert pyramid.")),
    "leafblade": (("Hoja de otoño", "Cada enemigo que cae te cura dos corazones y deja una flor.", "La venden en los mercados de los elfos."),
                  ("Autumn Leaf", "Each enemy that falls heals you two hearts and leaves a flower.", "Sold in elven markets.")),
    "blood_oath": (("Juramento de sangre", "Te cura una parte del daño que haces.", "A veces la lleva un evocador."),
                   ("Blood Oath", "Heals you for a part of the damage you deal.", "Sometimes carried by an evoker.")),
    "pupil": (("Acero aprendiz", "Aprende contigo: cada 20 enemigos vencidos hace medio punto más de daño.", "Regalo por llegar al nivel 10."),
              ("Pupil Steel", "It learns with you: half a point more damage for every 20 enemies defeated.", "A gift for reaching level 10.")),
    "oathkeeper": (("Guardajuramentos", "Un 10 % más de daño por cada aliado, mascota o vecino que tengas cerca, hasta un 50 %.", "La venden en los cuarteles de las aldeas."),
                   ("Oathkeeper", "10% more damage for each ally, pet or villager near you, up to 50%.", "Sold in village barracks.")),
    "glacier": (("Glaciar", "Ralentiza, y el cuarto golpe congela al enemigo.", "En el tesoro de un dragón de hielo."),
                ("Glacier", "Slows, and the fourth blow freezes the enemy.", "In the hoard of an ice dragon.")),
    "dragonbane": (("Matadragones", "El doble de daño a los dragones y un 35 % más a todo lo que sea enorme.", "Recompensa por matar a un dragón."),
                   ("Dragonbane", "Twice the damage to dragons and 35% more to anything huge.", "A reward for slaying a dragon.")),
    "skullsplitter": (("Partecráneos", "Cuanta menos vida te queda, más daño hace: hasta un 80 % más.", "En el tesoro de una fortaleza orca."),
                      ("Skullsplitter", "The less health you have left, the harder it hits: up to 80% more.", "In the treasure of an orc stronghold.")),
    "gilded_cleaver": (("Tajadora dorada", "Los enemigos que mata sueltan pepitas de oro.", "Cambiando oro con los piglins."),
                       ("Gilded Cleaver", "The enemies it kills drop gold nuggets.", "Bartering with piglins.")),
    "gallows_axe": (("Hacha del verdugo", "Remata a quien le quede menos de una quinta parte de la vida. Los jefes no cuentan.", "A veces la lleva un vindicador."),
                    ("Gallows Axe", "Finishes off anyone with less than a fifth of their health. Bosses do not count.", "Sometimes carried by a vindicator.")),
    "mountain_heart": (("Corazón de la montaña", "Un golpe completo levanta una onda que alcanza a todos los enemigos de alrededor.", "La venden en las herrerías de los enanos."),
                       ("Heart of the Mountain", "A full blow raises a shock wave that hits every enemy around.", "Sold in dwarven smithies.")),
    "tree_trunk": (("Tronco arrancado", "Un golpe completo manda al enemigo por los aires.", "En el tesoro de una aldea de gigantes."),
                   ("Uprooted Trunk", "A full blow sends the enemy flying.", "In the treasure of a giant village.")),
    "troll_femur": (("Fémur de trol", "Cada golpe te hace regenerar vida unos segundos.", "En el tesoro de una fortaleza de trols."),
                    ("Troll Femur", "Each blow makes you regenerate health for a few seconds.", "In the treasure of a troll stronghold.")),
    "fallen_star": (("Estrella caída", "Cuanto más alto caes al golpear, más daño hace. En la mano, las caídas no te hieren. Prende fuego.", "En el cofre de un portal en ruinas."),
                    ("Fallen Star", "The further you fall as you strike, the harder it hits. In your hand, falls do not hurt you. Sets on fire.", "In the chest of a ruined portal.")),
    "fang_spear": (("Lanza de colmillos", "Al golpear corres más. Si golpeas a la carrera, el enemigo sangra.", "En el tesoro de una aldea del pueblo bestia."),
                   ("Fang Spear", "You run faster after a blow. If you strike at a run, the enemy bleeds.", "In the treasure of a beastfolk village.")),
    "dragonfang": (("Colmillo de dragón", "Clic derecho: una línea de fuego que quema a los enemigos y a nada más.", "En el tesoro de un dragón de fuego."),
                   ("Dragonfang", "Right click: a line of fire that burns your enemies and nothing else.", "In the hoard of a fire dragon.")),
    "coral_spear": (("Lanza de coral", "Un 50 % más de daño en el agua o bajo la lluvia. Atrae al enemigo hacia ti.", "En el tesoro de una fortaleza de hombres lagarto."),
                    ("Coral Spear", "50% more damage in water or rain. Pulls the enemy towards you.", "In the treasure of a lizardman stronghold.")),
    "forgotten_spear": (("Lanza olvidada", "Atraviesa a todos los enemigos que haya en línea, hasta a 7 bloques.", "Excavando con el pincel en unas ruinas del camino."),
                        ("Forgotten Spear", "Goes through every enemy in line, up to 7 blocks away.", "Digging with a brush in trail ruins.")),
    "steam_halberd": (("Alabarda de vapor", "Cada cuarto golpe suelta un chorro de vapor que hiere y empuja a los de alrededor.", "Se fabrica con una alabarda de acero, engranajes y una caldera."),
                      ("Steam Halberd", "Every fourth blow lets out a blast of steam that hurts and pushes those around.", "Crafted with a steel halberd, gears and a boiler.")),
    "gale_glaive": (("Guja del vendaval", "Clic derecho: el viento te lanza hacia delante y golpeas a quien pille.", "En las cámaras siniestras de una sala de desafíos."),
                    ("Gale Glaive", "Right click: the wind throws you forward and you strike whoever is in the way.", "In the ominous vaults of a trial chamber.")),
    "liberator": (("Libertadora", "Un 40 % más de daño a quien tenga más vida que tú.", "Recompensa por liberar una aldea."),
                  ("Liberator", "40% more damage to anyone with more health than you.", "A reward for freeing a village.")),
    "soul_scythe": (("Segadora de almas", "Guarda el alma de cada enemigo vencido. Con cinco, el siguiente golpe las suelta contra los de alrededor y te cura.", "En el tesoro de una fortaleza de no muertos."),
                    ("Soul Reaper", "Keeps the soul of each enemy defeated. With five, the next blow lets them loose on those around and heals you.", "In the treasure of an undead stronghold.")),
    "harvest_moon": (("Luna de cosecha", "De noche hace un 35 % más de daño. Los enemigos que caen dan de comer.", "Regalo por celebrar un banquete en tu propia aldea."),
                     ("Harvest Moon", "Deals 35% more damage at night. The enemies that fall feed you.", "A gift for holding a feast in your own village.")),
    "blaze_staff": (("Vara ígnea", "Clic derecho: tres llamas que queman a los enemigos y no a los bloques. Al golpear, prende.", "A veces la suelta un blaze."),
                    ("Blazing Staff", "Right click: three flames that burn enemies and not blocks. Its blows set on fire.", "Sometimes dropped by a blaze.")),
    "archmage_staff": (("Bastón del archimago", "Cada golpe te devuelve maná.", "En los cofres de la sede del gremio de magos."),
                       ("Archmage's Staff", "Each blow gives you back mana.", "In the chests of the mages' guild hall.")),
    "thorn_staff": (("Bastón de espinas", "Quien te golpea mientras lo llevas se pincha y se queda enredado.", "Se fabrica con un bastón de plata, rosales y bayas dulces."),
                    ("Staff of Thorns", "Whoever hits you while you hold it gets pricked and tangled up.", "Crafted with a silver quarterstaff, rose bushes and sweet berries.")),
    "moonbow": (("Arco lunar", "Las flechas se curvan solas hacia el enemigo.", "En el tesoro de una aldea de elfos."),
                ("Moonbow", "Its arrows bend towards the enemy by themselves.", "In the treasure of an elven village.")),
    "marrow_bow": (("Arco de tuétano", "No necesita flechas, y las suyas ralentizan.", "A veces lo suelta un esqueleto glacial."),
                   ("Marrow Bow", "Needs no arrows, and its own slow the enemy.", "Sometimes dropped by a stray.")),
    "tide_bow": (("Arco de la marea", "El agua no frena sus flechas. Un 40 % más de daño a quien esté mojado.", "En un tesoro enterrado."),
                 ("Tide Bow", "Water does not slow its arrows. 40% more damage to anyone who is wet.", "In a buried treasure.")),
    "fair_bow": (("Arco de feria", "Cada flecha estalla en fuegos artificiales que hieren a los enemigos cercanos.", "Por fichas, en un festival."),
                 ("Fairground Bow", "Each arrow bursts into fireworks that hurt nearby enemies.", "For tokens, at a festival.")),
    "repeater": (("Repetidora", "Con una sola flecha dispara tres virotes seguidos.", "En los cofres de un puesto de saqueadores."),
                 ("The Repeater", "Shoots three bolts in a row for a single arrow.", "In the chests of a pillager outpost.")),
    "siege_crossbow": (("Ballesta de asedio", "El virote explota donde da. No rompe bloques ni daña a los tuyos.", "Recompensa por defender una aldea de un asedio, con suerte."),
                       ("Siege Crossbow", "The bolt explodes where it hits. It breaks no blocks and harms no friends.", "A lucky reward for defending a village from a siege.")),
    "venom_fang": (("Colmillo de ponzoña", "Deja una nube de veneno donde se clava y vuelve a tu mano.", "En el tesoro de un dragón de veneno."),
                   ("Venom Fang", "Leaves a cloud of poison where it hits and returns to your hand.", "In the hoard of a venom dragon.")),
    "star_knives": (("Cuchillos estelares", "Salen tres a la vez, en abanico, y vuelven a tu mano.", "A veces los vende el comerciante errante."),
                    ("Star Knives", "Three fly out at once, in a fan, and return to your hand.", "Sometimes sold by the wandering trader.")),
    "stormcaller": (("Llamatormentas", "Un rayo salta del enemigo a los que tenga cerca. Vuelve a tu mano.", "En el tesoro de un dragón de tormenta."),
                    ("Stormcaller", "Lightning leaps from the enemy to those nearby. Returns to your hand.", "In the hoard of a storm dragon.")),
    "harpoon": (("Arpón", "Arrastra al enemigo hacia ti y vuelve a tu mano. El agua no lo frena.", "Lo venden en los puertos."),
                ("Harpoon", "Drags the enemy towards you and returns to your hand. Water does not slow it.", "Sold in harbours.")),
}

MORE = {
    "item.medievalrpg.raw_silver": ("Plata en bruto", "Raw Silver"), "item.medievalrpg.silver_ingot": ("Lingote de plata", "Silver Ingot"),
    "item.medievalrpg.raw_mithril": ("Mithril en bruto", "Raw Mithril"), "item.medievalrpg.mithril_ingot": ("Lingote de mithril", "Mithril Ingot"),
    "item.medievalrpg.bronze_blend": ("Mezcla de bronce", "Bronze Blend"), "item.medievalrpg.bronze_ingot": ("Lingote de bronce", "Bronze Ingot"),
    "item.medievalrpg.steel_ingot": ("Lingote de acero", "Steel Ingot"),
    "block.medievalrpg.weapon_table": ("Mesa de armero", "Weaponsmith's Table"), "item.medievalrpg.weapon_grip": ("Empuñadura", "Weapon Grip"), "item.medievalrpg.weapon_shaft": ("Asta", "Weapon Shaft"),
    "item.medievalrpg.bowstring": ("Cuerda de arco", "Bowstring"), "arsenal.medievalrpg.table.make": ("Hacer", "Make"), "arsenal.medievalrpg.table.at_least": ("Solo de bronce o mejor", "Only of bronze or better"), "arsenal.medievalrpg.table.carried": ("Llevas %s de %s", "You carry %s of %s"),
    "block.medievalrpg.silver_ore": ("Mena de plata", "Silver Ore"), "block.medievalrpg.deepslate_silver_ore": ("Mena de plata de pizarra profunda", "Deepslate Silver Ore"),
    "block.medievalrpg.mithril_ore": ("Mena de mithril", "Mithril Ore"), "block.medievalrpg.silver_block": ("Bloque de plata", "Block of Silver"),
    "block.medievalrpg.bronze_block": ("Bloque de bronce", "Block of Bronze"), "block.medievalrpg.steel_block": ("Bloque de acero", "Block of Steel"),
    "block.medievalrpg.mithril_block": ("Bloque de mithril", "Block of Mithril"),
    "entity.medievalrpg.thrown_weapon": ("Arma arrojadiza", "Thrown Weapon"),
    "effect.medievalrpg.bleeding": ("Hemorragia", "Bleeding"), "effect.medievalrpg.cracked": ("Armadura agrietada", "Cracked Armour"), "effect.medievalrpg.stunned": ("Aturdimiento", "Stunned"),
    "death.attack.medievalrpg.bleeding": ("%1$s se desangró", "%1$s bled to death"),
    "death.attack.medievalrpg.bleeding.player": ("%1$s se desangró por una herida de %2$s", "%1$s bled to death from a wound by %2$s"),
    "arsenal.medievalrpg.make.silver": ("Plata: un 35 % más de daño a los no muertos.", "Silver: 35% more damage to the undead."),
    "arsenal.medievalrpg.make.mithril": ("Mithril: ligero, se maneja más rápido.", "Mithril: light, quicker to use."),
    "arsenal.medievalrpg.two_hands": ("A dos manos: deja libre la otra para su golpe especial.", "Two-handed: keep the other hand free for its special blow."),
    "arsenal.medievalrpg.given": ("Por lo que has hecho recibes un arma: %s", "For what you have done you receive a weapon: %s"),
    "item.medievalrpg.pupil.learned": ("Lecciones: %s de %s", "Lessons: %s of %s"), "item.medievalrpg.pupil.lesson": ("%s ha aprendido algo nuevo", "%s has learned something new"),
    "item.medievalrpg.soul_scythe.souls": ("Almas: %s de %s", "Souls: %s of %s"),
    "training.medievalrpg.polearms": ("Armas de asta", "Polearms"), "training.medievalrpg.maces": ("Martillos", "Hammers"),
    "training.medievalrpg.perk.polearms": ("+%s %% de daño con lanza, alabarda, guadaña o bastón", "+%s%% damage with spears, halberds, scythes or staves"),
    "training.medievalrpg.perk.maces": ("+%s %% de daño con martillo o maza", "+%s%% damage with hammers or maces"),
}


def words(comes, kinds, makes, forged, own, relics, language):
    """All of them in one language: 0 is Spanish and 1 English."""
    assert set(relics) == set(RELIC), set(relics) ^ set(RELIC)
    found = {key: value[language] for key, value in MORE.items()}
    for kind in kinds:
        found[f"arsenal.medievalrpg.kind.{kind}"] = DOES[kind][language]
        if kind not in ("longbow", "shortbow", "heavy_crossbow", "throwing_knife", "throwing_axe"):
            found[f"wardrobe.medievalrpg.slot.{kind}"] = KIND[kind][language]
    for kind in kinds + ["sword", "axe"]:
        for make in own if kind in ("sword", "axe") else comes(kind):
            found[f"item.medievalrpg.{make}_{kind}"] = f"{KIND[kind][0]} de {MAKE[make][0]}" if language == 0 else f"{MAKE[make][1]} {KIND[kind][1]}"
    for make in forged:
        found[f"item.medievalrpg.{make}_fitting"] = f"Guarnición de {MAKE[make][0]}" if language == 0 else f"{MAKE[make][1]} Fitting"
        for kind in kinds:
            if make not in comes(kind):
                continue
            found[f"item.medievalrpg.{make}_{kind}_head"] = f"{HEAD[kind][0]} de {MAKE[make][0]}" if language == 0 else f"{MAKE[make][1]} {HEAD[kind][1]}"
    for relic, told in RELIC.items():
        name, does, source = told[language]
        found.update({f"item.medievalrpg.{relic}": name, f"item.medievalrpg.{relic}.tooltip": does, f"item.medievalrpg.{relic}.source": source})
    return found


def write(comes, kinds, makes, forged, own, relics):
    for language, file in enumerate(("es_es.json", "en_us.json")):
        path = LANG / file
        known = json.loads(path.read_text(encoding="utf-8"))
        for gone in [f"item.medievalrpg.{make}_{kind}{part}" for kind in kinds for make in makes if make not in comes(kind) for part in ("", "_head")]:
            known.pop(gone, None)
        known.update(words(comes, kinds, makes, forged, own, relics, language))
        path.write_text(json.dumps(known, indent=2, ensure_ascii=False) + "\n", encoding="utf-8")
