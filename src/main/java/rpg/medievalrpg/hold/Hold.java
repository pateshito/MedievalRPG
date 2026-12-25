package rpg.medievalrpg.hold;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.player.character.Side;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The village of a player, from the day they founded it. */
public final class Hold {
    /** The most kinds of goods that wait for somebody to put them away, and the last news that are kept. */
    static final int PILE = 18, NEWS = 14;

    /** Somebody who has come to see whether to stay, and until when. */
    record Guest(UUID id, String calling, int skill, long until) {}

    /** Something that happened: the day, and what. */
    public record News(long day, Component text) {}

    public final BlockPos center;
    public UUID owner;
    public String ownerName;
    public String name;
    public ResourceLocation race;
    public Side side;
    /** Where the table is now: it may be moved about the village. */
    public BlockPos table;
    public ItemStack banner = ItemStack.EMPTY;
    public Rank rank = Rank.CAMP;
    public final Map<UUID, String> helpers = new LinkedHashMap<>();
    public List<Building> buildings = List.of();
    public final Map<UUID, Folk> folk = new HashMap<>();
    final List<Guest> guests = new ArrayList<>();
    /** Copper nobody has collected yet, and goods with nowhere to go. */
    public long copper;
    public final List<ItemStack> goods = new ArrayList<>();
    /** Meals put by: one feeds one neighbour one day. */
    public double larder;
    /** How many different things make it a nice place, and how content its people are, both from 0 to 100. */
    public int beauty, mood = 50;
    /** How well it is spoken of elsewhere. */
    public int fame;
    /** The last day whose accounts are done, and when the next stranger comes. */
    long day = -1, stranger;
    /** The last day there was a feast, and until when it recovers from an attack. */
    long feasted = -100;
    public long weary;
    /** Beds of the players who live there, which are nobody else's. */
    final Map<UUID, BlockPos> beds = new HashMap<>();
    final List<News> news = new ArrayList<>();
    /** What is kept by the other parts of the village: who comes to attack it, what is being built, what its lord was asked. */
    CompoundTag perils = new CompoundTag(), works = new CompoundTag(), charge = new CompoundTag();

    /** Not saved: the look around that is going on, and how many neighbours there were at the last count. */
    @Nullable Survey survey;
    long surveyed;
    int people;
    /** How many of the families of those who run it have their home there. */
    int kin;
    /** Whether there are guards at their post. */
    boolean guarded;

    Hold(BlockPos center) {
        this.center = center.immutable();
        table = this.center;
    }

    /** Whether {@code player} may do there as at home. */
    public boolean member(UUID player) {
        return player.equals(owner) || helpers.containsKey(player);
    }

    public Folk folk(UUID id) {
        return folk.computeIfAbsent(id, Folk::new);
    }

    /** The buildings of {@code kind} that lack nothing. */
    public List<Building> whole(Kind kind) {
        return buildings.stream().filter(one -> one.kind() == kind && one.whole()).toList();
    }

    public boolean has(Kind kind) {
        return buildings.stream().anyMatch(one -> one.kind() == kind && one.whole());
    }

    /** How many kinds of building there are, but for the hall and the houses. */
    public int kinds() {
        return (int) buildings.stream().filter(one -> one.whole() && one.kind() != Kind.HALL && one.kind() != Kind.HOUSE).map(Building::kind).distinct().count();
    }

    /** What there is to the next rank: whether there are people, kinds of building and those that cannot be missing. */
    public boolean ready(Rank next) {
        return people + kin >= next.folk && kinds() >= next.kinds && next.musts.stream().allMatch(this::has) && (next != Rank.CITY || beauty >= 60);
    }

    void tell(long day, Component text) {
        news.addFirst(new News(day, text));
        while (news.size() > NEWS) news.removeLast();
    }

    CompoundTag save(HolderLookup.Provider registries) {
        var tag = new CompoundTag();
        tag.putLong("center", center.asLong());
        tag.putUUID("owner", owner);
        tag.putString("owner_name", ownerName);
        tag.putString("name", name);
        tag.putString("race", race.toString());
        tag.putBoolean("evil", side == Side.EVIL);
        tag.putLong("table", table.asLong());
        tag.put("banner", banner.saveOptional(registries));
        tag.putString("rank", rank.getSerializedName());
        var others = new ListTag();
        helpers.forEach((id, called) -> {
            var row = new CompoundTag();
            row.putUUID("id", id);
            row.putString("name", called);
            others.add(row);
        });
        tag.put("helpers", others);
        var built = new ListTag();
        buildings.forEach(one -> built.add(one.save()));
        tag.put("buildings", built);
        var people = new ListTag();
        folk.values().forEach(one -> people.add(one.save()));
        tag.put("folk", people);
        var visitors = new ListTag();
        for (var one : guests) {
            var row = new CompoundTag();
            row.putUUID("id", one.id);
            row.putString("calling", one.calling);
            row.putInt("skill", one.skill);
            row.putLong("until", one.until);
            visitors.add(row);
        }
        tag.put("guests", visitors);
        tag.putLong("copper", copper);
        var pile = new ListTag();
        for (var stack : goods) if (!stack.isEmpty()) pile.add(stack.save(registries));
        tag.put("goods", pile);
        tag.putDouble("larder", larder);
        tag.putInt("beauty", beauty);
        tag.putInt("mood", mood);
        tag.putInt("fame", fame);
        tag.putLong("day", day);
        tag.putLong("stranger", stranger);
        tag.putLong("feasted", feasted);
        tag.putLong("weary", weary);
        var kept = new ListTag();
        beds.forEach((id, bed) -> {
            var row = new CompoundTag();
            row.putUUID("id", id);
            row.putLong("bed", bed.asLong());
            kept.add(row);
        });
        tag.put("beds", kept);
        var lines = new ListTag();
        for (var line : news) {
            var row = new CompoundTag();
            row.putLong("day", line.day);
            row.putString("text", Component.Serializer.toJson(line.text, registries));
            lines.add(row);
        }
        tag.put("news", lines);
        tag.put("perils", perils);
        tag.put("works", works);
        tag.put("charge", charge);
        return tag;
    }

    @Nullable
    static Hold load(CompoundTag tag, HolderLookup.Provider registries) {
        var race = ResourceLocation.tryParse(tag.getString("race"));
        if (!tag.hasUUID("owner") || race == null) return null;
        var hold = new Hold(BlockPos.of(tag.getLong("center")));
        hold.owner = tag.getUUID("owner");
        hold.ownerName = tag.getString("owner_name");
        hold.name = tag.getString("name");
        hold.race = race;
        hold.side = tag.getBoolean("evil") ? Side.EVIL : Side.GOOD;
        hold.table = BlockPos.of(tag.getLong("table"));
        hold.banner = ItemStack.parseOptional(registries, tag.getCompound("banner"));
        hold.rank = Arrays.stream(Rank.values()).filter(one -> one.getSerializedName().equals(tag.getString("rank"))).findFirst().orElse(Rank.CAMP);
        for (var row : rows(tag, "helpers")) hold.helpers.put(row.getUUID("id"), row.getString("name"));
        hold.buildings = rows(tag, "buildings").stream().map(Building::load).filter(java.util.Objects::nonNull).toList();
        for (var row : rows(tag, "folk")) hold.folk.put(row.getUUID("id"), Folk.load(row));
        for (var row : rows(tag, "guests")) hold.guests.add(new Guest(row.getUUID("id"), row.getString("calling"), row.getInt("skill"), row.getLong("until")));
        hold.copper = tag.getLong("copper");
        for (var row : rows(tag, "goods")) ItemStack.parse(registries, row).ifPresent(hold.goods::add);
        hold.larder = tag.getDouble("larder");
        hold.beauty = tag.getInt("beauty");
        hold.mood = tag.getInt("mood");
        hold.fame = tag.getInt("fame");
        hold.day = tag.getLong("day");
        hold.stranger = tag.getLong("stranger");
        hold.feasted = tag.getLong("feasted");
        hold.weary = tag.getLong("weary");
        for (var row : rows(tag, "beds")) hold.beds.put(row.getUUID("id"), BlockPos.of(row.getLong("bed")));
        for (var row : rows(tag, "news")) {
            var text = Component.Serializer.fromJson(row.getString("text"), registries);
            if (text != null) hold.news.add(new News(row.getLong("day"), text));
        }
        hold.perils = tag.getCompound("perils");
        hold.works = tag.getCompound("works");
        hold.charge = tag.getCompound("charge");
        return hold;
    }

    private static List<CompoundTag> rows(CompoundTag tag, String key) {
        return tag.getList(key, Tag.TAG_COMPOUND).stream().map(CompoundTag.class::cast).toList();
    }
}
