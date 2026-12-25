package rpg.medievalrpg.dragon;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.NpcLaw;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * What dragons have burnt in the villages. Nothing burns for real: each block is changed for another and remembered, and
 * the neighbours put them back one by one until, some two days later, nothing is left to be seen.
 */
public final class Scorch extends SavedData {
    private static final Factory<Scorch> FACTORY = new Factory<>(Scorch::new, Scorch::load);
    /** When they begin to mend it and how long it takes. */
    static final long BEGINS = 6_000, TAKES = 40_000;
    private static final int MOST = 700, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    private record Change(BlockPos at, BlockState was, BlockState is) {}

    private static final class Burn {
        long since;
        int mended;
        /** The first to be burnt is the last to be mended. */
        final List<Change> changes = new ArrayList<>();
    }

    private final Map<Long, Burn> burns = new HashMap<>();

    static Scorch get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_scorch");
    }

    private static Scorch load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new Scorch();
        var blocks = BuiltInRegistries.BLOCK.asLookup();
        for (var each : tag.getList("burns", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) each;
            var burn = new Burn();
            burn.since = saved.getLong("since");
            burn.mended = saved.getInt("mended");
            for (var one : saved.getList("changes", Tag.TAG_COMPOUND)) {
                var kept = (CompoundTag) one;
                burn.changes.add(new Change(BlockPos.of(kept.getLong("at")), NbtUtils.readBlockState(blocks, kept.getCompound("was")), NbtUtils.readBlockState(blocks, kept.getCompound("is"))));
            }
            data.burns.put(saved.getLong("village"), burn);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        burns.forEach((village, burn) -> {
            var saved = new CompoundTag();
            saved.putLong("village", village);
            saved.putLong("since", burn.since);
            saved.putInt("mended", burn.mended);
            var changes = new ListTag();
            for (var change : burn.changes) {
                var kept = new CompoundTag();
                kept.putLong("at", change.at.asLong());
                kept.put("was", NbtUtils.writeBlockState(change.was));
                kept.put("is", NbtUtils.writeBlockState(change.is));
                changes.add(kept);
            }
            saved.put("changes", changes);
            list.add(saved);
        });
        tag.put("burns", list);
        return tag;
    }

    /** The top of a house in the column of {@code pos}, or null if nobody built anything there. */
    @Nullable
    static BlockPos roof(ServerLevel level, BlockPos pos) {
        var top = Conquest.top(level, pos);
        if (top == null || !burns(level, top)) return null;
        // On the ground it would be a pit.
        for (int down = 1; down <= 4; down++) if (level.getBlockState(top.below(down)).isAir()) return top;
        return null;
    }

    private static boolean burns(ServerLevel level, BlockPos pos) {
        var state = level.getBlockState(pos);
        return Conquest.built(state) && !state.hasBlockEntity() && !rpg.medievalrpg.hold.Kind.marks(state) && !NpcLaw.protectedBlock(state) && state.getDestroySpeed(level, pos) >= 0;
    }

    static void burn(ServerLevel level, BlockPos village, BlockPos at, DragonKind kind, double radius) {
        var data = get(level);
        var burn = data.burns.computeIfAbsent(village.asLong(), key -> new Burn());
        burn.since = level.getGameTime();
        burn.mended = 0;
        int r = (int) Math.ceil(radius);
        for (var pos : BlockPos.betweenClosed(at.offset(-r, -r, -r), at.offset(r, r, r))) {
            double far = Math.sqrt(pos.distSqr(at));
            if (far > radius || burn.changes.size() >= MOST || !burns(level, pos)) continue;
            var was = level.getBlockState(pos);
            boolean mine = burn.changes.stream().anyMatch(change -> change.at.equals(pos));
            if (mine) continue;
            var next = far < radius * 0.55 ? Blocks.AIR.defaultBlockState() : ruin(kind, level.random);
            // What is no whole block would become one.
            if (!was.isCollisionShapeFullBlock(level, pos) && !next.isAir()) next = Blocks.AIR.defaultBlockState();
            if (level.setBlock(pos, next, FLAGS)) burn.changes.add(new Change(pos.immutable(), was, next));
        }
        data.setDirty();
    }

    private static BlockState ruin(DragonKind kind, RandomSource random) {
        var blocks = switch (kind) {
            case FIRE -> new Block[]{Blocks.BLACKSTONE, Blocks.BASALT, Blocks.MAGMA_BLOCK, Blocks.BLACK_TERRACOTTA};
            case ICE -> new Block[]{Blocks.PACKED_ICE, Blocks.SNOW_BLOCK, Blocks.PACKED_ICE, Blocks.POWDER_SNOW};
            case VENOM -> new Block[]{Blocks.MOSS_BLOCK, Blocks.MUD, Blocks.GREEN_TERRACOTTA, Blocks.SLIME_BLOCK};
            case STORM -> new Block[]{Blocks.BLACKSTONE, Blocks.GRAY_TERRACOTTA, Blocks.TUFF, Blocks.COBBLED_DEEPSLATE};
        };
        return blocks[random.nextInt(blocks.length)].defaultBlockState();
    }

    /** Those who attack {@code village} set fire to a roof near {@code around}; true if they found one. */
    public static boolean torch(ServerLevel level, BlockPos village, BlockPos around, int reach) {
        for (int tries = 0; tries < 16; tries++) {
            var at = roof(level, around.offset(level.random.nextInt(reach * 2 + 1) - reach, 0, level.random.nextInt(reach * 2 + 1) - reach));
            if (at == null) continue;
            burn(level, village, at, DragonKind.FIRE, 1.3 + level.random.nextDouble() * 0.7);
            DragonKind.FIRE.burst(level, net.minecraft.world.phys.Vec3.atBottomCenterOf(at.above()), 1.5);
            level.playSound(null, at, net.minecraft.sounds.SoundEvents.FIRECHARGE_USE, SoundSource.HOSTILE, 1.5F, 0.8F);
            return true;
        }
        return false;
    }

    /** All that was burnt in {@code village} is as it was, at once. */
    public static void mendAll(ServerLevel level, BlockPos village) {
        var data = get(level);
        var burn = data.burns.get(village.asLong());
        if (burn == null) return;
        burn.since = level.getGameTime() - BEGINS - TAKES;
        data.mend(level, level.getGameTime());
    }

    public static int left(ServerLevel level, BlockPos village) {
        var burn = get(level).burns.get(village.asLong());
        return burn == null ? 0 : burn.changes.size();
    }

    static void onTick(LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == Level.OVERWORLD && level.getGameTime() % 20 == 0) get(level).mend(level, level.getGameTime());
    }

    /** As much is mended as should be by {@code now}: whoever was away for long finds it all done. */
    void mend(ServerLevel level, long now) {
        for (var village : List.copyOf(burns.keySet())) {
            var burn = burns.get(village);
            if (!level.isPositionEntityTicking(BlockPos.of(village))) continue;
            double part = (now - burn.since - BEGINS) / (double) TAKES;
            int due = part >= 1 ? Integer.MAX_VALUE : (int) (part * (burn.changes.size() + burn.mended));
            while (!burn.changes.isEmpty() && burn.mended < due) {
                var change = burn.changes.getLast();
                if (!level.isLoaded(change.at)) break;
                burn.changes.removeLast();
                burn.mended++;
                setDirty();
                // What somebody has built or broken there since then is theirs.
                if (level.getBlockState(change.at) != change.is) continue;
                level.setBlock(change.at, change.was, FLAGS);
                if (due == Integer.MAX_VALUE) continue;
                level.sendParticles(ParticleTypes.HAPPY_VILLAGER, change.at.getX() + 0.5, change.at.getY() + 0.8, change.at.getZ() + 0.5, 6, 0.4, 0.3, 0.4, 0);
                level.playSound(null, change.at, change.was.getSoundType(level, change.at, null).getPlaceSound(), SoundSource.BLOCKS, 1, 0.9F);
            }
            if (burn.changes.isEmpty()) {
                burns.remove(village);
                setDirty();
            }
        }
    }
}
