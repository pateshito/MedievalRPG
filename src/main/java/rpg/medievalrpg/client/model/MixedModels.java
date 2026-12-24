package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/**
 * Bodies with the head, the torso, the arms and the legs of different races ({@link Genes}). The parts come from the models
 * of those races and are put together so the feet are on the ground, the torso on the hips and the arms on the shoulders;
 * the torso says how the whole of it stands and moves.
 */
public final class MixedModels {
    private MixedModels() {}

    /**
     * What to draw of somebody: the looks a body has parts of, the torso's first, each with its model, and which of them the
     * head, the body, the arms and the legs are of.
     */
    public record Mix(List<String> keys, List<CharacterAppearance> looks, int[] owners, String model, String skin) {
        public ResourceLocation texture() {
            return RaceTextures.stacked(keys, looks, skin);
        }

        /** How much taller or shorter than usual to draw it. */
        public float height() {
            float sum = 0;
            for (int owner : owners) sum += Looks.height(keys.get(owner), looks.get(owner));
            return sum / owners.length;
        }
    }

    /** {@code child}: before the beard grows. */
    public static Mix of(Genes genes, boolean female, boolean child) {
        var keys = new ArrayList<String>();
        var looks = new ArrayList<CharacterAppearance>();
        var strains = new ArrayList<Integer>();
        int[] owners = new int[Genes.PARTS];
        for (int part : new int[] {Genes.BODY, Genes.HEAD, Genes.ARMS, Genes.LEGS}) {
            int strain = genes.shown().get(part);
            if (!strains.contains(strain)) {
                strains.add(strain);
                var from = genes.strains().get(strain);
                var look = from.look().withFemale(female);
                if (child && !from.breed().bare()) look = look.withChoice(CharacterAppearance.BEARD, 0);
                keys.add(RaceModels.key(from.race(), female));
                looks.add(look);
            }
            owners[part] = strains.indexOf(strain);
        }
        var model = String.join("+", keys) + java.util.Arrays.toString(owners);
        var skin = new StringBuilder();
        for (int i = 0; i < keys.size(); i++) skin.append(i == 0 ? "mix " : "+").append(RaceTextures.id(keys.get(i), looks.get(i)));
        return new Mix(List.copyOf(keys), List.copyOf(looks), owners, model, skin.toString());
    }

    /** The model for bodies like {@code mix}, out of freshly baked ones ({@code bake} gives that of a race). */
    public static <T extends LivingEntity> RaceModel<T> model(Mix mix, Function<String, ModelPart> bake) {
        var roots = mix.keys().stream().map(bake).toList();
        int[] owners = mix.owners();
        var head = roots.get(owners[Genes.HEAD]);
        var arms = roots.get(owners[Genes.ARMS]);
        var legs = roots.get(owners[Genes.LEGS]);
        var root = new ModelPart(List.of(), Map.of("head", head.getChild("head"), "hat", head.getChild("hat"),
                "body", roots.get(owners[Genes.BODY]).getChild("body"), "right_arm", arms.getChild("right_arm"), "left_arm", arms.getChild("left_arm"),
                "right_leg", legs.getChild("right_leg"), "left_leg", legs.getChild("left_leg")));
        var sheets = new BakedParts.Sheet[Genes.PARTS];
        float total = 0;
        for (var key : mix.keys()) total += RaceModelLayers.SIZES.get(key)[1];
        for (int part = 0; part < Genes.PARTS; part++) {
            float above = 0;
            for (int i = 0; i < owners[part]; i++) above += RaceModelLayers.SIZES.get(mix.keys().get(i))[1];
            var key = mix.keys().get(owners[part]);
            sheets[part] = new BakedParts.Sheet(above / total, RaceModelLayers.SIZES.get(key)[1] / total, RaceTextures.solid(key));
        }
        return new RaceModel<T>(root, cast(mix)).withSheets(sheets);
    }

    /** Where the bones go. In every race the torso ends where the legs start and the arms hang two pixels under its top. */
    static RaceModel.Cast cast(Mix mix) {
        int[] owners = mix.owners();
        var keys = mix.keys();
        String head = keys.get(owners[Genes.HEAD]), body = keys.get(owners[Genes.BODY]), arms = keys.get(owners[Genes.ARMS]), legs = keys.get(owners[Genes.LEGS]);
        float[] torso = RaceModelLayers.BONE_SIZES.get(body), limb = RaceModelLayers.BONE_SIZES.get(arms), leg = RaceModelLayers.BONE_SIZES.get(legs);
        float[] skull = RaceModelLayers.BONE_SIZES.get(head);
        float[][] own = RaceModelLayers.PIVOTS.get(body), feet = RaceModelLayers.PIVOTS.get(legs);
        float drop = feet[4][1] - own[4][1];
        var pivots = new float[own.length][];
        for (int i = 0; i < own.length; i++) {
            pivots[i] = own[i].clone();
            pivots[i][1] += drop;
        }
        // Thick legs need room between them, and thin ones stand under the hips.
        float apart = Math.max(feet[5][0], (own[5][0] + feet[5][0]) / 2);
        pivots[4][0] = -apart;
        pivots[5][0] = apart;
        return new RaceModel.Cast(keys, owners, pivots, new float[] {skull[0], skull[1], skull[2], torso[3], torso[4], torso[5], limb[6], limb[7], limb[8], leg[9], leg[10], leg[11]},
                RaceModelLayers.ARM_LENGTHS.get(arms));
    }

    public static <T extends LivingEntity> void dress(RaceModel<T> model, Mix mix) {
        model.setLooks(mix.looks());
    }
}
