package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffects;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import rpg.medievalrpg.client.gui.MedievalGui;

/**
 * Health and armour as bars with their numbers inside («19/30»), in place of the rows of hearts and chestplates,
 * which do not scale to the large values the attributes give. Hunger, air and mount health stay vanilla.
 */
final class StatusBars {
    private static final int WIDTH = 81;
    private static final int HEIGHT = 9;
    private static final ResourceLocation FRAME = sprite("bar_large");
    private static final ResourceLocation HEALTH = sprite("bar_health");
    private static final ResourceLocation POISON = sprite("bar_poison");
    private static final ResourceLocation WITHER = sprite("bar_wither");
    private static final ResourceLocation ABSORPTION = sprite("bar_absorption");
    private static final ResourceLocation ARMOR = sprite("bar_armor");
    private static final ResourceLocation ICON_HEART = sprite("icon/heart");
    private static final ResourceLocation ICON_ARMOR = sprite("icon/armor");

    private StatusBars() {}

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(rpg.medievalrpg.Medievalrpg.MODID, name);
    }

    static void register(RegisterGuiLayersEvent event) {
        event.replaceLayer(VanillaGuiLayers.PLAYER_HEALTH, (graphics, delta) -> health(graphics));
        event.replaceLayer(VanillaGuiLayers.ARMOR_LEVEL, (graphics, delta) -> armor(graphics));
    }

    private static boolean shown(Minecraft game) {
        return game.player != null && game.gameMode != null && game.gameMode.canHurtPlayer() && !game.options.hideGui;
    }

    private static void health(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (!shown(game)) return;
        var player = game.player;
        int x = graphics.guiWidth() / 2 - 91;
        int y = graphics.guiHeight() - game.gui.leftHeight;
        game.gui.leftHeight += HEIGHT + 1;
        int health = Mth.ceil(player.getHealth());
        int max = Mth.ceil(player.getMaxHealth());
        int absorption = Mth.ceil(player.getAbsorptionAmount());
        float scale = Math.max(max, health + absorption);
        var fill = player.hasEffect(MobEffects.WITHER) ? WITHER : player.hasEffect(MobEffects.POISON) ? POISON : HEALTH;
        graphics.blitSprite(FRAME, x, y, WIDTH, HEIGHT);
        int inner = WIDTH - 2;
        int healthWidth = Math.round(inner * Math.min(health, scale) / scale);
        if (healthWidth > 0) graphics.blitSprite(fill, x, y, healthWidth + 2, HEIGHT);
        if (absorption > 0) {
            int absorptionWidth = Math.round(inner * absorption / scale);
            graphics.blitSprite(ABSORPTION, x + healthWidth, y, Math.min(absorptionWidth, inner - healthWidth) + 2, HEIGHT);
        }
        MedievalGui.icon(graphics, ICON_HEART, x - 10, y);
        String text = health + "/" + max + (absorption > 0 ? " +" + absorption : "");
        int color = health * 5 <= max ? 0xFFFFB0A0 : 0xFFFFFFFF;
        graphics.drawString(game.font, text, x + (WIDTH - game.font.width(text)) / 2, y + 1, color, true);
    }

    private static void armor(GuiGraphics graphics) {
        var game = Minecraft.getInstance();
        if (!shown(game)) return;
        int armor = game.player.getArmorValue();
        if (armor <= 0) return;
        int x = graphics.guiWidth() / 2 - 91;
        int y = graphics.guiHeight() - game.gui.leftHeight;
        game.gui.leftHeight += HEIGHT + 1;
        // A full set of diamond is 20, like the vanilla row of ten chestplates; tougher sets fill up to the cap of 30.
        int max = armor <= 20 ? 20 : 30;
        graphics.blitSprite(FRAME, x, y, WIDTH, HEIGHT);
        int width = Math.round((WIDTH - 2) * Math.min(armor, max) / (float) max);
        if (width > 0) graphics.blitSprite(ARMOR, x, y, width + 2, HEIGHT);
        MedievalGui.icon(graphics, ICON_ARMOR, x - 10, y);
        String text = armor + "/" + max;
        graphics.drawString(game.font, text, x + (WIDTH - game.font.width(text)) / 2, y + 1, 0xFFFFFFFF, true);
    }
}
