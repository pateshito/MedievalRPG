package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import rpg.medievalrpg.player.character.CharacterAppearance;

import javax.imageio.ImageIO;
import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Development aid: draws the race models in motion to image sheets, without starting the game. */
public final class MotionPreview {
    private MotionPreview() {}

    static final int SIZE = Integer.getInteger("preview.scale", 1), CELL_W = 110 * SIZE, CELL_H = 150 * SIZE;

    /** Collects the quads a model draws. */
    static final class Quads implements VertexConsumer {
        final List<float[]> vertices = new ArrayList<>();
        BufferedImage skin;

        @Override
        public void addVertex(float x, float y, float z, int colour, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            vertices.add(new float[]{x, y, z, u, v, nx, ny, nz});
        }

        @Override public VertexConsumer addVertex(float x, float y, float z) { throw new UnsupportedOperationException(); }
        @Override public VertexConsumer setColor(int r, int g, int b, int a) { return this; }
        @Override public VertexConsumer setUv(float u, float v) { return this; }
        @Override public VertexConsumer setUv1(int u, int v) { return this; }
        @Override public VertexConsumer setUv2(int u, int v) { return this; }
        @Override public VertexConsumer setNormal(float x, float y, float z) { return this; }
    }

    /** The skin of a look, painted as the game does. */
    static BufferedImage skin(String key, CharacterAppearance look) throws IOException {
        String path = "/assets/medievalrpg/textures/entity/race/" + key;
        var sheets = new BufferedImage[4];
        String[] names = {"_base", "_mask", "_face", "_face_mask"};
        for (int i = 0; i < 4; i++) sheets[i] = ImageIO.read(MotionPreview.class.getResource(path + names[i] + ".png"));
        int w = sheets[0].getWidth(), h = sheets[0].getHeight();
        int[] texels = sheets[0].getRGB(0, 0, w, h, null, 0, w), masks = sheets[1].getRGB(0, 0, w, h, null, 0, w);
        int[] channels = RaceTextures.channels(key, look), stamps = Looks.stamps(key, look), face = RaceModelLayers.FACES.get(key);
        for (int kind = 0; kind < stamps.length; kind++) {
            for (int j = 0; j < face[3]; j++) {
                for (int i = 0; i < face[2]; i++) {
                    int sx = stamps[kind] * face[2] + i, sy = kind * face[3] + j;
                    int texel = sheets[2].getRGB(sx, sy);
                    if (texel >>> 24 == 0) continue;
                    texels[(face[1] + j) * w + face[0] + i] = texel;
                    masks[(face[1] + j) * w + face[0] + i] = sheets[3].getRGB(sx, sy);
                }
            }
        }
        for (int i = 0; i < texels.length; i++) {
            int channel = masks[i] >> 16 & 0xFF;
            if (masks[i] >>> 24 == 0 || channel == 0 || channel >= channels.length) continue;
            float f = (masks[i] >> 8 & 0xFF) / 128F;
            int c = channels[channel];
            texels[i] = 0xFF000000 | Math.min(255, Math.round((c >> 16 & 0xFF) * f)) << 16
                    | Math.min(255, Math.round((c >> 8 & 0xFF) * f)) << 8 | Math.min(255, Math.round((c & 0xFF) * f));
        }
        var out = new BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB);
        out.setRGB(0, 0, w, h, texels, 0, w);
        return out;
    }

    /** Draws the model as it is posed, turned by {@code yaw} degrees, on a cell of the sheet. */
    static void draw(RaceModel<?> model, BufferedImage skin, BufferedImage sheet, int left, int top, float yaw, boolean sword, float zoom) {
        var quads = new Quads();
        var pose = new PoseStack();
        pose.mulPose(Axis.XP.rotationDegrees(8));
        pose.mulPose(Axis.YP.rotationDegrees(yaw));
        model.renderToBuffer(pose, quads, 0, 0, -1);
        int body = quads.vertices.size();
        if (sword) {
            var arm = new PoseStack();
            arm.mulPose(Axis.XP.rotationDegrees(8));
            arm.mulPose(Axis.YP.rotationDegrees(yaw));
            model.translateToHand(HumanoidArm.RIGHT, arm);
            // The grip and blade of a handheld item: forward and up from the fist.
            arm.translate(-1 / 16F, 10 / 16F, -2 / 16F);
            arm.mulPose(Axis.XP.rotationDegrees(-10));
            var blade = new ModelPart(List.of(new ModelPart.Cube(0, 0, -.5F, -1, -15, 1, 2, 18, 0, 0, 0, false, 64, 64,
                    java.util.EnumSet.allOf(net.minecraft.core.Direction.class))), java.util.Map.of());
            blade.render(arm, quads, 0, 0);
        }
        var depth = new float[CELL_W * CELL_H];
        Arrays.fill(depth, Float.MAX_VALUE);
        float scale = 16 * zoom * SIZE, floor = CELL_H - 14;
        for (int q = 0; q + 3 < quads.vertices.size(); q += 4) {
            var v = quads.vertices;
            float[] n = v.get(q);
            float light = .62F + .38F * Math.max(0, -n[6] * .75F - n[7] * .5F + n[5] * -.3F);
            for (int[] t : new int[][]{{0, 1, 2}, {0, 2, 3}}) {
                triangle(v.get(q + t[0]), v.get(q + t[1]), v.get(q + t[2]), q >= body ? null : skin, light, sheet, depth, left, top, scale, floor);
            }
        }
    }

    private static void triangle(float[] a, float[] b, float[] c, BufferedImage skin, float light, BufferedImage sheet, float[] depth,
                                 int left, int top, float scale, float floor) {
        float ax = CELL_W / 2F + a[0] * scale, ay = floor + (a[1] - 1.5F) * scale;
        float bx = CELL_W / 2F + b[0] * scale, by = floor + (b[1] - 1.5F) * scale;
        float cx = CELL_W / 2F + c[0] * scale, cy = floor + (c[1] - 1.5F) * scale;
        float area = (bx - ax) * (cy - ay) - (by - ay) * (cx - ax);
        if (Math.abs(area) < 1e-4) return;
        int x0 = Math.max(0, (int) Math.min(ax, Math.min(bx, cx))), x1 = Math.min(CELL_W - 1, (int) Math.max(ax, Math.max(bx, cx)) + 1);
        int y0 = Math.max(0, (int) Math.min(ay, Math.min(by, cy))), y1 = Math.min(CELL_H - 1, (int) Math.max(ay, Math.max(by, cy)) + 1);
        for (int y = y0; y <= y1; y++) {
            for (int x = x0; x <= x1; x++) {
                float px = x + .5F, py = y + .5F;
                float wb = ((px - ax) * (cy - ay) - (py - ay) * (cx - ax)) / area, wc = ((bx - ax) * (py - ay) - (by - ay) * (px - ax)) / area;
                float wa = 1 - wb - wc;
                if (wa < 0 || wb < 0 || wc < 0) continue;
                float z = wa * a[2] + wb * b[2] + wc * c[2];
                if (z >= depth[y * CELL_W + x]) continue;
                int texel = 0xFFB9C4D4;
                if (skin != null) {
                    int u = Math.clamp((int) ((wa * a[3] + wb * b[3] + wc * c[3]) * skin.getWidth()), 0, skin.getWidth() - 1);
                    int v = Math.clamp((int) ((wa * a[4] + wb * b[4] + wc * c[4]) * skin.getHeight()), 0, skin.getHeight() - 1);
                    texel = skin.getRGB(u, v);
                    if (texel >>> 24 < 26) continue;
                }
                depth[y * CELL_W + x] = z;
                sheet.setRGB(left + x, top + y, 0xFF000000 | (int) ((texel >> 16 & 0xFF) * light) << 16
                        | (int) ((texel >> 8 & 0xFF) * light) << 8 | (int) ((texel & 0xFF) * light));
            }
        }
    }

    static BufferedImage sheet(int columns, int rows) {
        var sheet = new BufferedImage(columns * CELL_W, rows * CELL_H, BufferedImage.TYPE_INT_RGB);
        var g = sheet.createGraphics();
        for (int y = 0; y < rows; y++) {
            for (int x = 0; x < columns; x++) {
                g.setColor(new Color((x + y) % 2 == 0 ? 0x6E7F70 : 0x687969));
                g.fillRect(x * CELL_W, y * CELL_H, CELL_W, CELL_H);
                g.setColor(new Color(0x4B5A4D));
                g.fillRect(x * CELL_W, (y + 1) * CELL_H - 14, CELL_W, 14);
            }
        }
        g.dispose();
        return sheet;
    }

    static RaceModel<LivingEntity> model(String key) {
        return new RaceModel<>(RaceModelLayers.create(key).bakeRoot(), key);
    }

    /** Someone acting out a scene, half a tick at a time. */
    static final class Scene {
        final RaceModel<LivingEntity> model;
        final BufferedImage skin;
        final CharacterAppearance look;
        final int outfit;
        final Actor actor = new Actor();
        final MotionState state = new MotionState();

        Scene(String key, int outfit) throws IOException {
            model = model(key);
            look = CharacterAppearance.DEFAULT.withFemale(key.endsWith("_female"));
            skin = skin(key, look);
            this.outfit = outfit;
            model.setLook(look, outfit);
            model.young = false;
            step(0);
        }

        /** The game's own walk cycle for someone moving at {@code speed} blocks a tick. */
        Scene going(float speed, boolean sprint) {
            actor.speed = speed;
            actor.intensity = Math.min(1, speed * 4);
            actor.sprinting = sprint;
            return this;
        }

        Scene step(float ticks) {
            for (float left = ticks; left > 0; left -= .5F) {
                actor.ticks += .5F;
                actor.swing += actor.intensity * .5F;
                if (actor.swinging && (actor.ticks % 1) == 0 && ++actor.swingTime >= 6) {
                    actor.swinging = false;
                    actor.swingTime = 0;
                }
                if (actor.use != Actor.Use.NONE) actor.useTicks += .5F;
                model.pose(actor, state);
            }
            if (ticks == 0) model.pose(actor, state);
            return this;
        }

        Scene swing() {
            actor.swinging = true;
            actor.swingTime = 0;
            return this;
        }

        void draw(BufferedImage sheet, int column, int row, float yaw) {
            MotionPreview.draw(model, skin, sheet, column * CELL_W, row * CELL_H, yaw, actor.main == Actor.Hold.BLADE || actor.main == Actor.Hold.AXE
                    || actor.main == Actor.Hold.PICK, 3.2F);
        }
    }

    static final String[] RACES = {"human", "elf", "dark_elf", "dwarf", "goblin", "orc", "giant", "beastfolk", "troll", "gnome", "undead", "ratman", "lizardman", "demon"};

    private static void gaits(File folder, String sex) throws IOException {
        var sheet = sheet(12, RACES.length);
        for (int r = 0; r < RACES.length; r++) {
            for (int c = 0; c < 12; c++) {
                boolean run = c >= 6;
                var scene = new Scene(RACES[r] + "_" + sex, 0).going(run ? .28F : .216F, run).step(40);
                float target = Mth.TWO_PI * (Mth.floor(scene.state.phase / Mth.TWO_PI) + 1) + (c % 6) / 6F * Mth.TWO_PI;
                while (scene.state.phase < target) scene.step(.5F);
                scene.draw(sheet, c, r, 60);
            }
        }
        ImageIO.write(sheet, "png", new File(folder, "gait_" + sex + ".png"));
    }

    private static void front(File folder) throws IOException {
        var sheet = sheet(2 * RACES.length, 4);
        for (int i = 0; i < 2 * RACES.length; i++) {
            String key = RACES[i / 2] + (i % 2 == 0 ? "_male" : "_female");
            var stand = new Scene(key, 0);
            stand.actor.seed = 7;
            stand.step(60).draw(sheet, i, 0, 20);
            var walk = new Scene(key, 0).going(.216F, false).step(43);
            walk.draw(sheet, i, 1, 10);
            walk.step(4).draw(sheet, i, 2, 10);
            new Scene(key, 0).going(.28F, true).step(43).draw(sheet, i, 3, 10);
        }
        ImageIO.write(sheet, "png", new File(folder, "front.png"));
    }

    /** Every move, three quarters from the front, at six moments. */
    private static void moves(File folder, String key, float yaw) throws IOException {
        var all = Move.values();
        int perRow = 2, frames = 6;
        var sheet = sheet(perRow * frames, (all.length + 1) / perRow);
        var g = sheet.createGraphics();
        for (int m = 0; m < all.length; m++) {
            for (int f = 0; f < frames; f++) {
                var scene = new Scene(key, 0);
                scene.actor.main = m <= Move.CHOP.ordinal() || m == Move.TINKER.ordinal() ? Actor.Hold.BLADE : all[m].loop && all[m] != Move.POUND ? Actor.Hold.PICK : Actor.Hold.NONE;
                scene.step(20);
                scene.state.strike = all[m];
                scene.state.strikeTicks = 40;
                scene.state.strikeAge = 40 * (all[m].loop ? f / 6F : new float[]{.15F, .26F, .36F, .52F, .72F, .88F}[f]) - .5F;
                scene.step(.5F);
                scene.draw(sheet, m % perRow * frames + f, m / perRow, yaw);
            }
            g.setColor(Color.WHITE);
            g.drawString(all[m].name(), m % perRow * frames * CELL_W + 4, m / perRow * CELL_H + 12);
        }
        ImageIO.write(sheet, "png", new File(folder, "moves.png"));
    }

    private static void idles(File folder) throws IOException {
        var all = Gesture.values();
        var sheet = sheet(9, 4);
        var g = sheet.createGraphics();
        g.setColor(Color.WHITE);
        for (int i = 0; i < all.length; i++) {
            String key = RACES[i % RACES.length] + (i % 2 == 0 ? "_male" : "_female");
            for (var style : MotionStyle.values()) {
                if (Arrays.asList(style.gestures).contains(all[i])) key = style.name().toLowerCase(java.util.Locale.ROOT);
            }
            var scene = new Scene(key, 0);
            scene.model.previewGesture(all[i], scene.actor, scene.state);
            scene.draw(sheet, i % 9, i / 9 * 2, 25);
            scene.draw(sheet, i % 9, i / 9 * 2 + 1, 90);
            g.drawString(all[i].name(), i % 9 * CELL_W + 4, i / 9 * 2 * CELL_H + 12);
        }
        ImageIO.write(sheet, "png", new File(folder, "gestures.png"));
    }

    private static void rest(File folder) throws IOException {
        var sheet = sheet(2 * RACES.length, 8);
        for (int i = 0; i < 2 * RACES.length; i++) {
            String key = RACES[i / 2] + (i % 2 == 0 ? "_male" : "_female");
            var up = new Scene(key, 0);
            up.actor.grounded = false;
            up.actor.rise = .33F;
            up.step(6).draw(sheet, i, 0, 60);
            up.actor.rise = -.5F;
            up.step(8).draw(sheet, i, 1, 60);
            up.actor.grounded = true;
            up.actor.rise = 0;
            up.step(1.5F).draw(sheet, i, 2, 60);
            var sneak = new Scene(key, 0).going(.065F, false);
            sneak.actor.crouching = true;
            sneak.step(30).draw(sheet, i, 3, 60);
            var bow = new Scene(key, 3);
            bow.actor.main = Actor.Hold.ITEM;
            bow.actor.use = Actor.Use.BOW;
            bow.step(30).draw(sheet, i, 4, 40);
            var climb = new Scene(key, 0);
            climb.actor.climbing = true;
            climb.actor.grounded = false;
            climb.actor.rise = .118F;
            climb.step(21).draw(sheet, i, 5, 120);
            var block = new Scene(key, 2);
            block.actor.main = Actor.Hold.BLADE;
            block.actor.off = Actor.Hold.SHIELD;
            block.actor.use = Actor.Use.BLOCK;
            block.actor.useOff = true;
            block.step(20).draw(sheet, i, 6, 40);
            var ride = new Scene(key, 0);
            if (i % 2 == 0) {
                ride.actor.riding = true;
                ride.model.riding = true;
            } else {
                ride.actor.swim = 1;
                ride.actor.wet = true;
            }
            ride.step(20).draw(sheet, i, 7, 60);
        }
        ImageIO.write(sheet, "png", new File(folder, "other.png"));
    }

    private static void close(File folder) throws IOException {
        var sheet = sheet(6, 2);
        for (int i = 0; i < 3; i++) {
            var bow = new Scene(new String[]{"elf_female", "goblin_male", "orc_male"}[i], 3);
            bow.actor.main = Actor.Hold.ITEM;
            bow.actor.use = Actor.Use.BOW;
            bow.step(30).draw(sheet, i * 2, 0, 0);
            bow.draw(sheet, i * 2 + 1, 0, -50);
        }
        var goblin = new Scene("goblin_male", 0).going(.28F, true).step(40);
        goblin.draw(sheet, 0, 1, 0);
        goblin.step(2).draw(sheet, 1, 1, 0);
        for (int i = 0; i < 4; i++) {
            var scene = new Scene(new String[]{"human_female", "orc_male", "elf_male", "human_male"}[i], 0);
            scene.model.previewGesture(new Gesture[]{Gesture.STRETCH, Gesture.CROSS_ARMS, Gesture.HAND_ON_HEART, Gesture.HANDS_ON_HIPS}[i], scene.actor, scene.state);
            scene.draw(sheet, i + 2, 1, 15);
        }
        ImageIO.write(sheet, "png", new File(folder, "close.png"));
    }

    public static void main(String[] args) throws IOException {
        var folder = new File(args[0]);
        folder.mkdirs();
        String only = args.length > 1 ? args[1] : "gaits,front,moves,idles,other";
        if (only.contains("gaits")) {
            gaits(folder, "male");
            gaits(folder, "female");
        }
        if (only.contains("front")) front(folder);
        if (only.contains("moves")) moves(folder, args.length > 2 ? args[2] : "human_male", 40);
        if (only.contains("idles")) idles(folder);
        if (only.contains("close")) close(folder);
        if (only.contains("other")) rest(folder);
    }
}
