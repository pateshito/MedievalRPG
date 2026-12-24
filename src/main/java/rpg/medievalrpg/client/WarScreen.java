package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.WarPackets;
import rpg.medievalrpg.npc.War;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/** The map of the war: every village known with the colours of who holds it, where the army goes and when it arrives. */
final class WarScreen extends MedievalScreen {
    private static final String KEY = "war.medievalrpg.map.";
    private static final int CROWN = 0xFF3A62B8, LEGION = 0xFFA82A2A, EDGE = 0xFF2A1A10, GOLD = 0xFFF0C040;
    private static final int REFRESH = 60, LIST = 128, ROW = 21;
    private WarPackets.Chart chart;
    private int age, scroll;
    private int mapX, mapY, mapWidth, mapHeight;
    private double midX, midZ, scale;

    WarScreen(WarPackets.Chart chart) {
        super(Component.translatable(KEY + "title"));
        this.chart = chart;
    }

    void update(WarPackets.Chart next) {
        chart = next;
        age = 0;
        frame();
    }

    @Override
    protected void init() {
        layout(420, 246);
        mapX = left + 12;
        mapY = top + 16;
        mapWidth = panelWidth - LIST - 28;
        mapHeight = panelHeight - 48;
        button(Component.translatable("gui.done"), button -> onClose(), left + panelWidth / 2 - 44, top + panelHeight - 27, 88, 20);
        frame();
    }

    /** Everything known fits in the map, with the player in it when they are in that world. */
    private void frame() {
        double minX = Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
        var points = new ArrayList<double[]>();
        for (var place : chart.places()) points.add(new double[]{place.pos().getX(), place.pos().getZ()});
        if (here()) points.add(new double[]{minecraft.player.getX(), minecraft.player.getZ()});
        for (var point : points) {
            minX = Math.min(minX, point[0]);
            maxX = Math.max(maxX, point[0]);
            minZ = Math.min(minZ, point[1]);
            maxZ = Math.max(maxZ, point[1]);
        }
        midX = points.isEmpty() ? 0 : (minX + maxX) / 2;
        midZ = points.isEmpty() ? 0 : (minZ + maxZ) / 2;
        scale = points.isEmpty() ? 1 : Math.min((mapWidth - 44) / Math.max(600, maxX - minX), (mapHeight - 44) / Math.max(400, maxZ - minZ));
    }

    private static boolean here() {
        var game = Minecraft.getInstance();
        return game.player != null && game.level != null && game.level.dimension() == Level.OVERWORLD;
    }

    private int x(double worldX) {
        return mapX + mapWidth / 2 + (int) Math.round((worldX - midX) * scale);
    }

    private int y(double worldZ) {
        return mapY + mapHeight / 2 + (int) Math.round((worldZ - midZ) * scale);
    }

    @Override
    public void tick() {
        if (++age % REFRESH == 0) PacketDistributor.sendToServer(new WarPackets.Ask());
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, mapX, mapY, mapWidth, mapHeight);
        MedievalGui.inset(graphics, mapX + mapWidth + 4, mapY, LIST, mapHeight);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        graphics.enableScissor(mapX + 3, mapY + 3, mapX + mapWidth - 3, mapY + mapHeight - 3);
        // A grid of 500 blocks, or as many thousands as leave room between the lines.
        int step = 500;
        while (step * scale < 24) step *= 2;
        for (int k = Mth.floor((midX - mapWidth / scale / 2) / step); k <= (midX + mapWidth / scale / 2) / step; k++) graphics.vLine(x(k * (double) step), mapY, mapY + mapHeight, 0x24402A18);
        for (int k = Mth.floor((midZ - mapHeight / scale / 2) / step); k <= (midZ + mapHeight / scale / 2) / step; k++) graphics.hLine(mapX, mapX + mapWidth, y(k * (double) step), 0x24402A18);
        WarPackets.Place pointed = null;
        for (var place : chart.places()) {
            int px = x(place.pos().getX()), py = y(place.pos().getZ());
            if (place.is(WarPackets.ATTACKED)) {
                int ring = 9 + (int) (net.minecraft.Util.getMillis() / 150 % 5);
                graphics.renderOutline(px - ring, py - ring, ring * 2 + 1, ring * 2 + 1, 0xFFE03020);
            }
            shield(graphics, px, py, place);
            if (place.is(WarPackets.FEASTS)) pennant(graphics, px + (place.is(WarPackets.CAPITAL) ? 8 : 6), py);
            if (Math.abs(mouseX - px) <= 6 && Math.abs(mouseY - py) <= 7) pointed = place;
        }
        if (here()) {
            int px = x(minecraft.player.getX()), py = y(minecraft.player.getZ());
            graphics.fill(px - 2, py - 2, px + 3, py + 3, EDGE);
            graphics.fill(px - 1, py - 1, px + 2, py + 2, 0xFFFFFFFF);
            var you = Component.translatable(KEY + "you");
            graphics.drawString(font, you, px - font.width(you) / 2, py + 5, MedievalGui.INK, false);
        }
        graphics.disableScissor();
        if (chart.places().isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "empty"), mapX + mapWidth / 2, mapY + mapHeight / 2 - 10, mapWidth - 24, MedievalGui.INK_SOFT);
        list(graphics);
        if (pointed != null) graphics.renderComponentTooltip(font, about(pointed), mouseX, mouseY);
    }

    /** A little flag of two colours beside the village that feasts today. */
    private static void pennant(GuiGraphics graphics, int x, int y) {
        graphics.fill(x, y - 9, x + 1, y + 4, EDGE);
        for (int k = 0; k < 4; k++) graphics.fill(x + 1, y - 9 + k, x + 8 - k, y - 1 - k, k % 2 == 0 ? GOLD : 0xFFD04838);
    }

    /** A shield with the colour of who holds the place; a capital wears a crown over it. */
    private static void shield(GuiGraphics graphics, int x, int y, WarPackets.Place place) {
        int colour = place.is(WarPackets.LEGION) ? LEGION : CROWN;
        int half = place.is(WarPackets.CAPITAL) ? 5 : 3;
        for (int row = -half; row <= half + 1; row++) {
            int wide = row <= 0 ? half : Math.max(0, half - row + 1);
            graphics.fill(x - wide - 1, y + row - (row == -half ? 1 : 0), x + wide + 2, y + row + 2, EDGE);
        }
        for (int row = -half; row <= half; row++) {
            int wide = row <= 0 ? half : Math.max(0, half - row);
            graphics.fill(x - wide, y + row, x + wide + 1, y + row + 1, colour);
        }
        graphics.fill(x, y - half, x + 1, y + half, 0x50FFFFFF);
        if (!place.is(WarPackets.CAPITAL)) return;
        graphics.fill(x - 5, y - half - 4, x + 6, y - half - 1, EDGE);
        for (int k = -4; k <= 4; k += 4) graphics.fill(x + k, y - half - 6, x + k + 1, y - half - 3, GOLD);
        graphics.fill(x - 4, y - half - 3, x + 5, y - half - 1, GOLD);
    }

    /** The army and, under it, the villages from the nearest. */
    private void list(GuiGraphics graphics) {
        int x = mapX + mapWidth + 10, y = mapY + 6, wide = LIST - 12;
        long legion = chart.places().stream().filter(place -> place.is(WarPackets.LEGION)).count();
        graphics.drawString(font, Component.translatable(KEY + "crown", chart.places().size() - legion), x, y, CROWN, false);
        var count = Component.translatable(KEY + "legion", legion);
        graphics.drawString(font, count, x, y + 10, LEGION, false);
        y += 23;
        var attacked = chart.places().stream().filter(place -> place.is(WarPackets.ATTACKED)).findFirst().orElse(null);
        Component news = attacked == null ? Component.translatable(KEY + "peace") : Component.translatable(KEY + (attacked.is(WarPackets.LEGION) ? "crown_marches" : "legion_marches"), attacked.name());
        for (var line : font.split(news, wide)) {
            graphics.drawString(font, line, x, y, attacked == null ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON, false);
            y += 9;
        }
        if (attacked != null) {
            int left = Math.max(0, chart.seconds() - age / 20);
            graphics.drawString(font, left == 0 ? Component.translatable(KEY + "now") : Component.translatable(KEY + "arrives", "%d:%02d".formatted(left / 60, left % 60)), x, y + 1, MedievalGui.INK, false);
            y += 11;
        }
        MedievalGui.rule(graphics, x, y + 1, wide);
        y += 5;
        var near = nearest();
        int rows = Math.max(0, (mapY + mapHeight - 4 - y) / ROW);
        scroll = Mth.clamp(scroll, 0, Math.max(0, near.size() - rows));
        for (var place : near.subList(scroll, Math.min(near.size(), scroll + rows))) {
            graphics.drawString(font, font.plainSubstrByWidth(place.name(), wide), x, y, place.is(WarPackets.LEGION) ? LEGION : CROWN, false);
            graphics.drawString(font, font.plainSubstrByWidth(where(place).getString(), wide), x, y + 9, MedievalGui.INK_SOFT, false);
            y += ROW;
        }
    }

    private List<WarPackets.Place> nearest() {
        if (!here()) return chart.places();
        return chart.places().stream().sorted(Comparator.comparingDouble(place -> Math.hypot(place.pos().getX() - minecraft.player.getX(), place.pos().getZ() - minecraft.player.getZ()))).toList();
    }

    private Component where(WarPackets.Place place) {
        if (!here()) return Component.literal(place.pos().getX() + ", " + place.pos().getZ());
        double x = place.pos().getX() - minecraft.player.getX(), z = place.pos().getZ() - minecraft.player.getZ();
        return Component.translatable(KEY + "where", (int) Math.hypot(x, z), War.direction(x, z));
    }

    private List<Component> about(WarPackets.Place place) {
        var lines = new ArrayList<Component>();
        lines.add(Component.literal(place.name()));
        lines.add(Component.translatable(KEY + (place.is(WarPackets.LEGION) ? "of_legion" : "of_crown")).withStyle(place.is(WarPackets.LEGION) ? net.minecraft.ChatFormatting.RED : net.minecraft.ChatFormatting.BLUE));
        if (!place.race().isEmpty()) lines.add(Component.translatable("character.medievalrpg.races." + place.race()).withStyle(net.minecraft.ChatFormatting.GRAY));
        if (place.is(WarPackets.FEASTS)) lines.add(Component.translatable("festival.medievalrpg.map").withStyle(net.minecraft.ChatFormatting.GOLD));
        lines.add(where(place).copy().withStyle(net.minecraft.ChatFormatting.GRAY));
        lines.add(Component.literal(place.pos().getX() + ", " + place.pos().getZ()).withStyle(net.minecraft.ChatFormatting.DARK_GRAY));
        return lines;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
        scroll -= (int) Math.signum(scrollY);
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (Keys.OPEN.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
    static final class Keys {
        static final KeyMapping OPEN = new KeyMapping("key.medievalrpg.war", KeyConflictContext.IN_GAME, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_H, "key.categories.medievalrpg");

        private Keys() {}

        @SubscribeEvent
        static void setup(FMLClientSetupEvent event) {
            WarPackets.setHandler(chart -> {
                var game = Minecraft.getInstance();
                if (game.screen instanceof WarScreen open) open.update(chart);
                else if (game.player != null && game.screen == null) game.setScreen(new WarScreen(chart));
            });
        }

        @SubscribeEvent
        static void register(RegisterKeyMappingsEvent event) {
            event.register(OPEN);
        }

        @SubscribeEvent
        static void tick(ClientTickEvent.Post event) {
            var game = Minecraft.getInstance();
            while (OPEN.consumeClick()) if (game.player != null && game.screen == null) PacketDistributor.sendToServer(new WarPackets.Ask());
        }
    }
}
