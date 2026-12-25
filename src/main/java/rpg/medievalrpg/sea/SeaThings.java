package rpg.medievalrpg.sea;

import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.phys.shapes.Shapes;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.SeaPackets;
import rpg.medievalrpg.stronghold.Docks;

import java.util.ArrayList;
import java.util.List;

/** Registers the ships and what belongs to them. */
public final class SeaThings {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    static final List<DeferredHolder<Item, ? extends Item>> ALL = new ArrayList<>();

    public static final DeferredHolder<EntityType<?>, EntityType<Ship>> SHIP = ENTITIES.register("ship",
            () -> EntityType.Builder.<Ship>of(Ship::new, MobCategory.MISC).sized(2, 2).fireImmune().clientTrackingRange(16).updateInterval(1).build("ship"));
    public static final DeferredHolder<EntityType<?>, EntityType<Cannonball>> BALL = ENTITIES.register("cannonball",
            () -> EntityType.Builder.<Cannonball>of(Cannonball::new, MobCategory.MISC).sized(0.4F, 0.4F).fireImmune().noSave().clientTrackingRange(10).updateInterval(2).build("cannonball"));

    public static final DeferredHolder<EntityType<?>, EntityType<SeaFolk>> FOLK = ENTITIES.register("sea_folk",
            () -> EntityType.Builder.<SeaFolk>of(SeaFolk::new, MobCategory.MISC).sized(0.6F, 1.9F).eyeHeight(1.65F).fireImmune().clientTrackingRange(8).build("sea_folk"));

    public static final DeferredHolder<EntityType<?>, EntityType<Pirate>> PIRATE = ENTITIES.register("pirate",
            () -> EntityType.Builder.<Pirate>of(Pirate::new, MobCategory.MONSTER).sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(10).updateInterval(2).build("pirate"));
    public static final DeferredHolder<EntityType<?>, EntityType<Pirate>> PIRATE_CAPTAIN = ENTITIES.register("pirate_captain",
            () -> EntityType.Builder.<Pirate>of(Pirate::new, MobCategory.MONSTER).sized(0.6F, 1.9F).eyeHeight(1.65F).clientTrackingRange(10).updateInterval(2).build("pirate_captain"));

    public static final DeferredBlock<ShipPartBlock> WHEEL = BLOCKS.registerBlock("ship_wheel", properties -> new ShipPartBlock(properties, Shapes.or(Block.box(5, 0, 5, 11, 9, 11), Block.box(1, 6, 4, 15, 20, 12)), Shapes.or(Block.box(5, 0, 5, 11, 9, 11), Block.box(4, 6, 1, 12, 20, 15))),
            BlockBehaviour.Properties.ofFullCopy(Blocks.SPRUCE_PLANKS).noOcclusion());
    public static final DeferredBlock<ShipPartBlock> CANNON = BLOCKS.registerBlock("ship_cannon", properties -> new ShipPartBlock(properties, Block.box(1, 0, 1, 15, 13, 15), Block.box(1, 0, 1, 15, 13, 15)),
            BlockBehaviour.Properties.ofFullCopy(Blocks.IRON_BLOCK).sound(SoundType.ANVIL).noOcclusion());
    public static final DeferredItem<Item> CANNONBALL = ITEMS.registerSimpleItem("cannonball");

    public static final DeferredItem<SwordItem> CUTLASS = ITEMS.registerItem("cutlass", properties -> new SwordItem(Tiers.IRON, properties), new Item.Properties().attributes(SwordItem.createAttributes(Tiers.IRON, 3, -2)));
    public static final DeferredItem<Sabre> SABRE = ITEMS.registerItem("captain_sabre", Sabre::new, new Item.Properties().rarity(Rarity.RARE).attributes(SwordItem.createAttributes(Tiers.DIAMOND, 3, -2)));
    /** Worn on the head: whoever has it on makes the hands load the guns faster. */
    public static final DeferredItem<Item> TRICORNE = ITEMS.registerItem("tricorne", properties -> new Item(properties) {
        @Override
        public EquipmentSlot getEquipmentSlot(ItemStack stack) {
            return EquipmentSlot.HEAD;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (!player.getItemBySlot(EquipmentSlot.HEAD).isEmpty()) return InteractionResultHolder.pass(stack);
            player.setItemSlot(EquipmentSlot.HEAD, stack.copyWithCount(1));
            stack.shrink(1);
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
            lines.add(Component.translatable("item.medievalrpg.tricorne.does").withStyle(ChatFormatting.GRAY));
        }
    }, new Item.Properties().stacksTo(1).rarity(Rarity.RARE));

    /** The islands of the pirates: a map that has to be unfolded, and what drifts with the tide. */
    public static final DeferredItem<Item> MAP = ITEMS.registerItem("treasure_map", Isles.TreasureMap::new, new Item.Properties().stacksTo(16).rarity(Rarity.RARE));
    public static final DeferredItem<Item> BOTTLE = ITEMS.registerItem("message_bottle", Isles.Bottle::new, new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON));

    static {
        ALL.add(ITEMS.registerSimpleBlockItem(WHEEL));
        ALL.add(ITEMS.registerSimpleBlockItem(CANNON));
        ALL.add(CANNONBALL);
        ALL.add(CUTLASS);
        ALL.add(SABRE);
        ALL.add(TRICORNE);
        ALL.add(MAP);
        ALL.add(BOTTLE);
        ALL.add(ITEMS.registerItem("pirate_spawn_egg", properties -> new DeferredSpawnEggItem(PIRATE, 0x2A2420, 0xA02A22, properties)));
        ALL.add(ITEMS.registerItem("pirate_captain_spawn_egg", properties -> new DeferredSpawnEggItem(PIRATE_CAPTAIN, 0x17141C, 0xD0A040, properties)));
    }

    private SeaThings() {}

    public static List<Item> items() {
        return ALL.stream().<Item>map(DeferredHolder::get).toList();
    }

    public static void register(IEventBus bus, IEventBus game) {
        ENTITIES.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        bus.addListener(SeaPackets::register);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(FOLK.get(), SeaFolk.attributes().build());
            event.put(PIRATE.get(), Pirate.attributes(false).build());
            event.put(PIRATE_CAPTAIN.get(), Pirate.attributes(true).build());
        });
        game.addListener(Docks::onTick);
        game.addListener(Ships::onTick);
        game.addListener(Pirates::onTick);
        game.addListener(Isles::onTick);
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, Isles::onOpen);
        game.addListener(net.neoforged.bus.api.EventPriority.LOWEST, Isles::onBreak);
        game.addListener(Fleet::onJoin);
        game.addListener(Fleet::onLeave);
        // The ship stays where it is when who steers it leaves the game.
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) Aboard.leave(player);
        });
        game.addListener((PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) Aboard.enter(player);
        });
        game.addListener(Aboard::onTick);
        game.addListener(Ships::onShot);
        game.addListener((ServerStoppedEvent event) -> {
            Fleet.onStopped();
            Shipyard.onStopped();
            Pirates.onStopped();
            Isles.onStopped();
        });
    }
}
