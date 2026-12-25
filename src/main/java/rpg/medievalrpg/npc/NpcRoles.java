package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Every settlement resident has a role from birth: the trade of its building or {@link #NEIGHBOR}. Children are
 * apprentices of a parent's trade. A role only changes when a post loses its holder: an adult apprentice of that
 * trade takes it, or failing that an adult neighbour without a trade.
 */
public final class NpcRoles {
    /** Lives in a house, raises a family and holds no post. */
    public static final String NEIGHBOR = "home";
    /** Class instructor of the guild: offers class quests (DISEÑO_PROGRESION.md, section 6). */
    public static final String INSTRUCTOR = "instructor";
    private static final Map<String, VillagerProfession> PROFESSIONS = Map.ofEntries(
            Map.entry("smithy", VillagerProfession.TOOLSMITH),
            Map.entry("farm", VillagerProfession.FARMER),
            Map.entry("market", VillagerProfession.SHEPHERD),
            Map.entry("guild", VillagerProfession.LIBRARIAN),
            Map.entry(INSTRUCTOR, VillagerProfession.CLERIC),
            Map.entry("inn", VillagerProfession.FISHERMAN),
            Map.entry("barracks", VillagerProfession.WEAPONSMITH),
            Map.entry("town_hall", VillagerProfession.CARTOGRAPHER),
            Map.entry("storehouse", VillagerProfession.LEATHERWORKER),
            // Only in the villages the players found (rpg.medievalrpg.hold).
            Map.entry("lumber", VillagerProfession.FLETCHER),
            Map.entry("mine", VillagerProfession.MASON),
            Map.entry("healer", VillagerProfession.CLERIC),
            Map.entry("stable", VillagerProfession.LEATHERWORKER),
            Map.entry("builder", VillagerProfession.CARTOGRAPHER),
            Map.entry("harbour", VillagerProfession.FISHERMAN));
    /** Roles that hold a post in a service building. */
    static final Set<String> WORKER_ROLES = PROFESSIONS.keySet();

    private NpcRoles() {}

    /** The vanilla profession a role is shown with; neighbours have none. */
    public static VillagerProfession profession(String role) {
        return PROFESSIONS.getOrDefault(role, VillagerProfession.NONE);
    }

    static boolean worker(String role) {
        return WORKER_ROLES.contains(role);
    }

    /** The trade a child is born to: the worker parent's, or else a parent's apprenticeship; empty for none. */
    static String inheritedTrade(NpcPopulation.Resident mother, NpcPopulation.Resident father) {
        for (var parent : new NpcPopulation.Resident[]{mother, father}) {
            if (parent != null && worker(parent.role)) return parent.role;
        }
        for (var parent : new NpcPopulation.Resident[]{mother, father}) {
            if (parent != null && worker(parent.trade)) return parent.trade;
        }
        return "";
    }

    /** A post of a service building: where its holder works, keeps to and sleeps. */
    record Post(String role, BlockPos village, BlockPos work, int[] workArea, BlockPos bed) {}

    /** Posts whose last holder died and that no living resident holds. */
    static List<Post> vacancies(NpcPopulation population) {
        var held = new HashSet<String>();
        for (var resident : population.living) {
            if (worker(resident.role) && resident.work != null) held.add(key(resident.role, resident.work));
        }
        var posts = new ArrayList<Post>();
        for (var resident : population.residents.values()) {
            // The villages of the players see to their own posts.
            if (resident.present() || !worker(resident.role) || resident.work == null || Townsfolk.owned(resident.village)) continue;
            if (held.add(key(resident.role, resident.work))) {
                posts.add(new Post(resident.role, resident.village, resident.work, resident.workArea, resident.home));
            }
        }
        return posts;
    }

    private static String key(String role, BlockPos work) {
        return role + "@" + work.asLong();
    }

    /**
     * An adult apprentice of the post's trade, or else an adult neighbour without a trade; null if neither exists.
     * Among them a schooled one comes first (NpcDaily), then the oldest.
     */
    static NpcPopulation.Resident successor(NpcPopulation population, Post post) {
        var candidates = population.living.stream().filter(resident -> resident.adult()
                && resident.role.equals(NEIGHBOR) && post.village().equals(resident.village)).toList();
        var order = Comparator.comparing((NpcPopulation.Resident resident) -> resident.schooling >= NpcDaily.SCHOOLED)
                .thenComparingInt(resident -> resident.identity.years()).reversed();
        return candidates.stream().filter(resident -> resident.trade.equals(post.role())).min(order)
                .or(() -> candidates.stream().filter(resident -> resident.trade.isEmpty()).min(order))
                .orElse(null);
    }

    /** The successor leaves its house for the post: it takes the role, workplace, plot and worker bed. */
    static void appoint(NpcPopulation population, NpcPopulation.Resident successor, Post post) {
        successor.role = post.role();
        successor.trade = post.role();
        successor.work = post.work();
        successor.workArea = post.workArea() == null ? null : post.workArea().clone();
        successor.home = post.bed();
        successor.household = null;
        successor.cropPositions = null;
        successor.capital = -1;
        population.setDirty();
    }

    /**
     * Guild posts of villages that have never had a class instructor, for settlements generated before instructors
     * existed: one per village, the guild master's post.
     */
    static List<Post> missingInstructors(NpcPopulation population) {
        var served = new HashSet<BlockPos>();
        for (var resident : population.residents.values()) {
            if (resident.role.equals(INSTRUCTOR) || resident.trade.equals(INSTRUCTOR)) served.add(resident.village);
        }
        var posts = new ArrayList<Post>();
        for (var resident : population.living) {
            if (resident.role.equals("guild") && resident.work != null && served.add(resident.village)) {
                posts.add(new Post(INSTRUCTOR, resident.village, resident.work, resident.workArea, null));
            }
        }
        return posts;
    }

    /** Fills every vacant post that has a successor and returns who was appointed. */
    static List<NpcPopulation.Resident> fillVacancies(NpcPopulation population) {
        var appointed = new ArrayList<NpcPopulation.Resident>();
        for (var post : vacancies(population)) {
            var successor = successor(population, post);
            if (successor != null) {
                appoint(population, successor, post);
                appointed.add(successor);
            }
        }
        return appointed;
    }

    /** Brings a loaded villager in line with its resident record: role tags, worker bed and vanilla profession. */
    static boolean sync(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        boolean changed = false;
        var tag = villager.getPersistentData();
        if (!tag.getString(NpcLife.ROLE).equals(resident.role)) {
            tag.putString(NpcLife.ROLE, resident.role);
            if (resident.work != null) tag.putLong(NpcLife.ASSIGNMENT, resident.work.asLong());
            if (resident.workArea != null) tag.putIntArray(NpcLife.WORK_AREA, resident.workArea);
            else tag.remove(NpcLife.WORK_AREA);
            if (resident.home != null && worker(resident.role)) tag.putLong(NpcLife.WORKER_BED, resident.home.asLong());
            if (resident.household == null) tag.remove(NpcLife.HOUSEHOLD);
            villager.releasePoi(MemoryModuleType.HOME);
            if (resident.home != null) {
                villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), resident.home));
            } else {
                villager.getBrain().eraseMemory(MemoryModuleType.HOME);
            }
            changed = true;
        }
        var profession = resident.adult() ? profession(resident.role) : VillagerProfession.NONE;
        if (villager.getVillagerData().getProfession() != profession) {
            villager.setVillagerData(villager.getVillagerData().setProfession(profession));
            changed = true;
        }
        return changed;
    }

    /** Lets go of any job site a resident claimed before job seeking was turned off for settlements. */
    static boolean dropJobSites(Villager villager) {
        var brain = villager.getBrain();
        boolean held = brain.hasMemoryValue(MemoryModuleType.JOB_SITE) || brain.hasMemoryValue(MemoryModuleType.POTENTIAL_JOB_SITE);
        villager.releasePoi(MemoryModuleType.JOB_SITE);
        villager.releasePoi(MemoryModuleType.POTENTIAL_JOB_SITE);
        brain.eraseMemory(MemoryModuleType.JOB_SITE);
        brain.eraseMemory(MemoryModuleType.POTENTIAL_JOB_SITE);
        return held;
    }
}
