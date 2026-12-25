package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.Difficulty;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.dragon.Raids;
import rpg.medievalrpg.npc.NpcLifeSettings;
import rpg.medievalrpg.npc.Onslaught;
import rpg.medievalrpg.npc.War;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.sound.ModSounds;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Those who come for the village of a player: the armies of the other side, pirates if it has a harbour, and dragons.
 * They are always announced, and the time goes by only while its founder is playing. What they burn is mended by itself,
 * nobody dies of it, and a village that is beaten takes two days to get over it.
 */
public final class Perils {
    static final int WARNING = 6_000, LAST_CALL = 1_200, PATIENCE = 2_400;
    /** How long a village that was beaten neither works for others nor receives anybody. */
    static final long RECOVERS = 48_000;
    private static final int TURN = 10;
    /** The battles going on; after a restart they begin again. */
    private static final Map<BlockPos, Onslaught> BATTLES = new HashMap<>();

    private Perils() {}

    static void onStopped() {
        BATTLES.clear();
    }

    /** Whether {@code player} is where a village is being defended. */
    public static boolean around(ServerPlayer player) {
        return !BATTLES.isEmpty() && BATTLES.values().stream().anyMatch(battle -> battle.around(player));
    }

    static boolean fighting(Hold hold) {
        return BATTLES.containsKey(hold.center);
    }

    @Nullable
    static Onslaught battle(Hold hold) {
        return BATTLES.get(hold.center);
    }

    /** Whether somebody is on their way or already there. */
    static boolean threatened(Hold hold) {
        return !hold.perils.getString("who").isEmpty();
    }

    /** Minutes until they arrive. */
    static int minutes(Hold hold) {
        return Math.max(0, (hold.perils.getInt("left") + 1_199) / 1_200);
    }

    static void tick(ServerLevel level, Hold hold) {
        if (level.getGameTime() % TURN != 0) return;
        var battle = BATTLES.get(hold.center);
        if (battle != null) {
            var outcome = battle.turn(level);
            if (outcome != Onslaught.Outcome.GOES_ON) end(level, hold, outcome == Onslaught.Outcome.WON, battle.near(level));
            return;
        }
        var tag = hold.perils;
        boolean playing = level.getServer().getPlayerList().getPlayer(hold.owner) != null;
        if (!playing) return;
        if (threatened(hold)) {
            int left = tag.getInt("left") - TURN;
            tag.putInt("left", left);
            if (left <= LAST_CALL && left > LAST_CALL - TURN) announce(level, hold, "near", 1);
            if (left > 0) return;
            var village = Holds.village(level, hold);
            if (level.isPositionEntityTicking(hold.table) && Onslaught.anybody(level, village)) {
                begin(level, hold);
            } else if (left < -PATIENCE) {
                // Nobody has come to help: it depends on the guards.
                int guards = (int) Steward.workers(level, hold, Kind.BARRACKS).stream().filter(one -> hold.folk(one.id()).wounded == 0).count();
                end(level, hold, level.random.nextDouble() < Math.min(0.9, 0.35 + guards * 0.12), List.of());
            }
            return;
        }
        int days = NpcLifeSettings.HOLD_DAYS.get();
        if (days == 0 || level.getDifficulty() == Difficulty.PEACEFUL || hold.rank == Rank.CAMP || hold.people < 3 || level.getGameTime() < hold.weary) return;
        if (!tag.contains("next")) rest(level, hold);
        int next = tag.getInt("next") - TURN;
        tag.putInt("next", next);
        if (next > 0) return;
        rest(level, hold);
        // A dragon looks after itself: it says that it comes, and leaves when it has had enough.
        if (level.random.nextInt(4) == 0 && Raids.visit(level, Holds.village(level, hold), WARNING)) return;
        threaten(level, hold, hold.has(Kind.HARBOUR) && level.random.nextInt(2) == 0 ? "pirates" : "army", WARNING);
    }

    private static void rest(ServerLevel level, Hold hold) {
        hold.perils.putInt("next", (int) (Steward.DAY * Math.max(1, NpcLifeSettings.HOLD_DAYS.get()) * (0.75 + level.random.nextDouble() / 2)));
    }

    /** {@code who}, an army or pirates, will be there in {@code ticks}. */
    static void threaten(ServerLevel level, Hold hold, String who, int ticks) {
        hold.perils.putString("who", who);
        hold.perils.putInt("left", ticks);
        announce(level, hold, "comes", Math.max(1, ticks / 1_200));
        Holds.get(level.getServer()).setDirty();
    }

    private static Side foe(Hold hold) {
        return hold.side == Side.EVIL ? Side.GOOD : Side.EVIL;
    }

    static void begin(ServerLevel level, Hold hold) {
        int waves = hold.rank == Rank.CITY ? 3 : 2;
        double strength = switch (hold.rank) {
            case CAMP, VILLAGE -> 0.6;
            case TOWN -> 0.85;
            case CITY -> 1.1;
        };
        BATTLES.put(hold.center, new Onslaught(level, Holds.village(level, hold), foe(hold), hold.perils.getString("who").equals("pirates"), waves, strength));
        announce(level, hold, "here", 0);
        level.playSound(null, hold.table, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 5, 0.8F);
    }

    private static void end(ServerLevel level, Hold hold, boolean won, List<ServerPlayer> there) {
        var battle = BATTLES.remove(hold.center);
        if (battle != null) battle.end();
        String who = hold.perils.getString("who");
        hold.perils.remove("who");
        rest(level, hold);
        if (won) {
            hold.fame += 2;
            for (var player : there) if (hold.member(player.getUUID()) || rpg.medievalrpg.player.character.Sides.of(player) == hold.side) {
                Onslaught.reward(level, player);
                if (hold.member(player.getUUID())) Milestones.grant(player, "hold_defended");
            }
        } else hold.weary = level.getGameTime() + RECOVERS;
        var text = Component.translatable("hold.medievalrpg.peril." + who + (won ? ".won" : ".lost"), Component.literal(hold.name).withStyle(ChatFormatting.WHITE)).withStyle(won ? ChatFormatting.GOLD : ChatFormatting.RED);
        hold.tell(level.getDayTime() / Steward.DAY, text);
        for (var player : Holds.members(level, hold)) {
            player.sendSystemMessage(text);
            if (!won) player.sendSystemMessage(Component.translatable("hold.medievalrpg.peril.recovers").withStyle(ChatFormatting.GRAY));
            player.playNotifySound((won ? ModSounds.VICTORY : ModSounds.DEFEAT).get(), SoundSource.NEUTRAL, 0.8F, 1);
        }
        Holds.get(level.getServer()).setDirty();
    }

    private static void announce(ServerLevel level, Hold hold, String what, int minutes) {
        String who = hold.perils.getString("who");
        if (who.equals("army")) who = foe(hold) == Side.EVIL ? "legion" : "crown";
        for (var player : Holds.members(level, hold)) {
            var text = Component.translatable("hold.medievalrpg.peril." + who + "." + what, Component.literal(hold.name).withStyle(ChatFormatting.WHITE), minutes).withStyle(ChatFormatting.RED);
            double x = hold.table.getX() - player.getX(), z = hold.table.getZ() - player.getZ();
            if (player.level() == level && Math.hypot(x, z) > 80) text.append(" ").append(Component.translatable("dragon.medievalrpg.raid.where", (int) Math.hypot(x, z), War.direction(x, z)).withStyle(ChatFormatting.GRAY));
            player.sendSystemMessage(text);
            player.playNotifySound(ModSounds.horn(foe(hold) == Side.EVIL), SoundSource.HOSTILE, 0.8F, 1);
        }
    }
}
