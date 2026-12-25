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
import rpg.medievalrpg.sea.Pirate;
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
        for (var type : java.util.List.of(SeaThings.PIRATE.get(), SeaThings.PIRATE_CAPTAIN.get())) event.registerEntityRenderer(type, context -> new Races<>(context) {
            @Override
            String key(Pirate one) {
                return RaceModels.key(one.race(), one.female());
            }

            @Override
            Outward dress(Pirate one, String key) {
                return pirate(one, key);
            }

            @Override
            void posed(Pirate one, RaceModel<Pirate> model, float age) {
                float time = age * 0.5F;
                switch (one.does()) {
                    // Hanging from the rope.
                    case Pirate.LEAPS -> {
                        model.leftArm.xRot = -3;
                        model.leftArm.zRot = 0.15F;
                        model.rightArm.xRot = -1.2F;
                        model.rightArm.zRot = 0.5F;
                        model.rightLeg.xRot = -0.9F;
                        model.leftLeg.xRot = 0.5F;
                    }
                    case Pirate.YIELDS -> {
                        model.rightArm.xRot = -2.9F + (float) Math.sin(time * 0.4F) * 0.05F;
                        model.leftArm.xRot = -2.9F - (float) Math.sin(time * 0.4F) * 0.05F;
                        model.rightArm.zRot = 0.35F;
                        model.leftArm.zRot = -0.35F;
                        model.head.xRot = 0.35F;
                    }
                    case Pirate.AIMS -> {
                        model.leftArm.xRot = -1.55F + model.head.xRot;
                        model.leftArm.yRot = 0.1F + model.head.yRot;
                        model.leftArm.zRot = 0;
                    }
                    case Pirate.WHIRLS -> {
                        model.rightArm.xRot = -1.5F;
                        model.rightArm.yRot = (float) Math.sin(time * 2) * 1.2F;
                        model.rightArm.zRot = 1.2F;
                    }
                    default -> {}
                }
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

    /** No two alike, and none of them clean. */
    private static Outward pirate(Pirate one, String key) {
        var random = new Random(one.getUUID().getLeastSignificantBits());
        var look = RaceTextures.villager(one.getUUID(), key);
        look = with(key, look, CharacterAppearance.ACCESSORY, one.captain() ? "eye_patch" : new String[]{"eye_patch", "headband", "headband", "earrings", "nose_ring"}[random.nextInt(5)]);
        look = with(key, look, CharacterAppearance.MARKS, new String[]{"scar_eye", "scar_cheek", "war_paint", "none"}[random.nextInt(one.captain() ? 2 : 4)]);
        look = with(key, look, CharacterAppearance.BROWS, "angry");
        if (one.dead()) look = with(key, look, CharacterAppearance.EYES, "glow");
        if (one.captain()) return Outward.of(key, look.withColour(CharacterAppearance.CLOTH, one.dead() ? 0x1E3A3A : 0x5A1418).withColour(CharacterAppearance.CLOTH2, 0xC89A3A), "ranger");
        int[] cloths = one.dead() ? new int[]{0x2C3F3C, 0x3A4A44, 0x1F2C30, 0x46524A} : new int[]{0x7A1F1C, 0x24242C, 0x4A3524, 0x3C4650};
        return Outward.of(key, look.withColour(CharacterAppearance.CLOTH, cloths[random.nextInt(4)]).withColour(CharacterAppearance.CLOTH2, random.nextBoolean() ? 0x15131A : 0x8A7A5C), new String[]{"commoner", "assassin", "ranger"}[random.nextInt(3)]);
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

        /** What they do with their body besides what everybody does. */
        void posed(T one, RaceModel<T> model, float age) {}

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
            super(context, new RaceModel<T>(context.bakeLayer(RaceModels.layer(key)), key) {
                @Override
                public void setupAnim(T one, float swing, float intensity, float age, float yaw, float pitch) {
                    super.setupAnim(one, swing, intensity, age, yaw, pitch);
                    all.posed(one, this, age);
                }
            }.forWorld(), 0.45F);
            this.key = key;
            this.all = all;
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
            addLayer(new HatLayer<>(this, context.getItemInHandRenderer(), one -> false));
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
            if (!one.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty()) getModel().wearing(true, false, false);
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
