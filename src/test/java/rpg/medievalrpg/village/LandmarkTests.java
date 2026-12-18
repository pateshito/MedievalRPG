package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.util.List;
import java.util.Map;

/** Village buildings are saved with the village so the client's world map can mark them. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class LandmarkTests {
    private LandmarkTests() {}

    @GameTest(template = "rpg_platform")
    public static void landmarksSurviveSaving(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var landmarks = List.of(new VillageLandmark("SMITHY", new BlockPos(10, 64, -3)),
                new VillageLandmark("home", new BlockPos(-20, 70, 41)));
        check(landmarks.getFirst().role().equals("smithy"), "roles must be stored in lower case");
        check(landmarks.getFirst().shownOnMap() && !landmarks.getLast().shownOnMap(), "plain houses must stay off the map");

        var data = new StarterVillageData();
        data.beginPreparation();
        check(data.landmarks().isEmpty(), "an unfinished village must not show landmarks");
        data.complete(BlockPos.ZERO, new BlockPos(0, 64, 30), 12, OrganicVillagePlan.DISTRICT_RADIUS, Map.of(), List.of(),
                landmarks);
        var loaded = StarterVillageData.load(data.save(new net.minecraft.nbt.CompoundTag(), registries), registries);
        check(loaded.landmarks().equals(landmarks), "landmarks were not saved: " + loaded.landmarks());

        var old = new net.minecraft.nbt.CompoundTag();
        old.putLong("plaza", 0);
        old.putBoolean("complete", true);
        check(StarterVillageData.load(old, registries).landmarks().isEmpty(), "an old save must load without landmarks");
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
