package rpg.medievalrpg.networking;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.wardrobe.Outfit;
import rpg.medievalrpg.player.wardrobe.Part;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tells clients the race and look of every player they can see, so they draw that player with the race's model. A
 * player without a character yet keeps the vanilla look.
 */
public final class RaceLooks {
    /**
     * What a client knows of a player: the race, the class (for the clothes), the look chosen at creation, the
     * armour slots it hides (a bit per {@link EquipmentSlot#getIndex()}), how it wants to be drawn ({@link #OWN_SKIN},
     * {@link #GAME_MOTION}) and the looks and dyes it chose.
     */
    public record PlayerLook(ResourceLocation race, ResourceLocation archetype, CharacterAppearance appearance, int hiddenArmor, int style,
                             Outfit outfit) {
        public static final int OWN_SKIN = 1, GAME_MOTION = 2;

        /** Drawn by the game, with the skin of its account and the armour it wears. */
        public boolean ownSkin() {
            return (style & OWN_SKIN) != 0;
        }

        /** Its race's model moves as the game moves people. */
        public boolean gameMotion() {
            return (style & GAME_MOTION) != 0;
        }

        /** The armour look shown on {@code slot}, or an empty text for the clothes of the class. */
        public String armor(EquipmentSlot slot) {
            var part = Part.of(slot);
            return part == null || hides(slot) ? "" : outfit.look(part);
        }

        public boolean hides(EquipmentSlot slot) {
            return (hiddenArmor >> slot.getIndex() & 1) != 0;
        }
    }

    /** On the client: the armour slots the local player hides, known even before it has a character. */
    private static volatile int ownHidden;

    /** On the client: the look of each player entity id it has been told about. */
    private static final Map<Integer, PlayerLook> CLIENT = new ConcurrentHashMap<>();

    private RaceLooks() {}

    static void register(PayloadRegistrar registrar) {
        registrar.playToClient(Look.TYPE, Look.CODEC, (packet, context) -> {
            if (context.player() != null && context.player().getId() == packet.entity()) {
                ownHidden = packet.hiddenArmor();
            }
            if (packet.race().isPresent()) {
                CLIENT.put(packet.entity(), new PlayerLook(packet.race().get(), packet.archetype().orElse(null),
                        packet.appearance(), packet.hiddenArmor(), packet.style(), packet.outfit()));
            } else {
                CLIENT.remove(packet.entity());
            }
        });
        registrar.playToServer(HideArmor.TYPE, HideArmor.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player && packet.slot() >= 0 && packet.slot() < 4) {
                int hidden = player.getData(ModAttachments.HIDDEN_ARMOR) ^ (1 << packet.slot());
                player.setData(ModAttachments.HIDDEN_ARMOR, hidden);
                broadcast(player);
            }
        });
        registrar.playToServer(DrawAs.TYPE, DrawAs.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) drawAs(player, packet.style());
        });
        registrar.playToServer(ChooseLook.TYPE, ChooseLook.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Wardrobe.change(player, wardrobe -> wardrobe.choose(packet.part(), packet.key()));
        });
        registrar.playToServer(DyeLook.TYPE, DyeLook.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Wardrobe.change(player, wardrobe -> wardrobe.wear(wardrobe.worn()
                    .with(packet.part(), new Outfit.Dye(packet.plates(), packet.trims()))));
        });
        registrar.playToServer(OutfitAction.TYPE, OutfitAction.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) Wardrobe.change(player, wardrobe -> switch (packet.action()) {
                case OutfitAction.SAVE -> wardrobe.save(packet.name());
                case OutfitAction.WEAR -> wardrobe.wearSaved(packet.index());
                case OutfitAction.FORGET -> wardrobe.forget(packet.index());
                case OutfitAction.CLASS_CLOTHES -> wardrobe.wear(Outfit.CLASS_CLOTHES);
                default -> wardrobe;
            });
        });
    }

    /** Everyone who sees {@code player} draws it like this from now on. */
    static void drawAs(ServerPlayer player, int style) {
        int asked = style & (PlayerLook.OWN_SKIN | PlayerLook.GAME_MOTION);
        if (player.getData(ModAttachments.DRAWN_AS) == asked) return;
        player.setData(ModAttachments.DRAWN_AS, asked);
        broadcast(player);
    }

    /** On the client: tells the server how the local player wants to be drawn. */
    public static void drawAs(boolean ownSkin, boolean gameMotion) {
        PacketDistributor.sendToServer(new DrawAs((ownSkin ? PlayerLook.OWN_SKIN : 0) | (gameMotion ? PlayerLook.GAME_MOTION : 0)));
    }

    /** On the client: asks to show a look, or the clothes of the class if {@code key} is empty. */
    public static void choose(Part part, String key) {
        PacketDistributor.sendToServer(new ChooseLook(part, key));
    }

    public static void dye(Part part, Outfit.Dye dye) {
        PacketDistributor.sendToServer(new DyeLook(part, dye.plates(), dye.trims()));
    }

    /** On the client: keeps what is worn as an outfit of that name. */
    public static void saveOutfit(String name) {
        PacketDistributor.sendToServer(new OutfitAction(OutfitAction.SAVE, 0, name));
    }

    public static void wearOutfit(int index) {
        PacketDistributor.sendToServer(new OutfitAction(OutfitAction.WEAR, index, ""));
    }

    public static void forgetOutfit(int index) {
        PacketDistributor.sendToServer(new OutfitAction(OutfitAction.FORGET, index, ""));
    }

    public static void wearClassClothes() {
        PacketDistributor.sendToServer(new OutfitAction(OutfitAction.CLASS_CLOTHES, 0, ""));
    }

    /** On the client: whether the local player hides the armour of {@code slot}. */
    public static boolean ownHides(EquipmentSlot slot) {
        return (ownHidden >> slot.getIndex() & 1) != 0;
    }

    /** On the client: asks the server to show or hide the armour of {@code slot}. */
    public static void toggleOwn(EquipmentSlot slot) {
        ownHidden ^= 1 << slot.getIndex(); // shown at once, the server confirms
        PacketDistributor.sendToServer(new HideArmor(slot.getIndex()));
    }

    /** The race and look a client was told for this player entity, if any. */
    public static Optional<PlayerLook> look(int entity) {
        return Optional.ofNullable(CLIENT.get(entity));
    }

    public static void clearClient() {
        CLIENT.clear();
    }

    private static Look look(ServerPlayer player) {
        var character = player.getData(ModAttachments.PLAYER_PROFILE).character();
        return new Look(player.getId(), character.map(identity -> identity.race()), character.map(identity -> identity.archetype()),
                character.map(identity -> identity.appearance()).orElse(CharacterAppearance.DEFAULT),
                player.getData(ModAttachments.HIDDEN_ARMOR), player.getData(ModAttachments.DRAWN_AS),
                player.getData(ModAttachments.WARDROBE).worn());
    }

    /** Sends the player's race to the player and everyone tracking them. */
    public static void broadcast(ServerPlayer player) {
        PacketDistributor.sendToPlayersTrackingEntityAndSelf(player, look(player));
    }

    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (event.getTarget() instanceof ServerPlayer target && event.getEntity() instanceof ServerPlayer viewer) {
            PacketDistributor.sendToPlayer(viewer, look(target));
        }
    }

    record Look(int entity, Optional<ResourceLocation> race, Optional<ResourceLocation> archetype, CharacterAppearance appearance,
                int hiddenArmor, int style, Outfit outfit) implements CustomPacketPayload {
        private static final StreamCodec<ByteBuf, ResourceLocation> ID = ByteBufCodecs.stringUtf8(96)
                .map(ResourceLocation::parse, ResourceLocation::toString);
        static final Type<Look> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "race_look"));
        private static final StreamCodec<ByteBuf, Optional<ResourceLocation>> MAYBE = ByteBufCodecs.optional(ID);
        static final StreamCodec<ByteBuf, Look> CODEC = StreamCodec.of((buffer, look) -> {
            ByteBufCodecs.VAR_INT.encode(buffer, look.entity);
            MAYBE.encode(buffer, look.race);
            MAYBE.encode(buffer, look.archetype);
            CharacterAppearance.STREAM_CODEC.encode(buffer, look.appearance);
            ByteBufCodecs.VAR_INT.encode(buffer, look.hiddenArmor);
            ByteBufCodecs.VAR_INT.encode(buffer, look.style);
            Outfit.STREAM_CODEC.encode(buffer, look.outfit);
        }, buffer -> new Look(ByteBufCodecs.VAR_INT.decode(buffer), MAYBE.decode(buffer), MAYBE.decode(buffer),
                CharacterAppearance.STREAM_CODEC.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer), ByteBufCodecs.VAR_INT.decode(buffer),
                Outfit.STREAM_CODEC.decode(buffer)));

        @Override
        public Type<Look> type() {
            return TYPE;
        }
    }

    /** From a client: how its player wants to be drawn. */
    record DrawAs(int style) implements CustomPacketPayload {
        static final Type<DrawAs> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "draw_as"));
        static final StreamCodec<ByteBuf, DrawAs> CODEC = ByteBufCodecs.VAR_INT.map(DrawAs::new, DrawAs::style);

        @Override
        public Type<DrawAs> type() {
            return TYPE;
        }
    }

    /** From a client: the look for a part, empty for the clothes of the class. */
    record ChooseLook(Part part, String key) implements CustomPacketPayload {
        static final Type<ChooseLook> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "choose_look"));
        static final StreamCodec<ByteBuf, ChooseLook> CODEC = StreamCodec.composite(Part.STREAM_CODEC, ChooseLook::part,
                ByteBufCodecs.stringUtf8(256), ChooseLook::key, ChooseLook::new);

        @Override
        public Type<ChooseLook> type() {
            return TYPE;
        }
    }

    /** From a client: the dyes of the armour on a part. */
    record DyeLook(Part part, int plates, int trims) implements CustomPacketPayload {
        static final Type<DyeLook> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dye_look"));
        static final StreamCodec<ByteBuf, DyeLook> CODEC = StreamCodec.composite(Part.STREAM_CODEC, DyeLook::part,
                ByteBufCodecs.INT, DyeLook::plates, ByteBufCodecs.INT, DyeLook::trims, DyeLook::new);

        @Override
        public Type<DyeLook> type() {
            return TYPE;
        }
    }

    /** From a client: what to do with an outfit. */
    record OutfitAction(int action, int index, String name) implements CustomPacketPayload {
        static final int SAVE = 0, WEAR = 1, FORGET = 2, CLASS_CLOTHES = 3;
        static final Type<OutfitAction> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "outfit_action"));
        static final StreamCodec<ByteBuf, OutfitAction> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, OutfitAction::action,
                ByteBufCodecs.VAR_INT, OutfitAction::index, ByteBufCodecs.stringUtf8(64), OutfitAction::name, OutfitAction::new);

        @Override
        public Type<OutfitAction> type() {
            return TYPE;
        }
    }

    /** From a client: show or hide the armour of a slot (its {@link EquipmentSlot#getIndex()}). */
    record HideArmor(int slot) implements CustomPacketPayload {
        static final Type<HideArmor> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "hide_armor"));
        static final StreamCodec<ByteBuf, HideArmor> CODEC = ByteBufCodecs.VAR_INT.map(HideArmor::new, HideArmor::slot);

        @Override
        public Type<HideArmor> type() {
            return TYPE;
        }
    }
}
