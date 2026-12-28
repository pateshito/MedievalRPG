package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.item.ItemProperties;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ArmorMaterial;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.event.RegisterColorHandlersEvent;
import net.neoforged.neoforge.client.event.RegisterMenuScreensEvent;
import net.neoforged.neoforge.client.extensions.common.IClientItemExtensions;
import net.neoforged.neoforge.client.extensions.common.RegisterClientExtensionsEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.hunter.HunterGear;
import rpg.medievalrpg.hunter.HunterItems;

/** The screens of the hunter and the bow that bends as it is drawn. */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
public final class HunterClient {
    private HunterClient() {}

    @SubscribeEvent
    static void screens(RegisterMenuScreensEvent event) {
        event.register(HunterItems.MENU.get(), HunterTableScreen::new);
        event.register(rpg.medievalrpg.rune.RuneItems.MENU.get(), RuneForgeScreen::new);
        event.register(rpg.medievalrpg.arsenal.Arsenal.TABLE_MENU.get(), WeaponTableScreen::new);
    }

    /** What the parts that take the colour of an essence are made of without it: bone, leather and iron. */
    private static final int[] PLAIN = {0xFFE6DEC2, 0xFF7A4A2C, 0xFFA8AAB2};

    /** Each part of the gear has the colour of one of its essences. */
    static int part(ItemStack stack, int part) {
        var essences = HunterGear.of(stack).essences();
        return part < essences.size() ? 0xFF000000 | essences.get(part).color() : PLAIN[part];
    }

    @SubscribeEvent
    static void colors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, layer) -> layer < 1 || layer > PLAIN.length ? -1 : part(stack, layer - 1), HunterItems.gear().stream().filter(item -> !(item instanceof HunterGear.Armor)).toArray(Item[]::new));
        // As it is worn: a picture for the first essence, and the trims of the other two only with them.
        event.register((stack, layer) -> layer < 1 ? -1 : layer < HunterGear.of(stack).essences().size() ? part(stack, layer) : 0, HunterItems.gear().stream().filter(item -> item instanceof HunterGear.Armor).toArray(Item[]::new));
    }

    @SubscribeEvent
    static void armor(RegisterClientExtensionsEvent event) {
        event.registerItem(new IClientItemExtensions() {
            @Override
            public int getArmorLayerTintColor(ItemStack stack, LivingEntity wearer, ArmorMaterial.Layer layer, int index, int fallback) {
                // The first essence has a texture of its own colours; the parts of the others are not drawn without them.
                return index == 0 ? -1 : HunterGear.of(stack).essences().size() < index ? 0 : index == 1 ? -1 : part(stack, index - 1);
            }
        }, HunterItems.gear().stream().filter(item -> item instanceof HunterGear.Armor).toArray(Item[]::new));
    }

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        HunterItems.BestiaryItem.setScreenHandler(() -> Minecraft.getInstance().setScreen(new BestiaryScreen()));
        event.enqueueWork(() -> {
            // Which monster the icon of a piece of armour looks like. The models are written by tools/hunter_art.py.
            for (var item : HunterItems.gear()) {
                if (!(item instanceof HunterGear.Armor)) continue;
                ItemProperties.register(item, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "prey"), (stack, level, holder, seed) -> {
                    var essences = HunterGear.of(stack).essences();
                    return essences.isEmpty() ? 0 : (essences.getFirst().ordinal() + 1) / 100F;
                });
            }
            var bow = HunterItems.BOW.get();
            ItemProperties.register(bow, ResourceLocation.withDefaultNamespace("pull"), (stack, level, holder, seed) ->
                    holder == null || holder.getUseItem() != stack ? 0 : (stack.getUseDuration(holder) - holder.getUseItemRemainingTicks()) / 20F);
            ItemProperties.register(bow, ResourceLocation.withDefaultNamespace("pulling"), (stack, level, holder, seed) ->
                    holder != null && holder.isUsingItem() && holder.getUseItem() == stack ? 1 : 0);
        });
    }
}
