package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;

import java.util.HashMap;
import java.util.HashSet;

/** Village names for the welcome sign: many, well formed, and never repeated within a world. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class VillageNameTests {
    private VillageNameTests() {}

    @GameTest(template = "rpg_platform")
    public static void namesAreWellFormedAndPlenty(GameTestHelper helper) {
        var names = VillageNames.get();
        check(names.variety() > 100_000, "too few possible names: " + names.variety());
        check(VillageNames.join("Villa", "rubia").equals("Villarrubia"), "the r after a vowel must double");
        check(VillageNames.join("Villa", "alta").equals("Villalta"), "two a must merge");
        check(VillageNames.join("Castro", "nuevo").equals("Castronuevo"), "plain join failed");
        check(VillageNames.join("Val", "rubio").equals("Valrubio"), "no double r after a consonant");
        check(VillageNames.join("Torreón", "salado").equals("Torreonsalado"), "the root must lose its accent");
        check(VillageNames.join("Peña", "fría").equals("Peñafría"), "the ñ and the adjective's accent must stay");
        check(!VillageNames.fits("Fuentefría", "de la Fuente"), "the epithet repeats the name");
        check(!VillageNames.fits("Torrealta", "de las Torres"), "the plural epithet repeats the name");
        check(VillageNames.fits("Villanueva", "del Río"), "a fitting epithet was refused");

        var random = RandomSource.create(42);
        var drawn = new HashSet<String>();
        for (int i = 0; i < 1000; i++) {
            String name = names.draw(random);
            check(!name.isBlank() && name.length() <= 64 && Character.isUpperCase(name.charAt(0)), "bad name: " + name);
            drawn.add(name);
        }
        check(drawn.size() >= 920, "plain draws repeat too often: " + drawn.size() + " distinct of 1000");
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void eachVillageKeepsItsOwnName(GameTestHelper helper) {
        var registries = helper.getLevel().registryAccess();
        var data = new VillageNameData();
        var source = VillageNames.get();
        var byKey = new HashMap<String, String>();
        for (int i = 0; i < 3000; i++) {
            String key = "minecraft:overworld@" + i + "," + (-i * 7);
            byKey.put(key, data.nameFor(key, 1234L, source));
        }
        check(new HashSet<>(byKey.values()).size() == byKey.size(), "two villages share a name");
        check(byKey.values().stream().noneMatch(name -> name.matches(".* [IVXLCDM]+")),
                "a numbered fallback was needed with plenty of names left");
        check(data.nameFor("minecraft:overworld@5,-35", 99L, source).equals(byKey.get("minecraft:overworld@5,-35")),
                "a village changed its name");

        var loaded = VillageNameData.load(data.save(new CompoundTag(), registries), registries);
        check(loaded.size() == byKey.size(), "names were not saved");
        byKey.forEach((key, name) -> check(loaded.nameFor(key, 0L, source).equals(name), "name lost on reload: " + key));
        String fresh = loaded.nameFor("starter", 1234L, source);
        check(!byKey.containsValue(fresh), "a new village took a used name after reloading");

        check(VillageNameData.roman(2).equals("II") && VillageNameData.roman(14).equals("XIV"), "roman numerals");
        var place = new VillageWelcome.Place("starter", new BoundingBox(-10, 60, -10, 10, 70, 10));
        check(place.contains(new BlockPos(10, 200, -10), 0), "the edge belongs to the village, at any height");
        check(!place.contains(new BlockPos(30, 64, 0), 0) && place.contains(new BlockPos(30, 64, 0), VillageWelcome.LEAVE_MARGIN),
                "just outside, the player has not left yet");
        helper.succeed();
    }

    private static void check(boolean condition, String message) {
        if (!condition) {
            throw new GameTestAssertException(message);
        }
    }
}
