package rpg.medievalrpg.rune;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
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

/** Registers what dwarves use: the runestone, the runes and the forge, and the runes that a thing has. */
public final class RuneItems {
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister<MenuType<?>> MENUS = DeferredRegister.create(Registries.MENU, Medievalrpg.MODID);
    private static final DeferredRegister.DataComponents COMPONENTS = DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, Medievalrpg.MODID);

    /** The runes engraved in a thing, in order. */
    public static final Supplier<DataComponentType<List<Rune>>> RUNES = COMPONENTS.registerComponentType("runes",
            builder -> builder.persistent(Rune.CODEC.listOf()).networkSynchronized(Rune.STREAM_CODEC.apply(ByteBufCodecs.list())).cacheEncoding());

    public static final DeferredItem<Item> RUNESTONE = ITEMS.registerItem("runestone", properties -> new Item(properties) {
        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(Component.translatable("item.medievalrpg.runestone.tooltip").withStyle(ChatFormatting.GRAY));
        }
    }, new Item.Properties());
    private static final Map<Rune, DeferredItem<RuneItem>> STONES = new EnumMap<>(Rune.class);

    static {
        for (var rune : Rune.values()) {
            STONES.put(rune, ITEMS.registerItem("rune_" + rune.getSerializedName(), properties -> new RuneItem(properties, rune),
                    new Item.Properties().stacksTo(16).rarity(rune.level() > 3 ? Rarity.RARE : Rarity.UNCOMMON)));
        }
    }

    public static final DeferredBlock<RuneForgeBlock> FORGE = BLOCKS.registerBlock("rune_forge", RuneForgeBlock::new,
            BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(2.5F).sound(SoundType.WOOD).noOcclusion());
    private static final DeferredItem<BlockItem> FORGE_ITEM = ITEMS.registerSimpleBlockItem(FORGE);
    public static final DeferredHolder<MenuType<?>, MenuType<RuneForgeMenu>> MENU = MENUS.register("rune_forge",
            () -> new MenuType<>(RuneForgeMenu::new, FeatureFlags.VANILLA_SET));

    private RuneItems() {}

    public static Item rune(Rune rune) {
        return STONES.get(rune).get();
    }

    public static List<Item> items() {
        var all = new ArrayList<Item>(List.of(FORGE_ITEM.get(), RUNESTONE.get()));
        for (var rune : Rune.values()) all.add(rune(rune));
        return all;
    }

    public static final class RuneItem extends Item {
        final Rune rune;

        RuneItem(Properties properties, Rune rune) {
            super(properties);
            this.rune = rune;
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip, TooltipFlag flag) {
            tooltip.add(rune.effect().withStyle(ChatFormatting.GRAY));
            tooltip.add(Component.translatable("rune.medievalrpg.places", rune.places()).withStyle(ChatFormatting.DARK_GRAY));
            tooltip.add(Component.translatable("rune.medievalrpg.asks", rune.level()).withStyle(ChatFormatting.GOLD));
        }
    }

    private static void tooltip(ItemTooltipEvent event) {
        int line = Math.min(1, event.getToolTip().size());
        for (var rune : RuneSmith.runes(event.getItemStack())) {
            event.getToolTip().add(line++, Component.literal("◆ ").withStyle(style -> style.withColor(rune.color())).append(rune.title())
                    .append(Component.literal(": ").append(rune.effect()).withStyle(ChatFormatting.GRAY)));
        }
    }

    public static void register(IEventBus bus) {
        COMPONENTS.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        MENUS.register(bus);
        var game = NeoForge.EVENT_BUS;
        game.addListener(RuneItems::tooltip);
        game.addListener(RunePowers::onAttributes);
        game.addListener(RunePowers::onIncomingDamage);
        game.addListener(RunePowers::onDamage);
        game.addListener(EventPriority.LOW, RunePowers::onOre);
        game.addListener(EventPriority.LOWEST, RuneSmith::onOre);
    }
}
