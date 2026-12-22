package rpg.medievalrpg.gametest;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.Enchantments;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.ItemAbilities;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gadget.Gadget;
import rpg.medievalrpg.gadget.Gadgets;
import rpg.medievalrpg.item.Unusable;

import java.util.UUID;

/** What runs out of uses stays, unusable, until it is repaired: vanilla things and those of any mod. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class UnusableTests {
    private static final String PLATFORM = "rpg_platform";

    private UnusableTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    /** {@code item} with one use left. */
    private static ItemStack last(Item item) {
        var stack = new ItemStack(item);
        stack.setDamageValue(stack.getMaxDamage() - 1);
        return stack;
    }

    @GameTest(template = PLATFORM)
    public static void everythingThatWearsOutStays(GameTestHelper helper) {
        var player = player(helper, "Wear");
        int seen = 0;
        for (var item : net.minecraft.core.registries.BuiltInRegistries.ITEM) {
            var stack = new ItemStack(item);
            if (!stack.isDamageableItem()) continue;
            var slot = player.getEquipmentSlotForItem(stack);
            player.setItemSlot(slot, stack);
            stack.setDamageValue(stack.getMaxDamage() - 1);
            stack.hurtAndBreak(stack.getMaxDamage() * 2, player, slot);
            // Elytra stop on their own before the last use.
            if (item instanceof net.minecraft.world.item.ElytraItem) continue;
            check(!stack.isEmpty() && player.getItemBySlot(slot) == stack, item + " was lost");
            check(Unusable.is(stack), item + " is not unusable");
            stack.setDamageValue(stack.getMaxDamage() - 1);
            check(!Unusable.is(stack), item + " cannot be repaired");
            player.setItemSlot(slot, ItemStack.EMPTY);
            seen++;
        }
        check(seen > 60, "only " + seen + " items wear out");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void anUnusableToolIsABareHand(GameTestHelper helper) {
        var player = player(helper, "Digger");
        var enchantments = helper.getLevel().registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
        var pick = last(Items.DIAMOND_PICKAXE);
        pick.enchant(enchantments.getOrThrow(Enchantments.SILK_TOUCH), 1);
        pick.enchant(enchantments.getOrThrow(Enchantments.MENDING), 1);
        player.setItemInHand(InteractionHand.MAIN_HAND, pick);
        var stone = helper.absolutePos(new BlockPos(5, 2, 5));
        helper.getLevel().setBlockAndUpdate(stone, Blocks.STONE.defaultBlockState());
        check(player.gameMode.destroyBlock(stone), "the last use must still work");
        check(Unusable.is(player.getMainHandItem()), "a pickaxe must stay in the hand at its last use");
        check(pick.getDestroySpeed(Blocks.STONE.defaultBlockState()) == 1 && !pick.isCorrectToolForDrops(Blocks.STONE.defaultBlockState()), "an unusable pickaxe still digs");
        check(pick.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH)) == 0, "an unusable pickaxe keeps its silk touch");
        check(EnchantmentHelper.getItemEnchantmentLevel(enchantments.getOrThrow(Enchantments.MENDING), pick) == 1, "mending must be able to bring it back");
        check(net.minecraft.world.level.block.Block.getDrops(Blocks.GLASS.defaultBlockState(), helper.getLevel(), stone, null, player, pick).isEmpty(), "glass drops as with silk touch");
        check(EnchantmentHelper.getEnchantmentsForCrafting(pick).size() == 2, "the enchantments must not be lost");
        var orb = new net.minecraft.world.entity.ExperienceOrb(helper.getLevel(), player.getX(), player.getY(), player.getZ(), 5);
        player.takeXpDelay = 0;
        orb.playerTouch(player);
        check(!Unusable.is(pick) && pick.getDamageValue() < pick.getMaxDamage(), "mending does not repair it");
        check(pick.getEnchantmentLevel(enchantments.getOrThrow(Enchantments.SILK_TOUCH)) == 1, "a repaired pickaxe gets its enchantments back");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void unusableThingsDoNothingUntilRepaired(GameTestHelper helper) {
        var player = player(helper, "Fighter");
        var level = helper.getLevel();
        var sword = last(Items.DIAMOND_SWORD);
        player.setItemSlot(EquipmentSlot.MAINHAND, sword);
        player.doTick();
        double armed = player.getAttributeValue(Attributes.ATTACK_DAMAGE);
        sword.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        player.doTick();
        check(player.getAttributeValue(Attributes.ATTACK_DAMAGE) < armed - 5, "an unusable sword still cuts");
        check(!sword.canPerformAction(ItemAbilities.SWORD_SWEEP), "an unusable sword sweeps");
        sword.setDamageValue(0);
        player.doTick();
        check(player.getAttributeValue(Attributes.ATTACK_DAMAGE) == armed, "a repaired sword must cut again");

        double bare = player.getAttributeValue(Attributes.ARMOR);
        var chest = last(Items.DIAMOND_CHESTPLATE);
        player.setItemSlot(EquipmentSlot.CHEST, chest);
        player.doTick();
        check(player.getAttributeValue(Attributes.ARMOR) > bare, "armour protects");
        chest.hurtAndBreak(1, player, EquipmentSlot.CHEST);
        player.doTick();
        check(player.getItemBySlot(EquipmentSlot.CHEST) == chest && player.getAttributeValue(Attributes.ARMOR) == bare, "unusable armour stays on and protects nothing");

        player.getInventory().add(new ItemStack(Items.ARROW, 8));
        var bow = last(Items.BOW);
        player.setItemSlot(EquipmentSlot.MAINHAND, bow);
        check(bow.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "a bow with one use left can be drawn");
        bow.hurtAndBreak(1, player, EquipmentSlot.MAINHAND);
        check(!player.isUsingItem(), "a bow that wears out must be let go");
        check(!bow.use(level, player, InteractionHand.MAIN_HAND).getResult().consumesAction(), "an unusable bow can be drawn");

        var shield = last(Items.SHIELD);
        player.setItemSlot(EquipmentSlot.OFFHAND, shield);
        shield.use(level, player, InteractionHand.OFF_HAND);
        check(player.isUsingItem(), "a shield can be raised");
        shield.hurtAndBreak(9, player, EquipmentSlot.OFFHAND);
        check(!player.isUsingItem() && player.getOffhandItem() == shield, "the shield must be lowered, not lost");

        var helmet = new ItemStack(Gadgets.armor(EquipmentSlot.HEAD));
        helmet.set(Gadgets.FITTED.get(), Gadget.HELMET_LAMP);
        player.setItemSlot(EquipmentSlot.HEAD, helmet);
        check(Gadgets.wears(player, Gadget.HELMET_LAMP), "a sound helmet lights");
        helmet.hurtAndBreak(helmet.getMaxDamage(), player, EquipmentSlot.HEAD);
        check(!Gadgets.wears(player, Gadget.HELMET_LAMP) && helmet.get(Gadgets.FITTED.get()) == Gadget.HELMET_LAMP, "the gadget must wait with the helmet");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void twoUnusableThingsMakeAUsableOne(GameTestHelper helper) {
        var player = player(helper, "Mender");
        var first = last(Items.IRON_AXE);
        var second = last(Items.IRON_AXE);
        for (var axe : new ItemStack[]{first, second}) axe.hurtAndBreak(1, helper.getLevel(), null, item -> {});
        var menu = new net.minecraft.world.inventory.AnvilMenu(1, player.getInventory(), net.minecraft.world.inventory.ContainerLevelAccess.create(helper.getLevel(), player.blockPosition()));
        menu.getSlot(0).set(first);
        menu.getSlot(1).set(new ItemStack(Items.IRON_INGOT, 1));
        menu.createResult();
        var mended = menu.getSlot(2).getItem();
        check(!mended.isEmpty() && !Unusable.is(mended) && !mended.has(rpg.medievalrpg.registry.ModComponents.UNUSABLE.get()), "an anvil must repair it: " + mended);
        var crafted = helper.getLevel().getRecipeManager().getRecipeFor(net.minecraft.world.item.crafting.RecipeType.CRAFTING,
                net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(first.copy(), second)), helper.getLevel()).orElseThrow()
                .value().assemble(net.minecraft.world.item.crafting.CraftingInput.of(2, 1, java.util.List.of(first.copy(), second)), helper.getLevel().registryAccess());
        check(!Unusable.is(crafted) && crafted.is(Items.IRON_AXE), "two unusable axes must make one that works");
        menu.getSlot(0).set(ItemStack.EMPTY);
        menu.getSlot(1).set(ItemStack.EMPTY);
        TestPlayers.leave(player);
        helper.succeed();
    }

    /** The helmet of a zombie wears out in the sun: it stays, but shades no more, and wolf armour stops taking the blows. */
    @GameTest(template = PLATFORM)
    public static void beastsKeepTheirUnusableArmour(GameTestHelper helper) {
        var wolf = helper.spawn(EntityType.WOLF, 3, 2, 3);
        var armour = last(Items.WOLF_ARMOR);
        wolf.setBodyArmorItem(armour);
        var level = helper.getLevel();
        float whole = wolf.getHealth();
        wolf.hurt(level.damageSources().generic(), 2);
        check(wolf.getHealth() == whole && Unusable.is(wolf.getBodyArmorItem()), "the last use of the armour must take the blow");
        wolf.invulnerableTime = 0;
        wolf.hurt(level.damageSources().generic(), 2);
        check(wolf.getHealth() < whole, "unusable wolf armour still takes the blow");
        for (var type : java.util.List.of(EntityType.ZOMBIE, EntityType.SKELETON)) {
            var undead = helper.spawn(type, 5, 2, 5);
            undead.setItemSlot(EquipmentSlot.HEAD, last(Items.LEATHER_HELMET));
            undead.aiStep();
            Unusable.mark(undead.getItemBySlot(EquipmentSlot.HEAD), undead);
            undead.aiStep();
            check(Unusable.is(undead.getItemBySlot(EquipmentSlot.HEAD)), type + " lost its helmet");
            undead.discard();
        }
        helper.succeed();
    }
}
