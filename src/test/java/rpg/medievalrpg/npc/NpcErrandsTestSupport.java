package rpg.medievalrpg.npc;

import java.util.function.Predicate;

/** Picks errand definitions by type, so a test does not depend on which kinds a role happens to draw. */
final class NpcErrandsTestSupport {
    private NpcErrandsTestSupport() {}

    static Predicate<ErrandCatalog.Definition> only(String type) {
        return definition -> definition.type().equals(type);
    }
}
