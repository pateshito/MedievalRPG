package rpg.medievalrpg.stronghold;

import com.mojang.authlib.GameProfile;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.TrialSpawnerBlockEntity;
import net.minecraft.world.level.block.entity.vault.VaultBlockEntity;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.npc.GuildCatalog;
import rpg.medievalrpg.npc.NpcGuilds;

import java.util.UUID;

/** The dungeons under the halls of the guilds: their cages, their traps, the altar and what the founders leave. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class HallTests {
    private static final String PLATFORM = "rpg_platform";

    private HallTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    /** Every cage knows its monsters and gives a seal; every vault asks for the key of the founders and has a treasure. */
    @GameTest(template = PLATFORM)
    public static void cagesAndVaultsAreReady(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 4));
        for (var guild : GuildHalls.Guild.values()) {
            int cages = 0, vaults = 0;
            for (var filled : StrongholdPlans.draw(new StrongholdPlans.Key(guild.plan(), 9)).filled) {
                boolean vault = filled.tag().contains("config");
                level.setBlockAndUpdate(at, (vault ? Blocks.VAULT : Blocks.TRIAL_SPAWNER).defaultBlockState());
                var entity = level.getBlockEntity(at);
                entity.loadWithComponents(filled.tag().copy(), level.registryAccess());
                if (entity instanceof TrialSpawnerBlockEntity cage) {
                    var config = cage.getTrialSpawner().getNormalConfig();
                    check(config.totalMobs() >= 5 && !config.spawnPotentialsDefinition().isEmpty(), guild + " has a cage without monsters");
                    check(config.lootTablesToEject().unwrap().stream().allMatch(table -> table.data().location().getPath().equals("spawners/guild_seal")), guild + " has a cage without seals");
                    for (var one : config.spawnPotentialsDefinition().unwrap()) check(EntityType.by(one.data().getEntityToSpawn()).isPresent(), "no such monster: " + one.data().getEntityToSpawn());
                    cages++;
                } else if (entity instanceof VaultBlockEntity box) {
                    check(box.getConfig().keyItem().is(GuildHalls.key()), "the vault of the " + guild + " opens with " + box.getConfig().keyItem());
                    check(level.getServer().reloadableRegistries().getLootTable(box.getConfig().lootTable()) != net.minecraft.world.level.storage.loot.LootTable.EMPTY, "the vault of the " + guild + " is empty");
                    vaults++;
                }
            }
            check(cages == 3 && vaults == 1, guild + " have " + cages + " cages and " + vaults + " vaults");
        }
        level.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    /** Who beats what comes out of a cage gets a seal. */
    @GameTest(template = PLATFORM, timeoutTicks = 1200)
    public static void aWonRoomGivesASeal(GameTestHelper helper) {
        var level = helper.getLevel();
        var at = helper.absolutePos(new BlockPos(4, 2, 4));
        var filled = StrongholdPlans.draw(new StrongholdPlans.Key(GuildHalls.Guild.ADVENTURERS.plan(), 9)).filled.stream().filter(one -> !one.tag().contains("config")).findFirst().orElseThrow();
        level.setBlockAndUpdate(at, Blocks.TRIAL_SPAWNER.defaultBlockState());
        var cage = (TrialSpawnerBlockEntity) level.getBlockEntity(at);
        cage.loadWithComponents(filled.tag().copy(), level.registryAccess());
        cage.getTrialSpawner().overridePeacefulAndMobSpawnRule();
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-delver"));
        TestPlayers.moveTo(helper, player, 7, 2, 7);
        player.setInvulnerable(true);
        var room = new AABB(at).inflate(7);
        var killed = new java.util.HashSet<UUID>();
        helper.onEachTick(() -> {
            for (var mob : level.getEntitiesOfClass(Mob.class, room, mob -> mob.isAlive() && (mob.getType() == EntityType.ZOMBIE || mob.getType() == EntityType.HUSK))) if (mob.tickCount > 5) {
                killed.add(mob.getUUID());
                mob.kill();
            }
        });
        helper.succeedWhen(() -> {
            boolean seal = player.getInventory().countItem(GuildHalls.seal()) > 0 || !level.getEntitiesOfClass(ItemEntity.class, room, item -> item.getItem().is(GuildHalls.seal())).isEmpty();
            check(seal, "no seal after " + killed.size() + " monsters, " + level.getBlockState(at));
            check(killed.size() == 5, "it took " + killed.size() + " monsters");
            TestPlayers.leave(player);
        });
    }

    /** The traps are built ready to go off: whoever touches the thread is shot at. */
    @GameTest(template = PLATFORM, timeoutTicks = 100)
    public static void threadsLetTheArrowsLoose(GameTestHelper helper) {
        var level = helper.getLevel();
        var b = StrongholdPlans.draw(new StrongholdPlans.Key(GuildHalls.Guild.ADVENTURERS.plan(), 9));
        var first = b.traps.get(0).at();
        var second = b.traps.get(1).at();
        var middle = new BlockPos((first.getX() + second.getX()) / 2, first.getY() - 1, (first.getZ() + second.getZ()) / 2);
        // The way the world does it, without telling the neighbours.
        for (int x = -4; x <= 4; x++) for (int z = -4; z <= 4; z++) for (int y = -1; y <= 3; y++) {
            var state = b.turned(middle.getX() + x, middle.getY() + y, middle.getZ() + z);
            if (state != null) level.setBlock(helper.absolutePos(new BlockPos(4 + x, 2 + y, 4 + z)), state, 2 | 16);
        }
        for (var trap : new Blueprint.Chest[] {b.traps.get(0), b.traps.get(1)}) {
            var at = helper.absolutePos(new BlockPos(4, 2, 4).offset(trap.at().subtract(middle)));
            net.minecraft.world.RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), at, trap.loot());
        }
        var thread = new BlockPos(4, 2, 4);
        helper.assertBlockPresent(Blocks.TRIPWIRE, thread);
        helper.runAfterDelay(5, () -> helper.spawn(EntityType.IRON_GOLEM, thread));
        helper.succeedWhen(() -> check(!level.getEntitiesOfClass(AbstractArrow.class, new AABB(helper.absolutePos(thread)).inflate(5)).isEmpty(), "nobody shot"));
    }

    /** Three seals call the founder, once; and beating them gives the key and good name in the guild. */
    @GameTest(template = PLATFORM, timeoutTicks = 200)
    public static void theAltarCallsTheFounder(GameTestHelper helper) {
        var level = helper.getLevel();
        var altar = helper.absolutePos(new BlockPos(4, 2, 4));
        level.setBlockAndUpdate(altar, GuildHalls.altar(GuildHalls.Guild.SMITHS));
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), "rpg-sealbearer"));
        TestPlayers.moveTo(helper, player, 1, 2, 1);
        player.setInvulnerable(true);
        var village = helper.absolutePos(new BlockPos(0, 1, 0));
        check(NpcGuilds.join(player, village, GuildCatalog.SMITHS), "joining the smiths failed");
        var near = new AABB(altar).inflate(12);
        java.util.function.Supplier<java.util.List<Lord>> founders = () -> level.getEntitiesOfClass(Lord.class, near, lord -> lord.kind() == LordKind.FORGE_MASTER && lord.isAlive());
        player.getInventory().add(new ItemStack(GuildHalls.seal(), 2));
        GuildHalls.call(player, altar, GuildHalls.Guild.SMITHS);
        check(founders.get().isEmpty() && player.getInventory().countItem(GuildHalls.seal()) == 2, "two seals were enough");
        player.getInventory().add(new ItemStack(GuildHalls.seal(), 4));
        GuildHalls.call(player, altar, GuildHalls.Guild.SMITHS);
        check(founders.get().size() == 1 && player.getInventory().countItem(GuildHalls.seal()) == 3, "the altar did not answer");
        GuildHalls.call(player, altar, GuildHalls.Guild.SMITHS);
        check(founders.get().size() == 1 && player.getInventory().countItem(GuildHalls.seal()) == 3, "the altar answered twice");
        var founder = founders.get().getFirst();
        check(!founder.isAlliedTo(player), "the founder is a friend");
        founder.hurt(level.damageSources().genericKill(), Float.MAX_VALUE);
        check(!founder.isAlive(), "the founder does not die");
        check(player.getInventory().countItem(GuildHalls.key()) == 1, "no key for who was there");
        check(NpcGuilds.reputation(level.getServer(), village, GuildCatalog.SMITHS, player.getUUID()) == GuildHalls.GLORY, "the guild heard nothing");
        TestPlayers.leave(player);
        level.setBlockAndUpdate(altar, Blocks.AIR.defaultBlockState());
        helper.succeed();
    }

    /** The founders are of neither side: both may fight them, and both are told of their hall. */
    @GameTest(template = PLATFORM)
    public static void foundersServeNobody(GameTestHelper helper) {
        for (var guild : GuildHalls.Guild.values()) {
            var kind = LordKind.of(guild);
            check(kind.founder() && Foes.founder("medievalrpg:" + kind.id()), guild + " have no founder");
            var lord = helper.spawn(Strongholds.lord(kind), new BlockPos(4, 2, 4));
            check(!rpg.medievalrpg.player.character.Sides.legion(lord), kind + " serves the Legion");
            check(GuildCatalog.DEFAULT.contracts().stream().anyMatch(contract -> contract.guild().equals(guild.theme) && contract.target().equals("medievalrpg:" + kind.id())), "no contract for " + kind);
            lord.discard();
        }
        helper.succeed();
    }
}
