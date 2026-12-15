package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Optional;

/** Server to client: the owner's current and maximum mana and stamina, for the HUD. */
public final class VitalsPackets {
    private VitalsPackets() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, context) -> {
            var player = context.player();
            if (player.level().isClientSide()) {
                player.setData(ModAttachments.CLIENT_VITALS, Optional.of(packet));
            }
        });
    }

    public record Snapshot(float mana, float maxMana, float stamina, float maxStamina) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "vitals"));
        static final StreamCodec<ByteBuf, Snapshot> CODEC = StreamCodec.composite(
                ByteBufCodecs.FLOAT, Snapshot::mana, ByteBufCodecs.FLOAT, Snapshot::maxMana,
                ByteBufCodecs.FLOAT, Snapshot::stamina, ByteBufCodecs.FLOAT, Snapshot::maxStamina, Snapshot::new);

        /** True if both snapshots show the same whole numbers. */
        public boolean sameDisplay(Snapshot other) {
            return (int) mana == (int) other.mana && (int) maxMana == (int) other.maxMana
                    && (int) stamina == (int) other.stamina && (int) maxStamina == (int) other.maxStamina;
        }

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }
}
