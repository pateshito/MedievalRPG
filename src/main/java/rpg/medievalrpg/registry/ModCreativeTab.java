package rpg.medievalrpg.registry;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.rune.RuneItems;
import rpg.medievalrpg.stronghold.BossWeapon;
import rpg.medievalrpg.stronghold.LordArmor;
import rpg.medievalrpg.stronghold.Strongholds;

/**
 * The creative tab with everything of the mod, by system; nothing goes in the vanilla tabs. Left out are the template
 * content and the errand items, which are worth nothing without the errand they belong to.
 */
public final class ModCreativeTab {
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Medievalrpg.MODID);
    public static final DeferredHolder<CreativeModeTab, CreativeModeTab> TAB = TABS.register("medievalrpg", () -> CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.medievalrpg"))
            .icon(() -> new ItemStack(ModItems.manual()))
            .withTabsBefore(CreativeModeTabs.SPAWN_EGGS)
            .displayItems((parameters, output) -> {
                ModItems.items().forEach(output::accept);
                HunterItems.items().forEach(output::accept);
                RuneItems.items().forEach(output::accept);
                Robots.items().forEach(output::accept);
                Gadgets.items().forEach(output::accept);
                rpg.medievalrpg.arsenal.Arsenal.items().forEach(output::accept);
                rpg.medievalrpg.accessory.Trinkets.items().forEach(output::accept);
                rpg.medievalrpg.mount.Mounts.items().forEach(output::accept);
                rpg.medievalrpg.dragon.Dragons.items().forEach(output::accept);
                rpg.medievalrpg.sea.SeaThings.items().forEach(output::accept);
                rpg.medievalrpg.hold.HoldThings.items().forEach(output::accept);
                rpg.medievalrpg.stronghold.GuildHalls.items().forEach(output::accept);
                rpg.medievalrpg.story.StoryThings.items().forEach(output::accept);
                rpg.medievalrpg.family.FamilyItems.items().forEach(output::accept);
                rpg.medievalrpg.npc.FestivalGoods.items().forEach(output::accept);
                for (var weapon : BossWeapon.values()) output.accept(weapon.stack(parameters.holders()));
                LordArmor.items().forEach(output::accept);
                output.accept(ModItems.villagerToken());
                Strongholds.eggs().forEach(output::accept);
            }).build());

    private ModCreativeTab() {}

    public static void register(IEventBus bus) {
        TABS.register(bus);
        bus.addListener((BuildCreativeModeTabContentsEvent event) -> {
            // No plain villager can come into the world, so its egg would do nothing.
            if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
                event.remove(new ItemStack(Items.VILLAGER_SPAWN_EGG), CreativeModeTab.TabVisibility.PARENT_AND_SEARCH_TABS);
            }
        });
    }
}
