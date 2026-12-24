package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.client.gui.MedievalButton;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.RobotPackets;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.Specialty;

import java.util.Optional;

/** Where an engineer sees what they can specialise in and chooses: the four on the left, and what the open one gives on the right. */
final class SpecialtyScreen extends MedievalScreen {
    private static final String KEY = "specialty.medievalrpg.";
    private static final int LIST = 104, GREEN = 0xFF2F6B2A;
    private final Screen before;
    private Specialty open;
    private Optional<Specialty> shown = Optional.empty();
    private MedievalButton choose;

    SpecialtyScreen(Screen before) {
        super(Component.translatable(KEY + "title"));
        this.before = before;
    }

    private Optional<Specialty> mine() {
        return minecraft.player.getData(ModAttachments.SPECIALTY);
    }

    private int level() {
        var snapshot = ProgressionClient.snapshot(minecraft);
        return snapshot == null ? 0 : snapshot.state().level();
    }

    @Override
    protected void init() {
        layout(340, 226);
        shown = mine();
        if (open == null) open = shown.orElse(Specialty.ARTILLERY);
        int y = top + 24;
        for (var specialty : Specialty.values()) {
            button(specialty.title(), pressed -> {
                open = specialty;
                rebuildWidgets();
            }, left + 32, y, LIST - 20, 18).selected(specialty == open);
            y += 24;
        }
        boolean had = shown.filter(open::equals).isPresent();
        choose = button(Component.translatable(KEY + (had ? "yours" : shown.isPresent() ? "change" : "choose")),
                pressed -> PacketDistributor.sendToServer(new RobotPackets.Choose(open)), left + LIST + 22, top + panelHeight - 28, panelWidth - LIST - 34, 18);
        choose.active = !had && level() >= Specialty.level(1)
                && (shown.isEmpty() || minecraft.player.hasInfiniteMaterials() || minecraft.player.getInventory().countItem(Robots.GEAR.get()) >= Specialty.CHANGE);
        button(Component.translatable("trade.medievalrpg.close"), pressed -> onClose(), left + 12, top + panelHeight - 28, LIST, 18);
    }

    @Override
    public void tick() {
        super.tick();
        if (!mine().equals(shown)) rebuildWidgets();
    }

    @Override
    public void onClose() {
        minecraft.setScreen(before);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int y = top + 24;
        for (var specialty : Specialty.values()) {
            graphics.renderItem(specialty.icon(), left + 13, y + 1);
            graphics.fill(left + 32, y + 18, left + 12 + LIST, y + 20, 0xFF000000 | specialty.color());
            y += 24;
        }
        int x = left + LIST + 22, width = panelWidth - LIST - 34;
        MedievalGui.inset(graphics, x - 4, top + 20, width + 4, panelHeight - 52);
        width -= 4;
        y = write(graphics, open.about(), x, top + 26, width, MedievalGui.INK) + 3;
        for (int rank = 1; rank <= Specialty.RANKS; rank++) {
            int asked = Specialty.level(rank);
            y = write(graphics, Component.translatable(KEY + "at_level", asked, open.perk(rank)), x, y, width, level() >= asked ? GREEN : MedievalGui.INK_SOFT) + 2;
        }
        y = write(graphics, Component.translatable(KEY + "exclusives"), x, y + 2, width, MedievalGui.CRIMSON) + 1;
        ItemStack hovered = ItemStack.EMPTY;
        for (int i = 0; i < open.exclusives().size(); i++) {
            var stack = new ItemStack(open.exclusives().get(i));
            int asked = Specialty.level(i + 1);
            graphics.renderItem(stack, x, y);
            if (mouseX >= x && mouseX < x + width && mouseY >= y && mouseY < y + 17) hovered = stack;
            write(graphics, Component.translatable(KEY + "at_level", asked, stack.getHoverName()), x + 20, y + 5, width - 20, level() >= asked ? GREEN : MedievalGui.INK_SOFT);
            y += 18;
        }
        var note = level() < Specialty.level(1) ? Component.translatable(KEY + "too_soon", Specialty.level(1))
                : shown.isPresent() && shown.get() != open ? Component.translatable(KEY + "change_cost", Specialty.CHANGE, Robots.GEAR.get().getDescription()) : null;
        if (note != null) write(graphics, note, x, y + 3, width, MedievalGui.INK_SOFT);
        if (!hovered.isEmpty()) graphics.renderTooltip(font, hovered, mouseX, mouseY);
    }

    /** Writes {@code text} in lines and returns where the next one goes. */
    private int write(GuiGraphics graphics, Component text, int x, int y, int width, int color) {
        for (var line : font.split(text, width)) {
            graphics.drawString(font, line, x, y, color, false);
            y += 10;
        }
        return y;
    }
}
