package rpg.medievalrpg.stronghold;

import org.jetbrains.annotations.Nullable;
import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.village.Settlements;

import java.util.Set;
import java.util.concurrent.CompletableFuture;

/**
 * The people of the strongholds as the target of a hunt. Any of them can be asked for by type or by one of the tags of the
 * mod; a {@link #CAPTAIN} and a {@link #SHAMAN} are told apart by what they do, as they come from every people.
 */
public final class Foes {
    public static final String CAPTAIN = "medievalrpg:captain", SHAMAN = "medievalrpg:shaman";
    /** The tags whose creatures live in strongholds. */
    private static final Set<String> TAGS = Set.of("medievalrpg:raiders", "medievalrpg:stronghold_warriors", "medievalrpg:war_beasts");
    /** The guards of the villages, and the one who leads them when the village is attacked. */
    public static final String GUARD = "medievalrpg:guard", CHAMPION = "medievalrpg:champion", CHAMPION_TAG = "medievalrpg:champion";
    private static final String LORDS = "medievalrpg:lords";
    /** How many cells are searched for a hall of one guild, which is one of four. */
    private static final int HALL_SEARCH = 6;
    /** How many cells of the map are searched to every side for the nearest stronghold. */
    private static final int SEARCH = 3;

    private Foes() {}

    /** What {@code target} asks of those of {@code side}: for the Legion the people of the strongholds are its own, and it fights the guards of the villages. */
    public static String facing(String target, Side side) {
        if (side == Side.GOOD || !inStrongholds(target)) return target;
        var id = target.startsWith("#") ? target.substring(1) : target;
        // The founders of the guilds are of neither side.
        if (named(id) != null && named(id).alone()) return target;
        return id.equals(CAPTAIN) || lord(id) ? CHAMPION : GUARD;
    }

    /** The objective of a quest as it is for those of {@code side}. */
    public static SkillCatalog.Objective facing(SkillCatalog.Objective objective, Side side) {
        if (side == Side.GOOD || !objective.type().equals("kill") || objective.target().isEmpty()) return objective;
        var target = facing(objective.target().get(), side);
        return target.equals(objective.target().get()) ? objective : new SkillCatalog.Objective(objective.type(), java.util.Optional.of(target), objective.count(), objective.minDistance(), objective.maxDistance());
    }

    /** Whether {@code target} asks for what somebody does and not for a type of creature. */
    public static boolean role(String target) {
        return target.equals(CAPTAIN) || target.equals(SHAMAN) || ofCrown(target);
    }

    /** Whether {@code target} asks for those who defend the villages of the Crown. */
    public static boolean ofCrown(String target) {
        return target.equals(GUARD) || target.equals(CHAMPION);
    }

    /** Whether {@code victim} is one of those {@code target} asks for, which must be a {@link #role}. */
    public static boolean counts(String target, LivingEntity victim) {
        if (ofCrown(target)) {
            return victim instanceof Villager guard && Sides.of(guard) == Side.GOOD && (target.equals(CHAMPION) ? guard.getPersistentData().getBoolean(CHAMPION_TAG) : NpcLaw.guard(guard));
        }
        // An evoker does among the illagers what a shaman does in a fort.
        if (target.equals(SHAMAN) && victim.getType() == EntityType.EVOKER) return true;
        return victim instanceof Renegade one && one.role() == (target.equals(CAPTAIN) ? Faction.Role.CAPTAIN : Faction.Role.SHAMAN);
    }

    /** Whether those {@code target} asks for, a tag with or without its {@code #}, are found in strongholds. */
    public static boolean inStrongholds(String target) {
        var id = target.startsWith("#") ? target.substring(1) : target;
        return role(id) && !ofCrown(id) || TAGS.contains(id) || lord(id);
    }

    /** The lord {@code target} asks for, or null if it asks for no lord or for any of them. */
    private static @Nullable LordKind named(String target) {
        for (var kind : LordKind.values()) if (kind != LordKind.CORRECTOR && target.equals(Medievalrpg.MODID + ":" + kind.id())) return kind;
        return null;
    }

    /** Whether {@code target} is one of those who founded the guilds. */
    public static boolean founder(String target) {
        var kind = named(target);
        return kind != null && kind.founder();
    }

    private static boolean lord(String id) {
        return id.equals(LORDS) || named(id) != null;
    }

    /** Tells the player where the nearest stronghold with what {@code target} asks for is, once it has been worked out. */
    public static void pointTo(ServerPlayer player, String target) {
        var level = player.serverLevel();
        if (ofCrown(target) && level.dimension() == Level.OVERWORLD) {
            var here = player.blockPosition();
            Settlements.get(level).all().stream().filter(village -> village.side() == Side.GOOD && !village.great() && !Conquest.fallen(level, village.center))
                    .min(java.util.Comparator.comparingDouble(village -> village.center.distSqr(here))).ifPresent(village -> tell(player, here, village.center, "village"));
            return;
        }
        if (!inStrongholds(target) || level.dimension() != Level.OVERWORLD) return;
        var id = target.startsWith("#") ? target.substring(1) : target;
        var lord = named(id);
        if (lord != null && lord.founder()) {
            pointToHall(player, lord.guild);
            return;
        }
        var kind = lord == LordKind.DARK_KING ? StrongholdStructure.Kind.CAPITAL : lord(id) ? StrongholdStructure.Kind.BASTION : StrongholdStructure.Kind.FORT;
        var plan = lord == null || lord == LordKind.DARK_KING ? null : lord.faction().getSerializedName() + BastionPlan.SUFFIX;
        point(player, kind, plan, plan == null ? SEARCH : SEARCH * 2);
    }

    /** Tells the player where the nearest hall of {@code guild} is. */
    static void pointToHall(ServerPlayer player, GuildHalls.Guild guild) {
        if (player.serverLevel().dimension() == Level.OVERWORLD) point(player, StrongholdStructure.Kind.HALL, guild.plan(), HALL_SEARCH);
    }

    /** Tells the player what the neighbours say of the nearest dragon. */
    public static void pointToLair(ServerPlayer player) {
        if (player.serverLevel().dimension() == Level.OVERWORLD) point(player, StrongholdStructure.Kind.LAIR, null, SEARCH + 1);
    }

    /** The same of the nearest harbour; if there is none, that is only told if it was {@code asked}. */
    public static void pointToHarbour(ServerPlayer player, boolean asked) {
        if (player.serverLevel().dimension() != Level.OVERWORLD) return;
        var from = player.blockPosition();
        locate(player, StrongholdStructure.Kind.HARBOUR, null, HALL_SEARCH, found -> {
            if (found.isPresent()) tell(player, from, found.get(), "harbour");
            else if (asked && !player.hasDisconnected()) player.displayClientMessage(Component.translatable("ship.medievalrpg.no_harbour").withStyle(ChatFormatting.GRAY), false);
        });
    }

    /** Works out, away from the thread of the server, where the hall of {@code guild} nearest to {@code player} is. */
    public static void hall(ServerPlayer player, GuildHalls.Guild guild, java.util.function.Consumer<java.util.Optional<BlockPos>> then) {
        locate(player, StrongholdStructure.Kind.HALL, guild.plan(), HALL_SEARCH, then);
    }

    /** The same with the nearest fort. */
    public static void fort(ServerPlayer player, java.util.function.Consumer<java.util.Optional<BlockPos>> then) {
        locate(player, StrongholdStructure.Kind.FORT, null, SEARCH, then);
    }

    private static void locate(ServerPlayer player, StrongholdStructure.Kind kind, @Nullable String plan, int cells, java.util.function.Consumer<java.util.Optional<BlockPos>> then) {
        var level = player.serverLevel();
        var from = player.blockPosition();
        CompletableFuture.supplyAsync(() -> StrongholdStructure.nearest(level, from, kind, plan, cells), Util.backgroundExecutor()).thenAcceptAsync(then, level.getServer())
                .exceptionally(failure -> {
                    LogUtils.getLogger().warn("The nearest stronghold could not be worked out", failure);
                    return null;
                });
    }

    private static void point(ServerPlayer player, StrongholdStructure.Kind kind, @Nullable String plan, int cells) {
        var level = player.serverLevel();
        var from = player.blockPosition();
        CompletableFuture.supplyAsync(() -> StrongholdStructure.nearest(level, from, kind, plan, cells), Util.backgroundExecutor())
                .thenAcceptAsync(found -> found.ifPresentOrElse(at -> tell(player, from, at, kind.name().toLowerCase(java.util.Locale.ROOT)), () -> {
                    if (kind == StrongholdStructure.Kind.HALL && !player.hasDisconnected()) player.displayClientMessage(Component.translatable("guild_hall.medievalrpg.none").withStyle(ChatFormatting.GRAY), false);
                }), level.getServer())
                .exceptionally(failure -> {
                    LogUtils.getLogger().warn("The nearest stronghold could not be worked out", failure);
                    return null;
                });
    }

    private static void tell(ServerPlayer player, BlockPos from, BlockPos at, String kind) {
        if (player.hasDisconnected()) return;
        int far = (int) Math.round(Math.hypot(at.getX() - from.getX(), at.getZ() - from.getZ()) / 10) * 10;
        player.displayClientMessage(Component.translatable("stronghold.medievalrpg.rumour." + kind, far,
                Component.translatable("stronghold.medievalrpg.way." + way(at.getX() - from.getX(), at.getZ() - from.getZ())),
                at.getX(), at.getZ()).withStyle(ChatFormatting.GOLD), false);
    }

    /** The point of the compass, from 0 for the north and clockwise to 7 for the north-west. */
    public static int way(int x, int z) {
        return Math.floorMod((int) Math.round(Math.atan2(x, -z) / (Math.PI / 4)), 8);
    }
}
