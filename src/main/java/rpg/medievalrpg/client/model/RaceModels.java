package rpg.medievalrpg.client.model;

import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import rpg.medievalrpg.Medievalrpg;

import java.util.Locale;
import java.util.UUID;

/** Layer locations, model keys and textures of the race models. */
public final class RaceModels {
    /** Painted skins per race and sex. */
    public static final int VARIANTS = 2;

    private RaceModels() {}

    public static ModelLayerLocation layer(String key) {
        return new ModelLayerLocation(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "race/" + key), "main");
    }

    public static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (var key : RaceModelLayers.PIVOTS.keySet()) {
            event.registerLayerDefinition(layer(key), () -> RaceModelLayers.create(key));
        }
    }

    /** The model key for a race and sex; races without a model of their own use the human one. */
    public static String key(ResourceLocation race, boolean female) {
        String path = race == null ? "human" : race.getPath().toLowerCase(Locale.ROOT);
        String key = path + (female ? "_female" : "_male");
        return RaceModelLayers.PIVOTS.containsKey(key) ? key : female ? "human_female" : "human_male";
    }

    /** One of the key's skins, always the same for the same entity. */
    public static ResourceLocation texture(String key, UUID id) {
        int variant = Math.floorMod(id.hashCode(), VARIANTS);
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/race/" + key + "_" + variant + ".png");
    }

    public static <T extends LivingEntity> ResourceLocation texture(String key, T entity) {
        return texture(key, entity.getUUID());
    }
}
