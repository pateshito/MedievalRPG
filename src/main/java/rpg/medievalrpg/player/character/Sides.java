package rpg.medievalrpg.player.character;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import rpg.medievalrpg.npc.NpcLife;
import rpg.medievalrpg.player.PlayerProfile;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;

import java.util.Map;
import java.util.WeakHashMap;

/** Who stands with whom: the Crown and its villages on one side, the Legion and its capital on the other. */
public final class Sides {
    private record Known(PlayerProfile profile, Side side) {}

    /** The profile keeps the character as written in the save: its side is read once and not at every step of every soldier. */
    private static final Map<Player, Known> KNOWN = new WeakHashMap<>();

    private Sides() {}

    /** The side of {@code player}; that of the Crown for who has no character yet. */
    public static Side of(Player player) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        synchronized (KNOWN) {
            var known = KNOWN.get(player);
            if (known == null || known.profile != profile) {
                known = new Known(profile, profile.character().map(CharacterIdentity::side).orElse(Side.GOOD));
                KNOWN.put(player, known);
            }
            return known.side;
        }
    }

    public static boolean evil(Player player) {
        return of(player) == Side.EVIL;
    }

    /** The side of the village a villager lives in, or null if it is of no village of the mod. */
    public static Side of(Villager villager) {
        if (!(villager.level() instanceof ServerLevel level) || !villager.getPersistentData().contains(NpcLife.VILLAGE)) return null;
        return Settlements.get(level).at(BlockPos.of(villager.getPersistentData().getLong(NpcLife.VILLAGE))).map(Settlement::side).orElse(Side.GOOD);
    }

    /** Whether {@code entity} belongs to the Legion. */
    public static boolean legion(Entity entity) {
        return entity instanceof Renegade one && !one.free() || entity instanceof Player player && evil(player) || entity instanceof Villager villager && of(villager) == Side.EVIL;
    }

    /** Whether {@code player} and {@code villager} are at war. */
    public static boolean enemies(Player player, Villager villager) {
        var side = of(villager);
        return side != null && side != of(player);
    }
}
