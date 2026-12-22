package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Quaternionf;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.Arrays;
import java.util.List;

/** {@link BakedParts} must send the very vertices the vanilla parts send, to the last bit and in the same order. */
final class BakedPartsChecks {
    private BakedPartsChecks() {}

    static void check(RaceModel<LivingEntity> model) {
        for (int i = 0; i < 3 * RaceModelLayers.OUTFITS.length; i++) {
            var look = CharacterAppearance.random(i * 7919L, model.key().endsWith("_female"));
            model.setLook(look, i % RaceModelLayers.OUTFITS.length);
            model.wearing(i % 3 == 1, i % 4 == 1);
            model.standStill();
            if (i % 2 == 1) model.finishPose(i * .7F, .8F, i * 3, false, false, HumanoidArm.RIGHT);
            var pose = new PoseStack();
            pose.translate(3.7F, -1.2F, 8.1F);
            pose.scale(.93F, .93F, .93F);
            pose.mulPose(new Quaternionf().rotationYXZ(i, .1F, 0));
            pose.scale(-1, -1, 1);
            var expected = new Drawn();
            for (ModelPart part : List.of(model.head, model.body, model.rightArm, model.leftArm, model.rightLeg, model.leftLeg, model.hat)) {
                part.render(pose, expected, 15728640, 655360, -1);
            }
            var drawn = new Drawn();
            model.renderToBuffer(pose, drawn, 15728640, 655360, -1);
            if (expected.size == 0 || expected.size != drawn.size || !Arrays.equals(expected.values, 0, expected.size, drawn.values, 0, drawn.size)) {
                throw new AssertionError(model.key() + " is drawn differently from vanilla, look " + i);
            }
        }
    }

    /** Seen from the origin, only sides that face away from it may be missing, and close to half of them are. */
    static void checkFarSides(RaceModel<LivingEntity> model) {
        int all = 0, kept = 0;
        for (int i = 0; i < 2 * RaceModelLayers.OUTFITS.length; i++) {
            model.setLook(CharacterAppearance.random(i * 7919L, model.key().endsWith("_female")), i % RaceModelLayers.OUTFITS.length);
            model.standStill();
            model.finishPose(i * .7F, .8F, i * 3, false, false, HumanoidArm.RIGHT);
            var pose = new PoseStack();
            pose.mulPose(new Quaternionf().rotationY(i * 1.3F));
            pose.translate(0, i % 5 - 2, 2 + i);
            pose.mulPose(new Quaternionf().rotationYXZ(i, .1F, 0));
            pose.scale(-1, -1, 1);
            var whole = new Drawn();
            model.renderToBuffer(pose, whole, 15728640, 655360, -1);
            var seen = new Drawn();
            var clear = new Drawn();
            RaceModel.fromCamera(true);
            try {
                model.renderToBuffer(pose, seen, 15728640, 655360, -1);
                model.renderToBuffer(pose, clear, 15728640, 655360, 0x26FFFFFF);
            } finally {
                RaceModel.fromCamera(false);
            }
            if (clear.size != whole.size) throw new AssertionError(model.key() + ": a see-through figure lost sides");
            int at = 0;
            for (int quad = 0; quad < whole.size; quad += 44) {
                if (at < seen.size && Arrays.equals(whole.values, quad, quad + 44, seen.values, at, at + 44)) {
                    at += 44;
                    continue;
                }
                float[] v = whole.values;
                if (v[quad] * v[quad + 8] + v[quad + 1] * v[quad + 9] + v[quad + 2] * v[quad + 10] <= .5F) {
                    throw new AssertionError(model.key() + ": a side in view is missing, look " + i);
                }
            }
            if (at != seen.size) throw new AssertionError(model.key() + ": sides out of order, look " + i);
            all += whole.size;
            kept += seen.size;
        }
        if (kept > all * .7) throw new AssertionError(model.key() + ": " + 100 * kept / all + "% of the sides are still drawn");
    }

    private static final class Drawn implements VertexConsumer {
        float[] values = new float[1 << 16];
        int size;

        @Override
        public void addVertex(float x, float y, float z, int colour, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            if (size + 11 > values.length) values = Arrays.copyOf(values, values.length * 2);
            // Adding zero makes both zeros one: they are the same number to the graphics card.
            for (float value : new float[] {x, y, z, colour, u, v, overlay, light, nx + 0F, ny + 0F, nz + 0F}) values[size++] = value;
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            throw new UnsupportedOperationException();
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            throw new UnsupportedOperationException();
        }
    }
}
