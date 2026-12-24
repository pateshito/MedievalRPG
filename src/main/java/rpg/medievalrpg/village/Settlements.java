package rpg.medievalrpg.village;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;
import rpg.medievalrpg.player.character.Side;

import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * Every village the mod has built in the overworld ({@code medievalrpg_settlements}), the state of the starting
 * village of each race and the world cells already looked at for villages. The single starting village of earlier
 * versions ({@link StarterVillageData}) is taken in once as the human starting village, keeping its mixed residents.
 */
public final class Settlements extends SavedData {
    private static final Factory<Settlements> FACTORY = new Factory<>(Settlements::new, Settlements::load);

    /** Progress of the starting village of a race. */
    public enum StarterState { PREPARING, FAILED }

    private final Map<BlockPos, Settlement> byCenter = new LinkedHashMap<>();
    private final Map<ResourceLocation, StarterState> starters = new HashMap<>();
    private final Set<Long> cells = new HashSet<>();
    private boolean legacyChecked;
    /** Centre and ground level of the capital from the moment its building starts. */
    private BlockPos capitalSite;
    private boolean capitalFailed;
    /** Whether the land of the dark capital was made before there was such a thing. */
    private boolean darkFailed;

    public static Settlements get(ServerLevel level) {
        var overworld = level.getServer().overworld();
        var data = overworld.getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_settlements");
        if (!data.legacyChecked) data.importLegacy(overworld);
        return data;
    }

    private void importLegacy(ServerLevel overworld) {
        legacyChecked = true;
        var legacy = StarterVillageData.get(overworld);
        var plaza = legacy.settlementSpawn().orElse(null);
        if (plaza != null && !byCenter.containsKey(plaza)) {
            var settlement = new Settlement(plaza, Culture.HUMAN, Culture.Habitat.TOWNS, true, true);
            settlement.radius = legacy.radius();
            settlement.below = 12;
            settlement.above = 24;
            settlement.landmarks = legacy.landmarks();
            settlement.patrol = legacy.patrol();
            byCenter.put(plaza, settlement);
        }
        if (legacy.preparing() && plaza == null) starters.put(Culture.HUMAN, StarterState.PREPARING);
        setDirty();
    }

    public Collection<Settlement> all() {
        return byCenter.values();
    }

    public Optional<Settlement> at(BlockPos center) {
        return Optional.ofNullable(byCenter.get(center));
    }

    /** The village whose district holds {@code pos}. */
    public Optional<Settlement> containing(BlockPos pos) {
        for (var settlement : byCenter.values()) {
            if (settlement.contains(pos)) return Optional.of(settlement);
        }
        return Optional.empty();
    }

    /** The race of the village centred at {@code village}; null for the capitals and the legacy village, all mixed, or an unknown one. */
    public static ResourceLocation raceOf(ServerLevel level, BlockPos village) {
        return get(level).at(village).filter(settlement -> !settlement.legacy() && !settlement.great()).map(settlement -> settlement.race)
                .orElse(null);
    }

    /** The starting village of {@code race}, once built. */
    public Optional<Settlement> starter(ResourceLocation race) {
        return byCenter.values().stream().filter(settlement -> settlement.starter && settlement.race.equals(race))
                .findFirst();
    }

    public Optional<Settlement> capital() {
        return capitalSite == null ? Optional.empty() : byCenter.values().stream().filter(Settlement::capital).findFirst();
    }

    /** The capital of the Legion, once somebody has come near it. */
    public Optional<Settlement> dark() {
        return byCenter.values().stream().filter(Settlement::dark).findFirst();
    }

    /** The capital of those who fight for {@code side}. */
    public Optional<Settlement> capital(Side side) {
        return side == Side.EVIL ? dark() : capital();
    }

    boolean darkFailed() {
        return darkFailed;
    }

    void darkFailed(boolean failed) {
        darkFailed = failed;
        setDirty();
    }

    BlockPos capitalSite() {
        return capitalSite;
    }

    void capitalSite(BlockPos site) {
        capitalSite = site;
        capitalFailed = false;
        setDirty();
    }

    boolean capitalFailed() {
        return capitalFailed;
    }

    void capitalFailed(boolean failed) {
        capitalFailed = failed;
        setDirty();
    }

    /** Whether a village at {@code x, z} would crowd the capital, standing or still being built. */
    boolean nearCapital(int x, int z) {
        return capitalSite != null && Math.hypot(capitalSite.getX() - x, capitalSite.getZ() - z) < Capital.GAP;
    }

    public Optional<StarterState> starterState(ResourceLocation race) {
        return Optional.ofNullable(starters.get(race));
    }

    void setStarterState(ResourceLocation race, StarterState state) {
        if (state == null) starters.remove(race);
        else starters.put(race, state);
        setDirty();
    }

    void add(Settlement settlement) {
        byCenter.put(settlement.center, settlement);
        if (settlement.starter) starters.remove(settlement.race);
        setDirty();
    }

    /** Whether world cell {@code cell} was already looked at (and built or given up). */
    boolean visited(long cell) {
        return cells.contains(cell);
    }

    void visit(long cell) {
        if (cells.add(cell)) setDirty();
    }

    /** The nearest village to {@code pos} other than the one centred at {@code except}. */
    public Optional<Settlement> nearest(BlockPos pos, BlockPos except) {
        Settlement best = null;
        double bestDistance = Double.MAX_VALUE;
        for (var settlement : byCenter.values()) {
            if (settlement.center.equals(except)) continue;
            double distance = settlement.center.distSqr(pos);
            if (distance < bestDistance) {
                bestDistance = distance;
                best = settlement;
            }
        }
        return Optional.ofNullable(best);
    }

    static Settlements load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new Settlements();
        for (var element : tag.getList("settlements", Tag.TAG_COMPOUND)) {
            var settlement = Settlement.load((CompoundTag) element);
            if (settlement != null) data.byCenter.put(settlement.center, settlement);
        }
        var states = tag.getCompound("starters");
        for (var key : states.getAllKeys()) {
            var race = ResourceLocation.tryParse(key);
            if (race == null) continue;
            for (var state : StarterState.values()) {
                if (state.name().equals(states.getString(key))) data.starters.put(race, state);
            }
        }
        for (long cell : tag.getLongArray("cells")) data.cells.add(cell);
        if (tag.contains("capital_site", Tag.TAG_LONG)) data.capitalSite = BlockPos.of(tag.getLong("capital_site"));
        data.capitalFailed = tag.getBoolean("capital_failed");
        data.darkFailed = tag.getBoolean("dark_failed");
        data.legacyChecked = tag.getBoolean("legacy_checked");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var list = new ListTag();
        byCenter.values().forEach(settlement -> list.add(settlement.save()));
        tag.put("settlements", list);
        var states = new CompoundTag();
        starters.forEach((race, state) -> states.putString(race.toString(), state.name()));
        tag.put("starters", states);
        tag.putLongArray("cells", cells.stream().mapToLong(Long::longValue).toArray());
        if (capitalSite != null) tag.putLong("capital_site", capitalSite.asLong());
        tag.putBoolean("capital_failed", capitalFailed);
        tag.putBoolean("dark_failed", darkFailed);
        tag.putBoolean("legacy_checked", legacyChecked);
        return tag;
    }
}
