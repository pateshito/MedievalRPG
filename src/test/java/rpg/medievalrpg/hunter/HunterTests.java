package rpg.medievalrpg.hunter;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** Humans as hunters: what kills teach, the table, the limit of points and what the essences do. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class HunterTests {
    private static final String PLATFORM = "rpg_platform";

    private HunterTests() {}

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

    private static <T extends Mob> T monster(GameTestHelper helper, EntityType<T> type, int x, int z, MobSpawnType how) {
        var monster = type.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), how);
        monster.setNoAi(true);
        for (var slot : EquipmentSlot.values()) monster.setItemSlot(slot, ItemStack.EMPTY);
        return monster;
    }

    private static void kill(ServerPlayer player, LivingEntity monster) {
        monster.invulnerableTime = 0;
        monster.hurt(player.damageSources().playerAttack(player), 1000);
    }

    private static ItemStack gear(Item item, Prey... essences) {
        var stack = new ItemStack(item);
        stack.set(HunterItems.GEAR.get(), new GearState(List.of(), List.of(essences)));
        return stack;
    }

    private static void level(ServerPlayer player, int level) {
        var kills = new java.util.HashMap<String, Integer>();
        for (var prey : Prey.values()) kills.put(prey.species(), HunterState.STUDIED);
        player.setData(ModAttachments.HUNTER, new HunterState(kills, HunterState.start(level), Set.of()));
    }

    /** A blow with what the player holds, with the damage it would have with a full swing. */
    private static void hit(ServerPlayer player, LivingEntity target) {
        target.invulnerableTime = 0;
        target.hurt(player.damageSources().playerAttack(player), 2);
    }

    private static void end(GameTestHelper helper, ServerPlayer... players) {
        for (var player : players) TestPlayers.leave(player);
        helper.killAllEntities();
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void killsTeachHumans(GameTestHelper helper) {
        var human = player(helper, "rpg-hunter", "human");
        var helperHuman = player(helper, "rpg-ally", "human");
        var elf = player(helper, "rpg-elf", "elf");
        var first = monster(helper, EntityType.ZOMBIE, 5, 5, MobSpawnType.NATURAL);
        first.hurt(helperHuman.damageSources().playerAttack(helperHuman), 1);
        first.invulnerableTime = 0;
        first.hurt(elf.damageSources().playerAttack(elf), 1);
        kill(human, first);
        check(Hunter.state(human).kills(Prey.ZOMBIE) == 1 && Hunter.state(human).xp() == 25, "the first kill taught " + Hunter.state(human));
        check(Hunter.state(helperHuman).xp() == 25, "whoever helped learned nothing");
        check(Hunter.state(elf).equals(HunterState.EMPTY), "an elf learned to hunt");
        kill(human, monster(helper, EntityType.HUSK, 5, 5, MobSpawnType.NATURAL));
        check(Hunter.state(human).kills(Prey.ZOMBIE) == 2 && Hunter.state(human).xp() == 27, "a husk did not count as a zombie");
        kill(human, monster(helper, EntityType.ZOMBIE, 5, 5, MobSpawnType.SPAWNER));
        check(Hunter.state(human).xp() == 27, "a monster from a spawner taught something");
        end(helper, human, helperHuman, elf);
    }

    @GameTest(template = PLATFORM)
    public static void knifeTakesEssences(GameTestHelper helper) {
        var human = player(helper, "rpg-skinner", "human");
        human.setData(ModAttachments.HUNTER, new HunterState(Map.of(Prey.CREEPER.species(), HunterState.STUDIED - 1), 0, Set.of()));
        kill(human, monster(helper, EntityType.CREEPER, 5, 5, MobSpawnType.NATURAL));
        check(drops(helper, HunterItems.essence(Prey.CREEPER)) == 0, "an essence was taken without a knife");
        human.setData(ModAttachments.HUNTER, new HunterState(Map.of(Prey.CREEPER.species(), HunterState.STUDIED - 1), 0, Set.of()));
        human.getInventory().setItem(20, new ItemStack(HunterItems.KNIFE.get()));
        kill(human, monster(helper, EntityType.CREEPER, 5, 5, MobSpawnType.NATURAL));
        check(drops(helper, HunterItems.essence(Prey.CREEPER)) == 1, "the tenth kill did not give the essence");
        check(human.getInventory().getItem(20).getDamageValue() == 1, "the knife did not wear");
        end(helper, human);
    }

    private static int drops(GameTestHelper helper, Item item) {
        return helper.getLevel().getEntitiesOfClass(ItemEntity.class, helper.getBounds().inflate(2), entity -> entity.getItem().is(item)).size();
    }

    @GameTest(template = PLATFORM)
    public static void levelsAndSaving(GameTestHelper helper) {
        int xp = 0;
        for (int kill = 1; kill <= 200; kill++) xp += HunterState.worth(kill);
        check(xp == 103, "a species teaches " + xp);
        check(new HunterState(Map.of(), 99, Set.of()).level() == 1 && new HunterState(Map.of(), 100, Set.of()).level() == 2
                && new HunterState(Map.of(), 5000, Set.of()).level() == HunterState.MAX_LEVEL, "wrong levels");
        var state = new HunterState(Map.of("minecraft:zombie", 12), 47, Set.of(Mix.LAST_WORD));
        check(HunterState.CODEC.parse(NbtOps.INSTANCE, HunterState.CODEC.encodeStart(NbtOps.INSTANCE, state).getOrThrow()).getOrThrow().equals(state), "the state was not saved");
        var gear = new GearState(List.of(Prey.SPIDER), List.of(Prey.ZOMBIE, Prey.CREEPER));
        check(GearState.CODEC.parse(NbtOps.INSTANCE, GearState.CODEC.encodeStart(NbtOps.INSTANCE, gear).getOrThrow()).getOrThrow().equals(gear), "the gear was not saved");
        for (var item : HunterItems.items()) {
            if (item instanceof HunterItems.PreyItem) continue;
            var name = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item);
            var recipe = helper.getLevel().getRecipeManager().byKey(name);
            check(recipe.isPresent() && recipe.get().value().getResultItem(helper.getLevel().registryAccess()).is(item), "there is no recipe for " + name);
        }
        helper.succeed();
    }

    /** Everything is done by putting things beside a piece and taking them, with nothing lost or free. */
    @GameTest(template = PLATFORM)
    public static void tableImprovesAndGrafts(GameTestHelper helper) {
        var human = player(helper, "rpg-smith", "human");
        var at = helper.absolutePos(new BlockPos(4, 2, 3));
        helper.getLevel().setBlockAndUpdate(at, HunterItems.TABLE.get().defaultBlockState());
        var menu = new HunterTableMenu(1, human.getInventory(), ContainerLevelAccess.create(helper.getLevel(), at));
        check(menu.stillValid(human), "the table is too far");
        int weapon = HunterTableMenu.WEAPON, improve = HunterTableMenu.slot(weapon, HunterTableMenu.ESSENCES);
        int first = HunterTableMenu.slot(weapon, 0), second = HunterTableMenu.slot(weapon, 1);
        put(menu, human, first, new ItemStack(HunterItems.essence(Prey.SPIDER)));
        check(menu.getCarried().getCount() == 1, "an essence went into nothing");
        put(menu, human, weapon, new ItemStack(HunterItems.SWORD.get()));
        check(menu.getCarried().isEmpty(), "the sword does not go on the table");
        menu.setCarried(new ItemStack(HunterItems.material(Prey.SPIDER), 3));
        menu.clicked(improve, 0, ClickType.PICKUP, human);
        check(menu.getCarried().getCount() == 3, "it took too few materials");
        menu.setCarried(new ItemStack(HunterItems.material(Prey.SPIDER), 5));
        menu.clicked(improve, 1, ClickType.PICKUP, human);
        check(menu.getCarried().getCount() == 1, "it was not improved for 4 materials: " + menu.getCarried());
        var damage = new double[1];
        menu.piece(weapon).forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.equals(Attributes.ATTACK_DAMAGE)) damage[0] += modifier.amount();
        });
        check(damage[0] == 6, "the improved sword adds " + damage[0]);
        put(menu, human, improve, new ItemStack(HunterItems.material(Prey.ZOMBIE), 64));
        check(menu.getCarried().getCount() == 64, "an apprentice made a second improvement");

        put(menu, human, first, new ItemStack(HunterItems.essence(Prey.SPIDER)));
        check(menu.getCarried().getCount() == 1, "an unknown essence was grafted");
        level(human, 1);
        put(menu, human, second, new ItemStack(HunterItems.essence(Prey.SPIDER)));
        check(menu.getCarried().getCount() == 1, "an apprentice used a slot that is not open");
        put(menu, human, first, new ItemStack(HunterItems.essence(Prey.SPIDER)));
        check(menu.getCarried().isEmpty() && menu.getSlot(first).getItem().is(HunterItems.essence(Prey.SPIDER)), "the essence was not grafted");
        level(human, 3);
        put(menu, human, first, new ItemStack(HunterItems.essence(Prey.BLAZE)));
        check(menu.getCarried().is(HunterItems.essence(Prey.BLAZE)), "an essence was changed for another without paying");
        put(menu, human, second, new ItemStack(HunterItems.essence(Prey.BLAZE)));
        check(menu.getCarried().isEmpty(), "a hunter could not graft a second essence");
        check(Hunter.state(human).mixes().equals(Set.of(Mix.BURNING_VENOM)), "the mix was not discovered: " + Hunter.state(human).mixes());

        var spider = HunterItems.essence(Prey.SPIDER);
        var bag = human.getInventory();
        for (var click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP, ClickType.THROW)) {
            menu.setCarried(ItemStack.EMPTY);
            menu.clicked(first, 0, click, human);
            check(menu.getCarried().isEmpty() && bag.countItem(spider) == 0 && HunterGear.of(menu.piece(weapon)).essences().size() == 2, "an essence was taken out for free with " + click);
        }
        for (var click : List.of(ClickType.PICKUP, ClickType.QUICK_MOVE, ClickType.SWAP)) {
            bag.clearContent();
            menu.setCarried(ItemStack.EMPTY);
            bag.setItem(20, new ItemStack(HunterItems.material(Prey.SPIDER), 5));
            menu.clicked(menu.getSlot(first).getItem().is(spider) ? first : second, 0, click, human);
            int got = bag.countItem(spider) + (menu.getCarried().is(spider) ? 1 : 0);
            check(got == 1 && bag.countItem(HunterItems.material(Prey.SPIDER)) == 1, click + " gave " + got + " essences and left " + bag.countItem(HunterItems.material(Prey.SPIDER)) + " materials");
            check(HunterGear.of(menu.piece(weapon)).equals(new GearState(List.of(Prey.SPIDER), List.of(Prey.BLAZE))), "the piece ended as " + HunterGear.of(menu.piece(weapon)));
            menu.setCarried(ItemStack.EMPTY);
            put(menu, human, second, new ItemStack(spider));
            check(menu.getCarried().isEmpty(), "the essence did not go back");
        }

        // What is worn changes on the player, and the things carried do not go anywhere by themselves.
        bag.clearContent();
        human.setItemSlot(EquipmentSlot.CHEST, new ItemStack(HunterItems.armor(EquipmentSlot.CHEST)));
        put(menu, human, HunterTableMenu.slot(1, 0), new ItemStack(spider));
        check(HunterGear.of(human.getItemBySlot(EquipmentSlot.CHEST)).essences().equals(List.of(Prey.SPIDER)), "the chestplate worn did not take the essence");
        bag.setItem(9, new ItemStack(spider));
        menu.clicked(menu.slots.size() - 36, 0, ClickType.QUICK_MOVE, human);
        check(bag.countItem(spider) == 1, "a quick move grafted an essence somewhere");
        menu.removed(human);
        check(bag.countItem(HunterItems.SWORD.get()) == 1, "the sword was left on the table");
        end(helper, human);
    }

    private static void put(HunterTableMenu menu, ServerPlayer human, int slot, ItemStack stack) {
        menu.setCarried(stack);
        menu.clicked(slot, 0, ClickType.PICKUP, human);
    }

    /** The level limits the points; the armour goes first, and the same ability twice counts once. */
    @GameTest(template = PLATFORM)
    public static void levelLimitsEssences(GameTestHelper helper) {
        var human = player(helper, "rpg-limited", "human");
        level(human, 1);
        human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.ZOMBIE));
        human.setItemSlot(EquipmentSlot.FEET, gear(HunterItems.armor(EquipmentSlot.FEET), Prey.ZOMBIE));
        var sword = gear(HunterItems.SWORD.get(), Prey.SPIDER);
        var loadout = Hunter.loadout(human, sword);
        check(loadout.armor().equals(Set.of(Prey.ZOMBIE)) && loadout.weapon().isEmpty() && loadout.used() == 2 && loadout.asleep() == 1, "at level 1: " + loadout);
        level(human, 2);
        check(Hunter.loadout(human, sword).weapon().equals(Set.of(Prey.SPIDER)), "at level 2 the sword is still asleep");
        check(Hunter.loadout(human, gear(HunterItems.SWORD.get(), Prey.SKELETON, Prey.SPIDER)).weapon().equals(Set.of(Prey.SKELETON)), "a second essence works at level 2");
        var broken = human.getItemBySlot(EquipmentSlot.CHEST);
        rpg.medievalrpg.item.Unusable.mark(broken, human);
        human.setItemSlot(EquipmentSlot.FEET, ItemStack.EMPTY);
        check(Hunter.loadout(human, ItemStack.EMPTY).armor().isEmpty(), "an unusable piece works");
        var elf = player(helper, "rpg-borrower", "elf");
        level(elf, 3);
        check(Hunter.loadout(elf, sword).weapon().isEmpty(), "the essences work for an elf");
        end(helper, human, elf);
    }

    @GameTest(template = PLATFORM)
    public static void weaponEssencesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-fighter", "human");
        level(human, 3);
        var target = monster(helper, EntityType.PILLAGER, 5, 5, MobSpawnType.NATURAL);
        var near = monster(helper, EntityType.PILLAGER, 6, 5, MobSpawnType.NATURAL);
        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.SWORD.get(), Prey.SPIDER, Prey.BLAZE));
        hit(human, target);
        check(target.hasEffect(MobEffects.POISON) && target.isOnFire(), "no poison or fire");
        check(near.hasEffect(MobEffects.POISON) && near.isOnFire(), "the burning venom did not spread");

        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.SWORD.get(), Prey.ZOMBIE, Prey.CREEPER));
        human.setHealth(5);
        near.invulnerableTime = 0;
        float before = near.getHealth();
        hit(human, target);
        check(near.getHealth() < before, "the blast hurt nobody");
        check(human.getHealth() > 6, "the blast did not feed its owner: " + human.getHealth());
        near.invulnerableTime = 0;
        before = near.getHealth();
        hit(human, target);
        check(near.getHealth() == before, "it exploded twice in a row");

        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.SWORD.get(), Prey.ENDERMAN));
        var from = human.position();
        hit(human, target);
        check(human.position().equals(from), "it teleported without sneaking");
        human.setShiftKeyDown(true);
        hit(human, target);
        check(human.distanceTo(target) < 2.5 && human.position().distanceTo(from) > 1, "it did not teleport behind the target");
        end(helper, human);
    }

    /** Arrows carry the bow they were shot with; the staff casts by itself and takes mana. */
    @GameTest(template = PLATFORM)
    public static void bowAndStaffWork(GameTestHelper helper) {
        var human = player(helper, "rpg-shooter", "human");
        level(human, 2);
        var target = monster(helper, EntityType.PILLAGER, 3, 6, MobSpawnType.NATURAL);
        var arrow = new Arrow(helper.getLevel(), human, new ItemStack(Items.ARROW), gear(HunterItems.BOW.get(), Prey.SPIDER));
        target.hurt(human.damageSources().arrow(arrow, human), 2);
        check(target.hasEffect(MobEffects.POISON), "the arrow has no poison");

        target.removeAllEffects();
        target.invulnerableTime = 0;
        float before = target.getHealth();
        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.STAFF.get(), Prey.SPIDER));
        human.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, target.getBoundingBox().getCenter());
        double mana = Medievalrpg.vitals().current(human).mana();
        human.gameMode.useItem(human, helper.getLevel(), human.getMainHandItem(), InteractionHand.MAIN_HAND);
        check(target.getHealth() < before && target.hasEffect(MobEffects.POISON), "the staff did nothing");
        check(Medievalrpg.vitals().current(human).mana() < mana && human.getMainHandItem().getDamageValue() == 1, "the staff was free");
        end(helper, human);
    }

    @GameTest(template = PLATFORM)
    public static void armorEssencesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-survivor", "human");
        // A player that has just joined cannot be hurt for three seconds.
        helper.runAfterDelay(65, () -> {
            level(human, 3);
            human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.ZOMBIE, Prey.CREEPER));
            var near = monster(helper, EntityType.PILLAGER, 4, 4, MobSpawnType.NATURAL);
            float before = near.getHealth();
            human.invulnerableTime = 0;
            human.hurt(human.damageSources().magic(), 1000);
            check(human.isAlive() && human.getHealth() > 5, "the essence did not cheat death");
            check(near.getHealth() < before, "the last word was not said");
            human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.ENDERMAN));
            var from = human.position();
            check(HunterPowers.dodge(human, Hunter.loadout(human, ItemStack.EMPTY)), "there was nowhere to dodge to");
            check(human.position().distanceTo(from) > 2 && !HunterPowers.dodge(human, Hunter.loadout(human, ItemStack.EMPTY)), "it dodged badly, or twice in a row");
            human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.ZOMBIE));
            human.removeAllEffects();
            human.invulnerableTime = 0;
            human.hurt(human.damageSources().magic(), 1000);
            check(!human.isAlive(), "it cheated death twice in a row");
            end(helper, human);
        });
    }

    @GameTest(template = PLATFORM)
    public static void newWeaponEssencesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-brute", "human");
        level(human, 5);
        // Nobody else ticks a player without a client.
        helper.onEachTick(() -> {
            if (human.isAlive() && !human.hasDisconnected()) human.doTick();
        });
        human.setOnGround(true);
        var target = monster(helper, EntityType.RAVAGER, 5, 5, MobSpawnType.NATURAL);
        var troll = gear(HunterItems.SWORD.get(), Prey.TROLL, Prey.SLIME, Prey.BLAZE);
        human.setItemInHand(InteractionHand.MAIN_HAND, troll);
        check(HunterPowers.harder(human, troll, target) == 1.5F, "the first blow is not a heavy one");
        hit(human, target);
        hit(human, target);
        float third = HunterPowers.harder(human, troll, target);
        check(Math.abs(third - 1.37F) < 0.001, "two blows in a row on somebody burning make the third " + third);
        human.setOnGround(false);
        check(HunterPowers.harder(human, gear(HunterItems.SWORD.get(), Prey.PHANTOM), target) == 1.3F, "no more from the air");
        human.setOnGround(true);

        var near = monster(helper, EntityType.PILLAGER, 6, 5, MobSpawnType.NATURAL);
        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.SWORD.get(), Prey.WITHER_SKELETON, Prey.WITCH));
        hit(human, target);
        check(target.hasEffect(MobEffects.WITHER) && (target.hasEffect(MobEffects.WEAKNESS) || target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN)), "no ailments");
        check(!near.hasEffect(MobEffects.WITHER), "the plague spread before the death");
        kill(human, target);
        check(near.hasEffect(MobEffects.WITHER) && near.hasEffect(MobEffects.WEAKNESS), "the plague did not spread");

        near.removeAllEffects();
        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.SWORD.get(), Prey.GUARDIAN));
        hit(human, near);
        float before = near.getHealth();
        helper.runAfterDelay(30, () -> {
            check(near.getHealth() == before - 4, "the ray took " + (before - near.getHealth()));
            end(helper, human);
        });
    }

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void newArmorEssencesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-warden", "human");
        level(human, 5);
        // Nobody else ticks a player without a client.
        helper.onEachTick(() -> {
            if (human.isAlive() && !human.hasDisconnected()) human.doTick();
        });
        // A player that has just joined cannot be hurt for three seconds.
        helper.runAfterDelay(65, () -> {
            human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.PHANTOM, Prey.WITHER_SKELETON, Prey.WITCH));
            human.setHealth(human.getMaxHealth());
            check(!human.hurt(human.damageSources().fall(), 10) && human.getHealth() == human.getMaxHealth(), "the fall hurt");
            human.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.POISON, 100));
            check(!human.hasEffect(MobEffects.POISON), "the poison worked");
            var near = monster(helper, EntityType.PILLAGER, 4, 4, MobSpawnType.NATURAL);
            human.addEffect(new net.minecraft.world.effect.MobEffectInstance(MobEffects.WEAKNESS, 1));
            HunterPowers.answer(human, near);
            check(near.hasEffect(MobEffects.WITHER), "the plague of the armour does nothing");
            human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.GUARDIAN, Prey.SLIME, Prey.TROLL));
            float before = near.getHealth();
            human.invulnerableTime = 0;
            human.hurt(human.damageSources().mobAttack(near), 4);
            check(near.getHealth() < before && near.getDeltaMovement().horizontalDistance() > 0.3, "the attacker was not pricked and thrown back");
            check(human.getHealth() < human.getMaxHealth(), "the blow did nothing");
            human.setAirSupply(5);
            human.getFoodData().setFoodLevel(10);
            float hurt = human.getHealth();
            near.discard();
            helper.runAfterDelay(30, () -> check(human.getAirSupply() == human.getMaxAirSupply() && human.getHealth() == hurt, "no air, or it healed too soon"));
            helper.runAfterDelay(200, () -> {
                check(human.getHealth() > hurt, "the wounds did not close");
                end(helper, human);
            });
        });
    }

    /** Every tenth kill gives the essence to each hunter with a knife, and only one takes the materials. */
    @GameTest(template = PLATFORM)
    public static void trollsAndPartiesGiveEssences(GameTestHelper helper) {
        var human = player(helper, "rpg-first", "human");
        var other = player(helper, "rpg-second", "human");
        check(Prey.of(rpg.medievalrpg.stronghold.Strongholds.type(rpg.medievalrpg.stronghold.Faction.TROLL)) == Prey.TROLL, "a troll is no prey");
        for (var player : List.of(human, other)) {
            player.setData(ModAttachments.HUNTER, new HunterState(Map.of(Prey.TROLL.species(), 19), 0, Set.of()));
            player.getInventory().setItem(20, new ItemStack(HunterItems.KNIFE.get()));
        }
        var troll = monster(helper, rpg.medievalrpg.stronghold.Strongholds.type(rpg.medievalrpg.stronghold.Faction.TROLL), 5, 5, MobSpawnType.STRUCTURE);
        troll.hurt(other.damageSources().playerAttack(other), 1);
        kill(human, troll);
        check(drops(helper, HunterItems.essence(Prey.TROLL)) == 2, "essences for the two: " + drops(helper, HunterItems.essence(Prey.TROLL)));
        end(helper, human, other);
    }

    /** Bosses give their essence at once, and what they teach asks for fewer kills. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void bossEssencesWork(GameTestHelper helper) {
        var human = player(helper, "rpg-kingslayer", "human");
        level(human, 5);
        human.setData(ModAttachments.HUNTER, new HunterState(Map.of(), HunterState.start(5), Set.of()));
        human.getInventory().setItem(20, new ItemStack(HunterItems.KNIFE.get()));
        for (var kind : rpg.medievalrpg.stronghold.LordKind.values()) check(Prey.of(rpg.medievalrpg.stronghold.Strongholds.lord(kind)) == Prey.LORD, kind + " is no prey");
        check(Prey.of(EntityType.WITHER) == Prey.WITHER && Prey.of(EntityType.ENDER_DRAGON) == Prey.DRAGON, "no essences of the bosses");
        var wither = monster(helper, EntityType.WITHER, 5, 5, MobSpawnType.MOB_SUMMONED);
        ((net.minecraft.world.entity.Mob) wither).setNoAi(true);
        kill(human, wither);
        check(human.getInventory().countItem(HunterItems.essence(Prey.WITHER)) == 1 && human.getInventory().countItem(HunterItems.material(Prey.WITHER)) >= 6, "the wither left nothing");
        check(Hunter.state(human).kills(Prey.WITHER) >= Prey.WITHER.studied(), "one is not enough to know it");
        wither.discard();
        helper.onEachTick(() -> {
            if (human.isAlive() && !human.hasDisconnected()) human.doTick();
        });
        var target = monster(helper, EntityType.RAVAGER, 5, 5, MobSpawnType.NATURAL);
        var near = monster(helper, EntityType.PILLAGER, 7, 5, MobSpawnType.NATURAL);
        var lord = gear(HunterItems.SWORD.get(), Prey.LORD);
        check(HunterPowers.harder(human, lord, target) == 1, "an unhurt enemy was executed");
        target.setHealth(target.getMaxHealth() * 0.3F);
        check(Math.abs(HunterPowers.harder(human, lord, target) - 1.35F) < 0.001, "no execution");
        target.setHealth(target.getMaxHealth());
        human.setItemInHand(InteractionHand.MAIN_HAND, gear(HunterItems.SWORD.get(), Prey.WITHER, Prey.DRAGON));
        float before = near.getHealth();
        hit(human, target);
        check(near.getHealth() < before && near.hasEffect(MobEffects.WITHER), "the skull did not reach the other");
        near.removeAllEffects();
        target.removeAllEffects();
        float left = target.getHealth();
        helper.runAfterDelay(65, () -> {
            check(target.getHealth() <= left - 4, "the breath did nothing: " + left + " to " + target.getHealth());
            human.setItemSlot(EquipmentSlot.CHEST, gear(HunterItems.armor(EquipmentSlot.CHEST), Prey.DRAGON, Prey.WITHER));
            near.setDeltaMovement(0, 0, 0);
            HunterPowers.answer(human, target);
            check(near.getDeltaMovement().horizontalDistance() > 0.2 || near.distanceTo(human) > 5, "no gust: " + near.getDeltaMovement() + " at " + near.distanceTo(human));
            human.setHealth(human.getMaxHealth() * 0.4F);
            human.invulnerableTime = 0;
            var arrow = new net.minecraft.world.entity.projectile.Arrow(helper.getLevel(), near, new ItemStack(Items.ARROW), null);
            check(!human.hurt(human.damageSources().arrow(arrow, near), 4), "the arrow hurt");
            check(human.hurt(human.damageSources().mobAttack(near), 4), "the blow did not hurt");
            end(helper, human);
        });
    }

    /** Everything a prey and a mix need: texts in both languages, models, textures and what the armour looks like. */
    @GameTest(template = PLATFORM)
    public static void everyPreyIsComplete(GameTestHelper helper) {
        var needed = new java.util.ArrayList<String>();
        for (var prey : Prey.values()) {
            String name = prey.getSerializedName(), key = "hunter.medievalrpg.prey." + name;
            needed.addAll(List.of(key, key + ".weapon", key + ".armor", "item.medievalrpg." + prey.material(), "item.medievalrpg.essence_" + name));
            for (var path : List.of("models/item/" + prey.material() + ".json", "models/item/essence_" + name + ".json", "textures/item/" + prey.material() + ".png",
                    "textures/item/essence_" + name + ".png", "textures/models/armor/hunter_" + name + "_layer_1.png", "textures/models/armor/hunter_" + name + "_layer_2.png")) {
                check(HunterTests.class.getResource("/assets/medievalrpg/" + path) != null, "there is no " + path);
            }
            for (var piece : List.of("helmet", "chestplate", "leggings", "boots")) for (var path : List.of("models/item/hunter_%s_%s.json", "textures/item/hunter_%s_%s.png")) {
                check(HunterTests.class.getResource("/assets/medievalrpg/" + path.formatted(piece, name)) != null, "there is no " + path.formatted(piece, name));
            }
            check(java.util.Arrays.stream(Mix.values()).anyMatch(mix -> mix.has(prey)), name + " mixes with nothing");
        }
        for (var mix : Mix.values()) for (var end : List.of("", ".weapon", ".armor")) needed.add("hunter.medievalrpg.mix." + mix.getSerializedName() + end);
        for (int level = 1; level <= HunterState.MAX_LEVEL; level++) needed.add("hunter.medievalrpg.level." + level);
        for (var language : List.of("es_es", "en_us")) {
            try (var in = HunterTests.class.getResourceAsStream("/assets/medievalrpg/lang/" + language + ".json")) {
                var texts = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(in, java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
                for (var key : needed) check(texts.has(key), "there is no " + key + " in " + language);
            } catch (java.io.IOException exception) {
                throw new GameTestAssertException(exception.toString());
            }
        }
        helper.succeed();
    }
}
