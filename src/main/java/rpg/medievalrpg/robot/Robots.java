package rpg.medievalrpg.robot;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.extensions.IMenuTypeExtension;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Registers the steam robot of the gnomes: the machine, what it shoots, its panel, its parts and its modules. */
public final class Robots {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<SteamRobot>> ROBOT = ENTITIES.register("steam_robot",
            () -> EntityType.Builder.<SteamRobot>of(SteamRobot::new, MobCategory.MISC).sized(1.3F, 2.35F).eyeHeight(1.6F)
                    .passengerAttachments(1.65F).clientTrackingRange(10).updateInterval(2).build("steam_robot"));
    public static final DeferredHolder<EntityType<?>, EntityType<ScrapShot>> SHOT = ENTITIES.register("scrap_shot",
            () -> EntityType.Builder.<ScrapShot>of(ScrapShot::new, MobCategory.MISC).sized(0.3F, 0.3F).clientTrackingRange(6)
                    .updateInterval(5).build("scrap_shot"));
    public static final DeferredHolder<MenuType<?>, MenuType<RobotMenu>> MENU = MENUS.register("steam_robot",
            () -> IMenuTypeExtension.create(RobotMenu::fromNetwork));

    /** The light of a headlamp, put where the robot is; nobody sees or touches the block itself. */
    public static final DeferredBlock<HeadlampLightBlock> LIGHT = BLOCKS.registerBlock("headlamp_light", HeadlampLightBlock::new,
            BlockBehaviour.Properties.of().replaceable().noCollission().noOcclusion().noLootTable().instabreak()
                    .pushReaction(PushReaction.DESTROY).lightLevel(state -> 15));

    public static final DeferredItem<Item> SCRAP = ITEMS.registerSimpleItem("scrap");
    public static final DeferredItem<Item> GEAR = ITEMS.registerSimpleItem("gear");
    public static final DeferredItem<Item> BOILER = ITEMS.registerSimpleItem("boiler", new Item.Properties().stacksTo(16));
    /** Pieces of a robot: a frame takes a boiler and two of each. */
    public static final DeferredItem<Item> ARM = ITEMS.registerSimpleItem("robot_arm", new Item.Properties().stacksTo(16));
    public static final DeferredItem<Item> LEG = ITEMS.registerSimpleItem("robot_leg", new Item.Properties().stacksTo(16));
    public static final DeferredItem<WrenchItem> WRENCH = ITEMS.registerItem("wrench", WrenchItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<RobotFrameItem> FRAME = ITEMS.registerItem("robot_frame", RobotFrameItem::new,
            new Item.Properties().stacksTo(1).fireResistant().rarity(Rarity.UNCOMMON));
    private static final Map<RobotModule, DeferredItem<ModuleItem>> MODULES = new EnumMap<>(RobotModule.class);

    static {
        for (var module : RobotModule.values()) {
            MODULES.put(module, ITEMS.registerItem(module.id(), properties -> new ModuleItem(properties, module),
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
        }
    }

    private Robots() {}

    public static Item item(RobotModule module) {
        return MODULES.get(module).get();
    }

    public static List<Item> items() {
        var all = new java.util.ArrayList<Item>(List.of(WRENCH.get(), FRAME.get(), ARM.get(), LEG.get(), SCRAP.get(), GEAR.get(), BOILER.get()));
        for (var module : RobotModule.values()) all.add(item(module));
        return all;
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        MENUS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(RobotPackets::register);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(ROBOT.get(), SteamRobot.attributes().build()));
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) items().forEach(event::accept);
        });
        var game = NeoForge.EVENT_BUS;
        game.addListener(EventPriority.HIGH, Gnomes::onIncomingDamage);
        game.addListener(EventPriority.LOWEST, Gnomes::onWeapon);
        game.addListener(EventPriority.LOWEST, Gnomes::onKill);
        game.addListener(RobotCalls::onServerTick);
        game.addListener(RobotCalls::onStopped);
    }
}
