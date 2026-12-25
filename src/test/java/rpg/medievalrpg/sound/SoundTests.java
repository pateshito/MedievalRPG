package rpg.medievalrpg.sound;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.npc.Festival;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.stronghold.Strongholds;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.TestSettlement;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

/** The mod's own sounds are all there, and each player hears the music of what they live. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class SoundTests {
    private static final String PLATFORM = "rpg_platform", ASSETS = "/assets/medievalrpg/";

    private SoundTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static JsonObject read(String path) throws IOException {
        try (var reader = new InputStreamReader(Medievalrpg.class.getResourceAsStream(ASSETS + path), StandardCharsets.UTF_8)) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        }
    }

    /** No sound without its file and its subtitle in both languages, and no entry that nobody plays. */
    @GameTest(template = PLATFORM)
    public static void everySoundIsThere(GameTestHelper helper) throws IOException {
        var sounds = read("sounds.json");
        var spanish = read("lang/es_es.json");
        var english = read("lang/en_us.json");
        var registered = new java.util.HashSet<String>();
        for (var sound : ModSounds.all()) {
            var name = sound.getLocation().getPath();
            registered.add(name);
            check(sounds.has(name), name + " is not in sounds.json");
            var entry = sounds.getAsJsonObject(name);
            var all = entry.getAsJsonArray("sounds").deepCopy();
            // What sounds along with it.
            for (int n = 1; sounds.has(name + "." + n); n++) {
                registered.add(name + "." + n);
                all.addAll(sounds.getAsJsonObject(name + "." + n).getAsJsonArray("sounds"));
            }
            for (var one : all) {
                var file = one.getAsJsonObject().get("name").getAsString();
                if (file.startsWith("minecraft:")) continue;
                file = file.substring("medievalrpg:".length());
                try (var stream = Medievalrpg.class.getResourceAsStream(ASSETS + "sounds/" + file + ".ogg")) {
                    check(stream != null && new String(stream.readNBytes(4), StandardCharsets.US_ASCII).equals("OggS"), file + " is no sound");
                }
            }
            if (name.startsWith("music.")) continue;
            var subtitle = entry.get("subtitle").getAsString();
            check(spanish.has(subtitle) && english.has(subtitle), name + " has no subtitle");
        }
        for (var name : sounds.keySet()) check(name.startsWith("voice.") || registered.contains(name), name + " is never played");
        helper.succeed();
    }

    /** No two dragons sound alike: neither those of two kinds nor one that has grown. */
    @GameTest(template = PLATFORM)
    public static void everyDragonHasItsVoice(GameTestHelper helper) throws IOException {
        var sounds = read("sounds.json");
        var heard = new java.util.HashMap<String, String>();
        for (var name : rpg.medievalrpg.dragon.DragonVoice.keys()) {
            var parts = new StringBuilder(sounds.getAsJsonObject(name).get("sounds").toString());
            for (int n = 1; sounds.has(name + "." + n); n++) parts.append(sounds.getAsJsonObject(name + "." + n).get("sounds"));
            var other = heard.put(parts.toString(), name);
            check(other == null, name + " is the same as " + other);
        }
        for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) {
            var young = new java.util.HashSet<net.minecraft.sounds.SoundEvent>();
            for (int stage = 0; stage <= 4; stage++) check(young.add(rpg.medievalrpg.dragon.DragonVoice.ROAR.of(kind, stage)), kind + " of stage " + stage + " roars as another");
        }
        helper.succeed();
    }

    /** A feast, a lord in the middle of it, and nothing once both are gone. */
    @GameTest(template = PLATFORM, batch = "sound_moods", timeoutTicks = 200)
    public static void theMusicFollowsWhatHappens(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-listener"));
        player.setGameMode(GameType.SURVIVAL);
        TestPlayers.moveTo(helper, player, 2, 2, 2);
        check(Moods.of(player) == Mood.NONE, "in the wild there is " + Moods.of(player));
        TestSettlement.add(level, center, "human", 10);
        check(Moods.of(player) == Mood.NONE, "a village as any other has " + Moods.of(player));
        Festival.begin(level, Settlements.get(level).at(center).orElseThrow(), 4_000);
        check(Moods.of(player) == Mood.FESTIVAL, "at the feast there is " + Moods.of(player));
        var lord = helper.spawn(Strongholds.lord(LordKind.WARLORD), new BlockPos(6, 2, 6));
        lord.setNoAi(true);
        helper.runAfterDelay(20, () -> {
            check(Moods.of(player) == Mood.FESTIVAL, "a lord at peace changes it to " + Moods.of(player));
            lord.setTarget(player);
            check(Moods.of(player) == Mood.BOSS, "before a lord there is " + Moods.of(player));
            lord.discard();
            Festival.end(level, center);
            TestSettlement.remove(level, center);
            check(Moods.of(player) == Mood.NONE, "when all is over there is " + Moods.of(player));
            TestPlayers.leave(player);
            helper.succeed();
        });
    }
}
