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
 */
final class BakedParts {
    /** Scratch space for the transformed corners, x y z. Models are only drawn on the render thread. */
    private float[] moved = new float[0];
    private final float[] axes = new float[9];
    private final Vector3f vector = new Vector3f();
    private final Node[] roots;

    private static final class Node {
        final ModelPart part;
        Node[] children;
        /** Distinct corners, x y z in blocks. */
        float[] corners;
        /** For each quad, its normal: the axis (0 to 2), plus 3 if it points to the negative side. */
        byte[] normals;
        /** For each vertex, its corner's offset in {@link #corners}, and its texture position. */
        int[] indices;
        float[] uvs;

        Node(ModelPart part) {
            this.part = part;
        }
    }

    BakedParts(Iterable<ModelPart> parts) {
        var found = new ArrayList<Node>();
        for (var part : parts) found.add(bake(part));
        roots = found.toArray(Node[]::new);
    }

    /** Reads the tree through the public visitor, which goes through the parts in drawing order. */
    private static Node bake(ModelPart root) {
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
    private static void read(Node node, List<ModelPart.Cube> boxes) {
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
                node.corners = new float[known.size() * 3];
                known.forEach((corner, at) -> {
                    for (int k = 0; k < 3; k++) node.corners[at + k] = corner.get(k);
                });
            }
        }
    }

    private static byte axis(int x, int y, int z) {
        if (Math.abs(x) + Math.abs(y) + Math.abs(z) != 127 || x * y != 0 || y * z != 0 || x * z != 0) {
            throw new IllegalArgumentException("A box with a slanted side");
        }
        int axis = x != 0 ? 0 : y != 0 ? 1 : 2;
        return (byte) (x + y + z > 0 ? axis : axis + 3);
    }

    void render(PoseStack pose, VertexConsumer buffer, int light, int overlay, int colour) {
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
        for (int axis = 0; axis < 3; axis++) {
            pose.transformNormal(axis == 0 ? 1 : 0, axis == 1 ? 1 : 0, axis == 2 ? 1 : 0, v);
            axes[axis * 3] = v.x;
            axes[axis * 3 + 1] = v.y;
            axes[axis * 3 + 2] = v.z;
        }
        var indices = node.indices;
        var uvs = node.uvs;
        int vertex = 0;
        for (byte normal : node.normals) {
            int axis = normal % 3 * 3;
            float nx = axes[axis], ny = axes[axis + 1], nz = axes[axis + 2];
            if (normal >= 3) {
                nx = -nx;
                ny = -ny;
                nz = -nz;
            }
            for (int end = vertex + 4; vertex < end; vertex++) {
                int at = indices[vertex];
                buffer.addVertex(out[at], out[at + 1], out[at + 2], colour, uvs[vertex * 2], uvs[vertex * 2 + 1], overlay, light, nx, ny, nz);
            }
        }
    }
}
