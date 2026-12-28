package rpg.medievalrpg.dragon;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.AnvilUpdateEvent;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.mount.Mount;
import rpg.medievalrpg.mount.Stable;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.TestSettlement;

import java.util.UUID;

/** The dragons: how they fight, what they remember, what can be settled with them, the villages they burn and the one that is raised. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class DragonTests {
    private static final String PLATFORM = "rpg_platform";

    private DragonTests() {}

    /** It sleeps while people go on tiptoe; hurt, it fights, and hits who is before it and kills the neighbours.
     * It takes off after 320 ticks without a move of its own, and there may be more than 500 of moves in between. */
    @GameTest(template = PLATFORM, batch = "dragon_fight", timeoutTicks = 1500)
    public static void itFights(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        player.setShiftKeyDown(true);
        var dragon = dragon(helper, DragonKind.FIRE, player);
        var villager = neighbour(helper, 1, 2);
        helper.runAfterDelay(30, () -> {
            check(dragon.state() == Dragon.State.SLEEP, "it woke up with somebody on tiptoe");
            check(dragon.hasCustomName() && Lairs.of(dragon) != null && Lairs.of(dragon).home.equals(dragon.home()), "it has no lair");
            float before = dragon.getHealth();
            check(!dragon.hurt(helper.getLevel().damageSources().lava(), 10), "fire hurts it");
            dragon.hurt(player.damageSources().playerAttack(player), 10);
            check(dragon.getHealth() < before - 5 && dragon.state() == Dragon.State.GROUND && dragon.fights(player), "it does not mind being hit: " + dragon.state());
            check(Lairs.of(dragon).of(player).fought, "it forgets who hit it");
            // The head is worth more.
            dragon.invulnerableTime = 0;
            float whole = dragon.getHealth();
            dragon.getParts()[0].hurt(player.damageSources().playerAttack(player), 10);
            float head = whole - dragon.getHealth();
            dragon.invulnerableTime = 0;
            whole = dragon.getHealth();
            dragon.getParts()[2].hurt(player.damageSources().playerAttack(player), 10);
            check(head > whole - dragon.getHealth() + 1, "its head is as hard as its tail");
        });
        int[] hits = {0};
        helper.onEachTick(() -> {
            if (player.isRemoved()) return;
            if (player.getHealth() < player.getMaxHealth()) hits[0]++;
            player.setHealth(player.getMaxHealth());
            player.clearFire();
            // Whoever is thrown off the platform is put back.
            if (player.distanceToSqr(helper.absoluteVec(new Vec3(4, 2, 4))) > 14 * 14) TestPlayers.moveTo(helper, player, 1, 2, 4);
        });
        boolean[] flown = {false};
        helper.succeedWhen(() -> {
            if (dragon.state().flies()) flown[0] = true;
            check(hits[0] >= 3, "it hit " + hits[0] + " times");
            check(flown[0], "it does not fly");
            check(!villager.isAlive(), "it spares a villager");
            end(player, dragon, villager);
        });
    }

    /** The smallest of the wild ones reaches who it fights, on the ground and from the air, as the largest does. */
    @GameTest(template = PLATFORM, batch = "dragon_young_fight", timeoutTicks = 1500)
    public static void theYoungestFightsToo(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.VENOM, player);
        dragon.stage(DragonStage.YOUNG);
        helper.runAfterDelay(5, () -> dragon.hurt(player.damageSources().playerAttack(player), 5));
        int[] hits = {0};
        boolean[] flown = {false};
        helper.onEachTick(() -> {
            if (player.isRemoved()) return;
            if (player.getHealth() < player.getMaxHealth()) hits[0]++;
            player.setHealth(player.getMaxHealth());
            player.removeAllEffects();
            if (player.distanceToSqr(helper.absoluteVec(new Vec3(4, 2, 4))) > 14 * 14) TestPlayers.moveTo(helper, player, 1, 2, 4);
        });
        helper.succeedWhen(() -> {
            if (dragon.state().flies()) flown[0] = true;
            check(hits[0] >= 3 && flown[0], "it hit " + hits[0] + " times and flew: " + flown[0] + ", " + dragon.state());
            end(player, dragon);
        });
    }

    /** Woken, it kills all that lives around, and talks to the player among the dead. */
    @GameTest(template = PLATFORM, batch = "dragon_wrath", timeoutTicks = 200)
    public static void itsWrathSparesOnlyPlayers(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.FIRE, player);
        var all = new java.util.ArrayList<net.minecraft.world.entity.Mob>();
        for (var type : java.util.List.of(EntityType.COW, EntityType.HUSK, EntityType.WOLF, EntityType.IRON_GOLEM)) {
            var one = type.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(1 + all.size(), 2, 1)), MobSpawnType.COMMAND);
            one.setNoAi(true);
            all.add(one);
        }
        ((net.minecraft.world.entity.animal.Wolf) all.get(2)).tame(player);
        all.add(neighbour(helper, 1, 2));
        helper.runAfterDelay(15, () -> {
            check(dragon.state() == Dragon.State.SLEEP && all.stream().allMatch(net.minecraft.world.entity.LivingEntity::isAlive), "it kills in its sleep");
            dragon.wake(player);
            helper.runAfterDelay(25, () -> {
                check(all.stream().noneMatch(net.minecraft.world.entity.LivingEntity::isAlive), "it spares " + all.stream().filter(net.minecraft.world.entity.LivingEntity::isAlive).map(one -> one.getType().toShortString()).toList());
                check(player.getHealth() >= player.getMaxHealth(), "it hurts who it talks to");
                check(dragon.state() == Dragon.State.AWAKE && DragonTalk.answers(player) == 7, "it does not talk: " + dragon.state());
                end(player, dragon);
                helper.succeed();
            });
        });
    }

    /** After a farewell it sleeps on, though whoever it talked to is still by its side; when they have gone and come back they wake it. */
    @GameTest(template = PLATFORM, batch = "dragon_farewell", timeoutTicks = 300)
    public static void aFarewellLetsItSleep(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.STORM, player);
        helper.runAfterDelay(3, () -> {
            player.setShiftKeyDown(false);
            dragon.wake(player);
            DragonTalk.pick(player, DragonTalk.answers(player) - 1);
            check(dragon.state() == Dragon.State.SLEEP, "it does not go to sleep");
            helper.runAfterDelay(60, () -> {
                check(dragon.state() == Dragon.State.SLEEP, "it wakes up again at once: " + dragon.state());
                TestPlayers.moveTo(helper, player, 40, 2, 4);
                helper.runAfterDelay(25, () -> {
                    TestPlayers.moveTo(helper, player, 1, 2, 4);
                    helper.runAfterDelay(25, () -> {
                        check(dragon.state() == Dragon.State.AWAKE, "nobody wakes it any more: " + dragon.state());
                        end(player, dragon);
                        helper.succeed();
                    });
                });
            });
        });
    }

    /** Over a village the neighbours die too. */
    @GameTest(template = PLATFORM, batch = "dragon_village_deaths", timeoutTicks = 600)
    public static void neighboursDieInRaids(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.ICE, player);
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        var alone = TestSettlement.alone(level);
        TestSettlement.add(level, center, "human", 9);
        var villager = neighbour(helper, 1, 2);
        dragon.raid = new Raids.Flight(level, Settlements.get(level).at(center).orElseThrow(), 1);
        dragon.rehearse(Dragon.State.GROUND, Dragon.Move.GUST, villager);
        helper.onEachTick(() -> {
            if (!player.isRemoved()) player.setHealth(player.getMaxHealth());
        });
        helper.succeedWhen(() -> {
            check(!villager.isAlive(), "the neighbour has " + villager.getHealth());
            TestSettlement.remove(level, center);
            alone.run();
            end(player, dragon, villager);
        });
    }

    /** Hurt enough in the air it falls, and lies there for a while; slain, it leaves its egg and is remembered by the next. */
    @GameTest(template = PLATFORM, batch = "dragon_fall", timeoutTicks = 400)
    public static void itIsShotDownAndSlain(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.ICE, player);
        helper.runAfterDelay(3, () -> {
            dragon.rehearse(Dragon.State.RISE, Dragon.Move.NONE, player);
            helper.runAfterDelay(70, () -> {
                check(dragon.state() == Dragon.State.AIR && dragon.getY() > player.getY() + 6, "it is not in the air: " + dragon.state());
                for (int k = 0; k < 4 && dragon.state().flies(); k++) {
                    dragon.invulnerableTime = 0;
                    dragon.hurt(player.damageSources().playerAttack(player), 60);
                }
                check(dragon.state() == Dragon.State.STUNNED, "it stays up: " + dragon.state() + " with " + dragon.getHealth());
                var home = dragon.home();
                var lair = Lairs.of(dragon);
                lair.fromWorld = true;
                String name = lair.name;
                for (int k = 0; k < 30 && dragon.isAlive(); k++) {
                    dragon.invulnerableTime = 0;
                    dragon.hurt(player.damageSources().playerAttack(player), 60);
                }
                check(!dragon.isAlive() && !lair.alive && lair.before.equals(name) && lair.of(player).slayer && lair.returns > helper.getLevel().getGameTime(), "nobody knows that it is dead");
                helper.runAfterDelay(5, () -> {
                    var items = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area(helper));
                    check(items.stream().anyMatch(item -> item.getItem().is(Dragons.egg(DragonKind.ICE).asItem())), "there is no egg");
                    check(items.stream().filter(item -> item.getItem().is(Dragons.scale(DragonKind.ICE))).mapToInt(item -> item.getItem().getCount()).sum() >= 9, "there are no scales");
                    items.forEach(net.minecraft.world.entity.Entity::discard);
                    // One that somebody finds afterwards with the same body is not let in.
                    Lairs.get(helper.getLevel()).all.remove(home.asLong());
                    end(player, dragon);
                    helper.succeed();
                });
            });
        });
    }

    /** A tribute, what it asked for, a riddle and an egg for whoever has won its trust. */
    @GameTest(template = PLATFORM, batch = "dragon_talk")
    public static void itCanBeTalkedTo(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.VENOM, player);
        helper.runAfterDelay(3, () -> {
            dragon.wake(player);
            check(dragon.state() == Dragon.State.AWAKE && DragonTalk.answers(player) == 7, "it has nothing to say: " + DragonTalk.answers(player));
            var memory = Lairs.of(dragon).of(player);
            // errand, riddle, tribute, lie, who, challenge, bye
            DragonTalk.pick(player, 0);
            check(memory.errand >= 0 && DragonTalk.answers(player) == 7, "it asks for nothing");
            DragonTalk.pick(player, 0);
            check(memory.goodwill == 0 && memory.errand >= 0, "it takes nothing for something");
            for (var item : new net.minecraft.world.item.Item[]{Items.FERMENTED_SPIDER_EYE, Items.SLIME_BALL, Items.RED_MUSHROOM}) player.getInventory().add(new ItemStack(item, 24));
            DragonTalk.pick(player, 0);
            check(memory.goodwill == 1 && memory.errand < 0, "it does not thank");
            DragonTalk.pick(player, 1);
            check(memory.riddle >= 0 && DragonTalk.answers(player) == 3, "it has no riddle");
            DragonTalk.pick(player, 0);
            // Without another riddle the same day: errand, tribute, lie, who, challenge, bye.
            check(DragonTalk.answers(player) == 6, "another riddle the same day: " + DragonTalk.answers(player));
            player.getInventory().clearContent();
            DragonTalk.pick(player, 1);
            DragonTalk.pick(player, 0);
            check(memory.truce == 0, "it is paid with nothing");
            player.getInventory().add(new ItemStack(Items.GOLD_INGOT, DragonTalk.INGOTS));
            DragonTalk.pick(player, 1);
            DragonTalk.pick(player, 1);
            check(memory.truce > helper.getLevel().getGameTime() && player.getInventory().countItem(Items.GOLD_INGOT) == 0, "it keeps no word");
            memory.goodwill = DragonTalk.TRUSTED;
            // errand, lie, who, challenge, bye: a new page has the egg first.
            DragonTalk.pick(player, 2);
            DragonTalk.pick(player, 0);
            check(memory.egg && player.getInventory().countItem(Dragons.egg(DragonKind.VENOM).asItem()) == 1, "it gives no egg");
            // What was given is not given twice, and leaving lets it sleep.
            DragonTalk.pick(player, DragonTalk.answers(player) - 1);
            check(dragon.state() == Dragon.State.SLEEP && DragonTalk.answers(player) == 0, "it is still awake");
            dragon.wake(player);
            DragonTalk.pick(player, DragonTalk.answers(player) - 2);
            check(dragon.state() == Dragon.State.GROUND, "it takes no challenge");
            end(player, dragon);
            helper.succeed();
        });
    }

    /** Whoever takes its gold is not forgiven, and a new day brings back one that was lied to. */
    @GameTest(template = PLATFORM, batch = "dragon_thief", timeoutTicks = 200)
    public static void itsHoardIsItsOwn(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.STORM, player);
        helper.runAfterDelay(3, () -> {
            player.setShiftKeyDown(false);
            var gold = helper.absolutePos(new BlockPos(1, 2, 1));
            helper.getLevel().setBlockAndUpdate(gold, Blocks.GOLD_BLOCK.defaultBlockState());
            check(player.gameMode.destroyBlock(gold), "the gold cannot be taken");
            check(dragon.state() == Dragon.State.GROUND && Lairs.furious(dragon, player), "it lets itself be robbed: " + dragon.state());
            dragon.sleep();
            dragon.wake(player);
            check(dragon.state() == Dragon.State.GROUND && DragonTalk.answers(player) == 0, "it talks to thieves");
            var lair = Lairs.of(dragon);
            dragon.sleep();
            Lairs.leave(dragon, 60);
            check(dragon.isRemoved() && lair.body == null, "it did not leave");
            helper.succeedWhen(() -> {
                var back = Lairs.live(helper.getLevel(), lair);
                check(back != null && back != dragon && back.state() == Dragon.State.SLEEP, "it does not come back");
                end(player, back);
            });
        });
    }

    /** A dragon that lives near {@code center}, and no other; what is returned leaves all as it was. For the tests of other places. */
    public static Runnable near(net.minecraft.server.level.ServerLevel level, BlockPos center) {
        var data = Lairs.get(level);
        var others = java.util.Map.copyOf(data.all);
        data.all.clear();
        var lair = new Lairs.Lair(center.offset(300, 0, 0), DragonKind.FIRE);
        lair.name = "Prueba";
        data.all.put(lair.home.asLong(), lair);
        return () -> {
            data.all.clear();
            data.all.putAll(others);
        };
    }

    // The land around is still loading while the first ticks fly by: that is why it has so long.
    /** The roof it burns is as it was after two days, except for what somebody has built there since. */
    @GameTest(template = PLATFORM, batch = "dragon_raid", timeoutTicks = 4_000, skyAccess = true)
    public static void aVillageBurnsAndIsMended(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, 1, 4);
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        var alone = TestSettlement.alone(level);
        TestSettlement.add(level, center, "human", 9);
        for (int x = 2; x <= 7; x++) for (int z = 2; z <= 7; z++) level.setBlockAndUpdate(helper.absolutePos(new BlockPos(x, 6, z)), Blocks.OAK_PLANKS.defaultBlockState());
        var village = Settlements.get(level).at(center).orElseThrow();
        var data = Lairs.get(level);
        var others = java.util.Map.copyOf(data.all);
        data.all.clear();
        var lair = new Lairs.Lair(center.offset(300, 0, 0), DragonKind.FIRE);
        lair.name = "Prueba";
        data.all.put(lair.home.asLong(), lair);
        check(Raids.order(level, village, 1) != null, "nobody comes");
        boolean[] burnt = {false};
        helper.onEachTick(() -> {
            if (!player.isRemoved()) player.setHealth(player.getMaxHealth());
        });
        helper.succeedWhen(() -> {
            if (!burnt[0]) {
                check(Scorch.left(level, center) > 0, "nothing burns: " + level.getEntitiesOfClass(Dragon.class, area(helper).inflate(60)).stream().map(one -> one.state() + " at " + helper.relativeVec(one.position()) + " " + one.tickCount).toList() + " roof " + Scorch.roof(level, center));
                check(Raids.around(player), "nobody sees it");
                burnt[0] = true;
            }
            var dragon = level.getEntitiesOfClass(Dragon.class, area(helper).inflate(60)).stream().findFirst().orElse(null);
            if (dragon != null && dragon.raid != null && dragon.getHealth() > dragon.getMaxHealth() * 0.6F) {
                dragon.invulnerableTime = 0;
                dragon.hurt(player.damageSources().playerAttack(player), 60);
            }
            check(!Raids.flying(), "it is still there: " + (dragon == null ? "out of sight" : dragon.state() + " with " + dragon.getHealth() + " at " + helper.relativeVec(dragon.position())));
            check(lair.alive && lair.health < 0.8F && lair.health >= 0.3F, "it went home with " + lair.health);
            check(player.getInventory().countItem(Dragons.scale(DragonKind.FIRE)) + player.getInventory().countItem(Dragons.scale(DragonKind.ICE)) + player.getInventory().countItem(Dragons.scale(DragonKind.VENOM))
                    + player.getInventory().countItem(Dragons.scale(DragonKind.STORM)) > 0, "nobody thanks for it");
            Scorch.get(level).mend(level, level.getGameTime() + 3 * Lairs.DAY);
            check(Scorch.left(level, center) == 0, "it is never mended");
            for (int x = 2; x <= 7; x++) for (int z = 2; z <= 7; z++) {
                var at = helper.absolutePos(new BlockPos(x, 6, z));
                check(level.getBlockState(at).is(Blocks.OAK_PLANKS), "the roof is not as it was: " + level.getBlockState(at));
            }
            for (int x = 2; x <= 7; x++) for (int z = 2; z <= 7; z++) level.removeBlock(helper.absolutePos(new BlockPos(x, 6, z)), false);
            TestSettlement.remove(level, center);
            alone.run();
            data.all.clear();
            data.all.putAll(others);
            end(player);
        });
    }

    /** An egg needs what its people like; what comes out grows with food and time, and then flies with its owner. */
    @GameTest(template = PLATFORM, batch = "dragon_egg", timeoutTicks = 300)
    public static void anEggBecomesAMount(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, 1, 4);
        var pos = helper.absolutePos(new BlockPos(4, 2, 4));
        for (var kind : DragonKind.values()) {
            var likes = switch (kind) {
                case FIRE -> Blocks.MAGMA_BLOCK;
                case ICE -> Blocks.BLUE_ICE;
                case VENOM -> Blocks.MUD;
                case STORM -> Blocks.LIGHTNING_ROD;
            };
            level.removeBlock(pos.east(), false);
            // Up here the storm is as near as it gets.
            if (kind != DragonKind.STORM) check(!DragonEggBlock.cozy(kind, level, pos), "an egg of " + kind + " is well anywhere");
            level.setBlockAndUpdate(pos.east(), likes.defaultBlockState());
            check(DragonEggBlock.cozy(kind, level, pos), "an egg of " + kind + " does not like " + likes);
        }
        level.setBlockAndUpdate(pos.east(), Blocks.MAGMA_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(pos, Dragons.egg(DragonKind.FIRE).defaultBlockState());
        var egg = (DragonEggBlock.Egg) level.getBlockEntity(pos);
        egg.owner = player.getUUID();
        egg.warmth = DragonEggBlock.HATCHES - 1;
        helper.runAfterDelay(60, () -> {
            level.removeBlock(pos.east(), false);
            var all = level.getEntitiesOfClass(Mount.class, area(helper));
            check(all.size() == 1 && level.getBlockState(pos).isAir(), "there are " + all.size() + " young");
            var young = all.getFirst();
            check(young.kind() == DragonKind.FIRE.mount() && player.getUUID().equals(young.getOwnerUUID()) && young.isBaby() && young.grown() < 5 && young.getBbWidth() < 1, "it is not a young one: " + young.grown() + " and " + young.getBbWidth());
            check(!player.startRiding(young) || young.getControllingPassenger() == null, "a young one can be ridden");
            player.stopRiding();
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.BEEF, 8));
            for (int k = 0; k < 6; k++) young.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
            check(player.getMainHandItem().getCount() == 5, "it does not eat its fill and no more: " + player.getMainHandItem().getCount());
            young.stage(DragonStage.YOUNG);
            check(young.getBbWidth() > 1.5 && !young.isBaby(), "it is still small");
            young.equipSaddle(new ItemStack(Items.SADDLE), null);
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            check(player.startRiding(young, true) && young.getControllingPassenger() == player, "it cannot be ridden");
            player.stopRiding();
            Stable.forget(player);
            end(player, young);
            helper.succeed();
        });
    }

    /** From the first to the last they are larger, harder and worth more, and those that nobody has placed are of any. */
    @GameTest(template = PLATFORM, batch = "dragon_stages")
    public static void eachStageIsStronger(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var kind : DragonKind.values()) {
            var one = Dragons.wild(kind).create(level);
            var tables = new java.util.HashSet<ResourceLocation>();
            float width = 0, health = 0, head = 0;
            double damage = 0;
            for (int stage = DragonStage.YOUNG; stage <= DragonStage.LAST; stage++) {
                one.stage(stage);
                String name = kind + " of stage " + stage;
                check(one.stage() == stage && one.getBbWidth() > width && one.getMaxHealth() > health && one.getHealth() == one.getMaxHealth() && one.getAttributeValue(Attributes.ATTACK_DAMAGE) > damage, name + " is no more than the one before");
                check(one.getParts()[0].getBbWidth() > head, name + " has the head of a smaller one");
                check(tables.add(one.getLootTable().location()) && level.getServer().reloadableRegistries().getLootTable(one.getLootTable()) != net.minecraft.world.level.storage.loot.LootTable.EMPTY, name + " leaves nothing of its own: " + one.getLootTable().location());
                width = one.getBbWidth();
                health = one.getMaxHealth();
                head = one.getParts()[0].getBbWidth();
                damage = one.getAttributeValue(Attributes.ATTACK_DAMAGE);
                one.setHealth(20);
                var again = Dragons.wild(kind).create(level);
                again.load(one.saveWithoutId(new net.minecraft.nbt.CompoundTag()));
                check(again.stage() == stage && again.getHealth() == 20 && again.getBbWidth() == width, name + " is read as one of stage " + again.stage() + " with " + again.getHealth());
            }
            // Those of before had none: they are what they were.
            var tag = one.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            tag.remove("Stage");
            var old = Dragons.wild(kind).create(level);
            old.load(tag);
            check(old.stage() == DragonStage.LAST, "an old one has shrunk to " + old.stage());
        }
        int[] many = new int[5];
        for (int k = 0; k < 4000; k++) many[DragonStage.any(level.random)]++;
        check(many[0] == 0 && many[1] > many[2] && many[2] > many[3] && many[3] > many[4] && many[4] > 200, "they are found as " + java.util.Arrays.toString(many));
        helper.succeed();
    }

    /** A young wild one that nobody has hurt is won over with food, not all at once; the older ones take none. */
    @GameTest(template = PLATFORM, batch = "dragon_tame", timeoutTicks = 200)
    public static void aYoungOneIsWonOver(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, 1, 4);
        var dragon = dragon(helper, DragonKind.ICE, player);
        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
        dragon.stage(2);
        helper.runAfterDelay(3, () -> {
            player.setItemInHand(hand, new ItemStack(Items.GOLDEN_CARROT, 64));
            dragon.interact(player, hand);
            check(player.getMainHandItem().getCount() == 64, "one of stage 2 is fed");
            DragonTalk.close(player);
            dragon.sleep();
            dragon.stage(DragonStage.YOUNG);
            int coat = dragon.coat();
            for (int k = 0; k < 3; k++) dragon.interact(player, hand);
            check(player.getMainHandItem().getCount() == 63 && dragon.state() == Dragon.State.AWAKE, "it eats without chewing: " + player.getMainHandItem().getCount() + " " + dragon.state());
            var lair = Lairs.of(dragon);
            for (int k = 0; k < 20 && !dragon.isRemoved(); k++) {
                dragon.chewed();
                dragon.interact(player, hand);
            }
            check(dragon.isRemoved() && player.getMainHandItem().getCount() == 64 - (int) Dragon.TRUSTS, "it is not won over with " + (64 - player.getMainHandItem().getCount()));
            var all = level.getEntitiesOfClass(Mount.class, area(helper));
            check(all.size() == 1, "there are " + all.size());
            var own = all.getFirst();
            check(own.kind() == DragonKind.ICE.mount() && own.stage() == DragonStage.YOUNG && own.coat() == coat && player.getUUID().equals(own.getOwnerUUID()) && !own.isBaby(), "it is another");
            check(lair == null || !lair.alive, "its lair is not empty");
            Stable.forget(player);
            // One that has been hurt wants nothing from whoever did it.
            var other = dragon(helper, DragonKind.ICE, player);
            other.stage(DragonStage.YOUNG);
            helper.runAfterDelay(3, () -> {
                other.hurt(player.damageSources().playerAttack(player), 5);
                int left = player.getMainHandItem().getCount();
                other.interact(player, hand);
                check(player.getMainHandItem().getCount() == left && !other.isRemoved(), "it forgives at once");
                end(player, own, other);
                helper.succeed();
            });
        });
    }

    /** Whoever lives in a lair comes back to it as large as it was. */
    @GameTest(template = PLATFORM, batch = "dragon_lair_stage", timeoutTicks = 200)
    public static void aLairKeepsTheStage(GameTestHelper helper) {
        var level = helper.getLevel();
        var lair = new Lairs.Lair(helper.absolutePos(new BlockPos(5, 2, 4)), DragonKind.VENOM);
        lair.stage = 2;
        lair.health = 0.5F;
        var body = Lairs.body(level, lair);
        check(body.stage() == 2 && Math.abs(body.getHealth() - body.getMaxHealth() / 2) < 1, "it comes back as " + body.stage() + " with " + body.getHealth());
        var data = Lairs.get(level);
        var others = java.util.Map.copyOf(data.all);
        data.all.clear();
        data.all.put(lair.home.asLong(), lair);
        var read = Lairs.load(data.save(new net.minecraft.nbt.CompoundTag(), level.registryAccess()), level.registryAccess());
        check(read.all.get(lair.home.asLong()).stage == 2, "its lair forgets the stage");
        data.all.clear();
        data.all.putAll(others);
        helper.succeed();
    }

    /** Four scales on an anvil: the blow burns, and nobody who wears them does. */
    @GameTest(template = PLATFORM, batch = "dragon_gear")
    public static void scalesTemperGear(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        for (var kind : DragonKind.values()) {
            for (var item : new net.minecraft.world.item.Item[]{Items.IRON_SWORD, Items.BOW, Items.TRIDENT, Items.DIAMOND_CHESTPLATE}) check(DragonGear.of(temper(player, item, kind, 4)) == kind, item + " takes nothing of " + kind);
        }
        check(temper(player, Items.IRON_SWORD, DragonKind.FIRE, 3).isEmpty() && temper(player, Items.DIRT, DragonKind.FIRE, 4).isEmpty(), "anything is tempered");
        var pig = EntityType.PIG.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(2, 2, 4)), MobSpawnType.COMMAND);
        pig.getAttribute(Attributes.MAX_HEALTH).setBaseValue(200);
        pig.setHealth(200);
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, temper(player, Items.IRON_SWORD, DragonKind.FIRE, 4));
        pig.hurt(player.damageSources().playerAttack(player), 5);
        check(pig.getHealth() < 193 && pig.isOnFire(), "it is a sword like any other: " + pig.getHealth());
        player.setItemSlot(EquipmentSlot.CHEST, temper(player, Items.DIAMOND_CHESTPLATE, DragonKind.FIRE, 4));
        player.invulnerableTime = 0;
        check(!player.hurt(helper.getLevel().damageSources().lava(), 4), "lava still hurts");
        pig.discard();
        end(player);
        helper.succeed();
    }

    private static ItemStack temper(ServerPlayer player, net.minecraft.world.item.Item item, DragonKind kind, int scales) {
        var event = new AnvilUpdateEvent(new ItemStack(item), new ItemStack(Dragons.scale(kind), scales), "", 0, player);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.post(event);
        return event.getOutput();
    }

    /** Everything they say is written. */
    @GameTest(template = PLATFORM)
    public static void everyWordIsWritten(GameTestHelper helper) {
        for (var code : new String[]{"es_es", "en_us"}) {
            var texts = new java.util.HashMap<String, String>();
            try (var in = DragonTests.class.getResourceAsStream("/assets/medievalrpg/lang/" + code + ".json")) {
                Language.loadFromJson(in, texts::put);
            } catch (java.io.IOException problem) {
                throw new GameTestAssertException(problem.toString());
            }
            var keys = new java.util.ArrayList<String>();
            for (var kind : DragonKind.values()) {
                String name = kind.getSerializedName();
                for (var how : new String[]{"greet.first", "greet.known", "greet.truce", "greet.friend", "greet.grudge", "greet.slayer", "who", "again", "errand", "brought", "fooled", "caught"}) keys.add("dragon.medievalrpg.talk." + how + "." + name);
                for (var path : new String[]{"named.", "egg.needs.", "gear.weapon.", "gear.chest."}) keys.add("dragon.medievalrpg." + path + name);
                keys.add("stronghold.medievalrpg.lair_" + name);
                keys.add("mount.medievalrpg." + kind.id() + ".about");
                keys.add("mount.medievalrpg." + kind.id() + ".gift");
                keys.add(Dragons.wild(kind).getDescriptionId());
                keys.add(Dragons.egg(kind).getDescriptionId());
                keys.add(kind.mount().type().getDescriptionId());
            }
            for (int stage = DragonStage.YOUNG; stage <= DragonStage.LAST; stage++) keys.add("mount.medievalrpg.dragon.stage." + stage);
            keys.addAll(java.util.List.of("dragon.medievalrpg.stage", "dragon.medievalrpg.tame.chews", "dragon.medievalrpg.tame.trusts", "mount.medievalrpg.dragon.eats", "mount.medievalrpg.dragon.full", "mount.medievalrpg.dragon.won"));
            for (var item : Dragons.items()) keys.add(item.getDescriptionId());
            for (int i = 0; i < DragonTalk.RIDDLES.length; i++) {
                keys.add("dragon.medievalrpg.talk.riddle." + i);
                for (int k = 0; k < 3; k++) keys.add("dragon.medievalrpg.talk.answer.riddle." + i + "." + k);
            }
            for (var key : keys) check(texts.containsKey(key), key + " is not in " + code);
        }
        helper.succeed();
    }

    // ---- the pieces

    private static Dragon dragon(GameTestHelper helper, DragonKind kind, ServerPlayer player) {
        // Others of these tests may have left a lair here.
        Lairs.get(helper.getLevel()).all.remove(helper.absolutePos(new BlockPos(5, 2, 4)).asLong());
        var dragon = Dragons.wild(kind).spawn(helper.getLevel(), helper.absolutePos(new BlockPos(5, 2, 4)), MobSpawnType.COMMAND);
        check(dragon != null, "there is no " + kind);
        dragon.stage(DragonStage.LAST);
        player.setShiftKeyDown(true);
        return dragon;
    }

    /** One of the mod's people: a plain villager is not let into the world. */
    private static net.minecraft.world.entity.npc.Villager neighbour(GameTestHelper helper, int x, int z) {
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        check(Medievalrpg.villagers().spawn(helper.getLevel(), pos, false), "there is no neighbour");
        var one = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, new AABB(pos).inflate(1)).getFirst();
        one.setNoAi(true);
        return one;
    }

    private static AABB area(GameTestHelper helper) {
        return new AABB(helper.absolutePos(new BlockPos(4, 2, 4))).inflate(24);
    }

    private static ServerPlayer join(GameTestHelper helper, int x, int z) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-dragon"));
        var identity = new CharacterIdentity("Reynard", id("human"), id("warrior"), CharacterAppearance.DEFAULT, Side.GOOD);
        player.setData(ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(1).createCharacter(identity).orElseThrow());
        Medievalrpg.progression().restore(player);
        player.setHealth(player.getMaxHealth());
        TestPlayers.moveTo(helper, player, x, 2, z);
        return player;
    }

    private static void end(ServerPlayer player, net.minecraft.world.entity.Entity... others) {
        for (var other : others) {
            if (other instanceof Dragon dragon && dragon.home() != null) Lairs.get((net.minecraft.server.level.ServerLevel) dragon.level()).all.remove(dragon.home().asLong());
            other.discard();
        }
        TestPlayers.leave(player);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    /** The one that only shows what it does hurts nobody, cannot be hurt, has no lair and goes away when it is told. */
    @GameTest(template = PLATFORM, batch = "dragon_show", timeoutTicks = 420)
    public static void itShowsWhatItDoes(GameTestHelper helper) {
        var player = join(helper, 1, 4);
        var level = helper.getLevel();
        var middle = helper.absolutePos(new BlockPos(4, 2, 4));
        DragonShow.begin(level, middle, DragonKind.STORM, 4);
        var dragon = level.getEntitiesOfClass(Dragon.class, new AABB(middle).inflate(40), one -> one.show != null).getFirst();
        dragon.teleportTo(middle.getX() + 0.5, middle.getY(), middle.getZ() + 0.5);
        helper.runAfterDelay(20, () -> {
            check(dragon.isAlive() && dragon.state() == Dragon.State.SLEEP, "its show does not begin asleep");
            check(!dragon.hurt(player.damageSources().playerAttack(player), 50) && !dragon.fights(player), "it can be hurt");
            check(!Lairs.get(level).all.containsKey(middle.asLong()), "it has a lair");
        });
        helper.runAfterDelay(310, () -> {
            check(dragon.move() == Dragon.Move.ROAR, "it does not roar: " + dragon.state() + " " + dragon.move());
            check(player.getHealth() == player.getMaxHealth(), "it hurt somebody");
            check(DragonShow.stop(level, middle) == 1 && dragon.isRemoved(), "it does not go away");
            end(player, dragon);
            helper.succeed();
        });
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
