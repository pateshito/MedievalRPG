package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Camera;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix4f;

/**
 * The sky of the Margin: the last light of a day behind the five chairs, night above, and stars of gold. Five of them are larger,
 * over the chairs, and the one in the middle shines the most.
 */
final class MarginSky extends DimensionSpecialEffects {
    /** Colours from straight down to straight up: degrees over the horizon and what there is there. */
    private static final int[][] SHADES = {{-90, 0xD9A679}, {-35, 0xEBC08E}, {-8, 0xF8DDB0}, {4, 0xFBE3B5}, {11, 0xF5C095}, {20, 0xD9929A}, {31, 0x8F72AD}, {48, 0x4A4C92}, {90, 0x272F63}};
    private static final int AROUND = 24;
    private static final float FAR = 100;
    private static final float[][] STARS = stars();
    /** Where each of the five stands: degrees to the side of the south and over the horizon. */
    private static final float[][] FIVE = {{-26, 25}, {-14, 31}, {0, 36}, {14, 31}, {26, 25}};

    MarginSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    private static float[][] stars() {
        var random = RandomSource.create(5);
        var all = new float[420][];
        for (int k = 0; k < all.length; k++) {
            float up = 18 + (float) Math.pow(random.nextFloat(), 0.8) * 70;
            all[k] = new float[] {random.nextFloat() * 360, up, 0.16F + random.nextFloat() * 0.3F, random.nextFloat() * 6.28F};
        }
        return all;
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 color, float brightness) {
        return color;
    }

    @Override
    public boolean isFoggyAt(int x, int z) {
        return false;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, Matrix4f view, Camera camera, Matrix4f projection, boolean foggy, Runnable setupFog) {
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1, 1, 1, 1);
        var dome = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int ring = 0; ring + 1 < SHADES.length; ring++) for (int k = 0; k < AROUND; k++) {
            float a = k * 360F / AROUND, b = (k + 1) * 360F / AROUND;
            point(dome, view, a, SHADES[ring][0], 0xFF000000 | SHADES[ring][1]);
            point(dome, view, b, SHADES[ring][0], 0xFF000000 | SHADES[ring][1]);
            point(dome, view, b, SHADES[ring + 1][0], 0xFF000000 | SHADES[ring + 1][1]);
            point(dome, view, a, SHADES[ring + 1][0], 0xFF000000 | SHADES[ring + 1][1]);
        }
        BufferUploader.drawWithShader(dome.buildOrThrow());
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        var light = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        glow(light, view, 0, 6, 34, 0x38FFB45A);
        glow(light, view, 0, 6, 11, 0x50FFE0A0);
        float time = ticks + partialTick;
        for (var star : STARS) {
            float shine = (0.55F + 0.45F * Mth.sin(time * 0.035F + star[3])) * Mth.clamp((star[1] - 18) / 25, 0, 1);
            star(light, view, star[0] + time * 0.004F, star[1], star[2], (int) (shine * 255) << 24 | 0xFFE7B4);
        }
        for (int k = 0; k + 1 < FIVE.length; k++) thread(light, view, FIVE[k], FIVE[k + 1]);
        for (int k = 0; k < FIVE.length; k++) {
            float beat = 0.8F + 0.2F * Mth.sin(time * 0.05F + k), size = k == 2 ? 2.4F : 1.4F;
            glow(light, view, FIVE[k][0], FIVE[k][1], k == 2 ? 4.5F : 2.6F, (int) (beat * 70) << 24 | 0xFFC060);
            star(light, view, FIVE[k][0], FIVE[k][1], size * beat, 0xFFFFF4D0);
        }
        BufferUploader.drawWithShader(light.buildOrThrow());
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        return true;
    }

    /** {@code side} degrees from the south and {@code up} over the horizon. */
    private static Vec3 at(float side, float up) {
        double a = Math.toRadians(side), b = Math.toRadians(up);
        return new Vec3(Math.sin(a) * Math.cos(b), Math.sin(b), Math.cos(a) * Math.cos(b)).scale(FAR);
    }

    private static void point(BufferBuilder buffer, Matrix4f view, float side, float up, int color) {
        point(buffer, view, at(side, up), color);
    }

    private static void point(BufferBuilder buffer, Matrix4f view, Vec3 at, int color) {
        buffer.addVertex(view, (float) at.x, (float) at.y, (float) at.z).setColor(color);
    }

    /** A light that fades away {@code reach} degrees from its middle. */
    private static void glow(BufferBuilder buffer, Matrix4f view, float side, float up, float reach, int color) {
        var middle = at(side, up).normalize();
        var right = new Vec3(0, 1, 0).cross(middle).normalize();
        var over = middle.cross(right);
        double far = Math.tan(Math.toRadians(reach));
        for (int k = 0; k < AROUND; k++) {
            double a = k * Math.PI * 2 / AROUND, b = (k + 1) * Math.PI * 2 / AROUND;
            var from = middle.add(right.scale(Math.cos(a) * far)).add(over.scale(Math.sin(a) * far)).scale(FAR);
            var to = middle.add(right.scale(Math.cos(b) * far)).add(over.scale(Math.sin(b) * far)).scale(FAR);
            for (int ring = 0; ring < 5; ring++) {
                Vec3 in = middle.scale(FAR);
                float near = ring / 5F, next = (ring + 1) / 5F;
                int inner = fade(color, near), outer = fade(color, next);
                point(buffer, view, in.lerp(from, near), inner);
                point(buffer, view, in.lerp(to, near), inner);
                point(buffer, view, in.lerp(to, next), outer);
                point(buffer, view, in.lerp(from, next), outer);
            }
        }
    }

    private static int fade(int color, float far) {
        return (int) ((color >>> 24) * (1 - far) * (1 - far)) << 24 | color & 0xFFFFFF;
    }

    /** Two thin diamonds, one across the other. */
    private static void star(BufferBuilder buffer, Matrix4f view, float side, float up, float size, int color) {
        var middle = at(side, up);
        var right = new Vec3(0, 1, 0).cross(middle).normalize();
        var over = middle.normalize().cross(right);
        for (int k = 0; k < 2; k++) {
            var tall = (k == 0 ? over : right).scale(size * 1.7);
            var thin = (k == 0 ? right : over).scale(size * 0.45);
            point(buffer, view, middle.add(tall), color);
            point(buffer, view, middle.add(thin), color);
            point(buffer, view, middle.subtract(tall), color);
            point(buffer, view, middle.subtract(thin), color);
        }
    }

    private static void thread(BufferBuilder buffer, Matrix4f view, float[] from, float[] to) {
        Vec3 a = at(from[0], from[1]), b = at(to[0], to[1]), wide = a.cross(b).normalize().scale(0.09);
        point(buffer, view, a.add(wide), 0x60FFE0A0);
        point(buffer, view, b.add(wide), 0x60FFE0A0);
        point(buffer, view, b.subtract(wide), 0x60FFE0A0);
        point(buffer, view, a.subtract(wide), 0x60FFE0A0);
    }
}
