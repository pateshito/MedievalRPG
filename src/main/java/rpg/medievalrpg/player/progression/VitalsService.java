package rpg.medievalrpg.player.progression;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.VitalsPackets;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Keeps each player's current mana and stamina, regenerates them once per second from {@link DerivedAttributes}
 * and lets skills spend them. The server is the authority; the owner receives a snapshot when the rounded values change.
 */
public final class VitalsService {
    private static final int INTERVAL = 20;
    private final ProgressionService progression;
    private final Map<ServerPlayer, VitalsPackets.Snapshot> lastSent = new WeakHashMap<>();

    public VitalsService(ProgressionService progression) {
        this.progression = progression;
    }

    /** Current values with "full" resolved against the current maxima. */
    public Vitals current(ServerPlayer player) {
        var stats = progression.stats(player);
        return player.getData(ModAttachments.VITALS).resolve(stats.mana(), stats.stamina());
    }

    /** Spends {@code amount} of {@code resource} if the player has it; returns false and spends nothing otherwise. */
    public boolean spend(ServerPlayer player, Vitals.Resource resource, double amount) {
        if (amount < 0 || Double.isNaN(amount)) {
            return false;
        }
        var vitals = current(player);
        if (vitals.get(resource) < amount) {
            return false;
        }
        player.setData(ModAttachments.VITALS, vitals.with(resource, vitals.get(resource) - amount));
        synchronize(player, false);
        return true;
    }

    /** Gives back {@code amount} of {@code resource}, never above its maximum. */
    public void restore(ServerPlayer player, Vitals.Resource resource, double amount) {
        var stats = progression.stats(player);
        var vitals = current(player);
        player.setData(ModAttachments.VITALS, vitals.with(resource, vitals.get(resource) + Math.max(0, amount)).resolve(stats.mana(), stats.stamina()));
        synchronize(player, false);
    }

    /** Empties both resources; used by the test command to watch regeneration. */
    public void drain(ServerPlayer player) {
        player.setData(ModAttachments.VITALS, new Vitals(0, 0));
        synchronize(player, false);
    }

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || player.tickCount % INTERVAL != 0 || !player.isAlive()) {
            return;
        }
        var stats = progression.stats(player);
        var stored = player.getData(ModAttachments.VITALS);
        var vitals = stored.resolve(stats.mana(), stats.stamina())
                .regenerate(stats.manaRegen() * (rpg.medievalrpg.stronghold.LordArmor.worn(player) == rpg.medievalrpg.stronghold.LordKind.LOST_ARCHMAGE ? 2 : 1), stats.staminaRegen(), stats.mana(), stats.stamina());
        if (!vitals.equals(stored)) {
            player.setData(ModAttachments.VITALS, vitals);
        }
        synchronize(player, false);
    }

    /** Sends the owner its values; without {@code force}, only when what the HUD shows has changed. */
    public void synchronize(ServerPlayer player, boolean force) {
        if (player instanceof FakePlayer) {
            return;
        }
        var stats = progression.stats(player);
        var vitals = player.getData(ModAttachments.VITALS).resolve(stats.mana(), stats.stamina());
        var snapshot = new VitalsPackets.Snapshot((float) vitals.mana(), (float) stats.mana(),
                (float) vitals.stamina(), (float) stats.stamina());
        var previous = lastSent.get(player);
        if (force || previous == null || !previous.sameDisplay(snapshot)) {
            lastSent.put(player, snapshot);
            PacketDistributor.sendToPlayer(player, snapshot);
        }
    }
}
