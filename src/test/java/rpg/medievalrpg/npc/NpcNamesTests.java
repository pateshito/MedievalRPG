package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/** Villager names come from the bundled list, and a married couple shares the surname of its house. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class NpcNamesTests {
    private static final String PLATFORM = "rpg_platform";
    private static final ResourceLocation HUMAN = ResourceLocation.parse("medievalrpg:human");

    private NpcNamesTests() {}

    @GameTest(template = PLATFORM)
    public static void namesListIsLargeAndRandom(GameTestHelper helper) {
        var names = NpcNames.get();
        helper.assertTrue(names.male.size() >= 200, "at least 200 male names, got " + names.male.size());
        helper.assertTrue(names.female.size() >= 200, "at least 200 female names, got " + names.female.size());
        helper.assertTrue(names.surnames.size() >= 300, "at least 300 surnames, got " + names.surnames.size());
        var random = RandomSource.create(42);
        var drawn = new HashSet<String>();
        for (int i = 0; i < 50; i++) drawn.add(NpcNames.firstName(true, random, Set.of()));
        helper.assertTrue(drawn.size() > 30, "names should vary, got " + drawn.size() + " distinct of 50");
        helper.assertTrue(names.female.containsAll(drawn), "female names come from the female list");
        String taken = names.surnames.getFirst();
        helper.assertTrue(!NpcNames.surname(RandomSource.create(1), Set.copyOf(names.surnames.subList(0, 300))).equals(taken),
                "a surname already in the village is avoided when others are free");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void spousesKeepTheirOwnSurnames(GameTestHelper helper) {
        var population = new NpcPopulation();
        var village = new BlockPos(100, 64, 100);
        var wife = resident("wife", true, village, "Ashford", 32);
        wife.role = NpcRoles.NEIGHBOR;
        wife.home = new BlockPos(104, 64, 100);
        wife.household = wife.home;
        var smith = resident("smith", false, village, "Blackwood", 35);
        smith.role = "smithy";
        smith.work = new BlockPos(110, 64, 100);
        population.add(wife);
        population.add(smith);
        helper.assertTrue(NpcLife.mayMarry(wife, smith), "a neighbour and a worker of similar age may marry");
        NpcLife.marry(population, smith, wife);
        helper.assertTrue(smith.surname.equals("Blackwood") && wife.surname.equals("Ashford"),
                "husband and wife keep their own surnames, so they do not look like cousins");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void largeAgeGapsDoNotMarry(GameTestHelper helper) {
        var village = new BlockPos(100, 64, 100);
        var elder = resident("elder", true, village, "Ashford", 84);
        elder.role = NpcRoles.NEIGHBOR;
        elder.home = new BlockPos(104, 64, 100);
        elder.household = elder.home;
        var young = resident("young", false, village, "Blackwood", 40);
        young.role = "smithy";
        young.work = new BlockPos(110, 64, 100);
        helper.assertFalse(NpcLife.mayMarry(elder, young), "84 and 40 are too far apart to marry");
        helper.succeed();
    }

    private static NpcPopulation.Resident resident(String name, boolean female, BlockPos village, String surname,
                                                   int years) {
        var id = UUID.nameUUIDFromBytes(name.getBytes(StandardCharsets.UTF_8));
        var resident = new NpcPopulation.Resident(id, new NpcIdentity(name, HUMAN, "patient", female, years,
                Optional.empty()), surname, true, Long.MAX_VALUE);
        resident.village = village;
        return resident;
    }
}
