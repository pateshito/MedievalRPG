package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

/**
 * Skills and class quests. The server sends the owner a {@link Snapshot} after every change and {@link OpenQuests}
 * when it talks to an instructor or uses a guild board; the client asks to use a slot, equip, toggle a passive or act
 * on a quest, and the server validates everything.
 */
public final class SkillPackets {
    private static final StreamCodec<ByteBuf, ResourceLocation> ID = ByteBufCodecs.stringUtf8(96)
            .map(ResourceLocation::parse, ResourceLocation::toString);
    /** More skills than there will ever be: somebody who has had many classes keeps those of all. */
    private static final int MOST = 4096;
    private static Consumer<OpenQuests> showQuests = ignored -> {};

    private SkillPackets() {}

    public static void setScreenHandler(Consumer<OpenQuests> handler) {
        showQuests = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Snapshot.TYPE, Snapshot.CODEC, (packet, context) -> {
            var player = context.player();
            if (player.level().isClientSide()) {
                player.setData(ModAttachments.CLIENT_SKILLS, Optional.of(packet));
            }
        });
        registrar.playToClient(OpenQuests.TYPE, OpenQuests.CODEC, (packet, context) -> showQuests.accept(packet));
        registrar.playToServer(Use.TYPE, Use.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Medievalrpg.skills().use(player, packet.slot());
        });
        registrar.playToServer(Equip.TYPE, Equip.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) {
                Medievalrpg.skills().equip(player, packet.slot(), Optional.ofNullable(ResourceLocation.tryParse(packet.skill()))
                        .filter(id -> !packet.skill().isEmpty()));
            }
        });
        registrar.playToServer(Toggle.TYPE, Toggle.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Medievalrpg.skills().toggle(player, packet.skill(), packet.on());
        });
        registrar.playToServer(QuestAction.TYPE, QuestAction.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Medievalrpg.quests().act(player, packet.action(), packet.skill());
        });
    }

    /** When an equipped or unlocked active skill is ready again, and how long its last cooldown was, in ticks. */
    public record Cooldown(ResourceLocation skill, long readyAt, int duration) {
        static final StreamCodec<ByteBuf, Cooldown> CODEC = StreamCodec.composite(ID, Cooldown::skill,
                ByteBufCodecs.VAR_LONG, Cooldown::readyAt, ByteBufCodecs.VAR_INT, Cooldown::duration, Cooldown::new);
    }

    public record Quest(ResourceLocation skill, int progress, Optional<BlockPos> destination) {
        static final StreamCodec<ByteBuf, Quest> CODEC = StreamCodec.composite(ID, Quest::skill,
                ByteBufCodecs.VAR_INT, Quest::progress, ByteBufCodecs.optional(BlockPos.STREAM_CODEC), Quest::destination,
                Quest::new);
    }

    /** Everything the client shows about the owner's skills. {@code slots} holds "" for an empty slot. */
    public record Snapshot(String archetype, List<ResourceLocation> unlocked, List<String> slots,
                           List<ResourceLocation> disabled, List<Cooldown> cooldowns, List<Quest> quests)
            implements CustomPacketPayload {
        static final Type<Snapshot> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "skills"));
        static final StreamCodec<ByteBuf, Snapshot> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(96), Snapshot::archetype,
                ID.apply(ByteBufCodecs.list(MOST)), Snapshot::unlocked,
                ByteBufCodecs.stringUtf8(96).apply(ByteBufCodecs.list(8)), Snapshot::slots,
                ID.apply(ByteBufCodecs.list(MOST)), Snapshot::disabled,
                Cooldown.CODEC.apply(ByteBufCodecs.list(MOST)), Snapshot::cooldowns,
                Quest.CODEC.apply(ByteBufCodecs.list(16)), Snapshot::quests,
                Snapshot::new);

        public Optional<ResourceLocation> slot(int index) {
            if (index < 0 || index >= slots.size() || slots.get(index).isEmpty()) return Optional.empty();
            return Optional.ofNullable(ResourceLocation.tryParse(slots.get(index)));
        }

        public Optional<Quest> quest(ResourceLocation skill) {
            return quests.stream().filter(quest -> quest.skill().equals(skill)).findFirst();
        }

        public Optional<Cooldown> cooldown(ResourceLocation skill) {
            return cooldowns.stream().filter(cooldown -> cooldown.skill().equals(skill)).findFirst();
        }

        @Override
        public Type<Snapshot> type() {
            return TYPE;
        }
    }

    /** Opens the class quest screen; {@code giver} is the instructor's name, or empty for a guild board. */
    public record OpenQuests(String giver) implements CustomPacketPayload {
        static final Type<OpenQuests> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "open_quests"));
        static final StreamCodec<ByteBuf, OpenQuests> CODEC = ByteBufCodecs.stringUtf8(64).map(OpenQuests::new, OpenQuests::giver);

        @Override
        public Type<OpenQuests> type() {
            return TYPE;
        }
    }

    public record Use(int slot) implements CustomPacketPayload {
        static final Type<Use> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "use_skill"));
        static final StreamCodec<ByteBuf, Use> CODEC = ByteBufCodecs.VAR_INT.map(Use::new, Use::slot);

        @Override
        public Type<Use> type() {
            return TYPE;
        }
    }

    public record Equip(int slot, String skill) implements CustomPacketPayload {
        static final Type<Equip> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "equip_skill"));
        static final StreamCodec<ByteBuf, Equip> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Equip::slot,
                ByteBufCodecs.stringUtf8(96), Equip::skill, Equip::new);

        @Override
        public Type<Equip> type() {
            return TYPE;
        }
    }

    public record Toggle(ResourceLocation skill, boolean on) implements CustomPacketPayload {
        static final Type<Toggle> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "toggle_passive"));
        static final StreamCodec<ByteBuf, Toggle> CODEC = StreamCodec.composite(ID, Toggle::skill,
                ByteBufCodecs.BOOL, Toggle::on, Toggle::new);

        @Override
        public Type<Toggle> type() {
            return TYPE;
        }
    }

    /** Accept, abandon or hand in the class quest that unlocks {@code skill}. */
    public record QuestAction(Action action, ResourceLocation skill) implements CustomPacketPayload {
        public enum Action { ACCEPT, ABANDON, TURN_IN }

        static final Type<QuestAction> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "quest_action"));
        static final StreamCodec<ByteBuf, QuestAction> CODEC = StreamCodec.composite(
                ByteBufCodecs.idMapper(index -> Action.values()[Math.clamp(index, 0, Action.values().length - 1)],
                        Action::ordinal), QuestAction::action,
                ID, QuestAction::skill, QuestAction::new);

        @Override
        public Type<QuestAction> type() {
            return TYPE;
        }
    }
}
