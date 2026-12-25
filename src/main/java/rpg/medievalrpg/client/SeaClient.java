package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.ThrownItemRenderer;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.DyeItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CalculateDetachedCameraDistanceEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.SeaPackets;
import rpg.medievalrpg.sea.Deck;
import rpg.medievalrpg.sea.SeaThings;
import rpg.medievalrpg.sea.Ship;
import rpg.medievalrpg.sea.Ships;

/** The ships as they are seen, what the hands and the eyes do on them, and how the one that is steered fares. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class SeaClient {
    private SeaClient() {}

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(SeaThings.SHIP.get(), Renderer::new);
        event.registerEntityRenderer(SeaThings.BALL.get(), context -> new ThrownItemRenderer<>(context, 1.1F, false));
    }

    @SubscribeEvent
    static void models(ModelEvent.BakingCompleted event) {
        Minecraft.getInstance().execute(ShipModel::forget);
    }

    @SubscribeEvent
    static void leave(ClientPlayerNetworkEvent.LoggingOut event) {
        Ships.forget();
    }

    @Nullable
    static Ship steered() {
        var player = Minecraft.getInstance().player;
        return player != null && player.getVehicle() instanceof Ship ship ? ship : null;
    }

    // ---- the hands

    private record Touch(Ship ship, BlockPos at, double far) {}

    /** The piece of a ship before the eyes, if nothing of the world is nearer. */
    @Nullable
    private static Touch touch(double reach, boolean sails) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null) return null;
        Vec3 from = game.player.getEyePosition(), to = from.add(game.player.getViewVector(1).scale(reach));
        double nearest = game.hitResult == null || game.hitResult.getType() == HitResult.Type.MISS ? reach : game.hitResult.getLocation().distanceTo(from);
        Touch best = null;
        for (var ship : Ships.all(game.level)) {
            if (!ship.solid() || ship.distanceToSqr(game.player) > 50 * 50) continue;
            var hit = ship.shape().hit(ship.toLocal(from), ship.toLocal(to), sails);
            if (hit == null) continue;
            double far = hit.getLocation().distanceTo(ship.toLocal(from));
            if (far > nearest) continue;
            nearest = far;
            best = new Touch(ship, hit.getBlockPos(), far);
        }
        return best;
    }

    @SubscribeEvent
    static void click(InputEvent.InteractionKeyMappingTriggered event) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.player.isSpectator() || event.isPickBlock()) return;
        var steered = steered();
        if (steered != null) {
            // With the hands on the wheel, the fire button gives the order.
            if (event.isAttack()) {
                event.setSwingHand(false);
                event.setCanceled(true);
                PacketDistributor.sendToServer(new SeaPackets.Broadside());
            }
            return;
        }
        var held = game.player.getItemInHand(event.getHand());
        var touch = touch(Deck.REACH, held.getItem() instanceof DyeItem);
        if (touch == null) return;
        if (event.isAttack()) {
            // Nobody digs through the planks.
            if (game.hitResult == null || game.hitResult.getType() != HitResult.Type.ENTITY) event.setCanceled(true);
            return;
        }
        var state = touch.ship().shape().at(touch.at());
        if (state == null) return;
        boolean aboard = touch.ship().carries(game.player), works = state.is(SeaThings.WHEEL.get()) || state.is(SeaThings.CANNON.get()) || state.is(Blocks.BARREL);
        boolean dyes = held.getItem() instanceof DyeItem && state.is(BlockTags.WOOL), mends = held.is(ItemTags.PLANKS);
        if (!aboard || works || dyes || mends) {
            // One hand is enough.
            if (event.getHand() == InteractionHand.MAIN_HAND || dyes || mends) PacketDistributor.sendToServer(new SeaPackets.Use(touch.ship().getId(), touch.at(), event.getHand() == InteractionHand.OFF_HAND));
            event.setSwingHand(event.getHand() == InteractionHand.MAIN_HAND);
            event.setCanceled(true);
        } else if (held.getItem() instanceof BlockItem) {
            // Nothing can be built on a ship.
            event.setSwingHand(false);
            event.setCanceled(true);
        }
    }

    // ---- the eyes

    @Nullable private static Ship under;
    private static float heading;
    private static Vec3 told = Vec3.ZERO;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null || game.isPaused() || game.getConnection() == null) return;
        var ship = Ships.under(game.player);
        if (ship == null || game.player.isPassenger() || game.isSingleplayer() && !game.getSingleplayerServer().isPublished()) return;
        var at = ship.toLocal(game.player.position());
        if (game.player.tickCount % 8 != 0 && at.distanceToSqr(told) < 1.0E-5) return;
        told = at;
        PacketDistributor.sendToServer(new SeaPackets.Stand(ship.getId(), at.toVector3f()));
    }

    /** Whoever is aboard looks at the same part of the ship while it turns. */
    @SubscribeEvent
    static void frame(RenderFrameEvent.Pre event) {
        var game = Minecraft.getInstance();
        if (game.player == null || game.level == null || game.isPaused()) return;
        var ship = Ships.under(game.player);
        if (ship == null) {
            under = null;
            return;
        }
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(true), now = Mth.rotLerp(partial, ship.yRotO, ship.getYRot());
        if (ship == under) {
            float turned = Mth.wrapDegrees(now - heading);
            if (Math.abs(turned) > 1.0E-4F && Math.abs(turned) < 20) {
                game.player.setYRot(game.player.getYRot() + turned);
                game.player.yRotO += turned;
                game.player.setYHeadRot(game.player.getYHeadRot() + turned);
                game.player.yHeadRotO += turned;
            }
        }
        under = ship;
        heading = now;
    }

    @SubscribeEvent
    static void camera(CalculateDetachedCameraDistanceEvent event) {
        var ship = steered();
        if (ship != null) event.setDistance((14 + ship.kind().ordinal() * 7) / event.getEntityScalingFactor());
    }

    // ---- how it fares

    @SubscribeEvent
    static void hud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.HOTBAR, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "ship"), (graphics, delta) -> helm(graphics));
    }

    private static void helm(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        var ship = steered();
        if (ship == null || game.options.hideGui) return;
        int wide = 150, high = 46, x = graphics.guiWidth() - wide - 8, y = graphics.guiHeight() - high - 32;
        graphics.fill(x, y, x + wide, y + high, 0xB0150E08);
        graphics.renderOutline(x, y, wide, high, 0xFF8A6A3A);
        graphics.drawString(game.font, game.font.plainSubstrByWidth(ship.getDisplayName().getString(), wide - 12), x + 6, y + 5, MedievalGui.GOLD);
        float part = Mth.clamp(ship.health() / ship.most(), 0, 1);
        bar(graphics, x + 6, y + 16, wide - 12, part, part > 0.5F ? 0xFF6FA84A : part > 0.25F ? 0xFFD29A2E : 0xFFC03A2A);
        // The sails that are out, and the guns of each side.
        graphics.drawString(game.font, Component.translatable("ship.medievalrpg.hud.sails"), x + 6, y + 24, MedievalGui.CREAM);
        for (int k = 0; k < 3; k++) graphics.fill(x + wide - 42 + k * 12, y + 24, x + wide - 32 + k * 12, y + 31, k < ship.sails() ? 0xFFF0E6CC : 0xFF3A2E20);
        graphics.drawString(game.font, Component.translatable("ship.medievalrpg.hud.guns"), x + 6, y + 34, MedievalGui.CREAM);
        for (int k = 0; k < 2; k++) {
            float loaded = ship.loaded(k == 0);
            bar(graphics, x + wide - 60 + k * 28, y + 36, 24, loaded, loaded >= 1 ? 0xFFE0B040 : 0xFF8A6A3A);
        }
    }

    private static void bar(GuiGraphics graphics, int x, int y, int wide, float part, int colour) {
        graphics.fill(x, y, x + wide, y + 5, 0xFF2A2016);
        graphics.fill(x, y, x + Math.round(wide * part), y + 5, colour);
    }

    // ---- the body

    private static final class Renderer extends EntityRenderer<Ship> {
        Renderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        public void render(Ship ship, float yaw, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            var model = ShipModel.of(ship.look());
            float time = ship.tickCount + partial + ship.getId() * 37;
            pose.pushPose();
            pose.mulPose(Axis.YP.rotationDegrees(-Mth.rotLerp(partial, ship.yRotO, ship.getYRot())));
            int sinks = ship.sinking();
            if (sinks >= 0) {
                float t = Math.min(1, (sinks + partial) / Ship.SINKS);
                pose.mulPose(Axis.XP.rotationDegrees(-38 * t * t));
                pose.mulPose(Axis.ZP.rotationDegrees(14 * t));
            } else {
                // So little that nobody aboard sees their feet leave the planks.
                pose.mulPose(Axis.ZP.rotationDegrees(Mth.sin(time * 0.045F) * 0.5F));
                pose.mulPose(Axis.XP.rotationDegrees(Mth.sin(time * 0.032F + 1) * 0.25F));
            }
            var over = BlockPos.containing(ship.getX(), ship.getY() + model.plan.deck() + 2, ship.getZ());
            int lit = LevelRenderer.getLightColor(ship.level(), over);
            float strength = ship.sails() == 0 ? 0.2F : 1 + Math.abs(ship.pace()) * 2;
            boolean mine = ship == steered();
            model.draw(pose.last(), buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS)), lit, time, strength, mine ? ShipModel.Part.WOOD : ShipModel.Part.ALL);
            if (mine) model.draw(pose.last(), buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)), lit, time, strength, ShipModel.Part.CLOTH);
            pose.popPose();
        }

        @Override
        public ResourceLocation getTextureLocation(Ship ship) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
