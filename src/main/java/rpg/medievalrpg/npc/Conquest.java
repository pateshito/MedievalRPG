package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.stronghold.StrongholdPiece;
import rpg.medievalrpg.stronghold.Strongholds;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The villages of the Crown that the Legion has taken. Their people flee and are kept here as they were; some of what was
 * built is turned to ruins and soldiers camp in the square. After {@link NpcLifeSettings#CONQUEST_DAYS} days, or as soon as
 * somebody of the Crown kills the captain, every block that is still as the ruin left it is put back and the people return.
 */
public final class Conquest {
    private static final long DAY = 24_000;
    /** Days without another siege after one that failed, and after the village recovers. */
    private static final int REST_FAILED = 1, REST_RECOVERED = 3;
    /** The ruin reaches so far from the square, and never touches more than so many blocks. */
    private static final int REACH = 44, MOST_BLOCKS = 700;
    private static final int GARRISON = 5;
    /** On a soldier of the garrison: the village it holds. */
    private static final String HOLDS = "medievalrpg:holds";
    /** Neither what hangs from the changed blocks nor the sand on them must move, or they could not be put back. */
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private record Change(BlockState was, BlockState is) {}

    private static final class Fall {
        long until;
        /** It fell with nobody there: the ruin comes over it as soon as somebody sees it. */
        boolean unseen;
        final List<CompoundTag> folk = new ArrayList<>();
        final LinkedHashMap<Long, Change> changes = new LinkedHashMap<>();
    }

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Fall> falls = new LinkedHashMap<>();
        /** People on their way back, each until the place where they were is awake. */
        final List<CompoundTag> returning = new ArrayList<>();
        /** Until when no village may be besieged again. */
        final Map<Long, Long> rests = new LinkedHashMap<>();

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_conquests");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            var blocks = registries.lookupOrThrow(Registries.BLOCK);
            for (var element : tag.getList("falls", Tag.TAG_COMPOUND)) {
                var row = (CompoundTag) element;
                var fall = new Fall();
                fall.until = row.getLong("until");
                fall.unseen = row.getBoolean("unseen");
                for (var one : row.getList("folk", Tag.TAG_COMPOUND)) fall.folk.add((CompoundTag) one);
                for (var one : row.getList("changes", Tag.TAG_COMPOUND)) {
                    var change = (CompoundTag) one;
                    fall.changes.put(change.getLong("pos"), new Change(NbtUtils.readBlockState(blocks, change.getCompound("was")),
                            NbtUtils.readBlockState(blocks, change.getCompound("is"))));
                }
                data.falls.put(row.getLong("village"), fall);
            }
            for (var one : tag.getList("returning", Tag.TAG_COMPOUND)) data.returning.add((CompoundTag) one);
            for (var one : tag.getList("rests", Tag.TAG_COMPOUND)) data.rests.put(((CompoundTag) one).getLong("village"), ((CompoundTag) one).getLong("until"));
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var rows = new ListTag();
            falls.forEach((village, fall) -> {
                var row = new CompoundTag();
                row.putLong("village", village);
                row.putLong("until", fall.until);
                if (fall.unseen) row.putBoolean("unseen", true);
                var folk = new ListTag();
                folk.addAll(fall.folk);
                row.put("folk", folk);
                var changes = new ListTag();
                fall.changes.forEach((pos, change) -> {
                    var one = new CompoundTag();
                    one.putLong("pos", pos);
                    one.put("was", NbtUtils.writeBlockState(change.was));
                    one.put("is", NbtUtils.writeBlockState(change.is));
                    changes.add(one);
                });
                row.put("changes", changes);
                rows.add(row);
            });
            tag.put("falls", rows);
            var back = new ListTag();
            back.addAll(returning);
            tag.put("returning", back);
            var quiet = new ListTag();
            rests.forEach((village, until) -> {
                var one = new CompoundTag();
                one.putLong("village", village);
                one.putLong("until", until);
                quiet.add(one);
            });
            tag.put("rests", quiet);
            return tag;
        }
    }

    private Conquest() {}

    /** Whether the village centred at {@code village} is in the hands of the Legion. */
    public static boolean fallen(ServerLevel level, BlockPos village) {
        return village != null && level.dimension() == net.minecraft.world.level.Level.OVERWORLD && Data.get(level).falls.containsKey(village.asLong());
    }

    /** How long the Legion will still hold the village, in ticks; 0 if it does not. */
    static long left(ServerLevel level, BlockPos village) {
        var fall = Data.get(level).falls.get(village.asLong());
        return fall == null ? 0 : Math.max(0, fall.until - level.getGameTime());
    }

    /** Whether the village is of the Legion as far as the news go: one whose time is up only waits for somebody to come by. */
    public static boolean held(ServerLevel level, Settlement village) {
        return left(level, village.center) > 0;
    }

    /** The Crown takes the village back: at once if somebody is there to see it, or when they next come by. */
    static void free(ServerLevel level, BlockPos village) {
        var data = Data.get(level);
        var fall = data.falls.get(village.asLong());
        if (fall == null) return;
        if (fall.unseen || level.isPositionEntityTicking(village)) {
            recover(level, village);
            return;
        }
        fall.until = level.getGameTime();
        data.setDirty();
    }

    /** Whether the Legion put the block at {@code pos} there when it took {@code village}. */
    static boolean planted(ServerLevel level, BlockPos village, BlockPos pos, BlockState state) {
        var fall = Data.get(level).falls.get(village.asLong());
        var change = fall == null ? null : fall.changes.get(pos.asLong());
        return change != null && change.is.is(state.getBlock());
    }

    /** Whether the village has had enough of sieges for now. */
    static boolean rests(ServerLevel level, BlockPos village) {
        return level.getGameTime() < Data.get(level).rests.getOrDefault(village.asLong(), 0L);
    }

    private static void rest(ServerLevel level, BlockPos village, int days) {
        var data = Data.get(level);
        data.rests.values().removeIf(until -> level.getGameTime() >= until);
        data.rests.put(village.asLong(), level.getGameTime() + days * DAY);
        data.setDirty();
    }

    /** The village has beaten off its attackers. */
    static void held(ServerLevel level, BlockPos village) {
        rest(level, village, REST_FAILED);
    }

    /** The village falls: its people flee, the ruin comes over it and soldiers of the Legion camp in the square. */
    static void fall(ServerLevel level, Settlement village) {
        if (fallen(level, village.center)) return;
        var data = Data.get(level);
        var fall = new Fall();
        fall.until = level.getGameTime() + NpcLifeSettings.CONQUEST_DAYS.get() * DAY;
        data.falls.put(village.center.asLong(), fall);
        data.setDirty();
        fall.unseen = !level.isPositionEntityTicking(village.center);
        if (!fall.unseen) overrun(level, village, fall);
        rpg.medievalrpg.networking.MapPackets.broadcast(level.getServer());
    }

    private static void overrun(ServerLevel level, Settlement village, Fall fall) {
        var fleeing = new ArrayList<Villager>();
        for (var entity : level.getAllEntities()) if (entity instanceof Villager villager && villageOf(villager) == village.center.asLong()) fleeing.add(villager);
        for (var villager : fleeing) {
            if (!villager.isAlive()) continue;
            if (villager.isSleeping()) villager.stopSleeping();
            villager.stopRiding();
            GuardRobots.abandon(level, villager);
            pack(fall, villager);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.CLOUD, villager.getX(), villager.getY() + 1, villager.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
            villager.discard();
        }
        ruin(level, village, fall, level.getRandom());
        camp(level, village.center, Math.min(14, Math.min(REACH, village.radius()) - 1));
    }

    /** For the administration command: has {@code village} fall or recover at once. False if there is nothing to change. */
    public static boolean order(ServerLevel level, Settlement village, boolean fall) {
        if (village.great() || fallen(level, village.center) == fall) return false;
        if (fall) fall(level, village);
        else recover(level, village.center);
        return true;
    }

    private static long villageOf(Entity villager) {
        var tag = villager.getPersistentData();
        return tag.contains(NpcLife.VILLAGE) ? tag.getLong(NpcLife.VILLAGE) : Long.MIN_VALUE;
    }

    private static void pack(Fall fall, Villager villager) {
        var tag = new CompoundTag();
        if (villager.saveAsPassenger(tag)) fall.folk.add(tag);
    }

    // ---- the ruin

    private static void ruin(ServerLevel level, Settlement village, Fall fall, RandomSource random) {
        var center = village.center;
        int reach = Math.min(REACH, village.radius());
        var faction = Faction.values()[random.nextInt(Faction.values().length)];
        // A ring of banners round the square.
        int ring = Math.min(9, reach - 1);
        for (int k = 0; k < 8; k++) {
            double angle = Math.PI * 2 * k / 8 + random.nextDouble() * 0.4;
            var at = ground(level, center.offset((int) Math.round(Math.cos(angle) * ring), 0, (int) Math.round(Math.sin(angle) * ring)), 5);
            if (at != null) banner(level, fall, at, faction, random);
        }
        for (int tries = 0; tries < 900 && fall.changes.size() < MOST_BLOCKS; tries++) {
            int dx = random.nextIntBetweenInclusive(-reach, reach), dz = random.nextIntBetweenInclusive(-reach, reach);
            var top = top(level, center.offset(dx, 0, dz));
            if (top == null) continue;
            var state = level.getBlockState(top);
            if (built(state)) {
                if (random.nextInt(3) == 0) breach(level, fall, top, 1.4 + random.nextDouble() * 1.4, random);
            } else if (random.nextInt(5) == 0 && level.getBlockState(top.above()).isAir()) {
                litter(level, fall, top, random);
            }
        }
    }

    /** The highest block under the open sky, or under the roof of the cavern, near the height of the square. */
    public static BlockPos top(ServerLevel level, BlockPos column) {
        if (!level.isLoaded(column)) return null;
        int surface = level.getHeight(Heightmap.Types.MOTION_BLOCKING, column.getX(), column.getZ()) - 1;
        if (Math.abs(surface - column.getY()) <= 24) return column.atY(surface);
        for (int y = 14; y >= -6; y--) {
            var at = column.above(y);
            if (level.getBlockState(at).isAir() && !level.getBlockState(at.below()).isAir()) return at.below();
        }
        return null;
    }

    /** Where a man may stand within {@code reach} blocks over or under {@code pos}, or null. */
    static BlockPos ground(ServerLevel level, BlockPos pos, int reach) {
        if (!level.isLoaded(pos)) return null;
        for (int k = 0; k <= reach * 2; k++) {
            var at = pos.above(k % 2 == 0 ? k / 2 : -(k + 1) / 2);
            if (level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir()
                    && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), net.minecraft.core.Direction.UP)) return at;
        }
        return null;
    }

    /** Whether somebody built it: neither the land nor what grows on it. */
    public static boolean built(BlockState state) {
        return !state.isAir() && state.getFluidState().isEmpty() && !state.is(BlockTags.DIRT) && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.BASE_STONE_OVERWORLD)
                && !state.is(BlockTags.SAND) && !state.is(BlockTags.SNOW) && !state.is(BlockTags.CROPS) && !state.is(BlockTags.OVERWORLD_NATURAL_LOGS)
                && !state.is(BlockTags.TERRACOTTA) && !state.is(Blocks.DIRT_PATH) && !state.is(Blocks.GRAVEL) && !state.is(Blocks.FARMLAND) && !state.canBeReplaced();
    }

    /** A hole in a roof or a wall, with what falls from it. Nothing that holds things, nor beds nor doors, is touched. */
    private static void breach(ServerLevel level, Fall fall, BlockPos at, double radius, RandomSource random) {
        // On the ground it would be a pit: only what stands over something hollow is broken.
        boolean hollow = false;
        for (int down = 1; down <= 4 && !hollow; down++) hollow = level.getBlockState(at.below(down)).isAir();
        if (!hollow) return;
        int r = (int) Math.ceil(radius);
        for (var pos : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            if (pos.distSqr(at) > radius * radius || random.nextInt(6) == 0) continue;
            var state = level.getBlockState(pos);
            if (!built(state) || state.hasBlockEntity() || NpcLaw.protectedBlock(state) || state.getDestroySpeed(level, pos) < 0) continue;
            change(level, fall, pos.immutable(), random.nextInt(9) == 0 ? Blocks.COBWEB.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
    }

    private static void litter(ServerLevel level, Fall fall, BlockPos ground, RandomSource random) {
        if (!level.getBlockState(ground).isFaceSturdy(level, ground, net.minecraft.core.Direction.UP)) return;
        change(level, fall, ground.above(), switch (random.nextInt(8)) {
            case 0 -> Blocks.CAMPFIRE.defaultBlockState();
            case 1 -> Blocks.SOUL_CAMPFIRE.defaultBlockState();
            case 2 -> Blocks.SKELETON_SKULL.defaultBlockState().setValue(net.minecraft.world.level.block.SkullBlock.ROTATION, random.nextInt(16));
            case 3 -> Blocks.BONE_BLOCK.defaultBlockState();
            case 4 -> Blocks.COBBLED_DEEPSLATE_SLAB.defaultBlockState();
            default -> Blocks.COBBLESTONE_SLAB.defaultBlockState();
        });
    }

    private static void banner(ServerLevel level, Fall fall, BlockPos at, Faction faction, RandomSource random) {
        change(level, fall, at, Blocks.BLACK_BANNER.defaultBlockState().setValue(net.minecraft.world.level.block.BannerBlock.ROTATION, random.nextInt(16)));
        if (level.getBlockEntity(at) instanceof BannerBlockEntity banner) {
            StrongholdPiece.emblazon(level, banner, faction);
            level.sendBlockUpdated(at, level.getBlockState(at), level.getBlockState(at), Block.UPDATE_CLIENTS);
        }
    }

    private static void change(ServerLevel level, Fall fall, BlockPos pos, BlockState next) {
        var was = level.getBlockState(pos);
        if (was == next || was.hasBlockEntity() || fall.changes.containsKey(pos.asLong())) return;
        if (level.setBlock(pos, next, FLAGS)) fall.changes.put(pos.asLong(), new Change(was, next));
    }

    // ---- who holds it

    private static void camp(ServerLevel level, BlockPos center, int wide) {
        var random = level.getRandom();
        var people = Faction.values()[random.nextInt(Faction.values().length)];
        for (int k = 0; k <= GARRISON; k++) {
            var at = ground(level, center.offset(random.nextIntBetweenInclusive(-6, 6), 0, random.nextIntBetweenInclusive(-6, 6)), 6);
            for (int tries = 0; at == null && tries < 20; tries++) {
                at = ground(level, center.offset(random.nextIntBetweenInclusive(-wide, wide), 0, random.nextIntBetweenInclusive(-wide, wide)), 8);
            }
            var soldier = at == null ? null : Strongholds.type(people).create(level);
            if (soldier == null) continue;
            soldier.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            soldier.finalizeSpawn(level, level.getCurrentDifficultyAt(at), MobSpawnType.STRUCTURE, null);
            soldier.takeUp(k == 0 ? Faction.Role.CAPTAIN : Faction.Role.SOLDIER);
            if (k == 0) soldier.nameAfter(random);
            soldier.station(at, 16);
            soldier.getPersistentData().putLong(HOLDS, center.asLong());
            level.addFreshEntityWithPassengers(soldier);
        }
    }

    /** The captain of a garrison killed by somebody of the Crown sets the village free. */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Renegade captain) || !(captain.level() instanceof ServerLevel level) || captain.role() != Faction.Role.CAPTAIN
                || !captain.getPersistentData().contains(HOLDS) || !(event.getSource().getEntity() instanceof ServerPlayer player) || Sides.of(player) != Side.GOOD) return;
        var village = BlockPos.of(captain.getPersistentData().getLong(HOLDS));
        if (!fallen(level, village)) return;
        recover(level, village);
        Siege.reward(level, player, "free");
    }

    // ---- the way back

    static void recover(ServerLevel level, BlockPos village) {
        var data = Data.get(level);
        var fall = data.falls.remove(village.asLong());
        if (fall == null) return;
        var changes = new ArrayList<>(fall.changes.entrySet());
        for (var entry : changes.reversed()) {
            var pos = BlockPos.of(entry.getKey());
            // What somebody has built or broken there since then is theirs.
            if (level.getBlockState(pos) == entry.getValue().is) level.setBlock(pos, entry.getValue().was, FLAGS);
        }
        data.returning.addAll(fall.folk);
        rest(level, village, REST_RECOVERED);
        var soldiers = new ArrayList<Renegade>();
        for (var entity : level.getAllEntities()) if (entity instanceof Renegade soldier && soldier.isAlive() && leaves(level, soldier)) soldiers.add(soldier);
        soldiers.forEach(Entity::discard);
        comeBack(level, data);
        rpg.medievalrpg.networking.MapPackets.broadcast(level.getServer());
        for (var player : level.players()) {
            if (player.blockPosition().distSqr(village) > 160 * 160) continue;
            player.displayClientMessage(Component.translatable("siege.medievalrpg.recovered").withStyle(ChatFormatting.GREEN), false);
            player.playNotifySound(SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 1, 1);
        }
    }

    /** Whether the soldier held a village that is no longer in the hands of the Legion. */
    private static boolean leaves(ServerLevel level, Entity soldier) {
        return soldier.getPersistentData().contains(HOLDS) && !fallen(level, BlockPos.of(soldier.getPersistentData().getLong(HOLDS)));
    }

    private static void comeBack(ServerLevel level, Data data) {
        if (data.returning.isEmpty()) return;
        var waiting = new ArrayList<CompoundTag>();
        for (var tag : List.copyOf(data.returning)) {
            var pos = tag.getList("Pos", Tag.TAG_DOUBLE);
            if (!level.isPositionEntityTicking(BlockPos.containing(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)))) {
                waiting.add(tag);
                continue;
            }
            if (tag.hasUUID("UUID") && level.getEntity(tag.getUUID("UUID")) != null) continue;
            var villager = EntityType.loadEntityRecursive(tag, level, one -> one);
            if (villager != null) level.addFreshEntityWithPassengers(villager);
        }
        if (waiting.size() == data.returning.size()) return;
        data.returning.clear();
        data.returning.addAll(waiting);
        data.setDirty();
    }

    /** Those of a fallen village who were far away when it fell flee too, and soldiers do not stay in one that has recovered. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
        if (event.getEntity() instanceof Renegade soldier) {
            if (event.loadedFromDisk() && leaves(level, soldier)) event.setCanceled(true);
            return;
        }
        if (!(event.getEntity() instanceof Villager villager) || Siege.defender(villager)) return;
        var data = Data.get(level);
        var fall = data.falls.get(villageOf(villager));
        if (fall == null) return;
        event.setCanceled(true);
        // Those who would only now be born or called to a post are not of the village yet; whoever comes back through a portal is.
        if (!event.loadedFromDisk() && !NpcPopulation.get(level).residents.containsKey(villager.getUUID())) return;
        pack(fall, villager);
        data.setDirty();
    }

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD || level.getGameTime() % 100 != 0) return;
        var data = Data.get(level);
        comeBack(level, data);
        for (var village : List.copyOf(data.falls.keySet())) {
            var fall = data.falls.get(village);
            if (fall.unseen && level.isPositionEntityTicking(BlockPos.of(village))) {
                fall.unseen = false;
                data.setDirty();
                Settlements.get(level).at(BlockPos.of(village)).ifPresent(found -> overrun(level, found, fall));
            }
            // The blocks are put back with the land awake: the next time somebody comes by.
            if (level.getGameTime() >= fall.until && level.isPositionEntityTicking(BlockPos.of(village))) recover(level, BlockPos.of(village));
        }
    }
}
