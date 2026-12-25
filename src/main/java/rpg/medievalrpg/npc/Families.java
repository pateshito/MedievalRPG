package rpg.medievalrpg.npc;

import com.mojang.serialization.Codec;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.HoverEvent;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.family.FamilyItems;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.family.Gift;
import rpg.medievalrpg.networking.KinPackets;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * The families of the players: who is married to whom, their children and grandchildren, and the hearth that marks their
 * home. A member is a villager of no village ({@link Kinfolk} is how they behave); what they are is kept here together
 * with a copy of their body, so they are never lost: whoever is not where they should be is brought from that copy, and
 * the body left behind goes away when its chunk loads. Nobody of a family dies: they fall wounded and recover at home.
 */
public final class Families extends SavedData {
    /** Friendship from which a neighbour says yes. */
    public static final int LOVE = 60;
    /** Those who may go along with one player. */
    public static final int COMPANIONS = 3;
    /** Breads for a child. */
    public static final int BREAD = 6;
    static final int DAY = 24_000, RECOVERY = 12_000, TURN = 20;
    /** Turns that somebody has to be missing before they are brought from the copy. */
    static final int PATIENCE = 5;
    private static final int INVITATION = 1_200, HOME_REACH = 64, FOLLOW_REACH = 28, BED_REACH = 24, NEAR_HOME = 48;
    /** Days between two children of a player, and of one of their own. */
    private static final int REST_DAYS = 4, KIN_REST_DAYS = 12;
    private static final Factory<Families> FACTORY = new Factory<>(Families::new, Families::load);

    /** One of the players of a house. */
    static final class Head {
        String name = "";
        ResourceLocation race = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "human");
        boolean female;
        @Nullable UUID partner;
        long nextChild;
    }

    static final class Member {
        final UUID id;
        NpcIdentity identity;
        String surname;
        @Nullable UUID parentA, parentB, partner;
        /** The player they go with; null at home. */
        @Nullable UUID leader;
        long nextBirthday, nextChild, nextWork;
        /** When they are over their wounds; 0 if they have none. */
        long returns;
        /** Left for a life of their own: only the tree remembers them. */
        boolean gone;
        int trade;
        /** The one body that counts is that with this number. */
        int token;
        @Nullable CompoundTag body;
        // Not saved.
        int missing;
        final Kinfolk.Labour labour = new Kinfolk.Labour();

        Member(UUID id, NpcIdentity identity, String surname) {
            this.id = id;
            this.identity = identity;
            this.surname = surname;
        }

        boolean adult() {
            return identity.years() >= 18;
        }

        boolean has(Gift gift) {
            return identity.heritage(id).has(gift);
        }

        String fullName() {
            return identity.name() + (surname.isEmpty() ? "" : " " + surname);
        }
    }

    /** A child on its way: born, or brought from elsewhere, at {@code due}. */
    record Expected(NpcIdentity child, UUID parentA, @Nullable UUID parentB, long due) {}

    static final class House {
        final UUID id;
        String surname = "";
        @Nullable GlobalPos hearth;
        final LinkedHashMap<UUID, Head> heads = new LinkedHashMap<>();
        final LinkedHashMap<UUID, Member> members = new LinkedHashMap<>();
        final List<Expected> expected = new ArrayList<>();

        House(UUID id) {
            this.id = id;
        }

        long size() {
            return members.values().stream().filter(member -> !member.gone).count();
        }
    }

    private enum Asked { MARRIAGE, CHILD }

    private record Invitation(UUID from, Asked what, long until) {}

    private static final Map<UUID, Invitation> INVITATIONS = new HashMap<>();

    final Map<UUID, House> houses = new LinkedHashMap<>();
    /** The house of each player and each member. */
    private final Map<UUID, House> index = new HashMap<>();

    /** How many of the family of {@code player} live in {@code village}, not counting the players. */
    public static int living(net.minecraft.server.level.ServerLevel level, UUID player, rpg.medievalrpg.village.Settlement village) {
        var house = get(level.getServer()).house(player);
        return house == null || house.hearth == null || !house.hearth.dimension().equals(level.dimension()) || !village.contains(house.hearth.pos()) ? 0 : house.members.size();
    }

    static Families get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_families");
    }

    // ---- who is who

    @Nullable
    House house(UUID who) {
        return index.get(who);
    }

    @Nullable
    Member member(UUID who) {
        var house = index.get(who);
        return house == null ? null : house.members.get(who);
    }

    /** Whether {@code one} and {@code other} are of the same family. */
    public static boolean related(Entity one, Entity other) {
        if (one == null || other == null || one.getServer() == null) return false;
        var house = get(one.getServer()).house(one.getUUID());
        return house != null && house == get(one.getServer()).house(other.getUUID());
    }

    static Optional<CharacterIdentity> character(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).character();
    }

    /** The house of {@code player}, who gets one if there is none, with what is known of them brought up to date. */
    House found(ServerPlayer player) {
        var house = index.get(player.getUUID());
        if (house == null) {
            house = new House(UUID.randomUUID());
            var taken = new HashSet<String>();
            for (var other : houses.values()) taken.add(other.surname);
            house.surname = NpcNames.surname(player.getRandom(), taken);
            houses.put(house.id, house);
            house.heads.put(player.getUUID(), new Head());
            index.put(player.getUUID(), house);
        }
        var head = house.heads.get(player.getUUID());
        head.name = player.getGameProfile().getName();
        character(player).ifPresent(character -> {
            head.race = character.race();
            head.female = character.appearance().female();
        });
        setDirty();
        return house;
    }

    /** What {@code who}, a player who is here or a member, hands down; null if nobody can tell. */
    @Nullable
    private Genes genes(MinecraftServer server, UUID who) {
        var member = member(who);
        if (member != null) return member.identity.heritage(member.id);
        var player = server.getPlayerList().getPlayer(who);
        if (player == null) return null;
        return character(player).map(character -> {
            var race = Gift.ofRace(character.race());
            var trade = Gift.ofClass(character.archetype());
            return Genes.founder(character.race(), character.appearance(), race == trade ? List.of(race) : List.of(race, trade), List.of());
        }).orElse(null);
    }

    private static boolean female(House house, UUID who) {
        var head = house.heads.get(who);
        return head != null ? head.female : house.members.get(who).identity.female();
    }

    private static String name(House house, UUID who) {
        var head = house.heads.get(who);
        var member = house.members.get(who);
        return head != null ? head.name : member != null ? member.identity.name() : "";
    }

    // ---- weddings; each gives the key of what is wrong, or null

    /** {@code player} offers a ring to {@code villager}. */
    @Nullable
    public static String propose(ServerPlayer player, Villager villager) {
        var data = get(player.server);
        var level = player.serverLevel();
        var identity = MedievalVillagers.identity(villager).orElse(null);
        if (character(player).isEmpty() || identity == null || Siege.defender(villager)) return "nobody";
        if (Kinfolk.is(villager)) {
            var member = data.member(villager.getUUID());
            if (member == null || data.house(player.getUUID()) != data.house(villager.getUUID())) return "taken";
            return data.match(level, player, member, villager);
        }
        var house = data.house(player.getUUID());
        if (house != null && house.heads.get(player.getUUID()).partner != null) return "married";
        if (identity.years() < 18) return "child";
        var resident = NpcPopulation.get(level).residents.get(villager.getUUID());
        if (resident != null && resident.partner != null) return "taken";
        if (NpcSocial.friendship(player, villager) < LOVE) return "friendship";
        if (house != null && house.size() >= NpcLifeSettings.FAMILY_SIZE.get()) return "full";
        house = data.found(player);
        var spouse = data.join(level, house, villager);
        spouse.partner = player.getUUID();
        spouse.leader = player.getUUID();
        data.house(player.getUUID()).heads.get(player.getUUID()).partner = spouse.id;
        // Whoever still has little ones brings them along.
        for (var child : List.copyOf(NpcPopulation.get(level).living)) {
            if (child.adult() || !spouse.id.equals(child.parentA) && !spouse.id.equals(child.parentB) || !(level.getEntity(child.id) instanceof Villager little)) continue;
            if (house.size() < NpcLifeSettings.FAMILY_SIZE.get()) data.join(level, house, little).leader = player.getUUID();
        }
        celebrate(villager);
        celebrate(player);
        tell(player.server, house, Component.translatable("kin.medievalrpg.wedding", player.getDisplayName(), spouse.fullName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        if (house.hearth == null) player.displayClientMessage(Component.translatable("kin.medievalrpg.need_home").withStyle(ChatFormatting.GRAY), false);
        Milestones.grant(player, "wedding");
        return null;
    }

    /** {@code player} offers a ring to another player, who has a minute to answer. */
    @Nullable
    public static String propose(ServerPlayer player, ServerPlayer other) {
        var data = get(player.server);
        if (player == other || character(player).isEmpty() || character(other).isEmpty()) return "nobody";
        if (data.married(player.getUUID())) return "married";
        if (data.married(other.getUUID())) return "taken";
        invite(player, other, Asked.MARRIAGE);
        return null;
    }

    private boolean married(UUID player) {
        var house = house(player);
        return house != null && house.heads.containsKey(player) && house.heads.get(player).partner != null;
    }

    private static void invite(ServerPlayer player, ServerPlayer guest, Asked what) {
        INVITATIONS.put(guest.getUUID(), new Invitation(player.getUUID(), what, player.server.getTickCount() + INVITATION));
        String key = what == Asked.MARRIAGE ? "asks_marriage" : "asks_child";
        guest.displayClientMessage(Component.translatable("kin.medievalrpg." + key, player.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE).append(" ")
                .append(choice("accept", ChatFormatting.GREEN)).append(" ").append(choice("decline", ChatFormatting.RED)), false);
        guest.playNotifySound(SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.PLAYERS, 1, 1.4F);
        player.displayClientMessage(Component.translatable("kin.medievalrpg.asked", guest.getDisplayName()).withStyle(ChatFormatting.GRAY), false);
    }

    private static Component choice(String what, ChatFormatting colour) {
        return Component.translatable("party.medievalrpg." + what + "_button").withStyle(style -> style.withColor(colour).withBold(true)
                .withClickEvent(new ClickEvent(ClickEvent.Action.RUN_COMMAND, "/rpg family " + what))
                .withHoverEvent(new HoverEvent(HoverEvent.Action.SHOW_TEXT, Component.translatable("party.medievalrpg." + what))));
    }

    @Nullable
    public static String accept(ServerPlayer player) {
        var asked = INVITATIONS.remove(player.getUUID());
        if (asked == null || asked.until() <= player.server.getTickCount()) return "no_invitation";
        var other = player.server.getPlayerList().getPlayer(asked.from());
        if (other == null) return "nobody";
        var data = get(player.server);
        if (asked.what() == Asked.CHILD) return data.conceive(other, true);
        if (data.married(player.getUUID()) || data.married(other.getUUID())) return "taken";
        if (!FamilyItems.takeRing(other)) return "no_ring";
        var house = data.found(other);
        var second = data.found(player);
        if (second != house) data.merge(house, second);
        house.heads.get(other.getUUID()).partner = player.getUUID();
        house.heads.get(player.getUUID()).partner = other.getUUID();
        data.setDirty();
        celebrate(player);
        celebrate(other);
        tell(player.server, house, Component.translatable("kin.medievalrpg.wedding", other.getDisplayName(), player.getDisplayName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        Milestones.grant(player, "wedding");
        Milestones.grant(other, "wedding");
        return null;
    }

    @Nullable
    public static String decline(ServerPlayer player) {
        var asked = INVITATIONS.remove(player.getUUID());
        if (asked == null) return "no_invitation";
        if (player.server.getPlayerList().getPlayer(asked.from()) instanceof ServerPlayer other) {
            other.displayClientMessage(Component.translatable("kin.medievalrpg.declined", player.getDisplayName()).withStyle(ChatFormatting.GRAY), false);
        }
        return null;
    }

    /** Two houses become one, with everybody of both. */
    private void merge(House house, House other) {
        house.heads.putAll(other.heads);
        house.members.putAll(other.members);
        house.expected.addAll(other.expected);
        if (house.hearth == null) house.hearth = other.hearth;
        houses.remove(other.id);
        for (var id : other.heads.keySet()) index.put(id, house);
        for (var id : other.members.keySet()) index.put(id, house);
        setDirty();
    }

    /** A ring for a grown child: they marry a neighbour of the village they are in or, elsewhere, somebody who comes to live with them. */
    @Nullable
    private String match(ServerLevel level, ServerPlayer player, Member member, Villager villager) {
        var house = house(member.id);
        if (!member.adult()) return "child";
        if (member.partner != null) return member.partner.equals(player.getUUID()) ? "married" : "taken";
        if (house.hearth == null) return "no_home";
        if (house.size() >= NpcLifeSettings.FAMILY_SIZE.get()) return "full";
        Villager chosen = null;
        for (var near : level.getEntitiesOfClass(Villager.class, villager.getBoundingBox().inflate(16))) {
            var resident = NpcPopulation.get(level).residents.get(near.getUUID());
            if (resident == null || !resident.present() || !resident.adult() || resident.partner != null || resident.identity.female() == member.identity.female()
                    || NpcLaw.guard(near) || Math.abs(resident.identity.years() - member.identity.years()) > 25) continue;
            if (chosen == null || near.distanceToSqr(villager) < chosen.distanceToSqr(villager)) chosen = near;
        }
        if (chosen == null) {
            chosen = Medievalrpg.villagers().createDefender(level, people(level, villager.blockPosition()));
            if (chosen == null) return "nobody";
            var identity = MedievalVillagers.identity(chosen).orElseThrow();
            boolean female = !member.identity.female();
            Medievalrpg.villagers().configure(chosen, new NpcIdentity(NpcNames.firstName(female, level.random, Set.of()), identity.race(), identity.trait(), female, 18 + level.random.nextInt(8), Optional.empty()));
            var spot = Kinfolk.spot(level, villager.blockPosition(), chosen);
            chosen.moveTo(spot.x, spot.y, spot.z, 0, 0);
            level.addFreshEntity(chosen);
        }
        var spouse = join(level, house, chosen);
        spouse.partner = member.id;
        member.partner = spouse.id;
        member.nextChild = spouse.nextChild = level.getGameTime() + 2L * DAY;
        setDirty();
        celebrate(chosen);
        celebrate(villager);
        tell(level.getServer(), house, Component.translatable("kin.medievalrpg.wedding", member.identity.name(), spouse.fullName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        return null;
    }

    /** The people of the village closest to {@code pos}, or any other. */
    private static ResourceLocation people(ServerLevel level, BlockPos pos) {
        var settlements = Settlements.get(level.getServer().overworld());
        var near = settlements.nearest(pos, null).filter(village -> village.race != null);
        return near.isPresent() ? near.get().race : Medievalrpg.villagers().anyRace(level.random);
    }

    /** {@code villager} leaves whatever they were for the house. */
    Member join(ServerLevel level, House house, Villager villager) {
        var population = NpcPopulation.get(level);
        var resident = population.residents.get(villager.getUUID());
        long now = level.getServer().overworld().getGameTime();
        var identity = resident != null ? resident.identity : MedievalVillagers.identity(villager).orElseThrow();
        var member = new Member(villager.getUUID(), identity, resident != null ? resident.surname : house.surname);
        member.nextBirthday = now + year(identity.years());
        member.trade = Kinfolk.Trade.any(level.random, member).ordinal();
        if (resident != null) {
            member.parentA = resident.parentA;
            member.parentB = resident.parentB;
            population.leave(resident);
        }
        house.members.put(member.id, member);
        index.put(member.id, house);
        Kinfolk.adopt(level, villager, member);
        member.body = Kinfolk.copy(villager);
        setDirty();
        return member;
    }

    // ---- children

    /** Why {@code player} cannot have a child, or adopt one, just now; null if they can. */
    @Nullable
    String childProblem(ServerPlayer player, boolean adopt) {
        var house = house(player.getUUID());
        if (house == null || house.heads.get(player.getUUID()).partner == null) return "no_partner";
        var head = house.heads.get(player.getUUID());
        if (!adopt && female(house, head.partner) == head.female) return "adopt_instead";
        String problem = roomProblem(player.server, house);
        if (problem != null) return problem;
        if (!house.hearth.dimension().equals(player.level().dimension()) || !house.hearth.pos().closerThan(player.blockPosition(), NEAR_HOME)) return "far";
        if (house.members.containsKey(head.partner) && house.members.get(head.partner).returns > 0) return "wounded";
        if (player.server.overworld().getGameTime() < head.nextChild) return "soon";
        return player.getInventory().countItem(Items.BREAD) < BREAD && !player.isCreative() ? "bread" : null;
    }

    @Nullable
    private static String roomProblem(MinecraftServer server, House house) {
        if (house.hearth == null) return "no_home";
        if (house.size() + house.expected.size() >= NpcLifeSettings.FAMILY_SIZE.get()) return "full";
        return beds(server, house) < bedsNeeded(house) + 1 ? "beds" : null;
    }

    /** One for each of those who live there, and for those to come. */
    static int bedsNeeded(House house) {
        return house.heads.size() + (int) house.size() + house.expected.size();
    }

    static int beds(MinecraftServer server, House house) {
        var level = house.hearth == null ? null : server.getLevel(house.hearth.dimension());
        return level == null ? 0 : (int) level.getPoiManager().getInRange(type -> type.is(PoiTypes.HOME), house.hearth.pos(), BED_REACH, PoiManager.Occupancy.ANY).count();
    }

    @Nullable
    public static String haveChild(ServerPlayer player) {
        var data = get(player.server);
        String problem = data.childProblem(player, false);
        if (problem != null) return problem;
        var partner = data.house(player.getUUID()).heads.get(player.getUUID()).partner;
        if (data.member(partner) != null) return data.conceive(player, false);
        if (!(player.server.getPlayerList().getPlayer(partner) instanceof ServerPlayer other)) return "partner_away";
        invite(player, other, Asked.CHILD);
        return null;
    }

    @Nullable
    private String conceive(ServerPlayer player, boolean agreed) {
        String problem = childProblem(player, false);
        if (problem != null) return problem;
        var house = house(player.getUUID());
        var partner = house.heads.get(player.getUUID()).partner;
        var own = genes(player.server, player.getUUID());
        var other = genes(player.server, partner);
        if (own == null || other == null) return "partner_away";
        eat(player);
        long now = player.server.overworld().getGameTime();
        expect(house, player.getUUID(), partner, own, other, player.getRandom(), now + DAY);
        rest(house, player.getUUID(), now + (long) REST_DAYS * DAY);
        rest(house, partner, now + (long) REST_DAYS * DAY);
        tell(player.server, house, Component.translatable("kin.medievalrpg.expecting").withStyle(ChatFormatting.LIGHT_PURPLE));
        return null;
    }

    /** A child of the area who has nobody comes to live with the couple. */
    @Nullable
    public static String adopt(ServerPlayer player) {
        var data = get(player.server);
        String problem = data.childProblem(player, true);
        if (problem != null) return problem;
        var house = data.house(player.getUUID());
        var partner = house.heads.get(player.getUUID()).partner;
        eat(player);
        long now = player.server.overworld().getGameTime();
        var random = player.getRandom();
        var race = people(player.serverLevel(), player.blockPosition());
        boolean female = random.nextBoolean();
        var id = UUID.randomUUID();
        var child = new NpcIdentity(NpcNames.firstName(female, random, names(house)), race, NpcSocial.PERSONALITIES.get(random.nextInt(NpcSocial.PERSONALITIES.size())), female,
                4 + random.nextInt(5), Optional.empty(), race.equals(Breed.RACE) ? Optional.of(Breed.of(id)) : Optional.empty(), Optional.of(Genes.villager(id, race, female, Breed.of(id))));
        house.expected.add(new Expected(child, player.getUUID(), partner, now + DAY / 2));
        rest(house, player.getUUID(), now + (long) REST_DAYS * DAY);
        rest(house, partner, now + (long) REST_DAYS * DAY);
        data.setDirty();
        tell(player.server, house, Component.translatable("kin.medievalrpg.adopting").withStyle(ChatFormatting.LIGHT_PURPLE));
        return null;
    }

    private static void eat(ServerPlayer player) {
        if (!player.isCreative()) player.getInventory().clearOrCountMatchingItems(stack -> stack.is(Items.BREAD), BREAD, player.inventoryMenu.getCraftSlots());
    }

    private static void rest(House house, UUID who, long until) {
        if (house.heads.containsKey(who)) house.heads.get(who).nextChild = until;
        else if (house.members.containsKey(who)) house.members.get(who).nextChild = until;
    }

    private static Set<String> names(House house) {
        var names = new HashSet<String>();
        for (var member : house.members.values()) names.add(member.identity.name());
        return names;
    }

    private void expect(House house, UUID one, UUID other, Genes own, Genes theirs, RandomSource random, long due) {
        boolean female = random.nextBoolean();
        boolean mother = female(house, one);
        var genes = Genes.child(mother ? own : theirs, mother ? theirs : own, female, random);
        var child = NpcIdentity.born(NpcNames.firstName(female, random, names(house)), NpcSocial.PERSONALITIES.get(random.nextInt(NpcSocial.PERSONALITIES.size())), female, genes);
        house.expected.add(new Expected(child, one, other, due));
        setDirty();
    }

    /** Brings {@code coming} into the world by the hearth. */
    @Nullable
    private Member arrive(MinecraftServer server, House house, Expected coming, long now) {
        var level = server.getLevel(house.hearth.dimension());
        if (level == null) return null;
        // The children of a member carry their name, and those of the players that of the house.
        var parent = house.members.get(coming.parentA());
        var member = new Member(UUID.randomUUID(), coming.child(), parent == null || house.heads.containsKey(coming.parentB()) ? house.surname : parent.surname);
        member.parentA = coming.parentA();
        member.parentB = coming.parentB();
        member.nextBirthday = now + year(coming.child().years());
        member.trade = Kinfolk.Trade.any(level.random, member).ordinal();
        house.members.put(member.id, member);
        index.put(member.id, house);
        setDirty();
        var body = Kinfolk.summon(level, member, house.hearth.pos());
        if (body != null) celebrate(body);
        boolean born = coming.child().years() == 0;
        var text = Component.translatable("kin.medievalrpg." + (born ? "born" : "arrived"), member.identity.name()).withStyle(ChatFormatting.LIGHT_PURPLE);
        tell(server, house, text.append(" ").append(describe(member)));
        for (var id : house.heads.keySet()) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer player) Milestones.grant(player, "first_child");
        return member;
    }

    /** What a child has turned out like: whose parts it has and its gifts. */
    static MutableComponent describe(Member member) {
        var genes = member.identity.heritage(member.id);
        var gifts = Component.empty();
        for (int i = 0; i < genes.gifts().size(); i++) gifts.append(i == 0 ? "" : ", ").append(genes.gifts().get(i).title());
        var text = Component.translatable("kin.medievalrpg.gifts", gifts).withStyle(ChatFormatting.GOLD);
        if (!genes.mixed()) return text;
        var parts = Component.empty();
        for (int part = 0; part < Genes.PARTS; part++) {
            parts.append(part == 0 ? "" : ", ").append(Component.translatable("kin.medievalrpg.part." + Genes.PART_NAMES.get(part), race(genes.part(part))));
        }
        return Component.translatable("kin.medievalrpg.mixed", parts).withStyle(ChatFormatting.YELLOW).append(" ").append(text);
    }

    public static Component race(Genes.Strain strain) {
        return strain.race().equals(Breed.RACE) ? strain.breed().title() : Component.translatable("character.medievalrpg.races." + strain.race().getPath());
    }

    // ---- orders

    /** {@code member} goes with {@code player}. */
    @Nullable
    static String follow(ServerPlayer player, Member member) {
        var house = get(player.server).house(player.getUUID());
        if (!member.adult()) return "child";
        if (member.returns > 0) return "wounded";
        if (house.members.values().stream().filter(other -> other != member && !other.gone && player.getUUID().equals(other.leader)).count() >= COMPANIONS) return "companions";
        member.leader = player.getUUID();
        member.missing = PATIENCE;
        get(player.server).setDirty();
        player.displayClientMessage(Component.translatable("kin.medievalrpg.follows", member.identity.name()).withStyle(ChatFormatting.GREEN), true);
        return null;
    }

    @Nullable
    static String stay(ServerPlayer player, Member member) {
        var house = get(player.server).house(player.getUUID());
        if (house.hearth == null) return "no_home";
        member.leader = null;
        member.missing = PATIENCE;
        get(player.server).setDirty();
        player.displayClientMessage(Component.translatable("kin.medievalrpg.goes_home", member.identity.name()).withStyle(ChatFormatting.GREEN), true);
        return null;
    }

    /** {@code member} leaves the house for good, and gives back what they carried. */
    @Nullable
    static String farewell(ServerPlayer player, Member member) {
        var data = get(player.server);
        var house = data.house(player.getUUID());
        if (!member.adult()) return "child";
        if (Kinfolk.find(player.server, member.id) instanceof Villager body) {
            Kinfolk.undress(player, body);
            Kinfolk.withdraw(body, member);
        }
        member.gone = true;
        member.leader = null;
        member.returns = 0;
        member.body = null;
        if (member.partner != null) {
            if (house.heads.containsKey(member.partner)) house.heads.get(member.partner).partner = null;
            else if (house.members.containsKey(member.partner)) house.members.get(member.partner).partner = null;
            member.partner = null;
        }
        data.setDirty();
        tell(player.server, house, Component.translatable("kin.medievalrpg.farewell", member.identity.name()).withStyle(ChatFormatting.GRAY));
        return null;
    }

    public static void act(ServerPlayer player, int action, UUID who) {
        var data = get(player.server);
        var house = data.house(player.getUUID());
        String problem;
        if (action == KinPackets.CHILD) problem = haveChild(player);
        else if (action == KinPackets.ADOPT) problem = adopt(player);
        else {
            var member = house == null ? null : house.members.get(who);
            if (member == null || member.gone) return;
            problem = switch (action) {
                case KinPackets.FOLLOW -> follow(player, member);
                case KinPackets.STAY -> stay(player, member);
                case KinPackets.TRADE -> {
                    member.trade = (member.trade + 1) % Kinfolk.Trade.values().length;
                    member.labour.reset();
                    data.setDirty();
                    yield null;
                }
                case KinPackets.UNDRESS -> {
                    if (!(player.serverLevel().getEntity(member.id) instanceof Villager body) || body.distanceToSqr(player) > 16 * 16) yield "far_member";
                    Kinfolk.undress(player, body);
                    member.body = Kinfolk.copy(body);
                    yield null;
                }
                case KinPackets.FAREWELL -> farewell(player, member);
                default -> null;
            };
        }
        answer(player, problem);
        open(player, false);
    }

    /** Tells {@code player} what went wrong, if anything did. */
    public static boolean answer(ServerPlayer player, @Nullable String problem) {
        if (problem == null) return true;
        var house = get(player.server).house(player.getUUID());
        var text = problem.equals("beds") && house != null ? Component.translatable("kin.medievalrpg.problem.beds", bedsNeeded(house) + 1, beds(player.server, house))
                : Component.translatable("kin.medievalrpg.problem." + problem, problem.equals("bread") ? BREAD : problem.equals("companions") ? COMPANIONS : LOVE);
        player.displayClientMessage(text.withStyle(ChatFormatting.RED), false);
        return false;
    }

    // ---- the hearth

    /** {@code player} makes their home at {@code pos}; the hearth they had is no longer it. */
    public static void settle(ServerPlayer player, BlockPos pos) {
        var data = get(player.server);
        var house = data.found(player);
        house.hearth = GlobalPos.of(player.level().dimension(), pos.immutable());
        data.setDirty();
        tell(player.server, house, Component.translatable("kin.medievalrpg.home", house.surname, beds(player.server, house)).withStyle(ChatFormatting.GOLD));
        Milestones.grant(player, "family_home");
    }

    public static void unsettle(ServerLevel level, BlockPos pos) {
        var data = get(level.getServer());
        var here = GlobalPos.of(level.dimension(), pos);
        for (var house : data.houses.values()) {
            if (!here.equals(house.hearth)) continue;
            house.hearth = null;
            data.setDirty();
            tell(level.getServer(), house, Component.translatable("kin.medievalrpg.no_home").withStyle(ChatFormatting.RED));
        }
    }

    /** Whether the hearth at {@code pos} is of nobody, or of {@code player}. */
    public static boolean opens(ServerPlayer player, BlockPos pos) {
        var data = get(player.server);
        var here = GlobalPos.of(player.level().dimension(), pos);
        for (var house : data.houses.values()) if (here.equals(house.hearth)) return house == data.house(player.getUUID());
        settle(player, pos);
        return true;
    }

    // ---- time

    private static long year(int years) {
        return years < 18 ? Math.max(1, (long) NpcLifeSettings.CHILD_DAYS.get() * DAY / 18) : (long) NpcLifeSettings.DAYS_PER_YEAR.get() * DAY;
    }

    public static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % TURN == 0) get(event.getServer()).turn(event.getServer(), event.getServer().overworld().getGameTime());
    }

    void turn(MinecraftServer server, long now) {
        for (var house : houses.values()) {
            for (var member : house.members.values()) {
                if (member.gone) continue;
                age(server, house, member, now);
                place(server, house, member, now);
            }
            if (house.hearth == null || !awake(server, house)) continue;
            for (var coming : List.copyOf(house.expected)) {
                if (now < coming.due()) continue;
                house.expected.remove(coming);
                arrive(server, house, coming, now);
            }
            if (now / TURN % 30 == 0) grandchildren(server, house, now);
        }
    }

    private static boolean awake(MinecraftServer server, House house) {
        var level = server.getLevel(house.hearth.dimension());
        return level != null && level.isPositionEntityTicking(house.hearth.pos()) && level.areEntitiesLoaded(ChunkPos.asLong(house.hearth.pos()));
    }

    void age(MinecraftServer server, House house, Member member, long now) {
        int years = member.identity.years();
        while (now >= member.nextBirthday && years < 1000) member.nextBirthday += year(++years);
        if (years == member.identity.years()) return;
        boolean grown = !member.adult() && years >= 18;
        member.identity = member.identity.aged(years);
        setDirty();
        if (!grown) return;
        tell(server, house, Component.translatable("kin.medievalrpg.grown", member.identity.name()).withStyle(ChatFormatting.LIGHT_PURPLE));
        for (var id : house.heads.keySet()) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer player) Milestones.grant(player, "grown_child");
    }

    /** Sees to it that {@code member} is where they should be, looking their age. */
    void place(MinecraftServer server, House house, Member member, long now) {
        if (member.returns > now) return;
        var body = Kinfolk.find(server, member.id);
        if (body != null) {
            var known = MedievalVillagers.identity(body).orElse(null);
            if (!member.identity.equals(known)) member.identity = Medievalrpg.villagers().refreshLifeStage(body, member.identity);
        }
        if (member.returns > 0 && house.hearth == null && member.leader == null) {
            // Without a home they come back to whoever is there.
            for (var id : house.heads.keySet()) if (server.getPlayerList().getPlayer(id) != null) member.leader = id;
        }
        ServerLevel level;
        BlockPos where;
        int reach;
        if (member.leader != null) {
            var leader = server.getPlayerList().getPlayer(member.leader);
            if (leader == null || !leader.isAlive() || leader.isSpectator() || leader.tickCount < 60) return;
            level = leader.serverLevel();
            where = leader.blockPosition();
            reach = FOLLOW_REACH;
        } else {
            if (house.hearth == null || !awake(server, house)) return;
            level = server.getLevel(house.hearth.dimension());
            where = house.hearth.pos();
            reach = HOME_REACH;
        }
        if (body != null && body.level() == level && body.blockPosition().closerThan(where, reach)) {
            member.missing = 0;
            return;
        }
        // Not in the middle of a jump or a flight.
        if (member.leader != null && !server.getPlayerList().getPlayer(member.leader).onGround()) return;
        // A body in a chunk that is still loading is not missing.
        if (body == null && ++member.missing < PATIENCE) return;
        if (body != null) Kinfolk.withdraw(body, member);
        boolean healed = member.returns > 0;
        if (Kinfolk.summon(level, member, where) == null) return;
        member.missing = 0;
        member.returns = 0;
        setDirty();
        if (healed) tell(server, house, Component.translatable("kin.medievalrpg.recovered", member.identity.name()).withStyle(ChatFormatting.GREEN));
    }

    /** The couples among the members have children of their own while there are beds. */
    private void grandchildren(MinecraftServer server, House house, long now) {
        for (var mother : List.copyOf(house.members.values())) {
            var father = mother.partner == null ? null : house.members.get(mother.partner);
            if (father == null || mother.gone || father.gone || !mother.identity.female() || father.identity.female() || now < mother.nextChild || mother.returns > 0 || father.returns > 0
                    || mother.leader != null || father.leader != null || roomProblem(server, house) != null) continue;
            expect(house, mother.id, father.id, mother.identity.heritage(mother.id), father.identity.heritage(father.id), server.overworld().random, now + DAY);
            mother.nextChild = father.nextChild = now + (long) KIN_REST_DAYS * DAY;
            tell(server, house, Component.translatable("kin.medievalrpg.expecting_kin", mother.identity.name(), father.identity.name()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
    }

    /** {@code villager} has been beaten: they leave the fight and are back at home when they are well. */
    void wound(ServerLevel level, Villager villager, Member member) {
        long now = level.getServer().overworld().getGameTime();
        member.returns = now + RECOVERY;
        member.leader = null;
        villager.setHealth(villager.getMaxHealth());
        Kinfolk.withdraw(villager, member);
        setDirty();
        tell(level.getServer(), house(member.id), Component.translatable("kin.medievalrpg.wounded", member.identity.name(), RECOVERY / 1_200).withStyle(ChatFormatting.RED));
    }

    /** Of several bodies of somebody, only the last one made stays. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Villager villager) || !Kinfolk.is(villager)) return;
        var member = get(level.getServer()).member(villager.getUUID());
        if (member == null || member.gone || member.returns > 0 || Kinfolk.token(villager) != member.token) event.setCanceled(true);
    }

    public static void onStopped(ServerStoppedEvent event) {
        INVITATIONS.clear();
    }

    // ---- news

    static void tell(MinecraftServer server, House house, Component text) {
        for (var id : house.heads.keySet()) if (server.getPlayerList().getPlayer(id) instanceof ServerPlayer player) player.displayClientMessage(text, false);
    }

    private static void celebrate(Entity one) {
        if (!(one.level() instanceof ServerLevel level)) return;
        level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, one.getX(), one.getY() + one.getBbHeight() + 0.2, one.getZ(), 10, 0.5, 0.4, 0.5, 0);
        level.playSound(null, one, SoundEvents.PLAYER_LEVELUP, SoundSource.NEUTRAL, 0.5F, 1.6F);
    }

    /** Sends the family to its screen; {@code show} opens it. */
    public static void open(ServerPlayer player, boolean show) {
        KinPackets.send(player, get(player.server).state(player, show));
    }

    KinPackets.State state(ServerPlayer player, boolean show) {
        var house = found(player);
        long now = player.server.overworld().getGameTime();
        var ages = new HashMap<UUID, Integer>();
        for (var id : house.heads.keySet()) ages.put(id, 0);
        // As many rounds as generations there can be.
        for (int round = 0; round < house.members.size() + 1; round++) {
            for (var member : house.members.values()) {
                if (ages.containsKey(member.id)) continue;
                int above = Math.max(ages.getOrDefault(member.parentA, -9), ages.getOrDefault(member.parentB, -9));
                if (above > -9) ages.put(member.id, above + 1);
                else if (member.partner != null && ages.containsKey(member.partner)) ages.put(member.id, ages.get(member.partner));
            }
        }
        var people = new ArrayList<KinPackets.Person>();
        house.heads.forEach((id, head) -> people.add(new KinPackets.Person(id, head.name, 0, 0, Optional.empty(), Optional.empty(), Optional.ofNullable(head.partner), KinPackets.PLAYER, 0, Optional.empty(), head.race)));
        var population = NpcPopulation.get(player.server.overworld());
        for (var member : house.members.values()) {
            if (people.size() >= KinPackets.MOST) break;
            int state = member.gone ? KinPackets.GONE : member.returns > now ? KinPackets.WOUNDED : member.leader != null ? KinPackets.ALONG : KinPackets.HOME;
            people.add(new KinPackets.Person(member.id, member.fullName(), member.identity.years(), ages.getOrDefault(member.id, 0), Optional.ofNullable(member.parentA), Optional.ofNullable(member.parentB),
                    Optional.ofNullable(member.partner), state, member.trade, Optional.of(member.identity.genes().isPresent() ? member.identity : member.identity.with(member.identity.heritage(member.id))), member.identity.race()));
            // The parents of whoever married a player, if anybody knows of them.
            if (ages.getOrDefault(member.id, 1) != 0) continue;
            for (var parent : new UUID[]{member.parentA, member.parentB}) {
                var elder = parent == null || ages.containsKey(parent) ? null : population.residents.get(parent);
                if (elder == null || people.size() >= KinPackets.MOST) continue;
                people.add(new KinPackets.Person(elder.id, elder.identity.name() + " " + elder.surname, elder.identity.years(), -1, Optional.empty(), Optional.empty(), Optional.empty(),
                        elder.alive ? KinPackets.ELSEWHERE : KinPackets.DEAD, 0, Optional.empty(), elder.identity.race()));
            }
        }
        String child = childProblem(player, false), adopt = childProblem(player, true);
        return new KinPackets.State(show, house.surname, house.hearth != null, beds(player.server, house), bedsNeeded(house), house.expected.size(), child == null ? "" : child, adopt == null ? "" : adopt, people);
    }

    // ---- for trying things out

    /** Makes everybody of the house of {@code player} grow up at once, and those to come arrive. */
    public static int hasten(ServerPlayer player) {
        var data = get(player.server);
        var house = data.house(player.getUUID());
        if (house == null) return 0;
        long now = player.server.overworld().getGameTime();
        int done = 0;
        for (var member : house.members.values()) {
            if (member.adult()) continue;
            member.identity = member.identity.aged(17);
            member.nextBirthday = now;
            done++;
        }
        for (int i = 0; i < house.expected.size(); i++, done++) {
            var coming = house.expected.get(i);
            house.expected.set(i, new Expected(coming.child(), coming.parentA(), coming.parentB(), now));
        }
        for (var head : house.heads.values()) head.nextChild = now;
        for (var member : house.members.values()) member.nextChild = Math.min(member.nextChild, now);
        data.setDirty();
        return done;
    }

    // ---- the file

    private static <T> void put(CompoundTag tag, String key, Codec<T> codec, @Nullable T value) {
        if (value != null) codec.encodeStart(NbtOps.INSTANCE, value).ifSuccess(encoded -> tag.put(key, encoded));
    }

    private static void put(CompoundTag tag, String key, @Nullable UUID value) {
        if (value != null) tag.putUUID(key, value);
    }

    @Nullable
    private static UUID id(CompoundTag tag, String key) {
        return tag.hasUUID(key) ? tag.getUUID(key) : null;
    }

    static Families load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new Families();
        for (var element : tag.getList("houses", Tag.TAG_COMPOUND)) {
            var row = (CompoundTag) element;
            var house = new House(row.getUUID("id"));
            house.surname = row.getString("surname");
            if (row.contains("hearth")) house.hearth = GlobalPos.CODEC.parse(NbtOps.INSTANCE, row.get("hearth")).result().orElse(null);
            for (var one : row.getList("heads", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) one;
                var head = new Head();
                head.name = entry.getString("name");
                var race = ResourceLocation.tryParse(entry.getString("race"));
                if (race != null) head.race = race;
                head.female = entry.getBoolean("female");
                head.partner = id(entry, "partner");
                head.nextChild = entry.getLong("next_child");
                house.heads.put(entry.getUUID("id"), head);
            }
            for (var one : row.getList("members", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) one;
                NpcIdentity.CODEC.parse(NbtOps.INSTANCE, entry.get("identity")).ifSuccess(identity -> {
                    var member = new Member(entry.getUUID("id"), identity, entry.getString("surname"));
                    member.parentA = id(entry, "parent_a");
                    member.parentB = id(entry, "parent_b");
                    member.partner = id(entry, "partner");
                    member.leader = id(entry, "leader");
                    member.nextBirthday = entry.getLong("next_birthday");
                    member.nextChild = entry.getLong("next_child");
                    member.nextWork = entry.getLong("next_work");
                    member.returns = entry.getLong("returns");
                    member.gone = entry.getBoolean("gone");
                    member.trade = Math.clamp(entry.getInt("trade"), 0, Kinfolk.Trade.values().length - 1);
                    member.token = entry.getInt("token");
                    member.body = entry.contains("body") ? entry.getCompound("body") : null;
                    house.members.put(member.id, member);
                });
            }
            for (var one : row.getList("expected", Tag.TAG_COMPOUND)) {
                var entry = (CompoundTag) one;
                NpcIdentity.CODEC.parse(NbtOps.INSTANCE, entry.get("child")).ifSuccess(child ->
                        house.expected.add(new Expected(child, entry.getUUID("parent_a"), id(entry, "parent_b"), entry.getLong("due"))));
            }
            if (house.heads.isEmpty()) continue;
            data.houses.put(house.id, house);
            for (var id : house.heads.keySet()) data.index.put(id, house);
            for (var id : house.members.keySet()) data.index.put(id, house);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var all = new ListTag();
        for (var house : houses.values()) {
            var row = new CompoundTag();
            row.putUUID("id", house.id);
            row.putString("surname", house.surname);
            put(row, "hearth", GlobalPos.CODEC, house.hearth);
            var heads = new ListTag();
            house.heads.forEach((id, head) -> {
                var entry = new CompoundTag();
                entry.putUUID("id", id);
                entry.putString("name", head.name);
                entry.putString("race", head.race.toString());
                entry.putBoolean("female", head.female);
                put(entry, "partner", head.partner);
                entry.putLong("next_child", head.nextChild);
                heads.add(entry);
            });
            row.put("heads", heads);
            var members = new ListTag();
            for (var member : house.members.values()) {
                var entry = new CompoundTag();
                entry.putUUID("id", member.id);
                put(entry, "identity", NpcIdentity.CODEC, member.identity);
                entry.putString("surname", member.surname);
                put(entry, "parent_a", member.parentA);
                put(entry, "parent_b", member.parentB);
                put(entry, "partner", member.partner);
                put(entry, "leader", member.leader);
                entry.putLong("next_birthday", member.nextBirthday);
                entry.putLong("next_child", member.nextChild);
                entry.putLong("next_work", member.nextWork);
                entry.putLong("returns", member.returns);
                entry.putBoolean("gone", member.gone);
                entry.putInt("trade", member.trade);
                entry.putInt("token", member.token);
                if (member.body != null) entry.put("body", member.body);
                members.add(entry);
            }
            row.put("members", members);
            var expected = new ListTag();
            for (var coming : house.expected) {
                var entry = new CompoundTag();
                put(entry, "child", NpcIdentity.CODEC, coming.child());
                entry.putUUID("parent_a", coming.parentA());
                put(entry, "parent_b", coming.parentB());
                entry.putLong("due", coming.due());
                expected.add(entry);
            }
            row.put("expected", expected);
            all.add(row);
        }
        tag.put("houses", all);
        return tag;
    }
}
