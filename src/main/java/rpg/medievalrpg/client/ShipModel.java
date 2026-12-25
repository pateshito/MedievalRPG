package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.Minecraft;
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
import org.joml.Vector3f;
import rpg.medievalrpg.stronghold.ShipPlans;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * A ship ready to be drawn: every face that can be seen of its blocks, with its shadows and the light of its lamps, worked
 * out once for each look. It is only moved to where the ship is, and its cloth flutters.
 */
final class ShipModel {
    private static final Map<ShipPlans.Look, ShipModel> MADE = new HashMap<>();
    /** Numbers of each corner: where it is, its place in the texture, where it looks and how much the wind moves it. */
    private static final int EACH = 9;
    private final float[] places;
    private final int[] colours, lights;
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
        var into = new Corners();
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
                into.at = at;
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
        lights = Arrays.copyOf(into.lights, corners);
    }

    /** {@code light} is that of the place where the ship is. */
    void draw(PoseStack.Pose pose, VertexConsumer buffer, int light, float time, float strength, Part part) {
        int sky = light >> 20 & 15, block = light >> 4 & 15;
        Matrix4f matrix = pose.pose();
        var way = new Vector3f();
        for (int k = 0, p = 0; k < corners; k++, p += EACH) {
            float x = places[p], y = places[p + 1], z = places[p + 2], wind = places[p + 8];
            if (part != Part.ALL && wind > 0 != (part == Part.CLOTH)) continue;
            if (wind > 0) {
                float wave = Mth.sin(time * 0.11F + y * 0.55F + x * 0.4F) * 0.10F + Mth.sin(time * 0.23F + x * 0.9F - y * 0.3F) * 0.05F;
                if (wind > 1) x += Mth.sin(time * 0.35F + z * 1.1F) * 0.13F * (wind - 1);
                else z += wave * strength;
            }
            way.set(places[p + 5], places[p + 6], places[p + 7]);
            pose.transformNormal(way.x, way.y, way.z, way);
            int own = lights[k], lit = Math.max(own >> 4 & 15, block) << 4 | (own >> 20 & 15) * sky / 15 << 20;
            float tx = matrix.m00() * x + matrix.m10() * y + matrix.m20() * z + matrix.m30(), ty = matrix.m01() * x + matrix.m11() * y + matrix.m21() * z + matrix.m31(),
                    tz = matrix.m02() * x + matrix.m12() * y + matrix.m22() * z + matrix.m32();
            buffer.addVertex(tx, ty, tz, part == Part.CLOTH ? colours[k] & 0xFFFFFF | 0x48000000 : colours[k], places[p + 3], places[p + 4], OverlayTexture.NO_OVERLAY, lit, way.x, way.y, way.z);
        }
    }

    private static final class Corners implements VertexConsumer {
        float[] places = new float[EACH * 8192];
        int[] colours = new int[8192], lights = new int[8192];
        int count;
        float wind;
        BlockPos at = BlockPos.ZERO;

        @Override
        public void addVertex(float x, float y, float z, int colour, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (count == colours.length) {
                places = Arrays.copyOf(places, places.length * 2);
                colours = Arrays.copyOf(colours, count * 2);
                lights = Arrays.copyOf(lights, count * 2);
            }
            float[] all = {x, y, z, u, v, nx, ny, nz, wind};
            System.arraycopy(all, 0, places, count * EACH, EACH);
            colours[count] = colour;
            lights[count++] = light;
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

    /** The ship as a world of its own, in which its blocks shade and light each other. */
    private static final class Air implements BlockAndTintGetter {
        private final Map<BlockPos, BlockState> blocks;
        private final List<BlockPos> lamps = new ArrayList<>();
        private final int top;

        Air(ShipPlans.Drawn plan) {
            blocks = plan.blocks();
            top = plan.top();
            blocks.forEach((at, state) -> {
                if (state.is(Blocks.LANTERN)) lamps.add(at);
            });
        }

        @Override
        public float getShade(Direction side, boolean shade) {
            // The game shades what moves by itself.
            return 1;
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
            if (layer == LightLayer.BLOCK) {
                int most = 0;
                for (var lamp : lamps) most = Math.max(most, 14 - lamp.distManhattan(pos));
                return most;
            }
            for (int y = pos.getY() + 1; y <= top; y++) {
                var over = blocks.get(new BlockPos(pos.getX(), y, pos.getZ()));
                if (over != null && over.canOcclude() && !over.is(BlockTags.WOOL) && !over.is(BlockTags.LOGS)) return 10;
            }
            return 15;
        }

        @Override
        public int getRawBrightness(BlockPos pos, int darker) {
            return Math.max(getBrightness(LightLayer.BLOCK, pos), getBrightness(LightLayer.SKY, pos) - darker);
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
