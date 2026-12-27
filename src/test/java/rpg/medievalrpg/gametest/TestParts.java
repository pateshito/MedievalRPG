package rpg.medievalrpg.gametest;

import com.mojang.logging.LogUtils;
import net.minecraft.gametest.framework.GameTestServer;
import net.minecraft.gametest.framework.TestFunction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import rpg.medievalrpg.Medievalrpg;

import java.util.Collection;

/**
 * Runs half of the tests, so that two servers at once finish sooner: {@code -Dmedievalrpg.testPart=common} takes those
 * of the common batch and {@code apart} those that have a batch of their own. Without it all of them run. {@code -Dmedievalrpg.testOnly=<text>}
 * keeps only those whose name or batch has that text, or any of several separated by commas.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID)
public final class TestParts {
    private static final String PART = System.getProperty("medievalrpg.testPart", ""), ONLY = System.getProperty("medievalrpg.testOnly", "");

    private TestParts() {}

    @SubscribeEvent
    static void choose(ServerAboutToStartEvent event) throws ReflectiveOperationException {
        if (PART.isEmpty() || !(event.getServer() instanceof GameTestServer server)) return;
        var field = GameTestServer.class.getDeclaredField("testFunctions");
        field.setAccessible(true);
        @SuppressWarnings("unchecked") var all = (Collection<TestFunction>) field.get(server);
        int before = all.size();
        all.removeIf(test -> test.batchName().equals("defaultBatch") != PART.equals("common"));
        if (!ONLY.isEmpty()) all.removeIf(test -> java.util.Arrays.stream(ONLY.split(",")).noneMatch(text -> test.batchName().contains(text) || test.testName().contains(text)));
        LogUtils.getLogger().info("Test part {}: {} of {} tests", PART, all.size(), before);
    }
}
