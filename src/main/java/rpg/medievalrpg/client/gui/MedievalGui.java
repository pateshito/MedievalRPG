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
 * Estilo común de todas las pantallas del mod: nogal tallado, herrajes de hierro y pergamino quemado.
 * Los sprites viven en {@code assets/medievalrpg/textures/gui/sprites} y se generan con {@code tools/gui_art2.py}
 * (el separador, su rombo y la ranura de espalda siguen saliendo de {@code tools/gui_art.py}).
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
    public static final ResourceLocation ITEM_FRAME = sprite("item_frame");
    public static final ResourceLocation TAB = sprite("tab");
    public static final ResourceLocation TAB_SELECTED = sprite("tab_selected");
    public static final ResourceLocation BAR_MANA = sprite("bar_mana");
    public static final ResourceLocation BAR_STAMINA = sprite("bar_stamina");
    public static final ResourceLocation ICON_LEVEL = sprite("icon/level");
    public static final ResourceLocation ICON_XP = sprite("icon/xp");
    public static final ResourceLocation ICON_MANA = sprite("icon/mana");
    public static final ResourceLocation ICON_STAMINA = sprite("icon/stamina");
    public static final ResourceLocation ICON_STOCK = sprite("icon/stock");
    public static final ResourceLocation ICON_HINT = sprite("icon/hint");
    /** Presión y vida del robot de vapor de los gnomos. */
    public static final ResourceLocation BAR_STEAM = sprite("bar_steam");
    public static final ResourceLocation ICON_STEAM = sprite("icon/steam");
    public static final ResourceLocation ICON_ROBOT = sprite("icon/robot");
    /** Barras grandes de vida y armadura (sustituyen a los corazones y petos vanilla). */
    public static final List<ResourceLocation> STATUS_SPRITES = List.of(sprite("bar_large"), sprite("bar_health"),
            sprite("bar_poison"), sprite("bar_wither"), sprite("bar_absorption"), sprite("bar_armor"),
            sprite("icon/heart"), sprite("icon/armor"));
    /** Adornos de la mesa de cada raza: las cuatro esquinas (de arriba abajo) y el fondo de la figura. */
    public static final List<String> BENCH_CORNERS = List.of("top_left", "top_right", "bottom_left", "bottom_right");
    public static final int BENCH_CORNER = 28;
    /** Razas con mesa propia. */
    public static final List<String> BENCHES = List.of("human", "gnome", "dwarf");
    /** Todos los sprites que el estilo necesita; las comprobaciones verifican que existen. */
    public static final List<ResourceLocation> SPRITES = List.of(PANEL, INSET, BUTTON, BUTTON_HIGHLIGHTED,
            BUTTON_DISABLED, BANNER, BAR_BACKGROUND, BAR_PROGRESS, DIVIDER, ORNAMENT, HUD, SLOT, ITEM_FRAME, TAB,
            TAB_SELECTED, BAR_MANA, BAR_STAMINA, ICON_LEVEL, ICON_XP, ICON_MANA, ICON_STAMINA, ICON_STOCK, ICON_HINT,
            BAR_STEAM, ICON_STEAM, ICON_ROBOT,
            STATUS_SPRITES.get(0), STATUS_SPRITES.get(1), STATUS_SPRITES.get(2), STATUS_SPRITES.get(3),
            STATUS_SPRITES.get(4), STATUS_SPRITES.get(5), STATUS_SPRITES.get(6), STATUS_SPRITES.get(7));

    /** Grosor del marco de nogal del panel (hasta donde empieza el pergamino limpio). */
    public static final int FRAME = 11;
    public static final int INK = 0xFF37251B;
    public static final int INK_SOFT = 0xFF705039;
    public static final int CRIMSON = 0xFF8E2A22;
    public static final int GOLD = 0xFFD5A85E;
    public static final int CREAM = 0xFFF6E4BE;
    public static final int MUTED = 0xFFD2B994;
    public static final int STRIPE = 0x1C5A3A1E;
    public static final int TOOLTIP_BACKGROUND = 0xF02C1E16;
    public static final int TOOLTIP_BORDER_TOP = 0xFFD5A85E;
    public static final int TOOLTIP_BORDER_BOTTOM = 0xFF8A5F2C;

    private MedievalGui() {}

    public static ResourceLocation bench(String race, String part) {
        return sprite("bench/" + race + "_" + part);
    }

    private static ResourceLocation sprite(String name) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, name);
    }

    /** Oscurece el mundo con un degradado cálido, como luz de antorcha. */
    public static void backdrop(GuiGraphics graphics, int width, int height) {
        graphics.fillGradient(0, 0, width, height, 0xA0140D08, 0xC8120B07);
    }

    /** Marco de nogal con esquinas de hierro e interior de pergamino. */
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
        int width = Math.min(maxWidth, Math.max(96, font.width(text) + 32));
        graphics.blitSprite(BANNER, centerX - width / 2, y, width, 18);
        graphics.drawString(font, text, centerX - font.width(text) / 2, y + 5, CREAM, true);
        return width;
    }

    /** Panel completo: marco, cinta del título solapando el borde superior. */
    public static void window(GuiGraphics graphics, Font font, Component title, int x, int y, int width, int height) {
        panel(graphics, x, y, width, height);
        banner(graphics, font, title, x + width / 2, y - 8, width - 24);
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

    /** Barra con el relleno de {@code fillSprite} (XP dorada, maná azul, estamina verde); {@code progress} entre 0 y 1. */
    public static void meter(GuiGraphics graphics, ResourceLocation fillSprite, int x, int y, int width, int height,
                             double progress) {
        graphics.blitSprite(BAR_BACKGROUND, x, y, width, height);
        int fill = (int) Math.round((width - 2) * Math.clamp(progress, 0.0, 1.0));
        if (fill > 0) {
            graphics.blitSprite(fillSprite, x, y, fill + 2, height);
        }
    }

    /** Icono de 9×9 de {@code textures/gui/sprites/icon}. */
    public static void icon(GuiGraphics graphics, ResourceLocation icon, int x, int y) {
        graphics.blitSprite(icon, x, y, 9, 9);
    }

    /** Marco de cuero y hierro de 18×18 para mostrar un objeto. */
    public static void itemFrame(GuiGraphics graphics, int x, int y) {
        graphics.blitSprite(ITEM_FRAME, x, y, 18, 18);
    }

    /** Línea de pista: un «?» dorado y el texto en tinta suave, recortado a {@code width}. */
    public static void hint(GuiGraphics graphics, Font font, Component text, int x, int y, int width) {
        icon(graphics, ICON_HINT, x, y - 1);
        graphics.drawString(font, font.plainSubstrByWidth(text.getString(), width - 11), x + 11, y, INK_SOFT, false);
    }

    /** Raya dorada fina bajo las pestañas. */
    public static void rule(GuiGraphics graphics, int x, int y, int width) {
        graphics.fill(x, y, x + width, y + 1, 0xFF94682E);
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
