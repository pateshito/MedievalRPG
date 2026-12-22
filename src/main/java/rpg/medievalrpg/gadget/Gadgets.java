package rpg.medievalrpg.gadget;

import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.robot.Gnomes;
import rpg.medievalrpg.robot.HelmetLamps;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.SteamRobot;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** The scrap armour, the gadgets gnomes fit in it, the bench they use for that and the tools they fight and dig with. */
public final class Gadgets {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Medievalrpg.MODID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Medievalrpg.MODID);
    private static final DeferredRegister.DataComponents COMPONENTS =
            DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Medievalrpg.MODID);

    /** The gadget fitted in a piece of armour. */
    public static final Supplier<DataComponentType<Gadget>> FITTED = COMPONENTS.registerComponentType("gadget",
            builder -> builder.persistent(Gadget.CODEC).networkSynchronized(Gadget.STREAM_CODEC));
    /** Blocks a hand drill can still dig with the coal in it. */
    public static final Supplier<DataComponentType<Integer>> DRILL_FUEL = COMPONENTS.registerComponentType("drill_fuel",
            builder -> builder.persistent(net.minecraft.util.ExtraCodecs.NON_NEGATIVE_INT).networkSynchronized(ByteBufCodecs.VAR_INT));

    private static final Holder<ArmorMaterial> SCRAP_ARMOR = MATERIALS.register("scrap", () -> new ArmorMaterial(
            Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 4, ArmorItem.Type.LEGGINGS, 3, ArmorItem.Type.BOOTS, 1),
            10, SoundEvents.ARMOR_EQUIP_CHAIN, () -> Ingredient.of(Robots.SCRAP.get()), List.of(new ArmorMaterial.Layer(id("scrap"))), 0, 0));
    private static final int ARMOR_DURABILITY = 12;
    private static final Map<EquipmentSlot, DeferredItem<ScrapArmorItem>> ARMOR = new EnumMap<>(EquipmentSlot.class);
    private static final Map<Gadget, DeferredItem<GadgetItem>> GADGETS = new EnumMap<>(Gadget.class);

    static {
        for (var type : new ArmorItem.Type[] {ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
            ARMOR.put(type.getSlot(), ITEMS.registerItem("scrap_" + type.getName(), properties -> new ScrapArmorItem(SCRAP_ARMOR, type, properties),
                    new Item.Properties().durability(type.getDurability(ARMOR_DURABILITY))));
        }
        for (var gadget : Gadget.values()) {
            GADGETS.put(gadget, ITEMS.registerItem(gadget.getSerializedName(), properties -> new GadgetItem(properties, gadget),
                    new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));
        }
    }

    public static final DeferredBlock<GadgetBenchBlock> BENCH = BLOCKS.registerBlock("gadget_bench", GadgetBenchBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_ORANGE).strength(2.5F).sound(SoundType.WOOD).noOcclusion());
    private static final DeferredItem<BlockItem> BENCH_ITEM = ITEMS.registerSimpleBlockItem(BENCH);
    public static final DeferredHolder<MenuType<?>, MenuType<GadgetMenu>> MENU = MENUS.register("gadget_bench",
            () -> new MenuType<>(GadgetMenu::new, net.minecraft.world.flag.FeatureFlags.VANILLA_SET));

    public static final DeferredItem<RivetGunItem> RIVET_GUN = ITEMS.registerItem("rivet_gun", RivetGunItem::new, new Item.Properties().durability(384));
    public static final DeferredItem<HandDrillItem> HAND_DRILL = ITEMS.registerItem("hand_drill", HandDrillItem::new,
            new Item.Properties().durability(640).component(DataComponents.TOOL, new Tool(List.of(
                    Tool.Rule.deniesDrops(BlockTags.INCORRECT_FOR_IRON_TOOL),
                    Tool.Rule.minesAndDrops(BlockTags.MINEABLE_WITH_PICKAXE, HandDrillItem.SPEED),
                    Tool.Rule.minesAndDrops(BlockTags.MINEABLE_WITH_SHOVEL, HandDrillItem.SPEED)), 1, 1)));
    public static final DeferredItem<SteamBombItem> STEAM_BOMB = ITEMS.registerItem("steam_bomb", SteamBombItem::new, new Item.Properties().stacksTo(16));
    public static final DeferredHolder<EntityType<?>, EntityType<SteamBomb>> BOMB = ENTITIES.register("steam_bomb",
            () -> EntityType.Builder.<SteamBomb>of(SteamBomb::new, MobCategory.MISC).sized(0.25F, 0.25F).clientTrackingRange(4)
                    .updateInterval(10).build("steam_bomb"));

    /** How far the goggles see. */
    public static final double SIGHT = 20;
    private static final double MAGNET_REACH = 5;
    /** What a piece of scrap mends of a piece of armour, of its whole durability. */
    private static final double MENDED = 0.12;

    private Gadgets() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    public static Item item(Gadget gadget) {
        return GADGETS.get(gadget).get();
    }

    public static Item armor(EquipmentSlot slot) {
        return ARMOR.get(slot).get();
    }

    /** Everything that is made in this package. */
    public static List<Item> items() {
        var all = new ArrayList<Item>();
        ARMOR.values().forEach(item -> all.add(item.get()));
        all.add(BENCH_ITEM.get());
        GADGETS.values().forEach(item -> all.add(item.get()));
        all.addAll(List.of(RIVET_GUN.get(), HAND_DRILL.get(), STEAM_BOMB.get()));
        return all;
    }

    /** The gadget fitted in {@code stack}, or null. */
    @Nullable
    public static Gadget in(ItemStack stack) {
        var gadget = stack.getItem() instanceof ScrapArmorItem ? stack.get(FITTED.get()) : null;
        return gadget != null && gadget.slot() == ((ScrapArmorItem) stack.getItem()).getEquipmentSlot() ? gadget : null;
    }

    /** Whether {@code wearer} wears {@code gadget}, whoever it is. Known on both sides. */
    public static boolean wears(LivingEntity wearer, Gadget gadget) {
        var worn = wearer.getItemBySlot(gadget.slot());
        return in(worn) == gadget && !rpg.medievalrpg.item.Unusable.is(worn);
    }

    /** Whether {@code gadget} works for {@code player}: only gnomes know how to use them. */
    public static boolean works(ServerPlayer player, Gadget gadget) {
        return wears(player, gadget) && player.isAlive() && !player.isSpectator() && Gnomes.is(player);
    }

    /** Takes a piece of coal out of {@code player}'s inventory. */
    static boolean takeCoal(ServerPlayer player) {
        if (player.hasInfiniteMaterials()) return true;
        int slot = coal(player.getInventory());
        if (slot < 0) return false;
        player.getInventory().removeItem(slot, 1);
        return true;
    }

    static int coal(Inventory inventory) {
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            if (inventory.getItem(slot).is(net.minecraft.tags.ItemTags.COALS)) return slot;
        }
        return -1;
    }

    /** Tells {@code player} that the thing in the hand is not for them, if it is so. */
    static boolean refuses(ServerPlayer player) {
        if (Gnomes.is(player)) return false;
        player.displayClientMessage(Component.translatable("robot.medievalrpg.only_gnomes"), true);
        return true;
    }

    private static void tick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        Jetpack.tick(player);
        HelmetLamps.carry(player, works(player, Gadget.HELMET_LAMP));
        if (player.tickCount % 2 == 0 && !player.isShiftKeyDown() && works(player, Gadget.SCRAP_MAGNET)) attract(player);
        if (player.tickCount % 100 == 0 && works(player, Gadget.MENDING_ARM)) mend(player);
        if (player.tickCount % 5 != 0) return;
        boolean plates = works(player, Gadget.REINFORCED_PLATES), pistons = works(player, Gadget.LEG_PISTONS), springs = works(player, Gadget.BOOT_SPRINGS);
        change(player, Attributes.ARMOR, "reinforced_plates", plates ? 3 : 0, AttributeModifier.Operation.ADD_VALUE);
        change(player, Attributes.ARMOR_TOUGHNESS, "reinforced_plates", plates ? 2 : 0, AttributeModifier.Operation.ADD_VALUE);
        change(player, Attributes.MOVEMENT_SPEED, "leg_pistons", pistons ? 0.2 : 0, AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
        change(player, Attributes.STEP_HEIGHT, "leg_pistons", pistons ? 0.5 : 0, AttributeModifier.Operation.ADD_VALUE);
        change(player, Attributes.JUMP_STRENGTH, "boot_springs", springs ? 0.16 : 0, AttributeModifier.Operation.ADD_VALUE);
        change(player, Attributes.SAFE_FALL_DISTANCE, "boot_springs", springs ? 5 : 0, AttributeModifier.Operation.ADD_VALUE);
        change(player, Attributes.FALL_DAMAGE_MULTIPLIER, "boot_springs", springs ? -0.5 : 0, AttributeModifier.Operation.ADD_VALUE);
    }

    private static void change(ServerPlayer player, Holder<Attribute> attribute, String gadget, double amount, AttributeModifier.Operation operation) {
        var instance = player.getAttribute(attribute);
        var id = id(gadget);
        if (instance == null || instance.hasModifier(id) == (amount != 0)) return;
        if (amount == 0) instance.removeModifier(id);
        else instance.addTransientModifier(new AttributeModifier(id, amount, operation));
    }

    private static void attract(ServerPlayer player) {
        var to = player.position().add(0, 0.3, 0);
        for (var item : player.level().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(MAGNET_REACH), item -> !item.hasPickUpDelay())) {
            var way = to.subtract(item.position());
            if (way.lengthSqr() < 0.5) continue;
            item.setDeltaMovement(item.getDeltaMovement().scale(0.7).add(way.normalize().scale(0.14)));
            item.hasImpulse = true;
        }
    }

    /** One piece of scrap for the piece of scrap armour that needs it most. */
    private static void mend(ServerPlayer player) {
        ItemStack worst = null;
        for (var slot : ARMOR.keySet()) {
            var worn = player.getItemBySlot(slot);
            if (!(worn.getItem() instanceof ScrapArmorItem) || worn.getDamageValue() < worn.getMaxDamage() * MENDED) continue;
            if (worst == null || worn.getDamageValue() / (double) worn.getMaxDamage() > worst.getDamageValue() / (double) worst.getMaxDamage()) worst = worn;
        }
        if (worst == null || !player.hasInfiniteMaterials() && !SteamRobot.takeScrap(player.getInventory())) return;
        worst.setDamageValue((int) Math.max(0, worst.getDamageValue() - Math.ceil(worst.getMaxDamage() * MENDED)));
        player.playNotifySound(SoundEvents.ANVIL_USE, net.minecraft.sounds.SoundSource.PLAYERS, 0.2F, 1.8F);
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        MATERIALS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        ENTITIES.register(bus);
        bus.addListener(JetpackPackets::register);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) items().forEach(event::accept);
        });
        var game = NeoForge.EVENT_BUS;
        game.addListener(Gadgets::tick);
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) HelmetLamps.carry(player, false);
        });
        game.addListener((ServerStoppedEvent event) -> HelmetLamps.clear());
    }
}
