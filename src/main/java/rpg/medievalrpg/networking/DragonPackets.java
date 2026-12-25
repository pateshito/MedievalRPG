package rpg.medievalrpg.networking;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentSerialization;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.DragonTalk;

import java.util.List;
import java.util.function.Consumer;

/** What a dragon says and what may be answered. The server alone knows what each answer does. */
public final class DragonPackets {
    private static Consumer<Line> handler = ignored -> {};
    private static Consumer<Spikes> spikes = ignored -> {};

    private DragonPackets() {}

    public static void setHandler(Consumer<Line> lines) {
        handler = lines;
    }

    public static void setSpikes(Consumer<Spikes> drawn) {
        spikes = drawn;
    }

    /** Everybody near sees the ground break around {@code at}. */
    public static void erupt(net.minecraft.server.level.ServerLevel level, int kind, net.minecraft.world.phys.Vec3 at, float radius, boolean wave) {
        PacketDistributor.sendToPlayersNear(level, null, at.x, at.y, at.z, 80, new Spikes(kind, at.toVector3f(), radius, wave, level.random.nextInt()));
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Line.TYPE, Line.CODEC, (packet, context) -> handler.accept(packet));
        registrar.playToClient(Spikes.TYPE, Spikes.CODEC, (packet, context) -> spikes.accept(packet));
        registrar.playToServer(Pick.TYPE, Pick.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) DragonTalk.pick(player, packet.option());
        });
    }

    public static void send(ServerPlayer player, Line line) {
        if (!(player instanceof FakePlayer) && player.connection != null) PacketDistributor.sendToPlayer(player, line);
    }

    private static <T extends CustomPacketPayload> CustomPacketPayload.Type<T> named(String name) {
        return new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name));
    }

    /** The dragon {@code entity}, of the element {@code kind}, says {@code text}. With no answers there is nothing more to say. */
    public record Line(int entity, int kind, Component name, Component text, List<Component> answers) implements CustomPacketPayload {
        static final Type<Line> TYPE = named("dragon_line");
        static final StreamCodec<RegistryFriendlyByteBuf, Line> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Line::entity, ByteBufCodecs.VAR_INT, Line::kind, ComponentSerialization.STREAM_CODEC, Line::name,
                ComponentSerialization.STREAM_CODEC, Line::text, ComponentSerialization.STREAM_CODEC.apply(ByteBufCodecs.list(12)), Line::answers, Line::new);

        @Override
        public Type<Line> type() {
            return TYPE;
        }
    }

    /** Shards of the element {@code kind} break out of the ground: a cluster around {@code at}, or a wave that runs from it as far as {@code radius}. Only to be seen. */
    public record Spikes(int kind, org.joml.Vector3f at, float radius, boolean wave, int seed) implements CustomPacketPayload {
        static final Type<Spikes> TYPE = named("dragon_spikes");
        static final StreamCodec<RegistryFriendlyByteBuf, Spikes> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Spikes::kind, ByteBufCodecs.VECTOR3F, Spikes::at, ByteBufCodecs.FLOAT, Spikes::radius,
                ByteBufCodecs.BOOL, Spikes::wave, ByteBufCodecs.INT, Spikes::seed, Spikes::new);

        @Override
        public Type<Spikes> type() {
            return TYPE;
        }
    }

    /** The answer number {@code option}; -1 if the player just walked away. */
    public record Pick(int option) implements CustomPacketPayload {
        static final Type<Pick> TYPE = named("dragon_pick");
        static final StreamCodec<RegistryFriendlyByteBuf, Pick> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Pick::option, Pick::new);

        @Override
        public Type<Pick> type() {
            return TYPE;
        }
    }
}
