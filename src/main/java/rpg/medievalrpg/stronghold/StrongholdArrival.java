package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Tells players whose stronghold they have just walked into. It is told again only after they have gone well away. */
public final class StrongholdArrival {
    private static final int CHECK_TICKS = 20, LEFT_TICKS = 600;

    private record Visit(long chunk, int seen) {}

    private final Map<UUID, Visit> visits = new HashMap<>();

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || player.isSpectator() || player.tickCount % CHECK_TICKS != 0) return;
        var level = player.serverLevel();
        var pos = player.blockPosition();
        int now = level.getServer().getTickCount();
        var visit = visits.get(player.getUUID());
        if (visit != null && now - visit.seen() > LEFT_TICKS) visits.remove(player.getUUID());
        if (!level.structureManager().hasAnyStructureAt(pos)) return;
        var structures = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (var start : level.structureManager().startsForStructure(new ChunkPos(pos), structure -> structures.wrapAsHolder(structure).is(StrongholdStructure.TAG))) {
            if (!start.getBoundingBox().isInside(pos) || !(start.getStructure() instanceof StrongholdStructure stronghold)) continue;
            visit = visits.put(player.getUUID(), new Visit(start.getChunkPos().toLong(), now));
            if (visit == null || visit.chunk() != start.getChunkPos().toLong()) announce(player, stronghold);
            return;
        }
    }

    private static void announce(ServerPlayer player, StrongholdStructure stronghold) {
        boolean great = stronghold.kind() == StrongholdStructure.Kind.CAPITAL, bastion = stronghold.kind() == StrongholdStructure.Kind.BASTION;
        if (stronghold.kind() == StrongholdStructure.Kind.HALL || stronghold.kind() == StrongholdStructure.Kind.HARBOUR || stronghold.kind() == StrongholdStructure.Kind.ISLE) {
            player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 60, 25));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("stronghold.medievalrpg." + stronghold.plan()).withStyle(ChatFormatting.GOLD)));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
            player.playNotifySound(stronghold.kind() == StrongholdStructure.Kind.ISLE ? SoundEvents.RAID_HORN.value() : SoundEvents.BELL_BLOCK, SoundSource.AMBIENT, 1, stronghold.kind() == StrongholdStructure.Kind.ISLE ? 0.5F : 0.8F);
            return;
        }
        if (stronghold.kind() == StrongholdStructure.Kind.LAIR) {
            int stage = LairPlans.stage(stronghold.plan());
            var name = Component.translatable("stronghold.medievalrpg." + (stage == rpg.medievalrpg.dragon.DragonStage.LAST ? stronghold.plan() : stronghold.plan().substring(0, stronghold.plan().length() - 2)));
            player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 60, 25));
            player.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("dragon.medievalrpg.stage", name, stage).withStyle(ChatFormatting.GOLD)));
            player.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
            player.displayClientMessage(Component.translatable("dragon.medievalrpg.tiptoe").withStyle(ChatFormatting.GRAY), true);
            // Its owner is heard from outside.
            for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) if (stronghold.plan().startsWith(LairPlans.PREFIX + kind.getSerializedName())) {
                player.playNotifySound(rpg.medievalrpg.dragon.DragonVoice.SNORE.of(kind, stage), SoundSource.AMBIENT, 0.8F, 0.9F * rpg.medievalrpg.dragon.DragonVoice.SNORE.pitch(stage));
            }
            return;
        }
        // To its own people the sign of the city welcomes them.
        if (great && rpg.medievalrpg.player.character.Sides.evil(player)) return;
        var name = Component.translatable("stronghold.medievalrpg." + stronghold.plan()).withStyle(ChatFormatting.DARK_RED);
        player.connection.send(new ClientboundSetTitlesAnimationPacket(15, 60, 25));
        // The name of a fort is too long for the great letters of a title.
        player.connection.send(new ClientboundSetSubtitleTextPacket(great ? Component.empty() : name));
        player.connection.send(new ClientboundSetTitleTextPacket(great ? name : Component.literal("☠").withStyle(ChatFormatting.DARK_RED)));
        player.playNotifySound(great || bastion ? SoundEvents.WITHER_SPAWN : SoundEvents.RAID_HORN.value(), SoundSource.AMBIENT, great || bastion ? 0.5F : 1, 0.7F);
    }

    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        visits.remove(event.getEntity().getUUID());
    }
}
