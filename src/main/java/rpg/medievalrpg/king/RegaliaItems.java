package rpg.medievalrpg.king;

import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.Ingredient;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/**
 * What the king wears: a crown, a cuirass with a mantle of ermine, leggings and boots. It is his alone: no recipe, chest
 * or tab has it and he never drops it. Its textures and icons are drawn by {@code tools/royal_art.py}.
 */
public final class RegaliaItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Medievalrpg.MODID);
    /** Seven points in all, those of the golden helmet and cuirass he used to wear: his duel stays as hard as it was. */
    private static final Holder<ArmorMaterial> ROYAL = MATERIALS.register("royal", () -> new ArmorMaterial(
            Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 5, ArmorItem.Type.LEGGINGS, 0, ArmorItem.Type.BOOTS, 0, ArmorItem.Type.BODY, 0),
            0, SoundEvents.ARMOR_EQUIP_GOLD, () -> Ingredient.EMPTY,
            List.of(new ArmorMaterial.Layer(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "royal"))), 0, 0));
    private static final Map<EquipmentSlot, DeferredItem<ArmorItem>> PIECES = new EnumMap<>(EquipmentSlot.class);

    static {
        piece("royal_crown", ArmorItem.Type.HELMET);
        piece("royal_cuirass", ArmorItem.Type.CHESTPLATE);
        piece("royal_leggings", ArmorItem.Type.LEGGINGS);
        piece("royal_boots", ArmorItem.Type.BOOTS);
    }

    private RegaliaItems() {}

    private static void piece(String name, ArmorItem.Type type) {
        PIECES.put(type.getSlot(), ITEMS.registerItem(name, properties -> new ArmorItem(ROYAL, type, properties),
                new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.EPIC)));
    }

    public static List<Item> items() {
        return PIECES.values().stream().<Item>map(DeferredItem::get).toList();
    }

    /** Puts it on {@code king}, instead of whatever he wore. */
    static void dress(Mob king) {
        PIECES.forEach((slot, piece) -> {
            if (!king.getItemBySlot(slot).is(piece.get())) king.setItemSlot(slot, new ItemStack(piece.get()));
            king.setDropChance(slot, 0);
        });
    }

    public static void register(IEventBus bus) {
        MATERIALS.register(bus);
        ITEMS.register(bus);
    }
}
