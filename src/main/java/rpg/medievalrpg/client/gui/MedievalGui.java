package rpg.medievalrpg.client.gui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;

import java.util.List;

/**
 * Estilo común «madera y pergamino» de todas las pantallas del mod.
 * Los sprites viven en {@code assets/medievalrpg/textures/gui/sprites} y se generan con {@code tools/gui_art.py}.
 */
public final class MedievalGui {
    public static final ResourceLocation PANEL = sprite("panel");
    public static final ResourceLocation INSET = sprite("inset");
    public static final ResourceLocation BUTTON = sprite("button");
    public static final ResourceLocation BUTTON_HIGHLIGHTED = sprite("button_highlighted");
    public static final ResourceLocation BUTTON_DISABLED = sprite("button_disabled");
    public static final ResourceLocation BANNER = sprite("banner");
    public static final ResourceLocation BAR_BACKGROUND = sprite("bar_background");
    public static final ResourceLocation BAR_PROGRESS = sprite("bar_progress");
    public static final ResourceLocation DIVIDER = sprite("divider");
    public static final ResourceLocation ORNAMENT = sprite("ornament");
    public static final ResourceLocation HUD = sprite("hud");
    public static final ResourceLocation SLOT = sprite("slot");
    /** Todos los sprites que el estilo necesita; las comprobaciones verifican que existen. */
    public static final List<ResourceLocation> SPRITES = List.of(PANEL, INSET, BUTTON, BUTTON_HIGHLIGHTED,
            BUTTON_DISABLED, BANNER, BAR_BACKGROUND, BAR_PROGRESS, DIVIDER, ORNAMENT, HUD, SLOT);

    /** Grosor del marco de madera del panel. */
    public static final int FRAME = 8;
    public static final int INK = 0xFF37251B;
    public static final int INK_SOFT = 0xFF705039;
    public static final int CRIMSON = 0xFF8E2A22;
    public static final int GOLD = 0xFFD5A85E;
    public static final int CREAM = 0xFFF6E4BE;
    public static final int MUTED = 0xFFD2B994;
    public static final int STRIPE = 0x1A5A3A1E;
    public static final int TOOLTIP_BACKGROUND = 0xF02C1E16;
    public static final int TOOLTIP_BORDER_TOP = 0xFFD5A85E;
    public static final int TOOLTIP_BORDER_BOTTOM = 0xFF8A5F2C;

    private MedievalGui() {}

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name);
    }

    /** Oscurece el mundo con un degradado cálido, como luz de antorcha. */
    public static void backdrop(GuiGraphics graphics, int width, int height) {
        graphics.fillGradient(0, 0, width, height, 0xA0140D08, 0xC8120B07);
    }

    /** Marco de roble con remaches e interior de pergamino. */
    public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.blitSprite(PANEL, x, y, width, height);
    }

    /** Hueco hundido para listas, ranuras y casillas de texto. */
    public static void inset(GuiGraphics graphics, int x, int y, int width, int height) {
        graphics.blitSprite(INSET, x, y, width, height);
    }

    /** Cinta carmesí con el título centrado en {@code centerX}; devuelve su anchura. */
    public static int banner(GuiGraphics graphics, Font font, Component title, int centerX, int y, int maxWidth) {
        String text = font.plainSubstrByWidth(title.getString(), Math.max(20, maxWidth - 26));
        int width = Math.min(maxWidth, Math.max(96, font.width(text) + 30));
        graphics.blitSprite(BANNER, centerX - width / 2, y, width, 16);
        graphics.drawString(font, text, centerX - font.width(text) / 2, y + 4, CREAM, true);
        return width;
    }

    /** Panel completo: marco, cinta del título solapando el borde superior. */
    public static void window(GuiGraphics graphics, Font font, Component title, int x, int y, int width, int height) {
        panel(graphics, x, y, width, height);
        banner(graphics, font, title, x + width / 2, y - 6, width - 24);
    }

    /** Línea dorada con un rombo carmesí en el centro. */
    public static void divider(GuiGraphics graphics, int x, int y, int width) {
        graphics.blitSprite(DIVIDER, x, y, width, 5);
        graphics.blitSprite(ORNAMENT, x + width / 2 - 4, y, 9, 5);
    }

    /** Barra de hierro con relleno dorado; {@code progress} entre 0 y 1. */
    public static void bar(GuiGraphics graphics, int x, int y, int width, int height, double progress) {
        graphics.blitSprite(BAR_BACKGROUND, x, y, width, height);
        int fill = (int) Math.round(width * Math.clamp(progress, 0.0, 1.0));
        if (fill >= 2) {
            graphics.blitSprite(BAR_PROGRESS, x, y, fill, height);
        }
    }

    /** Filas alternas sobre el pergamino. */
    public static void stripe(GuiGraphics graphics, int x, int y, int width, int height, int index) {
        if (index % 2 == 0) {
            graphics.fill(x, y, x + width, y + height, STRIPE);
        }
    }

    public static void ink(GuiGraphics graphics, Font font, Component text, int x, int y) {
        graphics.drawString(font, text, x, y, INK, false);
    }

    public static void ink(GuiGraphics graphics, Font font, Component text, int x, int y, int color) {
        graphics.drawString(font, text, x, y, color, false);
    }

    public static void centered(GuiGraphics graphics, Font font, Component text, int centerX, int y, int color) {
        graphics.drawString(font, text, centerX - font.width(text) / 2, y, color, false);
    }

    /** Texto partido en líneas y centrado; devuelve la altura usada. */
    public static int paragraph(GuiGraphics graphics, Font font, Component text, int centerX, int y, int width, int color) {
        int line = y;
        for (FormattedCharSequence part : font.split(text, width)) {
            graphics.drawString(font, part, centerX - font.width(part) / 2, line, color, false);
            line += 11;
        }
        return line - y;
    }

    /** Importe con el icono de cada moneda: oro, plata y cobre. Devuelve la anchura dibujada. */
    public static int coins(GuiGraphics graphics, Font font, long copper, int x, int y, int color) {
        long gold = Currency.GOLD.units(copper);
        long silver = Currency.SILVER.units(copper % Currency.GOLD.copperValue());
        long rest = copper % Currency.SILVER.copperValue();
        int cursor = x;
        boolean any = false;
        if (gold > 0) {
            cursor = coin(graphics, font, Currency.GOLD, gold, cursor, y, color);
            any = true;
        }
        if (silver > 0) {
            cursor = coin(graphics, font, Currency.SILVER, silver, cursor, y, color);
            any = true;
        }
        if (rest > 0 || !any) {
            cursor = coin(graphics, font, Currency.COPPER, rest, cursor, y, color);
        }
        return cursor - x;
    }

    private static int coin(GuiGraphics graphics, Font font, Currency currency, long amount, int x, int y, int color) {
        var item = BuiltInRegistries.ITEM.get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, currency.id() + "_coin"));
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x, y - 2, 0);
        pose.scale(0.75F, 0.75F, 1);
        graphics.renderItem(new ItemStack(item), 0, 0);
        pose.popPose();
        String text = Long.toString(amount);
        graphics.drawString(font, text, x + 13, y + 1, color, false);
        return x + 13 + font.width(text) + 4;
    }
}
