package rpg.medievalrpg.stronghold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.stronghold.Faction.Role;

import java.util.ArrayList;
import java.util.List;

/** The strongholds of the evil peoples: what is drawn, who lives there, what they leave and what they stand for. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class StrongholdTests {
    private static final String PLATFORM = "rpg_platform";
    private static final String[] PLANS = java.util.stream.Stream.concat(java.util.Arrays.stream(Faction.values()).map(Faction::getSerializedName)
            .flatMap(people -> java.util.stream.Stream.of(people, people + BastionPlan.SUFFIX)), java.util.stream.Stream.concat(java.util.stream.Stream.of("fortress"), java.util.Arrays.stream(GuildHalls.Guild.values()).map(GuildHalls.Guild::plan))).toArray(String[]::new);

    private StrongholdTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static Renegade add(GameTestHelper helper, Faction faction, Role role, BlockPos at) {
        var one = helper.spawn(Strongholds.type(faction), at);
        one.takeUp(role);
        return one;
    }

    private static List<ItemStack> loot(GameTestHelper helper, ResourceKey<LootTable> key, boolean chest) {
        var level = helper.getLevel();
        var table = level.getServer().reloadableRegistries().getLootTable(key);
        check(table != LootTable.EMPTY, "there is no loot table " + key.location());
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, helper.absolutePos(BlockPos.ZERO).getCenter());
        if (chest) return table.getRandomItems(params.create(LootContextParamSets.CHEST));
        var victim = Strongholds.type(Faction.ORC).create(level);
        return table.getRandomItems(params.withParameter(LootContextParams.THIS_ENTITY, victim)
                .withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic()).create(LootContextParamSets.ENTITY));
    }

    // ---- the buildings

    /** Everybody stands on something, has room and can be reached on foot; every chest opens, can be reached and has loot. */
    @GameTest(template = PLATFORM)
    public static void everyStrongholdCanBeWalked(GameTestHelper helper) {
        for (var plan : PLANS) for (long seed : new long[] {5, 77, -1234567}) {
            var b = StrongholdPlans.draw(new StrongholdPlans.Key(plan, seed));
            var problems = StrongholdChecks.problems(b);
            check(problems.isEmpty(), plan + " with seed " + seed + ": " + problems);
            long captains = b.posts.stream().filter(post -> post.role() == Role.CAPTAIN).count(), lords = b.posts.stream().filter(post -> post.role() == Role.WARLORD).count();
            if (plan.startsWith(GuildHalls.PLAN)) check(b.posts.isEmpty() && b.traps.size() >= 12 && b.filled.size() == 4, plan + " has " + b.posts.size() + " posts, " + b.traps.size() + " traps and " + b.filled.size() + " cages and vaults");
            else check(plan.equals("fortress") || plan.endsWith(BastionPlan.SUFFIX) ? lords == 1 && captains == 0 : lords == 0 && captains == 1, plan + " has " + captains + " captains and " + lords + " lords");
            for (var chest : b.chests) check(!loot(helper, chest.loot(), true).isEmpty(), chest.loot().location() + " is empty");
            for (var trap : b.traps) check(!loot(helper, trap.loot(), true).isEmpty(), trap.loot().location() + " is empty");
            check(b.reach() <= 135, plan + " is wider than a structure may be");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theSameSeedDrawsTheSameStronghold(GameTestHelper helper) {
        for (var plan : PLANS) {
            var one = StrongholdPlans.draw(new StrongholdPlans.Key(plan, 42));
            var two = StrongholdPlans.draw(new StrongholdPlans.Key(plan, 42));
            check(one.posts.equals(two.posts) && one.chests.equals(two.chests), plan + " changes its people");
            for (int x = -one.pad; x <= one.pad; x += 3) for (int z = -one.pad; z <= one.pad; z += 3) for (int y = one.bottom; y <= one.top; y += 2) {
                check(one.turned(x, y, z) == two.turned(x, y, z), plan + " changes at " + x + " " + y + " " + z);
            }
        }
        helper.succeed();
    }

    /** The capital has the trades of any town and enough homes, each with its beds, what its trade needs and a door one can go through. */
    @GameTest(template = PLATFORM)
    public static void theCapitalHasPeople(GameTestHelper helper) {
        for (long seed : new long[] {5, 77, -1234567, 991, 20_000_003L, -7}) {
            var b = StrongholdPlans.draw(new StrongholdPlans.Key("fortress", seed));
            for (var role : DarkCity.SHOPS) check(b.houses.stream().anyMatch(house -> house.role().equals(role)), "no " + role + " with seed " + seed);
            long homes = b.houses.stream().filter(house -> house.role().equals("home")).count();
            check(homes >= 6, "only " + homes + " homes with seed " + seed);
            for (var house : b.houses) {
                check(house.beds().size() == (house.role().equals("home") ? 2 : 1), house + " has other beds");
                for (var bed : house.beds()) {
                    var state = b.turned(bed.getX(), bed.getY(), bed.getZ());
                    check(state != null && state.getBlock() instanceof net.minecraft.world.level.block.BedBlock, house + " has no bed but " + state);
                }
                for (int far = -2; far <= 1; far++) for (int up = 0; up < 2; up++) {
                    var at = house.door().relative(house.front(), far).above(up);
                    var state = b.turned(at.getX(), at.getY(), at.getZ());
                    check(state == null || state.isAir(), house + " cannot be entered: " + state);
                }
                var station = b.turned(house.station().getX(), house.station().getY(), house.station().getZ());
                check(station != null && !station.isAir(), house + " has nothing to work with");
            }
        }
        helper.succeed();
    }

    // ---- the world

    /** Neither vanilla nor Towns and Towers' pillager towers, nor the mansions, are built any more. */
    @GameTest(template = PLATFORM)
    public static void strongholdsReplaceTowersAndMansions(GameTestHelper helper) {
        var access = helper.getLevel().registryAccess();
        for (var structure : access.registryOrThrow(Registries.STRUCTURE).holders().toList()) {
            var path = structure.key().location().getPath();
            boolean old = path.contains("pillager_outpost") || path.equals("mansion");
            check(StrongholdStructure.replaced(structure) == old, structure.key().location() + (old ? " is still built" : " is no longer built"));
            check(structure.is(StrongholdStructure.TAG) == structure.value() instanceof StrongholdStructure, structure.key().location() + " and the tag of the strongholds do not agree");
            check(structure.is(StructureTags.ON_WOODLAND_EXPLORER_MAPS) == path.endsWith("_bastion"), "the woodland map and " + structure.key().location());
        }
        for (var set : access.registryOrThrow(Registries.STRUCTURE_SET).holders().toList()) {
            var structures = set.value().structures();
            long old = structures.stream().filter(entry -> StrongholdStructure.replaced(entry.structure())).count();
            check(StrongholdStructure.replaced(set.value()) == (old > 0 && old == structures.size()), set.key().location() + " is wrongly judged");
            var path = set.key().location().toString();
            if (path.equals("minecraft:pillager_outposts") || path.equals("minecraft:woodland_mansions")) check(old == structures.size(), path + " still builds something");
        }
        helper.succeed();
    }

    /** No quest or contract may ask only for illagers, which have no home left, and every tag asked for has somebody in it. */
    @GameTest(template = PLATFORM)
    public static void huntsAskForWhoCanBeFound(GameTestHelper helper) {
        var targets = new java.util.HashMap<String, String>();
        for (var skill : rpg.medievalrpg.player.skill.SkillService.catalog().list()) {
            var objective = skill.quest().objective();
            if (objective.type().equals("kill")) targets.put(skill.id().toString(), objective.target().orElseThrow());
        }
        var king = rpg.medievalrpg.king.KingCatalog.get();
        for (var quest : king.quests()) for (var objective : quest.objectives()) {
            if (objective.type().equals("kill")) targets.put(quest.id() + " " + objective.targetId(), objective.target().orElseThrow());
        }
        for (var contract : rpg.medievalrpg.npc.GuildCatalog.DEFAULT.contracts()) {
            if (contract.type().equals("hunt")) targets.put(contract.id(), contract.target());
        }
        var homeless = List.of(EntityType.PILLAGER, EntityType.VINDICATOR, EntityType.EVOKER, EntityType.RAVAGER, EntityType.ILLUSIONER);
        var types = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE;
        for (var asked : targets.entrySet()) {
            var target = asked.getValue();
            if (target.equals("monster") || Foes.role(target)) continue;
            if (target.startsWith("#")) {
                var tag = net.minecraft.tags.TagKey.create(Registries.ENTITY_TYPE, ResourceLocation.parse(target.substring(1)));
                check(types.getTag(tag).stream().flatMap(set -> set.stream()).anyMatch(holder -> !homeless.contains(holder.value())), asked + " cannot be found");
            } else {
                check(types.containsKey(ResourceLocation.parse(target)) && !homeless.contains(types.get(ResourceLocation.parse(target))), asked + " cannot be found");
            }
        }
        check(targets.size() > 60, "only " + targets.size() + " hunts were looked at");
        helper.succeed();
    }

    /** Captains and shamans are told from the rest of their people. */
    @GameTest(template = PLATFORM)
    public static void huntsTellRolesApart(GameTestHelper helper) {
        var captain = add(helper, Faction.GOBLIN, Role.CAPTAIN, new BlockPos(1, 2, 1));
        var shaman = add(helper, Faction.ORC, Role.SHAMAN, new BlockPos(3, 2, 1));
        check(Foes.counts(Foes.CAPTAIN, captain) && !Foes.counts(Foes.CAPTAIN, shaman), "a captain was not told from a shaman");
        check(Foes.counts(Foes.SHAMAN, shaman) && !Foes.counts(Foes.SHAMAN, captain), "a shaman was not told from a captain");
        check(Foes.counts(Foes.SHAMAN, EntityType.EVOKER.create(helper.getLevel())), "an evoker does not count as a shaman");
        check(Foes.way(0, -10) == 0 && Foes.way(10, -10) == 1 && Foes.way(10, 0) == 2 && Foes.way(0, 10) == 4 && Foes.way(-10, 0) == 6 && Foes.way(-10, -10) == 7, "the compass is wrong");
        helper.succeed();
    }

    // ---- the people

    @GameTest(template = PLATFORM)
    public static void rolesTellTheirStrength(GameTestHelper helper) {
        int k = 0;
        for (var faction : Faction.values()) {
            var soldier = add(helper, faction, Role.SOLDIER, new BlockPos(1 + k % 3, 2, 1));
            var captain = add(helper, faction, Role.CAPTAIN, new BlockPos(1 + k++ % 3, 2, 3));
            check(captain.getMaxHealth() > soldier.getMaxHealth() * 3 && captain.getHealth() == captain.getMaxHealth(), faction + " captain has " + captain.getHealth());
            check(!captain.getMainHandItem().isEmpty() && !soldier.getMainHandItem().isEmpty(), faction + " goes unarmed");
            check(!captain.getLootTable().equals(soldier.getLootTable()), faction + " captain leaves what a soldier does");
        }
        helper.succeed();
    }

    /** After the world is saved and opened again they are who they were, where they were. */
    @GameTest(template = PLATFORM)
    public static void rolesSurviveSaving(GameTestHelper helper) {
        var captain = add(helper, Faction.TROLL, Role.CAPTAIN, new BlockPos(2, 2, 2));
        var post = helper.absolutePos(new BlockPos(2, 2, 2));
        captain.station(post, 9);
        captain.setHealth(50);
        var tag = new CompoundTag();
        captain.saveWithoutId(tag);
        var again = Strongholds.type(Faction.TROLL).create(helper.getLevel());
        again.load(tag);
        check(again.role() == Role.CAPTAIN && again.getHealth() == 50 && again.getMaxHealth() == captain.getMaxHealth(), "came back as " + again.role() + " with " + again.getHealth());
        check(again.getMainHandItem().is(Items.MACE) && again.isPersistenceRequired(), "came back without its weapon or its place");
        check(again.hasRestriction() && again.getRestrictCenter().equals(post) && again.getRestrictRadius() == 9, "came back without its post");
        var lord = Strongholds.lord(LordKind.WARLORD).create(helper.getLevel());
        lord.setHealth(120);
        tag = new CompoundTag();
        lord.saveWithoutId(tag);
        var lordAgain = Strongholds.lord(LordKind.WARLORD).create(helper.getLevel());
        lordAgain.load(tag);
        check(lordAgain.role() == Role.WARLORD && lordAgain.getHealth() == 120 && lordAgain.getMaxHealth() == LordKind.WARLORD.health, "the lord came back with " + lordAgain.getHealth() + " of " + lordAgain.getMaxHealth());
        helper.succeed();
    }

    /** Those who come later are never captains, so killing one is for good. */
    @GameTest(template = PLATFORM)
    public static void reinforcementsAreNeverCaptains(GameTestHelper helper) {
        var level = helper.getLevel();
        for (var faction : Faction.values()) for (int k = 0; k < 60; k++) {
            var one = Strongholds.type(faction).create(level);
            one.moveTo(helper.absolutePos(new BlockPos(2, 2, 2)).getCenter());
            one.finalizeSpawn(level, level.getCurrentDifficultyAt(one.blockPosition()), MobSpawnType.NATURAL, null);
            check(one.role() == Role.SOLDIER || one.role() == Role.ARCHER || one.role() == Role.SHAMAN, faction + " got a " + one.role());
            check(faction != Faction.TROLL || one.role() != Role.ARCHER, "a troll with a bow");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theyDoNotHurtEachOther(GameTestHelper helper) {
        var orc = add(helper, Faction.ORC, Role.SOLDIER, new BlockPos(1, 2, 1));
        var elf = add(helper, Faction.DARK_ELF, Role.SHAMAN, new BlockPos(3, 2, 3));
        check(!orc.hurt(helper.getLevel().damageSources().mobAttack(elf), 5) && orc.getHealth() == orc.getMaxHealth(), "an elf wounded an orc");
        check(orc.hurt(helper.getLevel().damageSources().generic(), 5), "nothing wounds an orc");
        helper.succeed();
    }

    /** They go for a villager, but do not leave the villager's guards of iron alone either. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void theyAttackGolems(GameTestHelper helper) {
        var troll = add(helper, Faction.TROLL, Role.SOLDIER, new BlockPos(1, 2, 1));
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(3, 2, 3));
        helper.succeedWhen(() -> check(golem.getHealth() < golem.getMaxHealth() || troll.getTarget() == golem, "the troll does nothing"));
    }

    /** At each third of their strength every lord stops, is out of reach for a moment and comes back worse. */
    @GameTest(template = PLATFORM, timeoutTicks = 300)
    public static void lordsChangeTwice(GameTestHelper helper) {
        var lord = helper.spawn(Strongholds.lord(LordKind.WARLORD), new BlockPos(2, 2, 2));
        lord.station(lord.blockPosition(), 20);
        var golem = golem(helper);
        lord.setTarget(golem);
        lord.setHealth(140);
        double damage = lord.getAttributeValue(Attributes.ATTACK_DAMAGE);
        helper.runAfterDelay(20, () -> check(!lord.hurt(helper.getLevel().damageSources().generic(), 50), "he is hurt while he roars"));
        helper.runAfterDelay(130, () -> {
            check(lord.phase() == 3 && lord.getAttributeValue(Attributes.ATTACK_DAMAGE) > damage, "the lord is not enraged but in phase " + lord.phase());
            check(Math.abs(lord.getHealth() - 140) < 90, "changing healed him to " + lord.getHealth());
            var tag = new CompoundTag();
            lord.saveWithoutId(tag);
            check(tag.getInt("Phase") == 3, "his phase is not kept");
            helper.succeed();
        });
    }

    private static net.minecraft.world.entity.animal.IronGolem golem(GameTestHelper helper) {
        var golem = helper.spawn(EntityType.IRON_GOLEM, new BlockPos(3, 2, 3));
        golem.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        golem.setHealth(1000);
        return golem;
    }

    /** Every move of every lord runs from its beginning to its end, and most of them hurt who does not leave. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void everyMoveOfTheLordsWorks(GameTestHelper helper) {
        var level = helper.getLevel();
        int harmful = 0, all = 0;
        for (var kind : LordKind.values()) for (var id : Strongholds.lord(kind).create(level).fight().moves()) {
            var lord = helper.spawn(Strongholds.lord(kind), new BlockPos(2, 2, 2));
            lord.station(lord.blockPosition(), 20);
            var golem = golem(helper);
            golem.setNoAi(true);
            check(lord.fight().begin(id, golem), kind + " cannot " + id);
            int ticks = 0;
            while (lord.fight().busy() && ticks < 200) {
                lord.tickCount++;
                golem.invulnerableTime = 0;
                lord.fight().tick(level, golem, 3);
                ticks++;
            }
            check(ticks > 3 && ticks < 200, kind + " " + id + " lasts " + ticks + " ticks");
            check(!lord.isInvisible() && !lord.isNoGravity() && !lord.charging(), kind + " is left strange by " + id);
            all++;
            if (golem.getHealth() < golem.getMaxHealth()) harmful++;
            golem.discard();
            lord.discard();
            for (var one : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, new net.minecraft.world.phys.AABB(lord.blockPosition()).inflate(12),
                    one -> one instanceof Renegade || one instanceof net.minecraft.world.entity.projectile.Projectile)) one.discard();
        }
        check(all >= 40 && harmful > all / 2, "only " + harmful + " of " + all + " moves hurt");
        helper.succeed();
    }

    /** Each lord has their weapon, their armour and somebody to rule over, and what they call does not stay. */
    @GameTest(template = PLATFORM)
    public static void lordsAreAllTheirOwn(GameTestHelper helper) {
        var weapons = new java.util.HashSet<BossWeapon>();
        for (var kind : LordKind.values()) {
            check(kind == LordKind.DARK_KING || kind.alone() || (kind.founder() ? LordKind.of(kind.guild) : LordKind.of(kind.faction())) == kind, kind + " does not rule their people");
            check(weapons.add(kind.weapon) && kind.weapon.lord() && kind.weapon.lootTable().equals("entities/" + kind.id()), kind + " has the weapon of another");
            check(LordArmor.of(kind).size() == 4, kind + " has no armour");
            var drop = loot(helper, ResourceKey.create(Registries.LOOT_TABLE, kind.loot()), false);
            // A founder is called again and again: the weapon only comes now and then.
            for (int k = 0; k < 60 && kind.founder() && drop.stream().noneMatch(item -> BossWeapon.of(item) == kind.weapon); k++) drop = loot(helper, ResourceKey.create(Registries.LOOT_TABLE, kind.loot()), false);
            check(drop.stream().anyMatch(item -> BossWeapon.of(item) == kind.weapon), kind + " keeps the weapon: " + drop);
            check(drop.stream().filter(item -> LordArmor.of(kind).contains(item.getItem())).count() == (kind == LordKind.DARK_KING || kind == LordKind.CORRECTOR ? 4 : kind.founder() ? 1 : 2), kind + " leaves the wrong pieces: " + drop);
        }
        for (var faction : Faction.values()) check(!BossWeapon.captain(faction).lord(), faction + " captains have the weapon of a lord");
        var guest = add(helper, Faction.UNDEAD, Role.SOLDIER, new BlockPos(1, 2, 1));
        guest.pass(5);
        helper.runAfterDelay(20, () -> {
            check(guest.isRemoved(), "who was called stays");
            helper.succeed();
        });
    }

    /** The four pieces of a lord give their gift, and three do not. */
    @GameTest(template = PLATFORM)
    public static void fullSetsAreRecognised(GameTestHelper helper) {
        var stand = helper.spawn(EntityType.ZOMBIE, new BlockPos(2, 2, 2));
        for (var kind : LordKind.values()) {
            for (var item : LordArmor.of(kind)) {
                check(LordArmor.worn(stand) != kind, kind + " with too few pieces");
                stand.setItemSlot(((net.minecraft.world.item.ArmorItem) item).getEquipmentSlot(), new ItemStack(item));
            }
            check(LordArmor.worn(stand) == kind, kind + " set is not seen");
        }
        helper.succeed();
    }

    // ---- the loot

    @GameTest(template = PLATFORM)
    public static void leadersLeaveTreasure(GameTestHelper helper) {
        var keys = new ArrayList<String>(List.of("entities/rebel_orc", "entities/goblin_raider", "entities/fallen_dark_elf", "entities/war_troll", "entities/risen_soldier", "entities/ratman_raider",
                "entities/lizardman_hunter", "entities/demon_legionary"));
        for (var faction : Faction.values()) keys.add("entities/captain/" + faction.getSerializedName());
        for (var path : keys) {
            var found = loot(helper, ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path)), false);
            if (path.contains("captain")) check(found.stream().anyMatch(item -> item.is(Items.DIAMOND)), path + " has no diamonds: " + found);
        }
        helper.succeed();
    }
}
