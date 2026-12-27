package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.properties.ChestType;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.LockPackets;
import rpg.medievalrpg.player.progression.RpgAttribute;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The chests and barrels of a village are locked: they cannot be opened, broken, blown up nor drained by a hopper. A
 * thief needs lockpicks and a steady hand: they choose an angle for the pick and turn the lock, which goes as far as the
 * angle is right. The angle that opens it never leaves the server.
 *
 * <p>All the while, and while they go through what is inside, anybody of the village who is awake may see them, soldiers
 * included, and a slip of the pick makes those near look. What they notice adds up to {@value #CAUGHT}; then whoever saw them is angry, the village
 * takes note ({@link NpcLaw}) and the guards may be called. A lock picked stays open for that thief until the next day.
 */
public final class VillageLocks {
    /** Suspicion at which a thief is caught. */
    public static final int CAUGHT = 100;
    static final int ANGER = -25;
    /** Ticks between two looks around of the residents, and between two turns of the lock. */
    static final int WATCH_TICKS = 10, TURN_TICKS = 8;
    /** Ticks the lock takes to open once it gives way, for the screen to show it. */
    private static final int OPENING_TICKS = 8;
    /** A lock picked just before dawn stays open at least this long. */
    private static final int GRACE = 2_400;
    private static final double SIGHT = 12, HEARING = 8;
    /** How far the soldiers of the dark capital come from when one of them, or anybody else, calls. */
    private static final double MUSTER = 32;
    /** Suspicion lost each tick with nobody looking. */
    private static final double FORGET = 0.5;
    /** Degrees from the right angle at which the lock does not move at all. */
    private static final float SPAN = 45;

    private static final Map<UUID, Attempt> ATTEMPTS = new HashMap<>();
    private static final Map<UUID, Suspicion> SUSPICION = new HashMap<>();

    /** How good a lock is: degrees either side of the right angle that open it, and slips that break a pick. */
    public enum Tier {
        SIMPLE(14, 4), STURDY(10, 3), MASTER(6, 2);

        final float tolerance;
        final int slips;

        Tier(float tolerance, int slips) {
            this.tolerance = tolerance;
            this.slips = slips;
        }

        /** Homes and pantries have poor locks; the armoury and the treasure, the best. */
        static Tier of(String loot) {
            return switch (loot.substring(loot.lastIndexOf('/') + 1)) {
                case "treasure", "armory" -> MASTER;
                case "smithy", "store", "study" -> STURDY;
                default -> SIMPLE;
            };
        }
    }

    private record Suspicion(double value, long at) {}

    static final class Attempt {
        final BlockPos pos, village;
        final Tier tier;
        float sweet;
        int slips;
        long nextTurn;
        /** When the lock that gave way opens; 0 while it holds. */
        long opens;
        /** The open chest the thief is going through, or null while they pick. */
        AbstractContainerMenu loot;
        double suspicion;

        Attempt(BlockPos pos, BlockPos village, Tier tier) {
            this.pos = pos;
            this.village = village;
            this.tier = tier;
        }
    }

    private VillageLocks() {}

    // ---- which chests, and who may open them

    /** Until when each lock is open for each thief: a day of the world, and a game time after it. */
    static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        private final Map<Long, Map<UUID, Picked>> picked = new HashMap<>();

        private record Picked(long day, long grace) {}

        static Data get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_locks");
        }

        private static boolean open(Picked picked, ServerLevel level) {
            return picked.day == day(level) || level.getGameTime() < picked.grace;
        }

        boolean open(ServerLevel level, long lock, UUID thief) {
            var thieves = picked.get(lock);
            var found = thieves == null ? null : thieves.get(thief);
            return found != null && open(found, level);
        }

        void pick(ServerLevel level, long lock, UUID thief) {
            picked.values().forEach(thieves -> thieves.values().removeIf(found -> !open(found, level)));
            picked.values().removeIf(Map::isEmpty);
            picked.computeIfAbsent(lock, key -> new HashMap<>()).put(thief, new Picked(day(level), level.getGameTime() + GRACE));
            setDirty();
        }

        void close(long lock, UUID thief) {
            var thieves = picked.get(lock);
            if (thieves != null && thieves.remove(thief) != null) setDirty();
        }

        private static long day(ServerLevel level) {
            return Math.floorDiv(level.getDayTime(), 24_000L);
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            var rows = tag.getList("picked", Tag.TAG_COMPOUND);
            for (int i = 0; i < rows.size(); i++) {
                var row = rows.getCompound(i);
                if (!row.hasUUID("thief")) continue;
                data.picked.computeIfAbsent(row.getLong("lock"), key -> new HashMap<>())
                        .put(row.getUUID("thief"), new Picked(row.getLong("day"), row.getLong("grace")));
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var rows = new ListTag();
            picked.forEach((lock, thieves) -> thieves.forEach((thief, found) -> {
                var row = new CompoundTag();
                row.putLong("lock", lock);
                row.putUUID("thief", thief);
                row.putLong("day", found.day);
                row.putLong("grace", found.grace);
                rows.add(row);
            }));
            tag.put("picked", rows);
            return tag;
        }
    }

    /** The chest or barrel at {@code pos} and, for a double chest, its other half; empty for anything else. */
    private static List<BlockPos> halves(Level level, BlockPos pos) {
        var state = level.getBlockState(pos);
        if (!state.is(Tags.Blocks.CHESTS) && !state.is(Tags.Blocks.BARRELS)
                || !(level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity)) return List.of();
        if (state.getBlock() instanceof ChestBlock && state.getValue(ChestBlock.TYPE) != ChestType.SINGLE) {
            var other = pos.relative(ChestBlock.getConnectedDirection(state));
            if (level.getBlockState(other).is(state.getBlock())) return List.of(pos.immutable(), other);
        }
        return List.of(pos.immutable());
    }

    /**
     * The centre of the village that owns the chest or barrel at {@code pos}, or null if it is nobody's or a player's. A
     * double chest is the village's if either half is, so that adding one to it does not open it.
     */
    public static BlockPos owner(ServerLevel level, BlockPos pos) {
        if (level != level.getServer().overworld()) return null;
        for (var half : halves(level, pos)) {
            var chunk = level.getChunkAt(half);
            if (chunk.hasData(ModAttachments.PLAYER_BUILT) && chunk.getData(ModAttachments.PLAYER_BUILT).contains(half.asLong())) continue;
            var village = Settlements.get(level).containing(half);
            // The chests in the village of a player are those of the players who live there.
            if (village.isPresent()) return village.get().owned() ? null : village.get().center;
        }
        return null;
    }

    /** Whether the machine or the blast that reaches for what is at {@code pos} finds it locked. */
    public static boolean sealed(Level level, BlockPos pos) {
        return level instanceof ServerLevel server && owner(server, pos) != null;
    }

    private static long key(ServerLevel level, BlockPos pos) {
        return halves(level, pos).stream().mapToLong(BlockPos::asLong).min().orElse(pos.asLong());
    }

    private static boolean exempt(Player player) {
        return player.isCreative() || player.isSpectator();
    }

    /** Whoever fights their way into the dark capital, or takes a village of the Crown, takes what is there too. */
    private static boolean spoils(ServerLevel level, BlockPos village, Player player) {
        return Sides.evil(player) ? Conquest.fallen(level, village) : Settlements.get(level).at(village).filter(Settlement::dark).isPresent();
    }

    /** Whether the chest at {@code pos} is locked for {@code player}. */
    public static boolean locked(ServerLevel level, BlockPos pos, ServerPlayer player) {
        var village = owner(level, pos);
        return !exempt(player) && village != null && !spoils(level, village, player) && !Data.get(level).open(level, key(level, pos), player.getUUID());
    }

    private static Tier tier(ServerLevel level, BlockPos pos) {
        var best = Tier.SIMPLE;
        for (var half : halves(level, pos)) {
            if (!(level.getBlockEntity(half) instanceof RandomizableContainerBlockEntity container) || container.getLootTable() == null) continue;
            var tier = Tier.of(container.getLootTable().location().getPath());
            if (tier.compareTo(best) > 0) best = tier;
        }
        return best;
    }

    // ---- events

    public static void onUse(PlayerInteractEvent.RightClickBlock event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level) || exempt(player)) return;
        // Crouching with something in the hand puts it against the chest instead of opening it.
        if (player.isSecondaryUseActive() && !(player.getMainHandItem().isEmpty() && player.getOffhandItem().isEmpty())) return;
        var pos = event.getPos();
        var village = owner(level, pos);
        if (village == null || spoils(level, village, player)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.CONSUME);
        if (event.getHand() != InteractionHand.MAIN_HAND || player instanceof FakePlayer) return;
        if (Data.get(level).open(level, key(level, pos), player.getUUID())) rummage(level, player, pos, village);
        else begin(level, player, pos, village);
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || !locked(level, event.getPos(), player)) return;
        event.setCanceled(true);
        player.displayClientMessage(Component.translatable("lock.medievalrpg.sturdy").withStyle(ChatFormatting.GOLD), true);
        level.playSound(null, event.getPos(), SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 1, 0.8F);
    }

    public static void onExplosion(ExplosionEvent.Detonate event) {
        if (event.getLevel() instanceof ServerLevel level) event.getAffectedBlocks().removeIf(pos -> sealed(level, pos));
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ATTEMPTS.remove(event.getEntity().getUUID());
    }

    public static void onStopped(ServerStoppedEvent event) {
        ATTEMPTS.clear();
        SUSPICION.clear();
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (ATTEMPTS.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var attempt = ATTEMPTS.get(player.getUUID());
        if (attempt != null) tick(player.serverLevel(), player, attempt);
    }

    // ---- picking

    static Attempt attempt(ServerPlayer player) {
        return ATTEMPTS.get(player.getUUID());
    }

    private static void begin(ServerLevel level, ServerPlayer player, BlockPos pos, BlockPos village) {
        int picks = picks(player);
        if (picks == 0) {
            player.displayClientMessage(Component.translatable("lock.medievalrpg.locked").withStyle(ChatFormatting.GOLD), true);
            level.playSound(null, pos, SoundEvents.CHEST_LOCKED, SoundSource.BLOCKS, 0.8F, 1);
            return;
        }
        var attempt = new Attempt(pos.immutable(), village, tier(level, pos));
        attempt.sweet = 12 + level.random.nextFloat() * 156;
        attempt.suspicion = remembered(level, player);
        ATTEMPTS.put(player.getUUID(), attempt);
        PacketDistributor.sendToPlayer(player, new LockPackets.Open(attempt.tier.ordinal(), picks, (float) attempt.suspicion));
    }

    private static int picks(ServerPlayer player) {
        return player.getInventory().countItem(ModItems.lockpick());
    }

    /** Degrees either side of the right angle that open the lock for {@code player}: steady hands find it sooner. */
    static float tolerance(ServerPlayer player, Tier tier) {
        double dexterity = Math.max(0, Medievalrpg.progression().effectivePoints(player, RpgAttribute.DEXTERITY));
        return tier.tolerance + (float) Math.min(6, dexterity * 0.1);
    }

    /** How far the lock turns, 0 to 1, with the pick {@code off} degrees from the right angle. */
    static float turned(float off, float tolerance) {
        return off <= tolerance ? 1 : 0.92F * Math.max(0, 1 - (off - tolerance) / SPAN);
    }

    /** The thief turns the lock with the pick at {@code angle}, 0 to 180. */
    public static void turn(ServerPlayer player, float angle) {
        var attempt = ATTEMPTS.get(player.getUUID());
        var level = player.serverLevel();
        long now = level.getGameTime();
        if (attempt == null || attempt.loot != null || attempt.opens != 0 || now < attempt.nextTurn || !Float.isFinite(angle)) return;
        if (!inReach(level, player, attempt) || picks(player) == 0) {
            stop(player);
            return;
        }
        attempt.nextTurn = now + TURN_TICKS;
        float turned = turned(Math.abs(Math.clamp(angle, 0, 180) - attempt.sweet), tolerance(player, attempt.tier));
        if (turned >= 1) {
            attempt.opens = now + OPENING_TICKS;
            level.playSound(null, attempt.pos, SoundEvents.IRON_TRAPDOOR_OPEN, SoundSource.BLOCKS, 0.4F, 1.6F);
            tell(player, attempt, turned, false);
            return;
        }
        boolean worn = ++attempt.slips >= attempt.tier.slips;
        boolean broke = worn && !rpg.medievalrpg.player.character.BreedGifts.savesLockpick(player)
                && !rpg.medievalrpg.accessory.Trinkets.wears(player, rpg.medievalrpg.accessory.Trinket.THIEF_GLOVES);
        if (worn) attempt.slips = 0;
        if (broke) {
            int slot = player.getInventory().findSlotMatchingItem(new ItemStack(ModItems.lockpick()));
            if (slot >= 0) player.getInventory().removeItem(slot, 1);
        }
        level.playSound(null, attempt.pos, broke ? SoundEvents.ITEM_BREAK : SoundEvents.CHAIN_STEP, SoundSource.BLOCKS, broke ? 0.8F : 0.5F, broke ? 1.4F : 1.7F);
        noise(level, player, attempt, broke);
        if (ATTEMPTS.get(player.getUUID()) != attempt) return;
        tell(player, attempt, turned, broke);
        if (picks(player) == 0) {
            player.displayClientMessage(Component.translatable("lock.medievalrpg.no_picks").withStyle(ChatFormatting.GOLD), true);
            stop(player);
        }
    }

    private static void tell(ServerPlayer player, Attempt attempt, float turned, boolean broke) {
        PacketDistributor.sendToPlayer(player, new LockPackets.Turned(turned, broke, picks(player),
                1 - (float) attempt.slips / attempt.tier.slips, (float) attempt.suspicion));
    }

    /** The thief leaves the lock alone, or has to. */
    public static void stop(ServerPlayer player) {
        var attempt = ATTEMPTS.remove(player.getUUID());
        if (attempt == null) return;
        remember(player, attempt.suspicion);
        if (attempt.loot == null) PacketDistributor.sendToPlayer(player, LockPackets.Close.INSTANCE);
    }

    private static void remember(ServerPlayer player, double suspicion) {
        SUSPICION.put(player.getUUID(), new Suspicion(suspicion, player.serverLevel().getGameTime()));
    }

    /** What the village has not forgotten since the last time: leaving the lock for a moment is not a fresh start. */
    private static double remembered(ServerLevel level, ServerPlayer player) {
        var last = SUSPICION.remove(player.getUUID());
        return last == null ? 0 : Math.max(0, last.value - (level.getGameTime() - last.at) * FORGET);
    }

    private static boolean inReach(ServerLevel level, ServerPlayer player, Attempt attempt) {
        return player.isAlive() && level.hasChunkAt(attempt.pos) && player.canInteractWithBlock(attempt.pos, 1.5)
                && attempt.village.equals(owner(level, attempt.pos));
    }

    /** Opens a chest whose lock is already picked. It is still not theirs, so they are watched while they go through it. */
    private static void rummage(ServerLevel level, ServerPlayer player, BlockPos pos, BlockPos village) {
        var menu = level.getBlockState(pos).getMenuProvider(level, pos);
        if (menu == null || player.openMenu(menu).isEmpty()) return;
        var attempt = new Attempt(pos.immutable(), village, Tier.SIMPLE);
        attempt.loot = player.containerMenu;
        attempt.suspicion = remembered(level, player);
        ATTEMPTS.put(player.getUUID(), attempt);
    }

    static void tick(ServerLevel level, ServerPlayer player, Attempt attempt) {
        if (attempt.loot != null ? player.containerMenu != attempt.loot : !inReach(level, player, attempt)) {
            stop(player);
            return;
        }
        long now = level.getGameTime();
        if (attempt.opens != 0 && now >= attempt.opens) {
            Data.get(level).pick(level, key(level, attempt.pos), player.getUUID());
            rpg.medievalrpg.player.Milestones.grant(player, "pick_lock");
            ATTEMPTS.remove(player.getUUID());
            remember(player, attempt.suspicion);
            PacketDistributor.sendToPlayer(player, LockPackets.Close.INSTANCE);
            rummage(level, player, attempt.pos, attempt.village);
            return;
        }
        if (now % WATCH_TICKS == 0) watch(level, player, attempt);
    }

    // ---- being seen

    /** Those of the village awake within {@code range} of the thief: its people and the soldiers who keep it. */
    static List<LivingEntity> awake(ServerLevel level, ServerPlayer player, BlockPos village, double range) {
        return level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range, range / 2, range), one ->
                one.isAlive() && !one.isSleeping() && one.distanceToSqr(player) <= range * range && belongs(level, one, village));
    }

    /** Whether {@code one} is of {@code village}. Not all are in its register: neither its king nor its soldiers are. */
    private static boolean belongs(ServerLevel level, LivingEntity one, BlockPos village) {
        if (one instanceof Villager villager) {
            var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
            if (resident != null) return resident.present() && village.equals(resident.village);
        } else if (!(one instanceof Renegade soldier) || soldier.free()) {
            return false;
        }
        return Settlements.get(level).at(village).filter(home -> home.contains(one.blockPosition())
                && (one instanceof Villager || home.dark())).isPresent();
    }

    /** Whether it is their work to stop thieves. */
    private static boolean guard(LivingEntity one) {
        return one instanceof Renegade || one instanceof Villager villager && NpcLaw.guard(villager);
    }

    /** How much {@code witness} notices of the thief in one look: nothing if they have their back turned. */
    static double notices(ServerLevel level, ServerPlayer player, LivingEntity witness) {
        if (player.hasEffect(MobEffects.INVISIBILITY)) return 0;
        var to = player.getEyePosition().subtract(witness.getEyePosition());
        var gaze = Vec3.directionFromRotation(0, witness.getYHeadRot());
        double distance = to.length();
        // From the corner of the eye, some 75 degrees to each side; right next to them, all around but the back.
        double facing = distance < 0.01 ? 1 : to.multiply(1, 0, 1).normalize().dot(gaze);
        if (facing < (distance < 2.5 ? -0.3 : 0.25) || !witness.hasLineOfSight(player)) return 0;
        double seen = guard(witness) ? 24 : witness.isBaby() ? 12 : 17;
        if (distance > 7) seen *= 0.5;
        if (level.getMaxLocalRawBrightness(player.blockPosition()) < 6) seen *= 0.6;
        return seen;
    }

    static void watch(ServerLevel level, ServerPlayer player, Attempt attempt) {
        LivingEntity keenest = null;
        var seeing = new ArrayList<LivingEntity>();
        double most = 0, total = 0;
        for (var witness : awake(level, player, attempt.village, SIGHT)) {
            double seen = notices(level, player, witness);
            if (seen <= 0) continue;
            total += seen;
            seeing.add(witness);
            // If a guard is among those who see it, it is the guard who steps in.
            double weight = guard(witness) ? seen + CAUGHT : seen;
            if (weight > most) {
                most = weight;
                keenest = witness;
            }
        }
        double before = attempt.suspicion;
        if (keenest == null) {
            attempt.suspicion = Math.max(0, before - FORGET * WATCH_TICKS);
        } else {
            attempt.suspicion = Math.min(CAUGHT, before + Math.min(36, total));
            if (attempt.suspicion >= CAUGHT / 3.0) look(keenest, player);
            if (attempt.suspicion >= CAUGHT) {
                seeing.remove(keenest);
                for (var other : seeing) resent(level, player, other, ANGER / 2);
                caught(level, player, attempt, keenest);
                return;
            }
        }
        if (attempt.loot == null && attempt.suspicion != before) {
            PacketDistributor.sendToPlayer(player, new LockPackets.Watched((float) attempt.suspicion));
        }
    }

    private static void look(LivingEntity one, ServerPlayer player) {
        if (one instanceof Renegade soldier) soldier.eye(player);
        else one.getBrain().setMemoryWithExpiry(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true), 60);
    }

    /** {@code one} saw the theft, turns to the thief and holds it against them. */
    private static void resent(ServerLevel level, ServerPlayer player, LivingEntity one, int anger) {
        look(one, player);
        level.sendParticles(ParticleTypes.ANGRY_VILLAGER, one.getX(), one.getEyeY() + 0.4, one.getZ(), 4, 0.3, 0.2, 0.3, 0);
        if (one instanceof Villager villager) NpcSocial.changeFriendship(player, villager, anger);
    }

    /** A slip of the pick: those near turn to look, a guard comes, and a pick that snaps may wake who sleeps by it. */
    private static void noise(ServerLevel level, ServerPlayer player, Attempt attempt, boolean broke) {
        if (broke) {
            for (var sleeper : level.getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(5), Villager::isSleeping)) {
                if (level.random.nextBoolean()) sleeper.stopSleeping();
            }
        }
        boolean heard = false;
        for (var one : awake(level, player, attempt.village, broke ? HEARING * 1.5 : HEARING)) {
            heard = true;
            look(one, player);
            if (one instanceof Renegade soldier) soldier.hear(attempt.pos);
            else if (one instanceof Villager villager && NpcLaw.guard(villager)) GuardMarch.hear(level, villager, attempt.pos);
        }
        // A noise alone gives nobody away: somebody has to see them.
        if (heard) attempt.suspicion = Math.max(attempt.suspicion, Math.min(CAUGHT - 10, attempt.suspicion + (broke ? 20 : 8)));
    }

    /** Chance that {@code witness} calls the guards. Children never do; a friend thinks twice. */
    static double calls(ServerPlayer player, LivingEntity one) {
        if (guard(one)) return 1;
        if (one.isBaby() || !(one instanceof Villager witness)) return 0;
        double chance = switch (NpcSocial.personality(witness.getUUID(), MedievalVillagers.identity(witness))) {
            case "grumpy", "proud" -> 0.7;
            case "patient", "shy" -> 0.3;
            default -> 0.5;
        };
        int friendship = NpcSocial.friendship(player, witness);
        return friendship >= NpcSocial.FRIEND ? chance - 0.25 : friendship <= NpcSocial.HOSTILE ? chance + 0.2 : chance;
    }

    static void caught(ServerLevel level, ServerPlayer player, Attempt attempt, LivingEntity witness) {
        caught(level, player, attempt, witness, level.random.nextDouble() < calls(player, witness));
    }

    static void caught(ServerLevel level, ServerPlayer player, Attempt attempt, LivingEntity witness, boolean calls) {
        attempt.suspicion = 0;
        stop(player);
        if (attempt.loot != null) player.closeContainer();
        Data.get(level).close(key(level, attempt.pos), player.getUUID());

        witness.swing(InteractionHand.MAIN_HAND);
        resent(level, player, witness, ANGER);
        String words = witness instanceof Renegade ? "soldier." + (1 + level.random.nextInt(3)) : guard(witness) ? "guard" : witness.isBaby() ? "child" : String.valueOf(1 + level.random.nextInt(4));
        player.displayClientMessage(Component.empty().append(witness.getDisplayName()).append(": ")
                .append(Component.translatable("lock.medievalrpg.caught." + words)).withStyle(ChatFormatting.RED), false);
        int points = NpcLaw.THEFT;
        if (calls) {
            // With the guards called one is wanted, whatever was forgiven before.
            points = Math.max(points, NpcLaw.WANTED - NpcLaw.notoriety(level, attempt.village, player.getUUID()));
            player.displayClientMessage(Component.translatable("lock.medievalrpg.guards", witness.getDisplayName()).withStyle(ChatFormatting.RED), false);
            level.playSound(null, witness.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 2, 1);
        }
        NpcLaw.crime(level, player, attempt.village, points, "theft");
        // Those of the dark capital have no guards but its soldiers, who come at once.
        for (var soldier : level.getEntitiesOfClass(Renegade.class, player.getBoundingBox().inflate(MUSTER, 16, MUSTER),
                one -> belongs(level, one, attempt.village))) soldier.arrest(player);
    }

    /** For the development aids. */
    public static List<BlockPos> near(ServerLevel level, BlockPos centre, int range) {
        var found = new ArrayList<BlockPos>();
        for (var pos : BlockPos.withinManhattan(centre, range, 4, range)) if (sealed(level, pos)) found.add(pos.immutable());
        return found;
    }
}
