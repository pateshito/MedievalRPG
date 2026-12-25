package rpg.medievalrpg.stronghold;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/** Draws the strongholds and remembers the last ones: a great fortress is asked for by some three hundred chunks. */
final class StrongholdPlans {
    static final String FORTRESS = "fortress";
    private static final int REMEMBERED = 6;

    /** Which stronghold: the great fortress or the fort of a faction, and the seed of its details. */
    record Key(String plan, long seed) {}

    private static final Map<Key, CompletableFuture<Blueprint>> DRAWN = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Key, CompletableFuture<Blueprint>> eldest) {
            return size() > REMEMBERED;
        }
    };

    private StrongholdPlans() {}

    /** Several threads make chunks: the first that needs a plan draws it and the others wait for it. */
    static Blueprint get(Key key) {
        CompletableFuture<Blueprint> found, mine = new CompletableFuture<>();
        synchronized (DRAWN) {
            found = DRAWN.putIfAbsent(key, mine);
        }
        if (found != null) return found.join();
        try {
            mine.complete(draw(key));
        } catch (RuntimeException | Error problem) {
            mine.completeExceptionally(problem);
            synchronized (DRAWN) {
                DRAWN.remove(key);
            }
        }
        return mine.join();
    }

    static Blueprint draw(Key key) {
        if (key.plan().equals(FORTRESS)) return FortressPlan.draw(key.seed());
        for (var guild : GuildHalls.Guild.values()) if (guild.plan().equals(key.plan())) return HallPlans.draw(guild, key.seed());
        for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) if (key.plan().startsWith(LairPlans.PREFIX + kind.getSerializedName())) return LairPlans.draw(kind, LairPlans.stage(key.plan()), key.seed());
        if (key.plan().startsWith(IslePlans.PREFIX)) return IslePlans.draw(key.plan(), key.seed());
        if (key.plan().equals(HarbourPlans.HARBOUR)) return HarbourPlans.harbour(key.seed());
        if (key.plan().equals(HarbourPlans.DOCK)) return HarbourPlans.dock(key.seed());
        for (var kind : rpg.medievalrpg.sea.ShipKind.values()) if (key.plan().equals(ShipPlans.PREFIX + kind.getSerializedName())) return ShipPlans.preview(kind);
        for (var faction : Faction.values()) {
            if (faction.getSerializedName().equals(key.plan())) return FortPlans.draw(faction, key.seed());
            if (key.plan().equals(faction.getSerializedName() + BastionPlan.SUFFIX)) return BastionPlan.draw(faction, key.seed());
        }
        throw new IllegalArgumentException("Unknown stronghold " + key.plan());
    }
}
