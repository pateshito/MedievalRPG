package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.BannerItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.Tags;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.village.Culture;
import rpg.medievalrpg.village.HouseBuilder;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/** The builder of the village raises what they are told, where they are told, in the manner of any people, with what there is in the store. */
public final class Masons {
    /** What they know how to raise. */
    static final List<Kind> WORKS = List.of(Kind.HOUSE, Kind.STORE, Kind.LUMBER, Kind.SMITHY, Kind.MINE, Kind.MARKET, Kind.INN, Kind.BARRACKS, Kind.HEALER, Kind.SCHOOL, Kind.BUILDER);
    /** How long a building takes to somebody who has just learnt the trade. */
    private static final int TAKES = 3_600, TURN = 10;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
    private static final Map<BlockPos, Work> GOING = new HashMap<>();

    /** One that is being raised. */
    private static final class Work {
        final ArrayDeque<Map.Entry<BlockPos, BlockState>> left = new ArrayDeque<>();
        int total, waited;
        Kind kind = Kind.HOUSE;
        BlockPos door = BlockPos.ZERO;
        Direction front = Direction.NORTH;
    }

    private Masons() {}

    static void onStopped() {
        GOING.clear();
    }

    /** What it costs: logs or planks, counted in planks; stone; and the pay in copper. */
    public static int[] price(Kind kind) {
        return cost(kind);
    }

    static int[] cost(Kind kind) {
        return switch (kind) {
            case HOUSE -> new int[]{128, 48, 400};
            case STORE, LUMBER, MARKET, BUILDER -> new int[]{192, 64, 600};
            case SCHOOL -> new int[]{256, 64, 1_200};
            default -> new int[]{192, 128, 800};
        };
    }

    private static int wood(ItemStack stack) {
        return stack.is(ItemTags.LOGS) ? 4 : stack.is(ItemTags.PLANKS) ? 1 : 0;
    }

    private static final Predicate<ItemStack> STONE = stack -> stack.is(Tags.Items.COBBLESTONES) || stack.is(Tags.Items.STONES) || stack.is(ItemTags.STONE_BRICKS) || stack.is(net.minecraft.world.item.Items.DEEPSLATE_BRICKS) || stack.is(net.minecraft.world.item.Items.BRICKS);

    static int wood(ServerLevel level, ServerPlayer player, Hold hold) {
        Predicate<ItemStack> logs = stack -> wood(stack) == 4, planks = stack -> wood(stack) == 1;
        return (Steward.count(level, hold, logs) + Desk.carried(player, logs)) * 4 + Steward.count(level, hold, planks) + Desk.carried(player, planks);
    }

    static int stone(ServerLevel level, ServerPlayer player, Hold hold) {
        return Steward.count(level, hold, STONE) + Desk.carried(player, STONE);
    }

    static boolean working(Hold hold) {
        return hold.works.contains("kind");
    }

    /** How much of it is done, in hundredths. */
    static int done(Hold hold) {
        var work = GOING.get(hold.center);
        if (work == null || work.total == 0) return hold.works.getInt("done");
        return 100 - work.left.size() * 100 / work.total;
    }

    /** What is put in each, the first where whoever comes in sees it. */
    private static List<BlockState> things(Kind kind) {
        var all = new ArrayList<Block>();
        switch (kind) {
            case HALL -> all.addAll(List.of(HoldThings.TABLE.get(), Blocks.BOOKSHELF, Blocks.CHEST, Blocks.BOOKSHELF, Blocks.DECORATED_POT, Blocks.POTTED_FERN));
            case STORE -> all.addAll(List.of(Blocks.BARREL, Blocks.BARREL, Blocks.BARREL, Blocks.BARREL, Blocks.BARREL, Blocks.BARREL, Blocks.HAY_BLOCK, Blocks.DECORATED_POT));
            case SMITHY -> all.addAll(List.of(Blocks.SMITHING_TABLE, Blocks.FURNACE, Blocks.BLAST_FURNACE, Blocks.CHEST, Blocks.IRON_BARS, Blocks.DECORATED_POT));
            case MARKET -> all.addAll(List.of(Blocks.BARREL, Blocks.LOOM, Blocks.BARREL, Blocks.WHITE_WOOL, Blocks.RED_WOOL, Blocks.CHEST, Blocks.DECORATED_POT));
            case INN -> all.addAll(List.of(Blocks.SMOKER, Blocks.BARREL, Blocks.BARREL, Blocks.POTTED_FERN, Blocks.BARREL, Blocks.DECORATED_POT));
            case BARRACKS -> all.addAll(List.of(Blocks.GRINDSTONE, Blocks.TARGET, Blocks.CHEST, Blocks.HAY_BLOCK));
            case LUMBER -> all.addAll(List.of(Blocks.FLETCHING_TABLE, Blocks.OAK_LOG, Blocks.OAK_LOG, Blocks.SPRUCE_LOG, Blocks.SPRUCE_LOG, Blocks.BIRCH_LOG, Blocks.CHEST));
            case MINE -> all.addAll(List.of(Blocks.STONECUTTER, Blocks.FURNACE, Blocks.CHEST, Blocks.STONE_BRICKS, Blocks.COBBLESTONE, Blocks.DECORATED_POT));
            case SCHOOL -> all.addAll(List.of(Blocks.LECTERN, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.BOOKSHELF, Blocks.POTTED_AZALEA));
            case HEALER -> all.addAll(List.of(Blocks.BREWING_STAND, Blocks.POTTED_POPPY, Blocks.POTTED_ALLIUM, Blocks.POTTED_RED_MUSHROOM, Blocks.CHEST, Blocks.BOOKSHELF));
            default -> all.addAll(List.of(Blocks.CARTOGRAPHY_TABLE, Blocks.CRAFTING_TABLE, Blocks.CHEST, Blocks.OAK_PLANKS, Blocks.BRICKS, Blocks.DECORATED_POT));
        }
        return all.stream().map(Block::defaultBlockState).toList();
    }

    private static int beds(Kind kind) {
        return kind == Kind.INN ? 2 : kind == Kind.BARRACKS ? 4 : 0;
    }

    /** The blocks of one of {@code kind}, from the ground up. */
    static Map<BlockPos, BlockState> draw(ServerLevel level, Kind kind, Culture.Habitat style, BlockPos door, Direction front) {
        var plan = HouseBuilder.draw(level, style, door, front, kind != Kind.HOUSE, kind == Kind.HOUSE ? List.of() : things(kind), beds(kind), level.random);
        // In a home there is nothing somebody would take for a workshop.
        if (kind == Kind.HOUSE) plan.replaceAll((pos, state) -> Kind.of(state) != null ? Blocks.BOOKSHELF.defaultBlockState() : state);
        return plan;
    }

    /** Why nothing can be raised there, as a key, or empty. */
    static String why(ServerLevel level, Hold hold, Kind kind, Culture.Habitat style, BlockPos door, Direction front) {
        var ground = HouseBuilder.ground(style, door, front, kind != Kind.HOUSE);
        var village = Holds.village(level, hold);
        if (!village.contains(new BlockPos(ground[0], door.getY(), ground[1])) || !village.contains(new BlockPos(ground[2], door.getY(), ground[3]))) return "outside";
        return HouseBuilder.why(level, style, door, front, kind != Kind.HOUSE);
    }

    /** {@code player} wants one of {@code kind} there; the key of why not, or empty when the work has begun. */
    static String order(ServerPlayer player, Hold hold, Kind kind, Culture.Habitat style, BlockPos door, Direction front) {
        var level = player.serverLevel();
        if (!hold.member(player.getUUID()) || !WORKS.contains(kind)) return "works.not_yours";
        if (working(hold)) return "works.busy";
        if (Steward.workers(level, hold, Kind.BUILDER).isEmpty()) return "works.nobody";
        String why = why(level, hold, kind, style, door, front);
        if (!why.isEmpty()) return "works." + why;
        var cost = cost(kind);
        if (wood(level, player, hold) < cost[0]) return "works.wood";
        if (stone(level, player, hold) < cost[1]) return "works.stone";
        if (!Desk.pay(player, hold, cost[2])) return "money";
        takeWood(level, player, hold, cost[0]);
        Desk.take(level, player, hold, STONE, cost[1]);
        begin(level, hold, kind, style, door, front);
        Holds.tell(level, hold, Component.translatable("hold.medievalrpg.works.begins", Component.translatable("hold.medievalrpg.kind." + kind.getSerializedName())).withStyle(ChatFormatting.GREEN));
        return "";
    }

    private static void takeWood(ServerLevel level, ServerPlayer player, Hold hold, int wanted) {
        Predicate<ItemStack> logs = stack -> wood(stack) == 4, planks = stack -> wood(stack) == 1;
        int some = Math.min(wanted, Steward.count(level, hold, planks) + Desk.carried(player, planks));
        Desk.take(level, player, hold, planks, some);
        int most = Steward.count(level, hold, logs) + Desk.carried(player, logs), used = Math.min(most, (wanted - some + 3) / 4);
        Desk.take(level, player, hold, logs, used);
    }

    static void begin(ServerLevel level, Hold hold, Kind kind, Culture.Habitat style, BlockPos door, Direction front) {
        var work = new Work();
        work.kind = kind;
        work.door = door.immutable();
        work.front = front;
        draw(level, kind, style, door, front).forEach((pos, state) -> work.left.add(Map.entry(pos, state)));
        work.total = work.left.size();
        GOING.put(hold.center, work);
        hold.works = save(work);
        Holds.get(level.getServer()).setDirty();
    }

    private static CompoundTag save(Work work) {
        var tag = new CompoundTag();
        tag.putString("kind", work.kind.getSerializedName());
        tag.putLong("door", work.door.asLong());
        tag.putInt("front", work.front.get2DDataValue());
        tag.putInt("total", work.total);
        tag.putInt("done", work.total == 0 ? 100 : 100 - work.left.size() * 100 / work.total);
        var states = new LinkedHashMap<BlockState, Integer>();
        var blocks = new long[work.left.size()];
        var which = new int[blocks.length];
        int k = 0;
        for (var entry : work.left) {
            blocks[k] = entry.getKey().asLong();
            which[k++] = states.computeIfAbsent(entry.getValue(), state -> states.size());
        }
        var palette = new ListTag();
        states.keySet().forEach(state -> palette.add(NbtUtils.writeBlockState(state)));
        tag.put("palette", palette);
        tag.putLongArray("blocks", blocks);
        tag.putIntArray("which", which);
        return tag;
    }

    private static Work load(CompoundTag tag) {
        var work = new Work();
        for (var kind : Kind.values()) if (kind.getSerializedName().equals(tag.getString("kind"))) work.kind = kind;
        work.door = BlockPos.of(tag.getLong("door"));
        work.front = Direction.from2DDataValue(tag.getInt("front"));
        work.total = tag.getInt("total");
        var lookup = BuiltInRegistries.BLOCK.asLookup();
        var palette = tag.getList("palette", Tag.TAG_COMPOUND).stream().map(row -> NbtUtils.readBlockState(lookup, (CompoundTag) row)).toList();
        var blocks = tag.getLongArray("blocks");
        var which = tag.getIntArray("which");
        for (int k = 0; k < Math.min(blocks.length, which.length); k++) if (which[k] < palette.size()) work.left.add(Map.entry(BlockPos.of(blocks[k]), palette.get(which[k])));
        return work;
    }

    static void tick(ServerLevel level, Hold hold) {
        if (!working(hold) || level.getGameTime() % TURN != 0) return;
        var work = GOING.computeIfAbsent(hold.center, at -> load(hold.works));
        if (!level.isPositionEntityTicking(work.door)) return;
        // They put down their tools at night and when somebody attacks.
        long time = Math.floorMod(level.getDayTime(), Steward.DAY);
        Villager builder = null;
        int skill = 0;
        for (var one : Steward.workers(level, hold, Kind.BUILDER)) if (hold.folk(one.id()).wounded == 0) {
            skill += hold.folk(one.id()).skill + 1;
            if (builder == null && level.getEntity(one.id()) instanceof Villager body) builder = body;
        }
        boolean rests = skill == 0 || time > 12_500 || Perils.fighting(hold);
        if (builder != null) Townsfolk.busy(builder.getUUID(), !rests);
        if (rests) return;
        if (builder != null) attend(level, work, builder);
        int count = Math.max(1, (int) Math.ceil(work.total * (double) TURN / TAKES * skill / 2));
        for (int k = 0; k < count && !work.left.isEmpty(); k++) place(level, work, k == 0);
        if (work.left.isEmpty()) finish(level, hold, work, builder);
        else if (level.getGameTime() % 200 == 0) {
            hold.works = save(work);
            Holds.get(level.getServer()).setDirty();
        }
    }

    private static void attend(ServerLevel level, Work work, Villager builder) {
        if (builder.isSleeping() || Townsfolk.talking(builder)) return;
        var next = work.left.peek();
        var by = work.door.relative(work.front, 2);
        if (!builder.blockPosition().closerThan(by, 4)) {
            Townsfolk.walk(builder, by, 0.6F, 1);
            // The way there may be behind what they are raising.
            if (level.getGameTime() % 600 == 0) {
                var spot = Strangers.beside(level, by, builder);
                if (spot != null) builder.teleportTo(spot.x, spot.y, spot.z);
            }
            return;
        }
        if (next == null) return;
        builder.getLookControl().setLookAt(next.getKey().getX() + 0.5, next.getKey().getY() + 0.5, next.getKey().getZ() + 0.5);
        builder.swing(InteractionHand.MAIN_HAND);
    }

    private static void place(ServerLevel level, Work work, boolean seen) {
        var entry = work.left.poll();
        var pos = entry.getKey();
        var state = entry.getValue();
        var there = level.getBlockState(pos);
        // What somebody has built there since then is theirs.
        if (there == state || there.hasBlockEntity() || Conquest.built(there) && !there.is(BlockTags.LOGS)) return;
        if (state.blocksMotion() && work.waited < work.total && !level.getEntitiesOfClass(LivingEntity.class, new AABB(pos), LivingEntity::isAlive).isEmpty()) {
            work.waited++;
            work.left.add(entry);
            return;
        }
        level.setBlock(pos, state, FLAGS);
        if (!seen || state.isAir()) return;
        var sound = state.getSoundType(level, pos, null);
        level.playSound(null, pos, sound.getPlaceSound(), SoundSource.BLOCKS, 0.8F, sound.getPitch() * 0.9F);
        level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.6, pos.getZ() + 0.5, 6, 0.4, 0.3, 0.4, 0);
    }

    /** All of it at once, for the tests and whoever is in a hurry. */
    static void hurry(ServerLevel level, Hold hold) {
        if (!working(hold)) return;
        var work = GOING.computeIfAbsent(hold.center, at -> load(hold.works));
        work.waited = work.total;
        while (!work.left.isEmpty()) place(level, work, false);
        finish(level, hold, work, null);
    }

    private static void finish(ServerLevel level, Hold hold, Work work, @Nullable Villager builder) {
        GOING.remove(hold.center);
        hold.works = new CompoundTag();
        for (var one : Steward.workers(level, hold, Kind.BUILDER)) Townsfolk.busy(one.id(), false);
        hang(level, hold, work);
        Holds.look(level, hold, Integer.MAX_VALUE);
        var text = Component.translatable("hold.medievalrpg.works.done", Component.translatable("hold.medievalrpg.kind." + work.kind.getSerializedName()));
        hold.tell(level.getDayTime() / Steward.DAY, text);
        Holds.tell(level, hold, text.copy().withStyle(ChatFormatting.GREEN));
        level.playSound(null, work.door, net.minecraft.sounds.SoundEvents.PLAYER_LEVELUP, SoundSource.BLOCKS, 0.7F, 1);
        for (var player : Holds.members(level, hold)) rpg.medievalrpg.player.Milestones.grant(player, "hold_built");
    }

    /** The banner of the village by the door. */
    private static void hang(ServerLevel level, Hold hold, Work work) {
        if (!(hold.banner.getItem() instanceof BannerItem banner)) return;
        for (var side : new Direction[]{work.front.getClockWise(), work.front.getCounterClockWise()}) for (int far = 1; far <= 2; far++) {
            var at = work.door.relative(work.front).relative(side, far).above(2);
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isAir() || !level.getBlockState(at.relative(work.front.getOpposite())).isSolid()) continue;
            var wall = BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(banner.getColor().getName() + "_wall_banner"));
            level.setBlock(at, wall.defaultBlockState().setValue(WallBannerBlock.FACING, work.front), FLAGS);
            if (level.getBlockEntity(at) instanceof BannerBlockEntity cloth) {
                cloth.fromItem(hold.banner, banner.getColor());
                cloth.setChanged();
                level.sendBlockUpdated(at, level.getBlockState(at), level.getBlockState(at), Block.UPDATE_CLIENTS);
            }
            return;
        }
    }
}
