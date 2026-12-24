package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.VillagerSkinSettings;
import rpg.medievalrpg.player.character.CharacterCatalog;

import java.nio.file.Files;

/** Villages of a single race: every race has a culture, the registry keeps its villages and residents take its race. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class SettlementTests {
    private SettlementTests() {}

    private static ResourceLocation race(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    @GameTest(template = "rpg_platform")
    public static void everyRaceHasACultureAndHabitat(GameTestHelper helper) {
        var catalog = CharacterCatalog.loadBuiltIn();
        check(catalog.races().containsKey(race("goblin")) && catalog.races().containsKey(race("giant")),
                "goblins and giants must be races");
        check(catalog.races().get(race("goblin")).standingHeight() < 1.0, "a goblin must fit a one-block tunnel");
        check(catalog.races().get(race("giant")).standingHeight() > 2.5, "a giant must be taller than a door");
        for (var id : catalog.races().keySet()) {
            // The peoples of the Legion live in its forts and its capital.
            if (catalog.races().get(id).allegiance() == rpg.medievalrpg.player.character.Allegiance.EVIL) continue;
            check(Culture.all().containsKey(id), "no culture for " + id);
        }
        check(Culture.of(race("human")).habitat() == Culture.Habitat.TOWNS, "humans live in towns");
        check(Culture.of(race("elf")).habitat() == Culture.Habitat.GROVE, "elves live in groves");
        check(Culture.of(race("dwarf")).habitat() == Culture.Habitat.HOLD, "dwarves live inside mountains");
        check(Culture.of(race("goblin")).habitat() == Culture.Habitat.WARREN, "goblins live under the meadows");
        check(Culture.of(race("giant")).habitat() == Culture.Habitat.PEAK, "giants live on mountain tops");
        check(Culture.of(race("gnome")).habitat() == Culture.Habitat.WORKSHOP && Culture.Habitat.WORKSHOP.underground(), "gnomes live in warm caverns");
        int human = Culture.of(race("human")).worldWeight(), elf = Culture.of(race("elf")).worldWeight();
        for (var culture : Culture.all().values()) {
            if (culture.race().equals(race("human")) || culture.race().equals(race("elf"))) continue;
            check(culture.worldWeight() < Math.min(human, elf), culture.race() + " must be rarer than humans and elves");
        }
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void registryKeepsVillagesByRace(GameTestHelper helper) {
        var dwarves = new Settlement(new BlockPos(1000, 60, -400), race("dwarf"), Culture.Habitat.HOLD, true, false);
        dwarves.radius = 40;
        dwarves.below = 30;
        dwarves.above = 12;
        dwarves.spawn = new BlockPos(1002, 61, -398);
        dwarves.landmarks = java.util.List.of(new VillageLandmark("smithy", new BlockPos(1010, 50, -390)));
        dwarves.farms.put(new BlockPos(990, 45, -410), java.util.List.of(new BlockPos(991, 45, -410)));
        var loaded = Settlement.load(dwarves.save());
        check(loaded != null && loaded.race.equals(race("dwarf")) && loaded.habitat == Culture.Habitat.HOLD
                && loaded.starter && loaded.spawn().equals(dwarves.spawn), "settlement did not survive saving");
        check(loaded.contains(new BlockPos(1000, 35, -400)), "the district must reach down into the hold");
        check(!loaded.contains(new BlockPos(1000, 80, -400)), "the district must not reach far up");
        check(loaded.farms.get(new BlockPos(990, 45, -410)).size() == 1, "farm crops were lost");

        var registry = new Settlements();
        registry.setStarterState(race("dwarf"), Settlements.StarterState.PREPARING);
        registry.add(loaded);
        check(registry.starter(race("dwarf")).isPresent(), "the dwarf starting village is missing");
        check(registry.starterState(race("dwarf")).isEmpty(), "a built starting village is no longer preparing");
        check(registry.starter(race("elf")).isEmpty(), "no elf starting village was built");
        check(registry.containing(new BlockPos(1005, 40, -405)).isPresent(), "lookup by position failed");
        var reloaded = Settlements.load(registry.save(new net.minecraft.nbt.CompoundTag(),
                helper.getLevel().registryAccess()), helper.getLevel().registryAccess());
        check(reloaded.starter(race("dwarf")).isPresent(), "the registry did not survive saving");
        check(!loaded.nameKey().equals(VillageWelcome.STARTER_KEY), "a new village must have its own name");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void residentsTakeTheVillageRace(GameTestHelper helper) throws Exception {
        var directory = Files.createTempDirectory("medieval-rpg-settlement-test");
        var villagers = new MedievalVillagers(CharacterCatalog.loadBuiltIn(),
                new VillagerSkinSettings(directory.resolve("villager_skins.json")));
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(1, 2, 1));
        for (int i = 0; i < 6; i++) {
            var pos = helper.absolutePos(new BlockPos(1 + i % 3, 2, 1 + i / 3));
            check(villagers.spawnResident(level, pos, center, pos, "home", null, 0, VillagerProfession.NONE, null, null,
                    race("goblin")), "resident did not spawn");
        }
        var residents = level.getEntitiesOfClass(Villager.class, new net.minecraft.world.phys.AABB(center).inflate(6));
        check(residents.size() >= 6, "residents missing: " + residents.size());
        for (var villager : residents) {
            var identity = MedievalVillagers.identity(villager).orElseThrow();
            check(identity.race().equals(race("goblin")), "a goblin village got a " + identity.race());
            villager.discard();
        }
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
