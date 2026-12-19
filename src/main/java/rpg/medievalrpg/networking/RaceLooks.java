package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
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
    /**
     * What a client knows of a player: the race, the class (for the clothes), the look chosen at creation and the
     * armour slots it hides (a bit per {@link EquipmentSlot#getIndex()}).
     */
    public record PlayerLook(ResourceLocation race, ResourceLocation archetype, CharacterAppearance appearance, int hiddenArmor) {
        public boolean hides(EquipmentSlot slot) {
            return (hiddenArmor >> slot.getIndex() & 1) != 0;
        }
    }

    /** On the client: the armour slots the local player hides, known even before it has a character. */
    private static volatile int ownHidden;

    /** On the client: the look of each player entity id it has been told about. */
    private static final Map<Integer, PlayerLook> CLIENT = new ConcurrentHashMap<>();

    private RaceLooks() {}

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Look.TYPE, Look.CODEC, (packet, context) -> {
            if (context.player() != null && context.player().getId() == packet.entity()) {
                ownHidden = packet.hiddenArmor();
            }
            if (packet.race().isPresent()) {
                CLIENT.put(packet.entity(), new PlayerLook(packet.race().get(), packet.archetype().orElse(null),
                        packet.appearance(), packet.hiddenArmor()));
            } else {
                CLIENT.remove(packet.entity());
            }
        });
        registrar.playToServer(HideArmor.TYPE, HideArmor.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player && packet.slot() >= 0 && packet.slot() < 4) {
                int hidden = player.getData(ModAttachments.HIDDEN_ARMOR) ^ (1 << packet.slot());
                player.setData(ModAttachments.HIDDEN_ARMOR, hidden);
                broadcast(player);
            }
        });
    }

    /** On the client: whether the local player hides the armour of {@code slot}. */
    public static boolean ownHides(EquipmentSlot slot) {
        return (ownHidden >> slot.getIndex() & 1) != 0;
    }

    /** On the client: asks the server to show or hide the armour of {@code slot}. */
    public static void toggleOwn(EquipmentSlot slot) {
        ownHidden ^= 1 << slot.getIndex(); // shown at once, the server confirms
        PacketDistributor.sendToServer(new HideArmor(slot.getIndex()));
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
                character.map(identity -> identity.appearance()).orElse(CharacterAppearance.DEFAULT),
                player.getData(ModAttachments.HIDDEN_ARMOR));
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

    record Look(int entity, Optional<ResourceLocation> race, Optional<ResourceLocation> archetype, CharacterAppearance appearance,
                int hiddenArmor) implements CustomPacketPayload {
        private static final StreamCodec<ByteBuf, ResourceLocation> ID = ByteBufCodecs.stringUtf8(96)
                .map(ResourceLocation::parse, ResourceLocation::toString);
        static final Type<Look> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "race_look"));
        static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Look::entity,
                ByteBufCodecs.optional(ID), Look::race,
                ByteBufCodecs.optional(ID), Look::archetype,
                CharacterAppearance.STREAM_CODEC, Look::appearance,
                ByteBufCodecs.VAR_INT, Look::hiddenArmor,
                Look::new);

        @Override
        public Type<Look> type() {
            return TYPE;
        }
    }

    /** From a client: show or hide the armour of a slot (its {@link EquipmentSlot#getIndex()}). */
    record HideArmor(int slot) implements CustomPacketPayload {
        static final Type<HideArmor> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "hide_armor"));
        static final StreamCodec<ByteBuf, HideArmor> CODEC = ByteBufCodecs.VAR_INT.map(HideArmor::new, HideArmor::slot);

        @Override
        public Type<HideArmor> type() {
            return TYPE;
        }
    }
}
