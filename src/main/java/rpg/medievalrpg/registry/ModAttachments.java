package rpg.medievalrpg.registry;

import net.neoforged.bus.api.IEventBus;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.codec.ByteBufCodecs;
import rpg.medievalrpg.npc.NpcIdentity;
import com.mojang.serialization.Codec;
import rpg.medievalrpg.player.training.TrainingTrack;
import java.util.Set;
import java.util.HashSet;
import java.util.Map;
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

    /** Armour slots whose piece the player chose not to show: a bit per slot (feet, legs, chest, head). */
    public static final Supplier<AttachmentType<Integer>> HIDDEN_ARMOR = TYPES.register("hidden_armor",
            () -> AttachmentType.builder(() -> 0).serialize(com.mojang.serialization.Codec.INT).copyOnDeath().build());

    /** How the player wants to be drawn: the bits of {@link rpg.medievalrpg.networking.RaceLooks.PlayerLook#style}. */
    public static final Supplier<AttachmentType<Integer>> DRAWN_AS = TYPES.register("drawn_as",
            () -> AttachmentType.builder(() -> 0).serialize(Codec.INT, style -> style != 0).copyOnDeath().build());

    /** The armour looks unlocked and those chosen. Kept on death; only its owner is told, RaceLooks tells the others what they see. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.player.wardrobe.Wardrobe>> WARDROBE = TYPES.register("wardrobe",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.player.wardrobe.Wardrobe.EMPTY)
                    .serialize(rpg.medievalrpg.player.wardrobe.Wardrobe.CODEC, state -> !state.equals(rpg.medievalrpg.player.wardrobe.Wardrobe.EMPTY))
                    .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(rpg.medievalrpg.player.wardrobe.Wardrobe.CODEC))
                    .copyOnDeath().build());

    /** Whether the player has had the adventurer's manual and which first steps are done. Kept on death; only its owner is told. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.manual.Manual.State>> MANUAL = TYPES.register("manual",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.manual.Manual.State.EMPTY)
                    .serialize(rpg.medievalrpg.manual.Manual.State.CODEC, state -> !state.equals(rpg.medievalrpg.manual.Manual.State.EMPTY))
                    .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(rpg.medievalrpg.manual.Manual.State.CODEC))
                    .copyOnDeath().build());

    /** How far the player is in the main story. Kept on death; only its owner is told. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.story.StoryState>> STORY = TYPES.register("story",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.story.StoryState.EMPTY)
                    .serialize(rpg.medievalrpg.story.StoryState.CODEC, state -> !state.equals(rpg.medievalrpg.story.StoryState.EMPTY))
                    .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(rpg.medievalrpg.story.StoryState.CODEC))
                    .copyOnDeath().build());

    /** What a human has learned by hunting. Kept on death; only its owner is told. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.hunter.HunterState>> HUNTER = TYPES.register("hunter",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.hunter.HunterState.EMPTY)
                    .serialize(rpg.medievalrpg.hunter.HunterState.CODEC, state -> !state.equals(rpg.medievalrpg.hunter.HunterState.EMPTY))
                    .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(rpg.medievalrpg.hunter.HunterState.CODEC))
                    .copyOnDeath().build());

    /** What a beast master shares with their beasts. Kept on death. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.special.Bond>> BOND = TYPES.register("bond",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.special.Bond.EMPTY)
                    .serialize(rpg.medievalrpg.special.Bond.CODEC, bond -> !bond.equals(rpg.medievalrpg.special.Bond.EMPTY)).copyOnDeath().build());

    /** What an engineer specialises in. Kept on death; only its owner is told, as the robot tells the others. */
    public static final Supplier<AttachmentType<Optional<rpg.medievalrpg.robot.Specialty>>> SPECIALTY = TYPES.register("specialty",
            () -> AttachmentType.<Optional<rpg.medievalrpg.robot.Specialty>>builder(Optional::empty)
                    .serialize(rpg.medievalrpg.robot.Specialty.CODEC.optionalFieldOf("specialty").codec(), Optional::isPresent)
                    .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(rpg.medievalrpg.robot.Specialty.CODEC.optionalFieldOf("specialty").codec()))
                    .copyOnDeath().build());

    /** What a dwarf has learned of runes. Kept on death; only its owner is told. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.rune.ForgeState>> FORGE = TYPES.register("forge",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.rune.ForgeState.EMPTY)
                    .serialize(rpg.medievalrpg.rune.ForgeState.CODEC, state -> !state.equals(rpg.medievalrpg.rune.ForgeState.EMPTY))
                    .sync((holder, to) -> holder == to, ByteBufCodecs.fromCodec(rpg.medievalrpg.rune.ForgeState.CODEC))
                    .copyOnDeath().build());

    public static final Supplier<AttachmentType<Long>> CLIENT_FIRST_LOGIN = TYPES.register("client_first_login",
            () -> AttachmentType.builder(() -> 0L).build());

    public static final Supplier<AttachmentType<Optional<ProgressionPackets.Snapshot>>> CLIENT_PROGRESSION =
            TYPES.register("client_progression",
                    () -> AttachmentType.<Optional<ProgressionPackets.Snapshot>>builder(Optional::empty).build());

    /** Current mana and stamina. Not copied on death: a respawned player starts full. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.player.progression.Vitals>> VITALS =
            TYPES.register("vitals", () -> AttachmentType.<rpg.medievalrpg.player.progression.Vitals>builder(
                            () -> rpg.medievalrpg.player.progression.Vitals.FULL)
                    .serialize(rpg.medievalrpg.player.progression.Vitals.CODEC).build());

    public static final Supplier<AttachmentType<Optional<rpg.medievalrpg.networking.VitalsPackets.Snapshot>>> CLIENT_VITALS =
            TYPES.register("client_vitals",
                    () -> AttachmentType.<Optional<rpg.medievalrpg.networking.VitalsPackets.Snapshot>>builder(Optional::empty).build());

    public static final Supplier<AttachmentType<Optional<rpg.medievalrpg.networking.MapPackets.Landmarks>>> CLIENT_LANDMARKS =
            TYPES.register("client_landmarks",
                    () -> AttachmentType.<Optional<rpg.medievalrpg.networking.MapPackets.Landmarks>>builder(Optional::empty).build());

    /** Unlocked skills, equipped slots, disabled passives and class quests in progress. Kept on death. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.player.skill.SkillState>> SKILLS =
            TYPES.register("skills", () -> AttachmentType.<rpg.medievalrpg.player.skill.SkillState>builder(
                            () -> rpg.medievalrpg.player.skill.SkillState.EMPTY)
                    .serialize(rpg.medievalrpg.player.skill.SkillState.CODEC, state -> !state.equals(
                            rpg.medievalrpg.player.skill.SkillState.EMPTY))
                    .copyOnDeath().build());

    /** Game time at which each skill is ready again. Only those of the ultimate skills are saved and kept on death; logging out or dying clears the rest. */
    public static final Supplier<AttachmentType<java.util.Map<net.minecraft.resources.ResourceLocation, Long>>> SKILL_COOLDOWNS =
            TYPES.register("skill_cooldowns", () -> AttachmentType.<java.util.Map<net.minecraft.resources.ResourceLocation, Long>>builder(
                    () -> new java.util.HashMap<>())
                    .serialize(Codec.unboundedMap(net.minecraft.resources.ResourceLocation.CODEC, Codec.LONG).xmap(java.util.HashMap::new,
                            ModAttachments::ultimateCooldowns), cooldowns -> !ultimateCooldowns(cooldowns).isEmpty()).copyOnDeath().build());

    private static java.util.Map<net.minecraft.resources.ResourceLocation, Long> ultimateCooldowns(
            java.util.Map<net.minecraft.resources.ResourceLocation, Long> cooldowns) {
        var kept = new java.util.HashMap<>(cooldowns);
        kept.keySet().removeIf(id -> rpg.medievalrpg.player.skill.SkillCatalog.get().skill(id)
                .filter(rpg.medievalrpg.player.skill.SkillCatalog.Skill::ultimate).isEmpty());
        return kept;
    }

    /** Fuel and heat of the jetpack a gnome wears. Neither saved nor kept on death. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.gadget.Jetpack.State>> JETPACK = TYPES.register("jetpack",
            () -> AttachmentType.builder(rpg.medievalrpg.gadget.Jetpack.State::new).build());

    public static final Supplier<AttachmentType<rpg.medievalrpg.gadget.JetpackPackets.State>> CLIENT_JETPACK = TYPES.register("client_jetpack",
            () -> AttachmentType.builder(() -> rpg.medievalrpg.gadget.JetpackPackets.State.NONE).build());

    /** The turret each gnome set up or touched last: the only one of theirs that shoots. Kept on death. */
    public static final Supplier<AttachmentType<Optional<java.util.UUID>>> TURRET = TYPES.register("turret",
            () -> AttachmentType.<Optional<java.util.UUID>>builder(Optional::empty)
                    .serialize(net.minecraft.core.UUIDUtil.CODEC.optionalFieldOf("turret").codec(), Optional::isPresent).copyOnDeath().build());

    /** The pass to the tower, the king's trust and his quests. Kept on death. */
    public static final Supplier<AttachmentType<rpg.medievalrpg.king.RoyalState>> ROYAL =
            TYPES.register("royal", () -> AttachmentType.<rpg.medievalrpg.king.RoyalState>builder(
                            () -> rpg.medievalrpg.king.RoyalState.EMPTY)
                    .serialize(rpg.medievalrpg.king.RoyalState.CODEC, state -> !state.equals(rpg.medievalrpg.king.RoyalState.EMPTY))
                    .copyOnDeath().build());

    public static final Supplier<AttachmentType<Optional<rpg.medievalrpg.networking.RoyalPackets.Snapshot>>> CLIENT_ROYAL =
            TYPES.register("client_royal",
                    () -> AttachmentType.<Optional<rpg.medievalrpg.networking.RoyalPackets.Snapshot>>builder(Optional::empty).build());

    public static final Supplier<AttachmentType<Optional<rpg.medievalrpg.networking.SkillPackets.Snapshot>>> CLIENT_SKILLS =
            TYPES.register("client_skills",
                    () -> AttachmentType.<Optional<rpg.medievalrpg.networking.SkillPackets.Snapshot>>builder(Optional::empty).build());

    public static final Supplier<AttachmentType<CharacterPackets.Status>> CHARACTER_STATUS =
            TYPES.register("character_status", () -> AttachmentType.builder(() -> CharacterPackets.Status.UNKNOWN).build());

    /**
     * Pouch and back item from versions that had their own slots. Only read so {@code Accessories.migrate} can move
     * them into Curios; nothing writes them any more.
     */
    public static final Supplier<AttachmentType<ItemStack>> LEGACY_POUCH = TYPES.register("equipped_pouch",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC).copyOnDeath().build());

    public static final Supplier<AttachmentType<ItemStack>> LEGACY_BACK = TYPES.register("equipped_back",
            () -> AttachmentType.builder(() -> ItemStack.EMPTY).serialize(ItemStack.OPTIONAL_CODEC).copyOnDeath().build());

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

    /** Doors, beds, chests and workstations a player placed: breaking them is not vandalism (NpcLaw). */
    public static final Supplier<AttachmentType<Set<Long>>> PLAYER_BUILT =
            TYPES.register("player_built", () -> AttachmentType.<Set<Long>>builder(() -> new HashSet<>())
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
