package rpg.medievalrpg.player.training;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.progression.XpRewards;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.WeakHashMap;
import java.util.function.Supplier;

/**
 * Profession and weapon mastery XP. Professions give XP only once learned from a master (DISEÑO_PROGRESION.md,
 * section 4); masteries are always trained. XP of a forgotten profession is kept and returns when it is learned again.
 */
public final class TrainingService {
    static final int MINING_XP = 10;
    static final int WOODCUTTING_XP = 10;
    static final int MASTERY_XP = 10;
    static final int SHIELD_XP = 2;
    static final int FARMING_XP = 3;
    static final int SMITHING_XP = 10;
    static final int TAILORING_XP = 5;
    static final int COOKING_XP = 2;
    static final int TRADING_XP = 5;
    static final int HUNTING_XP = 5;
    /** Spawns of animals that were not bred, hatched from eggs, summoned or caged. */
    private static final Set<MobSpawnType> WILD_SPAWNS = Set.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION,
            MobSpawnType.STRUCTURE, MobSpawnType.EVENT, MobSpawnType.JOCKEY);
    /** Food that can be crafted back and forth from a storage block; crafting it is not cooking. */
    private static final Set<net.minecraft.world.item.Item> STORAGE_FOOD = Set.of(Items.DRIED_KELP, Items.HONEY_BOTTLE);
    private final CharacterCatalog catalog;
    private final Supplier<ProfessionCatalog> professions;
    private final Map<ServerPlayer, Integer> blocked = new WeakHashMap<>();
    private final Map<ServerPlayer, Set<TrainingTrack>> hinted = new WeakHashMap<>();

    public TrainingService(CharacterCatalog catalog, Supplier<ProfessionCatalog> professions) {
        this.catalog = catalog;
        this.professions = professions;
    }

    public ProfessionCatalog professions() {
        return professions.get();
    }

    public static List<TrainingTrack> learned(ServerPlayer player) {
        return player.getData(ModAttachments.LEARNED_PROFESSIONS);
    }

    public static boolean knows(ServerPlayer player, TrainingTrack track) {
        return !track.profession() || learned(player).contains(track);
    }

    // ---- Learning ----

    /** The first way to pay for {@code track} that the player's inventory covers. */
    public Optional<ProfessionCatalog.Cost> affordable(ServerPlayer player, TrainingTrack track) {
        var profession = professions.get().professions().get(track);
        if (profession == null) {
            return Optional.empty();
        }
        for (var cost : profession.costs()) {
            int owned = 0;
            for (var stack : player.getInventory().items) {
                if (cost.matches(stack)) owned += stack.getCount();
            }
            if (owned >= cost.count()) {
                return Optional.of(cost);
            }
        }
        return Optional.empty();
    }

    /** Learns {@code track} from a resident with {@code role}. Returns a result key for the player's message. */
    public String learn(ServerPlayer player, String role, TrainingTrack track) {
        var catalog = professions.get();
        var profession = catalog.professions().get(track);
        if (profession == null || !profession.master().equals(role)) return "not_taught";
        var known = learned(player);
        if (known.contains(track)) return "already_known";
        if (known.size() >= catalog.maxProfessions()) return "no_slot";
        var cost = affordable(player, track);
        if (cost.isEmpty()) return "missing_items";
        int left = cost.get().count();
        for (var stack : player.getInventory().items) {
            if (left == 0) break;
            if (cost.get().matches(stack)) {
                int taken = Math.min(left, stack.getCount());
                stack.shrink(taken);
                left -= taken;
            }
        }
        player.getInventory().setChanged();
        var updated = new ArrayList<>(known);
        updated.add(track);
        player.setData(ModAttachments.LEARNED_PROFESSIONS, List.copyOf(updated));
        rpg.medievalrpg.player.Milestones.grant(player, "profession");
        return "learned";
    }

    /** Forgets {@code track} for free; its XP is kept. */
    public boolean forget(ServerPlayer player, TrainingTrack track) {
        var known = learned(player);
        if (!known.contains(track)) return false;
        player.setData(ModAttachments.LEARNED_PROFESSIONS, known.stream().filter(other -> other != track).toList());
        return true;
    }

    // ---- XP sources ----

    public void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level && isTrainingBlock(event.getPlacedBlock())) {
            var chunk = level.getChunkAt(event.getPos());
            chunk.getData(ModAttachments.PLACED_TRAINING_BLOCKS).add(event.getPos().asLong());
            chunk.setUnsaved(true);
        }
    }

    public void onKill(LivingDeathEvent event) {
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        boolean melee = blow(player, source);
        boolean arrow = source.getDirectEntity() instanceof AbstractArrow;
        if (event.getEntity() instanceof Monster mob && worthy(mob) && (melee || arrow)) {
            var track = weaponTrack(player, source);
            if (track != null && !mob.getPersistentData().getBoolean("medievalrpg:mastery_awarded")) {
                mob.getPersistentData().putBoolean("medievalrpg:mastery_awarded", true);
                award(player, track, MASTERY_XP);
            }
        } else if (event.getEntity() instanceof Animal animal && wild(animal) && (melee || arrow)
                && !animal.isBaby() && !animal.getPersistentData().getBoolean("medievalrpg:hunting_awarded")) {
            animal.getPersistentData().putBoolean("medievalrpg:hunting_awarded", true);
            award(player, TrainingTrack.HUNTING, HUNTING_XP);
        }
    }

    /** Each blow of a worthy monster stopped with a shield trains it, at most once a second. */
    public void onShieldBlock(LivingShieldBlockEvent event) {
        if (!event.getBlocked() || event.getBlockedDamage() < 1 || !(event.getEntity() instanceof ServerPlayer player)
                || !(event.getDamageSource().getEntity() instanceof Monster mob) || !worthy(mob)) return;
        var last = blocked.get(player);
        if (last != null && player.tickCount >= last && player.tickCount - last < 20) return;
        blocked.put(player, player.tickCount);
        award(player, TrainingTrack.SHIELDS, SHIELD_XP);
    }

    private static boolean blow(ServerPlayer player, DamageSource source) {
        return source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK);
    }

    /** The mastery of the weapon {@code player} deals {@code source} with, or null without one. */
    @Nullable
    static TrainingTrack weaponTrack(ServerPlayer player, DamageSource source) {
        if (source.getDirectEntity() instanceof AbstractArrow arrow) {
            var bow = arrow.getWeaponItem();
            if (bow == null) return null;
            var kind = Armed.kind(bow);
            if (kind != null) return kind.track;
            return bow.getItem() instanceof ProjectileWeaponItem ? TrainingTrack.BOWS : bow.getItem() instanceof TridentItem ? TrainingTrack.POLEARMS : null;
        }
        if (!blow(player, source)) return null;
        var weapon = rpg.medievalrpg.special.Dance.striking(player);
        var kind = Armed.kind(weapon);
        // A knife to throw that is used by hand is like any other.
        if (kind != null) return kind.melee() ? kind.track : kind.thrown() ? kind == Kind.THROWING_AXE ? TrainingTrack.AXES : TrainingTrack.SWORDS : null;
        return weapon.is(ItemTags.SWORDS) ? TrainingTrack.SWORDS : weapon.is(ItemTags.AXES) ? TrainingTrack.AXES
                : weapon.getItem() instanceof MaceItem ? TrainingTrack.MACES : weapon.getItem() instanceof TridentItem ? TrainingTrack.POLEARMS : null;
    }

    /** Monsters of the wild and the garrison of a stronghold teach something; those of a spawner do not. */
    private static boolean worthy(Mob mob) {
        return mob.getSpawnType() == MobSpawnType.NATURAL || mob.getSpawnType() == MobSpawnType.STRUCTURE;
    }

    static boolean wild(Mob mob) {
        return mob.getSpawnType() != null && WILD_SPAWNS.contains(mob.getSpawnType());
    }

    /** Returns false when the block was an ore or log placed by a player, which must not give any XP. */
    public boolean onHarvest(ServerPlayer player, ServerLevel level, BlockPos pos, BlockState state, ItemStack tool) {
        if (!isTrainingBlock(state)) {
            if (XpRewards.matureCrop(state)) {
                award(player, TrainingTrack.FARMING, FARMING_XP);
            }
            return true;
        }
        var chunk = level.getChunkAt(pos);
        if (chunk.getData(ModAttachments.PLACED_TRAINING_BLOCKS).remove(pos.asLong())) {
            chunk.setUnsaved(true);
            return false;
        }
        if (state.is(Tags.Blocks.ORES) && tool.is(ItemTags.PICKAXES)) {
            award(player, TrainingTrack.MINING, MINING_XP);
        } else if (state.is(BlockTags.LOGS) && tool.is(ItemTags.AXES)) {
            award(player, TrainingTrack.WOODCUTTING, WOODCUTTING_XP);
        }
        return true;
    }

    public void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        var track = craftingTrack(event.getCrafting());
        if (track != null) {
            award(player, track, switch (track) {
                case SMITHING -> SMITHING_XP;
                case TAILORING -> TAILORING_XP;
                default -> COOKING_XP + 1;
            });
        }
    }

    /** The profession trained by crafting {@code result}, or null. */
    static TrainingTrack craftingTrack(ItemStack result) {
        if (result.isEmpty()) return null;
        if (result.getItem() instanceof ArmorItem) {
            // Leather armor is the dyeable kind.
            return result.is(ItemTags.DYEABLE) ? TrainingTrack.TAILORING : TrainingTrack.SMITHING;
        }
        if (Armed.kind(result) != null || result.is(ItemTags.SWORDS) || result.is(ItemTags.AXES) || result.is(ItemTags.PICKAXES)
                || result.is(ItemTags.SHOVELS) || result.is(ItemTags.HOES) || result.is(Items.SHIELD)
                || result.is(Items.ANVIL) || result.is(Items.SHEARS)) {
            return TrainingTrack.SMITHING;
        }
        if (result.is(ItemTags.WOOL_CARPETS) || result.is(ItemTags.BEDS) || result.is(ItemTags.BANNERS)) {
            return TrainingTrack.TAILORING;
        }
        if (result.has(DataComponents.FOOD) && !STORAGE_FOOD.contains(result.getItem())) {
            return TrainingTrack.COOKING;
        }
        return null;
    }

    public void onSmelted(PlayerEvent.ItemSmeltedEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && event.getSmelting().has(DataComponents.FOOD)) {
            award(player, TrainingTrack.COOKING, COOKING_XP * Math.max(1, event.getSmelting().getCount()));
        }
    }

    /** A completed trade with a resident, already within the daily limit. */
    public void onTrade(ServerPlayer player) {
        award(player, TrainingTrack.TRADING, TRADING_XP);
    }

    private void award(ServerPlayer player, TrainingTrack track, int base) {
        if (player instanceof FakePlayer || player.isCreative() || player.isSpectator()) {
            return;
        }
        if (!knows(player, track)) {
            // Tell once per session where the profession is learned, instead of on every action.
            if (hinted.computeIfAbsent(player, ignored -> EnumSet.noneOf(TrainingTrack.class)).add(track)) {
                var profession = professions.get().professions().get(track);
                if (profession != null) {
                    player.displayClientMessage(Component.translatable("training.medievalrpg.unlearned",
                            Component.translatable(track.translationKey()),
                            Component.translatable("trade.medievalrpg.role." + profession.master())), false);
                }
            }
            return;
        }
        var race = player.getData(ModAttachments.PLAYER_PROFILE).character()
                .map(identity -> catalog.races().get(identity.race())).orElse(null);
        double bonus = race == null ? 1.0
                : (track.profession() ? race.professionAffinities() : race.masteryAffinities()).getOrDefault(track.id(), 1.0);
        var updated = new EnumMap<TrainingTrack, Integer>(TrainingTrack.class);
        updated.putAll(player.getData(ModAttachments.TRAINING_XP));
        int current = updated.getOrDefault(track, 0);
        int next = Math.min(1_000_000, current + track.experience(base, bonus));
        if (current == next) {
            return;
        }
        updated.put(track, next);
        player.setData(ModAttachments.TRAINING_XP, Map.copyOf(updated));
        var name = Component.translatable(track.translationKey());
        // No master shows the masteries, so what they give is told as they grow.
        player.displayClientMessage(track.profession()
                ? Component.translatable("training.medievalrpg.gain", name, next - current, track.rank(next))
                : Component.translatable("training.medievalrpg.gain_mastery", name, next - current, track.rank(next),
                ProfessionPerks.describe(track, next)), true);
    }

    private static boolean isTrainingBlock(BlockState state) {
        return state.is(Tags.Blocks.ORES) || state.is(BlockTags.LOGS);
    }
}
