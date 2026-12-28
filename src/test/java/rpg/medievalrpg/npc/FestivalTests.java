package rpg.medievalrpg.npc;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.networking.WarPackets;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.TestSettlement;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** The feasts of the villages: their calendar, the square dressed and as it was, the three games and what the tokens buy. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class FestivalTests {
    private static final String PLATFORM = "rpg_platform";
    private static final int RADIUS = 10;

    private FestivalTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer join(GameTestHelper helper, String name, Side side) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 4, 2, 4);
        var identity = new CharacterIdentity(name, ResourceLocation.fromNamespaceAndPath("medievalrpg", side == Side.EVIL ? "orc" : "human"), ResourceLocation.fromNamespaceAndPath("medievalrpg", "warrior")).withSide(side);
        player.setData(ModAttachments.PLAYER_PROFILE, player.getData(ModAttachments.PLAYER_PROFILE).createCharacter(identity).orElseThrow());
        return player;
    }

    /** A village of {@code race} on flat ground wide enough for the stalls. */
    private static BlockPos village(GameTestHelper helper, String race) {
        var level = helper.getLevel();
        var center = helper.absolutePos(new BlockPos(4, 2, 4));
        for (var pos : BlockPos.betweenClosed(center.offset(-14, -1, -14), center.offset(14, -1, 14))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 2 | 16);
        for (var pos : BlockPos.betweenClosed(center.offset(-14, 0, -14), center.offset(14, 8, 14))) level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2 | 16);
        TestSettlement.add(level, center, race, RADIUS);
        return center;
    }

    private static Map<BlockPos, BlockState> square(ServerLevel level, BlockPos center) {
        var all = new HashMap<BlockPos, BlockState>();
        for (var pos : BlockPos.betweenClosed(center.offset(-14, -1, -14), center.offset(14, 8, 14))) all.put(pos.immutable(), level.getBlockState(pos));
        return all;
    }

    private static void feast(ServerLevel level, BlockPos center) {
        Festival.begin(level, Settlements.get(level).at(center).orElseThrow(), 6_000);
    }

    private static void clean(GameTestHelper helper, BlockPos center, ServerPlayer... players) {
        Festival.end(helper.getLevel(), center);
        TestSettlement.remove(helper.getLevel(), center);
        for (var player : players) TestPlayers.leave(player);
    }

    private static java.util.List<net.minecraft.world.entity.item.ItemEntity> dropped(GameTestHelper helper) {
        return helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(4, 2, 4))).inflate(18));
    }

    private static int tokens(ServerPlayer player) {
        return player.getInventory().countItem(FestivalGoods.token());
    }

    /** Each village feasts once in as many days as it is said, and not all on the same one. */
    @GameTest(template = PLATFORM)
    public static void eachVillageHasItsDay(GameTestHelper helper) {
        int every = NpcLifeSettings.FESTIVAL_DAYS.get();
        var days = new java.util.HashSet<Long>();
        for (int k = 0; k < 40; k++) {
            var village = new BlockPos(k * 613 - 9_000, 70, 4_000 - k * 377);
            long first = -1;
            int count = 0;
            for (long day = 1; day <= every * 3L; day++) if (Festival.dayOf(village, day)) {
                if (first < 0) first = day;
                count++;
            }
            check(count == 3, "a village feasts " + count + " times in three rounds");
            days.add(first);
        }
        check(days.size() > every / 2, "only " + days.size() + " different days");
        helper.succeed();
    }

    /** The stalls and the poles go up, tell who asks what there is to do, and leave the square as it was, but for what others built. */
    @GameTest(template = PLATFORM, batch = "festival_square")
    public static void theSquareIsDressedAndLeftAsItWas(GameTestHelper helper) {
        var level = helper.getLevel();
        // What the tests next to this one left on the ground is not of the feast.
        var others = java.util.Set.copyOf(dropped(helper));
        for (var custom : new String[]{"human", "orc"}) {
            var center = village(helper, custom);
            var before = square(level, center);
            var player = join(helper, "rpg-guest", Side.GOOD);
            var foe = join(helper, "rpg-gatecrasher", Side.EVIL);
            feast(level, center);
            var during = square(level, center);
            var stalls = during.entrySet().stream().filter(entry -> entry.getValue().is(FestivalGoods.stall())).map(Map.Entry::getKey).toList();
            check(stalls.size() == 9, "there are " + stalls.size() + " counters");
            check(during.values().stream().filter(state -> state.is(Blocks.LANTERN)).count() >= 8, "it is dark");
            check(Festival.today(level, center) && WarPackets.chart(level).places().stream().anyMatch(place -> place.pos().equals(center) && place.is(WarPackets.FEASTS)), "the map does not show the feast");
            var stall = stalls.getFirst();
            player.teleportTo(stall.getX() + 0.5, stall.getY() + 1, stall.getZ() + 0.5);
            foe.teleportTo(stall.getX() + 0.5, stall.getY() + 1, stall.getZ() + 0.5);
            var village = Settlements.get(level).at(center).orElseThrow();
            var board = FestivalGoods.board(player, village, stall);
            check(board.games().size() == 3 && board.games().stream().filter(game -> game.prize() == FestivalGames.prize(true)).count() == 1, "the board is wrong: " + board);
            FestivalGoods.choose(foe, stall, 0);
            check(!FestivalGames.playing(foe), "one of the Legion plays");
            FestivalGoods.choose(player, stall, 0);
            check(FestivalGames.playing(player), "the guest cannot play");
            // Somebody puts something of their own there in the meantime.
            var own = center.offset(1, 0, 1);
            level.setBlockAndUpdate(own, Blocks.GOLD_BLOCK.defaultBlockState());
            before.put(own, Blocks.GOLD_BLOCK.defaultBlockState());
            clean(helper, center, player, foe);
            check(!FestivalGames.playing(player), "the game goes on after the feast");
            var after = square(level, center);
            for (var entry : before.entrySet()) check(after.get(entry.getKey()) == entry.getValue(), entry.getKey() + " was " + entry.getValue() + " and is " + after.get(entry.getKey()));
            level.setBlockAndUpdate(own, Blocks.AIR.defaultBlockState());
        }
        helper.runAfterDelay(3, () -> {
            var left = dropped(helper).stream().filter(one -> !others.contains(one)).map(one -> one.getItem() + " at " + helper.relativePos(one.blockPosition())).toList();
            check(left.isEmpty(), "the feast leaves " + left);
            helper.succeed();
        });
    }

    /** Balls that go through a balloon burst it, and at the end there are tokens and no lent balls. */
    @GameTest(template = PLATFORM, batch = "festival_targets", timeoutTicks = 1_200)
    public static void balloonsBurstAndPay(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = village(helper, "elf");
        feast(level, center);
        var player = join(helper, "rpg-slinger", Side.GOOD);
        player.getInventory().add(new ItemStack(Items.SNOWBALL, 3));
        check(FestivalGames.begin(player, Settlements.get(level).at(center).orElseThrow(), FestivalGames.Kind.TARGETS) == null, "the game does not begin");
        check(player.getInventory().countItem(Items.SNOWBALL) >= 19, "no balls to throw");
        var game = (FestivalGames.Shooting) FestivalGames.game(player);
        helper.onEachTick(() -> {
            if (!FestivalGames.playing(player) || level.getGameTime() % 12 != 0 || game.balloons.isEmpty()) return;
            // Straight at one of them, from below.
            var at = game.balloons.getFirst().body.position();
            var ball = new Snowball(level, at.x, at.y - 1.2, at.z);
            ball.setOwner(player);
            ball.setDeltaMovement(0, 1, 0);
            level.addFreshEntity(ball);
        });
        helper.succeedWhen(() -> {
            check(!FestivalGames.playing(player), "it is still on, with " + game.mark());
            check(game.mark() >= 20, "only " + game.mark() + " points");
            check(tokens(player) == FestivalGames.prize(true), "the elves, who love it, gave " + tokens(player));
            check(player.getInventory().countItem(Items.SNOWBALL) == 3, "there are " + player.getInventory().countItem(Items.SNOWBALL) + " snowballs left");
            check(game.balloons.stream().allMatch(balloon -> balloon.body.isRemoved()), "balloons stay in the sky");
            clean(helper, center, player);
        });
    }

    /** A lap goes through every mark in turn; the same time gives nothing again, and a flyer passes none. */
    @GameTest(template = PLATFORM, batch = "festival_race", timeoutTicks = 600)
    public static void aLapGivesTokensOnce(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = village(helper, "dwarf");
        feast(level, center);
        var village = Settlements.get(level).at(center).orElseThrow();
        var player = join(helper, "rpg-runner", Side.GOOD);
        check(FestivalGames.begin(player, village, FestivalGames.Kind.RACE) == null, "the race does not begin");
        check("playing".equals(FestivalGames.begin(player, village, FestivalGames.Kind.TARGETS)), "two games at once");
        var way = new java.util.ArrayList<>(((FestivalGames.Race) FestivalGames.game(player)).way);
        check(way.size() > FestivalGames.GATES, "the lap has only " + way.size() + " marks");
        int[] laps = {0};
        helper.onEachTick(() -> {
            if (!FestivalGames.playing(player)) {
                if (laps[0]++ == 0) {
                    check(tokens(player) == FestivalGames.prize(false), "the lap gave " + tokens(player));
                    way.clear();
                    FestivalGames.begin(player, village, FestivalGames.Kind.RACE);
                    way.addAll(((FestivalGames.Race) FestivalGames.game(player)).way);
                }
                return;
            }
            if (level.getGameTime() % 3 == 0 && !way.isEmpty()) {
                var gate = way.removeFirst();
                player.teleportTo(gate.getX() + 0.5, gate.getY(), gate.getZ() + 0.5);
            }
        });
        helper.succeedWhen(() -> {
            check(laps[0] >= 2, "laps: " + laps[0]);
            check(tokens(player) == FestivalGames.prize(false), "the second lap gave more: " + tokens(player));
            clean(helper, center, player);
        });
    }

    /** Three rivals, one after another, and nobody dies, neither they nor the player; hitting them is no crime. */
    @GameTest(template = PLATFORM, batch = "festival_tournament", timeoutTicks = 1_200)
    public static void theTournamentKillsNobody(GameTestHelper helper) {
        var level = helper.getLevel();
        var center = village(helper, "human");
        feast(level, center);
        var village = Settlements.get(level).at(center).orElseThrow();
        var player = join(helper, "rpg-champion", Side.GOOD);
        var other = join(helper, "rpg-meddler", Side.GOOD);
        check(FestivalGames.begin(player, village, FestivalGames.Kind.TOURNAMENT) == null, "the tournament does not begin");
        check("taken".equals(FestivalGames.begin(other, village, FestivalGames.Kind.TOURNAMENT)), "two fights in one square");
        var rivals = new java.util.LinkedHashSet<UUID>();
        boolean[] lost = {false};
        helper.onEachTick(() -> {
            if (!(FestivalGames.game(player) instanceof FestivalGames.Tournament game) || game.rival == null) return;
            var rival = game.rival;
            if (rivals.add(rival.getUUID())) {
                rival.hurt(level.damageSources().playerAttack(other), 5);
                check(rival.getHealth() == rival.getMaxHealth(), "others may meddle");
            }
            if (!lost[0]) {
                rival.invulnerableTime = 0;
                rival.hurt(level.damageSources().playerAttack(player), 15);
            } else {
                player.invulnerableTime = 0;
                player.hurt(level.damageSources().mobAttack(rival), 12);
                check(player.isAlive(), "the player died");
            }
        });
        helper.succeedWhen(() -> {
            check(!FestivalGames.playing(player), "still fighting after " + rivals.size());
            check(rivals.size() == 3 || lost[0], "only " + rivals.size() + " rivals");
            check(NpcLaw.notoriety(level, center, player.getUUID()) == 0, "it was taken for a crime");
            check(tokens(player) == FestivalGames.prize(false), "the tournament gave " + tokens(player));
            if (!lost[0]) {
                lost[0] = true;
                FestivalGames.begin(player, village, FestivalGames.Kind.TOURNAMENT);
                throw new GameTestAssertException("and now to lose");
            }
            check(player.isAlive() && player.getHealth() >= 4, "the player is left with " + player.getHealth());
            clean(helper, center, player, other);
        });
    }

    /** Every people has a dish of its own that lasts, and the book of the day does not change. */
    @GameTest(template = PLATFORM)
    public static void theGoodsAreOfEachPeople(GameTestHelper helper) {
        var level = helper.getLevel();
        var dishes = new java.util.HashSet<net.minecraft.world.item.Item>();
        var center = helper.absolutePos(new BlockPos(4, 40, 4));
        for (var race : rpg.medievalrpg.village.Culture.all().keySet()) TestSettlement.during(level, center, race, () -> {
            var village = Settlements.get(level).at(center).orElseThrow();
            var goods = FestivalGoods.goods(level, village);
            var dish = goods.getFirst().getResult();
            check(Festival.Custom.of(village).key().equals(race.getPath()), race + " feasts like " + Festival.Custom.of(village));
            check(dishes.add(dish.getItem()) && dish.getFoodProperties(null).effects().stream().allMatch(effect -> effect.effect().getDuration() >= 9_600), race + " cooks " + dish);
            check(ItemStack.matches(goods.get(5).getResult(), FestivalGoods.goods(level, village).get(5).getResult()), "another book each time");
        });
        helper.succeed();
    }
}
