package rpg.medievalrpg.story;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Husk;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.manual.FirstStep;
import rpg.medievalrpg.manual.Manual;
import rpg.medievalrpg.networking.StoryPackets;
import rpg.medievalrpg.player.PlayerProfile;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.GuildHalls;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.UUID;

/** The main story: that it goes on, that whoever it needs comes, that its words are all written and how it ends. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class StoryTests {
    private static final String PLATFORM = "rpg_platform", KEY = "story.medievalrpg.";
    /** Every conversation, and how many choices have to be asked for at its end, if any. */
    private static final java.util.Map<String, Integer> SCENES = java.util.Map.ofEntries(java.util.Map.entry("meet", 0), java.util.Map.entry("the_line", 0), java.util.Map.entry("polite_man", 0),
            java.util.Map.entry("five", 0), java.util.Map.entry("echo_adventurers", 0), java.util.Map.entry("echo_merchants", 0), java.util.Map.entry("echo_smiths", 0), java.util.Map.entry("echo_mages", 0),
            java.util.Map.entry("echo_again", 0), java.util.Map.entry("bargain", 0), java.util.Map.entry("king", 0), java.util.Map.entry("dark_king", 0), java.util.Map.entry("the_name", 4),
            java.util.Map.entry("again", 4), java.util.Map.entry("named", 2), java.util.Map.entry("gate", 2), java.util.Map.entry("leave", 2), java.util.Map.entry("margin_meet", 0),
            java.util.Map.entry("margin_seat", 0), java.util.Map.entry("the_chair", 2), java.util.Map.entry("ending_name", 0), java.util.Map.entry("ending_burn", 0), java.util.Map.entry("ending_chair", 0),
            java.util.Map.entry("epilogue_name", 0), java.util.Map.entry("epilogue_burn", 0), java.util.Map.entry("epilogue_chair", 0), java.util.Map.entry("idle.chronicler", 0), java.util.Map.entry("idle.corrector", 0));

    private StoryTests() {}

    /** Every step, every scene and every race has its words, in both languages. */
    @GameTest(template = PLATFORM)
    public static void everythingIsWritten(GameTestHelper helper) {
        for (var code : List.of("es_es", "en_us")) {
            var lang = lang(code);
            for (var step : StoryStep.values()) for (var part : step == StoryStep.DONE ? List.of(".title", ".text") : List.of(".title", ".goal", ".text", ".done")) check(lang.has(step.key() + part), code + " lacks " + step.key() + part);
            for (int chapter = 1; chapter <= StoryStep.chapters(); chapter++) check(lang.has(KEY + "chapter." + chapter), code + " lacks chapter " + chapter);
            for (var kind : FigureKind.values()) check(lang.has(KEY + "figure." + kind.id()), code + " lacks the name of " + kind);
            for (var scene : SCENES.entrySet()) {
                var key = KEY + "talk." + scene.getKey() + ".";
                int pages = 0;
                while (lang.has(key + pages)) pages++;
                check(pages > 0, code + " lacks " + key);
                for (int page = 0; page < pages; page++) check(lang.get(key + page).getAsString().length() < 245, code + ": " + key + page + " does not fit");
                for (int choice = 0; choice < scene.getValue(); choice++) check(lang.has(key + (pages - 1) + ".choice." + choice), code + " lacks a choice at the end of " + key);
                check(!lang.has(key + (pages - 1) + ".choice." + Math.max(3, scene.getValue())), code + ": too many choices at the end of " + key);
            }
            // Those who have to answer where the game listens, and those who must not.
            check(lang.has(KEY + "talk.the_chair.5.choice.2") && lang.get(KEY + "talk.the_name.2.choice." + 1).getAsString().contains("Elisenda") && lang.get(KEY + "talk.again.0.choice.1").getAsString().contains("Elisenda"),
                    code + ": the answers are not where they should be");
            for (int page = 0; page < 4; page++) check(!lang.has(KEY + "talk.margin_meet." + page + ".choice.0"), code + ": there is nothing to choose before the fight");
            for (var race : CharacterCatalog.loadBuiltIn().races().keySet()) check(lang.has(KEY + "talk.meet.2." + race.getPath()), code + " has nothing to say to " + race);
            for (var ending : Ending.values()) for (var one : List.of("king.after.", "journal.ending.")) check(lang.has(KEY + one + ending.getSerializedName()), code + " lacks " + one + ending);
        }
        helper.succeed();
    }

    /** Whoever has already done what a step teaches goes past it; she tells the rest. */
    @GameTest(template = PLATFORM, batch = "story_first")
    public static void theFirstChapterTeaches(GameTestHelper helper) {
        var player = join(helper, "human", Side.GOOD);
        Manual.done(player, FirstStep.TRADE);
        check(Story.state(player).step() == StoryStep.MEET, "the story went on without her");
        hear(helper, player, FigureKind.CHRONICLER, "meet", 0, 0);
        check(Story.state(player).step() == StoryStep.ASK_AROUND, "it goes on at " + Story.state(player).step());
        Manual.done(player, FirstStep.ERRAND);
        check(Story.state(player).step() == StoryStep.ASK_AROUND, "an errand is not a chat");
        Manual.done(player, FirstStep.TALK);
        check(Story.state(player).step() == StoryStep.THE_LINE, "what was done before does not count: " + Story.state(player).step());
        hear(helper, player, FigureKind.CHRONICLER, "the_line", 1);
        check(Story.state(player).step() == StoryStep.GROW, "she did not go on");
        check(player.getInventory().countItem(rpg.medievalrpg.registry.ModItems.coin(rpg.medievalrpg.economy.Currency.COPPER)) > 0, "nothing was paid");
        // What one already knows may be passed over, and what matters may not.
        for (int k = 0; k < 9; k++) Story.act(player, StoryPackets.SKIP);
        check(Story.state(player).step() == StoryStep.CROSSED_OUT, "skipping went to " + Story.state(player).step());
        end(helper, player);
    }

    /** The gnomes have a first step of their own, but every one of the story can be done by them. */
    @GameTest(template = PLATFORM)
    public static void everyLessonCanBeLearned(GameTestHelper helper) {
        for (var step : StoryStep.values()) if (step.lesson != null) for (var gnome : new boolean[]{true, false})
            check(FirstStep.of(gnome).contains(step.lesson), step + " asks for something that " + (gnome ? "gnomes" : "others") + " are not taught");
        helper.succeed();
    }

    /** The ink comes for the book: three blots, each as strong as whoever they come for. */
    @GameTest(template = PLATFORM, batch = "story_blots")
    public static void theInkStandsUp(GameTestHelper helper) {
        var player = join(helper, "elf", Side.GOOD);
        Story.jump(player, StoryStep.CROSSED_OUT, Ending.NAME);
        helper.getLevel().getServer().setDifficulty(net.minecraft.world.Difficulty.NORMAL, true);
        helper.runAfterDelay(2, () -> {
            int came = Story.ambush(player, 3);
            check(came == 3, "only " + came + " came");
            var blots = helper.getLevel().getEntitiesOfClass(Blot.class, player.getBoundingBox().inflate(16));
            check(blots.size() == 3 && blots.getFirst().getMaxHealth() < 20, "they are " + blots.size());
            for (var blot : blots) blot.hurt(helper.getLevel().damageSources().playerAttack(player), 1_000);
            check(Story.state(player).step() == StoryStep.POLITE_MAN, "after them comes " + Story.state(player).step() + " " + Story.state(player).progress());
            end(helper, player);
        });
    }

    /** Nobody of the story stays where nobody needs them, nor can be hurt. */
    @GameTest(template = PLATFORM, batch = "story_figures", timeoutTicks = 300)
    public static void theyComeAndGo(GameTestHelper helper) {
        var player = join(helper, "dwarf", Side.GOOD);
        Story.act(player, StoryPackets.CALL);
        var her = only(helper, player, FigureKind.CHRONICLER);
        check(!her.hurt(helper.getLevel().damageSources().playerAttack(player), 50) && her.isAlive(), "she can be hurt");
        var echo = Story.appear(helper.getLevel(), FigureKind.ECHO_MAGES, helper.absoluteVec(new Vec3(1.5, 2, 1.5)), player);
        Story.talk(player, echo);
        Story.finish(player, echo.getId(), "echo_mages", List.of());
        check(Story.state(player).heard().isEmpty(), "somebody who was not beaten has spoken");
        // Hidden, nothing of it is seen.
        Story.act(player, StoryPackets.HIDE);
        helper.runAfterDelay(200, () -> {
            check(her.isRemoved() && echo.isRemoved(), "they are still there");
            Story.act(player, StoryPackets.CALL);
            check(Story.near(helper.getLevel(), player.position(), FigureKind.CHRONICLER, 24).isEmpty(), "she came to somebody who does not want her");
            Story.beaten(player, GuildHalls.Guild.SMITHS);
            Story.act(player, StoryPackets.SHOW);
            check(Story.state(player).active() && Story.state(player).beaten().contains(GuildHalls.Guild.SMITHS), "it did not go on");
            end(helper, player);
        });
    }

    /** The four founders, in any order, and nothing is told twice nor out of its time. */
    @GameTest(template = PLATFORM, batch = "story_founders")
    public static void theFoundersSpeak(GameTestHelper helper) {
        var player = join(helper, "human", Side.GOOD);
        Story.beaten(player, GuildHalls.Guild.MERCHANTS);
        Story.jump(player, StoryStep.CHAMPION, Ending.NAME);
        Story.beaten(player, GuildHalls.Guild.MERCHANTS);
        check(Story.state(player).step() == StoryStep.CHAMPION, "the champion was passed over");
        Story.beaten(player, GuildHalls.Guild.ADVENTURERS);
        check(Story.state(player).step() == StoryStep.FIRST_ECHO, "beaten, he does not speak");
        hear(helper, player, FigureKind.ECHO_ADVENTURERS, "echo_adventurers", 0);
        check(Story.state(player).step() == StoryStep.THREE && Story.state(player).count() == 0, "his letter does not count");
        hear(helper, player, FigureKind.ECHO_MERCHANTS, "echo_merchants", 0);
        hear(helper, player, FigureKind.ECHO_MERCHANTS, null, 0);
        check(Story.state(player).count() == 1, "the queen counts " + Story.state(player).count() + " times");
        for (var guild : List.of(GuildHalls.Guild.MAGES, GuildHalls.Guild.SMITHS)) {
            Story.beaten(player, guild);
            hear(helper, player, FigureKind.echo(guild), FigureKind.echo(guild).id(), 0);
        }
        check(Story.state(player).step() == StoryStep.BARGAIN, "with the four of them it is " + Story.state(player).step());
        // What is kept survives.
        var saved = StoryState.CODEC.encodeStart(NbtOps.INSTANCE, Story.state(player)).getOrThrow();
        check(StoryState.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(Story.state(player)), "it is saved as something else");
        end(helper, player);
    }

    /** Her name has to be put together: a wrong one is asked again. */
    @GameTest(template = PLATFORM, batch = "story_name")
    public static void herNameIsPutTogether(GameTestHelper helper) {
        var player = join(helper, "human", Side.GOOD);
        Story.jump(player, StoryStep.THE_NAME, Ending.NAME);
        var her = call(helper, player);
        Story.talk(player, her);
        Story.finish(player, her.getId(), "the_name", List.of(0, 0));
        check(Story.state(player).step() == StoryStep.THE_NAME, "Eliana is not her name");
        Story.finish(player, her.getId(), "again", List.of(2));
        Story.finish(player, her.getId(), "again", List.of(1));
        check(Story.state(player).step() == StoryStep.THE_NAME, "nobody told the rest");
        Story.finish(player, her.getId(), "named", List.of(0, 1));
        check(Story.state(player).step() == StoryStep.MARGIN && Story.state(player).named() && !Margin.in(player.level()), "it ends at " + Story.state(player).step());
        // Nobody can tell the game what they have not heard.
        Story.finish(player, her.getId(), "the_chair", List.of(0, 0));
        check(Story.state(player).ending().isEmpty(), "the end was written from afar");
        end(helper, player);
    }

    /** The Margin: in, the fight, nobody dies there, the chair and out again with the gift. */
    @GameTest(template = PLATFORM, batch = "story_margin", timeoutTicks = 900)
    public static void theLastPage(GameTestHelper helper) {
        var player = join(helper, "human", Side.GOOD);
        var from = player.blockPosition();
        Story.jump(player, StoryStep.MARGIN, Ending.NAME);
        check(player.server.getLevel(Margin.LEVEL) != null, "there is no Margin");
        Margin.enter(player);
        check(Margin.in(player.level()), "the player did not go in");
        var page = Margin.page(player);
        var phase = new int[1];
        helper.succeedWhen(() -> {
            // The connection of these players is not one of the server's, so nothing ticks them.
            if (Margin.in(player.level())) Margin.visit(player);
            if (phase[0] == 0) {
                var corrector = Margin.corrector(player.serverLevel(), page);
                check(corrector != null && !Story.near(player.serverLevel(), player.position(), FigureKind.CHRONICLER, 30).isEmpty(), "nobody is there");
                check(corrector.isNoAi(), "he did not wait");
                Vec3 near = Vec3.atBottomCenterOf(page.offset(0, 0, -9));
                player.teleportTo(player.serverLevel(), near.x, near.y, near.z, 0, 0);
                Margin.visit(player);
                Story.finish(player, corrector.getId(), "margin_meet", List.of());
                check(!corrector.isNoAi(), "he does not get up");
                // Struck off the page, not dead.
                mortal(player);
                player.hurt(player.level().damageSources().mobAttack(corrector), 10_000);
                phase[0] = 1;
            }
            if (phase[0] == 1) {
                check(!Margin.in(player.level()) && player.isAlive() && player.blockPosition().closerThan(from, 4), "the player was not struck off the page");
                Margin.enter(player);
                phase[0] = 2;
            }
            if (phase[0] == 2) {
                var corrector = Margin.corrector(player.serverLevel(), page);
                check(corrector != null, "he left");
                player.setInvulnerable(true);
                corrector.hurt(player.level().damageSources().playerAttack(player), 1);
                corrector.hurt(player.level().damageSources().genericKill(), Float.MAX_VALUE);
                check(Story.state(player).step() == StoryStep.THE_CHAIR, "beaten, the story is at " + Story.state(player).step());
                Vec3 near = Vec3.atBottomCenterOf(MarginPage.chair(page).offset(0, -1, -6));
                player.teleportTo(player.serverLevel(), near.x, near.y, near.z, 0, 0);
                phase[0] = 3;
            }
            if (phase[0] == 3) {
                var her = Story.near(player.serverLevel(), player.position(), FigureKind.CHRONICLER, 12).stream().findFirst().orElse(null);
                check(her != null, "she is not by the chair");
                check(!Story.near(player.serverLevel(), player.position(), FigureKind.CORRECTOR, 60).isEmpty(), "he does not sit down");
                Story.talk(player, her);
                Story.finish(player, her.getId(), "the_chair", List.of(1, 1));
                check(Story.state(player).step() == StoryStep.THE_CHAIR, "who wanted to think it over has decided");
                Story.finish(player, her.getId(), "leave", List.of(0));
                check(!Margin.in(player.level()), "there is no way out to think it over");
                Margin.enter(player);
                phase[0] = 4;
            }
            if (phase[0] == 4) {
                Vec3 near = Vec3.atBottomCenterOf(MarginPage.chair(page).offset(0, -1, -6));
                if (player.distanceToSqr(near) > 100) player.teleportTo(player.serverLevel(), near.x, near.y, near.z, 0, 0);
                var her = Story.near(player.serverLevel(), player.position(), FigureKind.CHRONICLER, 12).stream().findFirst().orElse(null);
                check(her != null, "she is not by the chair the second time");
                player.serverLevel().addFreshEntity(new net.minecraft.world.entity.item.ItemEntity(player.serverLevel(), page.getX(), page.getY() - 40, page.getZ(), new ItemStack(net.minecraft.world.item.Items.BEDROCK)));
                Story.talk(player, her);
                Story.finish(player, her.getId(), "the_chair", List.of(1, 0));
                check(Story.state(player).ending().orElse(null) == Ending.BURN && player.getInventory().countItem(StoryThings.gift(Ending.BURN)) == 1, "the page did not burn");
                Story.finish(player, her.getId(), "ending_burn", List.of());
                check(!Margin.in(player.level()) && Story.state(player).step() == StoryStep.EPILOGUE, "there is no way out");
                check(player.getInventory().countItem(net.minecraft.world.item.Items.BEDROCK) == 1, "what lay there is lost");
                hear(helper, player, FigureKind.CHRONICLER, "epilogue_burn");
                check(Story.state(player).step() == StoryStep.DONE && !Story.state(player).active(), "it never ends");
                TestPlayers.leave(player);
            }
        });
    }

    /** Each ending leaves what it says it does. */
    @GameTest(template = PLATFORM, batch = "story_gifts")
    public static void theGiftsWork(GameTestHelper helper) {
        var player = join(helper, "human", Side.GOOD);
        var level = helper.getLevel();
        // Whoever has lost it gets it back, once a day.
        Story.jump(player, StoryStep.DONE, Ending.CHAIR);
        StoryThings.replace(player);
        StoryThings.replace(player);
        check(player.getInventory().countItem(StoryThings.gift(Ending.CHAIR)) == 1, "the ink was not given back");
        var first = player.getInventory().items.stream().filter(stack -> stack.is(StoryThings.gift(Ending.CHAIR))).findFirst().orElseThrow().copy();
        check(StoryThings.theirs(player, first), "the ink is somebody else's");
        check(StoryThings.theirs(player, StoryThings.signed(player, Ending.CHAIR)) && !StoryThings.theirs(player, first), "both copies work");
        player.getInventory().clearContent();
        StoryThings.replace(player);
        check(player.getInventory().isEmpty(), "it is given back again and again");
        // The ink: those who were after the player give up.
        Husk husk = EntityType.HUSK.spawn(level, helper.absolutePos(new BlockPos(6, 2, 6)), net.minecraft.world.entity.MobSpawnType.COMMAND);
        husk.setTarget(player);
        StoryThings.erase(player);
        check(husk.getTarget() == null && StoryThings.nobody(player), "it remembers");
        husk.setTarget(player);
        check(husk.getTarget() == null && player.hasEffect(MobEffects.INVISIBILITY), "it remembered at once");
        husk.hurt(level.damageSources().playerAttack(player), 1);
        check(!StoryThings.nobody(player), "nobody noticed the blow");
        husk.discard();
        // The crown: once, and not twice in a row.
        player.getInventory().add(new ItemStack(StoryThings.gift(Ending.BURN)));
        mortal(player);
        check(player.hurt(level.damageSources().lava(), 100_000), "nothing happened to the player");
        check(player.isAlive() && player.getHealth() > player.getMaxHealth() * 0.5F, "the crown let the player fall");
        // The quill: there and back again.
        var quill = new ItemStack(StoryThings.gift(Ending.NAME));
        player.setItemInHand(InteractionHand.MAIN_HAND, quill);
        var home = player.blockPosition();
        player.setShiftKeyDown(true);
        quill.use(level, player, InteractionHand.MAIN_HAND);
        player.setShiftKeyDown(false);
        var far = home.offset(0, 60, 0);
        level.setBlockAndUpdate(far.below(), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
        player.teleportTo(far.getX() + 0.5, far.getY(), far.getZ() + 0.5);
        quill.finishUsingItem(level, player);
        check(player.blockPosition().closerThan(home, 2), "the quill went to " + player.blockPosition().toShortString());
        quill.finishUsingItem(level, player);
        check(player.blockPosition().closerThan(far, 2), "the quill did not come back: " + player.blockPosition().toShortString());
        level.removeBlock(far.below(), false);
        end(helper, player);
    }

    /** For the Legion the torn page is somewhere else, and who guides comes just the same. */
    @GameTest(template = PLATFORM, batch = "story_legion")
    public static void theLegionHasItsOwn(GameTestHelper helper) {
        var player = join(helper, "orc", Side.EVIL);
        hear(helper, player, FigureKind.CHRONICLER, "meet", 0, 0);
        check(Story.state(player).step() == StoryStep.ASK_AROUND, "she does not speak to the Legion");
        Story.jump(player, StoryStep.TORN_PAGE, Ending.NAME);
        var captain = helper.spawn(EntityType.HUSK, new BlockPos(6, 2, 6));
        captain.hurt(helper.getLevel().damageSources().playerAttack(player), 1_000);
        check(Story.state(player).step() == StoryStep.TORN_PAGE, "anybody carries the page");
        check(player.getInventory().countItem(StoryThings.lostPage()) == 0, "the page was given for nothing");
        end(helper, player);
    }

    // ---- helpers

    /** Brings {@code kind}, speaks to them and hears it all; {@code scene} is what they should say, or null for whatever it is. */
    private static void hear(GameTestHelper helper, ServerPlayer player, FigureKind kind, String scene, Integer... picks) {
        var figure = Story.near(player.serverLevel(), player.position(), kind, 12).stream().findFirst()
                .orElseGet(() -> Story.appear(player.serverLevel(), kind, player.position().add(2, 0, 0), player));
        var said = Story.scene(Story.state(player), kind, false);
        if (scene != null) check(said.equals(scene), kind + " says " + said + " instead of " + scene);
        Story.talk(player, figure);
        Story.finish(player, figure.getId(), said, List.of(picks));
    }

    private static Figure call(GameTestHelper helper, ServerPlayer player) {
        return Story.appear(helper.getLevel(), FigureKind.CHRONICLER, player.position().add(2, 0, 0), player);
    }

    private static Figure only(GameTestHelper helper, ServerPlayer player, FigureKind kind) {
        var all = Story.near(helper.getLevel(), player.position(), kind, 24);
        check(all.size() == 1, "there are " + all.size() + " of " + kind);
        return all.getFirst();
    }

    /** Nothing protects {@code player} any more: neither having just come in nor having just changed worlds. */
    private static void mortal(ServerPlayer player) {
        try {
            var fresh = ServerPlayer.class.getDeclaredField("spawnInvulnerableTime");
            fresh.setAccessible(true);
            fresh.setInt(player, 0);
        } catch (ReflectiveOperationException exception) {
            throw new GameTestAssertException(exception.toString());
        }
        player.hasChangedDimension();
        player.invulnerableTime = 0;
    }

    private static JsonObject lang(String code) {
        try (var reader = new InputStreamReader(StoryTests.class.getResourceAsStream("/assets/medievalrpg/lang/" + code + ".json"), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (java.io.IOException exception) {
            throw new GameTestAssertException("no language " + code);
        }
    }

    private static ServerPlayer join(GameTestHelper helper, String race, Side side) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-story-" + race.substring(0, 3)));
        var identity = new CharacterIdentity("Reynard", id(race), id("warrior"), CharacterAppearance.DEFAULT, side);
        player.setData(ModAttachments.PLAYER_PROFILE, PlayerProfile.create(1).createCharacter(identity).orElseThrow());
        Medievalrpg.progression().restore(player);
        player.setHealth(player.getMaxHealth());
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        return player;
    }

    private static void end(GameTestHelper helper, ServerPlayer player) {
        for (var figure : helper.getLevel().getEntitiesOfClass(Figure.class, new AABB(player.blockPosition()).inflate(40))) figure.discard();
        TestPlayers.leave(player);
        helper.succeed();
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
