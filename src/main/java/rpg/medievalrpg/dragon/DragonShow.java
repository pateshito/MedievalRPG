package rpg.medievalrpg.dragon;

import java.util.List;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/**
 * A dragon that goes through everything it can do, over and over, for whoever wants to look at it. It hurts nobody and
 * nobody hurts it, no lair knows of it, and when it has fallen the next kind takes its place.
 */
public final class DragonShow {
    /** What it does and for how long at most, in ticks. */
    private record Act(Dragon.State state, Dragon.Move move, boolean walks, int lasts) {}

    private static final List<Act> ACTS = List.of(new Act(Dragon.State.SLEEP, Dragon.Move.NONE, false, 140), new Act(Dragon.State.AWAKE, Dragon.Move.NONE, false, 120),
            does(Dragon.Move.ROAR), walks(300), stalks(), does(Dragon.Move.BITE), does(Dragon.Move.BITE), does(Dragon.Move.TAIL), does(Dragon.Move.GUST), stalks(), does(Dragon.Move.BREATH),
            does(Dragon.Move.CHARGE), walks(120), new Act(Dragon.State.RISE, Dragon.Move.NONE, false, 600), stalks(), does(Dragon.Move.ROAR));
    private static final double ROUND = 17;

    private final BlockPos middle;
    /** Whether the four kinds take turns. */
    final boolean changes;
    /** Whether each one is a stage older than the one before. */
    final boolean grows;
    private int act = -1, left;

    DragonShow(BlockPos middle, boolean changes, boolean grows) {
        this.middle = middle;
        this.changes = changes;
        this.grows = grows;
    }

    private static Act does(Dragon.Move move) {
        return new Act(Dragon.State.GROUND, move, false, move.warns + move.lasts + 24);
    }

    private static Act walks(int lasts) {
        return new Act(Dragon.State.GROUND, Dragon.Move.NONE, true, lasts);
    }

    private static Act stalks() {
        return new Act(Dragon.State.GROUND, Dragon.Move.NONE, false, 110);
    }

    /** Begins at {@code middle}, instead of any other near it. Without a kind they take turns, and without a stage, 0, they grow. */
    public static void begin(ServerLevel level, BlockPos middle, @Nullable DragonKind kind, int stage) {
        stop(level, middle);
        var stand = EntityType.ARMOR_STAND.create(level);
        stand.moveTo(Vec3.atBottomCenterOf(middle));
        stand.setInvulnerable(true);
        stand.addTag("dragon_show");
        level.addFreshEntity(stand);
        enter(level, middle, kind == null ? DragonKind.FIRE : kind, kind == null, stage == 0 ? DragonStage.YOUNG : stage, stage == 0);
    }

    /** How many it has taken away. */
    public static int stop(ServerLevel level, BlockPos near) {
        var around = new AABB(near).inflate(96);
        for (var stand : level.getEntitiesOfClass(ArmorStand.class, around, stand -> stand.getTags().contains("dragon_show"))) stand.discard();
        var dragons = level.getEntitiesOfClass(Dragon.class, around, dragon -> dragon.show != null);
        dragons.forEach(Dragon::discard);
        return dragons.size();
    }

    private static void enter(ServerLevel level, BlockPos middle, DragonKind kind, boolean changes, int stage, boolean grows) {
        var dragon = Dragons.wild(kind).create(level);
        dragon.show = new DragonShow(middle, changes, grows);
        dragon.stage(stage);
        dragon.settle(middle, false);
        dragon.setCoat(level.getRandom().nextInt(rpg.medievalrpg.mount.Mount.COATS));
        dragon.moveTo(middle.getX() + 14.5, middle.getY(), middle.getZ() + 0.5, 90, 0);
        dragon.finalizeSpawn(level, level.getCurrentDifficultyAt(middle), MobSpawnType.COMMAND, null);
        level.addFreshEntity(dragon);
    }

    /** Once it has fallen. */
    void next(Dragon dragon) {
        var kinds = DragonKind.values();
        boolean last = !grows || dragon.stage() == DragonStage.LAST;
        // The next kind, once all the stages of this one have been seen.
        enter((ServerLevel) dragon.level(), middle, changes && last ? kinds[(dragon.kind().ordinal() + 1) % kinds.length] : dragon.kind(), changes, !grows ? dragon.stage() : last ? DragonStage.YOUNG : dragon.stage() + 1, grows);
    }

    BlockPos middle() {
        return middle;
    }

    void tick(ServerLevel level, Dragon dragon) {
        var now = act < 0 ? null : ACTS.get(act);
        boolean done = now == null || --left <= 0 || now.state == Dragon.State.RISE && dragon.state() == Dragon.State.GROUND
                || now.move != Dragon.Move.NONE && dragon.move() == Dragon.Move.NONE && left < now.lasts - 12;
        if (done) {
            if (++act == ACTS.size()) {
                dragon.collapse();
                return;
            }
            now = ACTS.get(act);
            left = now.lasts;
            var stand = level.getEntitiesOfClass(ArmorStand.class, new AABB(middle).inflate(4), each -> each.getTags().contains("dragon_show"));
            dragon.play(now.state, now.move, stand.isEmpty() ? null : stand.getFirst());
        }
        if (now.walks) {
            if (dragon.tickCount % 8 != 0) return;
            // Round the middle, always a little ahead of where it is.
            double angle = Math.atan2(dragon.getZ() - middle.getZ(), dragon.getX() - middle.getX()) + 0.75;
            dragon.getNavigation().moveTo(middle.getX() + Math.cos(angle) * ROUND, middle.getY(), middle.getZ() + Math.sin(angle) * ROUND, 1);
        } else dragon.perform(level);
    }

    /** What it is doing, to be read over it. */
    Component title(Dragon dragon) {
        var state = dragon.state();
        var name = dragon.isDeadOrDying() ? "dies" : state != Dragon.State.GROUND ? state.name() : dragon.move() != Dragon.Move.NONE ? dragon.move().name()
                : act >= 0 && act < ACTS.size() && ACTS.get(act).walks ? "walks" : "stalks";
        return Component.empty().append(Component.translatable("dragon.medievalrpg.stage", dragon.getType().getDescription(), dragon.stage())).append(" · ").append(Component.translatable("dragon.medievalrpg.show." + name.toLowerCase(java.util.Locale.ROOT)));
    }
}
