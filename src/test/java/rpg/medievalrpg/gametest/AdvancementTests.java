package rpg.medievalrpg.gametest;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.advancements.AdvancementRewards;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.crafting.RecipeType;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.Milestones;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.UUID;

/** The advancements that tools/advancements.py writes: the ones of the recipe book and the tab that guides the player. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class AdvancementTests {
    private static final String PLATFORM = "rpg_platform";

    private AdvancementTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static List<AdvancementHolder> ours(GameTestHelper helper) {
        return helper.getLevel().getServer().getAdvancements().getAllAdvancements().stream()
                .filter(advancement -> advancement.id().getNamespace().equals(Medievalrpg.MODID)).toList();
    }

    private static boolean done(ServerPlayer player, AdvancementHolder advancement) {
        return player.getAdvancements().getOrStartProgress(advancement).isDone();
    }

    // The game skips a file it cannot read, and one whose parent is missing, with only a line in the log.
    @GameTest(template = PLATFORM)
    public static void everyAdvancementLoads(GameTestHelper helper) {
        var server = helper.getLevel().getServer();
        var files = server.getResourceManager().listResources("advancement",
                path -> path.getNamespace().equals(Medievalrpg.MODID) && path.getPath().endsWith(".json")).keySet();
        check(!files.isEmpty(), "there are no advancements");
        for (var file : files) {
            var id = file.withPath(path -> path.substring("advancement/".length(), path.length() - ".json".length()));
            var advancement = server.getAdvancements().get(id);
            check(advancement != null, id + " was not loaded");
            advancement.value().parent().ifPresent(parent -> check(server.getAdvancements().get(parent) != null, id + " has no parent " + parent));
            check(server.getAdvancements().tree().get(advancement) != null, id + " is not in the tree");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void everyRecipeCanBeUnlocked(GameTestHelper helper) {
        var unlocked = new HashSet<ResourceLocation>();
        for (var advancement : ours(helper)) unlocked.addAll(advancement.value().rewards().recipes());
        var recipes = helper.getLevel().getRecipeManager();
        int count = 0;
        for (var recipe : recipes.getAllRecipesFor(RecipeType.CRAFTING)) {
            if (!recipe.id().getNamespace().equals(Medievalrpg.MODID) || recipe.value().isSpecial()) continue;
            count++;
            check(unlocked.contains(recipe.id()), "nothing unlocks the recipe " + recipe.id());
        }
        check(count > 0, "there are no recipes");
        for (var id : unlocked) check(recipes.byKey(id).isPresent(), "there is no recipe " + id + " to unlock");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theTabOnlyInforms(GameTestHelper helper) {
        var keys = new HashSet<String>();
        for (var advancement : ours(helper)) {
            var rewards = advancement.value().rewards();
            var display = advancement.value().display().orElse(null);
            if (display == null) {
                check(rewards.equals(new AdvancementRewards(0, List.of(), rewards.recipes(), java.util.Optional.empty())),
                        advancement.id() + " gives more than a recipe");
                continue;
            }
            check(rewards.equals(AdvancementRewards.EMPTY), advancement.id() + " gives a reward");
            keys.add(key(advancement, display.getTitle()));
            keys.add(key(advancement, display.getDescription()));
        }
        check(!keys.isEmpty(), "the tab is empty");
        for (var language : List.of("es_es", "en_us")) {
            try (var in = AdvancementTests.class.getResourceAsStream("/assets/medievalrpg/lang/" + language + ".json")) {
                var texts = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
                for (var key : keys) check(texts.has(key), "there is no " + key + " in " + language);
            } catch (IOException exception) {
                throw new GameTestAssertException(exception.toString());
            }
        }
        helper.succeed();
    }

    private static String key(AdvancementHolder advancement, Component text) {
        if (text.getContents() instanceof TranslatableContents contents) return contents.getKey();
        throw new GameTestAssertException(advancement.id() + " has a text that is not translated");
    }

    @GameTest(template = PLATFORM)
    public static void milestonesAreGrantedOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var advancement = level.getServer().getAdvancements().get(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "join_guild"));
        check(advancement != null, "there is no join_guild");
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "Milestoner"));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        check(!done(player, advancement), "a new player has joined a guild");
        Milestones.grant(player, "there_is_no_such_thing");
        Milestones.grant(player, "join_guild");
        check(done(player, advancement), "the advancement was not granted");
        Milestones.grant(player, "join_guild");
        check(done(player, advancement), "granting it again undid it");

        var machine = FakePlayerFactory.getMinecraft(level);
        Milestones.grant(machine, "join_guild");
        check(!done(machine, advancement), "a fake player was granted an advancement");
        TestPlayers.leave(player);
        helper.succeed();
    }
}
