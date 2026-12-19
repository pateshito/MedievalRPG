package rpg.medievalrpg.client;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractButton;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.narration.NarrationElementOutput;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EquipmentSlot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.RaceLooks;

/**
 * A small eye beside each armour slot of the inventory: click it to show or hide that piece on your character. The
 * armour still protects; only its look goes. Everyone sees the choice.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class ArmorToggles {
    private static final EquipmentSlot[] SLOTS = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    private static final int SIZE = 7;

    private ArmorToggles() {}

    @SubscribeEvent
    public static void addButtons(ScreenEvent.Init.Post event) {
        if (event.getScreen() instanceof InventoryScreen screen) {
            for (int i = 0; i < SLOTS.length; i++) {
                event.addListener(new Toggle(screen, SLOTS[i], i));
            }
        }
    }

    private static final class Toggle extends AbstractButton {
        private final InventoryScreen screen;
        private final EquipmentSlot slot;
        private final int row;
        private boolean shownHidden;

        Toggle(InventoryScreen screen, EquipmentSlot slot, int row) {
            super(0, 0, SIZE, SIZE, Component.empty());
            this.screen = screen;
            this.slot = slot;
            this.row = row;
            place();
        }

        /** Beside the slot, at the left edge of the character box; follows the window when the recipe book opens. */
        private void place() {
            setX(screen.getGuiLeft() + 26);
            setY(screen.getGuiTop() + 8 + row * 18);
        }

        @Override
        public void onPress() {
            RaceLooks.toggleOwn(slot);
        }

        @Override
        protected void renderWidget(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
            place();
            boolean hidden = RaceLooks.ownHides(slot);
            if (hidden != shownHidden || getTooltip() == null) {
                shownHidden = hidden;
                setTooltip(Tooltip.create(Component.translatable("armor.medievalrpg." + (hidden ? "show" : "hide"),
                        Component.translatable("armor.medievalrpg.slot." + slot.getName()))));
            }
            int x = getX(), y = getY();
            int frame = isHoveredOrFocused() ? 0xFFF6E4BE : 0xFF37251B;
            graphics.fill(x, y, x + SIZE, y + SIZE, frame);
            graphics.fill(x + 1, y + 1, x + SIZE - 1, y + SIZE - 1, hidden ? 0xFF6B5A4A : 0xFFD2B994);
            // An eye: the white and the pupil; crossed out when the piece is hidden.
            graphics.fill(x + 2, y + 3, x + 5, y + 4, hidden ? 0xFF9A8A78 : 0xFFFFFFFF);
            graphics.fill(x + 3, y + 2, x + 4, y + 5, hidden ? 0xFF9A8A78 : 0xFF37251B);
            if (hidden) {
                for (int i = 1; i < SIZE - 1; i++) {
                    graphics.fill(x + i, y + i, x + i + 1, y + i + 1, 0xFF8E2A22);
                }
            }
        }

        @Override
        protected void updateWidgetNarration(NarrationElementOutput output) {
            defaultButtonNarrationText(output);
        }
    }
}
