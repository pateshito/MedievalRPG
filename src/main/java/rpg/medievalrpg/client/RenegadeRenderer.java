package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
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
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Faction.Role;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.stronghold.Strongholds;

import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Random;
import java.util.UUID;

/** Draws the people of the strongholds with the model of their race and sex, in the clothes of their role and the dyes of their side. */
public final class RenegadeRenderer extends EntityRenderer<Renegade> {
    private static final int REMEMBERED = 512;
    /** Positions of the face choices every race has in the same place. */
    private static final int WAR_PAINT = 5, STRIPES = 7, CLAWS = 10, ANGRY = 3, GLOWING = 9, HORNS = 9;
    private final EntityRendererProvider.Context context;
    /** Made when first seen, after the race skins are read again. */
    private final Map<String, Body> bodies = new HashMap<>();

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            for (var faction : Faction.values()) event.registerEntityRenderer(Strongholds.type(faction), RenegadeRenderer::new);
            event.registerEntityRenderer(Strongholds.WARLORD.get(), RenegadeRenderer::new);
        }
    }

    private RenegadeRenderer(EntityRendererProvider.Context context) {
        super(context);
        this.context = context;
        shadowRadius = 0.45F;
    }

    private Body body(Renegade renegade) {
        return bodies.computeIfAbsent(RaceModels.key(renegade.faction().race(), renegade.female()), key -> new Body(context, key));
    }

    @Override
    public void render(Renegade renegade, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        body(renegade).render(renegade, yaw, partialTick, pose, buffers, light);
    }

    @Override
    public ResourceLocation getTextureLocation(Renegade renegade) {
        return body(renegade).getTextureLocation(renegade);
    }

    @Override
    protected float getShadowRadius(Renegade renegade) {
        return shadowRadius * renegade.getScale();
    }

    /** What never changes in how somebody looks. */
    private record Outward(Role role, CharacterAppearance look, String skin, int outfit) {}

    private static final class Body extends MobRenderer<Renegade, RaceModel<Renegade>> {
        private final String key;
        private final Map<UUID, Outward> known = new HashMap<>();

        Body(EntityRendererProvider.Context context, String key) {
            super(context, new RaceModel<Renegade>(context.bakeLayer(RaceModels.layer(key)), key).forWorld(), 0.45F);
            this.key = key;
            addLayer(new ItemInHandLayer<>(this, context.getItemInHandRenderer()));
        }

        @Override
        public void render(Renegade renegade, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            var outward = outward(renegade);
            var model = getModel();
            model.setLook(outward.look(), outward.outfit());
            boolean aiming = renegade.isAggressive() && renegade.getMainHandItem().getItem() instanceof BowItem;
            boolean right = renegade.getMainArm() == HumanoidArm.RIGHT;
            model.rightArmPose = aiming && right ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.EMPTY;
            model.leftArmPose = aiming && !right ? HumanoidModel.ArmPose.BOW_AND_ARROW : HumanoidModel.ArmPose.EMPTY;
            super.render(renegade, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Renegade renegade) {
            var outward = outward(renegade);
            return RaceTextures.texture(key, outward.look(), outward.skin());
        }

        private Outward outward(Renegade renegade) {
            var role = renegade.role();
            var found = known.get(renegade.getUUID());
            if (found == null || found.role() != role) {
                var look = dress(renegade, role);
                found = new Outward(role, look, RaceTextures.id(key, look), Math.max(0, Arrays.asList(RaceModelLayers.OUTFITS).indexOf(role.outfit)));
                if (known.size() >= REMEMBERED) known.clear();
                known.put(renegade.getUUID(), found);
            }
            return found;
        }

        /** Someone of the race, but with an angry face, the dyes of the faction and, most of them, war paint. */
        private CharacterAppearance dress(Renegade renegade, Role role) {
            var faction = renegade.faction();
            var random = new Random(renegade.getUUID().getMostSignificantBits());
            boolean leads = role == Role.CAPTAIN || role == Role.WARLORD;
            var look = RaceTextures.villager(renegade.getUUID(), key)
                    .withColour(CharacterAppearance.CLOTH, leads || role == Role.GUARD ? 0x211C1E : faction.cloth)
                    .withColour(CharacterAppearance.CLOTH2, role == Role.WARLORD ? 0xA8841E : faction.cloth2)
                    .withColour(CharacterAppearance.MARK_COLOUR, faction == Faction.DARK_ELF ? 0xB050E0 : faction == Faction.TROLL ? 0xD8D0B8 : 0xA01810);
            if (Looks.count(key, CharacterAppearance.BROWS) > ANGRY) look = look.withChoice(CharacterAppearance.BROWS, ANGRY);
            if (leads || random.nextInt(4) > 0) {
                look = look.withChoice(CharacterAppearance.MARKS, new int[] {WAR_PAINT, STRIPES, CLAWS}[random.nextInt(3)]);
            }
            if (leads || role == Role.SHAMAN) look = look.withChoice(CharacterAppearance.EYE_SHAPE, GLOWING);
            if (leads) look = look.withChoice(CharacterAppearance.ACCESSORY, HORNS);
            return look;
        }

        @Override
        protected void scale(Renegade renegade, PoseStack pose, float partialTick) {
            super.scale(renegade, pose, partialTick);
            float size = Looks.height(key, outward(renegade).look());
            pose.scale(size, size, size);
        }
    }
}
