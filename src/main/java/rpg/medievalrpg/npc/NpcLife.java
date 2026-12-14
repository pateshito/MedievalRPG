package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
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
import java.util.UUID;

public final class NpcLife {
    static final String VILLAGE = "medievalrpg:starter_village";
    static final String ROLE = "medievalrpg:village_role";
    static final String ASSIGNMENT = "medievalrpg:village_assignment";
    static final String WORK_AREA = "medievalrpg:work_area";
    static final String WORKER_BED = "medievalrpg:worker_bed";
    static final String HOUSEHOLD = "medievalrpg:household";
    static final String PARENT_A = "medievalrpg:parent_a";
    static final String PARENT_B = "medievalrpg:parent_b";
    private static final String LAST_MEAL = "medievalrpg:last_meal";
    private static final long DAY = 24_000;
    private static final int FAMILY_BREAD_RESERVE = 3;
    private static final int CHILD_BEDTIME = 10_500;
    private static final Schedule CHILD_SCHEDULE = new ScheduleBuilder(new Schedule())
            .changeActivityAt(0, Activity.IDLE)
            .changeActivityAt(6_000, Activity.PLAY)
            .changeActivityAt(8_500, Activity.IDLE)
            .changeActivityAt(CHILD_BEDTIME, Activity.REST)
            .build();
    private static final List<String> SURNAMES = List.of("Ashford", "Blackwood", "Briar", "Dale", "Hawthorn",
            "Oakley", "Reed", "Stone", "Thorne", "Westfall");
    private final MedievalVillagers villagers;
    private final CharacterCatalog catalog;

    public NpcLife(MedievalVillagers villagers, CharacterCatalog catalog) {
        this.villagers = villagers;
        this.catalog = catalog;
    }

    public void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Villager villager)
                || !villager.getPersistentData().contains(VILLAGE)
                || MedievalVillagers.identity(villager).isEmpty()) {
            return;
        }
        var population = NpcPopulation.get(level);
        var resident = population.residents.get(villager.getUUID());
        if (resident == null) {
            resident = register(level, population, villager, MedievalVillagers.identity(villager).orElseThrow());
        }
        age(population, resident, level.getGameTime());
        if (!resident.alive) {
            event.setCanceled(true);
            villager.discard();
        } else {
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

    private NpcPopulation.Resident register(ServerLevel level, NpcPopulation population, Villager villager,
                                            NpcIdentity identity) {
        var tag = villager.getPersistentData();
        BlockPos village = BlockPos.of(tag.getLong(VILLAGE));
        BlockPos assignment = BlockPos.of(tag.getLong(ASSIGNMENT));
        String role = tag.getString(ROLE);
        boolean residential = role.equals("home");
        BlockPos address = residential ? assignment : village;
        var household = tag.contains(HOUSEHOLD) ? BlockPos.of(tag.getLong(HOUSEHOLD))
                : StarterSettlement.legacyHousehold(level, village, address);
        String surname = SURNAMES.get(Math.floorMod((int) household.asLong(), SURNAMES.size()));
        var resident = new NpcPopulation.Resident(villager.getUUID(), identity, surname, true, level.getGameTime() + year());
        resident.village = village;
        resident.household = residential ? household : null;
        resident.home = residential ? assignment
                : tag.contains(WORKER_BED) ? BlockPos.of(tag.getLong(WORKER_BED)) : null;
        resident.work = residential ? null : assignment;
        resident.role = role;
        var area = tag.getIntArray(WORK_AREA);
        resident.workArea = area.length == 4 ? area : null;
        if (tag.hasUUID(PARENT_A)) {
            resident.parentA = tag.getUUID(PARENT_A);
            resident.parentB = tag.hasUUID(PARENT_B) ? tag.getUUID(PARENT_B) : null;
        } else if (residential) {
            var relative = population.living.stream().filter(other -> village.equals(other.village)
                    && household.equals(other.household) && other.adult() && other.partner == null).findFirst();
            if (!resident.adult() && relative.isPresent()) {
                var elder = relative.get();
                if (foundingFamily(household) == 0 && elder.parentA != null) {
                    resident.parentA = elder.parentA;
                    resident.parentB = elder.parentB;
                } else {
                    resident.parentA = elder.id;
                }
            } else if (resident.adult()) {
                addAncestors(population, resident);
                relative.filter(other -> other.identity.female() != identity.female()).ifPresent(other -> marry(population, resident, other));
            }
        }
        population.add(resident);
        if (resident.home != null) {
            villager.getBrain().setMemory(MemoryModuleType.HOME, GlobalPos.of(level.dimension(), resident.home));
        }
        return resident;
    }

    private static void addAncestors(NpcPopulation population, NpcPopulation.Resident resident) {
        int parentAge = Math.min(1000, resident.identity.years() + 22);
        for (int index = 0; index < 2; index++) {
            var id = UUID.nameUUIDFromBytes((resident.id.toString() + "/parent/" + index).getBytes(StandardCharsets.UTF_8));
            boolean mother = index == 1;
            var identity = new NpcIdentity(mother ? "Alys" : "Aldred", resident.identity.race(), "reserved",
                    mother, parentAge, Optional.empty());
            var ancestor = new NpcPopulation.Resident(id, identity, resident.surname, false, 0);
            ancestor.village = resident.village;
            population.add(ancestor);
            if (mother) {
                resident.parentB = id;
            } else {
                resident.parentA = id;
            }
        }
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
            resident.identity = new NpcIdentity(old.name(), old.race(), old.trait(), old.female(), age, old.skinUrl());
        }
        var race = catalog.races().get(old.race());
        if (NpcLifeSettings.NATURAL_DEATH.get() && race != null
                && age >= race.lifeExpectancy() + Math.floorMod(resident.id.hashCode(), 11)) {
            population.died(resident);
        }
        population.setDirty();
    }

    /** Keeps workers inside their building's plot, overriding vanilla wandering, gossip and meeting points. */
    public void onVillagerTick(net.neoforged.neoforge.event.tick.EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager villager) || villager.tickCount % 5 != 0
                || !(villager.level() instanceof ServerLevel level) || !villager.getPersistentData().contains(ROLE)) {
            return;
        }
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        if (resident != null && resident.alive && resident.adult()) {
            NpcWork.confine(resident, villager);
        }
    }

    public void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % 20 != 0) {
            return;
        }
        var population = NpcPopulation.get(level);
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
            if (resident.adult() && resident.role.equals("home")) {
                var workplace = villager.getBrain().getMemory(MemoryModuleType.JOB_SITE)
                        .filter(site -> site.dimension() == level.dimension()).map(GlobalPos::pos).orElse(null);
                if (!java.util.Objects.equals(workplace, resident.work)) {
                    resident.work = workplace;
                    population.setDirty();
                }
            }
            if (level.getNearestPlayer(villager, 32) != null) {
                socialize(level, population, resident, villager);
                routine(level, population, resident, villager);
                familyTick(level, population, resident, villager);
            } else if ((level.getGameTime() / 20 + resident.id.hashCode()) % 4 == 0) {
                routine(level, population, resident, villager);
            }
        }
    }

    private static void routine(ServerLevel level, NpcPopulation population, NpcPopulation.Resident resident, Villager villager) {
        if (resident.role.equals("barracks")) return;
        var brain = villager.getBrain();
        if (!resident.adult() && brain.getSchedule() != CHILD_SCHEDULE) {
            brain.setSchedule(CHILD_SCHEDULE);
            brain.updateActivityFromSchedule(level.getDayTime(), level.getGameTime());
        } else if (resident.adult() && brain.getSchedule() == CHILD_SCHEDULE) {
            brain.setSchedule(Schedule.VILLAGER_DEFAULT);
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
        if (level.isThundering() || brain.isActive(Activity.REST) || time >= (resident.adult() ? 12_000 : CHILD_BEDTIME)) {
            target = resident.home != null ? resident.home : resident.village;
        } else if (resident.adult() && resident.work != null && time >= 2_000 && time < 9_500) {
            target = NpcWork.work(level, resident, villager);
        } else if (!resident.adult() && time >= 2_000 && time < 6_000) {
            target = destination(population, resident, "guild");
        } else if (!resident.adult() && time < 8_500 && brain.isActive(Activity.PLAY)) {
            // Let vanilla seek and play with other children.
            return;
        } else if (resident.adult() && time >= 10_000 && resident.identity.trait().equals("curious")) {
            target = destination(population, resident, "inn");
        } else if (!resident.adult() && time >= 8_500) {
            target = familyVisit(level, population, resident);
        } else {
            target = resident.village;
        }
        if (NpcWork.confined(resident) && !NpcWork.inside(resident, target)) {
            // Workers live at their workplace: off-hours and evenings are spent inside the building too.
            target = resident.work;
        }
        walkTo(level, villager, brain, target);
    }

    private static void walkTo(ServerLevel level, Villager villager, net.minecraft.world.entity.ai.Brain<Villager> brain, BlockPos target) {
        if (level.hasChunkAt(target) && target.distSqr(villager.blockPosition()) > 4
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
        for (var neighbor : level.getEntitiesOfClass(Villager.class, villager.getBoundingBox().inflate(4),
                other -> other != villager && MedievalVillagers.isSettlementResident(other))) {
            var friend = population.residents.get(neighbor.getUUID());
            if (friend != null && resident.village.equals(friend.village)) {
                changeRelation(population, resident, friend.id, 2, DAY, level.getGameTime());
                changeRelation(population, friend, resident.id, 2, DAY, level.getGameTime());
                break;
            }
        }
    }

    private static BlockPos destination(NpcPopulation population, NpcPopulation.Resident resident, String role) {
        return population.living.stream().filter(other -> other.role.equals(role)
                && resident.village.equals(other.village) && other.work != null).map(other -> other.work)
                .findFirst().orElse(resident.village);
    }

    private void familyTick(ServerLevel level, NpcPopulation population, NpcPopulation.Resident resident, Villager villager) {
        long now = level.getGameTime();
        if (!resident.adult() || resident.home == null || !resident.role.equals("home") || resident.nextBirth > now) {
            return;
        }
        resident.nextBirth = now + DAY;
        population.setDirty();
        if (resident.partner == null) {
            for (var other : population.living) {
                if (other != resident && other.adult() && other.home != null && other.role.equals("home") && other.partner == null
                        && resident.identity.female() != other.identity.female() && resident.village.equals(other.village)
                        && other.home.distSqr(resident.home) <= 64 * 64 && !related(population, resident, other)) {
                    marry(population, resident, other);
                    break;
                }
            }
            return;
        }
        var partner = population.residents.get(resident.partner);
        if (!NpcLifeSettings.BIRTHS.get() || !resident.identity.female() || partner == null || !partner.alive
                || resident.identity.years() > 42 || population.living.size() >= NpcLifeSettings.POPULATION_LIMIT.get()
                || !(level.getEntity(partner.id) instanceof Villager other) || villager.distanceToSqr(other) > 64
                || !hasBread(villager) || !hasBread(other)) {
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
            if (villagers.spawnChild(level, position.immutable(), resident, partner)) {
                takeBread(villager, FAMILY_BREAD_RESERVE);
                takeBread(other, FAMILY_BREAD_RESERVE);
                resident.nextBirth = now + DAY * NpcLifeSettings.BIRTH_COOLDOWN_DAYS.get();
                population.setDirty();
                break;
            }
        }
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

    private static void marry(NpcPopulation population, NpcPopulation.Resident a, NpcPopulation.Resident b) {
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
            if (resident != null && resident.alive) population.died(resident);
        }
    }

    public void onDamage(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Villager villager && villager.level() instanceof ServerLevel level
                && event.getSource().getEntity() instanceof ServerPlayer player && event.getNewDamage() > 0) {
            changeRelation(level, villager, player, -8, 20);
        }
    }

    static void changeRelation(ServerLevel level, Villager villager, ServerPlayer player, int amount, int cooldown) {
        var population = NpcPopulation.get(level);
        var resident = population.residents.get(villager.getUUID());
        if (resident == null) return;
        changeRelation(population, resident, player.getUUID(), amount, cooldown, level.getGameTime());
    }

    private static void changeRelation(NpcPopulation population, NpcPopulation.Resident resident, UUID other,
                                       int amount, long cooldown, long now) {
        var previous = resident.relationships.get(other);
        if (previous != null && now - previous.tick() < cooldown) return;
        if (previous == null && resident.relationships.size() == 32) {
            resident.relationships.pollFirstEntry();
        }
        int score = previous == null ? 0 : previous.score();
        resident.relationships.put(other, new NpcPopulation.Relation(Math.clamp(score + amount, -100, 100), now));
        population.setDirty();
    }

    static int relationScore(ServerPlayer player, Villager villager) {
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        if (resident == null) return 0;
        var relation = resident.relationships.get(player.getUUID());
        return relation == null ? 0 : relation.score();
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

    private static boolean sharesParent(NpcPopulation.Resident a, NpcPopulation.Resident b) {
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
