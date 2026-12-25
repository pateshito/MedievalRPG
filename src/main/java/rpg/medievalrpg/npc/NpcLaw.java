package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.level.BlockEvent;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.economy.Wallet;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Crimes against a village and what they cost. Hurting a resident, killing one or breaking what the village built
 * (doors, beds, chests, barrels, bells, workstations, banners), being caught at its locked chests or forcing the way into the tower of the capital raises the player's notoriety in that village. It fades
 * by one point a minute; at {@value #WANTED} or more the player is wanted: the guards attack on sight and no shop
 * trades. A wanted player can surrender to a guard and pay {@value #FINE_PER_POINT} copper per point to clear it.
 * Blocks a player placed in the village are theirs to break.
 */
public final class NpcLaw {
    public static final int ASSAULT = 6;
    public static final int MURDER = 50;
    public static final int VANDALISM = 4;
    public static final int TRESPASS = 5;
    /** Being caught at a locked chest of the village ({@link VillageLocks}). */
    public static final int THEFT = 6;
    public static final int WANTED = 10;
    public static final int MAX = 200;
    public static final long FINE_PER_POINT = 10;
    static final long DECAY_TICKS = 1_200;
    /** How far from a village centre a broken block counts as the village's. */
    static final int VILLAGE_RADIUS = 96;

    private NpcLaw() {}

    record Record(int points, long since) {}

    static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Map<UUID, Record>> villages = new HashMap<>();

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_law");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            var villages = tag.getCompound("villages");
            for (String key : villages.getAllKeys()) {
                long village;
                try {
                    village = Long.parseLong(key);
                } catch (NumberFormatException ignored) {
                    continue;
                }
                var players = villages.getCompound(key);
                var records = new HashMap<UUID, Record>();
                for (String id : players.getAllKeys()) {
                    try {
                        var row = players.getCompound(id);
                        records.put(UUID.fromString(id), new Record(Math.clamp(row.getInt("points"), 0, MAX),
                                row.getLong("since")));
                    } catch (IllegalArgumentException ignored) {
                        // A malformed id only forgets that record.
                    }
                }
                if (!records.isEmpty()) data.villages.put(village, records);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var villages = new CompoundTag();
            this.villages.forEach((village, records) -> {
                var players = new CompoundTag();
                records.forEach((player, record) -> {
                    var row = new CompoundTag();
                    row.putInt("points", record.points());
                    row.putLong("since", record.since());
                    players.put(player.toString(), row);
                });
                villages.put(Long.toString(village), players);
            });
            tag.put("villages", villages);
            return tag;
        }
    }

    /** The player's notoriety in {@code village} now, after fading. */
    public static int notoriety(ServerLevel level, BlockPos village, UUID player) {
        var records = Data.get(level).villages.get(village.asLong());
        var record = records == null ? null : records.get(player);
        if (record == null) return 0;
        long faded = Math.max(0, level.getGameTime() - record.since()) / DECAY_TICKS;
        return (int) Math.max(0, record.points() - faded);
    }

    /** Whether the village fights for the other side: there is no law between them, only war. */
    public static boolean war(ServerLevel level, BlockPos village, ServerPlayer player) {
        return rpg.medievalrpg.village.Settlements.get(level).at(village).filter(found -> found.side() != rpg.medievalrpg.player.character.Sides.of(player)).isPresent()
                || Siege.attacks(village, player) || War.attacks(village, player);
    }

    public static boolean wanted(ServerLevel level, BlockPos village, ServerPlayer player) {
        if (player.isCreative() || player.isSpectator()) return false;
        return war(level, village, player) || notoriety(level, village, player.getUUID()) >= WANTED;
    }

    public static boolean guard(net.minecraft.world.entity.npc.Villager villager) {
        return villager.getPersistentData().getString(NpcLife.ROLE).equals("barracks");
    }

    /** Adds a crime to the player's record in {@code village}, tells the player and calls the guards if wanted. */
    public static void crime(ServerLevel level, ServerPlayer player, BlockPos village, int points, String kind) {
        if (player instanceof FakePlayer || player.isCreative() || player.isSpectator() || village == null || war(level, village, player) || rpg.medievalrpg.hold.Holds.member(level, village, player.getUUID())) return;
        var data = Data.get(level);
        int next = Math.min(MAX, notoriety(level, village, player.getUUID()) + points);
        data.villages.computeIfAbsent(village.asLong(), key -> new HashMap<>())
                .put(player.getUUID(), new Record(next, level.getGameTime()));
        data.setDirty();
        boolean wanted = next >= WANTED;
        player.displayClientMessage(Component.translatable("law.medievalrpg.crime." + kind, next)
                .withStyle(wanted ? ChatFormatting.RED : ChatFormatting.GOLD), false);
        if (wanted) {
            player.displayClientMessage(Component.translatable("law.medievalrpg.wanted", fine(next))
                    .withStyle(ChatFormatting.RED), false);
            NpcGuards.alert(level, village, player);
        }
    }

    public static long fine(int points) {
        return Math.min(Currency.MAX_BALANCE, points * FINE_PER_POINT);
    }

    /** A wanted player surrenders to a guard of {@code village}: pays the fine and the record is cleared. */
    public static boolean surrender(ServerLevel level, ServerPlayer player, BlockPos village) {
        int points = notoriety(level, village, player.getUUID());
        if (points < WANTED) return false;
        long fine = fine(points);
        if (!Wallet.pay(player, fine, List.of())) {
            player.displayClientMessage(Component.translatable("law.medievalrpg.cannot_pay", NpcErrands.money(fine))
                    .withStyle(ChatFormatting.RED), false);
            return true;
        }
        var data = Data.get(level);
        var records = data.villages.get(village.asLong());
        if (records != null) records.remove(player.getUUID());
        data.setDirty();
        NpcGuards.clearAlert(level, village, player.getUUID());
        player.displayClientMessage(Component.translatable("law.medievalrpg.paid", NpcErrands.money(fine))
                .withStyle(ChatFormatting.GREEN), false);
        return true;
    }

    /** Nobody in {@code village} remembers what {@code player} did there. */
    public static void forget(ServerLevel level, ServerPlayer player, BlockPos village) {
        var data = Data.get(level);
        var records = data.villages.get(village.asLong());
        if (records == null || records.remove(player.getUUID()) == null) return;
        data.setDirty();
        NpcGuards.clearAlert(level, village, player.getUUID());
    }

    // ---- what the village built

    /** Blocks whose breaking is vandalism when the village built them. */
    public static boolean protectedBlock(BlockState state) {
        return state.is(BlockTags.DOORS) || state.is(BlockTags.BEDS) || state.is(Tags.Blocks.CHESTS)
                || state.is(Tags.Blocks.BARRELS) || state.is(BlockTags.BANNERS) || state.getBlock() instanceof BellBlock
                || PoiTypes.forState(state).filter(type -> type.is(net.minecraft.tags.PoiTypeTags.ACQUIRABLE_JOB_SITE))
                .isPresent();
    }

    /** Remembers blocks of those kinds that a player places, so breaking them later is not a crime. */
    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() instanceof ServerPlayer && event.getLevel() instanceof ServerLevel level
                && protectedBlock(event.getPlacedBlock())) {
            var chunk = level.getChunkAt(event.getPos());
            chunk.getData(ModAttachments.PLAYER_BUILT).add(event.getPos().asLong());
            chunk.setUnsaved(true);
        }
    }

    /** Breaking a door, bed, chest or workstation of a village is vandalism. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getPlayer() instanceof ServerPlayer player) || !(event.getLevel() instanceof ServerLevel level)
                || level != level.getServer().overworld() || !protectedBlock(event.getState())) {
            return;
        }
        var chunk = level.getChunkAt(event.getPos());
        // In the village of a player what they have built is theirs too.
        var hold = rpg.medievalrpg.village.Settlements.get(level).containing(event.getPos()).filter(rpg.medievalrpg.village.Settlement::owned).orElse(null);
        if (chunk.getData(ModAttachments.PLAYER_BUILT).remove(event.getPos().asLong())) {
            chunk.setUnsaved(true);
            if (hold == null) return;
        }
        if (hold != null) {
            crime(level, player, hold.center, VANDALISM, "vandalism");
            return;
        }
        // The capital reaches farther than any village.
        var village = rpg.medievalrpg.village.Settlements.get(level).containing(event.getPos()).map(settlement -> settlement.center)
                .orElseGet(() -> NpcGuilds.villageNear(level, event.getPos(), VILLAGE_RADIUS));
        // What the Legion left in a village it took is not of the village.
        if (village != null && !Conquest.planted(level, village, event.getPos(), event.getState())) crime(level, player, village, VANDALISM, "vandalism");
    }
}
