package rpg.medievalrpg.accessory;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.fml.ModList;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.TravelersCloakItem;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.registry.ModItems;

/**
 * The mod's own accessory slots. When an accessories mod with a Curios-compatible API is installed the built-in
 * slot steps aside: the same items are worn in that mod's slots (see the curios item tags) and effects read from there.
 */
public final class Accessories {
    public static final TagKey<Item> BACK = TagKey.create(Registries.ITEM,
            ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "back_accessories"));
    static final ResourceLocation CLOAK_SPEED = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "travelers_cloak");
    private static Boolean external;

    private Accessories() {}

    /** True when Curios (or a mod providing its API) handles accessories instead of the built-in slot. */
    public static boolean external() {
        if (external == null) {
            external = ModList.get() != null && ModList.get().isLoaded("curios");
        }
        return external;
    }

    public static boolean fitsBack(ItemStack stack) {
        return stack.is(BACK);
    }

    public static boolean wearing(Player player, Item item) {
        return player.getData(ModAttachments.EQUIPPED_BACK).is(item)
                || external() && CuriosCompat.wearing(player, item);
    }

    public static void onPlayerTick(PlayerTickEvent.Post event) {
        var player = event.getEntity();
        if (player.level().isClientSide()) {
            return;
        }
        if (external() && !player.getData(ModAttachments.EQUIPPED_BACK).isEmpty()) {
            // The built-in slot is hidden while Curios is present: hand back anything left in it.
            var stack = player.getData(ModAttachments.EQUIPPED_BACK);
            player.setData(ModAttachments.EQUIPPED_BACK, ItemStack.EMPTY);
            if (!player.getInventory().add(stack)) {
                player.drop(stack, false);
            }
        }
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
}
