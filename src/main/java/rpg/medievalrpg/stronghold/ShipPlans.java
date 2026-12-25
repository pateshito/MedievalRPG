package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import rpg.medievalrpg.sea.SeaThings;
import rpg.medievalrpg.sea.ShipKind;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The ships, drawn block by block with their bow to the south. The water comes up to the bottom of height 0. The same
 * drawing is sailed ({@link rpg.medievalrpg.sea.Ship}) and lies wrecked on the reefs.
 */
public final class ShipPlans {
    static final String PREFIX = "ship_";

    /** A ship ready to sail. {@code guns} are its cannons, {@code left} is towards the east when the bow looks south. */
    public record Drawn(Map<BlockPos, BlockState> blocks, BlockPos helm, List<Gun> guns, List<BlockPos> holds, List<BlockPos> crew, int length, int beam, int draught, int deck, int top) {}

    public record Gun(BlockPos at, boolean left) {}

    /** Everything that changes how one looks. */
    public record Look(ShipKind kind, int guns, int sails, DyeColor cloth, boolean pirate) {}

    private final Blueprint b;
    private final ShipKind kind;
    private final Look look;
    /** Half of its length and of its beam, how deep it goes and the height of the planks one walks on. */
    private final int half, beam, draught, deck;
    /** Where the stern castle begins, or -1000 if it has none. */
    private final int castle;
    private final List<Gun> guns = new ArrayList<>();
    private final List<BlockPos> holds = new ArrayList<>(), crew = new ArrayList<>();
    private BlockPos helm = BlockPos.ZERO;

    private ShipPlans(Look look) {
        this.look = look;
        kind = look.kind();
        half = switch (kind) {
            case SLOOP -> 7;
            case CARAVEL -> 11;
            case GALLEON -> 16;
        };
        beam = switch (kind) {
            case SLOOP -> 2;
            case CARAVEL -> 4;
            case GALLEON -> 5;
        };
        draught = kind == ShipKind.SLOOP ? 1 : 2;
        deck = kind == ShipKind.GALLEON ? 2 : kind == ShipKind.CARAVEL ? 1 : 0;
        castle = switch (kind) {
            case SLOOP -> -1000;
            case CARAVEL -> -5;
            case GALLEON -> -7;
        };
        b = new Blueprint(half + 10, 0, Blueprint.facing(kind.ordinal() * 7919L, 0));
    }

    public static Drawn draw(Look look) {
        var plan = new ShipPlans(look);
        plan.hull();
        if (plan.castle > -100) plan.castle();
        plan.rig();
        plan.gear();
        plan.join();
        var blocks = new HashMap<BlockPos, BlockState>();
        for (int x = -16; x <= 16; x++) for (int z = -plan.half - 6; z <= plan.half + 9; z++) for (int y = plan.b.bottom; y <= plan.b.top; y++) {
            var state = plan.b.get(x, y, z);
            if (state != null && !state.isAir()) blocks.put(new BlockPos(x, y, z), state);
        }
        return new Drawn(Map.copyOf(blocks), plan.helm, List.copyOf(plan.guns), List.copyOf(plan.holds), List.copyOf(plan.crew), plan.half, plan.beam, plan.draught, plan.deck, plan.b.top);
    }

    /** A lectern stands for what only the mod has when nothing but the drawing is wanted. */
    private static BlockState part(net.neoforged.neoforge.registries.DeferredBlock<? extends Block> block) {
        return (block.isBound() ? block.get() : Blocks.LECTERN).defaultBlockState();
    }

    static Blueprint preview(ShipKind kind) {
        var plan = new ShipPlans(new Look(kind, 1, 3, DyeColor.WHITE, false));
        plan.hull();
        if (plan.castle > -100) plan.castle();
        plan.rig();
        plan.gear();
        plan.join();
        return plan.b;
    }

    // ---- the hull

    /** How far the hull goes to each side at a height, or -1 where there is none. */
    private int wide(int z, int y) {
        double t = z / (half + 0.5);
        if (Math.abs(t) > 1) return -1;
        double along = t < -0.15 ? 1 - 0.3 * Math.pow((-t - 0.15) / 0.85, 2) : 1 - Math.pow((t + 0.15) / 1.15, 2.6);
        double down = (deck + 1 - y) / (double) (deck + 1 + draught);
        // Narrower under the water, and its bow leans forwards as it goes up.
        double width = (beam + 0.5) * along * (1 - 0.5 * down * down) - (t > 0.3 ? down * (t - 0.3) * beam * 0.9 : 0);
        if (z > half - Math.round(down * 3) || z < -half + Math.round(down * 1.2)) return -1;
        return width < 0.15 ? -1 : (int) Math.floor(width);
    }

    private Block planks(int y) {
        if (look.pirate()) return y < 0 ? Blocks.DARK_OAK_PLANKS : y == deck ? Blocks.CRIMSON_PLANKS : Blocks.DARK_OAK_PLANKS;
        return switch (kind) {
            case SLOOP -> y < 0 ? Blocks.SPRUCE_PLANKS : y == deck ? Blocks.OAK_PLANKS : Blocks.SPRUCE_PLANKS;
            case CARAVEL -> y < 0 ? Blocks.DARK_OAK_PLANKS : y == deck ? Blocks.MANGROVE_PLANKS : Blocks.SPRUCE_PLANKS;
            case GALLEON -> y < 0 ? Blocks.DARK_OAK_PLANKS : y == deck ? Blocks.STRIPPED_DARK_OAK_WOOD : y == 0 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS;
        };
    }

    /** Those of the pirates burn cold. */
    private Block lamp() {
        return look.pirate() ? Blocks.SOUL_LANTERN : Blocks.LANTERN;
    }

    private Block floor() {
        return look.pirate() ? Blocks.SPRUCE_PLANKS : Blocks.OAK_PLANKS;
    }

    private Block stair() {
        return look.pirate() ? Blocks.SPRUCE_STAIRS : Blocks.OAK_STAIRS;
    }

    private void hull() {
        for (int z = -half; z <= half; z++) for (int y = -draught; y <= deck + 1; y++) {
            int w = wide(z, y);
            if (w < 0) continue;
            for (int x = -w; x <= w; x++) {
                boolean edge = Math.abs(x) == w || wide(z + 1, y) < Math.abs(x) || wide(z - 1, y) < Math.abs(x);
                if (y == deck + 1) {
                    if (edge) b.put(x, y, z, trim());
                } else b.put(x, y, z, y == deck && !edge ? floor() : planks(y));
            }
        }
        // The keel, and the cutwater under the bowsprit.
        for (int z = -half + 1; z <= half - 3; z++) b.put(0, -draught - 1, z, log(Direction.Axis.Z));
        int bow = half + 1;
        for (int k = 0; k < 3; k++) b.put(0, deck + 1 - k, bow - k, log(Direction.Axis.Y));
        // The rudder.
        for (int y = -draught; y <= 0; y++) b.put(0, y, -half - 1, Blocks.DARK_OAK_PLANKS);
    }

    private Block trim() {
        return look.pirate() ? Blocks.DARK_OAK_PLANKS : kind == ShipKind.SLOOP ? Blocks.STRIPPED_SPRUCE_WOOD : Blocks.DARK_OAK_PLANKS;
    }

    private static BlockState log(Direction.Axis axis) {
        return Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, axis);
    }

    // ---- the castle

    /** A cabin at the stern, with the helm over it, and on the largest another deck behind. */
    private void castle() {
        int low = deck + 1, high = deck + 3;
        for (int z = -half; z <= castle; z++) {
            int w = Math.max(wide(z, deck + 1), beam - 1);
            for (int x = -w; x <= w; x++) {
                boolean edge = Math.abs(x) == w || z == -half || z == castle;
                for (int y = low; y < high; y++) b.put(x, y, z, edge ? (y == low ? planks(1) : Blocks.STRIPPED_OAK_WOOD) : Blocks.AIR);
                b.put(x, high, z, Math.abs(x) == w || z == -half ? trim() : floor());
                if (Math.abs(x) == w || z == -half) b.put(x, high + 1, z, trim());
            }
        }
        int w = Math.max(wide(-half, deck + 1), beam - 1), side = Math.max(wide(castle, deck + 1), beam - 1);
        // The windows of the stern and of the sides.
        for (int x = -w + 1; x < w; x++) if (Math.floorMod(x, 2) == (kind == ShipKind.GALLEON ? 1 : 0)) for (int y = low; y < high; y++) b.put(x, y, -half, Blocks.YELLOW_STAINED_GLASS);
        for (int z = -half + 2; z < castle - 1; z += 2) for (int s : new int[]{-1, 1}) {
            int at = Math.max(wide(z, deck + 1), beam - 1);
            b.put(s * at, low + 1, z, Blocks.YELLOW_STAINED_GLASS);
        }
        // The way in, and the steps at both sides of it.
        b.put(0, low, castle, Blocks.AIR);
        b.put(0, low + 1, castle, Blocks.AIR);
        for (int s : new int[]{-1, 1}) for (int k = 0; k < 3; k++) for (int x = side - (kind == ShipKind.GALLEON ? 2 : 1); x < side; x++) {
            int at = Math.min(x, Math.max(1, wide(castle + 3 - k, deck + 1) - 1));
            b.put(s * at, low + k, castle + 3 - k, Blueprint.stairs(stair(), Direction.NORTH));
            for (int y = low; y < low + k; y++) b.put(s * at, y, castle + 3 - k, planks(1));
        }
        // Beside the steps the rail goes up with them, or one would walk over it.
        for (int k = 1; k <= 4; k++) for (int s : new int[]{-1, 1}) {
            int at = wide(castle + k, deck + 1);
            for (int y = low + 1; y <= low + (k > 2 ? 1 : k == 2 ? 2 : 3); y++) b.put(s * at, y, castle + k, trim());
        }
        // The rail before the helm, open where the steps arrive.
        for (int x = -side + 1; x < side; x++) if (Math.abs(x) < side - (kind == ShipKind.GALLEON ? 2 : 1)) b.put(x, high + 1, castle, Blocks.DARK_OAK_FENCE);
        // Inside.
        for (int x = -w + 1; x < w; x++) for (int z = -half + 1; z < castle; z++) if (Math.abs(x) <= 1) b.put(x, low, z, x == 0 ? Blocks.RED_CARPET : Blocks.AIR);
        b.put(-w + 1, low, -half + 1, Blocks.BOOKSHELF);
        b.put(w - 1, low, -half + 1, Blocks.CARTOGRAPHY_TABLE);
        b.put(-w + 1, low, -half + 2, Blocks.RED_WOOL);
        b.put(-w + 1, low, -half + 3, Blocks.WHITE_WOOL);
        b.put(0, high - 1, -half + 2, lamp().defaultBlockState().setValue(BlockStateProperties.HANGING, true));
        hold(w - 1, low, -half + 2, Direction.WEST);
        crew.add(new BlockPos(0, low, -half + 2));
        int back = -half;
        if (kind == ShipKind.GALLEON) {
            // The poop, higher still.
            int front = castle - 5, floor = high + 3;
            for (int z = -half; z <= front; z++) {
                int o = Math.max(wide(z, deck + 1), beam - 1);
                for (int x = -o; x <= o; x++) {
                    boolean edge = Math.abs(x) == o || z == -half || z == front;
                    for (int y = high + 1; y < floor; y++) b.put(x, y, z, edge ? (y == high + 1 ? planks(1) : Blocks.STRIPPED_OAK_WOOD) : Blocks.AIR);
                    b.put(x, floor, z, Math.abs(x) == o || z == -half ? trim() : floor());
                    if (Math.abs(x) == o || z == -half) b.put(x, floor + 1, z, trim());
                    else if (z == front && Math.abs(x) < o - 1) b.put(x, floor + 1, z, Blocks.DARK_OAK_FENCE);
                }
            }
            for (int x = -w + 1; x < w; x++) if (Math.floorMod(x, 2) == 1) for (int y = high + 1; y < floor; y++) b.put(x, y, -half, Blocks.YELLOW_STAINED_GLASS);
            b.put(0, high + 1, front, Blocks.AIR);
            b.put(0, high + 2, front, Blocks.AIR);
            int o = Math.max(wide(front, deck + 1), beam - 1) - 1;
            for (int s : new int[]{-1, 1}) for (int k = 0; k < 3; k++) {
                b.put(s * o, high + 1 + k, front + 3 - k, Blueprint.stairs(stair(), Direction.NORTH));
                for (int y = high + 1; y < high + 1 + k; y++) b.put(s * o, y, front + 3 - k, planks(1));
            }
            hold(-2, high + 1, -half + 1, Direction.SOUTH);
            b.put(2, high + 1, -half + 1, Blocks.BOOKSHELF);
            b.put(0, floor - 1, -half + 2, lamp().defaultBlockState().setValue(BlockStateProperties.HANGING, true));
            crew.add(new BlockPos(0, floor + 1, -half + 2));
            high = floor;
            // The forecastle: one step up.
            for (int z = half - 6; z <= half; z++) {
                int f = wide(z, deck + 1);
                if (f < 0) continue;
                for (int x = -f; x <= f; x++) {
                    boolean edge = Math.abs(x) == f || wide(z + 1, deck + 1) < Math.abs(x);
                    b.put(x, deck + 1, z, edge ? trim() : floor());
                    if (edge) b.put(x, deck + 2, z, trim());
                }
            }
            for (int x = -1; x <= 1; x++) b.put(x, deck + 1, half - 7, Blueprint.stairs(stair(), Direction.SOUTH));
        }
        // The lamps of the stern.
        for (int s : new int[]{-1, 1}) {
            b.put(s * w, high + 2, back, Blocks.DARK_OAK_FENCE);
            b.put(s * w, high + 3, back, lamp());
        }
        helm = new BlockPos(0, deck + 4, castle - 1);
        b.put(helm.getX(), helm.getY(), helm.getZ(), part(SeaThings.WHEEL).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    }

    private void hold(int x, int y, int z, Direction front) {
        b.put(x, y, z, Blocks.BARREL.defaultBlockState().setValue(BlockStateProperties.FACING, front));
        holds.add(new BlockPos(x, y, z));
    }

    // ---- masts and sails

    private Block cloth() {
        return look.pirate() ? Blocks.BLACK_WOOL : wool(look.cloth());
    }

    public static Block wool(DyeColor colour) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(colour.getSerializedName() + "_wool"));
    }

    private void rig() {
        switch (kind) {
            case SLOOP -> {
                mast(1, deck + 1, 12, new int[][]{{11, 3, 7}}, true);
                jib(1, 9);
            }
            case CARAVEL -> {
                mast(6, deck + 1, 14, new int[][]{{9, 4, 5}, {13, 3, 3}}, false);
                mast(-2, deck + 1, 17, new int[][]{{10, 5, 6}, {15, 4, 4}}, true);
                jib(6, 10);
            }
            case GALLEON -> {
                mast(9, deck + 1, 18, new int[][]{{9, 5, 5}, {14, 4, 4}, {17, 3, 2}}, false);
                mast(0, deck + 1, 23, new int[][]{{11, 6, 7}, {17, 5, 5}, {21, 3, 3}}, true);
                mast(-10, deck + 4, 14, new int[][]{{10, 4, 4}, {13, 3, 2}}, false);
                jib(9, 12);
            }
        }
        // The bowsprit.
        int out = kind == ShipKind.SLOOP ? 3 : kind == ShipKind.CARAVEL ? 5 : 6;
        for (int k = 0; k <= out; k++) b.put(0, deck + 1 + (k + 1) / 2, half + k, log(Direction.Axis.Z));
        b.put(0, deck + 1 + (out + 1) / 2, half + out + 1, Blocks.END_ROD.defaultBlockState().setValue(BlockStateProperties.FACING, Direction.SOUTH));
    }

    /** A mast from {@code foot} with its yards: how high over the foot, how long to each side and how far down the sail of each goes. */
    private void mast(int z, int foot, int high, int[][] yards, boolean main) {
        for (int y = foot; y <= foot + high; y++) b.put(0, y, z, log(Direction.Axis.Y));
        int number = 0;
        for (var yard : yards) {
            int y = foot + yard[0], wide = yard[1], drop = yard[2];
            for (int x = -wide - 1; x <= wide + 1; x++) b.put(x, y, z + 1, log(Direction.Axis.X));
            int shown = look.sails() == 0 ? 0 : Math.max(1, Math.round(drop * look.sails() / 3F));
            // Furled, it lies along the yard.
            if (shown == 0) for (int x = -wide; x <= wide; x++) if (x != 0) b.put(x, y - 1, z + 1, cloth());
            for (int k = 1; k <= shown; k++) {
                // The wind fills its middle.
                int belly = k > 1 && (k < drop || shown < drop) ? 2 : 1, w = wide + (k > drop / 2 ? 1 : 0) - (k == shown && shown == drop ? 1 : 0);
                for (int x = -w; x <= w; x++) {
                    int at = z + (Math.abs(x) >= w ? 1 : belly);
                    b.put(x, y - k, at, sail(x, k, drop, number, main));
                }
            }
            number++;
        }
        if (main) {
            // Where the lookout stands, and how they get there.
            int nest = foot + yards[yards.length - 1][0] - (kind == ShipKind.SLOOP ? 3 : 1);
            int y = kind == ShipKind.SLOOP ? foot + high : nest + 2;
            for (int x = -1; x <= 1; x++) for (int d = -1; d <= 1; d++) if (x != 0 || d != 0) {
                if (b.open(x, y - 1, z + d) && !(x == 0 && d == -1)) b.put(x, y - 1, z + d, Blocks.SPRUCE_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
            }
            for (int x = -2; x <= 2; x++) for (int d = -2; d <= 2; d++) if (Math.max(Math.abs(x), Math.abs(d)) == 2 && Math.abs(x) + Math.abs(d) < 4) b.put(x, y, z + d, Blocks.SPRUCE_FENCE);
            for (int h = foot; h < y; h++) b.put(0, h, z - 1, Blocks.LADDER.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
            crew.add(new BlockPos(1, y, z));
        }
        // The flag.
        b.put(0, foot + high + 1, z, log(Direction.Axis.Y));
        var flag = look.pirate() ? Blocks.BLACK_WOOL : wool(look.cloth() == DyeColor.WHITE ? DyeColor.RED : look.cloth());
        for (int k = 1; k <= (main ? 3 : 2); k++) b.put(0, foot + high + 1, z - k, flag);
        if (main) for (int k = 1; k <= 2; k++) b.put(0, foot + high + 2, z - k, flag);
        if (main) b.put(0, foot + high + 2, z, log(Direction.Axis.Y));
    }

    private BlockState sail(int x, int k, int drop, int number, boolean main) {
        if (look.pirate() && main && number == 0) {
            // A skull, as far as wool goes.
            int y = drop - k, a = Math.abs(x);
            boolean bone = y >= 2 && y <= 5 && a <= 2 && !(y == 5 && a == 2) && !(y == 4 && a == 1) && !(y == 2 && a == 2) || y == 1 && a == 1;
            if (bone) return Blocks.WHITE_WOOL.defaultBlockState();
        }
        if (!look.pirate() && look.cloth() == DyeColor.WHITE && main && number == 0 && Math.abs(x) <= 1 && k > 1 && k < drop && (Math.abs(x) == 0 || k == 3)) return Blocks.RED_WOOL.defaultBlockState();
        return cloth().defaultBlockState();
    }

    /** The sail between the first mast and the bowsprit. */
    private void jib(int z, int high) {
        if (look.sails() < 1) return;
        int from = z + 3, to = half + (kind == ShipKind.SLOOP ? 2 : 4), foot = deck + 3;
        double part = look.sails() / 3.0;
        for (int at = from; at <= to; at++) {
            double t = (at - from) / (double) (to - from);
            int up = (int) Math.round((high - 2) * (1 - t) * part);
            for (int y = foot + (int) (t * 2); y <= foot + up; y++) if (b.open(0, y, at)) b.put(0, y, at, cloth());
        }
    }

    // ---- what lies on deck

    private void gear() {
        int[] slots = switch (kind) {
            case SLOOP -> new int[]{-1, 3, -4};
            case CARAVEL -> new int[]{0, 4, 2, 7, 5};
            case GALLEON -> new int[]{-1, 3, 6, 1, 5, 8, -3, 4};
        };
        int count = Math.min(kind.guns(look.guns()), slots.length);
        for (int k = 0; k < count; k++) for (boolean left : new boolean[]{true, false}) {
            int z = slots[k], w = wide(z, deck + 1), s = left ? 1 : -1;
            if (w < 2) continue;
            b.put(s * w, deck + 1, z, Blocks.AIR);
            b.put(s * (w - 1), deck + 1, z, part(SeaThings.CANNON).setValue(BlockStateProperties.HORIZONTAL_FACING, left ? Direction.EAST : Direction.WEST));
            guns.add(new Gun(new BlockPos(s * (w - 1), deck + 1, z), left));
        }
        if (kind == ShipKind.SLOOP) {
            helm = new BlockPos(0, deck + 1, -half + 2);
            b.put(0, helm.getY(), helm.getZ(), part(SeaThings.WHEEL).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
            hold(0, deck + 1, 4, Direction.UP);
            b.put(0, deck + 2, -half, Blocks.SPRUCE_FENCE);
            b.put(0, deck + 3, -half, lamp());
        } else {
            // The grating over the hold.
            int at = kind == ShipKind.CARAVEL ? 2 : 4;
            var grate = Blocks.DARK_OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.HALF, Half.BOTTOM);
            for (int x = -1; x <= 1; x++) for (int z = at - 1; z <= at + 1; z++) b.put(x, deck + 1, z, grate);
            if (kind == ShipKind.GALLEON) for (int x = -1; x <= 1; x++) for (int z = -5; z <= -4; z++) b.put(x, deck + 1, z, grate);
            hold(kind == ShipKind.CARAVEL ? 1 : 2, deck + 1, kind == ShipKind.CARAVEL ? 5 : 8, Direction.UP);
        }
        // A lamp at the bow and the anchor.
        int bow = half - 1, up = kind == ShipKind.GALLEON ? deck + 3 : deck + 2;
        b.put(0, up, bow, Blocks.DARK_OAK_FENCE);
        b.put(0, up + 1, bow, lamp());
        int side = half - (kind == ShipKind.SLOOP ? 3 : 4), w = wide(side, deck);
        if (w > 0) {
            b.put(w + 1, deck, side, Blocks.CHAIN);
            b.put(w + 1, deck - 1, side, kind == ShipKind.SLOOP ? Blocks.IRON_BARS : Blocks.ANVIL);
        }
        for (int z : new int[]{half - 4, 1, -2, castle > -100 ? castle + 4 : -3}) for (int s : new int[]{-1, 1}) if (crew.size() < 14) {
            int x = s * Math.max(1, wide(z, deck + 1) - 2);
            if (b.open(x, deck + 1, z) && b.open(x, deck + 2, z)) crew.add(new BlockPos(x, deck + 1, z));
        }
    }

    /** Fences and bars hold on to what is beside them, as they would in the world. */
    private void join() {
        for (int x = -16; x <= 16; x++) for (int z = -half - 6; z <= half + 9; z++) for (int y = b.bottom; y <= b.top; y++) {
            var state = b.get(x, y, z);
            if (state == null || !(state.getBlock() instanceof FenceBlock || state.getBlock() instanceof IronBarsBlock)) continue;
            for (var way : Direction.Plane.HORIZONTAL) {
                var other = b.get(x + way.getStepX(), y, z + way.getStepZ());
                boolean holds = other != null && (other.getBlock() == state.getBlock() || other.canOcclude());
                state = state.setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(way), holds);
            }
            b.put(x, y, z, state);
        }
    }
}
