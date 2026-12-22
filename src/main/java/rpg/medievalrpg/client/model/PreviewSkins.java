package rpg.medievalrpg.client.model;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.HashMap;
import java.util.Map;

/**
 * The skins of a screen that shows many looks at once and changes them all the time, such as the character sheet while
 * a colour is dragged. A few textures are painted over and over, so however long the drag there are never more of them
 * than different skins in one frame, nor more names for the game to remember. Call {@link #frame} before drawing and
 * {@link #close} when the screen goes away; each figure has to be sent to the graphics card before the next frame.
 */
public final class PreviewSkins {
    private final Map<String, Integer> places = new HashMap<>();
    private final PreviewPool pool = new PreviewPool();
    private final java.util.List<Canvas> canvases = new java.util.ArrayList<>();

    private record Canvas(ResourceLocation location, DynamicTexture texture) {}

    public void frame() {
        pool.frame();
    }

    /** The skin of model {@code key} painted with {@code look}, good until the next frame. */
    public ResourceLocation texture(String key, CharacterAppearance look) {
        String id = RaceTextures.id(key, look);
        Integer known = places.get(id);
        if (known != null) {
            pool.use(known);
            return canvases.get(known).location();
        }
        int place = pool.take();
        if (place == canvases.size()) {
            var image = RaceTextures.paint(key, look);
            if (image == null) {
                pool.forget(place);
                return RaceTextures.MISSING;
            }
            var location = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "dynamic/preview/" + place);
            var texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(location, texture);
            canvases.add(new Canvas(location, texture));
        } else {
            var texture = canvases.get(place).texture();
            int[] changed = RaceTextures.repaint(key, look, texture.getPixels());
            places.values().remove(place);
            if (changed == null) {
                // A skin of another size, from a resource pack.
                var image = RaceTextures.paint(key, look);
                if (image == null) return RaceTextures.MISSING;
                texture.setPixels(image);
                TextureUtil.prepareImage(texture.getId(), image.getWidth(), image.getHeight());
                texture.upload();
            } else if (changed.length > 0) {
                upload(texture, changed);
            }
        }
        places.put(id, place);
        return canvases.get(place).location();
    }

    /** Sends only the rectangle that changed: the eyes are a few pixels of a big texture. */
    private static void upload(DynamicTexture texture, int[] box) {
        NativeImage image = texture.getPixels();
        texture.bind();
        image.upload(0, box[0], box[1], box[0], box[1], box[2] - box[0], box[3] - box[1], false, false);
    }

    public void close() {
        for (var canvas : canvases) Minecraft.getInstance().getTextureManager().release(canvas.location());
        canvases.clear();
        places.clear();
        pool.clear();
    }
}
