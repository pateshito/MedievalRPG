package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.BreedPowers;

import java.util.function.Consumer;

/** The key of the races and species: a player asks to use what theirs has, and everybody near sees the tongue of a frog. */
public final class BreedPackets {
    private static Consumer<Tongue> handler = ignored -> {};
    private static Consumer<Rest> rests = ignored -> {};

    private BreedPackets() {}

    public static void setTongueHandler(Consumer<Tongue> tongues) {
        handler = tongues;
    }

    public static void setRestHandler(Consumer<Rest> handler) {
        rests = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Use.TYPE, Use.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) BreedPowers.use(player);
        });
        registrar.playToClient(Tongue.TYPE, Tongue.CODEC, (packet, context) -> handler.accept(packet));
        registrar.playToClient(Rest.TYPE, Rest.CODEC, (packet, context) -> rests.accept(packet));
    }

    public static void rest(ServerPlayer player, int left, int whole) {
        if (player.connection != null) PacketDistributor.sendToPlayer(player, new Rest(left, whole));
    }

    public static void show(ServerPlayer frog, @Nullable Entity caught, Vec3 end) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(frog, new Tongue(frog.getId(), caught == null ? -1 : caught.getId(), (float) end.x, (float) end.y, (float) end.z));
    }

    public record Use() implements CustomPacketPayload {
        static final Type<Use> TYPE = new Type<>(id("species_key"));
        static final StreamCodec<ByteBuf, Use> CODEC = StreamCodec.unit(new Use());

        @Override
        public Type<Use> type() {
            return TYPE;
        }
    }

    /** From the mouth of {@code frog} to {@code caught}, or to a place if it caught nothing (-1). */
    public record Tongue(int frog, int caught, float x, float y, float z) implements CustomPacketPayload {
        static final Type<Tongue> TYPE = new Type<>(id("frog_tongue_shown"));
        static final StreamCodec<ByteBuf, Tongue> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Tongue::frog, ByteBufCodecs.VAR_INT, Tongue::caught,
                ByteBufCodecs.FLOAT, Tongue::x, ByteBufCodecs.FLOAT, Tongue::y, ByteBufCodecs.FLOAT, Tongue::z, Tongue::new);

        @Override
        public Type<Tongue> type() {
            return TYPE;
        }
    }

    /** The ticks the player must still wait to use their key again, of the {@code whole} there are after a use. */
    public record Rest(int left, int whole) implements CustomPacketPayload {
        static final Type<Rest> TYPE = new Type<>(id("species_rest"));
        static final StreamCodec<ByteBuf, Rest> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Rest::left, ByteBufCodecs.VAR_INT, Rest::whole, Rest::new);

        @Override
        public Type<Rest> type() {
            return TYPE;
        }
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }
}
