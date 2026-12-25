package rpg.medievalrpg.stronghold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.Enchantments;
import org.jetbrains.annotations.Nullable;

import java.util.List;
import java.util.Map;

/**
 * The named weapons of the captains and the lords, for the creative tab. What they drop comes from their loot tables,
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
            Map.of(Enchantments.SHARPNESS, 7, Enchantments.UNBREAKING, 5, Enchantments.LOOTING, 3, Enchantments.MENDING, 1)),
    GRAVEBRAND("gravebrand", "captain/undead", Items.NETHERITE_SWORD, ChatFormatting.AQUA,
            Map.of(Enchantments.SMITE, 5, Enchantments.SWEEPING_EDGE, 3, Enchantments.UNBREAKING, 3)),
    GNAWER("gnawer", "captain/ratman", Items.DIAMOND_SWORD, ChatFormatting.YELLOW,
            Map.of(Enchantments.SHARPNESS, 5, Enchantments.LOOTING, 2, Enchantments.UNBREAKING, 3)),
    JAWBONE("jawbone", "captain/lizardman", Items.NETHERITE_AXE, ChatFormatting.GREEN,
            Map.of(Enchantments.SHARPNESS, 5, Enchantments.EFFICIENCY, 3, Enchantments.UNBREAKING, 3)),
    CINDERBRAND("cinderbrand", "captain/demon", Items.NETHERITE_SWORD, ChatFormatting.RED,
            Map.of(Enchantments.SHARPNESS, 4, Enchantments.FIRE_ASPECT, 2, Enchantments.UNBREAKING, 3)),
    SHORTFUSE("shortfuse", "bomb_king", Items.MACE, ChatFormatting.GOLD,
            Map.of(Enchantments.DENSITY, 5, Enchantments.WIND_BURST, 2, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    ECLIPSE("eclipse", "night_matron", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 7, Enchantments.SWEEPING_EDGE, 4, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    AVALANCHE("avalanche", "mountain_eater", Items.MACE, ChatFormatting.GOLD,
            Map.of(Enchantments.DENSITY, 6, Enchantments.BREACH, 3, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    REAPER("reaper", "lich", Items.NETHERITE_AXE, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 6, Enchantments.LOOTING, 4, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    PLAGUEFANG("plaguefang", "plague_king", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 6, Enchantments.LOOTING, 4, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    STORMTIDE("stormtide", "tide_lord", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 7, Enchantments.KNOCKBACK, 2, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    EMBERFALL("emberfall", "archdemon", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 7, Enchantments.FIRE_ASPECT, 3, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    KINGSBANE("kingsbane", "dark_king", Items.NETHERITE_SWORD, ChatFormatting.DARK_PURPLE,
            Map.of(Enchantments.SHARPNESS, 9, Enchantments.SWEEPING_EDGE, 5, Enchantments.LOOTING, 4, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    LAST_LESSON("last_lesson", "fallen_champion", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 6, Enchantments.SWEEPING_EDGE, 4, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    FAIR_SHARE("fair_share", "smuggler_queen", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 5, Enchantments.LOOTING, 5, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    FIRST_HAMMER("first_hammer", "forge_master", Items.MACE, ChatFormatting.GOLD,
            Map.of(Enchantments.DENSITY, 5, Enchantments.FIRE_ASPECT, 2, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    FIXED_STAR("fixed_star", "lost_archmage", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 5, Enchantments.KNOCKBACK, 1, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1)),
    RED_QUILL("red_quill", "corrector", Items.NETHERITE_SWORD, ChatFormatting.GOLD,
            Map.of(Enchantments.SHARPNESS, 7, Enchantments.SWEEPING_EDGE, 4, Enchantments.UNBREAKING, 5, Enchantments.MENDING, 1));

    private final String id;
    private final String key;
    private final String lootTable;
    private final Item base;
    private final ChatFormatting colour;
    private final Map<ResourceKey<Enchantment>, Integer> enchantments;

    BossWeapon(String id, String lootTable, Item base, ChatFormatting colour, Map<ResourceKey<Enchantment>, Integer> enchantments) {
        this.id = id;
        this.key = "item.medievalrpg." + id;
        this.lootTable = "entities/" + lootTable;
        this.base = base;
        this.colour = colour;
        this.enchantments = enchantments;
    }

    /** Which of these {@code stack} is, or null. It goes by the name, which an anvil does not change, so those of older worlds count. */
    public static @Nullable BossWeapon of(ItemStack stack) {
        var name = stack.get(DataComponents.ITEM_NAME);
        if (name == null || !(name.getContents() instanceof TranslatableContents contents)) return null;
        for (var weapon : values()) if (weapon.key.equals(contents.getKey())) return weapon;
        return null;
    }

    /** Also the name of its model, {@code models/item/<id>.json}, that client/BossWeaponLooks puts on it. */
    public String id() {
        return id;
    }

    /** The vanilla item it is. */
    public Item base() {
        return base;
    }

    /** The path of the loot table that drops it. */
    public String lootTable() {
        return lootTable;
    }

    /** Whether a lord carries it, and not a captain: these have a power of their own, told in {@link BossPowers}. */
    public boolean lord() {
        return !lootTable.contains("/captain/");
    }

    /** What the captains of {@code faction} fight with. */
    static BossWeapon captain(Faction faction) {
        for (var weapon : values()) if (weapon.lootTable.equals("entities/captain/" + faction.getSerializedName())) return weapon;
        throw new IllegalArgumentException("No weapon for the captains of " + faction);
    }

    /** Only what it looks like and its name. */
    public ItemStack bare() {
        var stack = new ItemStack(base);
        stack.set(DataComponents.ITEM_NAME, Component.translatable(key).withStyle(colour));
        return stack;
    }

    public ItemStack stack(HolderLookup.Provider registries) {
        var stack = bare();
        var known = registries.lookupOrThrow(Registries.ENCHANTMENT);
        enchantments.forEach((enchantment, level) -> stack.enchant(known.getOrThrow(enchantment), level));
        var lore = new java.util.ArrayList<Component>(List.of(Component.translatable(key + ".lore").withStyle(ChatFormatting.GRAY, ChatFormatting.ITALIC)));
        if (lord()) lore.add(Component.translatable(key + ".power").withStyle(style -> style.withColor(ChatFormatting.GOLD).withItalic(false)));
        stack.set(DataComponents.LORE, new ItemLore(lore));
        stack.set(DataComponents.RARITY, Rarity.EPIC);
        return stack;
    }
}
