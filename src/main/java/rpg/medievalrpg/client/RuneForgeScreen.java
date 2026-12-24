package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.bench.BenchMenu;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.rune.ForgeState;
import rpg.medievalrpg.rune.RuneForgeMenu;
import rpg.medievalrpg.rune.RuneItems;
import rpg.medievalrpg.rune.RuneSmith;

import java.util.ArrayList;
import java.util.List;

/** The bench of the dwarves: the runes of each piece. The bar is what is left to the next forging level. */
final class RuneForgeScreen extends BenchScreen<RuneForgeMenu> {
    private static final int TEXT_X = BenchMenu.WORK_X + RuneForgeMenu.RUNES * 18 + 4;
    private static final int LOCKED = 0xA0251A14;

    RuneForgeScreen(RuneForgeMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "dwarf");
    }

    private ForgeState state() {
        return RuneSmith.state(minecraft.player);
    }

    @Override
    protected void headings(GuiGraphics graphics, int x, int y) {
        MedievalGui.ink(graphics, font, text("runes"), x + BenchMenu.WORK_X, y, MedievalGui.CRIMSON);
    }

    @Override
    protected void details(GuiGraphics graphics, int row, ItemStack piece, int x, int y) {
        int runes = RuneSmith.runes(piece).size();
        MedievalGui.ink(graphics, font, Component.literal(runes + "/" + Math.max(runes, state().slots())), x + TEXT_X, y + 4, runes > 0 ? MedievalGui.INK : MedievalGui.INK_SOFT);
    }

    @Override
    protected int used() {
        var state = state();
        return state.level() == ForgeState.MAX_LEVEL ? 1 : state.xp() - ForgeState.start(state.level());
    }

    @Override
    protected int limit() {
        int level = state().level();
        return level == ForgeState.MAX_LEVEL ? 1 : ForgeState.start(level + 1) - ForgeState.start(level);
    }

    @Override
    protected List<Component> meaning() {
        var state = state();
        var lines = new ArrayList<Component>();
        lines.add(text("level", state.level()).withStyle(ChatFormatting.GOLD));
        lines.add(state.level() == ForgeState.MAX_LEVEL ? text("master") : text("used", used(), limit()));
        lines.add(text("slots", state.slots()).withStyle(ChatFormatting.GRAY));
        lines.add(text("learn").withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        super.renderSlot(graphics, slot);
        if (slot instanceof RuneForgeMenu.Engraved engraved && engraved.locked() > 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, LOCKED);
    }

    @Override
    protected List<Component> about(Slot slot, ItemStack carried) {
        if (!carried.isEmpty()) {
            var plan = menu.plan(slot, carried);
            return List.of(plan.text().copy().withStyle(plan.possible() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        if (!(slot instanceof RuneForgeMenu.Engraved engraved)) return List.of();
        var rune = engraved.rune();
        if (rune == null) {
            return List.of(text("rune_slot").withStyle(ChatFormatting.GOLD),
                    (engraved.locked() > 0 ? text("locked", engraved.locked()) : text("rune_slot.what")).withStyle(ChatFormatting.GRAY));
        }
        return List.of(rune.title(), rune.effect().withStyle(ChatFormatting.GRAY),
                text("extract", RuneForgeMenu.EXTRACTION, RuneItems.RUNESTONE.get().getDescription()).withStyle(menu.canExtract() ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
