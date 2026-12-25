package rpg.medievalrpg.hold;

import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.HoldPackets;
import rpg.medievalrpg.npc.Townsfolk;

import java.util.List;

/** Registers what belongs to the villages of the players. */
public final class HoldThings {
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);

    /** Put in a hall of one's own, it founds a village; from then on it is where the village is run from. */
    public static final DeferredBlock<FoundingTable> TABLE = BLOCKS.registerBlock("founding_table", FoundingTable::new, BlockBehaviour.Properties.ofFullCopy(Blocks.CRAFTING_TABLE).noOcclusion());
    public static final DeferredItem<net.minecraft.world.item.BlockItem> TABLE_ITEM = ITEMS.registerSimpleBlockItem(TABLE);

    /** What the builder is shown the ground with. */
    public static final DeferredItem<PlanItem> PLAN = ITEMS.registerItem("building_plan", PlanItem::new, new Item.Properties().stacksTo(1));

    private HoldThings() {}

    public static List<Item> items() {
        return List.<DeferredHolder<Item, ? extends Item>>of(TABLE_ITEM).stream().<Item>map(DeferredHolder::get).toList();
    }

    public static void register(IEventBus bus, IEventBus game) {
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(HoldPackets::register);
        game.addListener(Holds::onStarted);
        game.addListener(Holds::onStopped);
        game.addListener(Holds::onTick);
        game.addListener(Holds::onPlace);
        game.addListener(EventPriority.HIGH, Holds::onBreak);
        game.addListener(EventPriority.HIGH, Strangers::onJoin);
        game.addListener(rpg.medievalrpg.npc.Escorts::onTick);
        game.addListener(Titles::onTabName);
        game.addListener(EventPriority.HIGHEST, Townsfolk::onDeath);
        game.addListener(EventPriority.HIGHEST, Townsfolk::onIncomingDamage);
        Townsfolk.onFallen(Holds::fell);
    }
}
