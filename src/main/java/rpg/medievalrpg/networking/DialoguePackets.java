package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

import java.util.function.Consumer;

/**
 * Conversación con un aldeano: el servidor abre la ventana y el cliente pide desde ella las acciones del aldeano
 * (comerciar, misiones, familia).
 */
public final class DialoguePackets {
    /** Distancia máxima para seguir hablando con un aldeano. */
    public static final double REACH = 8;
    private static Consumer<Open> screen = ignored -> {};
    /** El jugador cierra la conversación: el aldeano vuelve a lo suyo. */
    public static final int END = 0;
    public static final int FAMILY = 1;
    public static final int TRADE = 2;
    public static final int QUESTS = 4;
    /** El aldeano admite charla: bromas, halagos, historias... que suben o bajan la amistad. */
    public static final int SOCIAL = 8;
    /** El aldeano ofrece un encargo, o el jugador tiene uno suyo pendiente. */
    public static final int ERRANDS = 16;
    /** El maestro del gremio de la capital: da el salvoconducto de la Torre. */
    public static final int ROYAL_PASS = 32;
    /** One of the family of the player goes with them, or stays at home. */
    public static final int FOLLOW = 64, STAY = 128;
    /** A traveller is asked to settle in the village of the player, or a neighbour of it to go along with them. */
    public static final int SETTLE = 256, ESCORT = 512;
    private static ActionHandler actions = (player, villager, action) -> {};
    private static InteractHandler interactions = (player, villager, interaction) -> {};
    private static Consumer<Reply> replies = ignored -> {};

    /** Formas de hablarle a un aldeano, en el orden de los botones; el servidor y el cliente usan el índice. */
    public static final java.util.List<String> INTERACTIONS =
            java.util.List.of("chat", "joke", "compliment", "story", "ask", "cheer");
    /** Resultados de una interacción. */
    public static final int BAD = 0, GOOD = 1, GREAT = 2, TIRED = 3;

    @FunctionalInterface
    public interface ActionHandler {
        void act(ServerPlayer player, AbstractVillager villager, int action);
    }

    @FunctionalInterface
    public interface InteractHandler {
        void interact(ServerPlayer player, AbstractVillager villager, int topic);
    }

    private DialoguePackets() {}

    public static void setInteractHandler(InteractHandler handler) {
        interactions = handler;
    }

    public static void setReplyHandler(Consumer<Reply> handler) {
        replies = handler;
    }

    public static void setScreenHandler(Consumer<Open> handler) {
        screen = handler;
    }

    public static void setActionHandler(ActionHandler handler) {
        actions = handler;
    }

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToClient(Open.TYPE, Open.CODEC, (packet, context) -> screen.accept(packet));
        registrar.playToServer(Action.TYPE, Action.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player
                    && player.serverLevel().getEntity(packet.entityId()) instanceof AbstractVillager villager
                    && villager.isAlive() && player.distanceToSqr(villager) <= REACH * REACH) {
                actions.act(player, villager, packet.action());
            }
        });
        registrar.playToServer(Interact.TYPE, Interact.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player
                    && player.serverLevel().getEntity(packet.entityId()) instanceof AbstractVillager villager
                    && villager.isAlive() && player.distanceToSqr(villager) <= REACH * REACH
                    && packet.topic() >= 0 && packet.topic() < rpg.medievalrpg.npc.SocialTopics.ALL.size()) {
                interactions.interact(player, villager, packet.topic());
            }
        });
        registrar.playToClient(Reply.TYPE, Reply.CODEC, (packet, context) -> replies.accept(packet));
    }

    /**
     * Abre la conversación. {@code voice} es el ordinal de {@link rpg.medievalrpg.npc.NpcVoice} y {@code race} la ruta
     * de la raza, que da el timbre (humano para los aldeanos sin identidad del mod); {@code actions}
     * suma {@link #FAMILY}, {@link #TRADE}, {@link #QUESTS} y {@link #SOCIAL} según lo que ofrezca y {@code state}
     * dice su carácter, su ánimo y la amistad con el jugador. Un nombre vacío o una edad negativa significan que el
     * aldeano no tiene identidad del mod (aldeanos vanilla, comerciante ambulante).
     */
    public record Open(int entityId, String name, int years, int voice, String race, int actions, State state)
            implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:dialogue_open"));
        static final StreamCodec<ByteBuf, Open> CODEC = net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs.composite(
                ByteBufCodecs.VAR_INT, Open::entityId,
                ByteBufCodecs.stringUtf8(96), Open::name,
                ByteBufCodecs.VAR_INT.map(years -> years - 1, years -> years + 1), Open::years,
                ByteBufCodecs.VAR_INT, Open::voice,
                ByteBufCodecs.stringUtf8(32), Open::race,
                ByteBufCodecs.VAR_INT, Open::actions,
                State.CODEC, Open::state,
                Open::new);

        public boolean child() {
            return years >= 0 && years < 18;
        }

        public boolean offers(int action) {
            return (actions & action) != 0;
        }

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    public record Action(int entityId, int action) implements CustomPacketPayload {
        public static final Type<Action> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:dialogue_action"));
        static final StreamCodec<ByteBuf, Action> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Action::entityId,
                ByteBufCodecs.VAR_INT, Action::action,
                Action::new);

        @Override
        public Type<Action> type() {
            return TYPE;
        }
    }

    /**
     * Cómo está el aldeano con el jugador. {@code lines} elige el grupo de saludos (su carácter, niño, amigo, hostil,
     * comerciante), {@code personality} es su carácter, {@code mood} su ánimo de -2 a 2 y {@code friendship} la
     * amistad con el jugador, de -100 a 100.
     */
    public record State(String lines, String personality, int mood, int friendship) {
        static final StreamCodec<ByteBuf, State> CODEC = StreamCodec.composite(
                ByteBufCodecs.stringUtf8(32), State::lines,
                ByteBufCodecs.stringUtf8(16), State::personality,
                ByteBufCodecs.VAR_INT.map(mood -> mood - 2, mood -> mood + 2), State::mood,
                ByteBufCodecs.VAR_INT.map(friendship -> friendship - 100, friendship -> friendship + 100), State::friendship,
                State::new);
    }

    /** El jugador le dice al aldeano la frase {@code topic}, un índice de {@link rpg.medievalrpg.npc.SocialTopics#ALL}. */
    public record Interact(int entityId, int topic) implements CustomPacketPayload {
        public static final Type<Interact> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:dialogue_interact"));
        static final StreamCodec<ByteBuf, Interact> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Interact::entityId,
                ByteBufCodecs.VAR_INT, Interact::topic,
                Interact::new);

        @Override
        public Type<Interact> type() {
            return TYPE;
        }
    }

    /**
     * Cómo le ha sentado al aldeano: {@code lines} es el prefijo de las frases con que contesta, {@code outcome} es
     * {@link #BAD}, {@link #GOOD}, {@link #GREAT} o {@link #TIRED} (ya no quiere hablar más por ahora), {@code change}
     * lo que ha cambiado la amistad y {@code state} cómo queda.
     */
    public record Reply(int entityId, String lines, int outcome, int change, State state)
            implements CustomPacketPayload {
        public static final Type<Reply> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:dialogue_reply"));
        static final StreamCodec<ByteBuf, Reply> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT, Reply::entityId,
                ByteBufCodecs.stringUtf8(64), Reply::lines,
                ByteBufCodecs.VAR_INT, Reply::outcome,
                ByteBufCodecs.VAR_INT.map(change -> change - 100, change -> change + 100), Reply::change,
                State.CODEC, Reply::state,
                Reply::new);

        @Override
        public Type<Reply> type() {
            return TYPE;
        }
    }
}
