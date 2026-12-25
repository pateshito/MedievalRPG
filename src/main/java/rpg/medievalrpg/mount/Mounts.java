package rpg.medievalrpg.mount;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.AnimalArmorItem;
import net.minecraft.world.item.ArmorMaterials;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.ServerLevelAccessor;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.MountPackets;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Registers the mounts, their eggs and the armour that vanilla horses lack. */
public final class Mounts {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final Map<MountKind, DeferredHolder<EntityType<?>, EntityType<Mount>>> TYPES = new EnumMap<>(MountKind.class);
    private static final List<DeferredHolder<Item, ? extends Item>> ALL = new ArrayList<>();

    public static final DeferredItem<AnimalArmorItem> NETHERITE_ARMOR = ITEMS.registerItem("netherite_mount_armor",
            properties -> new AnimalArmorItem(ArmorMaterials.NETHERITE, AnimalArmorItem.BodyType.EQUESTRIAN, false, properties), new Item.Properties().stacksTo(1).fireResistant());

    public static final DeferredItem<SteamCarItem> STEAM_CAR = ITEMS.registerItem("steam_car", SteamCarItem::new, new Item.Properties().stacksTo(1));

    static {
        ALL.add(STEAM_CAR);
        ALL.add(NETHERITE_ARMOR);
        for (var kind : MountKind.values()) {
            var type = ENTITIES.<EntityType<Mount>>register(kind.id(), () -> {
                var builder = EntityType.Builder.<Mount>of(Mount::new, MobCategory.CREATURE).sized(kind.wide, kind.high).eyeHeight(kind.high * 0.9F).passengerAttachments(kind.seats).clientTrackingRange(10);
                return (kind == MountKind.HELLBEAST || kind == MountKind.FIRE_DRAGON ? builder.fireImmune() : builder).build(kind.id());
            });
            TYPES.put(kind, type);
            ALL.add(ITEMS.registerItem(kind.id() + "_spawn_egg", properties -> new DeferredSpawnEggItem(type, kind.back, kind.spots, properties)));
        }
    }

    private Mounts() {}

    static EntityType<Mount> type(MountKind kind) {
        return TYPES.get(kind).get();
    }

    static boolean is(EntityType<?> type, MountKind kind) {
        return TYPES.get(kind).get() == type;
    }

    public static List<Item> items() {
        return ALL.stream().<Item>map(DeferredHolder::get).toList();
    }

    /** In the open, on natural ground; those of the Nether, on whatever there is there. */
    private static boolean spawns(EntityType<Mount> type, ServerLevelAccessor level, MobSpawnType reason, BlockPos pos, RandomSource random) {
        var ground = level.getBlockState(pos.below());
        if (MobSpawnType.isSpawner(reason)) return true;
        boolean natural = ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA) || ground.is(BlockTags.SNOW) || ground.is(BlockTags.BASE_STONE_OVERWORLD)
                || ground.is(BlockTags.BASE_STONE_NETHER) || ground.is(BlockTags.NYLIUM) || ground.is(BlockTags.SOUL_FIRE_BASE_BLOCKS) || ground.is(net.neoforged.neoforge.common.Tags.Blocks.GRAVELS);
        return natural && ground.isValidSpawn(level, pos.below(), type);
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener(MountPackets::register);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            for (var kind : MountKind.values()) event.put(type(kind), Mount.attributes(kind).build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent event) -> {
            for (var kind : MountKind.values()) {
                event.register(type(kind), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mounts::spawns, RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
        var game = NeoForge.EVENT_BUS;
        game.addListener(EventPriority.HIGHEST, Stable::onJoin);
        game.addListener(Stable::onLeave);
        game.addListener(EventPriority.LOWEST, Stable::onDeath);
        game.addListener(Stable::onStopped);
        game.addListener(EventPriority.HIGH, MountGifts::onIncomingDamage);
        game.addListener(StableYards::onTick);
    }
}
