package rpg.medievalrpg.player.character;

import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.king.RoyalState;
import rpg.medievalrpg.npc.NpcGuilds;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.village.StarterSettlement;

/**
 * Changing sides, for the peoples that have people on both. Whoever reads the letter of the other side swears to it and has
 * to prove it: for the Legion, by taking a village; for the Crown, by killing the lord of a bastion. Then the king of the
 * side left knows them no more, nor do its guilds.
 */
public final class Betrayal {
    private static final String SWORN = "medievalrpg:sworn";

    private Betrayal() {}

    /** The side {@code player} has sworn to go over to and has not proved it yet, or null. */
    public static @Nullable Side sworn(Player player) {
        var kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        for (var side : Side.values()) if (side.getSerializedName().equals(kept.getString(SWORN)) && side != Sides.of(player)) return side;
        return null;
    }

    private static void swear(Player player, @Nullable Side side) {
        var data = player.getPersistentData();
        var kept = data.contains(Player.PERSISTED_NBT_TAG) ? data.getCompound(Player.PERSISTED_NBT_TAG) : new CompoundTag();
        if (side == null) kept.remove(SWORN);
        else kept.putString(SWORN, side.getSerializedName());
        data.put(Player.PERSISTED_NBT_TAG, kept);
    }

    /** Swears to go over to {@code side}; the key of why not, or null. */
    public static String begin(ServerPlayer player, Side side) {
        var character = player.getData(ModAttachments.PLAYER_PROFILE).character().orElse(null);
        if (character == null) return "nobody";
        if (Sides.of(player) == side) return "same";
        var race = CharacterCatalog.loadBuiltIn().races().get(character.race());
        if (race == null || !race.allegiance().allows(side)) return "race";
        if (sworn(player) == side) return "sworn";
        swear(player, side);
        player.displayClientMessage(Component.translatable("betrayal.medievalrpg.task." + side.getSerializedName()).withStyle(ChatFormatting.GOLD), false);
        return null;
    }

    /** The proof is given: from now on the player fights for the side they swore to. */
    public static void fulfil(ServerPlayer player) {
        var side = sworn(player);
        if (side == null) return;
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var left = Sides.of(player);
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withCharacter(profile.character().orElseThrow().withSide(side)));
        swear(player, null);
        NpcGuilds.expel(player, left);
        RoyalQuests.change(player, RoyalState.EMPTY);
        // Nobody wakes up in the capital of those they have betrayed.
        StarterSettlement.spawnInCapital(player, side, player.getScale()).ifPresentOrElse(
                pos -> player.setRespawnPosition(player.server.overworld().dimension(), pos, player.getYRot(), true, false),
                () -> player.setRespawnPosition(player.server.overworld().dimension(), null, 0, false, false));
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 1, side == Side.EVIL ? 0.6F : 1);
        player.displayClientMessage(Component.translatable("betrayal.medievalrpg.done." + side.getSerializedName()).withStyle(side == Side.EVIL ? ChatFormatting.DARK_RED : ChatFormatting.AQUA), false);
        Milestones.grant(player, "betrayal");
    }

    /** The lord of a bastion killed by one of the Legion who has sworn to the Crown. */
    public static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Lord lord && lord.kind() != LordKind.DARK_KING && !lord.free() && event.getSource().getEntity() instanceof ServerPlayer player && sworn(player) == Side.GOOD) fulfil(player);
    }
}
