package rpg.medievalrpg.accessory;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

/**
 * An accessory among the loot of others, chests or monsters: which and with what chance is told by the conditions of each file in
 * {@code medievalrpg/loot_modifiers}. With {@code replace} it takes the place of what there was, where only one thing can be.
 */
final class TrinketLoot extends LootModifier {
    static final MapCodec<TrinketLoot> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance).and(instance.group(
            BuiltInRegistries.ITEM.byNameCodec().fieldOf("item").forGetter(loot -> loot.item),
            Codec.BOOL.optionalFieldOf("replace", false).forGetter(loot -> loot.replace))).apply(instance, TrinketLoot::new));
    private final Item item;
    private final boolean replace;

    private TrinketLoot(LootItemCondition[] conditions, Item item, boolean replace) {
        super(conditions);
        this.item = item;
        this.replace = replace;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        if (replace) loot.clear();
        loot.add(new ItemStack(item));
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
