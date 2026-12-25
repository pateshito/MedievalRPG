package rpg.medievalrpg.sea;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.stronghold.ShipPlans;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What a ship is made of, in its own measures: the middle of its keel line is the origin, the bow looks towards positive z
 * and each block has its centre on a whole number. Everything solid of it is worked out here, so that it can be walked on
 * whichever way it heads.
 */
public final class ShipShape {
    private static final Map<ShipPlans.Look, ShipShape> KNOWN = new ConcurrentHashMap<>();
    public final ShipPlans.Drawn plan;
    private final Long2ObjectOpenHashMap<VoxelShape> solid = new Long2ObjectOpenHashMap<>();
    /** The outside of its hull below the deck: what runs aground. */
    final List<BlockPos> skin = new ArrayList<>();
    private final int[] wide;
    @Nullable private Footing footing;

    private ShipShape(ShipPlans.Drawn plan) {
        this.plan = plan;
        wide = new int[plan.length() * 2 + 1];
        plan.blocks().forEach((at, state) -> {
            // One goes through the sails.
            if (state.is(BlockTags.WOOL)) return;
            var shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (!shape.isEmpty()) solid.put(at.asLong(), shape.move(at.getX() - 0.5, at.getY(), at.getZ() - 0.5));
            if (at.getY() == plan.deck() && Math.abs(at.getZ()) <= plan.length()) wide[at.getZ() + plan.length()] = Math.max(wide[at.getZ() + plan.length()], Math.abs(at.getX()));
        });
        for (var at : plan.blocks().keySet()) {
            if (at.getY() > plan.deck() || at.getY() < -plan.draught() || Math.abs(at.getZ()) > plan.length() + 1) continue;
            for (var way : Direction.Plane.HORIZONTAL) if (!plan.blocks().containsKey(at.relative(way))) {
                skin.add(at);
                break;
            }
        }
    }

    public static ShipShape of(ShipPlans.Look look) {
        return KNOWN.computeIfAbsent(look, key -> new ShipShape(ShipPlans.draw(key)));
    }

    /** Where one walks on it. Only the server asks. */
    Footing footing() {
        if (footing == null) footing = new Footing(this);
        return footing;
    }

    @Nullable
    public BlockState at(BlockPos at) {
        return plan.blocks().get(at);
    }

    /** Whether somebody at {@code local} is over or inside the hull. */
    boolean over(Vec3 local, double margin) {
        int z = Mth.floor(local.z + 0.5);
        if (Math.abs(z) > plan.length()) return false;
        return Math.abs(local.x) <= wide[z + plan.length()] + 0.5 + margin && local.y > plan.deck() - 0.1 && local.y < plan.top() + 3;
    }

    /** Whether {@code local} is under the deck, where nobody can be. */
    boolean inside(Vec3 local) {
        int z = Mth.floor(local.z + 0.5);
        return Math.abs(z) <= plan.length() && Math.abs(local.x) < wide[z + plan.length()] + 0.5 && local.y > -plan.draught() - 1 && local.y <= plan.deck() - 0.1;
    }

    double side(double z) {
        return wide[Mth.clamp(Mth.floor(z + 0.5) + plan.length(), 0, wide.length - 1)] + 0.5;
    }

    private List<VoxelShape> near(AABB box) {
        var found = new ArrayList<VoxelShape>();
        for (int x = Mth.floor(box.minX + 0.5 - 1.0E-7); x <= Mth.floor(box.maxX + 0.5 + 1.0E-7); x++) for (int z = Mth.floor(box.minZ + 0.5 - 1.0E-7); z <= Mth.floor(box.maxZ + 0.5 + 1.0E-7); z++) {
            // A fence is taller than its block.
            for (int y = Mth.floor(box.minY - 1.0E-7) - 1; y <= Mth.floor(box.maxY + 1.0E-7); y++) {
                var shape = solid.get(BlockPos.asLong(x, y, z));
                if (shape != null) found.add(shape);
            }
        }
        return found;
    }

    /** Whether {@code box} touches something solid. */
    boolean touches(AABB box) {
        var held = Shapes.create(box);
        for (var shape : near(box)) if (Shapes.joinIsNotEmpty(shape, held, net.minecraft.world.phys.shapes.BooleanOp.AND)) return true;
        return false;
    }

    /** How far of {@code way} a body in {@code box} gets, going up steps of {@code step}. */
    Vec3 collide(AABB box, Vec3 way, float step, boolean stands) {
        var shapes = near(box.expandTowards(way).expandTowards(0, step, 0));
        if (shapes.isEmpty()) return way;
        var went = slide(box, way, shapes);
        boolean stopped = went.x != way.x || went.z != way.z, lands = went.y != way.y && way.y < 0;
        if (step <= 0 || !stopped || !lands && !stands) return went;
        var from = lands ? box.move(0, went.y, 0) : box;
        // Up as far as it can, onwards, and down again to whatever it now stands on.
        double up = Shapes.collide(Direction.Axis.Y, from, shapes, step);
        var on = slide(from.move(0, up, 0), new Vec3(way.x, 0, way.z), shapes);
        if (on.horizontalDistanceSqr() <= went.horizontalDistanceSqr() + 1.0E-7) return went;
        double down = Shapes.collide(Direction.Axis.Y, from.move(on.x, up, on.z), shapes, -up);
        return new Vec3(on.x, up + down + (lands ? went.y : 0), on.z);
    }

    private static Vec3 slide(AABB box, Vec3 way, List<VoxelShape> shapes) {
        double x = way.x, y = way.y, z = way.z;
        if (y != 0) {
            y = Shapes.collide(Direction.Axis.Y, box, shapes, y);
            box = box.move(0, y, 0);
        }
        boolean first = Math.abs(x) < Math.abs(z);
        if (first && z != 0) {
            z = Shapes.collide(Direction.Axis.Z, box, shapes, z);
            box = box.move(0, 0, z);
        }
        if (x != 0) {
            x = Shapes.collide(Direction.Axis.X, box, shapes, x);
            box = box.move(x, 0, 0);
        }
        if (!first && z != 0) z = Shapes.collide(Direction.Axis.Z, box, shapes, z);
        return new Vec3(x, y, z);
    }

    /** The first block of the ship on the way from one place to another, in its own measures. */
    @Nullable
    public BlockHitResult hit(Vec3 from, Vec3 to, boolean sails) {
        var step = to.subtract(from);
        double far = step.length();
        BlockHitResult best = null;
        double least = Double.MAX_VALUE;
        var seen = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        for (double t = 0; t <= far; t += 0.25) {
            var at = from.add(step.scale(far == 0 ? 0 : t / far));
            for (int dx = -1; dx <= 1; dx++) for (int dy = -1; dy <= 1; dy++) for (int dz = -1; dz <= 1; dz++) {
                var pos = BlockPos.containing(at.x + 0.5 + dx * 0.3, at.y + dy * 0.3, at.z + 0.5 + dz * 0.3);
                if (!seen.add(pos.asLong())) continue;
                var state = plan.blocks().get(pos);
                if (state == null || !sails && state.is(BlockTags.WOOL)) continue;
                var shape = state.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
                if (shape.isEmpty()) continue;
                var hit = shape.move(-0.5, 0, -0.5).clip(from, to, pos);
                if (hit != null && hit.getLocation().distanceToSqr(from) < least) {
                    least = hit.getLocation().distanceToSqr(from);
                    best = hit;
                }
            }
            if (best != null && t > Math.sqrt(least) + 1) break;
        }
        return best;
    }

    /** Whether somebody at {@code local} can hold on to a ladder. */
    boolean climbs(Vec3 local) {
        var state = plan.blocks().get(BlockPos.containing(local.x + 0.5, local.y, local.z + 0.5));
        return state != null && state.is(BlockTags.CLIMBABLE);
    }

    static AABB box(Entity entity, Vec3 local) {
        double half = entity.getBbWidth() / 2;
        return new AABB(local.x - half, local.y, local.z - half, local.x + half, local.y + entity.getBbHeight(), local.z + half);
    }
}
