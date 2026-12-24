package rpg.medievalrpg.networking;

import com.mojang.logging.LogUtils;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import org.slf4j.Logger;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.registry.ModAttachments;

public record ProfileSnapshot(long firstLoginEpochMillis) implements CustomPacketPayload {
    public static final String PROTOCOL = "33";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final Type<ProfileSnapshot> TYPE =
            new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "profile_snapshot"));
    static final StreamCodec<ByteBuf, ProfileSnapshot> CODEC = StreamCodec.of(
            (buffer, snapshot) -> buffer.writeLong(snapshot.firstLoginEpochMillis()),
            buffer -> new ProfileSnapshot(buffer.readLong()));

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(PROTOCOL).playToClient(TYPE, CODEC, ProfileSnapshot::receive);
    }

    private static void receive(ProfileSnapshot snapshot, IPayloadContext context) {
        var player = context.player();
        if (player.level().isClientSide() && snapshot.firstLoginEpochMillis() > 0) {
            player.setData(ModAttachments.CLIENT_FIRST_LOGIN, snapshot.firstLoginEpochMillis());
            LOGGER.debug("Applied Medieval RPG profile snapshot: {}", snapshot.firstLoginEpochMillis());
        }
    }

    @Override
    public Type<ProfileSnapshot> type() {
        return TYPE;
    }
}
