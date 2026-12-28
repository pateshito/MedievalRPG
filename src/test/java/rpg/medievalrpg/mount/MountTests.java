package rpg.medievalrpg.mount;

import com.mojang.authlib.GameProfile;
import net.minecraft.commands.arguments.EntityAnchorArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.gametest.TestChunks;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.MountPackets;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.TestSettlement;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/** The mounts: whose they are, that none is lost nor doubled, what each does and how they are sold. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class MountTests {
    private static final String PLATFORM = "rpg_platform";

    private MountTests() {}

    @GameTest(template = PLATFORM)
    public static void everyRaceHasAMount(GameTestHelper helper) {
        for (var race : CharacterCatalog.loadBuiltIn().races().keySet()) check(MountKind.of(race) != null, race + " has no mount");
        for (var kind : MountKind.values()) {
            check(MountKind.of(kind.type()) == kind, kind + " is another");
            check(kind.eats(kind.food()), kind + " does not eat what it likes");
            // A dragon has a body for each stage, and the cub that of the first.
            for (var body : kind.dragon() ? List.of(kind.id() + "_1", kind.id() + "_2", kind.id() + "_3", kind.id() + "_4") : List.of(kind.id())) {
                for (var path : new String[]{"mounts/" + body + ".json", "textures/entity/mount/" + body + "_0.png", "textures/entity/mount/" + body + "_1.png", "textures/entity/mount/" + body + "_2.png",
                        "textures/entity/mount/" + body + "_saddle.png", "textures/entity/mount/" + body + "_armor.png", "textures/gui/mount/" + kind.id() + ".png"}) {
                    check(MountTests.class.getResource("/assets/medievalrpg/" + path) != null, "there is no " + path);
                }
            }
            if (kind.made() || kind.dragon()) continue;
            var tag = net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.BIOME, id("mounts/" + kind.id()));
            check(helper.getLevel().registryAccess().registryOrThrow(net.minecraft.core.registries.Registries.BIOME).getTag(tag).filter(all -> all.size() > 0).isPresent(), kind + " lives nowhere");
        }
        helper.succeed();
    }

    /** With the best food a cub takes five hours to be of the last stage, and ten with the worst; without any it stays as it is. */
    @GameTest(template = PLATFORM, batch = "dragon_growth")
    public static void dragonsGrowWithWhatTheyEat(GameTestHelper helper) {
        var player = join(helper, "human", 2, 4);
        int hour = 20 * 3600;
        for (var meal : java.util.Map.of(Items.GOLDEN_CARROT, 5 * hour, Items.COOKED_BEEF, 5 * hour * 4 / 3, Items.BEEF, 10 * hour).entrySet()) {
            Stable.forget(player);
            check(Mount.hatch(helper.getLevel(), player, MountKind.FIRE_DRAGON, helper.absoluteVec(new net.minecraft.world.phys.Vec3(5, 2, 4))), "nothing is born");
            var dragon = only(helper);
            var life = new ArrayList<Float>();
            int took = 0, stage = 0;
            life.add(dragon.getMaxHealth());
            while (dragon.stage() < 4 && took < 20 * hour) {
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(meal.getKey(), 9));
                dragon.setHealth(dragon.getMaxHealth());
                for (int k = 0; k < 5; k++) dragon.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
                player.stopRiding();
                check(took > 0 || player.getMainHandItem().getCount() == 6, "it eats " + (9 - player.getMainHandItem().getCount()) + " at once");
                dragon.digested -= DragonFood.MEAL;
                dragon.digest();
                took += DragonFood.MEAL;
                if (dragon.stage() > stage) {
                    check(dragon.stage() == ++stage, "it skips a stage");
                    life.add(dragon.getMaxHealth());
                }
            }
            check(Math.abs(took - meal.getValue()) <= DragonFood.MEAL, "with " + meal.getKey() + " it takes " + took / (double) hour + " hours");
            for (int k = 1; k < life.size(); k++) check(life.get(k) > life.get(k - 1), "it is no stronger: " + life);
            check(dragon.getMaxHealth() < 340 * 0.8F, "it is as strong as a wild one: " + dragon.getMaxHealth());
            dragon.discard();
        }
        Stable.forget(player);
        Mount.hatch(helper.getLevel(), player, MountKind.FIRE_DRAGON, helper.absoluteVec(new net.minecraft.world.phys.Vec3(5, 2, 4)));
        var hungry = only(helper);
        hungry.digested -= 100L * hour;
        hungry.digest();
        check(hungry.stage() == 0 && hungry.grown() == 0, "it grows on air");
        // It digests in the stable too.
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_CARROT, 9));
        hungry.setHealth(hungry.getMaxHealth());
        for (int k = 0; k < 3; k++) hungry.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        hungry.digested -= 2L * DragonFood.FULL;
        var stored = hungry.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        var back = MountKind.FIRE_DRAGON.type().create(helper.getLevel());
        back.load(stored);
        check(back.stage() == 0 && back.grown() == 100 * DragonFood.FULL / DragonFood.GROWTH[1], "away it has grown " + back.grown());
        // Those of before the stages.
        for (int age : new int[]{-48_000, 0}) {
            var tag = hungry.saveWithoutId(new net.minecraft.nbt.CompoundTag());
            for (var key : new String[]{"Growth", "Belly", "Owed", "Digested"}) tag.remove(key);
            tag.putInt("Age", age);
            var old = MountKind.FIRE_DRAGON.type().create(helper.getLevel());
            old.load(tag);
            check(age == 0 ? old.stage() == 1 && !old.isBaby() : old.isBaby() && Math.abs(old.grown() - 50) <= 1, "an old one of age " + age + " is of stage " + old.stage() + " and " + old.grown());
        }
        hungry.discard();
        Stable.forget(player);
        TestPlayers.leave(player);
        helper.succeed();
    }

    /** Whoever tames one has it for good: called from afar it has a new body, and the old one is gone if it turns up. */
    @GameTest(template = PLATFORM, batch = "mount_call")
    public static void calledFromAfar(GameTestHelper helper) {
        var player = join(helper, "human", 2, 4);
        var mount = tame(helper, player, MountKind.WAR_HORSE, 5, 4);
        mount.equipSaddle(new ItemStack(Items.SADDLE), null);
        mount.setBodyArmorItem(new ItemStack(Items.DIAMOND_HORSE_ARMOR));
        mount.setLevel(7);
        Stable.keep(mount);
        var old = mount.saveWithoutId(new net.minecraft.nbt.CompoundTag());
        Stable.act(player, MountPackets.SEND, mount.stabled);
        check(mount.isRemoved() && mounts(helper) == 0, "it did not go to the stable");
        Stable.call(player);
        var now = only(helper);
        check(now != mount && now.grade() == 7 && now.isSaddled() && now.getBodyArmorItem().is(Items.DIAMOND_HORSE_ARMOR) && now.owned(player), "it came back changed");
        // The one that was left in a chunk that loads later.
        var ghost = MountKind.WAR_HORSE.type().create(helper.getLevel());
        ghost.load(old);
        ghost.setUUID(UUID.randomUUID());
        ghost.setPos(now.position().add(0, 0, 2));
        check(!helper.getLevel().addFreshEntity(ghost) && mounts(helper) == 1, "there are two of it");
        // Near, the same one comes.
        Stable.call(player);
        check(only(helper) == now, "it changed its body for nothing");
        // Let go, it gives back what it wore.
        Stable.act(player, MountPackets.RELEASE, now.stabled);
        check(!now.isTamed() && !now.isSaddled() && player.getInventory().contains(new ItemStack(Items.SADDLE)) && player.getInventory().contains(new ItemStack(Items.DIAMOND_HORSE_ARMOR)), "it kept what it wore");
        now.discard();
        end(helper, player);
    }

    @GameTest(template = PLATFORM, batch = "mount_wounded")
    public static void fallenItHeals(GameTestHelper helper) {
        var player = join(helper, "elf", 2, 4);
        var mount = tame(helper, player, MountKind.STAG, 5, 4);
        mount.equipSaddle(new ItemStack(Items.SADDLE), null);
        player.startRiding(mount, true);
        mount.hurt(helper.getLevel().damageSources().lava(), 10_000);
        check(mount.isRemoved() && !player.isPassenger() && mounts(helper) == 0, "it did not go home");
        var left = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, area(helper)).stream().map(one -> one.getItem() + " " + one.tickCount + " ticks ago at " + helper.relativePos(one.blockPosition())).toList();
        check(left.isEmpty(), "it left " + left);
        Stable.call(player);
        check(mounts(helper) == 0, "it came wounded");
        var data = helper.getLevel().getServer().overworld().getLevelData();
        long before = data.getGameTime();
        ((net.minecraft.world.level.storage.ServerLevelData) data).setGameTime(before + Stable.HEALS + 1);
        try {
            Stable.call(player);
        } finally {
            ((net.minecraft.world.level.storage.ServerLevelData) data).setGameTime(before);
        }
        var well = only(helper);
        check(well.isSaddled() && well.getHealth() == well.getMaxHealth(), "it did not heal");
        well.discard();
        end(helper, player);
    }

    @GameTest(template = PLATFORM, batch = "mount_young")
    public static void youngTakeAfterTheirParents(GameTestHelper helper) {
        var player = join(helper, "dwarf", 2, 4);
        var one = tame(helper, player, MountKind.GOAT, 5, 3);
        var other = tame(helper, player, MountKind.GOAT, 5, 6);
        java.util.Arrays.fill(one.talents, 1.1);
        java.util.Arrays.fill(other.talents, 1.2);
        check(!one.canMate(other), "they are not in the mood");
        for (var each : new Mount[]{one, other}) {
            each.refresh();
            each.setHealth(each.getMaxHealth());
            player.setItemInHand(InteractionHand.MAIN_HAND, MountKind.GOAT.food());
            each.mobInteract(player, InteractionHand.MAIN_HAND);
            check(each.isInLove() && player.getMainHandItem().isEmpty(), "it did not eat");
        }
        check(one.canMate(other), "they do not like each other");
        one.spawnChildFromBreeding(helper.getLevel(), other);
        var young = helper.getLevel().getEntitiesOfClass(Mount.class, area(helper)).stream().filter(Mount::isBaby).findFirst().orElseThrow(() -> new GameTestAssertException("none was born"));
        for (double talent : young.talents) check(talent >= 1.07 && talent <= 1.29, "it takes after nobody: " + talent);
        check(young.owned(player) && young.stabled != null, "it is nobody's");
        java.util.Arrays.fill(one.talents, Mount.BEST);
        java.util.Arrays.fill(other.talents, Mount.BEST);
        for (int i = 0; i < 20; i++) for (double talent : ((Mount) one.getBreedOffspring(helper.getLevel(), other)).talents) check(talent <= Mount.BEST, "there is no end to it");
        young.discard();
        end(helper, player, one, other);
    }

    @GameTest(template = PLATFORM, batch = "mount_levels")
    public static void theyLearn(GameTestHelper helper) {
        var player = join(helper, "orc", 2, 4);
        var friend = join(helper, "orc", 2, 6);
        var mount = tame(helper, player, MountKind.DIRE_WOLF, 5, 4);
        mount.equipSaddle(new ItemStack(Items.SADDLE), null);
        double speed = mount.getAttributeValue(Attributes.MOVEMENT_SPEED), health = mount.getMaxHealth();
        player.startRiding(mount, true);
        check(!friend.startRiding(mount), "two on a young one");
        int rest = MountGifts.rest(player, mount);
        float power = MountGifts.power(player, mount);
        for (int i = 0; i < 2_000 && mount.grade() < Mount.TOP; i++) mount.grow(player, 10);
        check(mount.grade() == Mount.TOP && mount.getAttributeValue(Attributes.MOVEMENT_SPEED) > speed * 1.2 && mount.getMaxHealth() > health * 1.5, "it learnt nothing");
        check(MountGifts.rest(player, mount) < rest && MountGifts.power(player, mount) > power * 1.4, "its gift is the same");
        check(friend.startRiding(mount) && mount.getControllingPassenger() == player, "it carries nobody else");
        // Its own race gets more of it.
        var human = join(helper, "human", 7, 4);
        check(!mount.own(human) && MountGifts.power(human, mount) < MountGifts.power(player, mount), "all races are the same to it");
        TestPlayers.leave(human);
        TestPlayers.leave(friend);
        end(helper, player, mount);
    }

    /** Beside its owner, one that knows enough goes for whoever hurts them. */
    @GameTest(template = PLATFORM, batch = "mount_fights", timeoutTicks = 200)
    public static void itFightsOnFoot(GameTestHelper helper) {
        var player = join(helper, "orc", 2, 4);
        var mount = tame(helper, player, MountKind.DIRE_WOLF, 3, 6);
        mount.setLevel(Mount.FIGHTS);
        var husk = husk(helper, 6, 4);
        player.setLastHurtByMob(husk);
        helper.succeedWhen(() -> {
            check(husk.getHealth() < husk.getMaxHealth(), "it looks on");
            husk.discard();
            mount.discard();
            TestPlayers.leave(player);
        });
    }

    /** Every one does something with an enemy before it, rests afterwards and leaves nothing behind. */
    @GameTest(template = PLATFORM, batch = "mount_gifts", timeoutTicks = 1_200)
    public static void everyGiftWorks(GameTestHelper helper) {
        var player = join(helper, "human", 2, 4);
        gift(helper, player, 0);
    }

    private static void gift(GameTestHelper helper, ServerPlayer player, int number) {
        if (number == MountKind.values().length) {
            helper.runAfterDelay(120, () -> {
                check(helper.getLevel().getEntitiesOfClass(Display.class, area(helper)).isEmpty(), "something stays in the air");
                end(helper, player);
            });
            return;
        }
        var kind = MountKind.values()[number];
        var mount = tame(helper, player, kind, 2, 4);
        mount.equipSaddle(new ItemStack(Items.SADDLE), null);
        mount.setYRot(-90);
        mount.setOnGround(true);
        player.startRiding(mount, true);
        player.setYRot(-90);
        var husk = husk(helper, kind == MountKind.CROCODILE || kind == MountKind.MAMMOTH ? 5 : 4, 4);
        var chest = helper.absolutePos(new BlockPos(7, 2, 7));
        if (kind == MountKind.GIANT_RAT) helper.getLevel().setBlock(chest, Blocks.CHEST.defaultBlockState(), Block.UPDATE_CLIENTS);
        player.lookAt(EntityAnchorArgument.Anchor.EYES, husk.getBoundingBox().getCenter());
        mount.setYRot(-90);
        check(MountGifts.use(player), kind + " did nothing");
        check(!MountGifts.use(player), kind + " does not rest");
        if (kind == MountKind.GIANT_RAT) check(!helper.getLevel().getEntitiesOfClass(Display.class, area(helper)).isEmpty(), "it does not smell a chest");
        if (kind == MountKind.SPECTRAL_STEED) check(mount.ghost() && !player.hurt(husk.damageSources().mobAttack(husk), 5) && !mount.hurt(husk.damageSources().mobAttack(husk), 5), "ghosts can be hurt");
        helper.runAfterDelay(26, () -> {
            boolean hits = switch (kind) {
                case STAG, GOOSE, SPECTRAL_STEED, GIANT_RAT, RUNNER_BIRD -> false;
                default -> true;
            };
            check(!hits || husk.getHealth() < husk.getMaxHealth(), kind + " hurt nobody");
            check(kind != MountKind.RUNNER_BIRD || mount.rush() > 1.5F, "it runs as always");
            husk.discard();
            helper.getLevel().setBlock(chest, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            player.stopRiding();
            check(mount.rush() == 1 && !mount.ghost(), kind + " goes on without its rider");
            Stable.act(player, MountPackets.RELEASE, mount.stabled);
            mount.discard();
            TestPlayers.moveTo(helper, player, 2, 2, 4);
            gift(helper, player, number + 1);
        });
    }

    /** The car is put on the ground and driven at once by two, mended with scrap, and is no animal. */
    @GameTest(template = PLATFORM, batch = "mount_car")
    public static void theCarIsAMachine(GameTestHelper helper) {
        var player = join(helper, "gnome", 2, 4);
        var other = join(helper, "troll", 2, 2);
        var stack = new ItemStack(Mounts.STEAM_CAR.get());
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, stack);
        var ground = helper.absolutePos(new BlockPos(5, 1, 4));
        var hit = new net.minecraft.world.phys.BlockHitResult(net.minecraft.world.phys.Vec3.atCenterOf(ground).add(0, 0.5, 0), net.minecraft.core.Direction.UP, ground, false);
        check(stack.useOn(new net.minecraft.world.item.context.UseOnContext(player, net.minecraft.world.InteractionHand.MAIN_HAND, hit)).consumesAction() && stack.isEmpty(), "it was not put down");
        var car = only(helper);
        check(car.kind() == MountKind.STEAM_CAR && car.owned(player) && car.isSaddled() && car.grade() == 1, "it is not a car ready to go");
        check(player.startRiding(car) && car.getControllingPassenger() == player && other.startRiding(car) && car.getPassengers().size() == 2, "two do not fit");
        car.hurt(helper.getLevel().damageSources().generic(), 10);
        float before = car.getHealth();
        other.stopRiding();
        player.stopRiding();
        player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(rpg.medievalrpg.robot.Robots.SCRAP.get(), 8));
        car.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(car.getHealth() > before && player.getMainHandItem().getCount() == 7, "scrap does not mend it");
        car.setHealth(car.getMaxHealth());
        car.interact(player, net.minecraft.world.InteractionHand.MAIN_HAND);
        check(!car.isInLove() && !car.canMate(car), "it looks for a partner");
        player.stopRiding();
        var id = car.stabled;
        Stable.act(player, MountPackets.RELEASE, id);
        check(!player.getInventory().contains(new ItemStack(Items.SADDLE)), "a saddle out of nothing");
        car.discard();
        TestPlayers.leave(other);
        end(helper, player);
    }

    /** A village gets its stalls once, where there is room, and sells what stands in them. */
    @GameTest(template = PLATFORM, batch = "mount_stable", timeoutTicks = 200)
    public static void villagesSellThem(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        var was = new java.util.HashMap<BlockPos, net.minecraft.world.level.block.state.BlockState>();
        for (var pos : BlockPos.betweenClosed(center.offset(-20, -1, -20), center.offset(20, 8, 20))) {
            was.put(pos.immutable(), level.getBlockState(pos));
            level.setBlock(pos, (pos.getY() < center.getY() ? Blocks.GRASS_BLOCK : Blocks.AIR).defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        TestSettlement.add(level, center, "giant", 20);
        var village = Settlements.get(level).at(center).orElseThrow();
        // A stall may be put in a chunk that nothing else keeps awake.
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.create("medievalrpg_stalls", (net.minecraft.util.Unit a, net.minecraft.util.Unit b) -> 0, 200),
                new net.minecraft.world.level.ChunkPos(center), 4, net.minecraft.util.Unit.INSTANCE);
        TestChunks.awake(level, center.offset(-20, 0, -20), center.offset(20, 0, 20));
        var player = join(helper, "giant", 4, 4);
        helper.runAfterDelay(20, () -> {
            StableYards.keep(level, village);
            var stalls = new ArrayList<>(StableYards.stalls(level, village));
            check(stalls.size() == 2, "there are " + stalls.size() + " stalls");
            StableYards.keep(level, village);
            check(StableYards.stalls(level, village).size() == 2, "they are put up again and again");
            var sold = level.getEntitiesOfClass(Mount.class, new AABB(stalls.getFirst().at).inflate(1));
            check(sold.size() == 1 && sold.getFirst().kind() == MountKind.MAMMOTH && sold.getFirst().price() > 0 && level.noCollision(sold.getFirst()), "nothing is for sale, or it is in the wall: " + sold + " of " + stalls.stream().map(stall -> stall.at.subtract(center) + " " + level.isPositionEntityTicking(stall.at) + " " + level.areEntitiesLoaded(net.minecraft.world.level.ChunkPos.asLong(stall.at))).toList());
            var mammoth = sold.getFirst();
            check(!mammoth.hurt(level.damageSources().playerAttack(player), 50) && !mammoth.isTamed(), "what is for sale can be killed");
            check(!StableYards.offer(player, mammoth) && !StableYards.offer(player, mammoth) && mammoth.price() > 0, "it is free");
            player.getInventory().add(new ItemStack(rpg.medievalrpg.registry.ModItems.coin(rpg.medievalrpg.economy.Currency.GOLD)));
            long had = Wallet.funds(player);
            check(!StableYards.offer(player, mammoth) && Wallet.funds(player) == had && had >= 10_000, "nobody asked whether they were sure");
            check(StableYards.offer(player, mammoth) && mammoth.owned(player) && mammoth.price() == 0 && mammoth.isSaddled() && Wallet.funds(player) == had - MountKind.MAMMOTH.price, "it was not sold");
            // There will be another, but not at once.
            StableYards.keep(level, village);
            Stable.act(player, MountPackets.RELEASE, mammoth.stabled);
            mammoth.discard();
            StableYards.keep(level, village);
            check(level.getEntitiesOfClass(Mount.class, new AABB(stalls.getFirst().at).inflate(1)).isEmpty() && stalls.getFirst().restock > level.getGameTime(), "another at once");
            stalls.getFirst().restock = 0;
            StableYards.keep(level, village);
            check(level.getEntitiesOfClass(Mount.class, new AABB(stalls.getFirst().at).inflate(1)).size() == 1, "there is no other");
            level.getEntitiesOfClass(Mount.class, new AABB(center).inflate(24)).forEach(Mount::discard);
            TestSettlement.remove(level, center);
            // Whatever hangs from something else would fall on its own.
            was.forEach((pos, state) -> level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE));
            end(helper, player);
        });
    }

    private static Mount tame(GameTestHelper helper, ServerPlayer player, MountKind kind, int x, int z) {
        var mount = kind.type().spawn(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), MobSpawnType.COMMAND);
        mount.setAge(0);
        check(mount.tameWithName(player) && mount.owned(player) && mount.stabled != null, kind + " cannot be tamed");
        return mount;
    }

    private static int mounts(GameTestHelper helper) {
        // The wild ones that wander by are not anybody's.
        return helper.getLevel().getEntitiesOfClass(Mount.class, area(helper), mount -> mount.stabled != null).size();
    }

    private static Mount only(GameTestHelper helper) {
        var all = helper.getLevel().getEntitiesOfClass(Mount.class, area(helper), mount -> mount.stabled != null);
        check(all.size() == 1, "there are " + all.size() + " mounts");
        return all.getFirst();
    }

    private static AABB area(GameTestHelper helper) {
        return new AABB(helper.absolutePos(new BlockPos(4, 2, 4))).inflate(24);
    }

    private static ServerPlayer join(GameTestHelper helper, String race, int x, int z) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-mount-" + race.substring(0, 3)));
        var identity = new CharacterIdentity("Reynard", id(race), id("warrior"), CharacterAppearance.DEFAULT, Side.GOOD);
        player.setData(ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(1).createCharacter(identity).orElseThrow());
        Medievalrpg.progression().restore(player);
        player.setHealth(player.getMaxHealth());
        TestPlayers.moveTo(helper, player, x, 2, z);
        player.setYRot(-90);
        return player;
    }

    private static Husk husk(GameTestHelper helper, int x, int z) {
        var husk = EntityType.HUSK.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(x, 2, z)), MobSpawnType.COMMAND);
        husk.setBaby(false);
        husk.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0);
        husk.getAttribute(Attributes.MAX_HEALTH).setBaseValue(500);
        husk.setHealth(500);
        return husk;
    }

    private static void end(GameTestHelper helper, ServerPlayer player, Mount... others) {
        for (var other : others) other.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
