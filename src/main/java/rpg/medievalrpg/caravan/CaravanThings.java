package rpg.medievalrpg.caravan;

import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;

/** Registers what a caravan is made of. None of it is saved with the world: the village remembers where its caravan is. */
public final class CaravanThings {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);

    public static final DeferredHolder<EntityType<?>, EntityType<CaravanBeast>> BEAST = ENTITIES.register("caravan_beast",
            () -> EntityType.Builder.<CaravanBeast>of(CaravanBeast::new, MobCategory.MISC).sized(1.4F, 1.6F).fireImmune().noSave().noSummon().clientTrackingRange(8).updateInterval(2).build("caravan_beast"));
    public static final DeferredHolder<EntityType<?>, EntityType<CaravanCart>> CART = ENTITIES.register("caravan_cart",
            () -> EntityType.Builder.<CaravanCart>of(CaravanCart::new, MobCategory.MISC).sized(1.7F, 2.1F).fireImmune().noSave().noSummon().clientTrackingRange(8).updateInterval(4).build("caravan_cart"));
    public static final DeferredHolder<EntityType<?>, EntityType<Carter>> CARTER = ENTITIES.register("carter",
            () -> EntityType.Builder.<Carter>of(Carter::new, MobCategory.MISC).sized(0.6F, 1.9F).eyeHeight(1.65F).ridingOffset(-0.6F).fireImmune().noSave().noSummon().clientTrackingRange(8).updateInterval(2).build("carter"));

    private CaravanThings() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        bus.addListener((EntityAttributeCreationEvent event) -> {
            event.put(BEAST.get(), CaravanBeast.attributes().build());
            event.put(CARTER.get(), Carter.attributes().build());
        });
    }
}
