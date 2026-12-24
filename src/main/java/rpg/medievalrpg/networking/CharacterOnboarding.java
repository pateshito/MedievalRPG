package rpg.medievalrpg.networking;

import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.network.Connection;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.ConfigurationTask;
import net.minecraft.server.network.ServerConfigurationPacketListenerImpl;
import net.neoforged.neoforge.network.configuration.ICustomConfigurationTask;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.event.RegisterConfigurationTasksEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import rpg.medievalrpg.mixin.PlayerListStorageAccess;
import rpg.medievalrpg.player.PlayerProfile;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.RacialScale;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.Capital;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.village.DarkCapital;
import rpg.medievalrpg.village.RandomStart;
import rpg.medievalrpg.village.StartPlace;
import rpg.medievalrpg.village.StarterSettlement;

import java.io.IOException;
import java.nio.file.NoSuchFileException;
import java.util.HashMap;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;

public final class CharacterOnboarding {
    private static final ConfigurationTask.Type TASK = new ConfigurationTask.Type(ResourceLocation.parse("medievalrpg:character_creation"));
    private static final Map<Connection, Session> SESSIONS = new WeakHashMap<>();
    private static Consumer<IPayloadContext> openScreen = ignored -> {};
    private final Map<Connection, Awaiting> awaitingSettlement = new HashMap<>();
    /** New characters that appeared at the world spawn because the place they chose could not be prepared. */
    private static final Map<java.util.UUID, StartPlace> WITHOUT_START = new HashMap<>();

    /** A confirmed character waiting for the place where it starts; {@code random} is null unless it is a random one. */
    private record Awaiting(IPayloadContext context, ResourceLocation race, Side side, StartPlace start, RandomStart random) {}
    private final CharacterCatalog catalog;
    private final ProgressionService progression;

    public CharacterOnboarding(CharacterCatalog catalog, ProgressionService progression) {
        this.catalog = catalog;
        this.progression = progression;
    }

    public static void setScreenHandler(Consumer<IPayloadContext> handler) {
        openScreen = handler;
    }

    public void registerPackets(RegisterPayloadHandlersEvent event) {
        var registration = event.registrar(ProfileSnapshot.PROTOCOL);
        registration.configurationToClient(Prompt.TYPE, StreamCodec.unit(Prompt.INSTANCE),
                (packet, context) -> openScreen.accept(context));
        registration.configurationToServer(CharacterPackets.Create.TYPE, CharacterPackets.Create.CODEC, this::confirm);
    }

    public void registerTask(RegisterConfigurationTasksEvent event) {
        if (!(event.getListener() instanceof ServerConfigurationPacketListenerImpl listener)
                || !(listener.getMainThreadEventLoop() instanceof MinecraftServer server)) {
            return;
        }
        event.register(new ICustomConfigurationTask() {
            @Override
            public Type type() {
                return TASK;
            }

            @Override
            public void run(Consumer<CustomPacketPayload> sender) {
                server.execute(() -> openTask(server, listener, sender));
            }
        });
    }

    private void openTask(MinecraftServer server, ServerConfigurationPacketListenerImpl listener,
                          Consumer<CustomPacketPayload> sender) {
        if (!listener.isAcceptingMessages()) {
            return;
        }
        try {
            if (!needsCharacter(server, listener)) {
                listener.finishCurrentTask(TASK);
                return;
            }
            synchronized (SESSIONS) {
                SESSIONS.put(listener.getConnection(), new Session(this, null, StartPlace.RACE_VILLAGE, null));
            }
            sender.accept(Prompt.INSTANCE);
        } catch (IOException | RuntimeException ex) {
            rpg.medievalrpg.Medievalrpg.logCharacterLoadFailure(ex);
            listener.disconnect(Component.translatable("creation.medievalrpg.profile_error"));
        }
    }

    private boolean needsCharacter(MinecraftServer server, ServerConfigurationPacketListenerImpl listener) throws IOException {
        var owner = listener.getOwner();
        var data = server.isSingleplayerOwner(owner) ? server.getWorldData().getLoadedPlayerTag() : null;
        if (data == null) {
            var directory = ((PlayerListStorageAccess) server.getPlayerList()).medievalrpg$getStorage().getPlayerDir().toPath();
            try {
                data = NbtIo.readCompressed(directory.resolve(owner.getId() + ".dat"), NbtAccounter.create(32L * 1024 * 1024));
            } catch (NoSuchFileException ignored) {
                try {
                    data = NbtIo.readCompressed(directory.resolve(owner.getId() + ".dat_old"), NbtAccounter.create(32L * 1024 * 1024));
                } catch (NoSuchFileException absent) {
                    return true;
                }
            }
        }
        var stored = data.getCompound("neoforge:attachments").get("medievalrpg:player_profile");
        if (stored == null) {
            return true;
        }
        var profile = PlayerProfile.SERIALIZER.read(null, stored, server.registryAccess());
        if (profile.canCreateCharacter()) {
            return true;
        }
        if (profile.character().isEmpty()) {
            throw new IOException("Invalid saved Medieval RPG character profile");
        }
        return false;
    }

    private void confirm(CharacterPackets.Create packet, IPayloadContext context) {
        synchronized (SESSIONS) {
            var session = SESSIONS.get(context.connection());
            if (session == null || session.identity != null) {
                return;
            }
            if (!catalog.allows(packet.race(), packet.archetype())
                    || !catalog.allows(packet.race(), packet.side()) || !packet.start().open(packet.side())
                    || !packet.appearance().valid()) {
                context.reply(Prompt.INSTANCE);
                return;
            }
            SESSIONS.put(context.connection(), new Session(this,
                    new CharacterIdentity("", packet.race(), packet.archetype(), packet.appearance(), packet.side()), packet.start(), null));
        }
        var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
        if (server != null) {
            // Only what this character needs is built: its village if it starts there, or the capital.
            if (packet.start() == StartPlace.RACE_VILLAGE) StarterSettlement.requestStarter(server.overworld(), packet.race());
            else if (packet.start() == StartPlace.CAPITAL && packet.side() == Side.EVIL) DarkCapital.want();
            else if (packet.start() == StartPlace.CAPITAL) Capital.want();
        }
        var random = packet.start() == StartPlace.RANDOM ? new RandomStart(catalog.races().get(packet.race()).scale(packet.appearance().height())) : null;
        awaitingSettlement.put(context.connection(), new Awaiting(context, packet.race(), packet.side(), packet.start(), random));
    }

    public void onTick(ServerTickEvent.Post event) {
        if (awaitingSettlement.isEmpty()) return;
        var level = event.getServer().overworld();
        awaitingSettlement.entrySet().removeIf(entry -> {
            if (!entry.getKey().isConnected()) return true;
            var waiting = entry.getValue();
            boolean ready = switch (waiting.start()) {
                case RACE_VILLAGE -> !StarterSettlement.preparing(level, waiting.race());
                case CAPITAL -> waiting.side() == Side.EVIL ? !DarkCapital.pending(level) : !Capital.pending(level);
                case RANDOM -> waiting.random().advance(level);
            };
            if (!ready) return false;
            if (waiting.random() != null && waiting.random().found() != null) {
                synchronized (SESSIONS) {
                    SESSIONS.computeIfPresent(entry.getKey(), (connection, session) ->
                            new Session(session.onboarding, session.identity, session.start, waiting.random().found()));
                }
            }
            // Without the place (a superflat world has no slope for a dwarf hold) the character still joins: it appears at the world spawn and is told why.
            entry.getValue().context().finishCurrentTask(TASK);
            return true;
        });
    }

    /** Tells a new character that appeared at the world spawn why it is not where it chose to start. */
    public static void onLogin(ServerPlayer player) {
        StartPlace missing;
        synchronized (WITHOUT_START) {
            missing = WITHOUT_START.remove(player.getUUID());
        }
        if (missing != null) player.sendSystemMessage(Component.translatable("creation.medievalrpg.unavailable." + missing.key()
                + (missing == StartPlace.CAPITAL && rpg.medievalrpg.player.character.Sides.evil(player) ? ".evil" : "")));
    }

    public void onStopping(ServerStoppingEvent event) {
        awaitingSettlement.clear();
    }

    public static void applyBeforeSpawn(Connection connection, ServerPlayer player) {
        Session session;
        synchronized (SESSIONS) {
            session = SESSIONS.remove(connection);
        }
        if (session == null || session.identity == null) {
            return;
        }
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        // The character takes the player's account name.
        var updated = profile.createCharacter(session.identity.withName(player.getGameProfile().getName()));
        if (updated.isEmpty()) {
            return;
        }
        var race = session.onboarding.catalog.races().get(session.identity.race());
        double scale = race.scale(session.identity.appearance().height());
        var start = switch (session.start) {
            case RACE_VILLAGE -> StarterSettlement.spawn(player, session.identity.race(), scale);
            case CAPITAL -> StarterSettlement.spawnInCapital(player, session.identity.side(), scale);
            case RANDOM -> java.util.Optional.ofNullable(session.place);
        };
        start.ifPresent(pos -> {
            player.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            // They also come back here when they die, until they sleep in a bed.
            player.setRespawnPosition(player.level().dimension(), pos, player.getYRot(), true, false);
        });
        if (start.isEmpty()) {
            synchronized (WITHOUT_START) {
                WITHOUT_START.put(player.getUUID(), session.start);
            }
        }
        if (!RacialScale.applyAtSpawn(player, scale)) {
            // The character is created anyway: its size is applied on login as soon as there is room around it.
            com.mojang.logging.LogUtils.getLogger().warn("No room for the {} size of {} at {}; it grows once there is",
                    session.identity.race(), player.getGameProfile().getName(), player.blockPosition());
        }
        player.setData(ModAttachments.PLAYER_PROFILE, updated.orElseThrow());
        session.onboarding.progression.applyCharacterAttributes(player);
    }

    /** {@code place} is where a random start was found, or null. */
    private record Session(CharacterOnboarding onboarding, CharacterIdentity identity, StartPlace start,
                           net.minecraft.core.BlockPos place) {}

    private record Prompt() implements CustomPacketPayload {
        private static final Prompt INSTANCE = new Prompt();
        private static final Type<Prompt> TYPE = new Type<>(ResourceLocation.parse("medievalrpg:begin_character_creation"));

        @Override
        public Type<Prompt> type() {
            return TYPE;
        }
    }
}
