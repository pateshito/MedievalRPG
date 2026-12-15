package rpg.medievalrpg.accessory;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.CoinPouchItem;
import rpg.medievalrpg.item.TravelersCloakItem;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;
import top.theillusivec4.curios.api.type.capability.ICurioItem;

/**
 * Accessories are worn in Curios slots: the coin pouch in {@code belt}, the traveler's cloak in {@code back}
 * (see the {@code curios} item tags and {@code medievalrpg/curios/entities/player.json}). The mod has no slots of its own.
 */
public final class Accessories {
    public static final String BELT = "belt";
    public static final String BACK_SLOT = "back";
    public static final TagKey<Item> BACK = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "back_accessories"));
    static final ResourceLocation CLOAK_SPEED = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "travelers_cloak");

    /** Lets the pouch and the cloak be put on by right-clicking them, as with armour. */
    private static final ICurioItem WEARABLE = new ICurioItem() {
        @Override
        public boolean canEquipFromUse(SlotContext context, ItemStack stack) {
            return true;
        }
    };

    private Accessories() {}

    public static void onCommonSetup(FMLCommonSetupEvent event) {
        event.enqueueWork(() -> {
            CuriosApi.registerCurio(ModItems.coinPouch(), WEARABLE);
            CuriosApi.registerCurio(ModItems.travelersCloak(), WEARABLE);
        });
    }

    public static boolean fitsBack(ItemStack stack) {
        return stack.is(BACK);
    }

    // The slots are read directly: Curios caches its find* lookups, so they can miss a change made this tick.

    /** The first stack worn in any slot (or only in {@code slot}, when not null) that matches; empty when none. */
    private static ItemStack worn(Player player, String slot, java.util.function.Predicate<ItemStack> filter) {
        var inventory = CuriosApi.getCuriosInventory(player);
        if (inventory.isEmpty()) return ItemStack.EMPTY;
        for (var entry : inventory.get().getCurios().entrySet()) {
            if (slot != null && !slot.equals(entry.getKey())) continue;
            var stacks = entry.getValue().getStacks();
            for (int index = 0; index < stacks.getSlots(); index++) {
                var stack = stacks.getStackInSlot(index);
                if (!stack.isEmpty() && filter.test(stack)) return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    public static boolean wearing(Player player, Item item) {
        return !worn(player, null, stack -> stack.is(item)).isEmpty();
    }

    /** The coin pouch worn in the belt slot, or an empty stack. Changing it in place changes the worn pouch. */
    public static ItemStack pouch(Player player) {
        return worn(player, BELT, stack -> stack.getItem() instanceof CoinPouchItem);
    }

    /** Puts {@code stack} in the first empty slot of the given Curios type; false when there is none. */
    public static boolean equip(Player player, String slot, ItemStack stack) {
        var handler = CuriosApi.getCuriosInventory(player).flatMap(inventory -> inventory.getStacksHandler(slot));
        if (handler.isEmpty()) return false;
        var stacks = handler.get().getStacks();
        for (int index = 0; index < stacks.getSlots(); index++) {
            if (stacks.getStackInSlot(index).isEmpty()) {
                stacks.setStackInSlot(index, stack);
                return true;
            }
        }
        return false;
    }

    /** Takes every worn {@code item} off and returns how many were removed. */
    public static int unequip(Player player, Item item) {
        var inventory = CuriosApi.getCuriosInventory(player);
        if (inventory.isEmpty()) return 0;
        int removed = 0;
        for (var handler : inventory.get().getCurios().values()) {
            var stacks = handler.getStacks();
            for (int index = 0; index < stacks.getSlots(); index++) {
                if (stacks.getStackInSlot(index).is(item)) {
                    stacks.setStackInSlot(index, ItemStack.EMPTY);
                    removed++;
                }
            }
        }
        return removed;
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        migrate(player);
        var speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean cloak = wearing(player, ModItems.travelersCloak());
        if (cloak && !speed.hasModifier(CLOAK_SPEED)) {
            speed.addTransientModifier(new AttributeModifier(CLOAK_SPEED, TravelersCloakItem.SPEED_BONUS,
                    AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        } else if (!cloak && speed.hasModifier(CLOAK_SPEED)) {
            speed.removeModifier(CLOAK_SPEED);
        }
    }

    /** Moves what older versions kept in their own pouch and back slots into Curios, or else into the inventory. */
    static void migrate(Player player) {
        migrate(player, ModAttachments.LEGACY_POUCH.get(), BELT);
        migrate(player, ModAttachments.LEGACY_BACK.get(), BACK_SLOT);
    }

    private static void migrate(Player player, net.neoforged.neoforge.attachment.AttachmentType<ItemStack> legacy, String slot) {
        if (!player.hasData(legacy)) return;
        var stack = player.getData(legacy);
        player.removeData(legacy);
        if (stack.isEmpty() || equip(player, slot, stack)) return;
        if (!player.getInventory().add(stack)) {
            player.drop(stack, false);
        }
    }
}
