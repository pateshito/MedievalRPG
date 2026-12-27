package rpg.medievalrpg.accessory;

import net.minecraft.world.item.Rarity;

import java.util.Locale;

/**
 * The accessories, by the Curios slot each is worn in. What they do is in {@link TrinketPowers}; where they come from is in
 * {@link TrinketSources} and, for what is found, in tools/accessory_data.py. No two are come by in the same way.
 */
public enum Trinket {
    // Rings.
    EMBER_RING(Slots.RING, Rarity.RARE),
    FROST_RING(Slots.RING, Rarity.RARE),
    VENOM_RING(Slots.RING, Rarity.RARE),
    BLOOD_RING(Slots.RING, Rarity.RARE),
    MINER_RING(Slots.RING, Rarity.UNCOMMON),
    FISHER_RING(Slots.RING, Rarity.UNCOMMON),
    PIGLIN_RING(Slots.RING, Rarity.UNCOMMON),
    SIGNET_RING(Slots.RING, Rarity.EPIC),
    /** Of the giants, for whom it is a ring. */
    GIANT_RING(Slots.RING, Rarity.RARE, "giant"),
    // Necklaces.
    HEALING_PENDANT(Slots.NECKLACE, Rarity.UNCOMMON),
    TOOTH_NECKLACE(Slots.NECKLACE, Rarity.UNCOMMON),
    PEARL_NECKLACE(Slots.NECKLACE, Rarity.RARE),
    SUN_AMULET(Slots.NECKLACE, Rarity.RARE),
    MOON_AMULET(Slots.NECKLACE, Rarity.RARE),
    EVERFLAME_PENDANT(Slots.NECKLACE, Rarity.EPIC),
    GUILD_MEDAL(Slots.NECKLACE, Rarity.RARE, "human"),
    BONE_TROPHY(Slots.NECKLACE, Rarity.RARE, "orc"),
    // Hats.
    STRAW_HAT(Slots.HEAD, Rarity.UNCOMMON),
    EXPLORER_HAT(Slots.HEAD, Rarity.UNCOMMON),
    FLOWER_CROWN(Slots.HEAD, Rarity.UNCOMMON),
    FEATHERED_CAP(Slots.HEAD, Rarity.RARE),
    MONOCLE(Slots.HEAD, Rarity.UNCOMMON),
    FALLEN_CROWN(Slots.HEAD, Rarity.EPIC),
    PLAGUE_MASK(Slots.HEAD, Rarity.EPIC, "ratman"),
    // Bracelets.
    ARCHER_BRACER(Slots.BRACELET, Rarity.UNCOMMON),
    SPIKED_BRACELET(Slots.BRACELET, Rarity.UNCOMMON),
    GLADIATOR_BRACELET(Slots.BRACELET, Rarity.RARE),
    FESTIVAL_BRACELET(Slots.BRACELET, Rarity.UNCOMMON),
    STORM_BRACELET(Slots.BRACELET, Rarity.RARE),
    CLAW_BRACELET(Slots.BRACELET, Rarity.RARE, "beastfolk"),
    // Charms.
    RABBIT_CHARM(Slots.CHARM, Rarity.UNCOMMON),
    CLOUD_FEATHER(Slots.CHARM, Rarity.RARE),
    CHAMPION_RELIC(Slots.CHARM, Rarity.EPIC),
    LUCKY_COIN(Slots.CHARM, Rarity.EPIC),
    HOURGLASS(Slots.CHARM, Rarity.EPIC),
    ECHO_CHARM(Slots.CHARM, Rarity.RARE),
    LEAF_BROOCH(Slots.CHARM, Rarity.UNCOMMON, "elf"),
    GOBLIN_FIRECRACKER(Slots.CHARM, Rarity.EPIC, "goblin"),
    POCKET_MAGNET(Slots.CHARM, Rarity.UNCOMMON, "gnome"),
    SOUL_LANTERN(Slots.CHARM, Rarity.EPIC, "undead"),
    TIDE_CONCH(Slots.CHARM, Rarity.EPIC, "lizardman"),
    // Over the clothes.
    SCAFFOLD_HARNESS(Slots.BODY, Rarity.UNCOMMON),
    FUR_MANTLE(Slots.BODY, Rarity.UNCOMMON),
    MILITIA_TABARD(Slots.BODY, Rarity.RARE),
    FORGE_APRON(Slots.BODY, Rarity.EPIC),
    CAPTAIN_COAT(Slots.BODY, Rarity.RARE),
    TROLL_HIDE(Slots.BODY, Rarity.EPIC, "troll"),
    // Gloves.
    GARDENER_GLOVES(Slots.HANDS, Rarity.UNCOMMON),
    BOXING_GLOVES(Slots.HANDS, Rarity.UNCOMMON),
    THIEF_GLOVES(Slots.HANDS, Rarity.UNCOMMON),
    BUILDER_GLOVES(Slots.HANDS, Rarity.RARE),
    MOLTEN_GLOVES(Slots.HANDS, Rarity.EPIC, "demon"),
    SILK_GLOVES(Slots.HANDS, Rarity.RARE, "dark_elf"),
    // Capes.
    GLIDING_CAPE(Slots.BACK, Rarity.RARE),
    NIGHT_CLOAK(Slots.BACK, Rarity.EPIC),
    WAR_CAPE(Slots.BACK, Rarity.RARE),
    // Belts.
    POTION_BELT(Slots.BELT, Rarity.UNCOMMON),
    CHAMPION_BELT(Slots.BELT, Rarity.EPIC),
    RIDER_BELT(Slots.BELT, Rarity.UNCOMMON),
    RUNNER_SASH(Slots.BELT, Rarity.RARE),
    INNKEEPER_SPOON(Slots.BELT, Rarity.UNCOMMON),
    RUNE_BELT(Slots.BELT, Rarity.RARE, "dwarf");

    /** The names Curios gives its slots. */
    public static final class Slots {
        public static final String RING = "ring", NECKLACE = "necklace", HEAD = "head", BRACELET = "bracelet", CHARM = "charm", BODY = "body",
                HANDS = "hands", BACK = Accessories.BACK_SLOT, BELT = Accessories.BELT;

        private Slots() {}
    }

    public final String slot;
    public final Rarity rarity;
    /** The people whose craft it is, or null. Anybody can wear it. */
    @org.jetbrains.annotations.Nullable
    public final String people;

    Trinket(String slot, Rarity rarity) {
        this(slot, rarity, null);
    }

    Trinket(String slot, Rarity rarity, @org.jetbrains.annotations.Nullable String people) {
        this.slot = slot;
        this.rarity = rarity;
        this.people = people;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }
}
