package rpg.medievalrpg.hunter;

import net.minecraft.ChatFormatting;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.crafting.Ingredient;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.SimpleTier;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.ItemAttributeModifierEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

/** Registers what hunters use: the knife, the bestiary, the table, what they take from monsters and the gear made with it. */
public final class HunterItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Medievalrpg.MODID);
    private static final DeferredRegister<ArmorMaterial> MATERIALS = DeferredRegister.create(Registries.ARMOR_MATERIAL, Medievalrpg.MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Medievalrpg.MODID);

    /** The improvements and essences of a piece of gear. */
    public static final Supplier<DataComponentType<GearState>> GEAR = COMPONENTS.registerComponentType("hunter_gear",
            builder -> builder.persistent(GearState.CODEC).networkSynchronized(GearState.STREAM_CODEC).cacheEncoding());

    private static final Map<Prey, DeferredItem<Item>> TROPHIES = new EnumMap<>(Prey.class);
    private static final Map<Prey, DeferredItem<Item>> ESSENCES = new EnumMap<>(Prey.class);

    static {
        for (var prey : Prey.values()) TROPHIES.put(prey, ITEMS.registerItem(prey.material(), properties -> new PreyItem(properties, prey, false), new Item.Properties()));
        for (var prey : Prey.values()) {
            ESSENCES.put(prey, ITEMS.registerItem("essence_" + prey.getSerializedName(), properties -> new PreyItem(properties, prey, true),
                    new Item.Properties().stacksTo(16).rarity(Rarity.UNCOMMON)));
        }
    }

    /** As good as iron, and mended with what monsters are made of. */
    private static final SimpleTier TIER = new SimpleTier(BlockTags.INCORRECT_FOR_IRON_TOOL, 420, 6, 2, 12, () -> Ingredient.of(material(Prey.SKELETON)));
    private static final Holder<ArmorMaterial> ARMOR_MATERIAL = MATERIALS.register("hunter", () -> new ArmorMaterial(
            Map.of(ArmorItem.Type.HELMET, 2, ArmorItem.Type.CHESTPLATE, 5, ArmorItem.Type.LEGGINGS, 4, ArmorItem.Type.BOOTS, 2),
            12, SoundEvents.ARMOR_EQUIP_LEATHER, () -> Ingredient.of(material(Prey.ZOMBIE)), 
            // The leather, what the first essence makes of it, and trims with the colours of the other two.
            List.of(new ArmorMaterial.Layer(id("hunter")), new ArmorMaterial.Layer(id("hunter"), "_essence", false),
                    new ArmorMaterial.Layer(id("hunter"), "_trim", false), new ArmorMaterial.Layer(id("hunter"), "_studs", false)), 0, 0));
    private static final int ARMOR_DURABILITY = 15;

    public static final DeferredItem<KnifeItem> KNIFE = ITEMS.registerItem("hunting_knife", KnifeItem::new, new Item.Properties().durability(240));
    public static final DeferredItem<BestiaryItem> BESTIARY = ITEMS.registerItem("bestiary", BestiaryItem::new, new Item.Properties().stacksTo(1));
    public static final DeferredItem<HunterGear.Sword> SWORD = ITEMS.registerItem("hunter_sword", properties -> new HunterGear.Sword(TIER, properties),
            new Item.Properties().attributes(SwordItem.createAttributes(TIER, 3, -2.4F)));
    public static final DeferredItem<HunterGear.Bow> BOW = ITEMS.registerItem("hunter_bow", HunterGear.Bow::new, new Item.Properties().durability(480));
    public static final DeferredItem<HunterGear.Staff> STAFF = ITEMS.registerItem("hunter_staff", HunterGear.Staff::new, new Item.Properties().durability(420));
    private static final Map<EquipmentSlot, DeferredItem<HunterGear.Armor>> ARMOR = new EnumMap<>(EquipmentSlot.class);

    static {
        for (var type : new ArmorItem.Type[]{ArmorItem.Type.HELMET, ArmorItem.Type.CHESTPLATE, ArmorItem.Type.LEGGINGS, ArmorItem.Type.BOOTS}) {
            ARMOR.put(type.getSlot(), ITEMS.registerItem("hunter_" + type.getName(), properties -> new HunterGear.Armor(ARMOR_MATERIAL, type, properties),
                    new Item.Properties().durability(type.getDurability(ARMOR_DURABILITY))));
        }
    }

    public static final DeferredBlock<HunterTableBlock> TABLE = BLOCKS.registerBlock("hunter_table", HunterTableBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion());
    private static final DeferredItem<BlockItem> TABLE_ITEM = ITEMS.registerSimpleBlockItem(TABLE);
    public static final DeferredHolder<MenuType<?>, MenuType<HunterTableMenu>> MENU = MENUS.register("hunter_table",
            () -> new MenuType<>(HunterTableMenu::new, FeatureFlags.VANILLA_SET));

    private HunterItems() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    /** What improves gear: hide, bone, chitin... */
    public static Item material(Prey prey) {
        return TROPHIES.get(prey).get();
    }

    public static Item essence(Prey prey) {
        return ESSENCES.get(prey).get();
    }

    public static Item armor(EquipmentSlot slot) {
        return ARMOR.get(slot).get();
    }

    /** What takes improvements and essences. */
    public static List<Item> gear() {
        var all = new ArrayList<Item>(List.of(SWORD.get(), BOW.get(), STAFF.get()));
        for (var slot : new EquipmentSlot[]{EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) all.add(armor(slot));
        return all;
    }

    public static List<Item> items() {
        var all = new ArrayList<Item>(List.of(KNIFE.get(), BESTIARY.get(), TABLE_ITEM.get()));
        all.addAll(gear());
        for (var prey : Prey.values()) all.add(material(prey));
        for (var prey : Prey.values()) all.add(essence(prey));
        return all;
    }

    /** What is taken from a monster: a material or its essence. */
    public static final class PreyItem extends Item {
        final Prey prey;
        final boolean essence;

        PreyItem(Properties properties, Prey prey, boolean essence) {
            super(properties);
            this.prey = prey;
            this.essence = essence;
        }

        @Override
        public boolean isFoil(ItemStack stack) {
            return essence || super.isFoil(stack);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            if (!essence) {
                tooltip.add(Component.translatable("hunter.medievalrpg.material.tooltip").withStyle(ChatFormatting.GRAY));
                return;
            }
            tooltip.add(Component.translatable("hunter.medievalrpg.essence.tooltip", prey.cost()).withStyle(ChatFormatting.GOLD));
            tooltip.add(Component.translatable("hunter.medievalrpg.essence.weapon", prey.effect(true)).withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("hunter.medievalrpg.essence.armor", prey.effect(false)).withStyle(ChatFormatting.GRAY));
        }
    }

    public static final class KnifeItem extends Item {
        KnifeItem(Properties properties) {
            super(properties);
        }

        @Override
        public boolean isValidRepairItem(ItemStack stack, ItemStack repair) {
            return repair.is(net.minecraft.world.item.Items.IRON_INGOT);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.medievalrpg.hunting_knife.tooltip").withStyle(ChatFormatting.GRAY));
        }
    }

    /** What it says is what the client already knows about its player, so it opens there without asking the server. */
    public static final class BestiaryItem extends Item {
        private static Runnable open = () -> {};

        BestiaryItem(Properties properties) {
            super(properties);
        }

        public static void setScreenHandler(Runnable handler) {
            open = handler;
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            if (level.isClientSide()) open.run();
            return InteractionResultHolder.sidedSuccess(player.getItemInHand(hand), level.isClientSide());
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.medievalrpg.bestiary.tooltip").withStyle(ChatFormatting.GRAY));
        }
    }

    /** Each improvement: one more of damage in a sword, half a point of armour in a piece. Bows and staffs add theirs when they hit. */
    private static void improve(ItemAttributeModifierEvent event) {
        var stack = event.getItemStack();
        int improvements = HunterGear.of(stack).improvements().size();
        if (improvements == 0) return;
        if (stack.getItem() instanceof HunterGear.Sword) {
            event.addModifier(Attributes.ATTACK_DAMAGE, new AttributeModifier(id("hunter_improvements"), improvements, AttributeModifier.Operation.ADD_VALUE),
                    EquipmentSlotGroup.MAINHAND);
        } else if (stack.getItem() instanceof HunterGear.Armor piece) {
            event.addModifier(Attributes.ARMOR, new AttributeModifier(id("hunter_improvements." + piece.getType().getName()), improvements * 0.5,
                    AttributeModifier.Operation.ADD_VALUE), EquipmentSlotGroup.bySlot(piece.getEquipmentSlot()));
        }
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        MATERIALS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.COMBAT) items().forEach(event::accept);
        });
        var game = NeoForge.EVENT_BUS;
        game.addListener(HunterItems::improve);
        game.addListener(HunterPowers::onIncomingDamage);
        game.addListener(HunterPowers::onDamage);
        game.addListener(HunterPowers::onTick);
        game.addListener(EventPriority.HIGH, HunterPowers::onDeath);
        game.addListener(EventPriority.LOW, HunterPowers::spread);
        game.addListener(HunterPowers::onEffect);
        game.addListener(Hunter::onHurt);
        game.addListener(EventPriority.LOWEST, Hunter::onDeath);
        game.addListener((ServerStoppedEvent event) -> Hunter.forget());
    }
}
