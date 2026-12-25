package rpg.medievalrpg.hold;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.networking.HoldPackets;
import rpg.medievalrpg.networking.MapPackets;
import rpg.medievalrpg.npc.Townsfolk;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.sound.ModSounds;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageLandmark;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The villages the players found ({@code medievalrpg_holds}): one each, on land of their own, around the table they put
 * in a hall they have built. {@link Survey} finds out what there is in them, {@link Steward} gives everybody a bed and a
 * trade and keeps the accounts, and {@link Strangers} come to see whether to stay.
 */
public final class Holds extends SavedData {
    static final int NAME = 28;
    /** The least there has to be between a village and the edge of another. */
    private static final int APART = 64;
    /** How often there is a look around, and how soon after something has changed. */
    private static final int LOOK = 400, SOON = 10;
    private static final Factory<Holds> FACTORY = new Factory<>(Holds::new, Holds::load);

    private final Map<BlockPos, Hold> all = new LinkedHashMap<>();

    public static Holds get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_holds");
    }

    static Holds load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new Holds();
        for (var row : tag.getList("holds", Tag.TAG_COMPOUND)) {
            var hold = Hold.load((CompoundTag) row, registries);
            if (hold != null) data.all.put(hold.center, hold);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var rows = new ListTag();
        all.values().forEach(hold -> rows.add(hold.save(registries)));
        tag.put("holds", rows);
        return tag;
    }

    // ---- which is which

    public Collection<Hold> all() {
        return all.values();
    }

    @Nullable
    public Hold at(@Nullable BlockPos center) {
        return center == null ? null : all.get(center);
    }

    /** The one {@code player} founded, or null. */
    @Nullable
    public Hold of(UUID player) {
        for (var hold : all.values()) if (hold.owner.equals(player)) return hold;
        return null;
    }

    /** The one whose land {@code pos} is, or null. */
    @Nullable
    public static Hold around(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return null;
        return Settlements.get(level).containing(pos).filter(Settlement::owned).map(village -> get(level.getServer()).at(village.center)).orElse(null);
    }

    public static boolean member(ServerLevel level, BlockPos village, UUID player) {
        if (!Townsfolk.owned(village)) return false;
        var hold = get(level.getServer()).at(village);
        return hold != null && hold.member(player);
    }

    /** Whether there are guards in the village centred at {@code village}: no monster comes out of the dark there. */
    public static boolean guarded(ServerLevel level, BlockPos village) {
        var hold = get(level.getServer()).at(village);
        return hold != null && hold.guarded;
    }

    static Settlement village(ServerLevel level, Hold hold) {
        return Settlements.get(level).at(hold.center).orElseThrow();
    }

    // ---- founding

    /** The key of why no village can be founded at {@code pos} by {@code player}, or empty. */
    static String why(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) return "world";
        if (get(player.server).of(player.getUUID()) != null) return "another";
        var near = Settlements.get(level).everywhere().stream().anyMatch(other -> Math.max(Math.abs(other.center.getX() - pos.getX()), Math.abs(other.center.getZ() - pos.getZ())) < other.radius() + Rank.CAMP.radius + APART);
        return near ? "near" : Rooms.around(level, pos).lacks();
    }

    /** Whoever uses a table that is of no village is asked for its name; at that of theirs they see how it goes. */
    static void use(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        var hold = around(level, pos);
        if (hold == null) {
            HoldPackets.send(player, new HoldPackets.Found(pos, why(player, pos), VillageWelcome.suggest(level)));
            return;
        }
        if (!hold.member(player.getUUID())) {
            player.displayClientMessage(Component.translatable("hold.medievalrpg.of", hold.name, hold.ownerName, rank(hold.rank)).withStyle(ChatFormatting.GOLD), true);
            return;
        }
        if (!hold.table.equals(pos)) {
            if (level.hasChunkAt(hold.table) && level.getBlockState(hold.table).is(HoldThings.TABLE.get())) {
                player.displayClientMessage(Component.translatable("hold.medievalrpg.other_table"), true);
                return;
            }
            hold.table = pos.immutable();
            get(player.server).setDirty();
        }
        // What has just been built is seen at once.
        look(level, hold, Integer.MAX_VALUE);
        Desk.open(player, hold, true);
    }

    static Component rank(Rank rank) {
        return Component.translatable("hold.medievalrpg.rank." + rank.getSerializedName());
    }

    /** {@code player} founds a village at the table {@code pos}; the key of why not, or empty. */
    public static String found(ServerPlayer player, BlockPos pos, String name, ItemStack banner) {
        var level = player.serverLevel();
        name = name.strip();
        if (name.length() > NAME) name = name.substring(0, NAME);
        if (!level.getBlockState(pos).is(HoldThings.TABLE.get()) || !player.canInteractWithBlock(pos, 4)) return "far";
        String why = why(player, pos);
        if (!why.isEmpty()) return why;
        if (name.isEmpty()) return "name";
        var hold = new Hold(pos);
        hold.owner = player.getUUID();
        hold.ownerName = player.getGameProfile().getName();
        hold.name = name;
        var character = player.getData(ModAttachments.PLAYER_PROFILE).character();
        hold.race = character.map(rpg.medievalrpg.player.character.CharacterIdentity::race).orElse(rpg.medievalrpg.village.Culture.HUMAN);
        hold.side = Sides.of(player);
        hold.banner = banner.is(net.minecraft.tags.ItemTags.BANNERS) ? banner.copyWithCount(1) : new ItemStack(net.minecraft.world.item.Items.RED_BANNER);
        hold.day = level.getDayTime() / Steward.DAY;
        // The first comes before long: there is somebody to build for from the start.
        hold.stranger = level.getGameTime() + 1_200;
        hold.larder = 6;
        var village = Settlement.own(pos, hold.race, hold.side, hold.owner, hold.rank.radius);
        Settlements.get(level).found(village);
        var data = get(player.server);
        data.all.put(hold.center, hold);
        data.setDirty();
        Townsfolk.own(hold.center, hold.rank.most);
        VillageWelcome.rename(level, village.nameKey(), name);
        look(level, hold, Integer.MAX_VALUE);
        MapPackets.welcome(player, name);
        hold.tell(hold.day, Component.translatable("hold.medievalrpg.news.founded", hold.ownerName));
        for (var one : player.server.getPlayerList().getPlayers()) one.sendSystemMessage(Component.translatable("hold.medievalrpg.founded", player.getDisplayName(), Component.literal(name).withStyle(ChatFormatting.GOLD)));
        level.playSound(null, pos, ModSounds.VICTORY.get(), SoundSource.BLOCKS, 1, 1);
        player.refreshTabListName();
        Milestones.grant(player, "found_village");
        return "";
    }

    /** What {@code player} has chosen at the table; the banner is the one in {@code slot} of what they carry. */
    public static void name(ServerPlayer player, BlockPos pos, String name, int slot) {
        if (!player.level().isLoaded(pos)) return;
        var banner = slot >= 0 && slot < player.getInventory().items.size() ? player.getInventory().items.get(slot) : ItemStack.EMPTY;
        String why = found(player, pos, name, banner);
        if (!why.isEmpty()) player.displayClientMessage(Component.translatable("hold.medievalrpg.why." + why).withStyle(ChatFormatting.RED), false);
    }

    /** The lord gives it up: its people go back to the roads, and what was in its coffers is theirs. */
    static void abandon(ServerPlayer lord, Hold hold) {
        var level = lord.server.overworld();
        Desk.surely(lord, hold.copper);
        for (var stack : hold.goods) net.neoforged.neoforge.items.ItemHandlerHelper.giveItemToPlayer(lord, stack);
        hold.goods.clear();
        get(lord.server).forget(level, hold);
        lord.refreshTabListName();
        lord.sendSystemMessage(Component.translatable("hold.medievalrpg.abandoned", hold.name).withStyle(ChatFormatting.GRAY));
    }

    void forget(ServerLevel level, Hold hold) {
        for (var one : Townsfolk.of(level, hold.center)) Townsfolk.leave(level, one.id());
        Strangers.sendAway(level, hold);
        Settlements.get(level).abandon(hold.center);
        Townsfolk.disown(hold.center);
        all.remove(hold.center);
        setDirty();
        MapPackets.broadcast(level.getServer());
    }

    static void rename(ServerLevel level, Hold hold, String name) {
        name = name.strip();
        if (name.isEmpty()) return;
        hold.name = name.length() > NAME ? name.substring(0, NAME) : name;
        VillageWelcome.rename(level, village(level, hold).nameKey(), hold.name);
        get(level.getServer()).setDirty();
    }

    // ---- what there is

    /** Goes on looking around, {@code steps} pieces of it; the first time it begins anew. */
    static void look(ServerLevel level, Hold hold, int steps) {
        if (hold.survey == null || steps == Integer.MAX_VALUE) hold.survey = new Survey(hold, village(level, hold));
        for (int k = 0; k < steps; k++) if (hold.survey.step(level)) {
            hold.survey = null;
            hold.surveyed = level.getGameTime();
            return;
        }
    }

    /** What the village has is known: its guards, its map and its people learn of it. */
    static void furnish(ServerLevel level, Hold hold, Settlement village, Map<BlockPos, List<BlockPos>> farms) {
        var marks = new ArrayList<VillageLandmark>();
        var round = new ArrayList<BlockPos>();
        marks.add(new VillageLandmark("plaza", hold.table));
        for (var one : hold.buildings) {
            if (!one.whole()) continue;
            if (one.kind() != Kind.HALL && one.kind() != Kind.HOUSE && marks.size() < VillageLandmark.LIMIT) marks.add(new VillageLandmark(one.kind().getSerializedName(), one.door()));
            if (round.size() < 14) round.add(one.door());
        }
        boolean news = !marks.equals(village.landmarks());
        var hall = hold.buildings.stream().filter(one -> one.kind() == Kind.HALL).findFirst().orElse(null);
        village.square(hold.whole(Kind.SQUARE).stream().findFirst().map(Building::station).orElse(null));
        village.furnish(marks, round, farms, hall == null ? hold.table : hall.door());
        if (news) {
            Settlements.get(level).setDirty();
            MapPackets.broadcast(level.getServer());
        }
        Steward.arrange(level, hold);
        get(level.getServer()).setDirty();
    }

    /** It has come far enough to be more than it was. */
    static void rise(ServerLevel level, Hold hold) {
        hold.rank = hold.rank.next();
        village(level, hold).reach(hold.rank.radius);
        Settlements.get(level).setDirty();
        var text = Component.translatable("hold.medievalrpg.rises", Component.literal(hold.name).withStyle(ChatFormatting.GOLD), rank(hold.rank));
        hold.tell(level.getDayTime() / Steward.DAY, text);
        for (var player : members(level, hold)) {
            player.sendSystemMessage(text.copy().withStyle(ChatFormatting.YELLOW));
            player.sendSystemMessage(Component.translatable("hold.medievalrpg.rises." + hold.rank.getSerializedName()).withStyle(ChatFormatting.GRAY));
            player.playNotifySound(ModSounds.VICTORY.get(), SoundSource.BLOCKS, 1, 1);
            Milestones.grant(player, "hold_" + hold.rank.getSerializedName());
        }
        Festive.fireworks(level, hold, 6);
        hold.fame += 5;
        Titles.refresh(level, hold);
        // More land to look at.
        look(level, hold, 0);
    }

    static List<ServerPlayer> members(ServerLevel level, Hold hold) {
        return level.getServer().getPlayerList().getPlayers().stream().filter(player -> hold.member(player.getUUID())).toList();
    }

    static void tell(ServerLevel level, Hold hold, Component text) {
        for (var player : members(level, hold)) player.sendSystemMessage(text);
    }

    // ---- events

    public static void onStarted(ServerStartedEvent event) {
        var level = event.getServer().overworld();
        for (var hold : get(event.getServer()).all.values()) {
            Townsfolk.own(hold.center, hold.rank.most);
            hold.folk.values().forEach(one -> Townsfolk.rest(one.id, one.wounded));
            // Its land has to be known to be where it was.
            if (Settlements.get(level).at(hold.center).isEmpty()) Settlements.get(level).found(Settlement.own(hold.center, hold.race, hold.side, hold.owner, hold.rank.radius));
        }
    }

    public static void onStopped(ServerStoppedEvent event) {
        Townsfolk.onStopped();
        Strangers.onStopped();
        Perils.onStopped();
        Masons.onStopped();
    }

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        long now = level.getGameTime();
        for (var hold : List.copyOf(get(level.getServer()).all.values())) tick(level, hold, now);
    }

    static void tick(ServerLevel level, Hold hold, long now) {
        boolean near = level.isPositionEntityTicking(hold.table) && level.getNearestPlayer(hold.table.getX(), hold.table.getY(), hold.table.getZ(), hold.rank.radius + 64, false) != null;
        if (near && (hold.survey != null || now - hold.surveyed > LOOK || now < hold.surveyed)) look(level, hold, 1);
        Perils.tick(level, hold);
        Masons.tick(level, hold);
        if (Math.floorMod(now + hold.center.hashCode(), 20) != 0) return;
        if (near) Strangers.tick(level, hold, now);
        if (Math.floorMod(now + hold.center.hashCode(), 100) != 0) return;
        var lord = level.getServer().getPlayerList().getPlayer(hold.owner);
        if (lord != null && Sides.of(lord) != hold.side) {
            hold.side = Sides.of(lord);
            village(level, hold).side(hold.side);
            Settlements.get(level).setDirty();
        }
        for (var player : members(level, hold)) if (player.getRespawnPosition() != null) hold.beds.put(player.getUUID(), player.getRespawnPosition());
        if (near) Steward.arrange(level, hold);
        Steward.accounts(level, hold);
        get(level.getServer()).setDirty();
    }

    /** Something that tells a building from another has been put or taken away: there is a look around before long. */
    private static void changed(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        if (!Survey.counts(state) && !state.is(BlockTags.DOORS)) return;
        var hold = around(level, pos);
        if (hold == null) return;
        hold.survey = null;
        hold.surveyed = Math.min(hold.surveyed, level.getGameTime() - LOOK + SOON);
    }

    public static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof ServerLevel level) changed(level, event.getPos(), event.getPlacedBlock());
    }

    /** Nobody but its lord takes the table of a village away. */
    public static void onBreak(BlockEvent.BreakEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getState().is(HoldThings.TABLE.get())) {
            var hold = around(level, event.getPos());
            if (hold != null && hold.table.equals(event.getPos())) {
                if (!hold.owner.equals(event.getPlayer().getUUID()) && !event.getPlayer().isCreative()) {
                    event.setCanceled(true);
                    event.getPlayer().displayClientMessage(Component.translatable("hold.medievalrpg.not_yours", hold.ownerName).withStyle(ChatFormatting.RED), true);
                    return;
                }
                event.getPlayer().displayClientMessage(Component.translatable("hold.medievalrpg.table_away", hold.name).withStyle(ChatFormatting.GRAY), false);
            }
        }
        changed(level, event.getPos(), event.getState());
    }

    /** One of its people has fallen: they are taken home to rest, sooner well if there is somebody to look after them. */
    static void fell(ServerLevel level, BlockPos center, Villager one) {
        var hold = get(level.getServer()).at(center);
        if (hold == null) return;
        var folk = hold.folk(one.getUUID());
        long rest = Steward.staffed(level, hold, Kind.HEALER) ? Steward.DAY / 4 : Steward.DAY;
        folk.wounded = level.getGameTime() + rest;
        Townsfolk.rest(folk.id, folk.wounded);
        Escort.dismiss(folk.id);
        var neighbour = Townsfolk.find(level, folk.id);
        var bed = neighbour == null || neighbour.home() == null ? hold.table : neighbour.home();
        level.playSound(null, one, SoundEvents.VILLAGER_HURT, SoundSource.NEUTRAL, 1, 0.7F);
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.POOF, one.getX(), one.getY() + 0.5, one.getZ(), 12, 0.3, 0.4, 0.3, 0.02);
        var spot = Strangers.beside(level, bed, one);
        if (spot != null) one.teleportTo(spot.x, spot.y, spot.z);
        var text = Component.translatable("hold.medievalrpg.wounded", one.getDisplayName()).withStyle(ChatFormatting.RED);
        hold.tell(level.getDayTime() / Steward.DAY, text);
        tell(level, hold, text);
        get(level.getServer()).setDirty();
    }
}
