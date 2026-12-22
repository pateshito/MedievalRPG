package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSourceParameterLists;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.village.NaturalVillages;

import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

/** No village but the mod's generates, and no villager but the mod's comes into the world. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class NoPlainVillagersTests {
    private static final String PLATFORM = "rpg_platform";

    private NoPlainVillagersTests() {}

    @GameTest(template = PLATFORM)
    public static void noVillageAmongTheStructures(GameTestHelper helper) {
        var level = helper.getLevel();
        var registries = level.registryAccess();
        var sets = registries.registryOrThrow(Registries.STRUCTURE_SET);
        for (var id : new String[]{"minecraft:villages", "towns_and_towers:towns"}) {
            var set = sets.getOptional(ResourceLocation.parse(id));
            helper.assertTrue(set.isPresent(), id + " is not loaded; the test proves nothing");
            helper.assertTrue(NaturalVillages.only(set.get()), id + " holds something not told as a village");
        }
        var overworld = MultiNoiseBiomeSource.createFromPreset(registries.registryOrThrow(Registries.MULTI_NOISE_BIOME_SOURCE_PARAMETER_LIST)
                .getHolderOrThrow(MultiNoiseBiomeSourceParameterLists.OVERWORLD));
        var state = ChunkGeneratorStructureState.createForNormal(level.getChunkSource().randomState(), 1, overworld,
                registries.lookupOrThrow(Registries.STRUCTURE_SET));
        helper.assertTrue(state.possibleStructureSets().stream().noneMatch(set -> set.value().structures().stream()
                .anyMatch(entry -> NaturalVillages.is(entry.structure()))), "a world still counts a village among its structures");
        helper.assertTrue(state.possibleStructureSets().stream().anyMatch(set -> set.is(ResourceLocation.parse("minecraft:pillager_outposts"))),
                "the other structures went too");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void plainVillagersAreTurnedAway(GameTestHelper helper) {
        var level = helper.getLevel();
        var pos = helper.absolutePos(new BlockPos(4, 2, 4));
        for (var reason : new MobSpawnType[]{MobSpawnType.SPAWN_EGG, MobSpawnType.COMMAND, MobSpawnType.STRUCTURE}) {
            absent(helper, EntityType.VILLAGER.spawn(level, pos, reason), reason.name());
        }
        // As the chunks just generated hand over theirs.
        var generated = EntityType.VILLAGER.create(level);
        generated.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        level.addWorldGenChunkEntities(Stream.of(generated));
        absent(helper, generated, "world generation");

        var own = EntityType.VILLAGER.create(level);
        own.moveTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        own.setData(rpg.medievalrpg.registry.ModAttachments.NPC_IDENTITY, Optional.of(new NpcIdentity("Odile",
                ResourceLocation.parse("medievalrpg:human"), "cheerful", true, 35, Optional.empty())));
        helper.assertTrue(level.addFreshEntity(own), "a villager of the mod was turned away");
        own.discard();
        var saved = TestVillagers.spawn(level, pos);
        helper.assertTrue(level.getEntity(saved.getUUID()) == saved, "a villager saved in the world was removed");
        saved.discard();
        helper.succeed();
    }

    @GameTest(template = PLATFORM, timeoutTicks = 60)
    public static void zombieVillagersAreNotCured(GameTestHelper helper) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "Healer"));
        TestPlayers.moveTo(helper, player, 2, 2, 2);
        var zombie = helper.spawn(EntityType.ZOMBIE_VILLAGER, new BlockPos(4, 2, 4));
        zombie.setNoAi(true);
        zombie.setInvulnerable(true);
        zombie.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 1_000));
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.GOLDEN_APPLE));
        player.interactOn(zombie, InteractionHand.MAIN_HAND);
        helper.assertFalse(zombie.isConverting(), "the golden apple began a cure");
        helper.assertTrue(player.getMainHandItem().getCount() == 1, "the golden apple was eaten");
        TestPlayers.leave(player);
        // One saved in the middle of its cure.
        var tag = zombie.saveWithoutId(new CompoundTag());
        tag.putInt("ConversionTime", 1);
        zombie.load(tag);
        helper.assertTrue(zombie.isConverting(), "the cure did not begin; the test proves nothing");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(zombie.isAlive() && !zombie.isRemoved(), "the zombie vanished at the end of its cure");
            helper.assertTrue(nobodyIn(helper, zombie.getBoundingBox()), "the cure brought a plain villager");
            zombie.discard();
            helper.succeed();
        });
    }

    private static boolean nobodyIn(GameTestHelper helper, net.minecraft.world.phys.AABB box) {
        return helper.getLevel().getEntitiesOfClass(Villager.class, box.inflate(2)).isEmpty();
    }

    private static void absent(GameTestHelper helper, Villager villager, String from) {
        helper.assertTrue(villager == null || helper.getLevel().getEntity(villager.getUUID()) == null,
                "a plain villager came in from " + from);
    }
}
