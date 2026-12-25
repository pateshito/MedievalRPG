package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The neighbours of the villages the players found, for {@link rpg.medievalrpg.hold}: they are residents like those of
 * any other village, but it is their village that houses them and gives them work, and nobody dies there: whoever falls
 * is wounded and rests at home.
 */
public final class Townsfolk {
    /** On a traveller who has not settled anywhere: the centre of the village they are going to. */
    private static final String GUEST = "medievalrpg:guest_of";
    /** The villages of the players that are in the world, with how many more they have room for. */
    private static final Map<Long, Integer> OWN = new HashMap<>();
    /** Who is wounded, until when. */
    private static final Map<UUID, Long> RESTING = new HashMap<>();
    /** Those who do something else than live there: they follow somebody, or build. */
    private static final Map<UUID, Boolean> BUSY = new HashMap<>();

    private Townsfolk() {}

    /** {@code role} is empty of a trade for whoever has none, {@code home} the bed and {@code work} the place they have. */
    public record Neighbour(UUID id, NpcIdentity identity, String surname, String role, String trade, @Nullable BlockPos home, @Nullable BlockPos work, @Nullable UUID partner) {
        public boolean adult() {
            return identity.years() >= 18;
        }

        public boolean works() {
            return !role.equals(NpcRoles.NEIGHBOR);
        }

        public String name() {
            return surname.isEmpty() ? identity.name() : identity.name() + " " + surname;
        }
    }

    // ---- which villages are theirs

    public static void own(BlockPos village, int room) {
        OWN.put(village.asLong(), room);
    }

    public static void disown(BlockPos village) {
        OWN.remove(village.asLong());
    }

    public static boolean owned(@Nullable BlockPos village) {
        return village != null && !OWN.isEmpty() && OWN.containsKey(village.asLong());
    }

    /** Where the people of {@code village} gather. */
    static BlockPos middle(ServerLevel level, BlockPos village) {
        return owned(village) ? rpg.medievalrpg.village.Settlements.get(level).at(village).map(rpg.medievalrpg.village.Settlement::square).orElse(village) : village;
    }

    /** Whether a village of a player has no room for one more. */
    static boolean full(BlockPos village) {
        return OWN.getOrDefault(village.asLong(), 1) <= 0;
    }

    public static void onStopped() {
        OWN.clear();
        RESTING.clear();
        BUSY.clear();
    }

    // ---- who lives there

    public static List<Neighbour> of(ServerLevel level, BlockPos village) {
        var all = new ArrayList<Neighbour>();
        for (var one : NpcPopulation.get(level).living) if (one.village.equals(village)) all.add(neighbour(one));
        return all;
    }

    @Nullable
    public static Neighbour find(ServerLevel level, UUID id) {
        var one = NpcPopulation.get(level).residents.get(id);
        return one == null || !one.present() ? null : neighbour(one);
    }

    private static Neighbour neighbour(NpcPopulation.Resident one) {
        return new Neighbour(one.id, one.identity, one.surname, one.role, one.trade, one.home, one.work, one.partner);
    }

    /** {@code one}, who has settled nowhere, stays to live in {@code village} and sleeps in {@code bed}; those of one {@code house} are a family. */
    public static void welcome(ServerLevel level, Villager one, BlockPos village, BlockPos bed, BlockPos house) {
        var tag = one.getPersistentData();
        tag.remove(GUEST);
        tag.putLong(NpcLife.VILLAGE, village.asLong());
        tag.putString(NpcLife.ROLE, NpcRoles.NEIGHBOR);
        tag.putLong(NpcLife.ASSIGNMENT, bed.asLong());
        tag.putLong(NpcLife.HOUSEHOLD, house.asLong());
        one.setInvulnerable(false);
        NpcLife.register(level, NpcPopulation.get(level), one, MedievalVillagers.identity(one).orElseThrow());
        one.refreshBrain(level);
        one.refreshDimensions();
        one.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
    }

    /** They take a post: what they do, where they stand, the ground of the building and, in a farm, the crops. */
    public static void employ(ServerLevel level, UUID id, String role, BlockPos work, int[] area) {
        var population = NpcPopulation.get(level);
        var one = population.residents.get(id);
        if (one == null) return;
        one.role = role;
        one.trade = role;
        one.work = work;
        one.workArea = area.clone();
        one.interior = null;
        one.cropPositions = null;
        one.capital = -1;
        population.setDirty();
        if (level.getEntity(id) instanceof Villager body) NpcRoles.sync(level, one, body);
    }

    /** They leave their post and are a neighbour like any other. */
    public static void retire(ServerLevel level, UUID id) {
        var population = NpcPopulation.get(level);
        var one = population.residents.get(id);
        if (one == null || one.role.equals(NpcRoles.NEIGHBOR)) return;
        one.role = NpcRoles.NEIGHBOR;
        one.trade = "";
        one.work = null;
        one.workArea = null;
        one.cropPositions = null;
        one.household = one.home;
        population.setDirty();
        if (level.getEntity(id) instanceof Villager body) {
            NpcRoles.sync(level, one, body);
            if (one.household != null) body.getPersistentData().putLong(NpcLife.HOUSEHOLD, one.household.asLong());
        }
    }

    /** Their bed is {@code bed} now, in the house {@code house}; null if they have none. */
    public static void house(ServerLevel level, UUID id, @Nullable BlockPos bed, @Nullable BlockPos house) {
        var population = NpcPopulation.get(level);
        var one = population.residents.get(id);
        if (one == null) return;
        one.home = bed;
        one.household = one.role.equals(NpcRoles.NEIGHBOR) ? house : null;
        population.setDirty();
        if (!(level.getEntity(id) instanceof Villager body)) return;
        if (bed == null) body.getBrain().eraseMemory(MemoryModuleType.HOME);
        else body.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), bed));
    }

    /** They live there no longer. What they were is forgotten, and whoever they were married to is alone. */
    public static void leave(ServerLevel level, UUID id) {
        var population = NpcPopulation.get(level);
        var one = population.residents.get(id);
        if (one == null) return;
        population.leave(one);
        population.residents.remove(id);
        RESTING.remove(id);
        BUSY.remove(id);
        population.setDirty();
        if (level.getEntity(id) instanceof Villager body) {
            level.sendParticles(ParticleTypes.CLOUD, body.getX(), body.getY() + 0.8, body.getZ(), 12, 0.3, 0.5, 0.3, 0.02);
            body.discard();
        }
    }

    // ---- travellers

    /** Somebody of {@code race} on their way to {@code village}, not yet in the world. */
    @Nullable
    public static Villager traveller(ServerLevel level, ResourceLocation race, BlockPos village, String calling) {
        var one = rpg.medievalrpg.Medievalrpg.villagers().createDefender(level, race);
        if (one == null) return null;
        one.getPersistentData().putLong(GUEST, village.asLong());
        one.setInvulnerable(true);
        one.setVillagerData(one.getVillagerData().setProfession(NpcRoles.profession(calling)));
        one.refreshBrain(level);
        one.refreshDimensions();
        return one;
    }

    /** The peoples that fight for {@code side}, with how often each is met on the roads. */
    public static Map<ResourceLocation, Double> peoples(rpg.medievalrpg.player.character.Side side) {
        return rpg.medievalrpg.Medievalrpg.villagers().peoples(side);
    }

    public static boolean guest(Villager one) {
        return one.getPersistentData().contains(GUEST);
    }

    /** The village a traveller goes to, or null for whoever is not one. */
    @Nullable
    public static BlockPos host(Villager one) {
        return guest(one) ? BlockPos.of(one.getPersistentData().getLong(GUEST)) : null;
    }

    /** Whether somebody of the villages of the players: a neighbour or on their way to be one. */
    static boolean theirs(Villager one) {
        if (Siege.defender(one)) return false;
        var tag = one.getPersistentData();
        return tag.contains(GUEST) || tag.contains(NpcLife.VILLAGE) && !OWN.isEmpty() && OWN.containsKey(tag.getLong(NpcLife.VILLAGE));
    }

    public static void walk(Villager one, BlockPos to, float speed, int near) {
        one.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(to, speed, near));
    }

    public static boolean talking(Villager one) {
        return NpcSocial.talking(one);
    }

    public static VillagerProfession profession(String role) {
        return NpcRoles.profession(role);
    }

    // ---- wounds

    /** They rest until {@code until}. */
    public static void rest(UUID id, long until) {
        if (until > 0) RESTING.put(id, until);
        else RESTING.remove(id);
    }

    public static boolean resting(ServerLevel level, UUID id) {
        if (RESTING.isEmpty()) return false;
        var until = RESTING.get(id);
        return until != null && level.getGameTime() < until;
    }

    /** Whether they are left to whoever has given them something else to do. */
    public static void busy(UUID id, boolean busy) {
        if (busy) BUSY.put(id, true);
        else BUSY.remove(id);
    }

    static boolean busy(UUID id) {
        return !BUSY.isEmpty() && BUSY.containsKey(id);
    }

    /** What to do with one who falls; set by the villages. */
    @FunctionalInterface
    public interface Fallen {
        void fell(ServerLevel level, BlockPos village, Villager one);
    }

    private static Fallen fallen = (level, village, one) -> {};

    public static void onFallen(Fallen handler) {
        fallen = handler;
    }

    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager one) || !(one.level() instanceof ServerLevel level) || !theirs(one)) return;
        event.setCanceled(true);
        one.setHealth(1);
        one.removeAllEffects();
        one.clearFire();
        if (!guest(one)) fallen.fell(level, BlockPos.of(one.getPersistentData().getLong(NpcLife.VILLAGE)), one);
    }

    /** Nobody strikes one who is already down. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Villager one && one.level() instanceof ServerLevel level && resting(level, one.getUUID())) event.setCanceled(true);
    }
}
