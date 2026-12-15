package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Optional;
import java.util.UUID;

/** Residents keep the role they were born to, apprentices succeed their parents, and neighbours stay home. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class VillagerRoleTests {
    private static final String PLATFORM = "rpg_platform";
    private static final ResourceLocation HUMAN = ResourceLocation.parse("medievalrpg:human");

    private VillagerRoleTests() {}

    @GameTest(template = PLATFORM, timeoutTicks = 400)
    public static void residentsIgnoreJobBlocks(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.COMPOSTER);
        helper.setBlock(new BlockPos(7, 2, 7), Blocks.LECTERN);
        var neighbour = villager(helper, new BlockPos(3, 2, 4), true, VillagerProfession.NONE);
        var smith = villager(helper, new BlockPos(5, 2, 4), true, VillagerProfession.TOOLSMITH);
        var outsider = villager(helper, new BlockPos(4, 2, 6), false, VillagerProfession.TOOLSMITH);
        helper.runAtTickTime(300, () -> {
            for (var resident : new Villager[]{neighbour, smith}) {
                check(!resident.getBrain().hasMemoryValue(MemoryModuleType.JOB_SITE)
                                && !resident.getBrain().hasMemoryValue(MemoryModuleType.POTENTIAL_JOB_SITE),
                        "a settlement resident claimed a job block");
            }
            check(neighbour.getVillagerData().getProfession() == VillagerProfession.NONE, "the neighbour took a profession");
            check(smith.getVillagerData().getProfession() == VillagerProfession.TOOLSMITH,
                    "the smith lost its profession without a smithing table");
            // Control: a villager outside the settlement still follows vanilla and drops the unsupported profession.
            check(outsider.getVillagerData().getProfession() != VillagerProfession.TOOLSMITH,
                    "the vanilla control kept a profession without its job block; the test proves nothing");
            for (var villager : new Villager[]{neighbour, smith, outsider}) villager.discard();
            helper.succeed();
        });
    }

    private static Villager villager(GameTestHelper helper, BlockPos relative, boolean resident, VillagerProfession profession) {
        var level = helper.getLevel();
        var villager = EntityType.VILLAGER.create(level);
        check(villager != null, "the villager was not created");
        var pos = helper.absolutePos(relative);
        villager.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        if (resident) {
            villager.getPersistentData().putLong(NpcLife.VILLAGE, pos.asLong());
        }
        check(level.addFreshEntity(villager), "the villager was not added");
        // NpcLife rebuilds the brain once a fresh resident registers; this villager has no identity, so do it here.
        villager.refreshBrain(level);
        return villager;
    }

    @GameTest(template = PLATFORM)
    public static void apprenticesSucceedTheirParents(GameTestHelper helper) {
        var population = new NpcPopulation();
        var village = new BlockPos(100, 64, 100);
        var smithy = new BlockPos(110, 64, 100);
        var smithBed = new BlockPos(112, 64, 101);
        var smith = resident("smith", 50, false, village);
        smith.role = "smithy";
        smith.trade = "smithy";
        smith.work = smithy;
        smith.workArea = new int[]{105, 95, 115, 105};
        smith.home = smithBed;
        var wife = neighbour("wife", 45, true, village, new BlockPos(90, 64, 100));
        check(NpcLife.mayMarry(smith, wife), "a worker could not marry a neighbour");
        var otherSmith = resident("other smith", 40, true, village);
        otherSmith.role = "farm";
        otherSmith.work = new BlockPos(120, 64, 100);
        check(!NpcLife.mayMarry(smith, otherSmith), "two workers married without a house");
        check(NpcLife.mayMarry(wife, neighbour("neighbour", 40, false, village, new BlockPos(95, 64, 100))),
                "two neighbours could not marry");
        check(!NpcLife.mayMarry(wife, neighbour("far", 40, false, village, new BlockPos(300, 64, 100))),
                "neighbours 200 blocks apart married");
        check(NpcRoles.inheritedTrade(wife, smith).equals("smithy"), "the child did not inherit the smith's trade");
        check(NpcRoles.inheritedTrade(wife, neighbour("plain", 40, false, village, wife.home)).isEmpty(),
                "a neighbours' child was given a trade");

        var apprentice = neighbour("apprentice", 20, false, village, new BlockPos(91, 64, 100));
        apprentice.trade = "smithy";
        var young = neighbour("young apprentice", 12, true, village, new BlockPos(92, 64, 100));
        young.trade = "smithy";
        var elder = neighbour("elder", 60, false, village, new BlockPos(93, 64, 100));
        for (var member : new NpcPopulation.Resident[]{smith, wife, apprentice, young, elder}) population.add(member);

        check(NpcRoles.vacancies(population).isEmpty(), "a held post counted as vacant");
        population.died(smith);
        var appointed = NpcRoles.fillVacancies(population);
        check(appointed.size() == 1 && appointed.getFirst() == apprentice, "the adult apprentice did not take the post");
        check(apprentice.role.equals("smithy") && smithy.equals(apprentice.work) && smithBed.equals(apprentice.home)
                        && apprentice.household == null && apprentice.workArea != null && apprentice.workArea[0] == 105,
                "the apprentice did not move to the smithy");
        check(NpcRoles.vacancies(population).isEmpty(), "the filled post is still vacant");

        var farmer = resident("farmer", 50, true, village);
        farmer.role = "farm";
        farmer.trade = "farm";
        farmer.work = new BlockPos(130, 64, 100);
        farmer.home = new BlockPos(131, 64, 100);
        population.add(farmer);
        population.died(farmer);
        appointed = NpcRoles.fillVacancies(population);
        check(appointed.size() == 1 && appointed.getFirst() == elder && elder.role.equals("farm"),
                "a neighbour without a trade did not fill the post that had no apprentice");
        check(young.role.equals(NpcRoles.NEIGHBOR), "a child took a post");
        check(wife.role.equals(NpcRoles.NEIGHBOR), "a neighbour with no vacancy changed role");

        var saved = population.save(new CompoundTag(), helper.getLevel().registryAccess());
        var loaded = NpcPopulation.load(saved, helper.getLevel().registryAccess());
        check(loaded.residents.get(young.id).trade.equals("smithy"), "the apprenticeship was not saved");
        check(loaded.residents.get(apprentice.id).trade.equals("smithy"), "the worker's trade was not saved");
        var legacy = saved.copy();
        for (var row : legacy.getList("residents", 10)) ((CompoundTag) row).remove("trade");
        var old = NpcPopulation.load(legacy, helper.getLevel().registryAccess());
        check(old.residents.get(apprentice.id).trade.equals("smithy") && old.residents.get(wife.id).trade.isEmpty(),
                "a save without trades did not default to the worker's role");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void neighboursStayHomeAndRunErrands(GameTestHelper helper) {
        int samples = 0, out = 0, curiousOut = 0, reservedOut = 0;
        for (int index = 0; index < 400; index++) {
            var id = id("errand " + index);
            var trait = index % 3 == 0 ? "curious" : index % 3 == 1 ? "patient" : "reserved";
            int windows = 0;
            boolean inWindow = false;
            for (long time = 0; time < 24_000; time += 100) {
                var shop = NpcRoutine.errand(id, trait, 7, time);
                if (shop != null) {
                    check(NpcRoutine.ERRAND_SHOPS.contains(shop), "an errand led somewhere other than a shop");
                    check(time >= NpcRoutine.ERRAND_FIRST && time < NpcRoutine.ERRAND_LAST, "an errand ran at night");
                    if (!inWindow) windows++;
                }
                inWindow = shop != null;
                if (time == 6_000) {
                    samples++;
                    if (shop != null) {
                        out++;
                        if (trait.equals("curious")) curiousOut++;
                        if (trait.equals("reserved")) reservedOut++;
                    }
                }
            }
            check(windows <= 1, "a neighbour ran more than one errand in a day");
        }
        // About one neighbour in ten is out at a given moment: some, but not most.
        check(out > samples / 50 && out < samples / 4, "unexpected share of neighbours on errands: " + out + "/" + samples);
        check(curiousOut > reservedOut, "reserved neighbours ran as many errands as curious ones");

        var villager = EntityType.VILLAGER.spawn(helper.getLevel(), helper.absolutePos(new BlockPos(4, 2, 4)),
                net.minecraft.world.entity.MobSpawnType.COMMAND);
        check(villager != null, "the villager did not spawn");
        villager.setNoAi(true);
        var home = helper.absolutePos(new BlockPos(4, 2, 4));
        var resident = new NpcPopulation.Resident(villager.getUUID(),
                new NpcIdentity("Maela", HUMAN, "patient", true, 35, Optional.empty()), "Reed", true, Long.MAX_VALUE);
        resident.role = NpcRoles.NEIGHBOR;
        resident.home = home;
        resident.household = home;
        long atHome = -1, onErrand = -1;
        for (long clock = 0; clock < 24_000 * 30 && (atHome < 0 || onErrand < 0); clock += 500) {
            if (NpcRoutine.errand(resident, clock) == null) {
                if (atHome < 0) atHome = clock;
            } else if (onErrand < 0) {
                onErrand = clock;
            }
        }
        check(atHome >= 0 && onErrand >= 0, "the neighbour never ran an errand in 30 days");
        var brain = villager.getBrain();
        var far = home.offset(30, 0, 0);
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(far, 0.5F, 1));
        check(NpcRoutine.keepNearHome(resident, villager, atHome) && brain.getMemory(MemoryModuleType.WALK_TARGET)
                        .filter(walk -> walk.getTarget().currentBlockPosition().equals(far)).isEmpty(),
                "a neighbour at home walked off across the village");
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(home.offset(5, 0, 3), 0.5F, 1));
        check(!NpcRoutine.keepNearHome(resident, villager, atHome), "a stroll around the house was cancelled");
        brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(far, 0.5F, 1));
        check(!NpcRoutine.keepNearHome(resident, villager, onErrand), "a neighbour on an errand was held at home");
        villager.discard();

        var a = neighbour("a", 40, true, BlockPos.ZERO, home);
        var b = neighbour("b", 40, false, BlockPos.ZERO, home.offset(20, 0, 0));
        b.household = home.offset(20, 0, 0);
        check(!NpcLife.family(a, b), "strangers counted as family");
        var child = neighbour("c", 8, false, BlockPos.ZERO, home);
        child.parentA = a.id;
        check(NpcLife.family(a, child), "a mother and her child did not count as family");
        b.partner = a.id;
        check(NpcLife.family(a, b), "partners did not count as family");
        var acquainted = new HashSet<Integer>();
        for (int index = 0; index < 400; index++) {
            if (NpcLife.acquainted(id("x" + index), id("y" + index), 3)) acquainted.add(index);
        }
        check(acquainted.size() > 20 && acquainted.size() < 90, "strangers get on too often or never: " + acquainted.size());
        helper.succeed();
    }

    // Design block 6: villages from before instructors get one class instructor, once, at the guild station.
    @GameTest(template = PLATFORM)
    public static void oldVillagesGetOneInstructor(GameTestHelper helper) {
        var population = new NpcPopulation();
        var village = new BlockPos(200, 64, 200);
        var master = resident("guild master", 50, false, village);
        master.role = "guild";
        master.trade = "guild";
        master.work = new BlockPos(210, 64, 200);
        master.workArea = new int[]{205, 195, 215, 205};
        population.add(master);
        var posts = NpcRoles.missingInstructors(population);
        check(posts.size() == 1 && posts.getFirst().role().equals(NpcRoles.INSTRUCTOR)
                && posts.getFirst().work().equals(master.work), "the old guild was not given an instructor post");
        check(NpcRoles.worker(NpcRoles.INSTRUCTOR) && NpcRoles.profession(NpcRoles.INSTRUCTOR) != null,
                "the instructor is not a worker with a profession");
        var instructor = resident("instructor", 40, true, village);
        instructor.role = NpcRoles.INSTRUCTOR;
        instructor.trade = NpcRoles.INSTRUCTOR;
        instructor.work = master.work;
        population.add(instructor);
        check(NpcRoles.missingInstructors(population).isEmpty(), "a village with an instructor got another one");
        population.died(instructor);
        check(NpcRoles.missingInstructors(population).isEmpty(), "a dead instructor was replaced by a new spawn");
        check(NpcRoles.vacancies(population).stream().anyMatch(post -> post.role().equals(NpcRoles.INSTRUCTOR)),
                "a dead instructor did not leave a vacancy for a successor");
        helper.succeed();
    }

    private static NpcPopulation.Resident resident(String name, int years, boolean female, BlockPos village) {
        var resident = new NpcPopulation.Resident(id(name), new NpcIdentity(name, HUMAN, "patient", female, years,
                Optional.empty()), "Test", true, Long.MAX_VALUE);
        resident.village = village;
        return resident;
    }

    private static NpcPopulation.Resident neighbour(String name, int years, boolean female, BlockPos village, BlockPos home) {
        var resident = resident(name, years, female, village);
        resident.role = NpcRoles.NEIGHBOR;
        resident.home = home;
        resident.household = home;
        return resident;
    }

    private static UUID id(String name) {
        return UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
