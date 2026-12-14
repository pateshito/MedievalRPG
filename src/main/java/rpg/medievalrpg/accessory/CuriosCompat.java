package rpg.medievalrpg.accessory;

import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import top.theillusivec4.curios.api.CuriosApi;

/** Only loaded when Curios is installed; never reference it unless {@link Accessories#external()} is true. */
final class CuriosCompat {
    private CuriosCompat() {}

    static boolean wearing(Player player, Item item) {
        return CuriosApi.getCuriosInventory(player).map(inventory -> inventory.isEquipped(item)).orElse(false);
    }
}
