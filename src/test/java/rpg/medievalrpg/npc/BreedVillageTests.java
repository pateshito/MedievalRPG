package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.EnumSet;
import java.util.Optional;
import java.util.UUID;

/** The species of those who live in the villages of the beastfolk. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class BreedVillageTests {
    private BreedVillageTests() {}

    @GameTest(template = "rpg_platform")
    public static void childrenTakeAfterTheirParents(GameTestHelper helper) {
        var level = helper.getLevel();
        var bed = helper.absolutePos(new BlockPos(4, 2, 4));
        // Nobody chose the species of the mother: it comes from her id. The father was born in a village and keeps his.
        var mother = resident(true, Optional.empty(), bed);
        var hers = mother.identity.breed(mother.id);
        var his = hers == Breed.FROG ? Breed.BEAR : Breed.FROG;
        var father = resident(false, Optional.of(his), bed);
        var seen = EnumSet.noneOf(Breed.class);
        for (int i = 0; i < 40 && seen.size() < 2; i++) {
            check(Medievalrpg.villagers().spawnChild(level, bed, mother, mother, father, ""), "nobody was born");
            for (var child : level.getEntitiesOfClass(Villager.class, new AABB(bed).inflate(4), Villager::isBaby)) {
                var identity = child.getData(ModAttachments.NPC_IDENTITY).orElseThrow();
                seen.add(identity.breed(child.getUUID()));
                check(identity.known().isPresent(), "the species of a child is not kept");
                // It is still the same when they come of age.
                var grown = Medievalrpg.villagers().refreshLifeStage(child, new NpcIdentity(identity.name(), identity.race(), identity.trait(),
                        identity.female(), 18, identity.skinUrl(), identity.known()));
                check(grown.known().equals(identity.known()), "it changed species on coming of age");
                child.discard();
            }
        }
        check(seen.equals(EnumSet.of(hers, his)), "children of a " + hers + " and a " + his + " were " + seen);
        helper.succeed();
    }

    @GameTest(template = "rpg_platform")
    public static void villagesAreMixedAndOldPeopleStillLoad(GameTestHelper helper) {
        int[] count = new int[Breed.values().length];
        for (int i = 0; i < 11_000; i++) count[Breed.of(UUID.randomUUID()).ordinal()]++;
        for (var breed : Breed.values()) check(count[breed.ordinal()] > 800 && count[breed.ordinal()] < 1200, breed + ": " + count[breed.ordinal()]);
        var someone = resident(true, Optional.empty(), BlockPos.ZERO);
        check(someone.identity.breed(someone.id) == someone.identity.breed(someone.id), "the species is not stable");
        var saved = NpcIdentity.CODEC.encodeStart(NbtOps.INSTANCE, someone.identity).getOrThrow();
        check(!saved.toString().contains("breed") && NpcIdentity.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(someone.identity), "an old identity does not load");
        helper.succeed();
    }

    private static NpcPopulation.Resident resident(boolean female, Optional<Breed> breed, BlockPos home) {
        var identity = new NpcIdentity("Test", Breed.RACE, "curious", female, 30, Optional.empty(), breed);
        var resident = new NpcPopulation.Resident(UUID.randomUUID(), identity, "Tester", true, Long.MAX_VALUE);
        resident.village = resident.home = resident.household = home;
        return resident;
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
