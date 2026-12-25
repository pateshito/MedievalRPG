package rpg.medievalrpg.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeDeformation;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.mount.Mount;
import rpg.medievalrpg.mount.MountKind;

import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The body of a mount, as tools/mount_art.py wrote it in assets/medievalrpg/mounts. What is worn is part of it, with a
 * texture of its own, so it moves with the body; each time only one of the three is drawn.
 */
final class MountModel extends EntityModel<Mount> {
    enum Layer {
        BODY, SADDLE, ARMOR;

        static Layer of(String part) {
            return part.startsWith("saddle") ? SADDLE : part.startsWith("armor") ? ARMOR : BODY;
        }
    }

    /** Pixels from the centre to the rim of the wheels of the car. */
    private static final float FRONT = 5, HIND = 6;

    private final MountKind kind;
    private final ModelPart root;
    private final Map<String, ModelPart> parts = new HashMap<>();
    private final List<ModelPart> tail = new ArrayList<>(), trunk = new ArrayList<>();
    private float partial, stand, eat, mouth, show, wings;
    private boolean swims, airborne;
    /** Seen through while it is a ghost. */
    boolean ghost;

    MountModel(MountKind kind, ModelPart root) {
        this(kind, kind.id(), root);
    }

    /** {@code body} is the name of its file: a dragon has one for each stage. */
    MountModel(MountKind kind, String body, ModelPart root) {
        this.kind = kind;
        this.root = root;
        for (var name : names(body)) {
            var part = root;
            for (var step : name.split("/")) part = part.getChild(step);
            var own = name.substring(name.lastIndexOf('/') + 1);
            parts.put(own, part);
            if (own.startsWith("tail")) tail.add(part);
            if (own.startsWith("trunk")) trunk.add(part);
        }
    }

    private static JsonObject read(String kind) {
        try (var stream = MountModel.class.getResourceAsStream("/assets/medievalrpg/mounts/" + kind + ".json")) {
            if (stream == null) throw new IllegalStateException("No body for the mount " + kind);
            return JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException problem) {
            throw new UncheckedIOException(problem);
        }
    }

    /** The way to each part from the root. */
    static List<String> names(String kind) {
        var ways = new HashMap<String, String>();
        var all = new ArrayList<String>();
        for (var element : read(kind).getAsJsonArray("parts")) {
            var part = element.getAsJsonObject();
            var name = part.get("name").getAsString();
            var parent = part.get("parent");
            var way = parent == null || parent.isJsonNull() ? name : ways.get(parent.getAsString()) + "/" + name;
            ways.put(name, way);
            all.add(way);
        }
        return all;
    }

    static LayerDefinition layer(String kind) {
        var body = read(kind);
        var mesh = new MeshDefinition();
        var made = new HashMap<String, PartDefinition>();
        for (var element : body.getAsJsonArray("parts")) {
            var part = element.getAsJsonObject();
            var boxes = CubeListBuilder.create();
            for (var one : part.getAsJsonArray("boxes")) {
                var box = one.getAsJsonObject();
                float[] uv = numbers(box.getAsJsonArray("uv")), from = numbers(box.getAsJsonArray("from")), size = numbers(box.getAsJsonArray("size"));
                boxes.texOffs((int) uv[0], (int) uv[1]).mirror(box.has("mirror") && box.get("mirror").getAsBoolean())
                        .addBox(from[0], from[1], from[2], size[0], size[1], size[2], new CubeDeformation(box.has("inflate") ? box.get("inflate").getAsFloat() : 0));
            }
            float[] at = numbers(part.getAsJsonArray("pivot")), turn = numbers(part.getAsJsonArray("rotation"));
            var parent = part.get("parent");
            var on = parent == null || parent.isJsonNull() ? mesh.getRoot() : made.get(parent.getAsString());
            var name = part.get("name").getAsString();
            made.put(name, on.addOrReplaceChild(name, boxes, PartPose.offsetAndRotation(at[0], at[1], at[2], turn[0], turn[1], turn[2])));
        }
        float[] texture = numbers(body.getAsJsonArray("texture"));
        return LayerDefinition.create(mesh, (int) texture[0], (int) texture[1]);
    }

    private static float[] numbers(JsonArray from) {
        var all = new float[from.size()];
        for (int i = 0; i < all.length; i++) all[i] = from.get(i).getAsFloat();
        return all;
    }

    /** From now on only the parts of {@code layer} are drawn, where they are. */
    void only(Layer layer, boolean saddled) {
        // Those that saddle a dragon file down the spines that would stand before their eyes.
        parts.forEach((name, part) -> part.skipDraw = Layer.of(name) != layer || saddled && name.startsWith("spine_seat"));
    }

    @Nullable
    private ModelPart part(String name) {
        return parts.get(name);
    }

    private void turn(String name, float x, float y, float z) {
        var part = part(name);
        if (part == null) return;
        part.xRot += x;
        part.yRot += y;
        part.zRot += z;
    }

    @Override
    public void prepareMobModel(Mount mount, float walk, float much, float partial) {
        this.partial = partial;
        stand = mount.getStandAnim(partial);
        eat = mount.getEatAnim(partial);
        mouth = mount.getMouthAnim(partial);
        show = mount.showing(partial);
        wings = mount.wings(partial);
        swims = mount.isInWater() && kind == MountKind.CROCODILE;
        airborne = !mount.onGround() && !mount.isInWater() && mount.climbing(partial) < 0.1F;
        ghost = mount.ghost();
    }

    @Override
    public void setupAnim(Mount mount, float walk, float much, float age, float yaw, float pitch) {
        root.resetPose();
        parts.values().forEach(ModelPart::resetPose);
        parts.values().forEach(part -> part.xScale = part.yScale = part.zScale = 1);
        // Large ones take fewer and longer steps.
        float pace = 0.6662F * Mth.clamp(1.5F / mount.getType().getHeight(), 0.5F, 1.15F);
        float step = walk * pace;
        // From trotting to galloping, with both of each pair almost at once.
        float gallop = Mth.clamp((much - 0.75F) * 4, 0, 1);
        if (kind.made()) {
            drive(mount, age);
            return;
        }
        if (kind.dragon()) {
            var pose = new DragonPose(root, parts);
            pose.ridden = true;
            pose.head = DragonClient.head(mount.stage(), mount.grown() / 100F);
            pose.step = mount.paces(partial) * Mth.TWO_PI;
            pose.much = mount.pace(partial);
            pose.age = age;
            pose.yaw = yaw * Mth.DEG_TO_RAD;
            pose.pitch = Mth.clamp(pitch, -35, 45) * Mth.DEG_TO_RAD + (eat > 0 ? eat : 0);
            pose.open = wings;
            pose.flies = airborne;
            pose.lean = mount.lean(partial);
            pose.breath = show > 0 ? Math.min(1, show * 3) : 0;
            pose.apply();
            return;
        }
        boolean bird = part("leg_right") != null, spider = part("leg_0") != null;
        if (spider) crawl(step, much);
        else if (bird) stride(step, much);
        else legs(step, much, gallop);
        look(yaw * Mth.DEG_TO_RAD, Mth.clamp(pitch, -35, 45) * Mth.DEG_TO_RAD);
        float breath = Mth.sin(age * 0.07F);
        for (int i = 0; i < tail.size(); i++) {
            var one = tail.get(i);
            float sway = swims ? Mth.sin(age * 0.32F - i * 0.7F) * 0.32F : breath * 0.07F + Mth.cos(step - i * 0.6F) * 0.13F * much;
            one.yRot += sway;
            if (gallop > 0 && i == 0 && !bird && kind != MountKind.CROCODILE) one.xRot += 0.4F * gallop;
        }
        for (int i = 0; i < trunk.size(); i++) {
            trunk.get(i).xRot += Mth.sin(age * 0.06F - i * 0.5F) * 0.06F - 0.35F * bump(show);
            trunk.get(i).zRot += Mth.sin(age * 0.04F - i * 0.4F) * 0.05F;
        }
        turn("neck", breath * 0.015F + Mth.cos(step * (gallop > 0.5F ? 1 : 2)) * 0.06F * much, 0, 0);
        if (eat > 0 && trunk.isEmpty()) turn("neck", eat * (kind == MountKind.RHINO ? 0.45F : 1.15F), 0, 0);
        turn("jaw", mouth * 0.25F, 0, 0);
        wings(age);
        gift();
        float rear = Math.max(kind == MountKind.MAMMOTH ? bump(show) * 0.45F : 0, stand * 0.75F);
        if (rear > 0) rear(rear);
        else root.y -= Math.abs(Mth.sin(step)) * 0.7F * much;
        if (young) {
            var head = part("head");
            if (head != null) head.xScale = head.yScale = head.zScale = 1.35F;
        }
    }

    /** Its wheels turn as far as it goes and look where it turns, and all of it trembles with the steam. */
    private void drive(Mount mount, float age) {
        double gone = mount.rolled(partial);
        float steer = mount.steer(partial) * Mth.DEG_TO_RAD;
        for (var side : new String[]{"right", "left"}) {
            turn("wheel_front_" + side, (float) (gone * 16 / FRONT % Mth.TWO_PI), steer, 0);
            turn("wheel_hind_" + side, (float) (gone * 16 / HIND % Mth.TWO_PI), 0, 0);
        }
        turn("steering", 0, 0, -steer * 2.2F);
        boolean lit = mount.isVehicle() || mount.rush() > 1;
        float shake = lit ? Mth.sin(age * 1.9F) * 0.12F : 0;
        turn("body", -0.1F * bump(show) + (airborne ? -0.06F : 0), 0, steer * 0.08F);
        turn("chimney", shake * 0.35F, 0, shake * 0.5F);
        turn("valve", 0, lit ? age * 0.2F : 0, 0);
        var body = part("body");
        if (body != null) body.y += shake * 1.4F;
    }

    /** Up and down again while the gift is shown. */
    private static float bump(float show) {
        return Mth.sin(show * Mth.PI);
    }

    private void look(float yaw, float pitch) {
        boolean neck = part("neck") != null;
        turn("neck", pitch * 0.4F, yaw * 0.45F, 0);
        turn("head", pitch * (neck ? 0.5F : 1), yaw * (neck ? 0.45F : 0.9F), 0);
    }

    private void legs(float step, float much, float gallop) {
        if (swims) {
            for (var side : new String[]{"right", "left"}) {
                turn("leg_front_" + side, 1.1F, 0, 0);
                turn("leg_hind_" + side, 1.1F, 0, 0);
            }
            return;
        }
        float wide = switch (kind) {
            case CROCODILE, GIANT_RAT, BOAR -> 0.75F;
            case MAMMOTH -> 0.45F;
            case RHINO -> 0.5F;
            default -> 0.6F;
        };
        leg("leg_front_right", step, much, wide);
        leg("leg_front_left", step + Mth.lerp(gallop, Mth.PI, 0.5F), much, wide);
        leg("leg_hind_right", step + Mth.lerp(gallop, Mth.PI, 2.6F), much, wide);
        leg("leg_hind_left", step + Mth.lerp(gallop, 0, 3.1F), much, wide);
        if (airborne && much < 2) {
            // Stretched out in the middle of a leap.
            for (var side : new String[]{"right", "left"}) {
                turn("leg_front_" + side, -0.45F, 0, 0);
                turn("leg_front_" + side + "_low", 0.6F, 0, 0);
                turn("leg_hind_" + side, 0.45F, 0, 0);
            }
        }
    }

    private void leg(String name, float phase, float much, float wide) {
        turn(name, Mth.cos(phase) * wide * much, 0, 0);
        // The knee bends while the leg comes forward.
        turn(name + "_low", Math.max(0, Mth.sin(phase)) * wide * 1.3F * much, 0, 0);
    }

    private void stride(float step, float much) {
        if (airborne) {
            for (var side : new String[]{"right", "left"}) turn("leg_" + side, 0.7F, 0, 0);
            return;
        }
        leg("leg_right", step, much, 0.8F);
        leg("leg_left", step + Mth.PI, much, 0.8F);
    }

    private void crawl(float step, float much) {
        for (int i = 0; i < 8; i++) {
            boolean right = i < 4;
            float phase = i % 4 * Mth.HALF_PI + (right ? 0 : Mth.PI);
            float side = -Mth.cos(step * 2 + phase) * 0.4F * much, up = Math.abs(Mth.sin(step + phase) * 0.35F) * much;
            turn("leg_" + i, 0, right ? side : -side, right ? up : -up);
        }
    }

    private void wings(float age) {
        if (part("wing_right") == null || wings < 0.01F) return;
        float beat = kind == MountKind.GOOSE ? show > 0 ? Mth.sin(show * Mth.PI * 4) * 0.8F : Mth.sin(age * 0.25F) * 0.12F : Mth.sin(age * 0.9F) * 0.2F;
        float open = (kind == MountKind.GOOSE ? 1.35F : 0.8F) * wings + beat * wings;
        turn("wing_right", 0, 0, open);
        turn("wing_left", 0, 0, -open);
        if (kind == MountKind.GOOSE) {
            turn("wing_right_tip", 0, 0, -2.9F * wings);
            turn("wing_left_tip", 0, 0, 2.9F * wings);
        }
    }

    private void gift() {
        if (show <= 0) return;
        float much = bump(show);
        switch (kind) {
            case WAR_HORSE, BOAR, RHINO, GOAT, STAG -> {
                turn("neck", 0.55F * much, 0, 0);
                turn("head", 0.3F * much, 0, 0);
            }
            case DIRE_WOLF, CROCODILE, HELLBEAST, SPIDER -> {
                turn("neck", -0.2F * much, 0, 0);
                turn("jaw", (kind == MountKind.CROCODILE ? 0.35F : 0.5F) * much, 0, 0);
            }
            case GIANT_RAT -> turn("head", -0.35F * much + Mth.sin(show * 25) * 0.08F, 0, 0);
            case GOOSE, RUNNER_BIRD -> turn("neck", 0.35F * much, 0, 0);
            default -> {}
        }
    }

    /** Up on the hind legs. */
    private void rear(float angle) {
        var hind = part("leg_hind_right");
        float y = 16, z = hind == null ? 8 : hind.getInitialPose().z;
        root.xRot = -angle;
        float cos = Mth.cos(-angle), sin = Mth.sin(-angle);
        root.y = y - (y * cos - z * sin);
        root.z = z - (y * sin + z * cos);
        for (var side : new String[]{"right", "left"}) {
            turn("leg_hind_" + side, angle, 0, 0);
            turn("leg_front_" + side, -0.5F * angle, 0, 0);
            turn("leg_front_" + side + "_low", 1.1F * angle, 0, 0);
        }
    }

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
        root.render(pose, buffer, light, overlay, ghost ? colour & 0xFFFFFF | 0x70000000 : colour);
    }
}
