package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;

import java.util.List;
import java.util.Map;

/**
 * The named weapons of the captains and the warlord, for the creative tab. What they drop comes from their loot tables,
 * written by {@code tools/stronghold_loot.py}: a change there goes here too, and a game test compares both.
 */
public enum BossWeapon {
    GUTSPLITTER("gutsplitter", "captain/orc", Items.NETHERITE_AXE, ChatFormatting.RED,
            Map.of(Enchantments.SHARPNESS, 5, Enchantments.UNBREAKING, 3, Enchantments.EFFICIENCY, 3)),
    FILCHER("filcher", "captain/goblin", Items.DIAMOND_SWORD, ChatFormatting.YELLOW,
            Map.of(Enchantments.LOOTING, 4, Enchantments.SHARPNESS, 4, Enchantments.UNBREAKING, 3)),
    NIGHTFANG("nightfang", "captain/dark_elf", Items.NETHERITE_SWORD, ChatFormatting.LIGHT_PURPLE,
            Map.of(Enchantments.SHARPNESS, 5, Enchantments.SWEEPING_EDGE, 3, Enchantments.FIRE_ASPECT, 1, Enchantments.UNBREAKING, 3)),
    BONECRUSHER("bonecrusher", "captain/troll", Items.MACE, ChatFormatting.GREEN,
            Map.of(Enchantments.DENSITY, 4, Enchantments.WIND_BURST, 1, Enchantments.UNBREAKING, 3)),
    WORLDRENDER("worldrender", "warlord", Items.NETHERITE_AXE, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 7, Enchantments.UNBREAKING, 5, Enchantments.LOOTING, 3, Enchantments.MENDING, 1));

    private final String key;
    private final String lootTable;
    private final Item base;
    private final ChatFormatting colour;
    private final Map<ResourceKey<Enchantment>, Integer> enchantments;

    BossWeapon(String id, String lootTable, Item base, ChatFormatting colour, Map<ResourceKey<Enchantment>, Integer> enchantments) {
        this.key = "item.medievalrpg." + id;
        this.lootTable = "entities/" + lootTable;
        this.base = base;
        this.colour = colour;
        this.enchantments = enchantments;
    }

    /** The path of the loot table that drops it. */
    public String lootTable() {
        return lootTable;
    }

    public ItemStack stack(HolderLookup.Provider registries) {
        var stack = new ItemStack(base);
        var known = registries.lookupOrThrow(Registries.ENCHANTMENT);
        enchantments.forEach((enchantment, level) -> stack.enchant(known.getOrThrow(enchantment), level));
        stack.set(DataComponents.ITEM_NAME, Component.translatable(key).withStyle(colour));
        stack.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable(key + ".lore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC))));
        stack.set(DataComponents.RARITY, Rarity.EPIC);
        return stack;
    }
}
