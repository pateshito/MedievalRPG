package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.BreedPackets;

import java.util.HashMap;
import java.util.Map;

/** The key of the powers of the races and species, and the tongues of the frogs that are out. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class TongueClient {
    static final KeyMapping KEY = new KeyMapping("key.medievalrpg.species", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM,
            GLFW.GLFW_KEY_G, "key.categories.medievalrpg");
    /** Ticks it takes to come out, and those it is seen in all. */
    private static final float OUT = 2, LASTS = 9;
    private static final double WIDE = 0.035;

    private record Shown(BreedPackets.Tongue tongue, long since) {}

    private static final Map<Integer, Shown> TONGUES = new HashMap<>();

    private TongueClient() {}

    @SubscribeEvent
    public static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    @SubscribeEvent
    public static void setup(FMLClientSetupEvent event) {
        BreedPackets.setTongueHandler(tongue -> {
            var level = Minecraft.getInstance().level;
            if (level != null) TONGUES.put(tongue.frog(), new Shown(tongue, level.getGameTime()));
        });
        BreedPackets.setRestHandler(PowerHud::rest);
    }

    @SubscribeEvent
    public static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (game.level == null) {
            TONGUES.clear();
            PowerHud.clear();
        } else {
            long now = game.level.getGameTime();
            TONGUES.values().removeIf(shown -> now - shown.since() > LASTS || now < shown.since());
        }
        while (KEY.consumeClick()) {
            if (game.player != null && game.screen == null && game.getConnection() != null && !game.player.isSpectator()) {
                PacketDistributor.sendToServer(new BreedPackets.Use());
            }
        }
    }

    @SubscribeEvent
    public static void render(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES || TONGUES.isEmpty()) return;
        var game = Minecraft.getInstance();
        float partial = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        var pose = event.getPoseStack();
        var camera = event.getCamera().getPosition();
        var buffers = game.renderBuffers().bufferSource();
        var buffer = buffers.getBuffer(RenderType.debugQuads());
        pose.pushPose();
        pose.translate(-camera.x, -camera.y, -camera.z);
        for (var shown : TONGUES.values()) {
            var frog = game.level.getEntity(shown.tongue().frog());
            if (frog == null) continue;
            float age = game.level.getGameTime() - shown.since() + partial;
            float out = Mth.clamp(Math.min(age / OUT, (LASTS - age) / (LASTS - OUT)), 0, 1);
            var caught = game.level.getEntity(shown.tongue().caught());
            var end = caught == null ? new Vec3(shown.tongue().x(), shown.tongue().y(), shown.tongue().z())
                    : caught.getPosition(partial).add(0, caught.getBbHeight() * 0.5, 0);
            var mouth = mouth(game, frog, partial);
            // What it caught comes with it; without a catch it goes back by itself.
            if (caught == null || age < OUT) end = mouth.lerp(end, out);
            draw(buffer, pose.last().pose(), mouth, end, light(game, frog));
        }
        pose.popPose();
        buffers.endBatch(RenderType.debugQuads());
    }

    private static Vec3 mouth(Minecraft game, Entity frog, float partial) {
        var eye = frog.getEyePosition(partial);
        var look = frog.getViewVector(partial);
        if (frog == game.player && game.options.getCameraType().isFirstPerson()) return eye.add(0, -0.3, 0).add(look.scale(0.4));
        return eye.add(0, -0.12, 0).add(look.scale(0.35));
    }

    private static float light(Minecraft game, Entity frog) {
        return 0.35F + 0.65F * game.level.getMaxLocalRawBrightness(BlockPos.containing(frog.getEyePosition())) / 15F;
    }

    /** A square bar from one place to the other, ending in a wider tip. */
    private static void draw(VertexConsumer buffer, Matrix4f pose, Vec3 from, Vec3 to, float light) {
        var way = to.subtract(from);
        double length = way.length();
        if (length < 0.05) return;
        way = way.scale(1 / length);
        var tip = from.add(way.scale(Math.max(0, length - 0.3)));
        bar(buffer, pose, from, tip, way, WIDE, light);
        bar(buffer, pose, tip, to, way, WIDE * 2, light);
    }

    private static void bar(VertexConsumer buffer, Matrix4f pose, Vec3 from, Vec3 to, Vec3 way, double wide, float light) {
        var side = way.cross(Math.abs(way.y) > 0.99 ? new Vec3(1, 0, 0) : new Vec3(0, 1, 0)).normalize().scale(wide);
        var up = side.cross(way).normalize().scale(wide);
        Vec3[] corners = {side.add(up), side.subtract(up), side.scale(-1).subtract(up), up.subtract(side)};
        float[] shade = {0.8F, 0.6F, 0.8F, 1};
        for (int i = 0; i < 4; i++) {
            var one = corners[i];
            var next = corners[(i + 1) % 4];
            quad(buffer, pose, light * shade[i], from.add(one), from.add(next), to.add(next), to.add(one));
        }
        quad(buffer, pose, light * 0.9F, to.add(corners[0]), to.add(corners[1]), to.add(corners[2]), to.add(corners[3]));
        quad(buffer, pose, light * 0.9F, from.add(corners[0]), from.add(corners[1]), from.add(corners[2]), from.add(corners[3]));
    }

    private static void quad(VertexConsumer buffer, Matrix4f pose, float light, Vec3... corners) {
        for (var corner : corners) {
            buffer.addVertex(pose, (float) corner.x, (float) corner.y, (float) corner.z).setColor(0.93F * light, 0.42F * light, 0.52F * light, 1);
        }
    }
}
