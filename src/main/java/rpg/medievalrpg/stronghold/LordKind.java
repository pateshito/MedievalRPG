package rpg.medievalrpg.stronghold;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.Medievalrpg;

import java.util.Locale;
import java.util.function.Function;

/** The lords of the evil peoples: how strong each is, what they look like and how they fight ({@link Fights}). */
public enum LordKind {
    /** The orc: leaps, a whirl of his axe and the ground broken under his feet. */
    WARLORD(Faction.ORC, 480, 15, 14, 0.29, 1.5, false, "warrior", BossWeapon.WORLDRENDER, BossBarColor.RED, 0xD03A1C, Fights.Warlord::new),
    /** The goblin: bombs, mines and smoke to run away in. */
    BOMB_KING(Faction.GOBLIN, 380, 11, 10, 0.34, 1.15, false, "engineer", BossWeapon.SHORTFUSE, BossBarColor.YELLOW, 0xF0B020, Fights.BombKing::new),
    /** The dark elf: she crosses the hall out of the shadows, blade first. */
    NIGHT_MATRON(Faction.DARK_ELF, 400, 13, 10, 0.32, 1.3, true, "assassin", BossWeapon.ECLIPSE, BossBarColor.PURPLE, 0xA040E0, Fights.NightMatron::new),
    /** The troll: boulders, quakes, and wounds that close unless they are burnt. */
    MOUNTAIN_EATER(Faction.TROLL, 600, 17, 12, 0.25, 1.95, false, "knight", BossWeapon.AVALANCHE, BossBarColor.GREEN, 0x8A9A6A, Fights.MountainEater::new),
    /** The undead: he raises the fallen, and his acolytes keep him from harm. */
    LICH(Faction.UNDEAD, 420, 12, 10, 0.26, 1.35, false, "sorcerer", BossWeapon.REAPER, BossBarColor.BLUE, 0x4FE0C0, Fights.Lich::new),
    /** The rat man: under the ground one moment, at one's back the next, and plague wherever he passes. */
    PLAGUE_KING(Faction.RATMAN, 380, 11, 10, 0.35, 1.3, false, "ranger", BossWeapon.PLAGUEFANG, BossBarColor.GREEN, 0x9AC020, Fights.PlagueKing::new),
    /** The lizard man: the tide draws everybody to him, and the storm waits for them there. */
    TIDE_LORD(Faction.LIZARDMAN, 460, 13, 14, 0.29, 1.5, false, "druid", BossWeapon.STORMTIDE, BossBarColor.BLUE, 0x30B0E8, Fights.TideLord::new),
    /** The demon: the sky falls in flames, and the floor stays burning. */
    ARCHDEMON(Faction.DEMON, 550, 16, 14, 0.29, 1.65, false, "paladin", BossWeapon.EMBERFALL, BossBarColor.RED, 0xFF6A10, Fights.Archdemon::new),
    /** He rules over them all from the dark capital. Whoever fights for the Legion serves him; for the rest he is the last enemy. */
    DARK_KING(Faction.DEMON, 900, 18, 16, 0.3, 1.6, false, "warrior", BossWeapon.KINGSBANE, BossBarColor.PURPLE, 0xB060FF, Fights.DarkKing::new);

    final Faction faction;
    final double health, damage, armour, speed, scale;
    final boolean female;
    /** The class whose way of wearing armour suits them. */
    public final String job;
    final BossWeapon weapon;
    final BossBarColor bar;
    /** The colour of the marks on the floor before their blows. */
    public final int colour;
    private final Function<Lord, Fight> fight;

    LordKind(Faction faction, double health, double damage, double armour, double speed, double scale, boolean female, String job, BossWeapon weapon,
             BossBarColor bar, int colour, Function<Lord, Fight> fight) {
        this.faction = faction;
        this.health = health;
        this.damage = damage;
        this.armour = armour;
        this.speed = speed;
        this.scale = scale;
        this.female = female;
        this.job = job;
        this.weapon = weapon;
        this.bar = bar;
        this.colour = colour;
        this.fight = fight;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The one that rules over {@code faction} alone, from its bastions. */
    public static LordKind of(Faction faction) {
        for (var kind : values()) if (kind.faction == faction && kind != DARK_KING) return kind;
        throw new IllegalArgumentException("Nobody rules over " + faction);
    }

    public Faction faction() {
        return faction;
    }

    public ResourceLocation race() {
        return faction.race();
    }

    /** What they carry: only the looks of the weapon, as its strength is counted in theirs. */
    ItemStack arm() {
        return weapon.bare();
    }

    Fight fight(Lord lord) {
        return fight.apply(lord);
    }

    ResourceLocation loot() {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "entities/" + id());
    }
}
