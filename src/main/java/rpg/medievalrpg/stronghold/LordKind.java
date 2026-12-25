package rpg.medievalrpg.stronghold;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.BossEvent.BossBarColor;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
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
    DARK_KING(Faction.DEMON, 900, 18, 16, 0.3, 1.6, false, "warrior", BossWeapon.KINGSBANE, BossBarColor.PURPLE, 0xB060FF, Fights.DarkKing::new),

    /** Those who founded the guilds and never came up again: {@link GuildHalls}. They rule over nobody and are nobody's friends. The adventurers': a master of arms. */
    FALLEN_CHAMPION(GuildHalls.Guild.ADVENTURERS, "human", 440, 14, 14, 0.3, 1.45, false, "knight", BossWeapon.LAST_LESSON, BossBarColor.WHITE, 0x9CE8FF, GuildFights.Champion::new),
    /** The merchants': coins, crates and a knife in the back. */
    SMUGGLER_QUEEN(GuildHalls.Guild.MERCHANTS, "beastfolk", 380, 12, 10, 0.34, 1.25, true, "ranger", BossWeapon.FAIR_SHARE, BossBarColor.YELLOW, 0xFFD040, GuildFights.SmugglerQueen::new),
    /** The smiths': anvils, melted iron and the first hammer. */
    FORGE_MASTER(GuildHalls.Guild.SMITHS, "dwarf", 520, 15, 14, 0.26, 1.6, false, "engineer", BossWeapon.FIRST_HAMMER, BossBarColor.RED, 0xFF7A20, GuildFights.ForgeMaster::new),
    /** The mages': the whole night sky, and it falls. */
    LOST_ARCHMAGE(GuildHalls.Guild.MAGES, "elf", 400, 13, 10, 0.29, 1.35, true, "sorcerer", BossWeapon.FIXED_STAR, BossBarColor.BLUE, 0x9A8CFF, GuildFights.Archmage::new),
    /** The one of the main story, who serves nobody and rules over nobody: he waits in the Margin, pen in hand. */
    CORRECTOR(Faction.DARK_ELF, null, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "human"), 460, 12, 10, 0.3, 1.35, false, "sorcerer", BossWeapon.RED_QUILL,
            BossBarColor.WHITE, 0xD02030, CorrectorFight::new);

    /** Of the guild bosses, only for what every {@link Renegade} must have. */
    final Faction faction;
    /** The guild whose hall is over them, or null for the lords of the evil peoples. */
    @Nullable
    final GuildHalls.Guild guild;
    private final ResourceLocation race;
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
        this(faction, null, faction.race(), health, damage, armour, speed, scale, female, job, weapon, bar, colour, fight);
    }

    LordKind(GuildHalls.Guild guild, String race, double health, double damage, double armour, double speed, double scale, boolean female, String job, BossWeapon weapon,
             BossBarColor bar, int colour, Function<Lord, Fight> fight) {
        this(Faction.DARK_ELF, guild, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, race), health, damage, armour, speed, scale, female, job, weapon, bar, colour, fight);
    }

    LordKind(Faction faction, @Nullable GuildHalls.Guild guild, ResourceLocation race, double health, double damage, double armour, double speed, double scale, boolean female, String job,
             BossWeapon weapon, BossBarColor bar, int colour, Function<Lord, Fight> fight) {
        this.faction = faction;
        this.guild = guild;
        this.race = race;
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
        for (var kind : values()) if (kind.faction == faction && kind != DARK_KING && !kind.alone()) return kind;
        throw new IllegalArgumentException("Nobody rules over " + faction);
    }

    /** The one under the hall of {@code guild}. */
    static LordKind of(GuildHalls.Guild guild) {
        for (var kind : values()) if (kind.guild == guild) return kind;
        throw new IllegalArgumentException("Nobody founded " + guild);
    }

    /** Whether it is one of those who founded the guilds, and not a lord of the evil peoples. */
    public boolean founder() {
        return guild != null;
    }

    /** Whether they serve neither the Legion nor the Crown. */
    public boolean alone() {
        return founder() || this == CORRECTOR;
    }

    public Faction faction() {
        return faction;
    }

    public ResourceLocation race() {
        return race;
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
