package rpg.medievalrpg.stronghold;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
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
            new String[]{"Gorm", "Ugg", "Brok", "Hrum", "Dolg", "Mur", "Trog", "Bul"}, new String[]{"mul", "gor", "dar", "bash", "un", "stein", "grub", "loh"});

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
            case SHAMAN -> this == DARK_ELF ? Items.BLAZE_ROD : this == TROLL ? Items.BONE : Items.STICK;
            case WARLORD -> Items.NETHERITE_AXE;
            case CAPTAIN -> switch (this) {
                case ORC -> Items.NETHERITE_AXE;
                case GOBLIN -> Items.DIAMOND_SWORD;
                case DARK_ELF -> Items.NETHERITE_SWORD;
                case TROLL -> Items.MACE;
            };
            case GUARD, SOLDIER -> switch (this) {
                case ORC -> role == Role.GUARD ? Items.DIAMOND_AXE : Items.IRON_AXE;
                case GOBLIN -> random.nextBoolean() ? Items.STONE_SWORD : Items.STONE_AXE;
                case DARK_ELF -> Items.IRON_SWORD;
                case TROLL -> role == Role.GUARD || random.nextInt(3) == 0 ? Items.MACE : Items.WOODEN_AXE;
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
        /** The lord of a great fortress. */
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
