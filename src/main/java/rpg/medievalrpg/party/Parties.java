package rpg.medievalrpg.party;

import net.minecraft.ChatFormatting;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.networking.PartyPackets;
import rpg.medievalrpg.player.progression.ProgressionService;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The parties of players. Those of one party cannot hurt each other nor each other's creatures, see how the others are,
 * and what one of them kills counts for the quests of all who are {@link #NEAR} blocks away or less. They outlive a
 * restart; the first of the members leads.
 */
public final class Parties {
    public static final int MOST = 6;
    public static final int NEAR = 64;
    private static final int INVITATION = 1_200, TURN = 10;

    static final class Party {
        /** With the name each had when last seen; the first one leads. */
        final LinkedHashMap<UUID, String> members = new LinkedHashMap<>();

        UUID leader() {
            return members.keySet().iterator().next();
        }
    }

    private record Invitation(UUID from, String name, long until) {}

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final List<Party> parties = new ArrayList<>();

        static Data get(MinecraftServer server) {
            return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_parties");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            for (var element : tag.getList("parties", Tag.TAG_LIST)) {
                var party = new Party();
                for (var one : (ListTag) element) party.members.put(((CompoundTag) one).getUUID("id"), ((CompoundTag) one).getString("name"));
                if (party.members.size() > 1) data.parties.add(party);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            var all = new ListTag();
            for (var party : parties) {
                var rows = new ListTag();
                party.members.forEach((id, name) -> {
                    var row = new CompoundTag();
                    row.putUUID("id", id);
                    row.putString("name", name);
                    rows.add(row);
                });
                all.add(rows);
            }
            tag.put("parties", all);
            return tag;
        }

        @Nullable
        Party of(UUID player) {
            for (var party : parties) if (party.members.containsKey(player)) return party;
            return null;
        }
    }

    private static final Map<UUID, Invitation> INVITATIONS = new HashMap<>();
    /** What each client was last told. */
    private static final Map<UUID, PartyPackets.State> TOLD = new HashMap<>();

    private Parties() {}

    // ---- who is with whom

    public static boolean together(ServerPlayer one, ServerPlayer other) {
        if (one == other) return true;
        var party = Data.get(one.server).of(one.getUUID());
        return party != null && party.members.containsKey(other.getUUID());
    }

    /** Whether {@code target} is of the party of {@code player}, or belongs to one of them. */
    public static boolean friend(ServerPlayer player, Entity target) {
        if (target instanceof ServerPlayer other) return together(player, other);
        if (!(target instanceof OwnableEntity pet) || pet.getOwnerUUID() == null || pet.getOwnerUUID().equals(player.getUUID())) return false;
        var party = Data.get(player.server).of(player.getUUID());
        return party != null && party.members.containsKey(pet.getOwnerUUID());
    }

    /** The others of the party of {@code player} who are close by. */
    public static List<ServerPlayer> mates(ServerPlayer player, double radius) {
        var party = Data.get(player.server).of(player.getUUID());
        if (party == null) return List.of();
        return player.serverLevel().players().stream().filter(other -> other != player && other.isAlive() && !other.isSpectator() && party.members.containsKey(other.getUUID())
                && other.distanceToSqr(player) <= radius * radius).toList();
    }

    /** Those for whom a kill of {@code player} counts: the player first, and the party close by. */
    public static List<ServerPlayer> hunters(ServerPlayer player) {
        var all = new ArrayList<ServerPlayer>();
        all.add(player);
        all.addAll(mates(player, NEAR));
        return all;
    }

    // ---- coming and going; each gives the key of what is wrong, or null

    @Nullable
    public static String invite(ServerPlayer player, @Nullable ServerPlayer guest) {
        if (guest == null) return "gone";
        if (guest == player) return "self";
        var data = Data.get(player.server);
        var party = data.of(player.getUUID());
        if (party != null && !party.leader().equals(player.getUUID())) return "not_leader";
        if (party != null && party.members.size() >= MOST) return "full";
        if (data.of(guest.getUUID()) != null) return "taken";
        long now = player.server.getTickCount();
        var last = INVITATIONS.get(guest.getUUID());
        if (last != null && last.until() > now && last.from().equals(player.getUUID())) return "waiting";
        INVITATIONS.put(guest.getUUID(), new Invitation(player.getUUID(), player.getGameProfile().getName(), now + INVITATION));
        guest.displayClientMessage(Component.translatable("party.medievalrpg.invited", player.getDisplayName()).withStyle(ChatFormatting.GOLD).append(" ")
                .append(choice("accept", ChatFormatting.GREEN)).append(" ").append(choice("decline", ChatFormatting.RED)), false);
        guest.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 1.2F);
        player.displayClientMessage(Component.translatable("party.medievalrpg.sent", guest.getDisplayName()).withStyle(ChatFormatting.GRAY), false);
        return null;
    }

    private static Component choice(String what, ChatFormatting colour) {
        return Component.translatable("party.medievalrpg." + what + "_button").withStyle(style -> style.withColor(colour).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/rpg party " + what))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("party.medievalrpg." + what))));
    }

    @Nullable
    public static String accept(ServerPlayer player) {
        var invitation = INVITATIONS.remove(player.getUUID());
        if (invitation == null || invitation.until() <= player.server.getTickCount()) return "no_invitation";
        var data = Data.get(player.server);
        if (data.of(player.getUUID()) != null) return "in_one";
        var party = data.of(invitation.from());
        if (party == null) {
            party = new Party();
            party.members.put(invitation.from(), invitation.name());
            data.parties.add(party);
        }
        if (party.members.size() >= MOST) return "full";
        party.members.put(player.getUUID(), player.getGameProfile().getName());
        data.setDirty();
        tell(player.server, party, Component.translatable("party.medievalrpg.joined", player.getDisplayName()).withStyle(ChatFormatting.GREEN));
        return null;
    }

    @Nullable
    public static String decline(ServerPlayer player) {
        var invitation = INVITATIONS.remove(player.getUUID());
        if (invitation == null) return "no_invitation";
        if (player.server.getPlayerList().getPlayer(invitation.from()) instanceof ServerPlayer host) {
            host.displayClientMessage(Component.translatable("party.medievalrpg.declined", player.getDisplayName()).withStyle(ChatFormatting.GRAY), false);
        }
        return null;
    }

    @Nullable
    public static String leave(ServerPlayer player) {
        var party = Data.get(player.server).of(player.getUUID());
        if (party == null) return "none";
        remove(player.server, party, player.getUUID(), "left");
        return null;
    }

    @Nullable
    public static String kick(ServerPlayer player, UUID who) {
        var party = Data.get(player.server).of(player.getUUID());
        if (party == null) return "none";
        if (!party.leader().equals(player.getUUID())) return "not_leader";
        if (who.equals(player.getUUID()) || !party.members.containsKey(who)) return "gone";
        remove(player.server, party, who, "kicked");
        return null;
    }

    private static void remove(MinecraftServer server, Party party, UUID who, String how) {
        var data = Data.get(server);
        tell(server, party, Component.translatable("party.medievalrpg." + how, party.members.get(who)).withStyle(ChatFormatting.GRAY));
        party.members.remove(who);
        if (party.members.size() < 2) {
            tell(server, party, Component.translatable("party.medievalrpg.over").withStyle(ChatFormatting.GRAY));
            data.parties.remove(party);
        }
        data.setDirty();
    }

    private static void tell(MinecraftServer server, Party party, Component text) {
        for (var id : party.members.keySet()) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer member) member.displayClientMessage(text, false);
    }

    /** Tells {@code player} what went wrong, if anything did. */
    public static boolean answer(ServerPlayer player, @Nullable String problem) {
        if (problem != null) player.displayClientMessage(Component.translatable("party.medievalrpg.problem." + problem).withStyle(ChatFormatting.RED), false);
        synchronize(player);
        return problem == null;
    }

    // ---- what each client knows

    static PartyPackets.State state(ServerPlayer player) {
        var invitation = INVITATIONS.get(player.getUUID());
        String host = invitation != null && invitation.until() > player.server.getTickCount() ? invitation.name() : "";
        var party = Data.get(player.server).of(player.getUUID());
        if (party == null) return new PartyPackets.State(List.of(), host);
        var members = new ArrayList<PartyPackets.Member>();
        party.members.forEach((id, name) -> {
            var one = player.server.getPlayerList().getPlayer(id);
            boolean here = one != null && one.level() == player.level();
            members.add(new PartyPackets.Member(id, name, one == null ? PartyPackets.AWAY : here ? (int) one.distanceTo(player) : PartyPackets.ELSEWHERE,
                    one == null ? 0 : one.isAlive() ? Math.max(1, Math.round(one.getHealth())) : 0, one == null ? 0 : Math.round(one.getMaxHealth()), one == null ? 0 : ProgressionService.level(one)));
        });
        return new PartyPackets.State(members, host);
    }

    static void synchronize(ServerPlayer player) {
        var state = state(player);
        if (state.equals(TOLD.getOrDefault(player.getUUID(), PartyPackets.State.NONE))) return;
        TOLD.put(player.getUUID(), state);
        PartyPackets.send(player, state);
    }

    // ---- events

    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % TURN != 0) return;
        for (var player : event.getServer().getPlayerList().getPlayers()) synchronize(player);
    }

    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        INVITATIONS.remove(event.getEntity().getUUID());
        TOLD.remove(event.getEntity().getUUID());
    }

    public static void onStopped(ServerStoppedEvent event) {
        INVITATIONS.clear();
        TOLD.clear();
    }

    /** Neither the blows of a member nor those of their creatures hurt the others. */
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var attacker = owner(event.getSource().getEntity());
        if (attacker == null || attacker == event.getEntity()) return;
        if (friend(attacker, event.getEntity())) event.setCanceled(true);
    }

    @Nullable
    private static ServerPlayer owner(@Nullable Entity attacker) {
        if (attacker instanceof ServerPlayer player) return player;
        return attacker instanceof LivingEntity && attacker instanceof OwnableEntity pet && pet.getOwner() instanceof Player owner && owner instanceof ServerPlayer player ? player : null;
    }
}
