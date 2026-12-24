package rpg.medievalrpg.client;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.util.RandomSource;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.player.character.BodyShape;
import rpg.medievalrpg.player.character.CharacterAppearance;

/** The renderer is reused between characters. Check both the fitted and the neutral pose after each switch. */
public final class BodyShapeChecks {
    private BodyShapeChecks() {}

    public static void check() {
        var random = RandomSource.create(0);
        for (String key : RaceModelLayers.PIVOTS.keySet()) {
            boolean female = key.endsWith("_female");
            var root = RaceModelLayers.create(key).bakeRoot();
            var model = new RaceModel<LivingEntity>(root, key);
            var base = CharacterAppearance.DEFAULT.withFemale(female);
            var body = root.getChild("body");
            int[] wardrobe = Looks.wardrobe(key);
            for (int i = 1; i < wardrobe.length; i++) {
                if (wardrobe[i] == 0) continue; // Not one of this race's outfits.
                String prefix = "o" + wardrobe[i] + "_";
                var jacket = body.getChild(prefix + "jacket");
                var waist = body.getChild(prefix + "waist");
                var hips = body.getChild(prefix + "hips");
                if (body.hasChild(prefix + "bodice") != female) throw new AssertionError(key + prefix);
                var panel = female ? body.getChild(prefix + "bodice") : null;
                float previousAngle = 0;
                for (int n = 0; n <= CharacterAppearance.STEPS; n++) {
                    var shape = new BodyShape(n, CharacterAppearance.STEPS - n, n, n);
                    var look = base.withShape(shape);
                    var preset = RaceModelLayers.FACE_PRESETS.get(key).getFirst();
                    if (!Looks.withFace(look, preset).shape().equals(shape)) throw new AssertionError("Face changed body");
                    model.setLook(look, i);
                    model.standStill();
                    if (jacket.xScale <= 0 || waist.xScale <= 0 || hips.xScale <= 0
                            || Math.signum(jacket.xScale - 1) != Math.signum(n - BodyShape.CENTRE)
                            || Math.signum(waist.xScale - 1) != Math.signum(BodyShape.CENTRE - n)
                            || Math.signum(hips.xScale - 1) != Math.signum(n - BodyShape.CENTRE)) {
                        throw new AssertionError(key + " invalid fit " + i + " " + shape);
                    }
                    if (female) {
                        if (panel.visible != (n > 0) || n > 0 && panel.xRot >= previousAngle) {
                            throw new AssertionError(key + " non-increasing cut " + i + " " + n);
                        }
                        previousAngle = panel.xRot;
                        var box = panel.getRandomCube(random);
                        var coat = jacket.getRandomCube(random);
                        float left = panel.x + box.minX * panel.xScale;
                        float right = panel.x + box.maxX * panel.xScale;
                        double bottom = panel.y + box.maxY * Math.cos(panel.xRot);
                        if (Math.abs(left + right) > 1e-4 || left <= coat.minX * jacket.xScale
                                || right >= coat.maxX * jacket.xScale || panel.y < jacket.y
                                || bottom > jacket.y + coat.maxY) {
                            throw new AssertionError(key + " misaligned front panel " + i + " " + n);
                        }
                        // The lower, inner edge must still reach inside the torso at maximum tilt.
                        double inner = panel.z + box.maxY * Math.sin(panel.xRot) + box.maxZ * Math.cos(panel.xRot);
                        if (Math.abs(inner) >= RaceModelLayers.BONE_SIZES.get(key)[5] / 2) {
                            throw new AssertionError(key + " disconnected front panel " + i + " " + n);
                        }
                        model.wearing(false, true, false);
                        if (panel.visible) throw new AssertionError("Cloth visible through chestplate");
                        model.setLook(look, i);
                        if (panel.visible != (n > 0)) throw new AssertionError("Incorrect fit after unequipping");
                    }
                }
                model.setLook(base, i);
                if (jacket.xScale != 1 || waist.xScale != 1 || hips.xScale != 1) throw new AssertionError("Stale fit");
                model.setLook(base, 0);
                if (jacket.visible || waist.visible || hips.visible || female && panel.visible) {
                    throw new AssertionError("Class outfit leaked into everyday clothes");
                }
            }
        }
    }
}
