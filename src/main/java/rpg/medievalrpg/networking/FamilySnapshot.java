package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.List;
import java.util.function.Consumer;

public record FamilySnapshot(List<Entry> relatives) implements CustomPacketPayload {
    private static final Type<FamilySnapshot> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:npc_family"));
    private static final StreamCodec<ByteBuf, FamilySnapshot> CODEC = Entry.CODEC
            .apply(ByteBufCodecs.list(32)).map(FamilySnapshot::new, FamilySnapshot::relatives);
    private static Consumer<FamilySnapshot> screen = ignored -> {};

    public FamilySnapshot {
        relatives = List.copyOf(relatives);
    }

    public static void setScreenHandler(Consumer<FamilySnapshot> handler) {
        screen = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        event.registrar(ProfileSnapshot.PROTOCOL).playToClient(TYPE, CODEC, (packet, context) -> screen.accept(packet));
    }

    @Override
    public Type<FamilySnapshot> type() {
        return TYPE;
    }

    public record Entry(String name, String relation, int years, boolean alive) {
        private static final StreamCodec<ByteBuf, Entry> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(96), Entry::name,
                ByteBufCodecs.stringUtf8(16), Entry::relation,
                ByteBufCodecs.VAR_INT, Entry::years,
                ByteBufCodecs.BOOL, Entry::alive,
                Entry::new);
    }
}
