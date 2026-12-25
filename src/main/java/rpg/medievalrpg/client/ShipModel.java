package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockAndTintGetter;
import net.minecraft.world.level.ColorResolver;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.lighting.LevelLightEngine;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.neoforged.neoforge.client.model.data.ModelData;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import rpg.medievalrpg.stronghold.ShipPlans;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;

/**
 * A ship ready to be drawn: every face that can be seen of its blocks, worked out once for each look. It is only moved to
 * where the ship is, and its cloth flutters. All of it has the same light, that of the open sky with some of its lamps:
 * it darkens with the night, and nothing around it can stain it. Its shadows are its own, painted on it once.
 */
final class ShipModel {
    private static final Map<ShipPlans.Look, ShipModel> MADE = new HashMap<>();
    /** Numbers of each corner: where it is, its place in the texture and how much the wind moves it. */
    private static final int EACH = 6;
    /** By day the sky outshines the lamps; by night they keep it from going black. */
    private static final int LIGHT = LightTexture.pack(8, 15);
    private final float[] places;
    private final int[] colours;
    /** What is drawn at a time: whoever steers sees through the sails. */
    enum Part {ALL, WOOD, CLOTH}

    final int corners;
    final ShipPlans.Drawn plan;

    static ShipModel of(ShipPlans.Look look) {
        return MADE.computeIfAbsent(look, ShipModel::new);
    }

    /** The textures have changed. */
    static void forget() {
        MADE.clear();
    }

    private ShipModel(ShipPlans.Look look) {
        plan = ShipPlans.draw(look);
        var air = new Air(plan);
        var into = new Corners(air);
        var blocks = Minecraft.getInstance().getBlockRenderer();
        var random = RandomSource.create();
        ModelBlockRenderer.enableCaching();
        try {
            plan.blocks().forEach((at, state) -> {
                if (state.getRenderShape() != RenderShape.MODEL) return;
                var pose = new PoseStack();
                pose.translate(at.getX() - 0.5, at.getY(), at.getZ() - 0.5);
                var model = blocks.getBlockModel(state);
                // The flags wave more than the sails, and more the farther from their mast.
                into.wind = !state.is(BlockTags.WOOL) || at.getY() <= plan.deck() + 1 ? 0 : 1;
                random.setSeed(state.getSeed(at));
                for (var type : model.getRenderTypes(state, random, ModelData.EMPTY)) {
                    random.setSeed(state.getSeed(at));
                    blocks.getModelRenderer().tesselateBlock(air, model, state, at, pose, into, true, random, state.getSeed(at), OverlayTexture.NO_OVERLAY, ModelData.EMPTY, type);
                }
            });
        } finally {
            ModelBlockRenderer.clearCache();
        }
        corners = into.count;
        places = Arrays.copyOf(into.places, corners * EACH);
        colours = Arrays.copyOf(into.colours, corners);
    }

    void draw(PoseStack.Pose pose, VertexConsumer buffer, float time, float strength, Part part) {
        Matrix4f matrix = pose.pose();
        for (int k = 0, p = 0; k < corners; k++, p += EACH) {
            float x = places[p], y = places[p + 1], z = places[p + 2], wind = places[p + 5];
            if (part != Part.ALL && wind > 0 != (part == Part.CLOTH)) continue;
            if (wind > 0) {
                float wave = Mth.sin(time * 0.11F + y * 0.55F + x * 0.4F) * 0.10F + Mth.sin(time * 0.23F + x * 0.9F - y * 0.3F) * 0.05F;
                if (wind > 1) x += Mth.sin(time * 0.35F + z * 1.1F) * 0.13F * (wind - 1);
                else z += wave * strength;
            }
            float tx = matrix.m00() * x + matrix.m10() * y + matrix.m20() * z + matrix.m30(), ty = matrix.m01() * x + matrix.m11() * y + matrix.m21() * z + matrix.m31(),
                    tz = matrix.m02() * x + matrix.m12() * y + matrix.m22() * z + matrix.m32();
            // As if all of it looked up: the game darkens what looks elsewhere.
            buffer.addVertex(tx, ty, tz, part == Part.CLOTH ? colours[k] & 0xFFFFFF | 0x48000000 : colours[k], places[p + 3], places[p + 4], OverlayTexture.NO_OVERLAY, LIGHT, 0, 1, 0);
        }
    }

    private static final class Corners implements VertexConsumer {
        final Air air;
        float[] places = new float[EACH * 8192];
        int[] colours = new int[8192];
        int count;
        float wind;

        Corners(Air air) {
            this.air = air;
        }

        @Override
        public void addVertex(float x, float y, float z, int colour, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (count == colours.length) {
                places = Arrays.copyOf(places, places.length * 2);
                colours = Arrays.copyOf(colours, count * 2);
            }
            float[] all = {x, y, z, u, v, wind};
            System.arraycopy(all, 0, places, count * EACH, EACH);
            float shade = air.shade(x, y, z, nx, ny, nz);
            colours[count++] = colour & 0xFF000000 | Math.round((colour >> 16 & 255) * shade) << 16 | Math.round((colour >> 8 & 255) * shade) << 8 | Math.round((colour & 255) * shade);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return this;
        }
    }

    /** The ship as a world of its own, in which its blocks shade each other and hide their faces. */
    private static final class Air implements BlockAndTintGetter {
        /** The ways up to the sky that are looked at. */
        private static final int[][] WAYS = {{0, 0}, {0, 0}, {1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        private final Map<BlockPos, BlockState> blocks;
        private final Map<BlockPos, Float> open = new HashMap<>();

        Air(ShipPlans.Drawn plan) {
            blocks = plan.blocks();
        }

        /** How light a corner of a face is, by how much of the sky is seen from the places it touches. */
        float shade(float x, float y, float z, float nx, float ny, float nz) {
            float sum = 0;
            int seen = 0;
            for (int a = -1; a <= 1; a += 2) for (int b = -1; b <= 1; b += 2) {
                double dx = nx * 0.5, dy = ny * 0.5, dz = nz * 0.5;
                if (Math.abs(ny) > 0.7F) {
                    dx += a * 0.45;
                    dz += b * 0.45;
                } else if (Math.abs(nx) > 0.7F) {
                    dy += a * 0.45;
                    dz += b * 0.45;
                } else {
                    dx += a * 0.45;
                    dy += b * 0.45;
                }
                var place = BlockPos.containing(x + dx + 0.5, y + dy, z + dz + 0.5);
                if (covers(place) > 0.5F) continue;
                sum += open.computeIfAbsent(place, this::sky);
                seen++;
            }
            return 0.5F + 0.5F * (seen == 0 ? 0.6F : sum / seen);
        }

        private float covers(BlockPos at) {
            var state = blocks.get(at);
            if (state == null) return 0;
            // The sun shines a little through the sails.
            if (state.is(BlockTags.WOOL)) return 0.3F;
            return state.canOcclude() && !state.is(BlockTags.FENCES) && !state.is(BlockTags.LOGS) ? 1 : 0;
        }

        private float sky(BlockPos from) {
            float all = 0;
            for (var way : WAYS) {
                float left = 1;
                for (int k = 1; k <= 14 && left > 0; k++) left -= Math.min(left, covers(from.offset(way[0] * k, k, way[1] * k)));
                all += left;
            }
            return all / WAYS.length;
        }

        @Override
        public float getShade(Direction side, boolean shade) {
            return switch (side) {
                case UP -> 1;
                case NORTH, SOUTH -> 0.82F;
                case EAST, WEST -> 0.68F;
                case DOWN -> 0.55F;
            };
        }

        @Override
        public LevelLightEngine getLightEngine() {
            return Minecraft.getInstance().level.getLightEngine();
        }

        @Override
        public int getBlockTint(BlockPos pos, ColorResolver resolver) {
            return -1;
        }

        @Override
        public int getBrightness(LightLayer layer, BlockPos pos) {
            return 15;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darker) {
            return 15;
        }

        @Nullable
        @Override
        public BlockEntity getBlockEntity(BlockPos pos) {
            return null;
        }

        @Override
        public BlockState getBlockState(BlockPos pos) {
            return blocks.getOrDefault(pos, Blocks.AIR.defaultBlockState());
        }

        @Override
        public FluidState getFluidState(BlockPos pos) {
            return Fluids.EMPTY.defaultFluidState();
        }

        @Override
        public int getHeight() {
            return 64;
        }

        @Override
        public int getMinBuildHeight() {
            return -16;
        }
    }
}
