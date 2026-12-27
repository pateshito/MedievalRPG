package rpg.medievalrpg.arsenal;

import net.minecraft.world.item.Rarity;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

import static net.minecraft.world.item.Rarity.*;
import static rpg.medievalrpg.arsenal.Kind.*;

/**
 * The weapons with a name. What they do on top of what their sort does is in {@link RelicPowers}; where they come from is in
 * {@link RelicSources} and, for what is found or made, in tools/arsenal_data.py. No two are come by in the same way.
 */
public enum Relic {
    // Light.
    WIDOW_KISS(DAGGER, RARE, "dark_elf"),
    PILFERER(DAGGER, RARE, "goblin"),
    SHADOWSTEP(DAGGER, EPIC),
    PLAGUE_NEEDLE(RAPIER, RARE, "ratman"),
    SWORDFISH(RAPIER, UNCOMMON),
    ENDER_FANG(RAPIER, EPIC),
    ECHO_BLADE(KATANA, EPIC),
    HELLBRAND(KATANA, RARE, "demon"),
    DAWNBLADE(SCIMITAR, RARE),
    LEAFBLADE(SCIMITAR, RARE, "elf"),
    BLOOD_OATH(SCIMITAR, RARE),
    /** It learns from each enemy it brings down. */
    PUPIL(SCIMITAR, UNCOMMON),
    // Heavy.
    OATHKEEPER(GREATSWORD, RARE, "human"),
    GLACIER(GREATSWORD, EPIC),
    DRAGONBANE(GREATSWORD, EPIC),
    SKULLSPLITTER(BATTLEAXE, RARE, "orc"),
    GILDED_CLEAVER(BATTLEAXE, UNCOMMON),
    GALLOWS_AXE(BATTLEAXE, RARE),
    MOUNTAIN_HEART(WARHAMMER, RARE, "dwarf"),
    TREE_TRUNK(WARHAMMER, RARE, "giant"),
    TROLL_FEMUR(WARHAMMER, RARE, "troll"),
    FALLEN_STAR(WARHAMMER, EPIC),
    // Of pole.
    FANG_SPEAR(SPEAR, RARE, "beastfolk"),
    DRAGONFANG(SPEAR, EPIC),
    CORAL_SPEAR(SPEAR, RARE, "lizardman"),
    FORGOTTEN_SPEAR(SPEAR, RARE),
    STEAM_HALBERD(HALBERD, RARE, "gnome"),
    GALE_GLAIVE(HALBERD, EPIC),
    LIBERATOR(HALBERD, RARE),
    SOUL_SCYTHE(SCYTHE, RARE, "undead"),
    HARVEST_MOON(SCYTHE, RARE),
    BLAZE_STAFF(QUARTERSTAFF, RARE),
    ARCHMAGE_STAFF(QUARTERSTAFF, EPIC),
    THORN_STAFF(QUARTERSTAFF, UNCOMMON),
    // From afar.
    MOONBOW(LONGBOW, EPIC, "elf"),
    MARROW_BOW(LONGBOW, RARE),
    TIDE_BOW(SHORTBOW, RARE),
    FAIR_BOW(SHORTBOW, UNCOMMON),
    REPEATER(HEAVY_CROSSBOW, RARE),
    SIEGE_CROSSBOW(HEAVY_CROSSBOW, EPIC),
    VENOM_FANG(THROWING_KNIFE, EPIC),
    STAR_KNIVES(THROWING_KNIFE, UNCOMMON),
    STORMCALLER(THROWING_AXE, EPIC),
    HARPOON(THROWING_AXE, RARE);

    public final Kind kind;
    public final Rarity rarity;
    /** The people whose craft it is, or null. Anybody can use it. */
    @Nullable
    public final String people;

    Relic(Kind kind, Rarity rarity) {
        this(kind, rarity, null);
    }

    Relic(Kind kind, Rarity rarity, @Nullable String people) {
        this.kind = kind;
        this.rarity = rarity;
        this.people = people;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Whether something happens when it is used and not only when it hits: those have to rest afterwards. */
    boolean active() {
        return rest() > 0;
    }

    /** Ticks between two uses. */
    int rest() {
        return switch (this) {
            case SHADOWSTEP -> 400;
            case ENDER_FANG -> 120;
            case DRAGONFANG -> 100;
            case GALE_GLAIVE -> 80;
            case BLAZE_STAFF -> 60;
            default -> 0;
        };
    }
}
