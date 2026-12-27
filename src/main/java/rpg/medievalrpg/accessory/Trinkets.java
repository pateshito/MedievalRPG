package rpg.medievalrpg.accessory;

import com.mojang.serialization.MapCodec;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.loot.IGlobalLootModifier;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.NeoForgeRegistries;
import rpg.medievalrpg.Medievalrpg;
import top.theillusivec4.curios.api.CuriosApi;
import top.theillusivec4.curios.api.SlotContext;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/** The items of the {@link Trinket}s, and who wears which. */
public final class Trinkets {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister<MapCodec<? extends IGlobalLootModifier>> LOOT =
            DeferredRegister.create(NeoForgeRegistries.Keys.GLOBAL_LOOT_MODIFIER_SERIALIZERS, Medievalrpg.MODID);
    private static final Map<Trinket, DeferredItem<TrinketItem>> ALL = new EnumMap<>(Trinket.class);

    static {
        for (var trinket : Trinket.values()) {
            ALL.put(trinket, ITEMS.registerItem(trinket.id(), properties -> new TrinketItem(properties, trinket), new Item.Properties()));
        }
        LOOT.register("found", () -> TrinketLoot.CODEC);
    }

    private Trinkets() {}

    public static TrinketItem item(Trinket trinket) {
        return ALL.get(trinket).get();
    }

    public static List<TrinketItem> items() {
        return Arrays.stream(Trinket.values()).map(Trinkets::item).toList();
    }

    /** What {@code player} wears. Known on both sides. The slots are read directly, as in {@link Accessories}. */
    public static Set<Trinket> worn(Player player) {
        var worn = EnumSet.noneOf(Trinket.class);
        var inventory = CuriosApi.getCuriosInventory(player);
        if (inventory.isEmpty()) return worn;
        for (var handler : inventory.get().getCurios().values()) {
            var stacks = handler.getStacks();
            for (int index = 0; index < stacks.getSlots(); index++) {
                if (stacks.getStackInSlot(index).getItem() instanceof TrinketItem item) worn.add(item.trinket);
            }
        }
        return worn;
    }

    public static boolean wears(LivingEntity who, Trinket trinket) {
        return who instanceof Player player && player.isAlive() && !player.isSpectator() && worn(player).contains(trinket);
    }

    /** Whether the one of {@code context} already wears {@code item} in another place. */
    static boolean wornElsewhere(SlotContext context, TrinketItem item) {
        if (context.entity() == null) return false;
        var inventory = CuriosApi.getCuriosInventory(context.entity());
        if (inventory.isEmpty()) return false;
        for (var entry : inventory.get().getCurios().entrySet()) {
            var stacks = entry.getValue().getStacks();
            for (int index = 0; index < stacks.getSlots(); index++) {
                if (stacks.getStackInSlot(index).is(item) && !(index == context.index() && entry.getKey().equals(context.identifier()))) return true;
            }
        }
        return false;
    }

    public static void register(IEventBus bus) {
        ITEMS.register(bus);
        LOOT.register(bus);
        bus.addListener(TrinketPackets::register);
        TrinketPowers.register();
        TrinketSources.register();
    }
}
