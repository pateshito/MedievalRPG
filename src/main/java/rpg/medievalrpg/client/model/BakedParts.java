package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.ByteBufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * Draws a tree of model parts exactly as {@link ModelPart#render} does, vertex by vertex and in the same order, with
 * less work: vanilla transforms the 24 vertices and 6 normals of every box, while a box only has 8 corners and the
 * boxes of a part share 3 axes. The race models have hundreds of boxes and a town draws dozens of them every frame.
 * Poses, visibility and {@code skipDraw} are read from the parts, so everything that animates them keeps working.
 *
 * <p>In the world it also leaves out the far sides of closed, solid boxes: the box itself always covers them, so the
 * picture is the same with about half the vertices. Only there is the camera at the origin of the poses; the screens
 * look from afar and get every side.
 */
final class BakedParts {
    /** Scratch space for the transformed corners, x y z. Models are only drawn on the render thread. */
    private float[] moved = new float[0];
    private final float[] axes = new float[9];
    /** The pose the axes were worked out for: the pieces that hang from a bone as they are share its axes. */
    private PoseStack.Pose axesOf;
    private final Vector3f vector = new Vector3f();
    /**
     * How far behind a side the camera has to be, in blocks, for the side to be left out. Walking and being hurt shake
     * the picture as if the camera moved a little from the origin.
     */
    private static final float BEHIND = 0.5F;
    /** Whether the poses are relative to the camera, as while the world's entities are drawn. */
    private static boolean fromCamera;
    private Solid solid;
    private Sheet sheet = Sheet.WHOLE;

    /**
     * Where the skin of a part is in a texture that has several, one under another: {@code scale} is how much of its
     * height it takes and {@code from} where it starts. {@code solid} is asked with the places of the skin on its own.
     */
    record Sheet(float from, float scale, Solid solid) {
        static final Sheet WHOLE = new Sheet(0, 1, null);
    }

    /** Tells whether every pixel of a rectangle of the texture is solid. */
    interface Solid {
        boolean test(float u0, float v0, float u1, float v1);
    }

    static void fromCamera(boolean value) {
        fromCamera = value;
    }

    private final Node[] roots;

    private static final class Node {
        final ModelPart part;
        Node[] children;
        /** Distinct corners, x y z in blocks. */
        float[] corners;
        /** For each quad, its normal: the axis (0 to 2), plus 3 if it points to the negative side. */
        byte[] normals;
        /** For each quad, whether it is a side of a closed box without holes. */
        boolean[] closed;
        /** For each vertex, its corner's offset in {@link #corners}, and its texture position. */
        int[] indices;
        float[] uvs;

        Node(ModelPart part) {
            this.part = part;
        }
    }

    /** {@code solid} is null when the texture is not known: then every side is always drawn. */
    BakedParts(Iterable<ModelPart> parts, Solid solid) {
        this.solid = solid;
        var found = new ArrayList<Node>();
        for (var part : parts) found.add(bake(part));
        roots = found.toArray(Node[]::new);
    }

    /** With the skin of each part where its sheet says. */
    BakedParts(List<ModelPart> parts, List<Sheet> sheets) {
        roots = new Node[parts.size()];
        for (int i = 0; i < roots.length; i++) {
            sheet = sheets.get(i);
            solid = sheet.solid();
            roots[i] = bake(parts.get(i));
        }
    }

    /** Reads the tree through the public visitor, which goes through the parts in drawing order. */
    private Node bake(ModelPart root) {
        var cubes = new LinkedHashMap<String, List<ModelPart.Cube>>();
        root.visit(new PoseStack(), (pose, path, index, cube) -> cubes.computeIfAbsent(path, key -> new ArrayList<>()).add(cube));
        var nodes = new HashMap<String, Node>();
        var children = new HashMap<Node, List<Node>>();
        var top = new Node(root);
        nodes.put("", top);
        children.put(top, new ArrayList<>());
        cubes.forEach((path, boxes) -> {
            var node = top;
            String at = "";
            for (String name : path.split("/")) {
                if (name.isEmpty()) continue;
                at += "/" + name;
                var next = nodes.get(at);
                if (next == null) {
                    next = new Node(node.part.getChild(name));
                    nodes.put(at, next);
                    children.put(next, new ArrayList<>());
                    children.get(node).add(next);
                }
                node = next;
            }
            read(node, boxes);
        });
        children.forEach((node, list) -> node.children = list.toArray(Node[]::new));
        return top;
    }

    /**
     * Takes the quads of the boxes by drawing them, untransformed, on a buffer and reading it back. It has to be the
     * game's own buffer: one more kind of {@link VertexConsumer} would make every model of the game slower to draw.
     */
    private void read(Node node, List<ModelPart.Cube> boxes) {
        var format = DefaultVertexFormat.NEW_ENTITY;
        var still = new PoseStack().last();
        try (var memory = new ByteBufferBuilder(boxes.size() * 24 * format.getVertexSize())) {
            var builder = new BufferBuilder(memory, VertexFormat.Mode.QUADS, format);
            for (var box : boxes) box.compile(still, builder, 0, 0, -1);
            try (var mesh = builder.buildOrThrow()) {
                var data = mesh.vertexBuffer();
                int size = format.getVertexSize(), count = mesh.drawState().vertexCount();
                int uv = format.getOffset(VertexFormatElement.UV0), normal = format.getOffset(VertexFormatElement.NORMAL);
                var known = new HashMap<List<Float>, Integer>();
                node.uvs = new float[count * 2];
                node.indices = new int[count];
                node.normals = new byte[count / 4];
                for (int i = 0; i < count; i++) {
                    int at = i * size;
                    node.indices[i] = known.computeIfAbsent(List.of(data.getFloat(at), data.getFloat(at + 4), data.getFloat(at + 8)),
                            corner -> known.size() * 3);
                    node.uvs[i * 2] = data.getFloat(at + uv);
                    node.uvs[i * 2 + 1] = data.getFloat(at + uv + 4);
                    if (i % 4 == 0) node.normals[i / 4] = axis(data.get(at + normal), data.get(at + normal + 1), data.get(at + normal + 2));
                }
                node.closed = closed(node, boxes.size());
                if (sheet != Sheet.WHOLE) for (int i = 1; i < node.uvs.length; i += 2) node.uvs[i] = sheet.from() + node.uvs[i] * sheet.scale();
                node.corners = new float[known.size() * 3];
                known.forEach((corner, at) -> {
                    for (int k = 0; k < 3; k++) node.corners[at + k] = corner.get(k);
                });
            }
        }
    }

    /** Finds the boxes with six sides, some thickness and no transparent pixel. */
    private boolean[] closed(Node node, int boxes) {
        var out = new boolean[node.normals.length];
        if (solid == null || node.normals.length != boxes * 6) return out;
        for (int box = 0; box < boxes; box++) {
            boolean whole = java.util.Arrays.stream(node.indices, box * 24, box * 24 + 24).distinct().count() == 8;
            for (int quad = box * 6; whole && quad < box * 6 + 6; quad++) {
                float u0 = 1, v0 = 1, u1 = 0, v1 = 0;
                for (int vertex = quad * 4; vertex < quad * 4 + 4; vertex++) {
                    u0 = Math.min(u0, node.uvs[vertex * 2]);
                    u1 = Math.max(u1, node.uvs[vertex * 2]);
                    v0 = Math.min(v0, node.uvs[vertex * 2 + 1]);
                    v1 = Math.max(v1, node.uvs[vertex * 2 + 1]);
                }
                whole = solid.test(u0, v0, u1, v1);
            }
            java.util.Arrays.fill(out, box * 6, box * 6 + 6, whole);
        }
        return out;
    }

    private static byte axis(int x, int y, int z) {
        if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 127 || x * y != 0 || y * z != 0 || x * z != 0) {
            throw new IllegalArgumentException("A box with a slanted side");
        }
        int axis = x != 0 ? 0 : y != 0 ? 1 : 2;
        return (byte) (x + y + z > 0 ? axis : axis + 3);
    }

    void render(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
        axesOf = null;
        for (var root : roots) render(root, pose, buffer, light, overlay, colour);
    }

    private void render(Node node, PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
        var part = node.part;
        if (!part.visible || node.corners == null && node.children.length == 0) return;
        // Most pieces (hair, clothes) hang from their bone without a pose of their own: nothing to push.
        boolean posed = part.x != 0 || part.y != 0 || part.z != 0 || part.xRot != 0 || part.yRot != 0 || part.zRot != 0
                || part.xScale != 1 || part.yScale != 1 || part.zScale != 1;
        if (posed) {
            pose.pushPose();
            part.translateAndRotate(pose);
        }
        if (node.corners != null && !part.skipDraw) draw(node, pose.last(), buffer, light, overlay, colour);
        for (var child : node.children) render(child, pose, buffer, light, overlay, colour);
        if (posed) pose.popPose();
    }

    private void draw(Node node, PoseStack.Pose pose, VertexConsumer buffer, int light, int overlay, int colour) {
        var corners = node.corners;
        if (moved.length < corners.length) moved = new float[corners.length];
        var out = moved;
        var v = vector;
        var matrix = pose.pose();
        for (int i = 0; i < corners.length; i += 3) {
            matrix.transformPosition(corners[i], corners[i + 1], corners[i + 2], v);
            out[i] = v.x;
            out[i + 1] = v.y;
            out[i + 2] = v.z;
        }
        if (axesOf != pose) {
            axesOf = pose;
            for (int axis = 0; axis < 3; axis++) {
                pose.transformNormal(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0, v);
                axes[axis * 3] = v.x;
                axes[axis * 3 + 1] = v.y;
                axes[axis * 3 + 2] = v.z;
            }
        }
        // The far sides of a see-through figure do show.
        boolean skip = fromCamera && colour >>> 24 == 0xFF;
        var indices = node.indices;
        var uvs = node.uvs;
        int vertex = 0;
        for (int quad = 0; quad < node.normals.length; quad++) {
            byte normal = node.normals[quad];
            int axis = normal % 3 * 3;
            float nx = axes[axis], ny = axes[axis + 1], nz = axes[axis + 2];
            if (normal >= 3) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            if (skip && node.closed[quad]) {
                int at = indices[vertex];
                if (out[at] * nx + out[at + 1] * ny + out[at + 2] * nz > BEHIND) {
                    vertex += 4;
                    continue;
                }
            }
            for (int end = vertex + 4; vertex < end; vertex++) {
                int at = indices[vertex];
                buffer.addVertex(out[at], out[at + 1], out[at + 2], colour, uvs[vertex * 2], uvs[vertex * 2 + 1], overlay, light, nx, ny, nz);
            }
        }
    }
}
