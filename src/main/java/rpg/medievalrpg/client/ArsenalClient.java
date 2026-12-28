package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ItemRenderer;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.Items;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ComputeFovModifierEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.ArsenalBow;
import rpg.medievalrpg.arsenal.ArsenalCrossbow;
import rpg.medievalrpg.arsenal.Fighting;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Relic;
import rpg.medievalrpg.arsenal.Thrown;

/** The bows that bend as they are drawn, and the knives and axes that turn in the air. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class ArsenalClient {
    private ArsenalClient() {}

    private static ResourceLocation vanilla(String path) {
        return ResourceLocation.withDefaultNamespace(path);
    }

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            if (Fighting.betterCombat()) {
                BetterCombatReach.register();
                BetterCombatMotion.register();
            }
            for (var item : Arsenal.weapons()) {
                boolean cross = item instanceof ArsenalCrossbow;
                if (!cross && !(item instanceof ArsenalBow)) continue;
                ItemProperties.register(item, vanilla("pull"), (stack, level, holder, seed) -> {
                    if (holder == null || holder.getUseItem() != stack || cross && CrossbowItem.isCharged(stack)) return 0;
                    float whole = item instanceof ArsenalBow bow ? bow.draw() : CrossbowItem.getChargeDuration(stack, holder);
                    return (stack.getUseDuration(holder) - holder.getUseItemRemainingTicks()) / whole;
                });
                ItemProperties.register(item, vanilla("pulling"), (stack, level, holder, seed) ->
                        holder != null && holder.isUsingItem() && holder.getUseItem() == stack && !(cross && CrossbowItem.isCharged(stack)) ? 1 : 0);
                if (!cross) continue;
                ItemProperties.register(item, vanilla("charged"), (stack, level, holder, seed) -> CrossbowItem.isCharged(stack) ? 1 : 0);
                ItemProperties.register(item, vanilla("firework"), (stack, level, holder, seed) -> {
                    var loaded = stack.get(net.minecraft.core.component.DataComponents.CHARGED_PROJECTILES);
                    return loaded != null && loaded.contains(Items.FIREWORK_ROCKET) ? 1 : 0;
                });
            }
        });
    }

    /** The view closes in as with the game's own bow, at the pace of each one. */
    @SubscribeEvent
    static void aim(ComputeFovModifierEvent event) {
        var player = event.getPlayer();
        if (!player.isUsingItem() || !(player.getUseItem().getItem() instanceof ArsenalBow bow)) return;
        float drawn = Math.min(1, player.getTicksUsingItem() / (float) bow.draw());
        float most = bow.kind() == Kind.LONGBOW ? 0.25F : 0.1F;
        float share = net.minecraft.client.Minecraft.getInstance().options.fovEffectScale().get().floatValue();
        event.setNewFovModifier(event.getNewFovModifier() * Mth.lerp(share, 1, 1 - drawn * drawn * most));
    }

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Arsenal.THROWN.get(), ThrownRenderer::new);
    }

    private static final class ThrownRenderer extends EntityRenderer<Thrown> {
        private final ItemRenderer items;

        ThrownRenderer(EntityRendererProvider.Context context) {
            super(context);
            items = context.getItemRenderer();
        }

        @Override
        public void render(Thrown thrown, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
            var stack = thrown.shown();
            if (stack.isEmpty()) return;
            boolean axe = Armed.kind(stack) == Kind.THROWING_AXE && Armed.relic(stack) != Relic.HARPOON, star = Armed.relic(stack) == Relic.STAR_KNIVES;
            float age = thrown.tickCount + partialTick;
            pose.pushPose();
            pose.translate(0, thrown.getBbHeight() / 2, 0);
            pose.mulPose(Axis.YP.rotationDegrees(Mth.lerp(partialTick, thrown.yRotO, thrown.getYRot()) - 90));
            pose.mulPose(Axis.ZP.rotationDegrees(Mth.lerp(partialTick, thrown.xRotO, thrown.getXRot())));
            // From here x is the way it flies. In the picture the point is up and to the right, and the edge of an axe up and to the left.
            if (star) pose.mulPose(Axis.XP.rotationDegrees(90));
            if (thrown.still()) {
                pose.translate(-0.12, 0, 0);
                pose.mulPose(Axis.ZP.rotationDegrees(axe ? -115 : -45));
            } else {
                pose.mulPose(Axis.ZP.rotationDegrees(axe ? -age * 42 : star ? age * 60 : -45));
            }
            float size = axe ? 0.85F : 0.7F;
            pose.scale(size, size, size);
            items.renderStatic(stack, ItemDisplayContext.NONE, light, OverlayTexture.NO_OVERLAY, pose, buffers, thrown.level(), thrown.getId());
            pose.popPose();
            super.render(thrown, yaw, partialTick, pose, buffers, light);
        }

        @Override
        public ResourceLocation getTextureLocation(Thrown thrown) {
            return InventoryMenu.BLOCK_ATLAS;
        }
    }
}
