package rpg.medievalrpg.registry;

import com.mojang.serialization.Codec;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Currency;

public final class ModComponents {
    private static final DeferredRegister.DataComponents TYPES =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Medievalrpg.MODID);
    public static final java.util.function.Supplier<net.minecraft.core.component.DataComponentType<Long>> POUCH_BALANCE =
            TYPES.registerComponentType("pouch_balance", builder -> builder
                    .persistent(Codec.LONG.validate(value -> value >= 0 && value <= Currency.MAX_BALANCE
                            ? com.mojang.serialization.DataResult.success(value)
                            : com.mojang.serialization.DataResult.error(() -> "Coin pouch balance out of range")))
                    .networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** Game time until which a sword or axe keeps the whetstone's bonus. */
    public static final java.util.function.Supplier<net.minecraft.core.component.DataComponentType<Long>> SHARPENED_UNTIL =
            TYPES.registerComponentType("sharpened_until", builder -> builder
                    .persistent(Codec.LONG).networkSynchronized(ByteBufCodecs.VAR_LONG));

    /** On what ran out of uses and waits to be repaired. See {@link rpg.medievalrpg.item.Unusable}. */
    public static final java.util.function.Supplier<net.minecraft.core.component.DataComponentType<net.minecraft.util.Unit>> UNUSABLE =
            TYPES.registerComponentType("unusable", builder -> builder.persistent(net.minecraft.util.Unit.CODEC)
                    .networkSynchronized(net.minecraft.network.codec.StreamCodec.unit(net.minecraft.util.Unit.INSTANCE)));

    /** The dragon whose scales somebody worked into a weapon or a chestplate. See {@link rpg.medievalrpg.dragon.DragonGear}. */
    public static final java.util.function.Supplier<net.minecraft.core.component.DataComponentType<rpg.medievalrpg.dragon.DragonKind>> DRAGON_ELEMENT =
            TYPES.registerComponentType("dragon_element", builder -> builder.persistent(rpg.medievalrpg.dragon.DragonKind.CODEC)
                    .networkSynchronized(net.neoforged.neoforge.network.codec.NeoForgeStreamCodecs.enumCodec(rpg.medievalrpg.dragon.DragonKind.class)));

    private ModComponents() {}

    public static void register(IEventBus bus) {
        TYPES.register(bus);
    }
}
