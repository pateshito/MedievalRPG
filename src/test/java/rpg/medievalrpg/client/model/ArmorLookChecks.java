package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.List;

/** Every look fits every race: it is drawn whole and stays on the body. */
final class ArmorLookChecks {
    private static final String[] KINDS = {"plain", "leather", "chain", "iron", "gold", "diamond", "netherite", "turtle", "scrap", "bone", "royal"};
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};

    private ArmorLookChecks() {}

    static void check(RaceModel<LivingEntity> model) {
        float[] size = RaceModelLayers.BONE_SIZES.get(model.key());
        float wide = (Math.max(size[0], size[3] + 2 * size[6]) / 2 + 12) / 16;
        for (int job = 1; job < RaceModelLayers.OUTFITS.length; job++) {
            model.setLook(CharacterAppearance.DEFAULT, job);
            model.standStill();
            for (var slot : SLOTS) {
                for (var kind : KINDS) {
                    String name = model.key() + " " + RaceModelLayers.OUTFITS[job] + " " + slot.getName() + " " + kind;
                    var seen = new Seen();
                    ArmorLooks.draw(model, new ArmorLooks.Worn(RaceModelLayers.OUTFITS[job], slot, kind, List.of(0, 0, 0, 0), false, false), new PoseStack(), seen, 0, 0);
                    if (seen.vertices < 24) throw new AssertionError(name + " is not drawn");
                    if (!(seen.left > -wide && seen.right < wide)) throw new AssertionError(name + " goes from " + seen.left + " to " + seen.right);
                    if (seen.low > 24.8F / 16) throw new AssertionError(name + " goes under the ground: " + seen.low * 16);
                }
            }
        }
    }

    private static final class Seen implements VertexConsumer {
        int vertices;
        float left = 100, right = -100, low = -100;

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            vertices++;
            // Not a number is neither within the limits nor outside them.
            left = Float.isNaN(x + y + z) ? Float.NaN : Math.min(left, x);
            right = Math.max(right, x);
            low = Math.max(low, y);
            return this;
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            if (u < 0 || u > 1 || v < 0 || v > 1) throw new AssertionError("A look is painted out of its texture");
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
}
