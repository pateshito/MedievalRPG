package rpg.medievalrpg.stronghold;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Make;
import rpg.medievalrpg.Medievalrpg;

import java.util.Locale;

/** The evil peoples of the strongholds: what they look like, how they fight and what they are called. */
public enum Faction implements StringRepresentable {
    /** Rebel orcs: heavy fighters with axes. */
    ORC(36, 7, 0.27, 6, 1.08, 0x2B1D18, 0x8A1A14,
            new String[]{"Grom", "Urz", "Dush", "Krag", "Mog", "Zur", "Bolg", "Thrak"}, new String[]{"nash", "gash", "duk", "mash", "bag", "rok", "goth", "zug"}),
    /** Goblin raiders: weak, fast and many. */
    GOBLIN(20, 4, 0.33, 2, 0.74, 0x4A3A1C, 0x7A5A18,
            new String[]{"Snik", "Riz", "Gub", "Nix", "Skab", "Ziz", "Pik", "Mug"}, new String[]{"zit", "nak", "bix", "wort", "gle", "rat", "tik", "snout"}),
    /** Fallen dark elves: quick blades, good archers and the worst magic. */
    DARK_ELF(28, 6, 0.31, 4, 1, 0x1C1626, 0x5A2A7A,
            new String[]{"Xal", "Vhae", "Ilz", "Drae", "Zar", "Nyx", "Mal", "Sza"}, new String[]{"thys", "ryn", "vyr", "neth", "zara", "ith", "drel", "quar"}),
    /** Trolls: slow, huge, and they heal by themselves. */
    TROLL(80, 11, 0.23, 4, 1.5, 0x3A3426, 0x46562E,
            new String[]{"Gorm", "Ugg", "Brok", "Hrum", "Dolg", "Mur", "Trog", "Bul"}, new String[]{"mul", "gor", "dar", "bash", "un", "stein", "grub", "loh"}),
    /** The risen: slow and patient, and what they touch withers. */
    UNDEAD(32, 6, 0.24, 4, 1, 0x26282C, 0x3E6A5A,
            new String[]{"Mor", "Vol", "Sark", "Neth", "Dre", "Ash", "Karn", "Ossu"}, new String[]{"dred", "tus", "ghast", "kar", "wyn", "veil", "mort", "rius"}),
    /** Rat men: they fight in packs, dirty and quick. */
    RATMAN(20, 4.5, 0.34, 2, 0.82, 0x3A3222, 0x6E7A1E,
            new String[]{"Skrit", "Squee", "Kritt", "Nib", "Chik", "Vrisk", "Tik", "Ratch"}, new String[]{"tail", "gnaw", "ik", "pox", "whisk", "rot", "it", "scab"}),
    /** Lizard men: they are at home in the water, and strike from it. */
    LIZARDMAN(38, 6.5, 0.28, 7, 1.12, 0x1E3A34, 0xB0862E,
            new String[]{"Ssar", "Izt", "Tlax", "Zok", "Chaq", "Hass", "Itza", "Quet"}, new String[]{"lan", "oatl", "ssk", "zal", "chi", "tec", "rex", "xotl"}),
    /** Demons: few, and all of them burn. */
    DEMON(48, 8, 0.28, 6, 1.14, 0x241012, 0xD0561A,
            new String[]{"Az", "Bael", "Mal", "Rav", "Zeph", "Khor", "Bel", "Ux"}, new String[]{"goth", "phas", "roth", "zul", "mor", "gorn", "ial", "tharion"});

    final double health, damage, speed, armour, scale;
    /** The two dyes of the clothes everybody of the faction wears. */
    public final int cloth, cloth2;
    private final String[] first, last;

    Faction(double health, double damage, double speed, double armour, double scale, int cloth, int cloth2, String[] first, String[] last) {
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.armour = armour;
        this.scale = scale;
        this.cloth = cloth;
        this.cloth2 = cloth2;
        this.first = first;
        this.last = last;
    }

    @Override
    public String getSerializedName() {
        return name().toLowerCase(Locale.ROOT);
    }

    public ResourceLocation race() {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, getSerializedName());
    }

    /** Trolls have no patience for a bow. */
    boolean archers() {
        return this != TROLL;
    }

    String name(RandomSource random) {
        return first[random.nextInt(first.length)] + last[random.nextInt(last.length)];
    }

    Item weapon(Role role, RandomSource random) {
        return switch (role) {
            case ARCHER -> Items.BOW;
            case SHAMAN -> switch (this) {
                case DARK_ELF, DEMON -> Items.BLAZE_ROD;
                case TROLL, UNDEAD -> Items.BONE;
                case LIZARDMAN -> Items.BREEZE_ROD;
                default -> Items.STICK;
            };
            case WARLORD, CAPTAIN -> BossWeapon.captain(this).base();
            case GUARD, SOLDIER -> switch (this) {
                case ORC -> role == Role.GUARD ? Arsenal.item(Kind.HALBERD, Make.STEEL) : random.nextBoolean() ? Arsenal.item(Kind.GREATSWORD, Make.IRON) : Items.IRON_AXE;
                case GOBLIN -> random.nextBoolean() ? Arsenal.item(Kind.DAGGER, Make.STEEL) : Items.STONE_AXE;
                case DARK_ELF -> Arsenal.item(Kind.SCIMITAR, Make.STEEL);
                case TROLL -> role == Role.GUARD || random.nextInt(3) == 0 ? Items.MACE : Items.WOODEN_AXE;
                case UNDEAD -> role == Role.GUARD ? Arsenal.item(Kind.SCYTHE, Make.STEEL) : random.nextBoolean() ? Items.IRON_SWORD : Items.STONE_AXE;
                case RATMAN -> random.nextBoolean() ? Arsenal.item(Kind.RAPIER, Make.BRONZE) : Items.IRON_HOE;
                case LIZARDMAN -> role == Role.GUARD || random.nextInt(3) == 0 ? Items.TRIDENT : Arsenal.item(Kind.SPEAR, Make.STEEL);
                case DEMON -> role == Role.GUARD ? Items.NETHERITE_SWORD : random.nextBoolean() ? Items.GOLDEN_AXE : Arsenal.item(Kind.KATANA, Make.IRON);
            };
        };
    }

    /** What somebody does in a stronghold, with how much stronger than a soldier that makes them. */
    public enum Role {
        SOLDIER(1, 1, 0, "warrior"),
        ARCHER(0.8, 0.8, 0, "ranger"),
        SHAMAN(0.9, 0.8, 0, "sorcerer"),
        /** The ones that keep the doors of a keep. */
        GUARD(1.5, 1.2, 6, "knight"),
        /** The head of a fort. */
        CAPTAIN(3.5, 1.4, 8, "knight"),
        /** The lord of a people, in their bastion. */
        WARLORD(1, 1, 0, "paladin");

        final double health, damage, armour;
        /** The outfit of the race models that suits them. */
        public final String outfit;

        Role(double health, double damage, double armour, String outfit) {
            this.health = health;
            this.damage = damage;
            this.armour = armour;
            this.outfit = outfit;
        }

        boolean leads() {
            return this == CAPTAIN || this == WARLORD;
        }
    }
}
