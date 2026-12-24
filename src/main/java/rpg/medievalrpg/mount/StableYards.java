package rpg.medievalrpg.mount;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.PipeBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.CharismaPricing;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.npc.Festival;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.player.training.ProfessionPerks;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The stables of the villages: a couple of roofed stalls, put up where there is room the first time somebody comes, with a
 * mount of the race of the village for sale in each. A day after one is sold there is another.
 */
public final class StableYards {
    private static final int TURN = 100, FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE, SURE = 200;
    private static final long DAY = 24_000;
    /** Ticks until it looks again for room where there was none. */
    private static final long AGAIN = 2_400;

    /** One stall: what it sells, where that stands, which way it looks and, once sold, when there will be another. */
    static final class Stall {
        final MountKind kind;
        final BlockPos at;
        final Direction front;
        @Nullable UUID mount;
        long restock;

        Stall(MountKind kind, BlockPos at, Direction front) {
            this.kind = kind;
            this.at = at;
            this.front = front;
        }
    }

    private static final class Yard {
        final List<Stall> stalls = new ArrayList<>();
        /** When it was last tried to put up those that are missing. */
        long tried = Long.MIN_VALUE;
    }

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Yard> yards = new LinkedHashMap<>();

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_stables");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            for (var each : tag.getList("yards", Tag.TAG_COMPOUND)) {
                var row = (CompoundTag) each;
                var yard = new Yard();
                yard.tried = row.getLong("tried");
                for (var one : row.getList("stalls", Tag.TAG_COMPOUND)) {
                    var kept = (CompoundTag) one;
                    for (var kind : MountKind.values()) if (kind.id().equals(kept.getString("kind"))) {
                        var stall = new Stall(kind, BlockPos.of(kept.getLong("at")), Direction.from2DDataValue(kept.getInt("front")));
                        if (kept.hasUUID("mount")) stall.mount = kept.getUUID("mount");
                        stall.restock = kept.getLong("restock");
                        yard.stalls.add(stall);
                    }
                }
                data.yards.put(row.getLong("village"), yard);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var rows = new ListTag();
            yards.forEach((village, yard) -> {
                var row = new CompoundTag();
                row.putLong("village", village);
                row.putLong("tried", yard.tried);
                var stalls = new ListTag();
                for (var stall : yard.stalls) {
                    var kept = new CompoundTag();
                    kept.putString("kind", stall.kind.id());
                    kept.putLong("at", stall.at.asLong());
                    kept.putInt("front", stall.front.get2DDataValue());
                    if (stall.mount != null) kept.putUUID("mount", stall.mount);
                    kept.putLong("restock", stall.restock);
                    stalls.add(kept);
                }
                row.put("stalls", stalls);
                rows.add(row);
            });
            tag.put("yards", rows);
            return tag;
        }
    }

    /** What each has asked the price of, and when: asking again buys it. */
    private record Asked(UUID mount, long when) {}

    private static final Map<UUID, Asked> ASKED = new HashMap<>();

    private StableYards() {}

    /** What is sold in {@code village}. */
    static List<MountKind> wanted(Settlement village) {
        if (village.great()) return MountKind.capital(village.dark());
        var kind = MountKind.of(village.race);
        return kind == null ? List.of() : List.of(kind, kind);
    }

    static List<Stall> stalls(ServerLevel level, Settlement village) {
        var yard = Data.get(level).yards.get(village.center.asLong());
        return yard == null ? List.of() : yard.stalls;
    }

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % TURN != 0) return;
        for (var village : List.copyOf(Settlements.get(level).all())) {
            if (!level.isPositionEntityTicking(village.center) || level.getNearestPlayer(village.center.getX(), village.center.getY(), village.center.getZ(), village.radius() + 48, false) == null) continue;
            keep(level, village);
        }
    }

    /** Puts up what is missing and brings another where one has been sold. */
    static void keep(ServerLevel level, Settlement village) {
        var wanted = wanted(village);
        if (wanted.isEmpty()) return;
        var data = Data.get(level);
        var yard = data.yards.computeIfAbsent(village.center.asLong(), key -> new Yard());
        long now = level.getGameTime();
        // Not in the middle of a feast or of a battle, for what is there then goes away.
        if (yard.stalls.size() < wanted.size() && (yard.tried == Long.MIN_VALUE || now - yard.tried > AGAIN || now < yard.tried) && Festival.peaceful(level, village.center) && !Festival.today(level, village.center)) {
            yard.tried = now;
            data.setDirty();
            var missing = new ArrayList<>(wanted);
            for (var stall : yard.stalls) missing.remove(stall.kind);
            for (var kind : missing) {
                var stall = raise(level, village, kind);
                if (stall != null) yard.stalls.add(stall);
            }
        }
        for (var stall : yard.stalls) stock(level, data, stall, now);
    }

    private static void stock(ServerLevel level, Data data, Stall stall, long now) {
        if (!level.isPositionEntityTicking(stall.at) || !level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(stall.at))) return;
        if (stall.mount != null) {
            if (level.getEntity(stall.mount) instanceof Mount there && there.price() > 0 && there.isAlive()) return;
            stall.mount = null;
            stall.restock = now + DAY;
            data.setDirty();
            return;
        }
        if (now < stall.restock && stall.restock - now <= DAY) return;
        // The one sold may still be there.
        if (!level.getEntitiesOfClass(Mount.class, new AABB(stall.at).inflate(1.5)).isEmpty()) return;
        var mount = stall.kind.type().create(level);
        if (mount == null) return;
        float turn = stall.front.toYRot();
        mount.moveTo(stall.at.getX() + 0.5, stall.at.getY(), stall.at.getZ() + 0.5, turn, 0);
        mount.setYBodyRot(turn);
        mount.setYHeadRot(turn);
        mount.finalizeSpawn(level, level.getCurrentDifficultyAt(stall.at), MobSpawnType.STRUCTURE, null);
        mount.setAge(0);
        mount.setPersistenceRequired();
        mount.equipSaddle(new ItemStack(Items.SADDLE), null);
        mount.setPrice(stall.kind.price);
        level.addFreshEntity(mount);
        stall.mount = mount.getUUID();
        data.setDirty();
    }

    // ---- the building

    /** With a roof on four posts, or only a tether where there is no room for that. */
    @Nullable
    private static Stall raise(ServerLevel level, Settlement village, MountKind kind) {
        var near = Festival.around(village, 9, 44);
        // On open ground if there is any, or else on what is paved; and where there is no room at all, just outside.
        for (int turn = 0; turn < 4; turn++) for (var column : turn == 3 ? outside(village) : near) {
            boolean whole = turn != 2;
            var at = Festival.floor(level, column);
            for (int up = 7; at == null && turn == 3 && up <= 14; up += 7) {
                at = Festival.floor(level, column.above(up));
                if (at == null) at = Festival.floor(level, column.below(up));
            }
            if (at == null || turn == 0 && !natural(level.getBlockState(at.below()))) continue;
            var front = Direction.getNearest(village.center.getX() - column.getX(), 0, village.center.getZ() - column.getZ());
            int wide = whole ? 2 : 1, high = high(kind);
            if (!room(level, village, at, front, wide, high)) continue;
            build(level, village, at, front, whole, high);
            return new Stall(kind, at, front);
        }
        return null;
    }

    private static boolean natural(BlockState ground) {
        return ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA) || ground.is(BlockTags.SNOW);
    }

    /** The columns around the village, one of each three. */
    private static List<BlockPos> outside(Settlement village) {
        var all = new ArrayList<BlockPos>();
        int from = village.radius() + 3, to = from + 24;
        for (int x = -to; x <= to; x += 3) for (int z = -to; z <= to; z += 3) if (Math.max(Math.abs(x), Math.abs(z)) >= from) all.add(village.center.offset(x, 0, z));
        all.sort(java.util.Comparator.comparingDouble(at -> at.distSqr(village.center)));
        return all;
    }

    private static int high(MountKind kind) {
        return Math.max(3, (int) Math.ceil(kind.high + 0.3));
    }

    /** Flat and free ground around {@code at}, with a way out before it, away from doors and from where the guards walk. */
    private static boolean room(ServerLevel level, Settlement village, BlockPos at, Direction front, int wide, int high) {
        var side = front.getClockWise();
        for (int s = -wide; s <= wide; s++) for (int f = -wide; f <= wide + 2; f++) {
            var foot = at.relative(side, s).relative(front, f);
            if (!level.isLoaded(foot) || !level.getBlockState(foot.below()).isFaceSturdy(level, foot.below(), Direction.UP)) return false;
            if (level.getBlockState(foot.below()).is(BlockTags.PLANKS) || foot.equals(village.spawn()) || f <= wide && village.patrol().contains(foot)) return false;
            for (int h = 0; h <= (f > wide ? 1 : high); h++) {
                var state = level.getBlockState(foot.above(h));
                if (!Festival.free(state) || state.is(BlockTags.CROPS)) return false;
            }
        }
        for (int s = -wide - 2; s <= wide + 2; s++) for (int f = -wide - 2; f <= wide + 1; f++) for (int h = 0; h < 2; h++) {
            var state = level.getBlockState(at.relative(side, s).relative(front, f).above(h));
            if (state.is(BlockTags.DOORS) || state.is(BlockTags.FENCE_GATES) || state.is(BlockTags.BEDS)) return false;
        }
        return level.getEntitiesOfClass(LivingEntity.class, new AABB(at).inflate(wide, 1, wide)).isEmpty();
    }

    private static void build(ServerLevel level, Settlement village, BlockPos at, Direction front, boolean whole, int high) {
        var side = front.getClockWise();
        var random = RandomSource.create(at.asLong());
        var fence = (village.dark() ? Blocks.NETHER_BRICK_FENCE : Blocks.SPRUCE_FENCE).defaultBlockState();
        var roof = (village.dark() ? Blocks.NETHER_BRICK_SLAB : Blocks.SPRUCE_SLAB).defaultBlockState();
        if (!whole) {
            var post = at.relative(side).relative(front, -1);
            level.setBlock(post, fence, FLAGS);
            level.setBlock(post.above(), fence, FLAGS);
            level.setBlock(post.above(2), Blocks.LANTERN.defaultBlockState(), FLAGS);
            level.setBlock(at.relative(side, -1).relative(front, -1), Blocks.HAY_BLOCK.defaultBlockState(), FLAGS);
            return;
        }
        for (int s = -2; s <= 2; s++) for (int f = -2; f <= 2; f++) {
            var foot = at.relative(side, s).relative(front, f);
            boolean corner = Math.abs(s) == 2 && Math.abs(f) == 2;
            if (corner) for (int h = 0; h < high; h++) level.setBlock(foot.above(h), fence, FLAGS);
            else if (Math.abs(s) == 2 || f == -2) {
                // Joined to those on both sides.
                var along = f == -2 ? side : front;
                level.setBlock(foot, fence.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(along), true).setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(along.getOpposite()), true), FLAGS);
            } else if (level.getBlockState(foot.below()).is(BlockTags.DIRT)) {
                level.setBlock(foot, Blocks.AIR.defaultBlockState(), FLAGS);
                level.setBlock(foot.below(), (random.nextBoolean() ? Blocks.COARSE_DIRT : Blocks.PODZOL).defaultBlockState(), FLAGS);
            }
            level.setBlock(foot.above(high), roof, FLAGS);
        }
        for (int s = -2; s <= 2; s += 4) {
            var post = at.relative(side, s);
            join(level, post.relative(front, 2), front.getOpposite());
            join(level, post.relative(front, -2), front);
            join(level, post.relative(front, -2), s < 0 ? side : side.getOpposite());
        }
        level.setBlock(at.relative(front, 2).above(high - 1), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true), FLAGS);
        // On the fence, out of the way of the largest.
        level.setBlock(at.relative(side, 2).relative(front, -1).above(), Blocks.HAY_BLOCK.defaultBlockState(), FLAGS);
    }

    private static void join(ServerLevel level, BlockPos pos, Direction to) {
        BlockState state = level.getBlockState(pos);
        if (state.getBlock() instanceof net.minecraft.world.level.block.FenceBlock) level.setBlock(pos, state.setValue(PipeBlock.PROPERTY_BY_DIRECTION.get(to), true), FLAGS);
    }

    // ---- the sale

    static long price(ServerPlayer player, Mount mount) {
        var progression = Medievalrpg.progression();
        return CharismaPricing.purchase(mount.price(), Math.min(0.5, (progression == null ? 0 : progression.stats(player).tradeBonus()) + ProfessionPerks.tradeBonus(player)));
    }

    /** The first time it tells what it costs and what it is good for, and the second it sells it. */
    static boolean offer(ServerPlayer player, Mount mount) {
        var level = player.serverLevel();
        var village = Settlements.get(level).containing(mount.blockPosition()).orElse(null);
        if (village != null && (NpcLaw.wanted(level, village.center, player) || !Festival.peaceful(level, village.center))) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.no_sale"), true);
            return false;
        }
        long cost = price(player, mount);
        var asked = ASKED.get(player.getUUID());
        if (asked == null || !asked.mount.equals(mount.getUUID()) || level.getGameTime() - asked.when > SURE || level.getGameTime() < asked.when) {
            ASKED.put(player.getUUID(), new Asked(mount.getUUID(), level.getGameTime()));
            var kind = mount.kind();
            player.displayClientMessage(Component.translatable("mount.medievalrpg.offer", kind.title(), coins(cost)).withStyle(ChatFormatting.GOLD), false);
            player.displayClientMessage(kind.about().copy().withStyle(ChatFormatting.GRAY), false);
            player.displayClientMessage(Component.translatable("mount.medievalrpg.talents", stars(mount.stars(0)), stars(mount.stars(1)), stars(mount.stars(2))).withStyle(ChatFormatting.GRAY), false);
            player.displayClientMessage(Component.translatable("mount.medievalrpg.offer_sure"), true);
            return false;
        }
        ASKED.remove(player.getUUID());
        if (Stable.full(player)) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.full", Stable.MOST), true);
            return false;
        }
        if (!Wallet.pay(player, cost, List.of())) {
            player.displayClientMessage(Component.translatable("mount.medievalrpg.poor", coins(cost)), true);
            return false;
        }
        mount.setPrice(0);
        mount.tameWithName(player);
        level.playSound(null, mount.blockPosition(), SoundEvents.VILLAGER_YES, SoundSource.NEUTRAL, 1, 1);
        return true;
    }

    private static String stars(int count) {
        return "★".repeat(count) + "☆".repeat(5 - count);
    }

    /** So much gold, silver and copper, without those of which there is none. */
    static Component coins(long copper) {
        var text = Component.empty();
        long[] each = {copper / 10_000, copper / 100 % 100, copper % 100};
        String[] names = {"gold", "silver", "copper"};
        boolean any = false;
        for (int i = 0; i < 3; i++) if (each[i] > 0) {
            if (any) text.append(" ");
            text.append(Component.translatable("mount.medievalrpg.coin." + names[i], each[i]));
            any = true;
        }
        return text;
    }

    static void onStopped() {
        ASKED.clear();
    }

    /** The middle of the stall is where the mount stands. */
    static Vec3 middle(Stall stall) {
        return Vec3.atBottomCenterOf(stall.at);
    }
}
