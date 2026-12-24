package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.networking.BreedPackets;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.RacePower;
import rpg.medievalrpg.registry.ModAttachments;

/** The slot of the power of the race or species, with its key and how long it still rests, after those of the skills. */
final class PowerHud {
    /** When it will be ready, in the time of the world, and how long a whole rest is. */
    private static long ready;
    private static int whole;

    private PowerHud() {}

    static void rest(BreedPackets.Rest rest) {
        var level = Minecraft.getInstance().level;
        if (level == null) return;
        ready = level.getGameTime() + rest.left();
        whole = rest.whole();
    }

    static void clear() {
        ready = 0;
        whole = 0;
    }

    /** The name of the picture of what {@code identity} has, or null if it has nothing. */
    static String power(CharacterIdentity identity) {
        if (identity.race().equals(Breed.RACE)) return identity.appearance().breed().getSerializedName();
        var power = RacePower.of(identity.race());
        return power == null ? null : power.id();
    }

    static ResourceLocation texture(String power) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "textures/gui/power/" + power + ".png");
    }

    static void draw(GuiGraphics graphics, int x, int y) {
        var game = Minecraft.getInstance();
        var identity = game.player.getData(ModAttachments.CHARACTER_STATUS).identity().orElse(null);
        var power = identity == null ? null : power(identity);
        if (power == null) return;
        int size = SkillClient.SLOT;
        // On a narrow window it goes above the others, over the last one.
        if (x + size > graphics.guiWidth()) {
            x = graphics.guiWidth() - size - 1;
            y -= size + 1;
        }
        graphics.blitSprite(MedievalGui.SLOT, x, y, size, size);
        graphics.blit(texture(power), x + 2, y + 2, 0, 0, 16, 16, 16, 16);
        long left = ready - game.level.getGameTime();
        // Another world may have an earlier time.
        if (left > 0 && left <= whole) {
            int shade = (int) Math.ceil((size - 2) * left / (double) whole);
            graphics.pose().pushPose();
            graphics.pose().translate(0, 0, 200);
            graphics.fill(x + 1, y + size - 1 - shade, x + size - 1, y + size - 1, 0xA0100A06);
            graphics.pose().popPose();
        }
        graphics.pose().pushPose();
        graphics.pose().translate(0, 0, 250);
        var label = TongueClient.KEY.getTranslatedKeyMessage().getString();
        if (label.length() > 2) label = label.substring(0, 2);
        graphics.drawString(game.font, label, x + size - 1 - game.font.width(label), y + size - 8, MedievalGui.CREAM, true);
        graphics.pose().popPose();
    }
}
