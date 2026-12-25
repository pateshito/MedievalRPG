package rpg.medievalrpg.client.model;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.wardrobe.Outfit;
import rpg.medievalrpg.player.wardrobe.Part;
import rpg.medievalrpg.player.wardrobe.Wardrobe;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Armour as a look: every class wears each piece in its own way, over its clothes, with the surface and the colours of the
 * armour. tools/armor_looks.py writes the boxes, for a human body, and the tones; here they are fitted to each race and
 * painted. Armour of other mods takes its colours from its icon.
 */
public final class ArmorLooks {
    private static final String DATA = "/assets/medievalrpg/armor_looks.json";
    private static final int BONE = 0xD8CDB0;
    private static final float TOE_TOP = 9.78F, TOE_TIP = 3.82F;
    /** For the armour the player has: its place among the classes, surface and colours (metal, trim, leather and gem). */
    public record Worn(String job, EquipmentSlot slot, String kind, List<Integer> palette, boolean keeps, boolean closed) {}

    private enum Bone { HEAD, BODY, ARM, FORE, LEG, SHIN }

    private record Box(String bone, float[] at, float[] size, int[] texels, int u, int v, @Nullable String side, float @Nullable [] turn,
                       float @Nullable [] pivot, boolean face) {}

    private record Piece(boolean keeps, boolean closed, List<Box> boxes) {}

    private record Shape(String race, String job, EquipmentSlot slot, String kind) {}

    /** One part per bone, and side for the limbs: the right one first. */
    private record Fitted(Map<Bone, ModelPart> right, Map<Bone, ModelPart> left) {}

    private record Sheet(int width, int height, int[] pixels) {}

    private static Map<String, Map<EquipmentSlot, Piece>> looks;
    private static final Map<String, Map<EquipmentSlot, List<Box>>> ORNAMENTS = new HashMap<>();
    private static final Map<String, List<Integer>> PALETTES = new HashMap<>();
    private static final Map<String, String> KINDS = new HashMap<>();
    private static final Map<Shape, Fitted> FITTED = new HashMap<>();
    private static final Map<String, Worn> WORN = new HashMap<>();
    private static final Map<String, ItemStack> HELD = new HashMap<>(), SHINING = new HashMap<>();
    private static final Map<String, Sheet> SHEETS = new HashMap<>();
    private static final ArrayDeque<ResourceLocation> FREE = new ArrayDeque<>();
    private static int named;
    private static final RaceTextureCache MADE = new RaceTextureCache(texture -> {
        Minecraft.getInstance().getTextureManager().release(texture);
        FREE.add(texture);
    });

    private ArmorLooks() {}

    public static void trimCache() {
        MADE.trim(System.nanoTime());
    }

    public static void clearCache() {
        MADE.clear();
    }

    /** The resource packs changed: tones and icons are read again. */
    public static void reload() {
        MADE.clear();
        SHEETS.clear();
        FITTED.clear();
        WORN.clear();
    }

    /** An outfit on trial in the wardrobe: only for the figure drawn next. */
    private record Tried(int entity, Outfit outfit) {}

    @Nullable
    private static Tried tried;

    /** Until it is called with a null {@code outfit}, {@code entity} shows it instead of its own. */
    public static void tryOn(int entity, @Nullable Outfit outfit) {
        tried = outfit == null ? null : new Tried(entity, outfit);
    }

    /** What the player {@code entity} shows on {@code slot} over the clothes of their class, or null. */
    @Nullable
    public static Worn shown(int entity, EquipmentSlot slot) {
        var look = RaceLooks.look(entity).orElse(null);
        if (look == null) return null;
        var part = Part.of(slot);
        var outfit = tried != null && tried.entity() == entity ? tried.outfit() : look.outfit();
        String key = outfit.look(part);
        // A hidden piece is only seen while another look is on trial there.
        if (key.isEmpty() || look.hides(slot) && key.equals(look.outfit().look(part))) return null;
        var worn = worn(look.archetype() == null ? "" : look.archetype().getPath(), slot, key);
        var dye = outfit.dye(part);
        if (worn == null || dye.equals(Outfit.Dye.NONE)) return worn;
        var palette = new ArrayList<>(worn.palette());
        if (dye.plates() != Outfit.Dye.NATURAL) palette.set(0, dye.plates());
        if (dye.trims() != Outfit.Dye.NATURAL) palette.set(1, dye.trims());
        return new Worn(worn.job(), slot, worn.kind(), palette, worn.keeps(), worn.closed());
    }

    /** What is seen in a hand of {@code holder} that holds {@code real}. */
    public static ItemStack held(LivingEntity holder, ItemStack real) {
        if (!(holder instanceof Player) || real.isEmpty()) return real;
        var look = RaceLooks.look(holder.getId()).orElse(null);
        if (look == null) return real;
        var outfit = tried != null && tried.entity() == holder.getId() ? tried.outfit() : look.outfit();
        if (outfit.looks().isEmpty()) return real;
        var part = Part.of(real);
        if (part == null || !part.weapon() || outfit.look(part).isEmpty()) return real;
        var shown = (real.hasFoil() ? SHINING : HELD).computeIfAbsent(outfit.look(part), key -> Wardrobe.disguise(key, real.hasFoil()));
        return shown.isEmpty() ? real : shown;
    }

    /** What only {@code name}, somebody of the main story, wears on {@code slot}, or null. */
    @Nullable
    public static Worn figure(String name, EquipmentSlot slot) {
        load();
        var look = looks.get(name);
        var palette = PALETTES.get(name);
        if (look == null || palette == null) return null;
        var piece = look.get(slot);
        return new Worn(name, slot, name, palette, piece.keeps(), piece.closed());
    }

    /** How the look called {@code key} is worn by {@code archetype}, or null if it has none. */
    @Nullable
    public static Worn worn(String archetype, EquipmentSlot slot, String key) {
        load();
        String job = looks.containsKey(archetype) ? archetype : "warrior";
        String name = job + " " + slot.getName() + " " + key;
        var known = WORN.get(name);
        if (known != null) return known;
        var item = Wardrobe.item(key).orElse(null);
        if (item == null) return null;
        String kind = item.getMaterial().unwrapKey().map(material -> KINDS.get(material.location().toString())).orElse(null);
        var palette = kind == null ? icon(item) : PALETTES.get(kind);
        var prey = Wardrobe.prey(key).orElse(null);
        if (prey != null) palette = List.of(mix(palette.get(0), prey.color(), .45F), palette.get(1), palette.get(2), prey.color());
        var worn = new Worn(job, slot, kind == null ? "plain" : kind, palette, looks.get(job).get(slot).keeps(), looks.get(job).get(slot).closed());
        WORN.put(name, worn);
        return worn;
    }

    // Colours --------------------------------------------------------------------------------------------------------

    /** The colours of an armour the mod does not know, out of its icon: the usual one, the lightest and the liveliest. */
    public static List<Integer> icon(ArmorItem item) {
        var plain = PALETTES.get("plain");
        var image = Minecraft.getInstance().getItemRenderer().getItemModelShaper().getItemModel(item).getParticleIcon().contents().getOriginalImage();
        var found = new ArrayList<Integer>();
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                int texel = image.getPixelRGBA(x, y);
                if (texel >>> 24 > 200) found.add((texel & 0xFF) << 16 | texel & 0xFF00 | texel >> 16 & 0xFF);
            }
        }
        if (found.size() < 8) return plain;
        found.sort(java.util.Comparator.comparingInt(ArmorLooks::light));
        int size = found.size();
        int liveliest = found.stream().max(java.util.Comparator.comparingInt(ArmorLooks::life)).orElseThrow();
        return List.of(mean(found.subList(size / 3, size * 5 / 6)), mean(found.subList(size * 5 / 6, size)), plain.get(2),
                life(liveliest) > 60 ? liveliest : plain.get(3));
    }

    private static int light(int rgb) {
        return (rgb >> 16 & 0xFF) * 3 + (rgb >> 8 & 0xFF) * 6 + (rgb & 0xFF);
    }

    private static int life(int rgb) {
        int r = rgb >> 16 & 0xFF, g = rgb >> 8 & 0xFF, b = rgb & 0xFF;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    private static int mean(List<Integer> colours) {
        long r = 0, g = 0, b = 0;
        for (int each : colours) {
            r += each >> 16 & 0xFF;
            g += each >> 8 & 0xFF;
            b += each & 0xFF;
        }
        int n = Math.max(1, colours.size());
        return (int) (r / n) << 16 | (int) (g / n) << 8 | (int) (b / n);
    }

    private static int mix(int a, int b, float t) {
        int out = 0;
        for (int shift = 0; shift <= 16; shift += 8) out |= Math.round(Mth.lerp(t, a >> shift & 0xFF, b >> shift & 0xFF)) << shift;
        return out;
    }

    /** {@code rgb} in a tone from 0, almost black, to 1, almost white; .55 is the colour itself. */
    static int toned(int rgb, float tone) {
        return tone < .55F ? mix(0x120C14, rgb, .18F + .82F * tone / .55F) : mix(rgb, 0xFFFBF0, (tone - .55F) * 1.15F);
    }

    /** The texture of {@code worn} with the cloth dyed in {@code cloth}. */
    public static ResourceLocation texture(Worn worn, int cloth) {
        String id = worn.kind() + worn.palette() + cloth;
        var made = MADE.get(id, System.nanoTime());
        if (made != null) return made;
        var sheet = SHEETS.computeIfAbsent(worn.kind(), ArmorLooks::read);
        if (sheet.width() == 0) return RaceTextures.MISSING;
        int[] colours = {worn.palette().get(0), worn.palette().get(1), cloth, worn.palette().get(2), worn.palette().get(3), BONE};
        var image = new NativeImage(sheet.width(), sheet.height(), true);
        for (int y = 0; y < sheet.height(); y++) {
            for (int x = 0; x < sheet.width(); x++) {
                int texel = sheet.pixels()[y * sheet.width() + x];
                if (texel >>> 24 == 0) continue;
                int rgb = toned(colours[Math.min(colours.length - 1, (texel >> 8 & 0xFF) / 40)], (texel & 0xFF) / 255F);
                image.setPixelRGBA(x, y, 0xFF000000 | (rgb & 0xFF) << 16 | rgb & 0xFF00 | rgb >> 16 & 0xFF);
            }
        }
        var location = FREE.isEmpty() ? ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dynamic/looks/" + named++) : FREE.poll();
        Minecraft.getInstance().getTextureManager().register(location, new DynamicTexture(image));
        MADE.put(id, location, System.nanoTime());
        return location;
    }

    /** The dye of the clothes of {@code look}. */
    public static int cloth(String race, CharacterAppearance look) {
        return Looks.colour(race, look, CharacterAppearance.CLOTH);
    }

    private static Sheet read(String kind) {
        var file = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/entity/looks/" + kind + ".png");
        try (var stream = Minecraft.getInstance().getResourceManager().open(file); var image = NativeImage.read(stream)) {
            return new Sheet(image.getWidth(), image.getHeight(), image.getPixelsRGBA());
        } catch (IOException exception) {
            LogUtils.getLogger().error("Missing armour look {}", kind, exception);
            return new Sheet(0, 0, new int[0]);
        }
    }

    // Shapes ---------------------------------------------------------------------------------------------------------

    /** Draws {@code worn} on the bones of {@code model}, already posed. */
    public static <T extends LivingEntity> void draw(RaceModel<T> model, Worn worn, PoseStack pose, VertexConsumer buffer, int light, int overlay) {
        var fitted = FITTED.computeIfAbsent(new Shape(model.key(), worn.job(), worn.slot(), worn.kind()), shape -> fit(shape, model));
        fitted.right().forEach((bone, part) -> draw(model, bone, false, part, pose, buffer, light, overlay));
        fitted.left().forEach((bone, part) -> draw(model, bone, true, part, pose, buffer, light, overlay));
    }

    private static void draw(RaceModel<?> model, Bone bone, boolean left, ModelPart part, PoseStack pose, VertexConsumer buffer, int light, int overlay) {
        var upper = switch (bone) {
            case HEAD -> model.head;
            case BODY -> model.body;
            case ARM, FORE -> left ? model.leftArm : model.rightArm;
            case LEG, SHIN -> left ? model.leftLeg : model.rightLeg;
        };
        if (!upper.visible) return;
        pose.pushPose();
        upper.translateAndRotate(pose);
        if (bone == Bone.BODY) pose.scale(model.armourWidth(), 1, 1);
        if (bone == Bone.FORE) (left ? model.leftElbow : model.rightElbow).translateAndRotate(pose);
        if (bone == Bone.SHIN) (left ? model.leftKnee : model.rightKnee).translateAndRotate(pose);
        part.render(pose, buffer, light, overlay);
        pose.popPose();
    }

    private static Fitted fit(Shape shape, RaceModel<?> model) {
        load();
        var boxes = new ArrayList<>(looks.get(shape.job()).get(shape.slot()).boxes());
        boxes.addAll(ORNAMENTS.getOrDefault(shape.kind(), Map.of()).getOrDefault(shape.slot(), List.of()));
        var right = new EnumMap<Bone, List<Box>>(Bone.class);
        var left = new EnumMap<Bone, List<Box>>(Bone.class);
        for (var box : boxes) {
            var bone = switch (box.bone()) {
                case "head" -> Bone.HEAD;
                case "body" -> Bone.BODY;
                case "arm" -> Bone.ARM;
                case "fore" -> Bone.FORE;
                case "leg" -> Bone.LEG;
                default -> Bone.SHIN;
            };
            boolean limb = bone.ordinal() >= Bone.ARM.ordinal();
            if (!"left".equals(box.side())) right.computeIfAbsent(bone, any -> new ArrayList<>()).add(box);
            if ("left".equals(box.side()) || limb && box.side() == null) left.computeIfAbsent(bone, any -> new ArrayList<>()).add(box);
        }
        return new Fitted(parts(right, false, model), parts(left, true, model));
    }

    private static Map<Bone, ModelPart> parts(Map<Bone, List<Box>> bones, boolean left, RaceModel<?> model) {
        var made = new EnumMap<Bone, ModelPart>(Bone.class);
        bones.forEach((bone, boxes) -> {
            var cubes = new ArrayList<ModelPart.Cube>();
            var turned = new HashMap<String, ModelPart>();
            for (var box : boxes) {
                var body = Body.of(model, bone, box.bone().equals("foot"), left);
                if (box.turn() == null) {
                    float[] from = new float[3], to = new float[3];
                    for (int axis = 0; axis < 3; axis++) {
                        from[axis] = body.place(axis, box.at()[axis]);
                        to[axis] = body.place(axis, box.at()[axis] + box.size()[axis]);
                    }
                    if (box.face()) from[2] -= model.jaw();
                    cubes.add(cube(box, from, to, left, body.offset));
                } else {
                    // What stands out keeps its shape: it only moves with the body and grows as much as it.
                    float[] from = new float[3], to = new float[3];
                    for (int axis = 0; axis < 3; axis++) {
                        from[axis] = box.at()[axis] * body.size;
                        to[axis] = (box.at()[axis] + box.size()[axis]) * body.size;
                    }
                    var part = new ModelPart(List.of(cube(box, from, to, left, new float[3])), Map.of());
                    float side = left ? -1 : 1;
                    part.setPos(side * body.place(0, box.pivot()[0]) + body.offset[0], body.place(1, box.pivot()[1]) + body.offset[1],
                            body.place(2, box.pivot()[2]) + body.offset[2]);
                    part.setRotation(box.turn()[0] * Mth.DEG_TO_RAD, side * box.turn()[1] * Mth.DEG_TO_RAD, side * box.turn()[2] * Mth.DEG_TO_RAD);
                    turned.put("t" + turned.size(), part);
                }
            }
            made.put(bone, new ModelPart(cubes, turned));
        });
        return made;
    }

    /** A box between two corners with the picture of its own size, reflected on the left. */
    private static ModelPart.Cube cube(Box box, float[] from, float[] to, boolean left, float[] offset) {
        float x0 = left ? -to[0] : from[0], x1 = left ? -from[0] : to[0];
        int[] t = box.texels();
        float gx = (x1 - x0 - t[0]) / 2, gy = (to[1] - from[1] - t[1]) / 2, gz = (to[2] - from[2] - t[2]) / 2;
        return new ModelPart.Cube(box.u(), box.v(), x0 + gx + offset[0], from[1] + gy + offset[1], from[2] + gz + offset[2], t[0], t[1], t[2], gx, gy, gz,
                left, 256, 208, EnumSet.allOf(Direction.class));
    }

    /**
     * Takes a point of a human to the same point of a race: inside the body it stretches with it, and outside it keeps
     * its distance, so plates are as thick on everybody.
     */
    private static final class Body {
        private final float[][] person = new float[3][], race = new float[3][];
        /** From the middle of the limb to its bone. */
        final float[] offset = new float[3];
        final float size;

        private Body(float size) {
            this.size = size;
        }

        static Body of(RaceModel<?> model, Bone bone, boolean foot, boolean left) {
            float[] b = model.boxes();
            int first = switch (bone) {
                case HEAD -> 0;
                case BODY -> 3;
                case ARM, FORE -> 6;
                case LEG, SHIN -> 9;
            };
            float w = b[first], h = b[first + 1], d = b[first + 2];
            float across = bone == Bone.HEAD || bone == Bone.BODY ? 8 : 4, deep = bone == Bone.HEAD ? 8 : 4;
            var body = new Body((w / across + d / deep) / 2);
            body.person[0] = new float[]{-across / 2, across / 2};
            body.race[0] = new float[]{-w / 2, w / 2};
            body.person[2] = new float[]{-deep / 2, deep / 2};
            body.race[2] = new float[]{-d / 2, d / 2};
            if (bone == Bone.HEAD) {
                body.person[1] = new float[]{-8, 0};
                body.race[1] = new float[]{-h, 0};
            } else if (bone == Bone.BODY) {
                body.person[1] = new float[]{0, 12, 24};
                body.race[1] = new float[]{0, h, h + b[10]};
            } else {
                body.person[1] = new float[]{0, 12};
                body.race[1] = new float[]{0, h};
                if (bone == Bone.ARM || bone == Bone.FORE) {
                    body.offset[0] = (left ? 1 : -1) * (w / 2 - 1);
                    body.offset[1] = -2;
                }
                var joint = bone == Bone.FORE ? left ? model.leftElbow : model.rightElbow : bone == Bone.SHIN ? left ? model.leftKnee : model.rightKnee : null;
                if (joint != null) {
                    var rest = joint.getInitialPose();
                    body.offset[0] -= rest.x;
                    body.offset[1] -= rest.y;
                    body.offset[2] -= rest.z;
                    var toe = foot ? model.toe() : null;
                    if (toe != null) {
                        body.person[1] = new float[]{0, TOE_TOP, 12};
                        body.race[1] = new float[]{0, toe[0], h};
                        body.person[2] = new float[]{-TOE_TIP, -2, 2};
                        body.race[2] = new float[]{Math.min(toe[1], -d / 2 - .5F), -d / 2, d / 2};
                    }
                }
            }
            return body;
        }

        float place(int axis, float at) {
            float[] from = person[axis], to = race[axis];
            int last = from.length - 1;
            if (at <= from[0]) return to[0] + at - from[0];
            for (int i = 1; i <= last; i++) {
                if (at <= from[i]) return Mth.lerp((at - from[i - 1]) / (from[i] - from[i - 1]), to[i - 1], to[i]);
            }
            return to[last] + at - from[last];
        }
    }

    // Data -----------------------------------------------------------------------------------------------------------

    private static synchronized void load() {
        if (looks != null) return;
        try (var stream = ArmorLooks.class.getResourceAsStream(DATA)) {
            if (stream == null) throw new IOException("Missing " + DATA);
            var root = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            var read = new HashMap<String, Map<EquipmentSlot, Piece>>();
            for (var job : root.getAsJsonObject("looks").entrySet()) {
                var pieces = new EnumMap<EquipmentSlot, Piece>(EquipmentSlot.class);
                for (var piece : job.getValue().getAsJsonObject().entrySet()) {
                    var each = piece.getValue().getAsJsonObject();
                    pieces.put(EquipmentSlot.byName(piece.getKey()), new Piece(each.get("keeps").getAsBoolean(), each.get("closed").getAsBoolean(),
                            boxes(each.getAsJsonArray("boxes"))));
                }
                read.put(job.getKey(), pieces);
            }
            for (var kind : root.getAsJsonObject("ornaments").entrySet()) {
                var pieces = new EnumMap<EquipmentSlot, List<Box>>(EquipmentSlot.class);
                for (var piece : kind.getValue().getAsJsonObject().entrySet()) {
                    pieces.put(EquipmentSlot.byName(piece.getKey()), boxes(piece.getValue().getAsJsonArray()));
                }
                ORNAMENTS.put(kind.getKey(), pieces);
            }
            for (var palette : root.getAsJsonObject("palettes").entrySet()) {
                var colours = new ArrayList<Integer>();
                for (var each : palette.getValue().getAsJsonArray()) colours.add(Integer.parseInt(each.getAsString(), 16));
                PALETTES.put(palette.getKey(), List.copyOf(colours));
            }
            for (var kind : root.getAsJsonObject("kinds").entrySet()) KINDS.put(kind.getKey(), kind.getValue().getAsString());
            looks = read;
        } catch (IOException | RuntimeException exception) {
            throw new IllegalStateException("Unable to read " + DATA, exception);
        }
    }

    private static List<Box> boxes(JsonArray array) {
        var boxes = new ArrayList<Box>();
        for (var element : array) {
            JsonObject each = element.getAsJsonObject();
            float[] box = floats(each, "box"), size = floats(each, "size"), uv = floats(each, "uv");
            boxes.add(new Box(each.get("bone").getAsString(), new float[]{box[0], box[1], box[2]}, new float[]{box[3], box[4], box[5]},
                    new int[]{(int) size[0], (int) size[1], (int) size[2]}, (int) uv[0], (int) uv[1],
                    each.has("side") ? each.get("side").getAsString() : null, floats(each, "turn"), floats(each, "at"), each.has("face")));
        }
        return List.copyOf(boxes);
    }

    private static float @Nullable [] floats(JsonObject from, String name) {
        if (!from.has(name)) return null;
        var array = from.getAsJsonArray(name);
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) out[i] = array.get(i).getAsFloat();
        return out;
    }
}
