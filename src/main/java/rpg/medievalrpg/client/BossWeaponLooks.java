package rpg.medievalrpg.client;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.ItemOverrides;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.client.resources.model.ModelResourceLocation;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.BakedModelWrapper;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.stronghold.BossWeapon;

import java.util.Arrays;
import java.util.EnumMap;
import java.util.Map;

/**
 * The named weapons of the captains and the warlord look like themselves and not like the vanilla item they are. The model
 * of that item is not replaced in the resources, which would undo what other mods and packs do to it: once baked it is
 * wrapped, and the wrapper gives another model only to the stacks that {@link BossWeapon#of} recognises by their name.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class BossWeaponLooks {
    private BossWeaponLooks() {}

    private static ModelResourceLocation model(BossWeapon weapon) {
        return ModelResourceLocation.standalone(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "item/" + weapon.id()));
    }

    @SubscribeEvent
    static void load(ModelEvent.RegisterAdditional event) {
        for (var weapon : BossWeapon.values()) event.register(model(weapon));
    }

    /** After the other mods, to wrap also what they have put in its place. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void wrap(ModelEvent.ModifyBakingResult event) {
        var looks = new EnumMap<BossWeapon, BakedModel>(BossWeapon.class);
        for (var weapon : BossWeapon.values()) {
            var look = event.getModels().get(model(weapon));
            if (look != null) looks.put(weapon, look);
        }
        Arrays.stream(BossWeapon.values()).map(BossWeapon::base).distinct().forEach(item ->
                event.getModels().computeIfPresent(ModelResourceLocation.inventory(BuiltInRegistries.ITEM.getKey(item)),
                        (key, plain) -> new Wrapped(plain, looks)));
    }

    private static final class Wrapped extends BakedModelWrapper<BakedModel> {
        private final ItemOverrides overrides;

        Wrapped(BakedModel plain, Map<BossWeapon, BakedModel> looks) {
            super(plain);
            overrides = new ItemOverrides() {
                @Override
                public BakedModel resolve(BakedModel model, ItemStack stack, ClientLevel level, LivingEntity holder, int seed) {
                    var look = looks.get(BossWeapon.of(stack));
                    return look != null ? look : plain.getOverrides().resolve(plain, stack, level, holder, seed);
                }
            };
        }

        @Override
        public ItemOverrides getOverrides() {
            return overrides;
        }
    }
}
