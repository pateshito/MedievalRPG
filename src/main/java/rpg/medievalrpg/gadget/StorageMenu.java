package rpg.medievalrpg.gadget;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.List;

/** What the backpack and the pockets of the player hold, together, over the inventory. */
public final class StorageMenu extends AbstractContainerMenu {
    public static final int WIDTH = 190;
    public static final int LEFT = 15;
    private static final int TOP = 24;
    private static final int LABEL = 11;

    /** A gadget and the height of its name; its slots are under it. */
    public record Section(Gadget gadget, int y) {}

    private final List<Section> sections = new ArrayList<>();
    private final List<GadgetStorage.Inside> insides = new ArrayList<>();
    private final Player player;
    private final int stored;
    private final int height;

    static StorageMenu fromNetwork(int id, Inventory inventory, RegistryFriendlyByteBuf buffer) {
        return new StorageMenu(id, inventory, buffer.readBoolean(), buffer.readBoolean());
    }

    StorageMenu(int id, Inventory inventory, boolean backpack, boolean pockets) {
        super(Gadgets.STORAGE_MENU.get(), id);
        player = inventory.player;
        int y = TOP;
        for (var kind : GadgetStorage.KINDS) {
            if (!(kind == Gadget.BACKPACK ? backpack : pockets)) continue;
            sections.add(new Section(kind, y));
            Container container;
            if (player.level().isClientSide()) {
                container = new SimpleContainer(kind.slots());
            } else {
                var inside = new GadgetStorage.Inside(player.getItemBySlot(kind.slot()), kind.slots());
                insides.add(inside);
                container = inside;
            }
            for (int i = 0; i < kind.slots(); i++) {
                addSlot(new Slot(container, i, LEFT + i % 9 * 18, y + LABEL + i / 9 * 18) {
                    @Override
                    public boolean mayPlace(ItemStack stack) {
                        return GadgetStorage.accepts(stack);
                    }
                });
            }
            y += LABEL + kind.slots() / 9 * 18 + 5;
        }
        stored = slots.size();
        y += 5;
        for (int i = 0; i < 27; i++) addSlot(new Slot(inventory, i + 9, LEFT + i % 9 * 18, y + i / 9 * 18));
        for (int i = 0; i < 9; i++) addSlot(new Slot(inventory, i, LEFT + i * 18, y + 58));
        height = y + 58 + 28;
    }

    public List<Section> sections() {
        return sections;
    }

    public int height() {
        return height;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        var slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        var stack = slot.getItem();
        var before = stack.copy();
        if (index < stored ? !moveItemStackTo(stack, stored, slots.size(), true) : !moveItemStackTo(stack, 0, stored, false)) return ItemStack.EMPTY;
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY, before);
        else slot.setChanged();
        return before;
    }

    /** Closed as soon as a piece is taken off or changed for another. */
    @Override
    public boolean stillValid(Player player) {
        if (player.level().isClientSide()) return true;
        for (int i = 0; i < sections.size(); i++) {
            var gadget = sections.get(i).gadget();
            if (player.getItemBySlot(gadget.slot()) != insides.get(i).piece || !Gadgets.wears(player, gadget)) return false;
        }
        return true;
    }
}
