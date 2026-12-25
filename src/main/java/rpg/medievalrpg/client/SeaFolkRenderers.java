package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.Mob;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.model.Looks;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.client.model.RaceModelLayers;
import rpg.medievalrpg.client.model.RaceModels;
import rpg.medievalrpg.client.model.RaceTextures;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.sea.SeaFolk;
import rpg.medievalrpg.sea.SeaThings;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Those who live by the sea, with the model of their race. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class SeaFolkRenderers {
    private static final int REMEMBERED = 256;

    private SeaFolkRenderers() {}

    @SubscribeEvent
    static void register(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaThings.FOLK.get(), context -> new Races<>(context) {
            @Override
            String key(SeaFolk one) {
                return RaceModels.key(one.race(), one.female());
            }

            @Override
            Outward dress(SeaFolk one, String key) {
                return sailor(one, key);
            }
        });
    }

    /** How somebody looks, and the clothes of which class they wear. */
    record Outward(CharacterAppearance look, String skin, int outfit) {
        static Outward of(String key, CharacterAppearance look, String outfit) {
            return new Outward(look, RaceTextures.id(key, look), Math.max(0, Arrays.asList(RaceModelLayers.OUTFITS).indexOf(outfit)));
        }
    }

    static CharacterAppearance with(String key, CharacterAppearance look, int choice, String name) {
        for (int value = 0; value < Looks.count(key, look, choice); value++) if (Looks.name(key, look, choice, value).equals(name)) return look.withChoice(choice, value);
        return look;
    }

    private static Outward sailor(SeaFolk one, String key) {
        var random = new Random(one.getUUID().getLeastSignificantBits());
        var look = RaceTextures.villager(one.getUUID(), key);
        look = with(key, look, CharacterAppearance.ACCESSORY, one.builds() ? "scarf" : new String[]{"headband", "earrings", "scarf", "none"}[random.nextInt(4)]);
        if (one.builds()) return Outward.of(key, look.withColour(CharacterAppearance.CLOTH, 0x2F4B70).withColour(CharacterAppearance.CLOTH2, 0xC89A4A), "engineer");
        int[] cloths = {0x33527A, 0xB7AD94, 0x8A3B33, 0x4D6B62};
        return Outward.of(key, look.withColour(CharacterAppearance.CLOTH, cloths[random.nextInt(4)]).withColour(CharacterAppearance.CLOTH2, random.nextBoolean() ? 0xEDE4CE : 0x5A4630), "commoner");
    }

    /** Draws each with the body of their race, made when first seen. */
    abstract static class Races<T extends Mob> extends EntityRenderer<T> {
        private final EntityRendererProvider.Context context;
        private final Map<String, Body<T>> bodies = new HashMap<>();

        Races(EntityRendererProvider.Context context) {
            super(context);
            this.context = context;
            shadowRadius = 0.45F;
        }

        abstract String key(T one);

        abstract Outward dress(T one, String key);

        void pose(T one, RaceModel<T> model) {}

        private Body<T> body(T one) {
            return bodies.computeIfAbsent(key(one), key -> new Body<>(context, key, this));
        }

        @Override
        public void render(T one, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            body(one).render(one, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T one) {
            return body(one).getTextureLocation(one);
        }
    }

    private static final class Body<T extends Mob> extends MobRenderer<T, RaceModel<T>> {
        private final String key;
        private final Races<T> all;
        private final Map<UUID, Outward> known = new HashMap<>();

        Body(EntityRendererProvider.Context context, String key, Races<T> all) {
            super(context, new RaceModel<T>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), 0.45F);
            this.key = key;
            this.all = all;
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        }

        private Outward outward(T one) {
            var found = known.get(one.getUUID());
            if (found != null) return found;
            if (known.size() >= REMEMBERED) known.clear();
            found = all.dress(one, key);
            known.put(one.getUUID(), found);
            return found;
        }

        @Override
        public void render(T one, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            var outward = outward(one);
            getModel().setLook(outward.look(), outward.outfit());
            all.pose(one, getModel());
            super.render(one, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(T one) {
            var outward = outward(one);
            return RaceTextures.texture(key, outward.look(), outward.skin());
        }

        @Override
        protected void scale(T one, PoseStack pose, float partialTick) {
            super.scale(one, pose, partialTick);
            float size = Looks.height(key, outward(one).look());
            pose.scale(size, size, size);
        }

        @Override
        protected boolean shouldShowName(T one) {
            return super.shouldShowName(one) || one instanceof SeaFolk folk && folk.builds() && entityRenderDispatcher.distanceToSqr(one) < 10 * 10;
        }
    }
}
