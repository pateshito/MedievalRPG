package rpg.medievalrpg.player.progression;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.NetherWartBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.damagesource.DamageTypes;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;

import rpg.medievalrpg.player.training.TrainingService;
import rpg.medievalrpg.player.training.TrainingTrack;

import java.util.Set;
import java.util.function.Supplier;

/**
 * General RPG XP from real activities (DISEÑO_PROGRESION.md, section 2): monsters by their health, ores by rarity,
 * mature crops, fishing and trading with residents. Amounts come from {@link XpSources}.
 */
public final class XpRewards {
    static final String MONSTER_AWARDED = "medievalrpg:combat_xp_awarded";
    static final String TRADE_DAY = "medievalrpg:trade_xp_day";
    static final String TRADE_COUNT = "medievalrpg:trade_xp_count";
    private static final long DAY = 24_000;
    /** Spawns that cannot be farmed with spawners, eggs or commands. */
    private static final Set<MobSpawnType> REWARDED_SPAWNS = Set.of(MobSpawnType.NATURAL, MobSpawnType.CHUNK_GENERATION,
            MobSpawnType.STRUCTURE, MobSpawnType.PATROL, MobSpawnType.EVENT, MobSpawnType.JOCKEY,
            MobSpawnType.TRIAL_SPAWNER);
    private final ProgressionService progression;
    private final Supplier<XpSources> sources;

    public XpRewards(ProgressionService progression, Supplier<XpSources> sources) {
        this.progression = progression;
        this.sources = sources;
    }

    private boolean award(ServerPlayer player, int amount) {
        if (amount <= 0 || player instanceof FakePlayer || player.isCreative() || player.isSpectator()) {
            return false;
        }
        return progression.awardXp(player, amount);
    }

    public void onMonsterDeath(LivingDeathEvent event) {
        var source = event.getSource();
        if (!(event.getEntity() instanceof Mob mob) || !(mob instanceof Enemy) || !rewardedSpawn(mob)
                || !(source.getEntity() instanceof ServerPlayer player)
                || mob.getPersistentData().getBoolean(MONSTER_AWARDED)) {
            return;
        }
        boolean melee = source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK);
        boolean arrow = source.getDirectEntity() instanceof AbstractArrow;
        // The blows and shots of a steam robot are its rider's work.
        boolean robot = source.getDirectEntity() instanceof rpg.medievalrpg.robot.SteamRobot
                || source.getDirectEntity() instanceof rpg.medievalrpg.robot.ScrapShot;
        // So are the staff of a hunter and what the essences in their gear do.
        boolean hunt = rpg.medievalrpg.hunter.HunterPowers.striking();
        int xp = sources.get().monsterXp(mob.getMaxHealth());
        if ((melee || arrow || robot || hunt) && award(player, xp)) {
            mob.getPersistentData().putBoolean(MONSTER_AWARDED, true);
            // Fighting together takes nothing from who strikes the last blow.
            for (var mate : rpg.medievalrpg.party.Parties.mates(player, rpg.medievalrpg.party.Parties.NEAR)) award(mate, Math.max(1, xp / 2));
        }
    }

    /** Whether {@code mob} came into the world in a way that cannot be farmed. */
    public static boolean rewardedSpawn(LivingEntity mob) {
        // Bosses are added to the world without a spawn type; both are summoned or fought only once in a while.
        if (mob instanceof WitherBoss || mob instanceof EnderDragon) {
            return true;
        }
        return mob instanceof Mob spawned && spawned.getSpawnType() != null && REWARDED_SPAWNS.contains(spawned.getSpawnType());
    }

    /** A block broken by a player that was not placed by a player (checked by the caller). */
    public void onHarvest(ServerPlayer player, BlockState state, ItemStack tool) {
        var xp = sources.get();
        if (state.is(Tags.Blocks.ORES)) {
            if (!state.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(state)) {
                award(player, professional(player, TrainingTrack.MINING,
                        xp.oreXp(BuiltInRegistries.BLOCK.getKey(state.getBlock()), true)));
            }
        } else if (matureCrop(state)) {
            award(player, professional(player, TrainingTrack.FARMING, xp.cropXp()));
        }
    }

    public static boolean matureCrop(BlockState state) {
        var block = state.getBlock();
        if (block instanceof CropBlock crop) {
            return crop.isMaxAge(state);
        }
        if (block instanceof NetherWartBlock) {
            return state.getValue(NetherWartBlock.AGE) >= NetherWartBlock.MAX_AGE;
        }
        if (block instanceof CocoaBlock) {
            return state.getValue(CocoaBlock.AGE) >= CocoaBlock.MAX_AGE;
        }
        return false;
    }

    public void onItemFished(ItemFishedEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        var xp = sources.get();
        boolean treasure = event.getDrops().stream().anyMatch(XpRewards::treasure);
        award(player, treasure ? xp.fishingTreasureXp() : xp.fishingXp());
    }

    static boolean treasure(ItemStack stack) {
        return stack.is(Items.ENCHANTED_BOOK) || stack.is(Items.NAME_TAG) || stack.is(Items.SADDLE)
                || stack.is(Items.NAUTILUS_SHELL) || stack.isEnchanted();
    }

    /**
     * A completed purchase or sale with a resident. Limited per in-game day so trades cannot be farmed. Returns true
     * if the trade was within the limit, so the trading profession can use the same limit.
     */
    public boolean onTrade(ServerPlayer player) {
        if (player instanceof FakePlayer || player.isCreative() || player.isSpectator()) {
            return false;
        }
        var xp = sources.get();
        var data = player.getPersistentData();
        long day = player.serverLevel().getGameTime() / DAY;
        int count = data.getLong(TRADE_DAY) == day ? data.getInt(TRADE_COUNT) : 0;
        if (count >= xp.tradeDailyLimit()) {
            return false;
        }
        data.putLong(TRADE_DAY, day);
        data.putInt(TRADE_COUNT, count + 1);
        award(player, professional(player, TrainingTrack.TRADING, xp.tradeXp()));
        return true;
    }

    /** {@code amount} times the profession multiplier when the player has learned {@code track}. */
    public int professional(ServerPlayer player, TrainingTrack track, int amount) {
        return TrainingService.knows(player, track)
                ? (int) Math.min(XpSources.REWARD_LIMIT, Math.round(amount * sources.get().professionMultiplier()))
                : amount;
    }
}
