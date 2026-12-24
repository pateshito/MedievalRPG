package rpg.medievalrpg.rune;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.TradeCatalog;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class RuneTests {
    private static final String PLATFORM = "rpg_platform";

    private RuneTests() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer player(GameTestHelper helper, String name, String race) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE)
                .createCharacter(new CharacterIdentity(name, id(race), id("warrior"))).orElseThrow());
        return player;
    }

    private static void level(ServerPlayer player, int level) {
        player.setData(ModAttachments.FORGE, new ForgeState(ForgeState.start(level), Set.of()));
    }

    private static ItemStack runed(ItemStack stack, Rune... runes) {
        for (var rune : runes) RuneSmith.engrave(stack, rune);
        return stack;
    }

    private static Mob monster(GameTestHelper helper, int x, int z) {
        var monster = EntityType.HUSK.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), MobSpawnType.COMMAND);
        monster.setNoAi(true);
        for (var slot : EquipmentSlot.values()) monster.setItemSlot(slot, ItemStack.EMPTY);
        monster.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        monster.setHealth(1000);
        return monster;
    }

    /** What a blow of 10 takes from {@code target}. */
    private static float hit(ServerPlayer player, LivingEntity target) {
        float before = target.getHealth();
        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), 10);
        return before - target.getHealth();
    }

    /** What a blow takes when it is not a critical one, which come by chance. */
    private static float plainHit(ServerPlayer player, LivingEntity target) {
        float least = Float.MAX_VALUE;
        for (int i = 0; i < 12; i++) least = Math.min(least, hit(player, target));
        return least;
    }

    private static void put(RuneForgeMenu menu, ServerPlayer player, int slot, ItemStack stack) {
        menu.setCarried(stack);
        menu.clicked(slot, 0, ClickType.PICKUP, player);
    }

    private static ItemStack stone(Rune rune) {
        return new ItemStack(RuneItems.rune(rune));
    }

    private static void end(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) TestPlayers.leave(player);
        helper.killAllEntities();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void forgeEngravesAndTakesOut(GameTestHelper helper) {
        var dwarf = player(helper, "rpg-dwarf", "dwarf");
        var bag = dwarf.getInventory();
        var at = helper.absolutePos(new BlockPos(4, 2, 3));
        helper.getLevel().setBlockAndUpdate(at, RuneItems.FORGE.get().defaultBlockState());
        var menu = new RuneForgeMenu(1, bag, ContainerLevelAccess.create(helper.getLevel(), at));
        check(menu.stillValid(dwarf), "the forge is too far");
        int held = RuneForgeMenu.HELD, first = RuneForgeMenu.slot(held, 0), second = RuneForgeMenu.slot(held, 1);
        put(menu, dwarf, first, stone(Rune.FURY));
        check(menu.getCarried().getCount() == 1, "a rune went into nothing");
        put(menu, dwarf, held, new ItemStack(HunterItems.SWORD.get()));
        check(!menu.getCarried().isEmpty(), "hunting gear takes runes");
        put(menu, dwarf, held, new ItemStack(Items.IRON_SWORD));
        check(menu.getCarried().isEmpty(), "the sword does not go on the forge");
        for (var wrong : List.of(Rune.STONE, Rune.HASTE, Rune.EMBER)) {
            put(menu, dwarf, first, stone(wrong));
            check(menu.getCarried().getCount() == 1, wrong + " was engraved in the sword of an apprentice");
        }
        put(menu, dwarf, first, new ItemStack(RuneItems.rune(Rune.FURY), 2));
        check(menu.getCarried().getCount() == 1 && RuneSmith.runes(menu.piece(held)).equals(List.of(Rune.FURY)), "fury was not engraved with one rune");
        check(RuneSmith.state(dwarf).equals(new ForgeState(ForgeState.NEW_RUNE, Set.of(Rune.FURY))), "engraving taught " + RuneSmith.state(dwarf));
        put(menu, dwarf, second, stone(Rune.TEMPER));
        check(menu.getCarried().getCount() == 1, "an apprentice used a slot that is not open");
        level(dwarf, 3);
        put(menu, dwarf, second, stone(Rune.FURY));
        check(menu.getCarried().getCount() == 1, "the same rune was engraved twice");
        put(menu, dwarf, second, stone(Rune.EMBER));
        check(RuneSmith.runes(menu.piece(held)).equals(List.of(Rune.FURY, Rune.EMBER)), "the second rune was not engraved");

        bag.clearContent();
        for (var click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW)) {
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(first, 0, click, dwarf);
            check(menu.getCarried().isEmpty() && bag.isEmpty() && RuneSmith.runes(menu.piece(held)).size() == 2, "a rune came out for free with " + click);
        }
        bag.setItem(20, new ItemStack(RuneItems.RUNESTONE.get(), 2));
        menu.clicked(first, 0, ClickType.PICKUP, dwarf);
        check(menu.getCarried().is(RuneItems.rune(Rune.FURY)) && bag.countItem(RuneItems.RUNESTONE.get()) == 1
                && RuneSmith.runes(menu.piece(held)).equals(List.of(Rune.EMBER)), "fury did not come out for a runestone");

        menu.setCarried(ItemStack.EMPTY);
        dwarf.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        put(menu, dwarf, RuneForgeMenu.slot(1, 0), stone(Rune.MOUNTAIN));
        check(RuneSmith.runes(dwarf.getItemBySlot(EquipmentSlot.CHEST)).equals(List.of(Rune.MOUNTAIN)), "the chestplate worn did not take the rune");
        menu.removed(dwarf);
        check(bag.countItem(Items.IRON_SWORD) == 1, "the sword was left on the forge");

        // Whoever is not a dwarf wears runes, but does not engrave them.
        var human = player(helper, "rpg-not-dwarf", "human");
        human.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
        var other = new RuneForgeMenu(1, human.getInventory(), ContainerLevelAccess.create(helper.getLevel(), at));
        put(other, human, RuneForgeMenu.slot(1, 0), stone(Rune.STONE));
        check(other.getCarried().getCount() == 1, "a human engraved a rune");
        end(helper, dwarf, human);
    }

    @GameTest(template = PLATFORM)
    public static void weaponRunesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-runed", "human");
        var target = monster(helper, 5, 5);
        human.getInventory().selected = 0;
        human.getInventory().setItem(0, new ItemStack(Items.STICK));
        float plain = plainHit(human, target);
        human.getInventory().setItem(0, runed(new ItemStack(Items.IRON_SWORD), Rune.FURY, Rune.FROST, Rune.EMBER));
        float fury = plainHit(human, target);
        check(Math.abs(fury / plain - 1 - RunePowers.FURY) < 0.01, "fury turned " + plain + " into " + fury);
        check(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN) && target.isOnFire(), "frost or ember did nothing");
        human.getInventory().setItem(0, runed(new ItemStack(Items.IRON_SWORD), Rune.THIRST));
        human.setHealth(4);
        float dealt = hit(human, target);
        check(Math.abs(human.getHealth() - 4 - Math.min(RunePowers.THIRST_MOST, dealt * RunePowers.THIRST)) < 0.01, "thirst healed " + (human.getHealth() - 4) + " for " + dealt);
        var near = monster(helper, 6, 5);
        RunePowers.thunder(human, target);
        check(near.getHealth() < near.getMaxHealth(), "the thunder did not jump");
        check(human.getHealth() > 4 && human.isAlive(), "the thunder hurt its owner");

        var worn = runed(new ItemStack(Items.DIAMOND_SWORD), Rune.TEMPER);
        int left = RuneSmith.wear(worn, 1_000, RandomSource.create(7));
        check(left > 740 && left < 860, "a tempered sword took " + left + " of 1000");
        check(RuneSmith.wear(new ItemStack(Items.DIAMOND_SWORD), 1_000, RandomSource.create(7)) == 1_000, "a plain sword is tempered");
        end(helper, human);
    }

    @GameTest(template = PLATFORM)
    public static void armorRunesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-armoured", "human");
        // A player that has just joined cannot be hurt for three seconds.
        helper.runAfterDelay(65, () -> armorRunes(helper, human));
    }

    private static void armorRunes(GameTestHelper helper, ServerPlayer human) {
        var level = helper.getLevel();
        human.setHealth(human.getMaxHealth());
        float full = human.getHealth();
        java.util.function.Function<net.minecraft.world.damagesource.DamageSource, Float> hurt = source -> {
            human.setHealth(full);
            human.invulnerableTime = 0;
            human.hurt(source, 4);
            return full - human.getHealth();
        };
        var chest = new ItemStack(Items.LEATHER_CHESTPLATE);
        human.setItemSlot(EquipmentSlot.CHEST, chest);
        float magic = hurt.apply(level.damageSources().magic()), fire = hurt.apply(level.damageSources().inFire());
        runed(chest, Rune.STONE, Rune.HEARTH, Rune.OATH);
        float magicAfter = hurt.apply(level.damageSources().magic()), fireAfter = hurt.apply(level.damageSources().inFire());
        check(Math.abs(magicAfter / magic - (1 - RunePowers.STONE)) < 0.01, "stone turned " + magic + " into " + magicAfter);
        check(Math.abs(fireAfter / fire - (1 - RunePowers.STONE) * (1 - RunePowers.HEARTH)) < 0.01, "hearth turned " + fire + " into " + fireAfter);

        check(!human.hasEffect(MobEffects.ABSORPTION), "the oath was kept too soon");
        human.setHealth(full * 0.35F);
        human.invulnerableTime = 0;
        human.hurt(level.damageSources().magic(), full * 0.15F);
        check(human.hasEffect(MobEffects.ABSORPTION) && human.hasEffect(MobEffects.DAMAGE_RESISTANCE), "the oath was not kept at " + human.getHealth());
        human.removeAllEffects();
        human.setHealth(full * 0.35F);
        human.invulnerableTime = 0;
        human.hurt(level.damageSources().magic(), full * 0.15F);
        check(!human.hasEffect(MobEffects.ABSORPTION), "the oath was kept twice in a row");

        var push = new double[1];
        runed(new ItemStack(Items.IRON_BOOTS), Rune.MOUNTAIN).forEachModifier(EquipmentSlot.FEET, (attribute, modifier) -> {
            if (attribute.equals(Attributes.KNOCKBACK_RESISTANCE)) push[0] += modifier.amount();
        });
        check(Math.abs(push[0] - RunePowers.MOUNTAIN) < 1.0E-6, "the mountain resists " + push[0]);
        end(helper, human);
    }

    /** Ore gives runestones to dwarves only, and not the ore that a player placed. */
    @GameTest(template = PLATFORM)
    public static void oreGivesRunestones(GameTestHelper helper) {
        var dwarf = player(helper, "rpg-miner", "dwarf");
        var elf = player(helper, "rpg-elf-miner", "elf");
        int xp = RuneSmith.state(dwarf).xp();
        for (var miner : List.of(elf, dwarf)) {
            miner.getInventory().selected = 0;
            miner.getInventory().setItem(0, new ItemStack(Items.NETHERITE_PICKAXE));
            for (int i = 0; i < 150; i++) {
                var at = new BlockPos(4, 2, 4);
                helper.setBlock(at, Blocks.IRON_ORE);
                miner.gameMode.destroyBlock(helper.absolutePos(at));
            }
            int stones = helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(2)).stream()
                    .filter(drop -> drop.getItem().is(RuneItems.RUNESTONE.get())).mapToInt(drop -> drop.getItem().getCount()).sum();
            check(miner == dwarf ? stones > 0 : stones == 0, miner.getGameProfile().getName() + " found " + stones + " runestones");
        }
        check(RuneSmith.state(dwarf).xp() == xp + 150 * RuneSmith.ORE_XP, "mining taught " + RuneSmith.state(dwarf).xp());
        check(RuneSmith.state(elf).equals(ForgeState.EMPTY), "an elf learned to forge");
        end(helper, dwarf, elf);
    }

    @GameTest(template = PLATFORM)
    public static void smithsEngraveAndStatesAreSaved(GameTestHelper helper) {
        var shops = TradeCatalog.DEFAULT;
        check(shops.shop("smithy", RuneSmith.RACE).services().stream().anyMatch(service -> service.id().equals("engrave")), "dwarven smiths do not engrave");
        check(shops.shop("smithy", id("human")).services().stream().noneMatch(service -> service.id().equals("engrave")), "human smiths engrave");
        var customer = player(helper, "rpg-customer", "human");
        var sword = new ItemStack(Items.IRON_SWORD);
        check(RuneSmith.canHire(sword) && !RuneSmith.canHire(new ItemStack(Items.APPLE)) && !RuneSmith.canHire(ItemStack.EMPTY), "the wrong things can be engraved");
        RuneSmith.engraveFor(customer, sword);
        check(RuneSmith.runes(sword).size() == 1 && !RuneSmith.canHire(sword), "the smith engraved " + RuneSmith.runes(sword));
        var saved = (net.minecraft.nbt.CompoundTag) sword.save(helper.getLevel().registryAccess());
        check(ItemStack.isSameItemSameComponents(sword, ItemStack.parseOptional(helper.getLevel().registryAccess(), saved)), "the runes were not saved");
        var state = new ForgeState(300, Set.of(Rune.FURY, Rune.OATH));
        check(ForgeState.CODEC.parse(NbtOps.INSTANCE, ForgeState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow().equals(state), "the forging level was not saved");
        end(helper, customer);
    }

    @GameTest(template = PLATFORM)
    public static void everyRuneIsComplete(GameTestHelper helper) {
        var colors = new HashSet<Integer>();
        var recipes = helper.getLevel().getRecipeManager();
        for (var rune : Rune.values()) {
            check(colors.add(rune.color()), rune + " looks like another");
            check(rune.level() >= 1 && rune.level() <= ForgeState.MAX_LEVEL, rune + " cannot be engraved");
            check(recipes.byKey(BuiltInRegistries.ITEM.getKey(RuneItems.rune(rune))).isPresent(), rune + " has no recipe");
        }
        helper.succeed();
    }
}
