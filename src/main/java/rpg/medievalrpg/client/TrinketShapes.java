package rpg.medievalrpg.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraft.util.GsonHelper;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.RegisterClientReloadListenersEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.Medievalrpg;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** The boxes of the accessories as they are worn, from {@code accessories/shapes.json}, which tools/accessory_art.py writes with their texture. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class TrinketShapes {
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/accessories.png");
    private static final ResourceLocation FILE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "accessories/shapes.json");
    /** The corners of each side in the order of its picture: above left, above right, below right, below left. A corner is a bit for x, y and z. */
    private static final int[][] SIDES = {{4, 5, 1, 0}, {2, 3, 7, 6}, {0, 1, 3, 2}, {5, 4, 6, 7}, {4, 0, 2, 6}, {1, 5, 7, 3}};
    private static final float[][] NORMALS = {{0, -1, 0}, {0, 1, 0}, {0, 0, -1}, {0, 0, 1}, {-1, 0, 0}, {1, 0, 0}};
    private static Map<String, Shape> shapes = Map.of();

    private TrinketShapes() {}

    /** What a box hangs from. */
    enum Bone { HEAD, BODY, HAND, WRIST, FINGER, HIP, CAPE }

    /** {@code covers} says whether it hides the hair and what grows on the head. */
    record Shape(List<Part> parts, boolean covers) {}

    record Part(Bone bone, List<Box> boxes) {}

    /** Its sides, already turned: the four corners of each with their place in the texture, x y z u v. */
    record Box(float[][] sides, Vector3f[] normals, boolean glows) {}

    static Shape of(String accessory) {
        return shapes.get(accessory);
    }

    @SubscribeEvent
    static void reload(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) TrinketShapes::load);
    }

    private static void load(ResourceManager manager) {
        var read = new HashMap<String, Shape>();
        try (var reader = manager.openAsReader(FILE)) {
            var file = GsonHelper.parse(reader);
            float[] sheet = floats(GsonHelper.getAsJsonArray(file, "texture"));
            for (var entry : GsonHelper.getAsJsonObject(file, "shapes").entrySet()) {
                var shape = entry.getValue().getAsJsonObject();
                var parts = new ArrayList<Part>();
                for (var part : GsonHelper.getAsJsonArray(shape, "parts")) parts.add(part(part.getAsJsonObject(), sheet));
                read.put(entry.getKey(), new Shape(List.copyOf(parts), GsonHelper.getAsBoolean(shape, "covers", false)));
            }
        } catch (IOException | RuntimeException wrong) {
            com.mojang.logging.LogUtils.getLogger().error("The accessories cannot be drawn: {}", FILE, wrong);
        }
        shapes = Map.copyOf(read);
    }

    private static float[] floats(JsonArray array) {
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) out[i] = array.get(i).getAsFloat();
        return out;
    }

    private static Part part(JsonObject part, float[] sheet) {
        var turn = new Quaternionf();
        var pivot = new Vector3f();
        if (part.has("turn")) {
            float[] angles = floats(part.getAsJsonArray("turn")), at = floats(part.getAsJsonArray("pivot"));
            turn.rotationZYX(angles[2], angles[1], angles[0]);
            pivot.set(at[0], at[1], at[2]);
        }
        var boxes = new ArrayList<Box>();
        for (var each : part.getAsJsonArray("boxes")) boxes.add(box(each.getAsJsonObject(), turn, pivot, sheet));
        return new Part(Bone.valueOf(GsonHelper.getAsString(part, "bone").toUpperCase(java.util.Locale.ROOT)), List.copyOf(boxes));
    }

    private static Box box(JsonObject box, Quaternionf turn, Vector3f pivot, float[] sheet) {
        float[] at = floats(box.getAsJsonArray("at")), size = floats(box.getAsJsonArray("size"));
        var corners = new Vector3f[8];
        for (int i = 0; i < 8; i++) {
            corners[i] = new Vector3f(at[0] + (i & 1) * size[0], at[1] + (i >> 1 & 1) * size[1], at[2] + (i >> 2) * size[2]).rotate(turn).add(pivot);
        }
        float[][] sides = new float[SIDES.length][20];
        var normals = new Vector3f[SIDES.length];
        for (int side = 0; side < SIDES.length; side++) {
            float[] face = floats(box.getAsJsonArray("faces").get(side).getAsJsonArray());
            for (int i = 0; i < 4; i++) {
                var corner = corners[SIDES[side][i]];
                float[] to = sides[side];
                to[i * 5] = corner.x;
                to[i * 5 + 1] = corner.y;
                to[i * 5 + 2] = corner.z;
                // A hair inside its picture, so that nothing of the next one is seen at the edge.
                to[i * 5 + 3] = (face[0] + (i == 1 || i == 2 ? face[2] - 0.02F : 0.02F)) / sheet[0];
                to[i * 5 + 4] = (face[1] + (i > 1 ? face[3] - 0.02F : 0.02F)) / sheet[1];
            }
            normals[side] = new Vector3f(NORMALS[side]).rotate(turn);
        }
        return new Box(sides, normals, GsonHelper.getAsBoolean(box, "glow", false));
    }
}
