package rpg.medievalrpg.npc;

import net.minecraft.core.component.DataComponents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.HashMap;
import java.util.Map;

/**
 * The parts of a resident's day that involve the whole village (master specification, section 19):
 * <ul>
 *     <li>School: on school mornings a child near the class instructor or the guild master gets a lesson, at most one a
 *     day. A schooled adult ({@value #SCHOOLED} lessons or more) is preferred when a post falls vacant.</li>
 *     <li>Lunch: at noon the inn serves a meal to every adult of its village who has had none that day and carries no
 *     bread, from the food the inn has cooked. It keeps {@value #INN_RESERVE} portions for travellers; bowls go back to
 *     the inn. A meal heals a little. What residents eat is what the inn has to cook again, so production has a use.</li>
 *     <li>Feast: every seventh evening the neighbours and the children gather at the plaza, where they chat and make
 *     friends; workers stay at their posts.</li>
 * </ul>
 */
public final class NpcDaily {
    static final long DAY = 24_000;
    public static final int SCHOOLED = 5;
    static final int INN_RESERVE = 2;
    static final int LUNCH_TIME = 6_000;
    static final int FEAST_START = 9_600;
    static final int FEAST_END = 12_000;
    static final String LAST_LESSON = "medievalrpg:last_lesson";
    static final String LAST_MEAL = "medievalrpg:last_meal";
    /** The last day lunch was served in each level, so it is served once whatever the tick rate. */
    private static final Map<ServerLevel, Long> LUNCH_DAY = new java.util.WeakHashMap<>();

    private NpcDaily() {}

    // ---- school

    /** Gives a child at school a lesson if a teacher is near and it had none today. Returns whether it got one. */
    static boolean lesson(ServerLevel level, NpcPopulation population, NpcPopulation.Resident child, Villager villager) {
        if (child.adult()) return false;
        long day = level.getDayTime() / DAY;
        var tag = villager.getPersistentData();
        if (tag.contains(LAST_LESSON) && tag.getLong(LAST_LESSON) >= day) return false;
        boolean teacher = !level.getEntitiesOfClass(Villager.class, villager.getBoundingBox().inflate(6), other -> {
            var resident = population.residents.get(other.getUUID());
            return resident != null && resident.alive && resident.village.equals(child.village)
                    && (resident.role.equals(NpcRoles.INSTRUCTOR) || resident.role.equals(NpcGuilds.MASTER_ROLE));
        }).isEmpty();
        if (!teacher) return false;
        tag.putLong(LAST_LESSON, day);
        child.schooling = Math.min(100, child.schooling + 1);
        population.setDirty();
        return true;
    }

    // ---- lunch

    /** Serves lunch once a day in every village, at noon. Returns how many meals were served. */
    static int maybeLunch(ServerLevel level, NpcPopulation population) {
        long day = level.getDayTime() / DAY;
        if (Math.floorMod(level.getDayTime(), DAY) < LUNCH_TIME || LUNCH_DAY.getOrDefault(level, -1L) >= day) return 0;
        LUNCH_DAY.put(level, day);
        return lunch(level, population);
    }

    static int lunch(ServerLevel level, NpcPopulation population) {
        int served = 0;
        var inns = new HashMap<Long, Villager>();
        for (var resident : population.living) {
            if (resident.alive && resident.role.equals("inn") && level.getEntity(resident.id) instanceof Villager inn
                    && inn.isAlive()) {
                inns.putIfAbsent(resident.village.asLong(), inn);
            }
        }
        for (var resident : population.living) {
            if (!resident.alive || !resident.adult() || resident.role.equals("inn")) continue;
            var inn = inns.get(resident.village.asLong());
            if (inn == null || !(level.getEntity(resident.id) instanceof Villager diner) || !diner.isAlive()) continue;
            var tag = diner.getPersistentData();
            if (tag.contains(LAST_MEAL) && level.getGameTime() - tag.getLong(LAST_MEAL) < DAY) continue;
            if (diner.getInventory().countItem(Items.BREAD) > 0) continue;
            if (!serve(inn)) break;
            diner.heal(4);
            tag.putLong(LAST_MEAL, level.getGameTime());
            served++;
        }
        return served;
    }

    /** Takes one portion of cooked food from the inn's stock, above its reserve, and keeps the bowl. */
    private static boolean serve(Villager inn) {
        var stock = inn.getInventory();
        int food = 0;
        for (int slot = 0; slot < stock.getContainerSize(); slot++) {
            var stack = stock.getItem(slot);
            if (meal(stack)) food += stack.getCount();
        }
        if (food <= INN_RESERVE) return false;
        for (int slot = 0; slot < stock.getContainerSize(); slot++) {
            var stack = stock.getItem(slot);
            if (!meal(stack)) continue;
            var remainder = stack.getItem().getCraftingRemainingItem(stack);
            var converted = stack.get(DataComponents.FOOD) == null ? null
                    : stack.get(DataComponents.FOOD).usingConvertsTo().orElse(null);
            stack.shrink(1);
            var left = converted != null ? converted.copy() : remainder;
            if (left != null && !left.isEmpty()) stock.addItem(left);
            stock.setChanged();
            return true;
        }
        return false;
    }

    private static boolean meal(ItemStack stack) {
        return !stack.isEmpty() && stack.has(DataComponents.FOOD) && !stack.is(Items.HONEY_BOTTLE);
    }

    // ---- feast

    /** Whether it is the evening of the weekly feast. */
    static boolean feast(long dayTime) {
        long time = Math.floorMod(dayTime, DAY);
        return Math.floorMod(dayTime / DAY, 7) == 6 && time >= FEAST_START && time < FEAST_END;
    }
}
