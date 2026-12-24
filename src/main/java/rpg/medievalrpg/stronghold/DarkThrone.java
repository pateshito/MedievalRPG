package rpg.medievalrpg.stronghold;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import rpg.medievalrpg.npc.NpcLifeSettings;

/** Who sits on the throne of the dark capital, and since when it has been empty. The king comes back some days after he is killed. */
public final class DarkThrone extends SavedData {
    private static final Factory<DarkThrone> FACTORY = new Factory<>(DarkThrone::new, DarkThrone::load);
    private static final int DAY = 24_000, NEVER = -1;
    private BlockPos seat;
    private String name = "";
    /** The game time at which he was killed last, or {@link #NEVER} while he lives. */
    private long fallen = NEVER;

    static DarkThrone get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_dark_throne");
    }

    private static DarkThrone load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new DarkThrone();
        if (tag.contains("seat")) data.seat = BlockPos.of(tag.getLong("seat"));
        data.name = tag.getString("name");
        data.fallen = tag.getLong("fallen");
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        if (seat != null) tag.putLong("seat", seat.asLong());
        tag.putString("name", name);
        tag.putLong("fallen", fallen);
        return tag;
    }

    /** Whether he is alive, so far as is known. */
    public static boolean taken(ServerLevel level) {
        return get(level).fallen == NEVER;
    }

    /** Once in a while: whoever should be on the throne at {@code seat} is, if somebody is near enough to see it. */
    public static void ensure(ServerLevel level, BlockPos seat) {
        if (!level.isPositionEntityTicking(seat) || !level.areEntitiesLoaded(ChunkPos.asLong(seat))) return;
        get(level).fill(level, seat);
    }

    void fill(ServerLevel level, BlockPos place) {
        if (!place.equals(seat)) {
            seat = place;
            setDirty();
        }
        Lord king = null;
        for (var lord : level.getEntitiesOfClass(Lord.class, new AABB(place).inflate(Lord.LEASH + 10))) {
            if (lord.kind() == LordKind.DARK_KING && lord.isAlive()) king = lord;
            // In the fortresses of older worlds the warlord of the orcs sat there.
            else if (lord.kind() == LordKind.WARLORD) lord.discard();
        }
        if (king != null) {
            if (!king.called().equals(name) || fallen != NEVER) {
                name = king.called();
                fallen = NEVER;
                setDirty();
            }
            return;
        }
        if (fallen != NEVER && level.getGameTime() - fallen < (long) NpcLifeSettings.DARK_KING_DAYS.get() * DAY) return;
        boolean back = fallen != NEVER;
        king = Strongholds.lord(LordKind.DARK_KING).create(level);
        if (king == null) return;
        king.moveTo(place.getX() + 0.5, place.getY(), place.getZ() + 0.5, 0, 0);
        king.finalizeSpawn(level, level.getCurrentDifficultyAt(place), MobSpawnType.STRUCTURE, null);
        king.nameAfter(level.random);
        if (!name.isEmpty()) king.call(name);
        king.station(place, 20);
        if (!level.addFreshEntity(king)) return;
        name = king.called();
        fallen = NEVER;
        setDirty();
        LogUtils.getLogger().info("The dark king sits on his throne at {}", place.toShortString());
        if (back) level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("entity.medievalrpg.dark_king.returns", king.getDisplayName())
                .withStyle(ChatFormatting.DARK_PURPLE), false);
    }

    /** The one who has just been killed was the one of the throne, if there is one. */
    static void fell(ServerLevel level, Lord king) {
        var data = get(level);
        if (data.seat == null || !king.hasRestriction() || king.getRestrictCenter().distSqr(data.seat) > 16) return;
        data.fallen = level.getGameTime();
        data.setDirty();
    }
}
