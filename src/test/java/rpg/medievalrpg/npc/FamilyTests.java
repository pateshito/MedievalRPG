package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.family.FamilyItems;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.family.Gift;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** What children take after, and the life of the family of a player: weddings, home, children, work, fights and wounds. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class FamilyTests {
    private static final String PLATFORM = "rpg_platform";

    private FamilyTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static ServerPlayer join(GameTestHelper helper, String name, String race, boolean female, int x, int z) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, x, 2, z);
        var identity = new CharacterIdentity(name, id(race), id("warrior"), CharacterAppearance.DEFAULT.withFemale(female));
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        return player;
    }

    /** A grown neighbour who is very fond of {@code friend}. */
    private static Villager neighbour(GameTestHelper helper, String race, boolean female, ServerPlayer friend, int x, int z) {
        var level = helper.getLevel();
        var villager = EntityType.VILLAGER.create(level);
        Medievalrpg.villagers().configure(villager, new NpcIdentity("Alba", id(race), "patient", female, 25, Optional.empty()));
        var pos = helper.absolutePos(new BlockPos(x, 2, z));
        villager.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addFreshEntity(villager);
        if (friend != null) NpcSocial.setFriendship(friend, villager, 90);
        return villager;
    }

    private static void bed(GameTestHelper helper, int x, int z) {
        var bed = Blocks.RED_BED.defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        helper.setBlock(new BlockPos(x, 2, z), bed.setValue(BedBlock.PART, BedPart.FOOT));
        helper.setBlock(new BlockPos(x, 2, z + 1), bed.setValue(BedBlock.PART, BedPart.HEAD));
    }

    private static void use(ServerPlayer player, Entity target, ItemStack stack) {
        player.setItemInHand(InteractionHand.MAIN_HAND, stack);
        CommonHooks.onInteractEntity(player, target, InteractionHand.MAIN_HAND);
    }

    /** Lets the family look after itself until those who are missing have been given up. */
    private static void turns(ServerPlayer player, long now) {
        for (int i = 0; i <= Families.PATIENCE; i++) Families.get(player.server).turn(player.server, now);
    }

    private static void part(ServerPlayer... players) {
        for (var player : players) {
            var data = Families.get(player.server);
            var house = data.house(player.getUUID());
            if (house != null) for (var member : house.members.values()) {
                var body = Kinfolk.find(player.server, member.id);
                if (body != null) body.discard();
                member.gone = true;
            }
        }
        for (var player : players) TestPlayers.leave(player);
    }

    // ---- genes

    @GameTest(template = PLATFORM)
    public static void childrenTakeAfterBoth(GameTestHelper helper) {
        var random = RandomSource.create(7);
        var mother = Genes.villager(new UUID(1, 2), id("human"), true, Breed.FOX);
        var father = Genes.villager(new UUID(3, 4), id("lizardman"), false, Breed.FOX);
        check(!mother.mixed() && mother.has(Gift.ofRace(id("human"))) && father.has(Gift.REGROWTH), "founders are not of one race");
        int mixed = 0, headless = 0;
        var gifts = new HashSet<Gift>();
        Genes hybrid = null;
        for (int i = 0; i < 400; i++) {
            var child = Genes.child(mother, father, i % 2 == 0, random);
            for (int part = 0; part < Genes.PARTS; part++) check(child.part(part).race().equals(id("human")) || child.part(part).race().equals(id("lizardman")), "a part of nobody");
            check(!child.gifts().isEmpty() && child.gifts().size() <= 3 && new HashSet<>(child.gifts()).size() == child.gifts().size(), "gifts " + child.gifts());
            gifts.addAll(child.gifts());
            if (child.mixed()) mixed++;
            if (child.part(Genes.HEAD).race().equals(id("lizardman")) && child.part(Genes.BODY).race().equals(id("human"))) headless++;
            if (child.mixed()) hybrid = child;
        }
        check(mixed > 300 && mixed < 390, "mixed " + mixed);
        check(headless > 60, "too few people with the head of a lizard: " + headless);
        check(gifts.contains(Gift.HEALER) && gifts.contains(Gift.REGROWTH) && gifts.size() > 5, "gifts are not handed down");
        var saved = Genes.CODEC.encodeStart(NbtOps.INSTANCE, hybrid).getOrThrow();
        check(Genes.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(hybrid), "genes are not the same after saving");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void grandparentsComeBack(GameTestHelper helper) {
        var random = RandomSource.create(11);
        var elf = Genes.villager(new UUID(5, 6), id("elf"), true, Breed.FOX);
        var orc = Genes.villager(new UUID(7, 8), id("orc"), false, Breed.FOX);
        // Somebody who shows nothing of the orc and yet carries it.
        Genes carrier = null;
        for (int i = 0; i < 2_000 && carrier == null; i++) {
            var child = Genes.child(elf, orc, true, random);
            if (!child.mixed() && child.part(Genes.HEAD).race().equals(id("elf"))) carrier = child;
        }
        check(carrier != null, "nobody was all elf");
        int back = 0;
        for (int i = 0; i < 400; i++) {
            var child = Genes.child(carrier, elf, false, random);
            for (int part = 0; part < Genes.PARTS; part++) if (child.part(part).race().equals(id("orc"))) {
                back++;
                break;
            }
        }
        check(back > 40 && back < 260, "the grandparent came back " + back + " times of 400");
        helper.succeed();
    }

    // ---- the family

    @GameTest(template = PLATFORM, batch = "family", timeoutTicks = 200)
    public static void aFamilyFromWeddingToGrandchildren(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, "rpg-parent", "human", false, 4, 4);
        var other = join(helper, "rpg-alone", "human", false, 6, 6);
        var alba = neighbour(helper, "lizardman", true, player, 3, 3);
        var stranger = neighbour(helper, "elf", true, null, 6, 3);
        NpcSocial.setFriendship(player, stranger, 10);
        check("friendship".equals(Families.propose(player, stranger)), "a stranger said yes");
        use(player, alba, new ItemStack(FamilyItems.ring()));
        check(player.getMainHandItem().isEmpty(), "the ring is still there");
        var data = Families.get(level.getServer());
        var house = data.house(player.getUUID());
        check(house != null && house.members.containsKey(alba.getUUID()) && Kinfolk.is(alba) && Kinfolk.goesAlong(player, alba), "no wedding");
        check("married".equals(Families.propose(player, stranger)) && "taken".equals(Families.propose(other, alba)), "married twice");
        check("no_home".equals(Families.haveChild(player)), "a child without a home");
        helper.setBlock(new BlockPos(1, 2, 1), FamilyItems.hearth());
        Families.settle(player, helper.absolutePos(new BlockPos(1, 2, 1)));
        check("beds".equals(Families.haveChild(player)), "a child without a bed: " + Families.haveChild(player));
        for (int x = 2; x < 8; x++) bed(helper, x, 0);
        check(Families.beds(level.getServer(), house) == 6, "beds " + Families.beds(level.getServer(), house));
        check("bread".equals(Families.haveChild(player)), "a child without bread");
        player.getInventory().add(new ItemStack(Items.BREAD, 10));
        check(Families.haveChild(player) == null && player.getInventory().countItem(Items.BREAD) == 4, "no child: " + data.childProblem(player, false));
        check("soon".equals(Families.haveChild(player)), "two at once");
        long now = level.getGameTime();
        turns(player, now + 100);
        check(house.members.size() == 1, "born at once");
        now += Families.DAY + 10;
        turns(player, now);
        check(house.members.size() == 2 && house.expected.isEmpty(), "nobody was born");
        var child = house.members.values().stream().filter(one -> !one.id.equals(alba.getUUID())).findFirst().orElseThrow();
        var body = Kinfolk.find(level.getServer(), child.id);
        check(body != null && body.isBaby() && child.identity.years() == 0 && child.surname.equals(house.surname) && player.getUUID().equals(child.parentA), "a strange baby");
        for (int part = 0; part < Genes.PARTS; part++) {
            var race = child.identity.heritage(child.id).part(part).race();
            check(race.equals(id("human")) || race.equals(id("lizardman")), "not of its parents: " + race);
        }
        check("child".equals(Families.follow(player, child)), "babies do not travel");
        // Half way, and grown up at twenty days.
        turns(player, now + 10L * Families.DAY);
        check(!child.adult() && child.identity.years() >= 8 && body.isBaby(), "years " + child.identity.years());
        turns(player, now + 20L * Families.DAY + 20);
        check(child.adult() && !body.isBaby() && MedievalVillagers.identity(body).orElseThrow().years() == child.identity.years(), "not grown up");
        use(player, body, new ItemStack(FamilyItems.ring()));
        check(child.partner != null && house.members.containsKey(child.partner), "the child found nobody");
        var spouse = house.members.get(child.partner);
        check(spouse.identity.female() != child.identity.female() && child.id.equals(spouse.partner), "a strange couple");
        check(data.state(player, true).people().stream().filter(one -> one.age() == 1).count() == 2, "the tree is wrong");
        // They have one by themselves, as there are beds.
        long later = (now / 600 + 25L * Families.DAY / 600) * 600;
        turns(player, later);
        check(house.expected.size() == 1, "no grandchild on the way");
        turns(player, later + Families.DAY + 600);
        check(house.members.values().stream().anyMatch(one -> one.parentA != null && house.members.containsKey(one.parentA) && house.members.containsKey(one.parentB)), "no grandchild");
        check(data.state(player, true).people().stream().anyMatch(one -> one.age() == 2), "the grandchild is not in the tree");
        // All of it is still there after a restart.
        var loaded = Families.load(data.save(new CompoundTag(), level.registryAccess()), level.registryAccess());
        var again = loaded.house(player.getUUID());
        check(again != null && again.members.size() == house.members.size() && again.hearth.equals(house.hearth) && again.heads.get(player.getUUID()).partner.equals(alba.getUUID())
                && again.members.get(child.id).identity.equals(child.identity) && again.members.get(child.id).partner.equals(spouse.id), "the family is not saved");
        stranger.discard();
        part(player, other);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "family", timeoutTicks = 200)
    public static void playersMarryAndAdopt(GameTestHelper helper) {
        var one = join(helper, "rpg-bride", "elf", true, 3, 4);
        var two = join(helper, "rpg-other-bride", "orc", true, 5, 4);
        check(Families.propose(one, two) == null, "cannot propose");
        check("no_ring".equals(Families.accept(two)), "married without a ring");
        one.getInventory().add(new ItemStack(FamilyItems.ring()));
        check(Families.propose(one, two) == null && Families.decline(two) == null && "no_invitation".equals(Families.accept(two)), "no means yes");
        check(Families.propose(one, two) == null && Families.accept(two) == null, "no wedding");
        check(one.getInventory().countItem(FamilyItems.ring()) == 0, "the ring is still there");
        var data = Families.get(one.server);
        var house = data.house(one.getUUID());
        check(house == data.house(two.getUUID()) && house.heads.size() == 2 && Families.related(one, two), "not one house");
        helper.setBlock(new BlockPos(1, 2, 1), FamilyItems.hearth());
        Families.settle(two, helper.absolutePos(new BlockPos(1, 2, 1)));
        for (int x = 2; x < 5; x++) bed(helper, x, 0);
        one.getInventory().add(new ItemStack(Items.BREAD, 6));
        check("adopt_instead".equals(Families.haveChild(one)), "a child of their own");
        check(Families.adopt(one) == null, "cannot adopt: " + data.childProblem(one, true));
        turns(one, helper.getLevel().getGameTime() + Families.DAY);
        check(house.members.size() == 1, "nobody came");
        var child = house.members.values().iterator().next();
        check(child.identity.years() >= 4 && child.parentA.equals(one.getUUID()) && child.parentB.equals(two.getUUID()), "a strange child");
        // The home goes with the hearth, and nobody is lost for it.
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.AIR);
        check(house.hearth == null && house.members.size() == 1, "a home without a hearth");
        part(one, two);
        helper.succeed();
    }

    @GameTest(template = PLATFORM, batch = "family", timeoutTicks = 500)
    public static void theGrownFightAndRecover(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, "rpg-captain", "human", false, 4, 4);
        var alba = neighbour(helper, "orc", true, player, 3, 3);
        check(Families.propose(player, alba) == null, "no wedding");
        var data = Families.get(level.getServer());
        var member = data.member(alba.getUUID());
        check(member.has(Gift.MIGHT), "orcs are strong");
        use(player, alba, new ItemStack(Items.IRON_SWORD));
        use(player, alba, new ItemStack(Items.IRON_CHESTPLATE));
        check(alba.getMainHandItem().is(Items.IRON_SWORD) && alba.getItemBySlot(EquipmentSlot.CHEST).is(Items.IRON_CHESTPLATE) && player.getMainHandItem().isEmpty(), "not armed");
        helper.setBlock(new BlockPos(1, 2, 1), FamilyItems.hearth());
        Families.settle(player, helper.absolutePos(new BlockPos(1, 2, 1)));
        // Neither hurts the other.
        float before = alba.getHealth();
        alba.hurt(level.damageSources().playerAttack(player), 5);
        check(alba.getHealth() == before, "the player hurt their partner");
        var zombie = helper.spawn(EntityType.HUSK, new BlockPos(6, 2, 6));
        var blows = new int[1];
        var last = new float[]{zombie.getHealth()};
        helper.onEachTick(() -> {
            if (zombie.getHealth() < last[0] && zombie.getLastHurtByMob() == alba) blows[0]++;
            last[0] = zombie.getHealth();
        });
        helper.succeedWhen(() -> {
            check(!zombie.isAlive(), "the monster is still there");
            check(blows[0] > 0, "somebody else beat it: health " + zombie.getHealth() + " removed " + zombie.getRemovalReason() + " by " + zombie.getLastDamageSource() + " at " + zombie.position() + ", alba at " + alba.position());
            if (member.returns == 0) {
                alba.invulnerableTime = 0;
                alba.hurt(level.damageSources().generic(), 1_000);
                check(alba.isRemoved() && member.returns > 0 && Kinfolk.find(level.getServer(), member.id) == null, "not wounded");
                check("wounded".equals(Families.follow(player, member)), "the wounded do not travel");
                turns(player, member.returns - 1);
                check(Kinfolk.find(level.getServer(), member.id) == null, "back too soon");
                turns(player, member.returns + 1);
                var back = Kinfolk.find(level.getServer(), member.id);
                check(back != null && back != alba && back.getHealth() == back.getMaxHealth() && back.getMainHandItem().is(Items.IRON_SWORD) && member.returns == 0, "not back, or not whole");
                // The body left behind does not come back.
                var ghost = EntityType.VILLAGER.create(level);
                var tag = Kinfolk.copy(back);
                back.discard();
                ghost.load(tag);
                member.token++;
                ghost.setUUID(member.id);
                level.addFreshEntity(ghost);
                check(Kinfolk.find(level.getServer(), member.id) == null, "two of the same");
                // Called from afar, they come.
                check(Families.follow(player, member) == null, "will not come");
                player.setOnGround(true);
                turns(player, level.getGameTime());
                check(Kinfolk.find(level.getServer(), member.id) instanceof Villager here && here.distanceTo(player) < 10, "did not come");
                check(Families.farewell(player, member) == null && player.getInventory().countItem(Items.IRON_SWORD) == 1 && data.house(player.getUUID()).heads.get(player.getUUID()).partner == null, "no goodbye");
                part(player);
            }
        });
    }

    @GameTest(template = PLATFORM, batch = "family", timeoutTicks = 900)
    public static void theyWorkAtHome(GameTestHelper helper) {
        var level = helper.getLevel();
        level.setDayTime(2_000);
        var player = join(helper, "rpg-host", "human", false, 4, 4);
        var alba = neighbour(helper, "human", true, player, 3, 3);
        check(Families.propose(player, alba) == null, "no wedding");
        var member = Families.get(level.getServer()).member(alba.getUUID());
        helper.setBlock(new BlockPos(1, 2, 1), FamilyItems.hearth());
        helper.setBlock(new BlockPos(3, 2, 1), Blocks.CHEST);
        helper.setBlock(new BlockPos(6, 2, 6), Blocks.OAK_LOG);
        Families.settle(player, helper.absolutePos(new BlockPos(1, 2, 1)));
        member.trade = Kinfolk.Trade.WOOD.ordinal();
        check(Families.stay(player, member) == null, "does not go home");
        helper.succeedWhen(() -> {
            var chest = (ChestBlockEntity) helper.getBlockEntity(new BlockPos(3, 2, 1));
            check(chest.countItem(Items.OAK_LOG) >= 6, "no wood in the chest yet; done " + member.labour.done + " load " + member.labour.load);
            check(member.nextWork > level.getGameTime(), "never rests");
            part(player);
        });
    }

    @GameTest(template = PLATFORM, batch = "family", timeoutTicks = 100)
    public static void neighboursLeaveTheirVillage(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, "rpg-suitor", "human", true, 4, 4);
        var smith = neighbour(helper, "dwarf", false, null, 3, 3);
        var population = NpcPopulation.get(level);
        var resident = new NpcPopulation.Resident(smith.getUUID(), MedievalVillagers.identity(smith).orElseThrow(), "Ferro", true, Long.MAX_VALUE);
        resident.village = resident.work = helper.absolutePos(new BlockPos(30, 2, 30));
        resident.role = "smithy";
        population.add(resident);
        smith.getPersistentData().putLong(NpcLife.VILLAGE, resident.village.asLong());
        smith.getPersistentData().putString(NpcLife.ROLE, "smithy");
        NpcSocial.setFriendship(player, smith, 90);
        check(Families.propose(player, smith) == null, "the smith said no");
        check(resident.alive && resident.away && !population.living.contains(resident) && !MedievalVillagers.isSettlementResident(smith), "still of the village");
        check(!NpcPopulation.load(population.save(new CompoundTag(), level.registryAccess()), level.registryAccess()).living.stream().map(one -> one.id).toList().contains(smith.getUUID()), "back in the village after a restart");
        check(!NpcTrade.available(player, smith), "still at the counter");
        check(Families.get(level.getServer()).member(smith.getUUID()).surname.equals("Ferro"), "lost their name");
        population.residents.remove(resident.id);
        part(player);
        helper.succeed();
    }

    /** The partner of {@code player}, born with {@code gifts} and nothing else. */
    private static Villager gifted(GameTestHelper helper, ServerPlayer player, int x, int z, Gift... gifts) {
        var villager = neighbour(helper, "human", true, player, x, z);
        var genes = Genes.villager(villager.getUUID(), id("human"), true, Breed.FOX);
        var identity = MedievalVillagers.identity(villager).orElseThrow().with(new Genes(genes.strains(), genes.shown(), genes.hidden(), List.of(gifts), List.of()));
        Medievalrpg.villagers().configure(villager, identity);
        check(Families.propose(player, villager) == null, "no wedding");
        return villager;
    }

    @GameTest(template = PLATFORM, batch = "family", timeoutTicks = 300)
    public static void giftsForTheFamilyShow(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, "rpg-gifted", "human", false, 4, 4);
        var kin = gifted(helper, player, 3, 3, Gift.HEALER, Gift.TINKER, Gift.KEEN_SENSES, Gift.SWIFTNESS, Gift.STONE_SKIN, Gift.UNDYING);
        kin.hurt(level.damageSources().generic(), 10);
        check(Math.abs(kin.getMaxHealth() - kin.getHealth() - 5) < 0.1, "stone skin: lost " + (kin.getMaxHealth() - kin.getHealth()));
        kin.invulnerableTime = 0;
        kin.hurt(level.damageSources().generic(), 10_000);
        check(kin.isAlive() && !kin.isRemoved() && kin.getHealth() > kin.getMaxHealth() / 2, "did not get up again");
        var sword = new ItemStack(Items.IRON_SWORD);
        sword.setDamageValue(200);
        player.setItemInHand(InteractionHand.MAIN_HAND, sword);
        player.setHealth(6);
        var husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(7, 2, 7));
        husk.setInvulnerable(true);
        var seen = new HashSet<String>();
        helper.onEachTick(() -> {
            if (player.getHealth() >= 9) seen.add("healer");
            if (player.getMainHandItem().getDamageValue() < 200) seen.add("tinker");
            if (husk.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING)) seen.add("senses");
            if (player.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SPEED)) seen.add("swiftness");
        });
        helper.succeedWhen(() -> {
            check(seen.size() == 4, "only " + seen);
            husk.discard();
            part(player);
        });
    }

    private static void fights(GameTestHelper helper, Gift gift, java.util.function.BiPredicate<Villager, net.minecraft.world.entity.monster.Husk> shows) {
        var player = join(helper, "rpg-" + gift.getSerializedName().replace('_', '-'), "human", false, 1, 1);
        var kin = gifted(helper, player, 2, 2, gift);
        var husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(7, 2, 7));
        husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
        husk.setHealth(400);
        var seen = new boolean[1];
        helper.onEachTick(() -> seen[0] |= shows.test(kin, husk));
        helper.succeedWhen(() -> {
            check(seen[0], gift + " does not show: " + husk.getHealth() + " at " + kin.distanceTo(husk));
            husk.discard();
            part(player);
        });
    }

    @GameTest(template = PLATFORM, batch = "family_ember", timeoutTicks = 200)
    public static void emberBurns(GameTestHelper helper) {
        fights(helper, Gift.EMBER, (kin, husk) -> husk.isOnFire() && husk.getHealth() < 400 && kin.distanceTo(husk) > 3);
    }

    @GameTest(template = PLATFORM, batch = "family_marksman", timeoutTicks = 200)
    public static void marksmenShootWithoutABow(GameTestHelper helper) {
        fights(helper, Gift.MARKSMAN, (kin, husk) -> husk.getHealth() <= 393 && kin.distanceTo(husk) > 3);
    }

    @GameTest(template = PLATFORM, batch = "family_shadow", timeoutTicks = 200)
    public static void shadowsStrikeFromBehind(GameTestHelper helper) {
        var far = new double[]{99};
        fights(helper, Gift.SHADOW, (kin, husk) -> {
            // From one tick to the next, next to it.
            boolean leapt = far[0] < 99 && far[0] - kin.distanceTo(husk) > 1.5;
            if (leapt) far[0] = -1;
            else if (far[0] >= 0) far[0] = kin.distanceTo(husk);
            return far[0] < 0 && husk.getHealth() <= 391;
        });
    }

    @GameTest(template = PLATFORM, batch = "family_might", timeoutTicks = 200)
    public static void theMightyHitHarder(GameTestHelper helper) {
        fights(helper, Gift.MIGHT, (kin, husk) -> husk.getHealth() <= 394.5);
    }

    @GameTest(template = PLATFORM, batch = "family_fortune", timeoutTicks = 200)
    public static void theLuckyBringTwiceAsMuch(GameTestHelper helper) {
        var level = helper.getLevel();
        var player = join(helper, "rpg-lucky", "human", false, 1, 1);
        gifted(helper, player, 2, 2, Gift.FORTUNE);
        var husk = helper.spawnWithNoFreeWill(EntityType.HUSK, new BlockPos(4, 2, 4));
        husk.hurt(level.damageSources().playerAttack(player), 1);
        var at = husk.position();
        var drops = new ArrayList<net.minecraft.world.entity.item.ItemEntity>();
        drops.add(new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.ROTTEN_FLESH, 2)));
        drops.add(new net.minecraft.world.entity.item.ItemEntity(level, at.x, at.y, at.z, new ItemStack(Items.DIAMOND_SWORD)));
        Kinfolk.onDrops(new net.neoforged.neoforge.event.entity.living.LivingDropsEvent(husk, level.damageSources().playerAttack(player), drops, true));
        check(drops.size() == 3 && drops.stream().filter(one -> one.getItem().is(Items.ROTTEN_FLESH)).count() == 2, "drops " + drops);
        husk.discard();
        part(player);
        helper.succeed();
    }

    /** Every gift, trade and problem has its words. */
    @GameTest(template = PLATFORM)
    public static void giftsAreForEverybody(GameTestHelper helper) {
        var given = new ArrayList<Gift>();
        for (var race : List.of("human", "elf", "dark_elf", "dwarf", "orc", "giant", "beastfolk", "goblin", "gnome", "undead", "ratman", "lizardman", "troll", "demon")) given.add(Gift.ofRace(id(race)));
        check(new HashSet<>(given).size() >= 11, "races are too much alike: " + given);
        for (var trade : Kinfolk.Trade.values()) check(!trade.goods(RandomSource.create(1)).isEmpty() && BuiltInRegistries.ITEM.containsKey(BuiltInRegistries.ITEM.getKey(trade.tool)), "nothing to do");
        helper.succeed();
    }
}
