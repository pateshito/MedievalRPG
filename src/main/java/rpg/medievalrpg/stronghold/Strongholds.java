package rpg.medievalrpg.stronghold;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.DeferredSpawnEggItem;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;

/** Registers what the strongholds of the evil peoples need: their people and their buildings. */
public final class Strongholds {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);
    private static final Map<Faction, DeferredHolder<EntityType<?>, EntityType<Renegade>>> PEOPLE = new EnumMap<>(Faction.class);
    private static final List<DeferredHolder<Item, ? extends Item>> EGGS = new ArrayList<>();

    static {
        people(Faction.ORC, "rebel_orc", 0x6A8C58, 0x8A1A14);
        people(Faction.GOBLIN, "goblin_raider", 0x86AD55, 0x7A5A18);
        people(Faction.DARK_ELF, "fallen_dark_elf", 0x756C8E, 0x3A1A5A);
        people(Faction.TROLL, "war_troll", 0x6F8578, 0x3A3426);
    }

    public static final DeferredHolder<EntityType<?>, EntityType<Warlord>> WARLORD = ENTITIES.register("warlord",
            () -> EntityType.Builder.<Warlord>of(Warlord::new, MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.7F).fireImmune()
                    .clientTrackingRange(10).build("warlord"));

    static {
        EGGS.add(ITEMS.registerItem("warlord_spawn_egg", properties -> new DeferredSpawnEggItem(WARLORD, 0x1A1412, 0xC23018, properties)));
    }

    private Strongholds() {}

    private static void people(Faction faction, String id, int back, int spots) {
        var type = ENTITIES.<EntityType<Renegade>>register(id, () -> EntityType.Builder
                .<Renegade>of((self, level) -> new Renegade(self, level, faction), MobCategory.MONSTER).sized(0.6F, 1.95F).eyeHeight(1.7F)
                .clientTrackingRange(8).build(id));
        PEOPLE.put(faction, type);
        EGGS.add(ITEMS.registerItem(id + "_spawn_egg", properties -> new DeferredSpawnEggItem(type, back, spots, properties)));
    }

    public static EntityType<Renegade> type(Faction faction) {
        return PEOPLE.get(faction).get();
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        StrongholdStructure.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            for (var faction : Faction.values()) event.put(type(faction), Renegade.attributes(faction).build());
            event.put(WARLORD.get(), Warlord.attributes().build());
        });
        bus.addListener((RegisterSpawnPlacementsEvent event) -> {
            for (var faction : Faction.values()) {
                event.register(type(faction), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Renegade::reinforce,
                        RegisterSpawnPlacementsEvent.Operation.REPLACE);
            }
        });
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) EGGS.forEach(egg -> event.accept(egg.get()));
        });
    }
}
