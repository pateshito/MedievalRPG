package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells clients the race and look of every player they can see, so they draw that player with the race's model. A
 * player without a character yet keeps the vanilla look.
 */
public final class RaceLooks {
    /** What a client knows of a player: the race, the class (for the clothes) and the look chosen at creation. */
    public record PlayerLook(ResourceLocation race, ResourceLocation archetype, CharacterAppearance appearance) {}

    /** On the client: the look of each player entity id it has been told about. */
    private static final Map<Integer, PlayerLook> CLIENT = new ConcurrentHashMap<>();

    private RaceLooks() {}

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Look.TYPE, Look.CODEC, (packet, context) -> {
            if (packet.race().isPresent()) {
                CLIENT.put(packet.entity(), new PlayerLook(packet.race().get(), packet.archetype().orElse(null), packet.appearance()));
            } else {
                CLIENT.remove(packet.entity());
            }
        });
    }

    /** The race and look a client was told for this player entity, if any. */
    public static Optional<PlayerLook> look(int entity) {
        return Optional.ofNullable(CLIENT.get(entity));
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    private static Look look(ServerPlayer player) {
        var character = player.getData(ModAttachments.PLAYER_PROFILE).character();
        return new Look(player.getId(), character.map(identity -> identity.race()), character.map(identity -> identity.archetype()),
                character.map(identity -> identity.appearance()).orElse(CharacterAppearance.DEFAULT));
    }

    /** Sends the player's race to the player and everyone tracking them. */
    public static void broadcast(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, look(player));
    }

    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, look(target));
        }
    }

    record Look(int entity, Optional<ResourceLocation> race, Optional<ResourceLocation> archetype, CharacterAppearance appearance)
            implements CustomPacketPayload {
        private static final StreamCodec<ByteBuf, ResourceLocation> ID = ByteBufCodecs.stringUtf8(96)
                .map(ResourceLocation::parse, ResourceLocation::toString);
        static final Type<Look> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "race_look"));
        static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Look::entity,
                ByteBufCodecs.optional(ID), Look::race,
                ByteBufCodecs.optional(ID), Look::archetype,
                CharacterAppearance.STREAM_CODEC, Look::appearance,
                Look::new);

        @Override
        public Type<Look> type() {
            return TYPE;
        }
    }
}
