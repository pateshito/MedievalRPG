package rpg.medievalrpg.player.training;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.EnumMap;

public final class TrainingService {
    private final CharacterCatalog catalog;

    public TrainingService(CharacterCatalog catalog) {
        this.catalog = catalog;
    }

    public void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && isTrainingBlock(event.getPlacedBlock())) {
            var chunk = level.getChunkAt(event.getPos());
            chunk.getData(ModAttachments.PLACED_TRAINING_BLOCKS).add(event.getPos().asLong());
            chunk.setUnsaved(true);
        }
    }

    public void onKill(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Monster mob) || mob.getSpawnType() != MobSpawnType.NATURAL
                || !(event.getSource().getEntity() instanceof ServerPlayer player)
                || event.getSource().getDirectEntity() != player || !event.getSource().is(DamageTypes.PLAYER_ATTACK)) {
            return;
        }
        var weapon = player.getMainHandItem();
        TrainingTrack track = weapon.is(ItemTags.SWORDS) ? TrainingTrack.SWORDS
                : weapon.is(ItemTags.AXES) ? TrainingTrack.AXES : null;
        if (track != null && !mob.getPersistentData().getBoolean("medievalrpg:mastery_awarded")) {
            mob.getPersistentData().putBoolean("medievalrpg:mastery_awarded", true);
            award(player, track, 10);
        }
    }

    /** Returns false when the block was an ore or log placed by a player, which must not give any XP. */
    public boolean onHarvest(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        if (!isTrainingBlock(state)) {
            return true;
        }
        var chunk = level.getChunkAt(pos);
        if (chunk.getData(ModAttachments.PLACED_TRAINING_BLOCKS).remove(pos.asLong())) {
            chunk.setUnsaved(true);
            return false;
        }
        if (state.is(Tags.Blocks.ORES) && tool.is(ItemTags.PICKAXES)) {
            award(player, TrainingTrack.MINING, 10);
        } else if (state.is(BlockTags.LOGS) && tool.is(ItemTags.AXES)) {
            award(player, TrainingTrack.WOODCUTTING, 10);
        }
        return true;
    }

    private void award(ServerPlayer player, TrainingTrack track, int base) {
        if (player instanceof FakePlayer || player.isCreative() || player.isSpectator()) {
            return;
        }
        var race = player.getData(ModAttachments.PLAYER_PROFILE).character()
                .map(identity -> catalog.races().get(identity.race())).orElse(null);
        double bonus = race == null ? 1.0
                : (track.profession() ? race.professionAffinities() : race.masteryAffinities()).getOrDefault(track.id(), 1.0);
        var updated = new EnumMap<TrainingTrack, Integer>(TrainingTrack.class);
        updated.putAll(player.getData(ModAttachments.TRAINING_XP));
        int current = updated.getOrDefault(track, 0);
        int next = Math.min(1_000_000, current + track.experience(base, bonus));
        if (current == next) {
            return;
        }
        updated.put(track, next);
        player.setData(ModAttachments.TRAINING_XP, java.util.Map.copyOf(updated));
        player.displayClientMessage(Component.translatable("training.medievalrpg.gain",
                Component.translatable("training.medievalrpg." + track.getSerializedName()), next - current, track.rank(next)), true);
    }

    private static boolean isTrainingBlock(BlockState state) {
        return state.is(Tags.Blocks.ORES) || state.is(BlockTags.LOGS);
    }
}
