package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.networking.MapPackets;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The war the two sides wage by themselves. Every few days an army sets out: the Legion against a village of the Crown,
 * or the Crown to set free one that has fallen. Everybody is told where it goes and has {@link #WARNING} ticks to get
 * there. With players in the village there is a {@link Battle}; without them it is settled by lot, by the strength of its
 * guards. Only one army marches at a time, and never may more than a third of the villages be taken.
 */
public final class War {
    private static final long DAY = 24_000;
    static final int WARNING = 12_000;
    /** How long an army waits before a village with nobody to fight, and when the last warning is given. */
    static final int PATIENCE = 2_400, LAST_CALL = 1_200;
    /** No village further from every player is attacked, and only the nearest few come into question. */
    private static final int RANGE = 4_000, NEAREST = 5;
    private static final int TURN = 10;

    /** The army on its way: where to, whose it is and when it arrives. */
    public record Campaign(BlockPos village, Side side, long arrives) {}

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        @Nullable Campaign campaign;
        long next;
        boolean called, begun;

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_war");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            data.next = tag.getLong("next");
            data.called = tag.getBoolean("called");
            data.begun = tag.getBoolean("begun");
            if (tag.contains("village")) data.campaign = new Campaign(BlockPos.of(tag.getLong("village")), tag.getBoolean("evil") ? Side.EVIL : Side.GOOD, tag.getLong("arrives"));
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLong("next", next);
            tag.putBoolean("called", called);
            tag.putBoolean("begun", begun);
            if (campaign != null) {
                tag.putLong("village", campaign.village().asLong());
                tag.putBoolean("evil", campaign.side() == Side.EVIL);
                tag.putLong("arrives", campaign.arrives());
            }
            return tag;
        }
    }

    /** The battle being fought; it does not outlive a restart, but begins again. */
    @Nullable private static Battle battle;

    private War() {}

    /** The army on its way or at the gates, or null. */
    @Nullable
    public static Campaign campaign(ServerLevel level) {
        return Data.get(level).campaign;
    }

    /** How the battle goes, for the log and the tests. */
    static String describe() {
        return String.valueOf(battle);
    }

    /** Whether there is a battle for the village centred at {@code village}. */
    static boolean fighting(BlockPos village) {
        return battle != null && battle.village.center.equals(village);
    }

    /** Whether {@code player} fights in the battle for {@code village} on the side of who attacks it. */
    static boolean attacks(BlockPos village, ServerPlayer player) {
        return fighting(village) && battle.side == Battle.allegiance(player);
    }

    // ---- the campaigns

    /** The villages an army of {@code side} may march on, the nearest to a player first. */
    static List<Settlement> targets(ServerLevel level, Side side) {
        var players = level.players().stream().filter(player -> !player.isSpectator()).toList();
        var all = Settlements.get(level).all().stream().filter(village -> !village.great()).toList();
        long taken = all.stream().filter(village -> Conquest.fallen(level, village.center)).count();
        if (side == Side.EVIL && (all.size() < 2 || taken >= Math.max(1, all.size() / 3))) return List.of();
        return all.stream().filter(village -> side == Side.EVIL ? !Conquest.fallen(level, village.center) && !Conquest.rests(level, village.center) && !Siege.active(village.center)
                        // One about to recover by itself needs no army.
                        : Conquest.left(level, village.center) > WARNING + DAY / 2)
                .filter(village -> nearest(players, village) < RANGE)
                .sorted(Comparator.comparingDouble(village -> nearest(players, village))).limit(NEAREST).toList();
    }

    private static double nearest(List<ServerPlayer> players, Settlement village) {
        return players.stream().mapToDouble(player -> Math.hypot(player.getX() - village.center.getX(), player.getZ() - village.center.getZ())).min().orElse(Double.MAX_VALUE);
    }

    /** Sends an army of {@code side} to {@code village}, to arrive in {@code ticks}. */
    public static void march(ServerLevel level, Settlement village, Side side, int ticks) {
        end();
        var data = Data.get(level);
        data.campaign = new Campaign(village.center, side, level.getGameTime() + ticks);
        data.called = ticks <= LAST_CALL;
        data.begun = false;
        data.setDirty();
        announce(level, village, side, "marches", Math.max(1, ticks / 1_200));
        MapPackets.broadcast(level.getServer());
    }

    private static void plan(ServerLevel level, Data data) {
        int days = NpcLifeSettings.WAR_DAYS.get();
        if (days == 0 || level.getDifficulty() == Difficulty.PEACEFUL) return;
        long now = level.getGameTime();
        if (data.next == 0) rest(level, data);
        if (now < data.next || level.players().isEmpty()) return;
        var random = level.getRandom();
        var freed = targets(level, Side.GOOD);
        var side = !freed.isEmpty() && random.nextBoolean() ? Side.GOOD : Side.EVIL;
        var all = side == Side.GOOD ? freed : targets(level, Side.EVIL);
        if (all.isEmpty()) {
            // Nothing to attack yet: another look in a while.
            data.next = now + DAY / 4;
            data.setDirty();
            return;
        }
        march(level, all.get(random.nextInt(all.size())), side, WARNING);
    }

    /** Peace until the next campaign. */
    private static void rest(ServerLevel level, Data data) {
        data.campaign = null;
        data.next = level.getGameTime() + (long) (DAY * Math.max(1, NpcLifeSettings.WAR_DAYS.get()) * (0.75 + level.getRandom().nextDouble() / 2));
        data.setDirty();
        MapPackets.broadcast(level.getServer());
    }

    private static void advance(ServerLevel level, Data data) {
        var campaign = data.campaign;
        var village = Settlements.get(level).at(campaign.village()).orElse(null);
        // Somebody has already taken it, or set it free.
        if (village == null || Conquest.fallen(level, campaign.village()) == (campaign.side() == Side.EVIL)) {
            if (battle != null && village != null && campaign.side() == Side.GOOD) announce(level, village, campaign.side(), "won", 0);
            end();
            rest(level, data);
            return;
        }
        long now = level.getGameTime();
        if (battle != null) {
            var outcome = battle.turn(level);
            if (outcome == Battle.Outcome.FIGHTING) return;
            var players = battle.near(level);
            end();
            settle(level, data, village, outcome == Battle.Outcome.ABANDONED ? !holds(level, village, campaign.side()) : outcome == Battle.Outcome.TAKEN, players);
            return;
        }
        if (!data.called && campaign.arrives() - now <= LAST_CALL) {
            data.called = true;
            data.setDirty();
            announce(level, village, campaign.side(), "last_call", 1);
        }
        if (now < campaign.arrives() || Siege.active(village.center)) return;
        if (level.isPositionEntityTicking(village.center) && Battle.anybody(level, village)) {
            battle = new Battle(level, village, campaign.side());
            if (!data.begun) announce(level, village, campaign.side(), "begins", 0);
            data.begun = true;
            data.setDirty();
            return;
        }
        if (!data.begun) {
            data.begun = true;
            data.setDirty();
            announce(level, village, campaign.side(), "begins", 0);
        }
        if (now >= campaign.arrives() + PATIENCE) settle(level, data, village, !holds(level, village, campaign.side()), List.of());
    }

    /** Whether a village nobody helps beats off the army of {@code side}. */
    private static boolean holds(ServerLevel level, Settlement village, Side side) {
        return level.getRandom().nextDouble() < odds(village, side);
    }

    static double odds(Settlement village, Side side) {
        return side == Side.GOOD ? 0.5 : Math.clamp(0.35 + GuardKit.of(village.race).might() / 4_000, 0.35, 0.8);
    }

    private static void settle(ServerLevel level, Data data, Settlement village, boolean taken, List<ServerPlayer> players) {
        var side = data.campaign.side();
        if (side == Side.EVIL) {
            if (taken) Conquest.fall(level, village);
            else Conquest.held(level, village.center);
        } else if (taken) {
            Conquest.free(level, village.center);
        }
        announce(level, village, side, taken ? "won" : "lost", 0);
        for (var player : players) {
            if ((Battle.allegiance(player) == side) != taken) continue;
            Siege.reward(level, player, !taken ? "defend" : side == Side.EVIL ? "conquest" : "free");
            if (taken && side == Side.EVIL && rpg.medievalrpg.player.character.Betrayal.sworn(player) == Side.EVIL) rpg.medievalrpg.player.character.Betrayal.fulfil(player);
        }
        rest(level, data);
    }

    private static void end() {
        if (battle != null) battle.end();
        battle = null;
    }

    /** Tells everybody, each with how far it is from them; good news for one side is bad for the other. */
    /** Whether {@code player} is where the armies are fighting. */
    public static boolean around(ServerPlayer player) {
        return battle != null && battle.around(player);
    }

    private static void announce(ServerLevel level, Settlement village, Side side, String what, int minutes) {
        var name = VillageWelcome.name(level, village.nameKey());
        boolean over = what.equals("won") || what.equals("lost");
        for (var player : level.getServer().getPlayerList().getPlayers()) {
            boolean own = Sides.of(player) == side, good = what.equals("lost") != own;
            var text = Component.translatable("war.medievalrpg." + (side == Side.EVIL ? "legion." : "crown.") + what, name, minutes)
                    .withStyle(good ? ChatFormatting.GOLD : ChatFormatting.RED);
            if (!over && player.level() == level) {
                double x = village.center.getX() - player.getX(), z = village.center.getZ() - player.getZ();
                text.append(" ").append(Component.translatable("war.medievalrpg.where", (int) Math.hypot(x, z), direction(x, z), Component.keybind("key.medievalrpg.war")).withStyle(ChatFormatting.GRAY));
            }
            player.displayClientMessage(text, false);
            if (over) player.playNotifySound((good ? rpg.medievalrpg.sound.ModSounds.VICTORY : rpg.medievalrpg.sound.ModSounds.DEFEAT).get(), SoundSource.NEUTRAL, 0.8F, 1);
            else player.playNotifySound(rpg.medievalrpg.sound.ModSounds.horn(side == Side.EVIL), SoundSource.HOSTILE, 0.8F, 1);
        }
    }

    /** The point of the compass of a way {@code x} to the east and {@code z} to the south. */
    public static Component direction(double x, double z) {
        var names = new String[]{"e", "se", "s", "sw", "w", "nw", "n", "ne"};
        return Component.translatable("direction.medievalrpg." + names[Math.floorMod((int) Math.round(Math.atan2(z, x) / (Math.PI / 4)), 8)]);
    }

    // ---- events

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % TURN != 0) return;
        var data = Data.get(level);
        if (data.campaign != null) advance(level, data);
        else if (level.getGameTime() % 100 == 0) plan(level, data);
    }

    /** The troops of a battle that was cut short have nothing left to fight for. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof net.minecraft.world.entity.Mob soldier && Battle.troop(soldier)) event.setCanceled(true);
    }

    /** The army fights those who bear arms: the neighbours are left alone. */
    public static void onTarget(LivingChangeTargetEvent event) {
        if (event.getEntity() instanceof Renegade soldier && Battle.troop(soldier) && event.getNewAboutToBeSetTarget() instanceof Villager villager && !NpcLaw.guard(villager)) event.setCanceled(true);
    }

    public static void onStopped(ServerStoppedEvent event) {
        battle = null;
    }
}
