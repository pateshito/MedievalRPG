package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.StartPlace;

import java.util.Optional;

public final class CharacterPackets {
    private CharacterPackets() {}

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        RaceLooks.register(registrar);
        registrar.playToClient(Status.TYPE, Status.CODEC, (packet, context) -> {
            if (context.player().level().isClientSide()) {
                context.player().setData(ModAttachments.CHARACTER_STATUS, packet);
            }
        });
    }

    public static void synchronize(ServerPlayer player) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        PacketDistributor.sendToPlayer(player, new Status(profile.canCreateCharacter(), profile.character()));
        RaceLooks.broadcast(player);
    }

    public record Status(boolean pending, Optional<CharacterIdentity> identity) implements CustomPacketPayload {
        private static final Type<Status> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "character_status"));
        public static final Status UNKNOWN = new Status(false, Optional.empty());
        static final StreamCodec<ByteBuf, Status> CODEC = StreamCodec.composite(
                ByteBufCodecs.BOOL, Status::pending,
                ByteBufCodecs.optional(IDENTITY), Status::identity,
                Status::new);

        @Override
        public Type<Status> type() {
            return TYPE;
        }
    }

    private static final StreamCodec<ByteBuf, ResourceLocation> ID = ByteBufCodecs.stringUtf8(96)
            .map(ResourceLocation::parse, ResourceLocation::toString);
    private static final StreamCodec<ByteBuf, CharacterIdentity> IDENTITY = StreamCodec.composite(
            ByteBufCodecs.stringUtf8(64), CharacterIdentity::name, ID, CharacterIdentity::race, ID, CharacterIdentity::archetype,
            CharacterAppearance.STREAM_CODEC, CharacterIdentity::appearance, Side.STREAM_CODEC, CharacterIdentity::side, CharacterIdentity::new);

    /** The character the player chose and where it starts. It has no name: the character takes the player's account name. */
    public record Create(ResourceLocation race, ResourceLocation archetype, CharacterAppearance appearance, Side side, StartPlace start)
            implements CustomPacketPayload {
        static final Type<Create> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "create_character"));
        static final StreamCodec<ByteBuf, Create> CODEC = StreamCodec.composite(
                ID, Create::race, ID, Create::archetype, CharacterAppearance.STREAM_CODEC, Create::appearance, Side.STREAM_CODEC, Create::side,
                StartPlace.CODEC, Create::start, Create::new);

        @Override
        public Type<Create> type() {
            return TYPE;
        }
    }
}
