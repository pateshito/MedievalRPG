package rpg.medievalrpg.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.TrinketShapes.Bone;
import rpg.medievalrpg.client.TrinketShapes.Shape;
import rpg.medievalrpg.client.model.RaceModel;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.accessory.Trinkets;
import top.theillusivec4.curios.api.CuriosApi;

import java.util.ArrayList;
import java.util.List;
import java.util.function.ToIntFunction;

/**
 * The accessories a player wears, over the body of any race or over their skin. The boxes of {@link TrinketShapes} are for a person of the size of the
 * game's: what touches the body goes where that of the wearer is, and keeps its thickness. Capes fly, and what hangs from the belt swings.
 */
final class TrinketLayer<M extends HumanoidModel<AbstractClientPlayer>> extends RenderLayer<AbstractClientPlayer, M> {
    /** The head, the body and an arm of the player of the game: how wide, high and deep each is. */
    private static final float[] PERSON = {8, 8, 8, 8, 12, 4, 4, 12, 4}, SLIM = {8, 8, 8, 8, 12, 4, 3, 12, 4};
    private static final int FOLDS = 6;
    private final boolean slim;
    /** The slots with nothing but clothes on them, a bit for each. */
    private final ToIntFunction<AbstractClientPlayer> bare;

    /** An accessory that shows, the kind of slot it is in and which of those slots. */
    private record Worn(String slot, int index, Shape shape) {}

    TrinketLayer(RenderLayerParent<AbstractClientPlayer, M> parent, boolean slim, ToIntFunction<AbstractClientPlayer> bare) {
        super(parent);
        this.slim = slim;
        this.bare = bare;
    }

    /** What {@code player} shows. As everywhere in Curios, what is in a cosmetic slot goes first and the eye of each slot hides it. */
    private static List<Worn> shown(AbstractClientPlayer player) {
        var inventory = CuriosApi.getCuriosInventory(player);
        if (inventory.isEmpty()) return List.of();
        List<Worn> shown = new ArrayList<>();
        for (var entry : inventory.get().getCurios().entrySet()) {
            var handler = entry.getValue();
            var stacks = handler.getStacks();
            var cosmetic = handler.getCosmeticStacks();
            var renders = handler.getRenders();
            for (int i = 0; i < stacks.getSlots(); i++) {
                var stack = i < cosmetic.getSlots() ? cosmetic.getStackInSlot(i) : ItemStack.EMPTY;
                if (stack.isEmpty() && (i >= renders.size() || renders.get(i))) stack = stacks.getStackInSlot(i);
                if (stack.isEmpty()) continue;
                var id = BuiltInRegistries.ITEM.getKey(stack.getItem());
                var shape = id.getNamespace().equals(Medievalrpg.MODID) ? TrinketShapes.of(id.getPath()) : null;
                if (shape != null) shown.add(new Worn(entry.getKey(), i, shape));
            }
        }
        return shown;
    }

    /** Whether {@code player} shows a hat that leaves no room for a helmet nor for a crest. */
    static boolean hatted(AbstractClientPlayer player) {
        for (var worn : shown(player)) if (worn.shape.covers()) return true;
        return false;
    }

    private static boolean has(Shape shape, Bone bone) {
        for (var part : shape.parts()) if (part.bone() == bone) return true;
        return false;
    }

    @Override
    public void render(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, float swing, float intensity, float partial, float age,
                       float yaw, float pitch) {
        if (player.isInvisible() || player.isSpectator()) return;
        var shown = shown(player);
        if (shown.isEmpty()) return;
        var model = getParentModel();
        var race = model instanceof RaceModel<?> one ? one : null;
        float[] sizes = race != null ? race.sizes() : slim ? SLIM : PERSON;
        float wide = race != null ? race.width() : 1;
        int near = bare.applyAsInt(player);
        boolean helmet = (near >> EquipmentSlot.HEAD.getIndex() & 1) == 0 && !player.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
        boolean armour = (near >> EquipmentSlot.CHEST.getIndex() & 1) == 0 && !player.getItemBySlot(EquipmentSlot.CHEST).isEmpty();
        // A hat takes the place of the look of a helmet, not of that of a skin's.
        float head = helmet && race == null ? 1.1F : helmet ? 0.7F : 0.35F, chest = armour ? 1.05F : 0.3F, arm = armour ? race != null ? 0.6F : 1.05F : 0.25F;
        boolean coated = false, gloved = false;
        for (var worn : shown) {
            coated |= has(worn.shape, Bone.BODY) && worn.slot.equals("body");
            gloved |= has(worn.shape, Bone.HAND);
        }
        int overlay = LivingEntityRenderer.getOverlayCoords(player, 0);
        var brush = new Brush(buffers.getBuffer(RenderType.entityCutoutNoCull(TrinketShapes.TEXTURE)), light, overlay, age);
        for (var worn : shown) {
            boolean over = coated && !worn.slot.equals("body");
            for (var part : worn.shape.parts()) {
                pose.pushPose();
                switch (part.bone()) {
                    case HEAD -> {
                        model.head.translateAndRotate(pose);
                        brush.fit(sizes[0] / 2, 4, sizes[1], 8, sizes[2] / 2, 4, worn.shape.covers() && race != null ? 0.35F : head, true);
                        brush.draw(pose, part.boxes());
                    }
                    case BODY -> {
                        model.body.translateAndRotate(pose);
                        brush.fit(sizes[3] / 2 * wide, 4, sizes[4], 12, sizes[5] / 2, 2, chest + (over ? worn.slot.equals("necklace") ? 0.75F : 0.5F : 0), false);
                        brush.draw(pose, part.boxes());
                    }
                    case HAND, WRIST, FINGER -> {
                        // The second ring goes on the other hand, that of the bracelet.
                        boolean ring = part.bone() == Bone.FINGER;
                        for (var side : HumanoidArm.values()) {
                            if (part.bone() == Bone.WRIST && side == HumanoidArm.RIGHT || ring && (side == HumanoidArm.RIGHT) != (worn.index % 2 == 0)) continue;
                            pose.pushPose();
                            if (race != null) race.translateToForearm(side, pose);
                            else model.translateToHand(side, pose);
                            arm(brush, pose, part, sizes, side, arm + (ring && gloved ? 0.3F : 0));
                            pose.popPose();
                        }
                    }
                    case HIP -> hip(brush, pose, part, model, sizes, wide, worn.slot.equals("belt"), chest + (over ? 0.6F : 0), player, partial, age);
                    case CAPE -> {
                        if (!player.getItemBySlot(EquipmentSlot.CHEST).is(Items.ELYTRA)) {
                            float off = chest + (over ? 0.6F : 0) + (Gadgets.wears(player, Gadget.JETPACK) ? 3.4F : 0);
                            cape(brush, pose, part, model, sizes, wide, off, player, partial, age);
                        }
                    }
                }
                pose.popPose();
            }
        }
    }

    private static void arm(Brush brush, PoseStack pose, TrinketShapes.Part part, float[] sizes, HumanoidArm side, float off) {
        pose.translate((side == HumanoidArm.RIGHT ? -1 : 1) / 16F, 10 / 16F, 0);
        if (side == HumanoidArm.LEFT) pose.scale(-1, 1, 1);
        pose.translate(0, -10 * sizes[7] / 12 / 16, 0);
        brush.fit(sizes[6] / 2, 2, sizes[7], 12, sizes[8] / 2, 2, off, false);
        brush.draw(pose, part.boxes());
    }

    /** In front of a hip, the charms on the right one. It goes with that leg and still swings a little when nobody moves. */
    private static void hip(Brush brush, PoseStack pose, TrinketShapes.Part part, HumanoidModel<?> model, float[] sizes, float wide, boolean left, float off,
                            AbstractClientPlayer player, float partial, float age) {
        model.body.translateAndRotate(pose);
        float side = left ? 1 : -1;
        pose.translate(side * 2.5F * sizes[3] / 8 * wide / 16, 11F * sizes[4] / 12 / 16, (-sizes[5] / 2 - off - 1.1F) / 16);
        var leg = left ? model.leftLeg : model.rightLeg;
        float forward = Math.min(0, leg.xRot - model.body.xRot) * 0.85F;
        float speed = Math.min(1, player.walkAnimation.speed(partial));
        pose.mulPose(Axis.XP.rotation(Math.max(-1.6F, forward) - 0.05F - 0.04F * Mth.sin(age * 0.07F + side)));
        pose.mulPose(Axis.ZP.rotation(0.05F * Mth.sin(age * 0.09F + side) + 0.22F * speed * Mth.sin(player.walkAnimation.position(partial) * 0.66F + side)));
        brush.fit(1, 1, 1, 1, 1, 1, 0, false);
        brush.draw(pose, part.boxes());
    }

    /** It lags behind its wearer like the capes of the game, but it is cloth: the wind goes down its folds. Whoever glides has it open over the back. */
    private static void cape(Brush brush, PoseStack pose, TrinketShapes.Part part, HumanoidModel<?> model, float[] sizes, float wide, float off,
                             AbstractClientPlayer player, float partial, float age) {
        double x = Mth.lerp(partial, player.xCloakO, player.xCloak) - Mth.lerp(partial, player.xo, player.getX());
        double y = Mth.lerp(partial, player.yCloakO, player.yCloak) - Mth.lerp(partial, player.yo, player.getY());
        double z = Mth.lerp(partial, player.zCloakO, player.zCloak) - Mth.lerp(partial, player.zo, player.getZ());
        float facing = Mth.rotLerp(partial, player.yBodyRotO, player.yBodyRot) * Mth.DEG_TO_RAD;
        double sin = Mth.sin(facing), cos = -Mth.cos(facing);
        float lift = Mth.clamp((float) y * 10, -6, 32), back = Mth.clamp((float) (x * sin + z * cos) * 100, 0, 110), side = Mth.clamp((float) (x * cos - z * sin) * 100, -20, 20);
        boolean glides = TrinketClient.glides(player, Trinkets.worn(player));
        float moving = Math.min(1, back / 60 + player.walkAnimation.speed(partial) * 0.5F);
        float open = (5 + back / 2 + Math.max(0, lift)) * Mth.DEG_TO_RAD, flutter = 0.05F + 0.13F * moving;
        if (glides) {
            open = 1.45F;
            flutter = 0.16F;
        } else if (player.isVisuallySwimming()) open = 0.12F;
        model.body.translateAndRotate(pose);
        pose.translate(0, 0, (sizes[5] / 2 + off + 0.15F) / 16);
        if (!glides) pose.mulPose(Axis.ZP.rotationDegrees(side / 2));
        float width = sizes[3] / 8 * wide * (glides ? 1.9F : 1);
        pose.scale(width, sizes[4] / 12, 1);
        // Where each fold ends, and how much it leans.
        float[] down = new float[FOLDS + 1], out = new float[FOLDS + 1];
        for (int i = 0; i < FOLDS; i++) {
            float far = (i + 1F) / FOLDS, lean = open * (0.75F + 0.35F * far) + flutter * far * Mth.sin(age * (0.09F + 0.35F * moving + (glides ? 0.3F : 0)) - i * 0.95F);
            lean = Mth.clamp(lean, 0.02F, 2.2F);
            down[i + 1] = down[i] + Mth.cos(lean) / FOLDS;
            out[i + 1] = out[i] + Mth.sin(lean) / FOLDS;
        }
        brush.fold(pose, part.boxes(), down, out);
    }

    /** What the hand in front of the camera wears. The pose must be that of the shoulders, as the game leaves it. */
    static void hand(PoseStack pose, MultiBufferSource buffers, int light, AbstractClientPlayer player, HumanoidModel<AbstractClientPlayer> model, boolean slim, boolean right) {
        var shown = shown(player);
        if (shown.isEmpty()) return;
        var side = right ? HumanoidArm.RIGHT : HumanoidArm.LEFT;
        var race = model instanceof RaceModel<?> one ? one : null;
        float[] sizes = race != null ? race.sizes() : slim ? SLIM : PERSON;
        boolean gloved = false;
        for (var worn : shown) gloved |= has(worn.shape, Bone.HAND);
        var brush = new Brush(buffers.getBuffer(RenderType.entityCutoutNoCull(TrinketShapes.TEXTURE)), light, OverlayTexture.NO_OVERLAY, player.tickCount);
        for (var worn : shown) for (var part : worn.shape.parts()) {
            boolean here = switch (part.bone()) {
                case HAND -> true;
                case WRIST -> !right;
                case FINGER -> right == (worn.index % 2 == 0);
                default -> false;
            };
            if (!here) continue;
            pose.pushPose();
            if (race != null) race.translateToForearm(side, pose);
            else model.translateToHand(side, pose);
            arm(brush, pose, part, sizes, side, 0.27F + (part.bone() == Bone.FINGER && gloved ? 0.3F : 0));
            pose.popPose();
        }
    }

    /** Draws boxes, moving their corners from the surface of a person to that of the wearer. */
    private static final class Brush {
        private final VertexConsumer buffer;
        private final int light, overlay, glow;
        private float x = 1, x0 = 1, y = 1, y0 = 1, z = 1, z0 = 1, off;
        private boolean head;

        Brush(VertexConsumer buffer, int light, int overlay, float age) {
            this.buffer = buffer;
            this.light = light;
            this.overlay = overlay;
            int bright = Math.round(255 * (0.86F + 0.14F * Mth.sin(age * 0.12F)));
            glow = 0xFF000000 | bright << 16 | bright << 8 | bright;
        }

        /** Half the width, the height and half the depth of the wearer, each followed by that of a person, and how far from it things are worn. */
        void fit(float x, float x0, float y, float y0, float z, float z0, float off, boolean head) {
            this.x = x;
            this.x0 = x0;
            this.y = y;
            this.y0 = y0;
            this.z = z;
            this.z0 = z0;
            this.off = off;
            this.head = head;
        }

        private float across(float at, float mine, float theirs) {
            float in = Mth.clamp(at, -theirs, theirs);
            return in * mine / theirs + at - in + in / theirs * off;
        }

        private float along(float at) {
            if (head) return at < -y0 ? at + y0 - y - off : at * y / y0 - (at < -y0 / 2 ? off * (at / -y0 * 2 - 1) : 0);
            return at < 0 ? at - off : at > y0 ? at - y0 + y : at * y / y0;
        }

        void draw(PoseStack pose, List<TrinketShapes.Box> boxes) {
            var last = pose.last();
            for (var box : boxes) for (int side = 0; side < box.sides().length; side++) {
                float[] corners = box.sides()[side];
                var normal = box.normals()[side];
                for (int i = 0; i < 20; i += 5) {
                    put(last, box, across(corners[i], x, x0), along(corners[i + 1]), across(corners[i + 2], z, z0), corners[i + 3], corners[i + 4], normal.x, normal.y, normal.z);
                }
            }
        }

        private void put(PoseStack.Pose last, TrinketShapes.Box box, float x, float y, float z, float u, float v, float nx, float ny, float nz) {
            buffer.addVertex(last, x / 16, y / 16, z / 16).setColor(box.glows() ? glow : -1).setUv(u, v).setOverlay(overlay).setLight(box.glows() ? LightTexture.FULL_BRIGHT : light)
                    .setNormal(last, nx, ny, nz);
        }

        /** Boxes that are a sheet of cloth from y 0 down, bent: each fold ends {@code down} and {@code out} of the length of the sheet from its top. */
        void fold(PoseStack pose, List<TrinketShapes.Box> boxes, float[] down, float[] out) {
            var last = pose.last();
            for (var box : boxes) {
                float long_ = box.sides()[2][11];
                for (int side = 2; side < box.sides().length; side++) {
                    float[] c = box.sides()[side];
                    for (int i = 0; i + 1 < down.length; i++) {
                        float from = (float) i / (down.length - 1), to = (i + 1F) / (down.length - 1);
                        float leanY = down[i + 1] - down[i], leanZ = out[i + 1] - out[i], length = Mth.sqrt(leanY * leanY + leanZ * leanZ);
                        leanY /= length;
                        leanZ /= length;
                        var normal = box.normals()[side];
                        // Of the four corners, those above are 0 and 1, and 3 and 2 are under them.
                        for (int corner = 0; corner < 4; corner++) {
                            int above = corner == 0 || corner == 3 ? 0 : 5, at = corner < 2 ? i : i + 1;
                            float v = Mth.lerp(corner < 2 ? from : to, c[above + 4], c[above == 0 ? 19 : 14]);
                            put(last, box, c[above], long_ * down[at] - c[above + 2] * leanZ, long_ * out[at] + c[above + 2] * leanY, c[above + 3], v,
                                    normal.x, -normal.z * leanZ, normal.z * leanY);
                        }
                    }
                }
            }
        }
    }
}
