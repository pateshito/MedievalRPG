package rpg.medievalrpg.client;

import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.model.data.ModelData;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.networking.DragonPackets;

import java.util.ArrayList;
import java.util.List;

/** What breaks out of the ground when a wild dragon strikes it: jagged shards of its element, that sink again. There is nothing there: they are only seen. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DragonSpikes {
    private static final int GROWS = 3, STAYS = 24, SINKS = 14, MOST = 400;
    private static final List<Spike> ALL = new ArrayList<>();

    private DragonSpikes() {}

    /** One shard: where it stands, how it leans, how large it is and of what. {@code age} starts below zero if it is still to come. */
    private static final class Spike {
        final double x, y, z;
        final float yaw, lean, wide, high;
        final BlockState below, above;
        final boolean shines;
        int age;

        Spike(double x, double y, double z, float yaw, float lean, float wide, float high, BlockState below, BlockState above, boolean shines, int age) {
            this.x = x;
            this.y = y;
            this.z = z;
            this.yaw = yaw;
            this.lean = lean;
            this.wide = wide;
            this.high = high;
            this.below = below;
            this.above = above;
            this.shines = shines;
            this.age = age;
        }
    }

    static void add(DragonPackets.Spikes packet) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        var random = RandomSource.create(packet.seed());
        var kind = DragonKind.values()[Math.floorMod(packet.kind(), DragonKind.values().length)];
        var at = packet.at();
        if (packet.wave()) {
            // It runs outwards in broken lines.
            int lines = 9;
            for (int k = 0; k < lines; k++) {
                double angle = Mth.TWO_PI * (k + random.nextFloat() * 0.5) / lines;
                for (double far = 3.6; far < packet.radius(); far += 1.25) {
                    angle += random.nextGaussian() * 0.09;
                    float size = (float) (0.75 + 0.5 * far / packet.radius()) * (0.8F + random.nextFloat() * 0.5F);
                    grow(level, random, kind, at.x + Math.cos(angle) * far, at.y, at.z + Math.sin(angle) * far, angle, size, -(int) (far * 0.75));
                }
            }
        } else {
            int many = Math.min(14, 3 + (int) (packet.radius() * 2.2F));
            for (int k = 0; k < many; k++) {
                double angle = Mth.TWO_PI * (k + random.nextFloat() * 0.6) / many, far = packet.radius() * (0.25 + 0.6 * random.nextDouble());
                grow(level, random, kind, at.x + Math.cos(angle) * far, at.y, at.z + Math.sin(angle) * far, angle, 0.65F + random.nextFloat() * 0.6F, -random.nextInt(3));
            }
        }
    }

    private static void grow(Level level, RandomSource random, DragonKind kind, double x, double y, double z, double angle, float size, int age) {
        if (ALL.size() >= MOST) return;
        // On the ground that there is, a little above or below.
        var pos = new BlockPos.MutableBlockPos(Mth.floor(x), Mth.floor(y) + 3, Mth.floor(z));
        int tries = 0;
        while (tries++ < 8 && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) pos.move(0, -1, 0);
        if (tries > 8 || tries <= 1) return;
        boolean second = random.nextInt(3) == 0;
        var below = (switch (kind) {
            case FIRE -> second ? Blocks.MAGMA_BLOCK : Blocks.BLACKSTONE;
            case ICE -> second ? Blocks.BLUE_ICE : Blocks.PACKED_ICE;
            case VENOM -> second ? Blocks.MOSSY_COBBLESTONE : Blocks.BONE_BLOCK;
            case STORM -> second ? Blocks.CRYING_OBSIDIAN : Blocks.AMETHYST_BLOCK;
        }).defaultBlockState();
        var above = (switch (kind) {
            case FIRE -> Blocks.MAGMA_BLOCK;
            case ICE -> Blocks.BLUE_ICE;
            case VENOM -> Blocks.BONE_BLOCK;
            case STORM -> Blocks.AMETHYST_BLOCK;
        }).defaultBlockState();
        ALL.add(new Spike(x, pos.getY() + 1, z, (float) -angle, 0.25F + random.nextFloat() * 0.45F, 0.5F * size, 2.1F * size * (0.8F + random.nextFloat() * 0.5F), below, above, kind == DragonKind.FIRE || kind == DragonKind.STORM, age));
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null) ALL.clear();
        if (game.level == null || game.isPaused()) return;
        for (var one : ALL) if (one.age++ == 0) {
            var ground = game.level.getBlockState(BlockPos.containing(one.x, one.y - 0.5, one.z));
            for (int k = 0; k < 5; k++) {
                var state = k < 2 || ground.isAir() ? one.below : ground;
                game.level.addParticle(new BlockParticleOption(ParticleTypes.BLOCK, state), one.x, one.y + 0.2, one.z, game.level.random.nextGaussian() * 0.15, 0.25, game.level.random.nextGaussian() * 0.15);
            }
        }
        ALL.removeIf(one -> one.age > GROWS + STAYS + SINKS);
    }

    @SubscribeEvent
    static void draw(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || ALL.isEmpty()) return;
        var game = Minecraft.getInstance();
        if (game.level == null) return;
        var pose = event.getPoseStack();
        var eye = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        var blocks = game.getBlockRenderer();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        for (var one : ALL) {
            float age = one.age + partial;
            if (age <= 0) continue;
            // Out at once, a little too far, and down slowly.
            float out = age < GROWS ? age / GROWS * 1.12F : age < GROWS + 3 ? 1.12F - 0.04F * (age - GROWS) : age < GROWS + STAYS ? 1 : 1 - (age - GROWS - STAYS) / SINKS;
            if (out <= 0) continue;
            int light = one.shines ? LightTexture.FULL_BRIGHT : LevelRenderer.getLightColor(game.level, BlockPos.containing(one.x, one.y + 0.5, one.z));
            pose.pushPose();
            pose.translate(one.x - eye.x, one.y - eye.y - (1 - out) * one.high * 1.1, one.z - eye.z);
            pose.mulPose(Axis.YP.rotation(one.yaw));
            pose.mulPose(Axis.ZP.rotation(-one.lean));
            // Three pieces, each thinner and turned a little more: a broken point.
            float from = -0.4F;
            for (int k = 0; k < 3; k++) {
                float wide = one.wide * (k == 0 ? 1 : k == 1 ? 0.66F : 0.32F) * 1.5F, high = one.high * (k == 0 ? 0.45F : 0.34F) + (k == 0 ? 0.4F : 0);
                pose.pushPose();
                pose.translate(0, from, 0);
                pose.mulPose(Axis.YP.rotationDegrees(k * 31));
                pose.scale(wide, high, wide);
                pose.translate(-0.5F, 0, -0.5F);
                blocks.renderSingleBlock(k == 0 ? one.below : one.above, pose, buffers, light, OverlayTexture.NO_OVERLAY, ModelData.EMPTY, null);
                pose.popPose();
                from += high - 0.02F;
            }
            pose.popPose();
        }
        buffers.endBatch();
    }
}
