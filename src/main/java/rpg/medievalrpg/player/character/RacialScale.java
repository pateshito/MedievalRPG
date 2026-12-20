package rpg.medievalrpg.player.character;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.levelgen.Heightmap;

public final class RacialScale {
    private static final ResourceLocation ID = ResourceLocation.parse("medievalrpg:racial_scale");

    private RacialScale() {}

    public static boolean canApply(ServerPlayer player, double factor) {
        var instance = player.getAttribute(Attributes.SCALE);
        if (instance == null) {
            return false;
        }
        double ratio = factor / appliedFactor(instance);
        if (ratio <= 1) {
            return true;
        }
        if (player.isPassenger() || player.isSleeping()) {
            return false;
        }
        var dimensions = player.getDimensions(Pose.STANDING).scale((float) ratio);
        return player.level().noCollision(player, dimensions.makeBoundingBox(player.position()).deflate(1.0E-7));
    }

    public static boolean apply(ServerPlayer player, double factor) {
        var instance = player.getAttribute(Attributes.SCALE);
        if (instance == null || !canApply(player, factor)) {
            return false;
        }
        var current = instance.getModifier(ID);
        double amount = factor - 1;
        if (current == null ? amount == 0 : current.amount() == amount) {
            return true;
        }
        instance.removeModifier(ID);
        if (amount != 0) {
            instance.addTransientModifier(new AttributeModifier(ID, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        }
        player.refreshDimensions();
        return true;
    }

    public static boolean applyAtSpawn(ServerPlayer player, double factor) {
        if (apply(player, factor)) {
            return true;
        }
        var origin = player.position();
        for (var position : BlockPos.withinManhattan(player.blockPosition(), 4, 4, 4)) {
            var below = position.below();
            if (player.level().getBlockState(below).isFaceSturdy(player.level(), below, Direction.UP)
                    && player.level().getFluidState(position).isEmpty()) {
                player.setPos(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
                if (apply(player, factor)) {
                    return true;
                }
            }
        }
        // A low ceiling around the spawn (a big race under a roof or in a cave): look on the open surface nearby.
        var level = player.level();
        int x0 = player.getBlockX(), z0 = player.getBlockZ();
        for (int radius = 1; radius <= 32; radius++) {
            for (int dx = -radius; dx <= radius; dx++) {
                for (int dz = -radius; dz <= radius; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != radius) continue;
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x0 + dx, z0 + dz);
                    var position = new BlockPos(x0 + dx, y, z0 + dz);
                    var below = position.below();
                    if (level.getBlockState(below).isFaceSturdy(level, below, Direction.UP)
                            && level.getFluidState(below).isEmpty() && level.getFluidState(position).isEmpty()) {
                        player.setPos(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
                        if (apply(player, factor)) {
                            return true;
                        }
                    }
                }
            }
        }
        player.setPos(origin.x, origin.y, origin.z);
        return false;
    }

    private static double appliedFactor(AttributeInstance instance) {
        var modifier = instance.getModifier(ID);
        return modifier == null ? 1 : 1 + modifier.amount();
    }
}
