package rpg.medievalrpg.registry;

import net.neoforged.bus.api.IEventBus;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.codec.ByteBufCodecs;
import rpg.medievalrpg.npc.NpcIdentity;
import com.mojang.serialization.DataResult;
import com.mojang.serialization.Codec;
import rpg.medievalrpg.player.training.TrainingTrack;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;
import rpg.medievalrpg.item.CoinPouchItem;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.PlayerProfile;

import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.networking.CharacterPackets;

import java.util.Optional;
import java.util.function.Supplier;

public final class ModAttachments {
    private static final DeferredRegister<AttachmentType<?>> TYPES =
            DeferredRegister.create(NeoForgeRegistries.Keys.ATTACHMENT_TYPES, Medievalrpg.MODID);

    public static final Supplier<AttachmentType<PlayerProfile>> PLAYER_PROFILE = TYPES.register("player_profile",
            () -> AttachmentType.builder(() -> PlayerProfile.create(System.currentTimeMillis()))
                    .serialize(PlayerProfile.SERIALIZER)
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<Long>> CLIENT_FIRST_LOGIN = TYPES.register("client_first_login",
            () -> AttachmentType.builder(() -> 0L).build());

    public static final Supplier<AttachmentType<Optional<ProgressionPackets.Snapshot>>> CLIENT_PROGRESSION =
            TYPES.register("client_progression",
                    () -> AttachmentType.<Optional<ProgressionPackets.Snapshot>>builder(Optional::empty).build());

    public static final Supplier<AttachmentType<CharacterPackets.Status>> CHARACTER_STATUS =
            TYPES.register("character_status", () -> AttachmentType.builder(() -> CharacterPackets.Status.UNKNOWN).build());

    public static final Supplier<AttachmentType<ItemStack>> EQUIPPED_POUCH = TYPES.register("equipped_pouch",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY)
                    .serialize(ItemStack.OPTIONAL_CODEC.validate(stack ->
                            stack.isEmpty() || stack.getCount() == 1 && stack.getItem() instanceof CoinPouchItem
                                    ? DataResult.success(stack)
                                    : DataResult.error(() -> "The equipped coin pouch slot only holds one coin pouch")))
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<ItemStack>> EQUIPPED_BACK = TYPES.register("equipped_back",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY)
                    .serialize(ItemStack.OPTIONAL_CODEC.validate(stack -> stack.getCount() <= 1
                            ? DataResult.success(stack)
                            : DataResult.error(() -> "The back accessory slot holds a single item")))
                    .copyOnDeath()
                    .build());

    public static final Supplier<AttachmentType<Map<TrainingTrack, Integer>>> TRAINING_XP =
            TYPES.register("training_xp", () -> AttachmentType.<Map<TrainingTrack, Integer>>builder(Map::of)
                    .serialize(Codec.unboundedMap(TrainingTrack.CODEC, Codec.intRange(0, 1_000_000)))
                    .copyOnDeath().build());

    /** Professions the player has learned from a master, in learning order. Their XP stays in {@link #TRAINING_XP}. */
    public static final Supplier<AttachmentType<java.util.List<TrainingTrack>>> LEARNED_PROFESSIONS =
            TYPES.register("learned_professions", () -> AttachmentType.<java.util.List<TrainingTrack>>builder(() -> java.util.List.of())
                    .serialize(TrainingTrack.CODEC.listOf().xmap(list -> list.stream().filter(TrainingTrack::profession)
                            .distinct().toList(), java.util.List::copyOf), learned -> !learned.isEmpty())
                    .copyOnDeath().build());

    public static final Supplier<AttachmentType<Set<Long>>> PLACED_TRAINING_BLOCKS =
            TYPES.register("placed_training_blocks", () -> AttachmentType.<Set<Long>>builder(() -> new HashSet<>())
                    .serialize(Codec.LONG.listOf().xmap(HashSet::new, java.util.ArrayList::new), placed -> !placed.isEmpty())
                    .build());

    public static final Supplier<AttachmentType<Optional<NpcIdentity>>> NPC_IDENTITY =
            TYPES.register("npc_identity", () -> AttachmentType.<Optional<NpcIdentity>>builder(Optional::empty)
                    .serialize(NpcIdentity.CODEC.xmap(Optional::of, Optional::orElseThrow), Optional::isPresent)
                    .sync(ByteBufCodecs.optional(ByteBufCodecs.fromCodec(NpcIdentity.CODEC)))
                    .build());

    private ModAttachments() {}

    public static void register(IEventBus modBus) {
        TYPES.register(modBus);
    }
}
