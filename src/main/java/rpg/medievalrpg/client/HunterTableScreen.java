package rpg.medievalrpg.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import rpg.medievalrpg.bench.BenchMenu;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.hunter.Hunter;
import rpg.medievalrpg.hunter.HunterGear;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.HunterTableMenu;
import rpg.medievalrpg.hunter.Mix;

import java.util.ArrayList;
import java.util.List;

/** The bench of the humans: the essences of each piece and how many times it was improved. */
final class HunterTableScreen extends BenchScreen<HunterTableMenu> {
    private static final int TEXT_X = HunterTableMenu.IMPROVE_X + 22;
    private static final int LOCKED = 0xA0251A14, MIX = 0xFF7A3FA0;

    HunterTableScreen(HunterTableMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, "human");
    }

    @Override
    protected void headings(GuiGraphics graphics, int x, int y) {
        MedievalGui.ink(graphics, font, text("essences"), x + BenchMenu.WORK_X, y, MedievalGui.CRIMSON);
        MedievalGui.ink(graphics, font, text("improve"), x + HunterTableMenu.IMPROVE_X, y, MedievalGui.CRIMSON);
    }

    @Override
    protected void details(GuiGraphics graphics, int row, ItemStack piece, int x, int y) {
        var gear = HunterGear.of(piece);
        int made = gear.improvements().size();
        MedievalGui.ink(graphics, font, Component.literal("+" + made), x + TEXT_X, y + 4, made > 0 ? MedievalGui.INK : MedievalGui.INK_SOFT);
        if (!Mix.in(gear.essences()).isEmpty()) MedievalGui.ink(graphics, font, Component.literal("✦"), x + TEXT_X + 22, y + 4, MIX);
    }

    /** With the weapon on the table or, without one, that in the hand. */
    private Hunter.Loadout loadout() {
        var weapon = menu.piece(HunterTableMenu.WEAPON);
        return Hunter.loadout(minecraft.player, weapon.isEmpty() ? minecraft.player.getMainHandItem() : weapon);
    }

    @Override
    protected int used() {
        return loadout().used();
    }

    @Override
    protected int limit() {
        return Hunter.state(minecraft.player).points();
    }

    @Override
    protected List<Component> meaning() {
        var lines = new ArrayList<Component>();
        int level = Hunter.state(minecraft.player).level(), asleep = loadout().asleep();
        lines.add(Component.translatable("hunter.medievalrpg.level", level, Hunter.title(level)).withStyle(ChatFormatting.GOLD));
        lines.add(text("used", used(), limit()));
        if (asleep > 0) lines.add(text("asleep", asleep).withStyle(ChatFormatting.RED));
        return lines;
    }

    @Override
    protected void renderSlot(GuiGraphics graphics, Slot slot) {
        super.renderSlot(graphics, slot);
        if (slot instanceof HunterTableMenu.Grafted grafted && grafted.locked() > 0) graphics.fill(slot.x, slot.y, slot.x + 16, slot.y + 16, LOCKED);
    }

    @Override
    protected List<Component> about(Slot slot, ItemStack carried) {
        if (!carried.isEmpty()) {
            var plan = menu.plan(slot, carried);
            return List.of(plan.text().copy().withStyle(plan.possible() ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        var lines = new ArrayList<Component>();
        var gear = HunterGear.of(menu.piece(((BenchMenu.Work) slot).row()));
        boolean weapon = ((BenchMenu.Work) slot).row() == HunterTableMenu.WEAPON;
        if (slot instanceof HunterTableMenu.Grafted grafted) {
            var essence = grafted.essence();
            if (essence == null) {
                lines.add(text("essence_slot").withStyle(ChatFormatting.GOLD));
                lines.add((grafted.locked() > 0 ? text("locked", grafted.locked()) : text("essence_slot.what")).withStyle(ChatFormatting.GRAY));
                return lines;
            }
            lines.add(essence.title().copy().withStyle(style -> style.withColor(essence.color())));
            lines.add(essence.effect(weapon).copy().withStyle(ChatFormatting.GRAY));
            for (var mix : Mix.in(gear.essences())) {
                if (!mix.has(essence)) continue;
                lines.add(Component.literal("✦ ").append(mix.title()).withStyle(ChatFormatting.LIGHT_PURPLE));
                lines.add(mix.effect(weapon).copy().withStyle(ChatFormatting.GRAY));
            }
            lines.add(text("extract", HunterTableMenu.EXTRACTION, HunterItems.material(essence).getDescription())
                    .withStyle(menu.canExtract(essence) ? ChatFormatting.GREEN : ChatFormatting.RED));
            return lines;
        }
        int made = gear.improvements().size(), most = Hunter.state(minecraft.player).improvements();
        lines.add(text("improve_slot", made, most).withStyle(ChatFormatting.GOLD));
        lines.add((made < most ? text("improve_slot.what", HunterTableMenu.price(made)) : text("improve_slot.most")).withStyle(ChatFormatting.GRAY));
        for (var prey : gear.improvements()) lines.add(Component.literal("· ").append(prey.title()).withStyle(ChatFormatting.DARK_GRAY));
        return lines;
    }
}
