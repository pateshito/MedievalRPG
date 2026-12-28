package rpg.medievalrpg.arsenal;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import it.unimi.dsi.fastutil.objects.ObjectArrayList;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.storage.loot.LootContext;
import net.minecraft.world.level.storage.loot.predicates.LootItemCondition;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.common.loot.LootModifier;

import java.util.List;

/** A weapon of any sort, made of one of the {@code makes}, among the loot of a chest. Those that were left there have seen some use. */
final class ArsenalLoot extends LootModifier {
    private static final Codec<Make> MAKE = Codec.stringResolver(Make::id, id -> java.util.Arrays.stream(Make.values()).filter(make -> make != Make.RELIC && make.id().equals(id)).findFirst().orElse(null));
    static final MapCodec<ArsenalLoot> CODEC = RecordCodecBuilder.mapCodec(instance -> codecStart(instance)
            .and(MAKE.listOf(1, 16).fieldOf("makes").forGetter(loot -> loot.makes)).apply(instance, ArsenalLoot::new));
    private final List<Make> makes;

    private ArsenalLoot(LootItemCondition[] conditions, List<Make> makes) {
        super(conditions);
        this.makes = makes;
    }

    @Override
    protected ObjectArrayList<ItemStack> doApply(ObjectArrayList<ItemStack> loot, LootContext context) {
        var random = context.getRandom();
        var kind = Kind.values()[random.nextInt(Kind.values().length)];
        var fit = makes.stream().filter(kind::comesIn).toList();
        if (fit.isEmpty()) return loot;
        var stack = new ItemStack(Arsenal.item(kind, fit.get(random.nextInt(fit.size()))));
        if (kind.thrown()) stack.setCount(3 + random.nextInt(6));
        else if (stack.isDamageableItem()) stack.setDamageValue(random.nextInt(Math.max(1, stack.getMaxDamage() / 2)));
        loot.add(stack);
        return loot;
    }

    @Override
    public MapCodec<? extends IGlobalLootModifier> codec() {
        return CODEC;
    }
}
