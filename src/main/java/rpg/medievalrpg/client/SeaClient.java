package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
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
    static void setup(net.neoforged.fml.event.lifecycle.FMLClientSetupEvent event) {
        SeaPackets.setScreenHandler(ShipyardScreen::receive);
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
        int wide = 150, high = 46, x = graphics.guiWidth() - wide - 8, y = graphics.guiHeight() - high - 80;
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
            float strength = ship.sails() == 0 ? 0.2F : 1 + Math.abs(ship.pace()) * 2;
            boolean mine = ship == steered();
            model.draw(pose.last(), buffers.getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS)), time, strength, mine ? ShipModel.Part.WOOD : ShipModel.Part.ALL);
            if (mine) model.draw(pose.last(), buffers.getBuffer(RenderType.entityTranslucent(TextureAtlas.LOCATION_BLOCKS)), time, strength, ShipModel.Part.CLOTH);
            pose.popPose();
            var other = ship.hooked();
            if (other != null && sinks < 0) ropes(ship, other, partial, pose, buffers, light);
        }

        /** The ropes with which it holds on to another, from rail to rail. */
        private static void ropes(Ship ship, Ship other, float partial, PoseStack pose, MultiBufferSource buffers, int light) {
            var plan = ship.shape().plan;
            var theirs = other.shape().plan;
            Vec3 here = ship.getPosition(partial), there = other.getPosition(partial);
            float yaw = Mth.rotLerp(partial, ship.yRotO, ship.getYRot()), turned = Mth.rotLerp(partial, other.yRotO, other.getYRot());
            double side = Ship.turn(there.subtract(here), -yaw).x > 0 ? 1 : -1;
            int reach = Math.min(plan.length(), theirs.length());
            for (int k = -2; k <= 2; k++) {
                double z = k * reach * 0.3;
                var from = Ship.turn(new Vec3(side * (plan.beam() + 0.4), plan.deck() + 2, z), yaw);
// To the nearest place of the other rail.
                double along = Mth.clamp(Ship.turn(from.add(here).subtract(there), -turned).z + k % 2 * 0.8, -theirs.length() * 0.8, theirs.length() * 0.6);
                double across = Ship.turn(here.subtract(there), -turned).x > 0 ? 1 : -1;
                var to = Ship.turn(new Vec3(across * (theirs.beam() + 0.4), theirs.deck() + 2, along), turned).add(there).subtract(here);
                rope(from, to, pose, buffers, light);
            }
        }

        private static void rope(Vec3 from, Vec3 to, PoseStack pose, MultiBufferSource buffers, int light) {
            var way = to.subtract(from);
            var across = new Vec3(-way.z, 0, way.x).normalize().scale(0.035);
            var matrix = pose.last().pose();
            for (int pass = 0; pass < 2; pass++) {
                var buffer = buffers.getBuffer(RenderType.leash());
                for (int k = 0; k <= 12; k++) {
                    float t = k / 12F, by = k % 2 == 0 ? 0.42F : 0.34F;
                    var at = from.add(way.scale(t)).add(0, -1.1 * 4 * t * (1 - t) * 0.25, 0);
                    var a = pass == 0 ? at.add(across) : at.add(0, 0.035, 0);
                    var b = pass == 0 ? at.subtract(across) : at.subtract(0, 0.035, 0);
                    buffer.addVertex(matrix, (float) a.x, (float) a.y, (float) a.z).setColor(by, by * 0.8F, by * 0.55F, 1).setLight(light);
                    buffer.addVertex(matrix, (float) b.x, (float) b.y, (float) b.z).setColor(by, by * 0.8F, by * 0.55F, 1).setLight(light);
                }
            }
        }

        @Override
        public ResourceLocation getTextureLocation(Ship ship) {
            return TextureAtlas.LOCATION_BLOCKS;
        }
    }
}
