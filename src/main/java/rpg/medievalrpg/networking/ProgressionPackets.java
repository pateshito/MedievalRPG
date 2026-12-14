package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.progression.ProgressionState;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.EnumMap;
import java.util.Map;
import java.util.Optional;

public final class ProgressionPackets {
    private ProgressionPackets() {}

    public static void register(RegisterPayloadHandlersEvent event, ProgressionService service) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, context) -> {
            var player = context.player();
            if (player.level().isClientSide()) {
                player.setData(ModAttachments.CLIENT_PROGRESSION, Optional.of(packet));
            }
        });
        registrar.playToServer(Assign.TYPE, Assign.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                service.assign(player, packet.revision(), packet.investments());
            }
        });
    }

    private static void writePoints(ByteBuf buffer, Map<RpgAttribute, Integer> points) {
        for (var attribute : RpgAttribute.values()) {
            buffer.writeInt(points.getOrDefault(attribute, 0));
        }
    }

    private static Map<RpgAttribute, Integer> readPoints(ByteBuf buffer) {
        var points = new EnumMap<RpgAttribute, Integer>(RpgAttribute.class);
        for (var attribute : RpgAttribute.values()) {
            int amount = buffer.readInt();
            if (amount != 0) {
                points.put(attribute, amount);
            }
        }
        return points;
    }

    public record Snapshot(ProgressionState state, int nextLevelXp) implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "progression_snapshot"));
        static final StreamCodec<ByteBuf, Snapshot> CODEC = StreamCodec.of((buffer, packet) -> {
            var state = packet.state();
            buffer.writeInt(state.level());
            buffer.writeInt(state.xp());
            buffer.writeInt(state.earnedPoints());
            buffer.writeLong(state.revision());
            buffer.writeInt(packet.nextLevelXp());
            writePoints(buffer, state.invested());
        }, buffer -> {
            int level = buffer.readInt();
            int xp = buffer.readInt();
            int earned = buffer.readInt();
            long revision = buffer.readLong();
            int nextLevelXp = buffer.readInt();
            return new Snapshot(new ProgressionState(level, xp, earned, revision, readPoints(buffer)), nextLevelXp);
        });

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }

    public record Assign(long revision, Map<RpgAttribute, Integer> investments) implements CustomPacketPayload {
        public static final Type<Assign> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "assign_attributes"));
        static final StreamCodec<ByteBuf, Assign> CODEC = StreamCodec.of((buffer, packet) -> {
            buffer.writeLong(packet.revision());
            writePoints(buffer, packet.investments());
        }, buffer -> new Assign(buffer.readLong(), readPoints(buffer)));

        public Assign {
            investments = Map.copyOf(investments);
        }

        @Override
        public Type<Assign> type() {
            return TYPE;
        }
    }
}
