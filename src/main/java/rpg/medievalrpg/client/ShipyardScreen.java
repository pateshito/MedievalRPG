package rpg.medievalrpg.client;

import com.mojang.blaze3d.platform.Lighting;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.DyeColor;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.SeaPackets;
import rpg.medievalrpg.networking.SeaPackets.Info;
import rpg.medievalrpg.sea.Fleet;
import rpg.medievalrpg.sea.Hull;
import rpg.medievalrpg.sea.ShipKind;
import rpg.medievalrpg.stronghold.ShipPlans;

import java.util.UUID;

/** What the shipwright shows: on the left the ships of the player and those that are built, and on the right the chosen one. */
final class ShipyardScreen extends MedievalScreen {
    private static final String KEY = "ship.medievalrpg.yard.";
    private static final int ROW = 20, LIST = 128, NAME = 28;
    private static final UUID NONE = new UUID(0, 0);

    private SeaPackets.Yard yard;
    /** One of the ships of the player, or one of those for sale. */
    @Nullable private UUID chosen;
    private int kind;
    private String typed = "";
    private float turn;

    private ShipyardScreen(SeaPackets.Yard yard) {
        super(Component.translatable(KEY + "title"));
        this.yard = yard;
        if (!yard.ships().isEmpty()) choose(yard.ships().getFirst().id());
    }

    static void receive(SeaPackets.Yard yard) {
        var game = Minecraft.getInstance();
        if (game.screen instanceof ShipyardScreen open) {
            open.yard = yard;
            if (!yard.chosen().equals(NONE)) open.choose(yard.chosen());
            else if (open.info() == null) open.chosen = null;
            open.rebuildWidgets();
        } else if (yard.opens() && game.player != null && game.screen == null) game.setScreen(new ShipyardScreen(yard));
    }

    private void choose(@Nullable UUID id) {
        chosen = id;
        var one = info();
        typed = one == null ? "" : one.name();
    }

    @Nullable
    private Info info() {
        for (var one : yard.ships()) if (one.id().equals(chosen)) return one;
        return null;
    }

    private void order(int action, int value, String text) {
        PacketDistributor.sendToServer(new SeaPackets.Order(action, chosen == null ? NONE : chosen, value, text));
    }

    @Override
    protected void init() {
        layout(400, 236);
        int foot = top + panelHeight - 28, x = left + 18 + LIST, wide = panelWidth - LIST - 30;
        button(Component.translatable("gui.done"), pressed -> onClose(), left + panelWidth - 12 - 54, foot, 54, 20);
        var one = info();
        var name = addRenderableWidget((EditBox) new MedievalEditBox(font, x + 6, top + 20, wide - (one == null ? 12 : 66), 18, Component.translatable(KEY + "name")));
        name.setMaxLength(NAME);
        name.setValue(typed);
        name.setResponder(text -> typed = text);
        if (one == null) {
            var buy = button(Component.translatable(KEY + "buy"), pressed -> order(SeaPackets.BUY, kind, typed), x, foot, 90, 20);
            buy.active = yard.ships().size() < Fleet.MOST && yard.funds() >= yard.prices().get(kind);
            if (yard.ships().size() >= Fleet.MOST) buy.setTooltip(Tooltip.create(Component.translatable(KEY + "full", Fleet.MOST)));
            return;
        }
        button(Component.translatable(KEY + "rename"), pressed -> order(SeaPackets.RENAME, 0, typed), x + wide - 56, top + 19, 50, 20);
        for (int what = 0; what < 3; what++) {
            int which = what;
            var better = button(Component.literal("+"), pressed -> order(SeaPackets.IMPROVE, which, ""), x + wide - 24, line(what), 18, 16);
            better.active = one.state() != SeaPackets.SUNK && one.better()[what] < Hull.BEST && yard.funds() >= one.prices()[what];
            better.setTooltip(Tooltip.create(Component.translatable(KEY + "improve." + what)));
        }
        boolean sunk = one.state() == SeaPackets.SUNK;
        var repair = button(Component.translatable(KEY + (sunk ? "raise" : "repair")), pressed -> order(SeaPackets.REPAIR, 0, ""), x, foot, 78, 20);
        repair.active = one.repair() > 0 && yard.funds() >= one.repair();
        repair.setTooltip(Tooltip.create(Component.translatable(KEY + (sunk ? "raise.about" : "repair.about"))));
        var bring = button(Component.translatable(KEY + "bring"), pressed -> order(SeaPackets.BRING, 0, ""), x + 81, foot, 78, 20);
        bring.active = one.state() == SeaPackets.AWAY;
        bring.setTooltip(Tooltip.create(Component.translatable(KEY + "bring.about")));
    }

    private int line(int what) {
        return top + 121 + what * 19;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + 12, top + 16, LIST, panelHeight - 28);
        MedievalGui.inset(graphics, left + 18 + LIST, top + 16, panelWidth - LIST - 30, panelHeight - 50);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        turn += delta;
        super.render(graphics, mouseX, mouseY, delta);
        int y = top + 20;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "yours", yard.ships().size(), Fleet.MOST), left + 18, y, MedievalGui.INK_SOFT);
        y += 11;
        for (var one : yard.ships()) {
            row(graphics, one.name().isEmpty() ? kindName(one.kind()) : Component.literal(one.name()), Component.translatable(KEY + "state." + one.state()), y, one.id().equals(chosen), one.state() == SeaPackets.SUNK, mouseX, mouseY);
            y += ROW;
        }
        y = sale();
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "sale"), left + 18, y - 11, MedievalGui.INK_SOFT);
        for (int k = 0; k < yard.prices().size(); k++) {
            row(graphics, kindName(k), null, y, chosen == null && kind == k, false, mouseX, mouseY);
            MedievalGui.coins(graphics, font, yard.prices().get(k), left + LIST - 38, y + 6, MedievalGui.INK_SOFT);
            y += ROW;
        }
        MedievalGui.coins(graphics, font, yard.funds(), left + 18, top + panelHeight - 24, MedievalGui.INK);
        var one = info();
        int x = left + 18 + LIST, wide = panelWidth - LIST - 30;
        var kind = ShipKind.byId(one == null ? this.kind : one.kind());
        if (typed.isEmpty() && !(getFocused() instanceof EditBox)) graphics.drawString(font, Component.translatable(KEY + "name"), x + 11, top + 25, MedievalGui.INK_SOFT, false);
        portrait(graphics, new ShipPlans.Look(kind, one == null ? 0 : one.better()[Hull.BATTERY], 3, DyeColor.byId(one == null ? 0 : one.cloth()), false), x + 6, top + 41, 118, 76);
        if (one == null) offer(graphics, kind, x, wide);
        else mine(graphics, one, kind, x, wide, mouseX, mouseY);
    }

    private int sale() {
        return top + panelHeight - 32 - ROW * yard.prices().size();
    }

    private static Component kindName(int kind) {
        return Component.translatable("ship.medievalrpg.kind." + ShipKind.byId(kind).getSerializedName());
    }

    private void row(GuiGraphics graphics, Component name, @Nullable Component small, int y, boolean mine, boolean bad, int mouseX, int mouseY) {
        int x = left + 16, wide = LIST - 8;
        boolean over = mouseX >= x && mouseX < x + wide && mouseY >= y && mouseY < y + ROW - 1;
        graphics.fill(x, y, x + wide, y + ROW - 1, mine ? MedievalGui.CRIMSON : over ? MedievalGui.GOLD : 0xFF8B6B47);
        graphics.fill(x + 1, y + 1, x + wide - 1, y + ROW - 2, bad ? 0xFFE2C0A4 : 0xFFF3E3BE);
        graphics.drawString(font, font.plainSubstrByWidth(name.getString(), wide - 10), x + 5, y + (small == null ? 6 : 2), MedievalGui.INK, false);
        if (small != null) graphics.drawString(font, font.plainSubstrByWidth(small.getString(), wide - 10), x + 5, y + 10, bad ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT, false);
    }

    /** What one that is not built yet would be like. */
    private void offer(GuiGraphics graphics, ShipKind kind, int x, int wide) {
        int at = x + 130, y = top + 44;
        MedievalGui.ink(graphics, font, kindName(kind.ordinal()), at, y, MedievalGui.CRIMSON);
        String[] what = {"hull", "speed", "turning", "guns", "hold"};
        double[] part = {kind.health / 380, (kind.speed - 0.2) / 0.22, kind.turn / 1.8, kind.guns / 5.0, kind.hold / 54.0};
        for (int k = 0; k < what.length; k++) {
            y += 13;
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "stat." + what[k]), at, y, MedievalGui.INK_SOFT);
            MedievalGui.bar(graphics, at + 52, y + 2, wide - 190, 5, Math.min(1, part[k]));
        }
        y = top + 124;
        for (var line : font.split(Component.translatable("ship.medievalrpg.about." + kind.getSerializedName()), wide - 14)) {
            graphics.drawString(font, line, x + 7, y, MedievalGui.INK, false);
            y += 9;
        }
        y += 3;
        for (var line : font.split(Component.translatable("ship.medievalrpg.about.all"), wide - 14)) {
            graphics.drawString(font, line, x + 7, y, MedievalGui.INK_SOFT, false);
            y += 9;
        }
        MedievalGui.coins(graphics, font, yard.prices().get(kind.ordinal()), x + 96, top + panelHeight - 22, yard.funds() >= yard.prices().get(kind.ordinal()) ? MedievalGui.INK : MedievalGui.CRIMSON);
    }

    private void mine(GuiGraphics graphics, Info one, ShipKind kind, int x, int wide, int mouseX, int mouseY) {
        int at = x + 130, y = top + 44;
        MedievalGui.ink(graphics, font, kindName(one.kind()), at, y, MedievalGui.CRIMSON);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "health", Math.round(one.health()), Math.round(one.most())), at, y + 13, MedievalGui.INK_SOFT);
        MedievalGui.bar(graphics, at, y + 23, wide - 138, 5, one.health() / one.most());
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "cargo", one.cargo(), kind.hold), at, y + 32, MedievalGui.INK_SOFT);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "guns", kind.guns(one.better()[Hull.BATTERY])), at, y + 43, MedievalGui.INK_SOFT);
        if (one.repair() > 0) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + (one.state() == SeaPackets.SUNK ? "raise_cost" : "repair_cost")), at, y + 54, MedievalGui.CRIMSON);
            MedievalGui.coins(graphics, font, one.repair(), at, y + 65, yard.funds() >= one.repair() ? MedievalGui.INK : MedievalGui.CRIMSON);
        }
        for (int what = 0; what < 3; what++) {
            int line = line(what);
            graphics.drawString(font, Component.translatable(KEY + "better." + what), x + 7, line + 4, MedievalGui.INK, false);
            for (int k = 0; k < Hull.BEST; k++) {
                graphics.fill(x + 76 + k * 11, line + 3, x + 85 + k * 11, line + 12, 0xFF6B4A2C);
                graphics.fill(x + 77 + k * 11, line + 4, x + 84 + k * 11, line + 11, k < one.better()[what] ? 0xFFE0B040 : 0xFFDCC79C);
            }
            if (one.better()[what] < Hull.BEST) MedievalGui.coins(graphics, font, one.prices()[what], x + 118, line + 4, yard.funds() >= one.prices()[what] ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON);
            else graphics.drawString(font, Component.translatable(KEY + "best"), x + 118, line + 4, 0xFFB07A1E, false);
        }
        int dye = dye(mouseX, mouseY);
        for (int k = 0; k < 16; k++) {
            int cx = x + 7 + k * 13, cy = line(3) + 2;
            boolean worn = k == one.cloth();
            graphics.fill(cx, cy, cx + 12, cy + 10, worn ? MedievalGui.CRIMSON : k == dye ? MedievalGui.GOLD : 0xFF6B4A2C);
            graphics.fill(cx + 1, cy + 1, cx + 11, cy + 9, 0xFF000000 | DyeColor.byId(k).getTextureDiffuseColor());
        }
        if (dye >= 0) graphics.renderTooltip(font, Component.translatable(KEY + "paint", Component.translatable("color.minecraft." + DyeColor.byId(dye).getName())), mouseX, mouseY);
    }

    private int dye(double mouseX, double mouseY) {
        double x = mouseX - (left + 18 + LIST + 7), y = mouseY - line(3) - 2;
        return info() == null || x < 0 || x >= 16 * 13 || y < 0 || y >= 10 ? -1 : (int) (x / 13);
    }

    /** The ship itself, turning slowly before the sea. */
    private void portrait(GuiGraphics graphics, ShipPlans.Look look, int x, int y, int wide, int high) {
        graphics.fillGradient(x, y, x + wide, y + high * 3 / 4, 0xFFBFD9E6, 0xFFE9E2C6);
        graphics.fillGradient(x, y + high * 3 / 4, x + wide, y + high, 0xFF3E7C99, 0xFF22506C);
        var model = ShipModel.of(look);
        graphics.enableScissor(x, y, x + wide, y + high);
        var pose = graphics.pose();
        pose.pushPose();
        float size = Math.min((high - 8F) / (model.plan.top() + 3), (wide - 8F) / (model.plan.length() * 2 + 9));
        pose.translate(x + wide / 2F, y + high * 0.84F, 220);
        pose.scale(size, -size, size);
        pose.mulPose(Axis.XP.rotationDegrees(9));
        pose.mulPose(Axis.YP.rotationDegrees(turn * 0.8F + 60));
        graphics.flush();
        Lighting.setupLevel();
        var buffer = graphics.bufferSource().getBuffer(RenderType.entityCutout(TextureAtlas.LOCATION_BLOCKS));
        model.draw(pose.last(), new Bright(buffer), turn, 1, ShipModel.Part.ALL);
        graphics.flush();
        Lighting.setupFor3DItems();
        pose.popPose();
        graphics.disableScissor();
        graphics.renderOutline(x, y, wide, high, 0xFF6B4A2C);
    }

    /** On a screen it is always day. */
    private record Bright(VertexConsumer to) implements VertexConsumer {
        @Override
        public void addVertex(float x, float y, float z, int colour, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            to.addVertex(x, y, z, colour, u, v, overlay, 0xF000F0, nx, ny, nz);
        }

        @Override
        public VertexConsumer addVertex(float x, float y, float z) {
            return to.addVertex(x, y, z);
        }

        @Override
        public VertexConsumer setColor(int red, int green, int blue, int alpha) {
            return to.setColor(red, green, blue, alpha);
        }

        @Override
        public VertexConsumer setUv(float u, float v) {
            return to.setUv(u, v);
        }

        @Override
        public VertexConsumer setUv1(int u, int v) {
            return to.setUv1(u, v);
        }

        @Override
        public VertexConsumer setUv2(int u, int v) {
            return to.setUv2(u, v);
        }

        @Override
        public VertexConsumer setNormal(float x, float y, float z) {
            return to.setNormal(x, y, z);
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        int dye = dye(mouseX, mouseY);
        if (dye >= 0) {
            order(SeaPackets.PAINT, dye, "");
            return true;
        }
        if (mouseX >= left + 16 && mouseX < left + 8 + LIST) {
            int own = (int) Math.floor((mouseY - top - 31) / ROW), offered = (int) Math.floor((mouseY - sale()) / ROW);
            if (own >= 0 && own < yard.ships().size()) choose(yard.ships().get(own).id());
            else if (offered >= 0 && offered < yard.prices().size()) {
                choose(null);
                kind = offered;
            } else return super.mouseClicked(mouseX, mouseY, button);
            rebuildWidgets();
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
