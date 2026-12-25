package rpg.medievalrpg.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.DragonPackets;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Registers the wild dragons, their eggs and their scales. Those that are ridden are mounts like any other. */
public final class Dragons {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(Medievalrpg.MODID);
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, Medievalrpg.MODID);
    private static final Map<DragonKind, DeferredHolder<EntityType<?>, EntityType<Dragon>>> WILD = new EnumMap<>(DragonKind.class);
    private static final Map<DragonKind, DeferredBlock<DragonEggBlock>> EGGS = new EnumMap<>(DragonKind.class);
    private static final Map<DragonKind, DeferredItem<Item>> SCALES = new EnumMap<>(DragonKind.class);
    private static final List<DeferredHolder<Item, ? extends Item>> ALL = new ArrayList<>();

    static {
        for (var kind : DragonKind.values()) {
            var type = ENTITIES.<EntityType<Dragon>>register("wild_" + kind.id(), () -> {
                var builder = EntityType.Builder.<Dragon>of((made, level) -> new Dragon(made, level, kind), MobCategory.MONSTER).sized(5.5F, 5.6F).eyeHeight(5).clientTrackingRange(12).updateInterval(2);
                return (kind == DragonKind.FIRE ? builder.fireImmune() : builder).build("wild_" + kind.id());
            });
            WILD.put(kind, type);
            var egg = BLOCKS.registerBlock(kind.id() + "_egg", properties -> new DragonEggBlock(kind, properties),
                    BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK).strength(1.5F, 1200).sound(SoundType.BONE_BLOCK).noOcclusion().lightLevel(state -> kind == DragonKind.VENOM ? 4 : 7));
            EGGS.put(kind, egg);
            ALL.add(ITEMS.registerItem(kind.id() + "_egg", properties -> new BlockItem(egg.get(), properties) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("dragon.medievalrpg.egg.needs." + kind.getSerializedName()).withStyle(ChatFormatting.GRAY));
                }
            }, new Item.Properties().stacksTo(1).rarity(Rarity.EPIC).fireResistant()));
            DeferredItem<Item> scale = ITEMS.registerItem(kind.id() + "_scale", properties -> new Item(properties) {
                @Override
                public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
                    lines.add(Component.translatable("dragon.medievalrpg.scale", DragonGear.SCALES).withStyle(ChatFormatting.GRAY));
                }
            }, new Item.Properties().rarity(Rarity.RARE).fireResistant());
            SCALES.put(kind, scale);
            ALL.add(scale);
            ALL.add(ITEMS.registerItem("wild_" + kind.id() + "_spawn_egg", properties -> new DeferredSpawnEggItem(type, kind.mount().shell(), kind.colour, properties)));
        }
    }

    static final DeferredHolder<BlockEntityType<?>, BlockEntityType<DragonEggBlock.Egg>> EGG_ENTITY = BLOCK_ENTITIES.register("dragon_egg",
            () -> BlockEntityType.Builder.of(DragonEggBlock.Egg::new, EGGS.values().stream().map(DeferredBlock::get).toArray(Block[]::new)).build(null));

    private Dragons() {}

    public static EntityType<Dragon> wild(DragonKind kind) {
        return WILD.get(kind).get();
    }

    public static DragonEggBlock egg(DragonKind kind) {
        return EGGS.get(kind).get();
    }

    /** Whether the blocks are there: the pictures of the plans are drawn without the game. */
    public static boolean ready() {
        return EGGS.get(DragonKind.FIRE).isBound();
    }

    public static Item scale(DragonKind kind) {
        return SCALES.get(kind).get();
    }

    public static List<Item> items() {
        return ALL.stream().<Item>map(DeferredHolder::get).toList();
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        BLOCKS.register(bus);
        ITEMS.register(bus);
        BLOCK_ENTITIES.register(bus);
        bus.addListener(DragonPackets::register);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            for (var kind : DragonKind.values()) event.put(wild(kind), Dragon.attributes().build());
        });
        var game = NeoForge.EVENT_BUS;
        game.addListener(Lairs::onTick);
        game.addListener(Scorch::onTick);
        game.addListener(EventPriority.LOWEST, Lairs::onBreak);
        game.addListener(EventPriority.LOWEST, Lairs::onOpen);
        game.addListener(DragonGear::onAnvil);
        game.addListener(DragonGear::onRepair);
        game.addListener(DragonGear::onIncoming);
        game.addListener(DragonGear::onDamage);
        game.addListener(DragonGear::onEffect);
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> DragonTalk.forget(event.getEntity().getUUID()));
        game.addListener((ServerStoppedEvent event) -> {
            DragonTalk.forget(null);
            Raids.onStopped();
            Lairs.forget();
        });
    }
}
