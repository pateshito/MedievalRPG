package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.core.GlobalPos;
import net.minecraft.network.chat.Component;
import rpg.medievalrpg.village.StarterSettlement;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.schedule.Activity;
import net.minecraft.world.entity.schedule.Schedule;
import net.minecraft.world.entity.schedule.ScheduleBuilder;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.FamilySnapshot;
import rpg.medievalrpg.player.character.CharacterCatalog;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class NpcLife {
    public static final String VILLAGE = "medievalrpg:starter_village";
    static final String ROLE = "medievalrpg:village_role";
    static final String ASSIGNMENT = "medievalrpg:village_assignment";
    static final String WORK_AREA = "medievalrpg:work_area";
    static final String WORKER_BED = "medievalrpg:worker_bed";
    static final String HOUSEHOLD = "medievalrpg:household";
    static final String PARENT_A = "medievalrpg:parent_a";
    static final String PARENT_B = "medievalrpg:parent_b";
    static final String TRADE = "medievalrpg:trade";
    static final String SURNAME = "medievalrpg:surname";
    private static final String LAST_MEAL = "medievalrpg:last_meal";
    private static final long DAY = 24_000;
    private static final int FAMILY_BREAD_RESERVE = 3;
    private static final int CHILD_BEDTIME = 10_500;
    /** Residents farther than this from every player think half as often. */
    private static final double WATCHED = 48;
    private static final Schedule CHILD_SCHEDULE = new ScheduleBuilder(new Schedule())
            .changeActivityAt(0, Activity.IDLE)
            .changeActivityAt(6_000, Activity.PLAY)
            .changeActivityAt(8_500, Activity.IDLE)
            .changeActivityAt(CHILD_BEDTIME, Activity.REST)
            .build();
    private final MedievalVillagers villagers;
    private final CharacterCatalog catalog;

    public NpcLife(MedievalVillagers villagers, CharacterCatalog catalog) {
        this.villagers = villagers;
        this.catalog = catalog;
    }

    public void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Villager villager)
                || !villager.getPersistentData().contains(VILLAGE) || Siege.defender(villager)
                || MedievalVillagers.identity(villager).isEmpty()) {
            return;
        }
        var population = NpcPopulation.get(level);
        var resident = population.residents.get(villager.getUUID());
        boolean fresh = resident == null;
        if (fresh) {
            resident = register(level, population, villager, MedievalVillagers.identity(villager).orElseThrow());
        }
        age(population, resident, level.getGameTime());
        if (!resident.alive) {
            event.setCanceled(true);
            villager.discard();
        } else {
            if (resident.role.equals(NpcRoles.NEIGHBOR) && resident.work != null) {
                // Neighbours used to track the job block they had claimed; they hold no post.
                resident.work = null;
                population.setDirty();
            }
            if (NpcRoles.dropJobSites(villager) || fresh) {
                // A fresh villager's brain was built before its settlement tags existed: rebuild it without job seeking.
                villager.refreshBrain(level);
            }
            NpcRoles.sync(level, resident, villager);
            var updated = villagers.refreshLifeStage(villager, resident.identity);
            if (!updated.equals(resident.identity)) {
                resident.identity = updated;
                population.setDirty();
            }
        }
    }

    static int foundingFamily(BlockPos household) {
        return Math.floorMod(household.hashCode(), 5);
    }

    static NpcPopulation.Resident register(ServerLevel level, NpcPopulation population, Villager villager,
                                            NpcIdentity identity) {
        var tag = villager.getPersistentData();
        BlockPos village = BlockPos.of(tag.getLong(VILLAGE));
        BlockPos assignment = BlockPos.of(tag.getLong(ASSIGNMENT));
        String role = tag.getString(ROLE);
        boolean residential = role.equals("home");
        BlockPos address = residential ? assignment : village;
        var household = tag.contains(HOUSEHOLD) ? BlockPos.of(tag.getLong(HOUSEHOLD))
                : StarterSettlement.legacyHousehold(level, village, address);
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, "", true, level.getGameTime() + year());
        resident.village = village;
        resident.household = residential ? household : null;
        resident.home = residential ? assignment
                : tag.contains(WORKER_BED) ? BlockPos.of(tag.getLong(WORKER_BED)) : null;
        resident.work = residential ? null : assignment;
        resident.role = role;
        resident.trade = NpcRoles.worker(role) ? role : tag.getString(TRADE);
        var area = tag.getIntArray(WORK_AREA);
        resident.workArea = area.length == 4 ? area : null;
        var random = level.getRandom();
        if (tag.hasUUID(PARENT_A)) {
            // Nacido en la aldea: trae sus padres y el apellido del padre.
            resident.parentA = tag.getUUID(PARENT_A);
            resident.parentB = tag.hasUUID(PARENT_B) ? tag.getUUID(PARENT_B) : null;
            resident.surname = tag.contains(SURNAME) ? tag.getString(SURNAME) : fatherSurname(population, resident, random);
        } else if (!resident.adult()) {
            // Hijo de una familia fundadora: vive con su padre o su madre, que enviudó.
            var parent = population.living.stream().filter(other -> village.equals(other.village)
                    && household.equals(other.household) && other.adult() && other.partner == null).findFirst();
            if (parent.isPresent()) {
                var elder = parent.get();
                var spouse = deceasedSpouse(population, elder, random);
                var father = elder.identity.female() ? spouse : elder;
                var mother = father == elder ? spouse : elder;
                resident.parentA = father.id;
                resident.parentB = mother.id;
            }
            resident.surname = fatherSurname(population, resident, random);
        } else {
            // Adulto fundador: apellido propio de su linaje, distinto del de su cónyuge y del resto de la aldea.
            resident.surname = NpcNames.surname(random, surnamesIn(population, village));
            addAncestors(population, resident, random);
            if (residential) {
                population.living.stream().filter(other -> village.equals(other.village)
                                && household.equals(other.household) && other.adult() && other.partner == null
                                && other.identity.female() != identity.female() && agesSuit(resident, other))
                        .findFirst().ifPresent(other -> marry(population, resident, other));
            }
        }
        population.add(resident);
        if (resident.home != null) {
            villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), resident.home));
        }
        return resident;
    }

    /** Apellidos que ya lleva algún linaje de la aldea, vivos o difuntos, para que dos familias no se repitan. */
    private static Set<String> surnamesIn(NpcPopulation population, BlockPos village) {
        var taken = new HashSet<String>();
        for (var other : population.residents.values()) {
            if (village.equals(other.village)) taken.add(other.surname);
        }
        return taken;
    }

    /** Los hijos llevan el apellido del padre; si no se conoce, uno nuevo. */
    private static String fatherSurname(NpcPopulation population, NpcPopulation.Resident child, RandomSource random) {
        var father = population.residents.get(child.parentA);
        if (father != null && !father.surname.isEmpty()) return father.surname;
        return NpcNames.surname(random, surnamesIn(population, child.village));
    }

    /**
     * El cónyuge difunto de un viudo o una viuda fundadores: de su misma edad aproximada, con su propio apellido y
     * sus propios padres. Ella conserva su apellido de soltera; los hijos llevan el del padre.
     */
    private static NpcPopulation.Resident deceasedSpouse(NpcPopulation population, NpcPopulation.Resident elder,
                                                         RandomSource random) {
        var id = UUID.nameUUIDFromBytes((elder.id + "/spouse").getBytes(StandardCharsets.UTF_8));
        var existing = population.residents.get(id);
        if (existing != null) return existing;
        boolean female = !elder.identity.female();
        int years = Math.max(18, elder.identity.years() + random.nextInt(9) - 4);
        var identity = new NpcIdentity(NpcNames.firstName(female, random, Set.of()), elder.identity.race(), "reserved",
                female, years, Optional.empty());
        var spouse = new NpcPopulation.Resident(id, identity,
                NpcNames.surname(random, surnamesIn(population, elder.village)), false, 0);
        spouse.village = elder.village;
        population.add(spouse);
        addAncestors(population, spouse, random);
        return spouse;
    }

    /** Nombres de pila de los vivos de una aldea, para no repetirlos al nombrar a alguien nuevo. */
    static Set<String> namesIn(ServerLevel level, BlockPos village) {
        var names = new HashSet<String>();
        if (village == null) return names;
        for (var other : NpcPopulation.get(level).living) {
            if (village.equals(other.village)) names.add(other.identity.name());
        }
        return names;
    }

    /**
     * Los padres ya fallecidos de un adulto fundador. El padre le da el apellido; la madre lleva el suyo de soltera.
     * Le tuvieron con edades creíbles: él entre 20 y 37 años, ella entre 18 y 35.
     */
    private static void addAncestors(NpcPopulation population, NpcPopulation.Resident resident, RandomSource random) {
        var taken = surnamesIn(population, resident.village);
        taken.add(resident.surname);
        for (int index = 0; index < 2; index++) {
            var id = UUID.nameUUIDFromBytes((resident.id.toString() + "/parent/" + index).getBytes(StandardCharsets.UTF_8));
            boolean mother = index == 1;
            int age = Math.min(1000, resident.identity.years() + (mother ? 18 : 20) + random.nextInt(18));
            var identity = new NpcIdentity(NpcNames.firstName(mother, random, Set.of()), resident.identity.race(),
                    "reserved", mother, age, Optional.empty());
            String surname = mother ? NpcNames.surname(random, taken) : resident.surname;
            var ancestor = new NpcPopulation.Resident(id, identity, surname, false, 0);
            ancestor.village = resident.village;
            population.add(ancestor);
            if (mother) {
                resident.parentB = id;
            } else {
                resident.parentA = id;
            }
        }
    }

    /** Dos adultos solo se casan si no se llevan más de 12 años. */
    static boolean agesSuit(NpcPopulation.Resident a, NpcPopulation.Resident b) {
        return Math.abs(a.identity.years() - b.identity.years()) <= 12;
    }

    private static long year() {
        return DAY * NpcLifeSettings.DAYS_PER_YEAR.get();
    }

    private void age(NpcPopulation population, NpcPopulation.Resident resident, long now) {
        if (!resident.alive || now < resident.nextBirthday) {
            return;
        }
        long years = 1 + (now - resident.nextBirthday) / year();
        var old = resident.identity;
        int age = (int) Math.min(1000, old.years() + years);
        resident.nextBirthday += years * year();
        if (age != old.years()) {
            resident.identity = old.aged(age);
        }
        var race = catalog.races().get(old.race());
        if (NpcLifeSettings.NATURAL_DEATH.get() && race != null && !Townsfolk.owned(resident.village)
                && age >= race.lifeExpectancy() + Math.floorMod(resident.id.hashCode(), 11)) {
            population.died(resident);
        }
        population.setDirty();
    }

    /** Keeps workers inside their building, overriding vanilla wandering, gossip and meeting points. */
    public void onVillagerTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager villager) || villager.tickCount % 5 != 0
                || !(villager.level() instanceof ServerLevel level) || !villager.getPersistentData().contains(ROLE)) {
            return;
        }
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        if (resident != null) resident.leashed = false;
        if (resident != null && (Townsfolk.busy(resident.id) || resident.alive && recover(level, resident, villager))) return;
        if (resident != null && resident.alive && takeShelter(level, resident, villager)) return;
        if (resident != null && resident.alive && resident.adult() && !NpcSocial.talking(villager)) {
            if (NpcLogistics.carry(level, resident, villager)) return;
            var leader = NpcErrands.escortLeader(level, villager.getUUID());
            if (leader != null) {
                NpcErrands.follow(villager, leader);
                return;
            }
            NpcRoutine.applySchedule(level, resident, villager);
            resident.leashed = true;
            if (!NpcWork.confine(level, resident, villager)) {
                NpcRoutine.keepNearHome(resident, villager, level.getDayTime());
            }
        }
    }

    /**
     * Cancels a walk out of the building of a worker or away from the home of a neighbour before its path is worked out.
     * It is the same rule {@link #onVillagerTick} keeps every few ticks: by then the path, often the longest there is
     * in the village, had been paid for and was thrown away.
     */
    public static boolean strays(ServerLevel level, Villager villager) {
        if (!villager.getPersistentData().contains(ROLE)) return false;
        // A guard takes the robot on the round, not on the idle walks of a villager.
        if (GuardRobots.ridden(villager) != null && !NpcSocial.talking(villager)) return true;
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        if (resident == null || !resident.alive || !resident.leashed || !resident.adult() || NpcSocial.talking(villager)) return false;
        return NpcWork.strays(level, resident, villager) || NpcRoutine.strays(resident, villager, level.getDayTime());
    }

    /** Whether a resident is far enough from every player, and calm enough, to think every other tick. */
    public static boolean drowsy(ServerLevel level, Villager villager) {
        if (!villager.getPersistentData().contains(ROLE) || villager.getPersistentData().getString(ROLE).equals("barracks")
                || level.hasNearbyAlivePlayer(villager.getX(), villager.getY(), villager.getZ(), WATCHED)) {
            return false;
        }
        var brain = villager.getBrain();
        return !brain.isActive(Activity.PANIC) && !brain.isActive(Activity.HIDE) && !brain.isActive(Activity.RAID)
                && !brain.isActive(Activity.PRE_RAID) && !brain.hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE);
    }

    public void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) {
            return;
        }
        var population = NpcPopulation.get(level);
        if (level.getGameTime() % 200 == 0) {
            NpcRoles.fillVacancies(population);
            if (level.getGameTime() % 1_200 == 0) NpcWork.lodgeWorkers(level, population);
            NpcGuards.recruit(level, population, this::spawnGuard);
            for (var post : NpcRoles.missingInstructors(population)) {
                if (!Conquest.fallen(level, post.village())) spawnInstructor(level, post);
            }
        }
        if (level.getGameTime() % 100 == 0) NpcDaily.maybeLunch(level, population);
        int budget = Math.min(8, population.living.size());
        for (int index = 0; index < budget && !population.living.isEmpty(); index++) {
            population.cursor %= population.living.size();
            var resident = population.living.get(population.cursor);
            age(population, resident, level.getGameTime());
            if (resident.alive) {
                population.cursor++;
            }
            if (!(level.getEntity(resident.id) instanceof Villager villager)) {
                continue;
            }
            if (!resident.alive) {
                villager.discard();
                continue;
            }
            var updated = villagers.refreshLifeStage(villager, resident.identity);
            if (!updated.equals(resident.identity)) {
                resident.identity = updated;
                population.setDirty();
            }
            NpcRoles.sync(level, resident, villager);
            if (level.getNearestPlayer(villager, 32) != null) {
                socialize(level, population, resident, villager);
                routine(level, population, resident, villager);
                familyTick(level, population, resident, villager);
            } else if ((level.getGameTime() / 20 + resident.id.hashCode()) % 4 == 0) {
                routine(level, population, resident, villager);
            }
        }
    }

    /** Gives a village generated before instructors existed its class instructor, next to the guild station. */
    boolean spawnInstructor(ServerLevel level, NpcRoles.Post post) {
        if (!level.hasChunkAt(post.work())) return false;
        for (var position : BlockPos.withinManhattan(post.work(), 3, 1, 3)) {
            if (!level.hasChunkAt(position) || !level.getBlockState(position).isAir()
                    || !level.getBlockState(position.above()).isAir()
                    || !level.getBlockState(position.below()).isFaceSturdy(level, position.below(), net.minecraft.core.Direction.UP)) {
                continue;
            }
            if (villagers.spawnResident(level, position.immutable(), post.village(), post.work(), NpcRoles.INSTRUCTOR, null,
                    0, NpcRoles.profession(NpcRoles.INSTRUCTOR), post.workArea(), null,
                    rpg.medievalrpg.village.Settlements.raceOf(level, post.village()))) {
                return true;
            }
        }
        return false;
    }

    /** One more guard for a village, next to their post. */
    private boolean spawnGuard(ServerLevel level, NpcGuards.Garrison garrison) {
        for (var position : BlockPos.withinManhattan(garrison.work(), 5, 2, 5)) {
            if (!level.getBlockState(position).isAir() || !level.getBlockState(position.above()).isAir()
                    || !level.getBlockState(position.below()).isFaceSturdy(level, position.below(), net.minecraft.core.Direction.UP)) {
                continue;
            }
            if (villagers.spawnResident(level, position.immutable(), garrison.village(), garrison.work(), "barracks", null, 0,
                    NpcRoles.profession("barracks"), garrison.workArea(), null, garrison.race())) {
                return true;
            }
        }
        return false;
    }

    /** Whether the villager is a settlement's class instructor. */
    public static boolean instructor(Villager villager) {
        return !villager.isBaby() && NpcRoles.INSTRUCTOR.equals(villager.getPersistentData().getString(ROLE));
    }

    /**
     * During an alert every resident but the guards and anyone on an escort runs home and stays there; without a home it
     * goes to the village centre. Returns whether the resident is sheltering.
     */
    static boolean takeShelter(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        if (resident.role.equals("barracks") || !NpcGuards.alerted(level, resident.village)
                || NpcErrands.escortLeader(level, resident.id) != null || villager.isSleeping() || villager.isPassenger()) {
            return false;
        }
        var shelter = resident.home != null ? resident.home : resident.village;
        var brain = villager.getBrain();
        if (villager.blockPosition().closerThan(shelter, 2.5)) {
            brain.eraseMemory(MemoryModuleType.WALK_TARGET);
        } else {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new net.minecraft.world.entity.ai.memory.WalkTarget(shelter, 0.7F, 1));
        }
        return true;
    }

    /** The wounded of a player's village keep to their bed. */
    private static boolean recover(ServerLevel level, NpcPopulation.Resident resident, Villager villager) {
        if (!Townsfolk.resting(level, resident.id)) return false;
        var bed = resident.home != null ? resident.home : resident.village;
        if (villager.isSleeping()) return true;
        if (!villager.blockPosition().closerThan(bed, 2.5)) villager.getBrain().setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(bed, 0.4F, 1));
        else if (level.getBlockState(bed).getBlock() instanceof BedBlock && !level.getBlockState(bed).getValue(BedBlock.OCCUPIED)) villager.startSleeping(bed);
        return true;
    }

    private static void routine(ServerLevel level, NpcPopulation population, NpcPopulation.Resident resident, Villager villager) {
        if (Townsfolk.busy(resident.id) || Townsfolk.resting(level, resident.id) || resident.role.equals("barracks") || NpcErrands.escortLeader(level, resident.id) != null
                || NpcGuards.alerted(level, resident.village) || NpcLogistics.onTrip(resident.id)) return;
        var brain = villager.getBrain();
        if (!resident.adult() && brain.getSchedule() != CHILD_SCHEDULE) {
            brain.setSchedule(CHILD_SCHEDULE);
            brain.updateActivityFromSchedule(level.getDayTime(), level.getGameTime());
        } else if (resident.adult() && brain.getSchedule() != NpcRoutine.ADULT_SCHEDULE) {
            brain.setSchedule(NpcRoutine.ADULT_SCHEDULE);
            brain.updateActivityFromSchedule(level.getDayTime(), level.getGameTime());
        }
        if (brain.isActive(Activity.PANIC) || brain.isActive(Activity.HIDE)
                || brain.isActive(Activity.RAID) || brain.isActive(Activity.PRE_RAID)
                || brain.hasMemoryValue(MemoryModuleType.NEAREST_HOSTILE)) {
            return;
        }
        if (resident.home != null && level.hasChunkAt(resident.home)
                && level.getBlockState(resident.home).getBlock() instanceof BedBlock) {
            var home = GlobalPos.of(level.dimension(), resident.home);
            if (brain.getMemory(MemoryModuleType.HOME).filter(home::equals).isEmpty()) {
                brain.setMemory(MemoryModuleType.HOME, home);
            }
        }
        if (villager.isSleeping()) return;
        long dayTime = Math.floorMod(level.getDayTime(), DAY);
        long time = Math.floorMod(dayTime + Math.floorMod(resident.id.hashCode(), 900)
                + (resident.identity.trait().equals("patient") ? 400 : 0), DAY);
        if (dayTime >= 1_000 && dayTime < 2_300) {
            breakfast(level, villager);
        }
        BlockPos target;
        int near = 2;
        String errand = NpcRoutine.errand(resident, level.getDayTime());
        if (level.isThundering() || brain.isActive(Activity.REST) || time >= (resident.adult() ? 12_000 : CHILD_BEDTIME)) {
            target = resident.home != null ? resident.home : resident.village;
        } else if (resident.adult() && resident.work != null && time >= 2_000 && time < 9_500) {
            target = NpcWork.work(level, resident, villager);
        } else if ((NpcDaily.feast(level.getDayTime()) || Festival.on(level, resident.village)) && !NpcWork.confined(resident)) {
            target = Townsfolk.middle(level, resident.village);
            near = Festival.on(level, resident.village) ? 9 : 5;
        } else if (!resident.adult() && time >= 2_000 && time < 6_000) {
            target = destination(population, resident, "guild");
            NpcDaily.lesson(level, population, resident, villager);
        } else if (!resident.adult() && time < 8_500 && brain.isActive(Activity.PLAY)) {
            // Let vanilla seek and play with other children.
            return;
        } else if (errand != null) {
            target = destination(population, resident, errand);
        } else if (!resident.adult() && time >= 8_500) {
            target = familyVisit(level, population, resident);
        } else if (resident.adult() && resident.home != null) {
            // Neighbours spend the day in and around their house.
            target = resident.home;
            near = NpcRoutine.HOME_NEAR;
        } else {
            target = Townsfolk.middle(level, resident.village);
        }
        if (NpcWork.confined(resident) && !NpcWork.allowed(level, resident, target)) {
            // Workers live at their workplace: off-hours and evenings are spent inside the building too.
            target = resident.work;
        }
        walkTo(level, villager, brain, target, near);
    }

    private static void walkTo(ServerLevel level, Villager villager, net.minecraft.world.entity.ai.Brain<Villager> brain,
                               BlockPos target, int near) {
        if (level.hasChunkAt(target) && target.distSqr(villager.blockPosition()) > near * near
                && brain.getMemory(MemoryModuleType.WALK_TARGET)
                        .filter(walk -> walk.getTarget().currentBlockPosition().equals(target)).isEmpty()) {
            brain.setMemory(MemoryModuleType.WALK_TARGET, new WalkTarget(target, 0.5F, brain.isActive(Activity.REST) ? 1 : 2));
        }
    }

    private static BlockPos familyVisit(ServerLevel level, NpcPopulation population, NpcPopulation.Resident child) {
        for (var id : new UUID[]{child.parentA, child.parentB}) {
            var parent = population.residents.get(id);
            if (parent != null && parent.alive && level.getEntity(id) instanceof Villager relative) {
                return relative.blockPosition();
            }
        }
        return child.home != null ? child.home : child.village;
    }

    private static void breakfast(ServerLevel level, Villager villager) {
        var tag = villager.getPersistentData();
        if (villager.getHealth() >= villager.getMaxHealth() || villager.getInventory().countItem(Items.BREAD) <= FAMILY_BREAD_RESERVE
                || tag.contains(LAST_MEAL) && level.getGameTime() - tag.getLong(LAST_MEAL) < DAY) return;
        takeBread(villager, 1);
        villager.heal(3);
        tag.putLong(LAST_MEAL, level.getGameTime());
    }

    private static void socialize(ServerLevel level, NpcPopulation population, NpcPopulation.Resident resident,
                                  Villager villager) {
        long time = Math.floorMod(level.getDayTime(), DAY);
        if (time < 10_000 || time >= 12_000 || resident.identity.trait().equals("reserved")
                || Math.floorMod(level.getGameTime() / 20 + resident.id.hashCode(), 11) != 0) {
            return;
        }
        long day = level.getDayTime() / DAY;
        for (var neighbor : level.getEntitiesOfClass(Villager.class, villager.getBoundingBox().inflate(4),
                other -> other != villager && MedievalVillagers.isSettlementResident(other))) {
            var friend = population.residents.get(neighbor.getUUID());
            if (friend == null || !resident.village.equals(friend.village)) continue;
            // Residents keep to their family; an outsider is only an acquaintance on the odd day.
            int amount = family(resident, friend) ? 2 : acquainted(resident.id, friend.id, day) ? 1 : 0;
            if (amount > 0) {
                changeRelation(population, resident, friend.id, amount, DAY, level.getGameTime());
                changeRelation(population, friend, resident.id, amount, DAY, level.getGameTime());
                break;
            }
        }
    }

    /** Partners, parents, children, siblings and members of one household. */
    static boolean family(NpcPopulation.Resident a, NpcPopulation.Resident b) {
        return a.id.equals(b.partner) || b.id.equals(a.partner)
                || a.id.equals(b.parentA) || a.id.equals(b.parentB) || b.id.equals(a.parentA) || b.id.equals(a.parentB)
                || sharesParent(a, b) || a.household != null && a.household.equals(b.household);
    }

    /** One pair of non-relatives in eight gets on with each other on a given day. */
    static boolean acquainted(UUID a, UUID b, long day) {
        long pair = (a.getMostSignificantBits() ^ a.getLeastSignificantBits()) + (b.getMostSignificantBits() ^ b.getLeastSignificantBits());
        long mixed = (pair ^ day * 0x9E3779B97F4A7C15L) * 0xBF58476D1CE4E5B9L;
        return Math.floorMod(mixed ^ (mixed >>> 31), 8) == 0;
    }

    /** Vanilla gossip between settlement residents: always in the family, rarely with anyone else. */
    public static boolean mayGossip(ServerLevel level, Villager speaker, Villager listener) {
        if (!MedievalVillagers.isSettlementResident(speaker) || !MedievalVillagers.isSettlementResident(listener)) return true;
        var population = NpcPopulation.get(level);
        var a = population.residents.get(speaker.getUUID());
        var b = population.residents.get(listener.getUUID());
        return a == null || b == null || family(a, b) || acquainted(a.id, b.id, level.getDayTime() / DAY);
    }

    private static BlockPos destination(NpcPopulation population, NpcPopulation.Resident resident, String role) {
        return population.living.stream().filter(other -> other.role.equals(role)
                && resident.village.equals(other.village) && other.work != null).map(other -> other.work)
                .findFirst().orElse(resident.village);
    }

    private void familyTick(ServerLevel level, NpcPopulation population, NpcPopulation.Resident resident, Villager villager) {
        long now = level.getGameTime();
        if (!resident.adult() || resident.nextBirth > now || !householder(resident) && !NpcRoles.worker(resident.role)) {
            return;
        }
        resident.nextBirth = now + DAY;
        population.setDirty();
        if (resident.partner == null) {
            for (var other : population.living) {
                if (other != resident && other.partner == null && resident.identity.female() != other.identity.female()
                        && mayMarry(resident, other) && !related(population, resident, other)) {
                    marry(population, resident, other);
                    break;
                }
            }
            return;
        }
        var partner = population.residents.get(resident.partner);
        // Children are born in the neighbour's house; a couple of neighbours counts births on the woman's turn.
        if (partner == null || !partner.alive || !householder(resident)
                || householder(partner) && !resident.identity.female()) {
            return;
        }
        var mother = resident.identity.female() ? resident : partner;
        var father = mother == resident ? partner : resident;
        // A worker partner stays in its building, so only a neighbour partner has to be at home with bread.
        Villager other = null;
        if (householder(partner)) {
            if (!(level.getEntity(partner.id) instanceof Villager found) || villager.distanceToSqr(found) > 64 || !hasBread(found)) {
                return;
            }
            other = found;
        }
        if (!NpcLifeSettings.BIRTHS.get() || Townsfolk.full(resident.village) || mother.identity.years() > 42
                || population.living.size() >= NpcLifeSettings.POPULATION_LIMIT.get() || !hasBread(villager)) {
            return;
        }
        var reserved = new HashSet<BlockPos>();
        for (var member : population.living) {
            if (member.home != null) reserved.add(member.home);
        }
        for (var position : BlockPos.withinManhattan(resident.home, 4, 1, 4)) {
            if (!level.hasChunkAt(position) || reserved.contains(position)) continue;
            var state = level.getBlockState(position);
            if (!(state.getBlock() instanceof BedBlock) || state.getValue(BedBlock.PART) != BedPart.HEAD) continue;
            if (villagers.spawnChild(level, position.immutable(), resident, mother, father,
                    NpcRoles.inheritedTrade(mother, father))) {
                takeBread(villager, FAMILY_BREAD_RESERVE);
                if (other != null) takeBread(other, FAMILY_BREAD_RESERVE);
                resident.nextBirth = now + DAY * NpcLifeSettings.BIRTH_COOLDOWN_DAYS.get();
                population.setDirty();
                break;
            }
        }
    }

    /** A neighbour with a house, where its family lives. */
    static boolean householder(NpcPopulation.Resident resident) {
        return resident.role.equals(NpcRoles.NEIGHBOR) && resident.home != null && resident.household != null;
    }

    /**
     * Two adults of one village can marry when at least one has a house for the family: two neighbours, or a worker
     * and a neighbour. Two workers cannot, since neither has a house. They must live within 64 blocks of each other.
     */
    static boolean mayMarry(NpcPopulation.Resident a, NpcPopulation.Resident b) {
        if (!a.adult() || !b.adult() || !a.alive || !b.alive || !a.village.equals(b.village) || !agesSuit(a, b)) {
            return false;
        }
        boolean aHouse = householder(a), bHouse = householder(b);
        if (!(aHouse && (bHouse || NpcRoles.worker(b.role)) || bHouse && NpcRoles.worker(a.role))) return false;
        var anchorA = aHouse ? a.home : a.work;
        var anchorB = bHouse ? b.home : b.work;
        return anchorA != null && anchorB != null && anchorA.distSqr(anchorB) <= 64 * 64;
    }

    private static boolean related(NpcPopulation population, NpcPopulation.Resident a, NpcPopulation.Resident b) {
        var ancestors = new HashSet<UUID>();
        var otherAncestors = new HashSet<UUID>();
        ancestors(population, a, 3, ancestors);
        ancestors(population, b, 3, otherAncestors);
        return otherAncestors.stream().anyMatch(ancestors::contains);
    }

    private static void ancestors(NpcPopulation population, NpcPopulation.Resident member, int depth, HashSet<UUID> ids) {
        if (member == null || !ids.add(member.id) || depth == 0) return;
        ancestors(population, population.residents.get(member.parentA), depth - 1, ids);
        ancestors(population, population.residents.get(member.parentB), depth - 1, ids);
    }

    /** Casa a dos habitantes. Cada cónyuge conserva su apellido; los hijos llevarán el del padre. */
    static void marry(NpcPopulation population, NpcPopulation.Resident a, NpcPopulation.Resident b) {
        a.partner = b.id;
        b.partner = a.id;
        population.setDirty();
    }

    private static boolean hasBread(Villager villager) {
        return villager.getInventory().countItem(Items.BREAD) >= FAMILY_BREAD_RESERVE;
    }

    private static void takeBread(Villager villager, int remaining) {
        var inventory = villager.getInventory();
        for (int i = 0; i < inventory.getContainerSize() && remaining > 0; i++) {
            if (inventory.getItem(i).is(Items.BREAD)) {
                remaining -= inventory.removeItem(i, remaining).getCount();
            }
        }
    }

    public void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof Villager villager && villager.level() instanceof ServerLevel level) {
            var population = NpcPopulation.get(level);
            var resident = population.residents.get(villager.getUUID());
            if (resident != null && resident.present()) {
                if (event.getSource().getEntity() instanceof ServerPlayer player) {
                    NpcLaw.crime(level, player, resident.village, NpcLaw.MURDER, "murder");
                }
                population.died(resident);
            }
        }
    }

    public void onDamage(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Villager villager) || !(villager.level() instanceof ServerLevel level)
                || event.getNewDamage() <= 0) {
            return;
        }
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            changeRelation(level, villager, player, -8, 20);
            if (resident != null && resident.present() && villager.isAlive()) {
                NpcLaw.crime(level, player, resident.village, NpcLaw.ASSAULT, "assault");
            }
        } else if (resident != null && resident.present() && event.getSource().getEntity() instanceof net.minecraft.world.entity.monster.Enemy
                && event.getSource().getEntity() instanceof net.minecraft.world.entity.LivingEntity attacker) {
            NpcGuards.alert(level, resident.village, attacker);
        }
    }

    static void changeRelation(ServerLevel level, Villager villager, ServerPlayer player, int amount, int cooldown) {
        var population = NpcPopulation.get(level);
        var resident = population.residents.get(villager.getUUID());
        if (resident == null) return;
        changeRelation(population, resident, player.getUUID(), amount, cooldown, level.getGameTime(),
                NpcSocial.disposition(villager, player.getUUID()));
    }

    private static void changeRelation(NpcPopulation population, NpcPopulation.Resident resident, UUID other,
                                       int amount, long cooldown, long now) {
        changeRelation(population, resident, other, amount, cooldown, now, 0);
    }

    /** {@code initial} es la amistad de partida si aún no se conocían: la actitud innata, para un jugador. */
    private static void changeRelation(NpcPopulation population, NpcPopulation.Resident resident, UUID other,
                                       int amount, long cooldown, long now, int initial) {
        var previous = resident.relationships.get(other);
        if (previous != null && now - previous.tick() < cooldown) return;
        if (previous == null && resident.relationships.size() == 32) {
            resident.relationships.pollFirstEntry();
        }
        int score = previous == null ? initial : previous.score();
        resident.relationships.put(other, new NpcPopulation.Relation(Math.clamp(score + amount, -100, 100), now));
        population.setDirty();
    }

    /**
     * Cambia la amistad sin tocar la hora del último cambio, que marca cuándo acepta otro regalo o cuenta otro saludo:
     * charlar con un aldeano no le impide recibir pan.
     */
    static void adjustRelation(ServerLevel level, NpcPopulation.Resident resident, UUID other, int amount, int initial) {
        var previous = resident.relationships.get(other);
        if (previous == null && resident.relationships.size() == 32) {
            resident.relationships.pollFirstEntry();
        }
        int score = previous == null ? initial : previous.score();
        long tick = previous == null ? level.getGameTime() - 1_000_000L : previous.tick();
        resident.relationships.put(other, new NpcPopulation.Relation(Math.clamp(score + amount, -100, 100), tick));
        NpcPopulation.get(level).setDirty();
    }

    static int relationScore(ServerPlayer player, Villager villager) {
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        if (resident == null) return 0;
        var relation = resident.relationships.get(player.getUUID());
        return relation == null ? NpcSocial.disposition(villager, player.getUUID()) : relation.score();
    }

    static boolean offerBread(ServerPlayer player, Villager villager) {
        var population = NpcPopulation.get(player.serverLevel());
        var resident = population.residents.get(villager.getUUID());
        if (resident == null || !player.getMainHandItem().is(Items.BREAD)) return false;
        var relation = resident.relationships.get(player.getUUID());
        if (relation != null && player.serverLevel().getGameTime() - relation.tick() < 1_200) {
            player.displayClientMessage(Component.translatable("family.medievalrpg.gift_wait"), true);
            return true;
        }
        if (!villager.getInventory().addItem(new ItemStack(Items.BREAD)).isEmpty()) return false;
        if (!player.getAbilities().instabuild) player.getMainHandItem().shrink(1);
        changeRelation(player.serverLevel(), villager, player, 4, 1_200);
        player.displayClientMessage(Component.translatable("family.medievalrpg.gift", resident.identity.name()), true);
        return true;
    }

    static boolean showFamily(ServerPlayer player, Villager villager) {
        var population = NpcPopulation.get(player.serverLevel());
        var member = population.residents.get(villager.getUUID());
        if (member == null) return false;
        var rows = new ArrayList<FamilySnapshot.Entry>();
        addEntry(rows, member, "self");
        addEntry(rows, population.residents.get(member.partner), "partner");
        for (var parentId : new UUID[]{member.parentA, member.parentB}) {
            var parent = population.residents.get(parentId);
            if (parent != null) {
                addEntry(rows, parent, "parent");
                addEntry(rows, population.residents.get(parent.parentA), "grandparent");
                addEntry(rows, population.residents.get(parent.parentB), "grandparent");
            }
        }
        for (var relative : population.residents.values()) {
            if (relative == member || rows.size() >= 32) continue;
            if (member.id.equals(relative.parentA) || member.id.equals(relative.parentB)) {
                addEntry(rows, relative, "child");
            } else if (sharesParent(member, relative)) {
                addEntry(rows, relative, "sibling");
            }
        }
        PacketDistributor.sendToPlayer(player, new FamilySnapshot(rows));
        return true;
    }

    static boolean sharesParent(NpcPopulation.Resident a, NpcPopulation.Resident b) {
        return a.parentA != null && (a.parentA.equals(b.parentA) || a.parentA.equals(b.parentB))
                || a.parentB != null && (a.parentB.equals(b.parentA) || a.parentB.equals(b.parentB));
    }

    private static void addEntry(List<FamilySnapshot.Entry> rows, NpcPopulation.Resident member, String relationship) {
        if (member != null) {
            rows.add(new FamilySnapshot.Entry(member.identity.name() + " " + member.surname,
                    relationship, member.identity.years(), member.alive));
        }
    }
}
