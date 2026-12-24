package rpg.medievalrpg.king;

import com.mojang.logging.LogUtils;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.BossEvent;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityMountEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.npc.NpcIdentity;
import rpg.medievalrpg.npc.NpcLaw;
import rpg.medievalrpg.npc.NpcLifeSettings;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.village.RoyalHall;
import rpg.medievalrpg.village.Settlements;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The king of the capital, at the top of its tower: a villager of any race, {@link #STATURE} times as tall as his
 * people, who stands before his throne. He appears, with his hall, the first time the top of the tower is loaded, also
 * in capitals built before him. Nobody can kill him: outside a duel no blow wounds him, and whoever deals one gets it
 * back, loses trust and has committed a crime. The duel is how he measures a player: it is won by wounding him enough
 * or by lasting long enough, and it stops before the player dies.
 */
public final class King {
    public static final double STATURE = 1.35;
    static final double HEALTH = 500;
    /** Health at which a duel is lost, instead of dying. */
    static final float MERCY = 4;
    static final int BLOW = 10, SLAM = 9, WRATH = 20, TRUST_LOST = 20;
    private static final int BLOW_TICKS = 32, SLAM_TICKS = 160, SLAM_WARNING = 25, AWAY_TICKS = 60, GRACE_TICKS = 100;
    private static final double SLAM_RADIUS = 5;
    private static final String TAG = "medievalrpg:king", POST = "medievalrpg:king_post";

    private static final class Duel {
        final Mob king;
        final UUID player;
        final long start;
        final ServerBossEvent bar;
        float dealt;
        int away;
        long lastBlow;
        boolean beaten;
        /** Whether it is no test but an enemy who came for his life: there is no mercy and no time. */
        final boolean deadly;

        Duel(Mob king, ServerPlayer player, long start, boolean deadly) {
            this.king = king;
            this.deadly = deadly;
            this.player = player.getUUID();
            this.start = start;
            lastBlow = start + 20;
            bar = new ServerBossEvent(king.getDisplayName(), deadly ? BossEvent.BossBarColor.RED : BossEvent.BossBarColor.YELLOW, BossEvent.BossBarOverlay.NOTCHED_10);
            bar.addPlayer(player);
        }
    }

    private static final Map<UUID, Duel> DUELS = new HashMap<>();
    /** When each player's last duel ended or last blow against him was answered: blows already on their way are forgiven. */
    private static final Map<UUID, Long> SPARED = new HashMap<>();
    private final MedievalVillagers villagers;

    public King(MedievalVillagers villagers) {
        this.villagers = villagers;
    }

    public static boolean is(Villager villager) {
        return villager.getPersistentData().getBoolean(TAG);
    }

    public static void mark(Villager villager) {
        villager.getPersistentData().putBoolean(TAG, true);
    }

    private static BlockPos post(Mob king) {
        if (king instanceof Lord lord) return lord.hasRestriction() ? lord.getRestrictCenter() : lord.blockPosition();
        return BlockPos.of(king.getPersistentData().getLong(POST));
    }

    // ---- his place

    public void onServerTick(ServerTickEvent.Post event) {
        watch(event.getServer());
        var level = event.getServer().overworld();
        if (level.getGameTime() % 40 != 0) return;
        var capital = Settlements.get(level).capital().orElse(null);
        if (capital == null || !RoyalHall.loaded(level, capital.center)) return;
        ensure(level, capital.center);
    }

    /** Makes the hall if the tower has none, and brings the king if he is missing. */
    void ensure(ServerLevel level, BlockPos center) {
        var post = RoyalHall.post(center);
        if (!level.areEntitiesLoaded(ChunkPos.asLong(post))) return;
        var data = KingData.get(level);
        if (!data.hall) {
            RoyalHall.build(level, center);
            data.hall = true;
            data.setDirty();
        }
        if (data.entity != null && level.getEntity(data.entity) instanceof Villager king && king.isAlive()) return;
        for (var king : level.getEntitiesOfClass(Villager.class, new AABB(post).inflate(24), King::is)) {
            data.entity = king.getUUID();
            data.setDirty();
            return;
        }
        if (data.fallen >= 0) {
            if (level.getGameTime() - data.fallen < NpcLifeSettings.DARK_KING_DAYS.get() * 24_000L) return;
            data.fallen = -1;
            data.setDirty();
        }
        if (data.identity == null) data.identity = villagers.royalIdentity(level.random, rpg.medievalrpg.player.character.Side.GOOD);
        var king = spawn(level, post, data.identity);
        if (king == null) return;
        data.entity = king.getUUID();
        data.setDirty();
        LogUtils.getLogger().info("The king is {}, a {}, at {}", data.identity.name(), data.identity.race(), post.toShortString());
    }

    /** Puts a king of {@code identity} at {@code post}. */
    Villager spawn(ServerLevel level, BlockPos post, NpcIdentity identity) {
        var king = villagers.createKing(level, identity);
        if (king == null) return null;
        king.getPersistentData().putLong(POST, post.asLong());
        king.setCustomName(Component.translatable("king.medievalrpg.name", identity.name()));
        king.setPos(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
        king.getAttribute(Attributes.MAX_HEALTH).setBaseValue(HEALTH);
        king.getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(1);
        king.getAttribute(Attributes.STEP_HEIGHT).setBaseValue(1.1);
        king.setHealth(king.getMaxHealth());
        RegaliaItems.dress(king);
        king.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.NETHERITE_SWORD));
        for (var slot : EquipmentSlot.values()) king.setDropChance(slot, 0);
        king.setCanPickUpLoot(false);
        return level.addFreshEntity(king) ? king : null;
    }

    public void onJoin(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof Villager king) || !is(king)) return;
        // The kings of older worlds wore gold.
        RegaliaItems.dress(king);
        var data = KingData.get(level);
        if (data.entity != null && !data.entity.equals(king.getUUID()) && level.getEntity(data.entity) != null) {
            event.setCanceled(true);
            return;
        }
        // He lives by this class alone: no job, bed, gossip or panic of a villager.
        king.getBrain().removeAllBehaviors();
        king.setTarget(null);
    }

    /** No boat or cart takes the king from his hall. */
    public void onMount(EntityMountEvent event) {
        if (event.isMounting() && event.getEntityMounting() instanceof Villager king && is(king)) event.setCanceled(true);
    }

    public void onTick(EntityTickEvent.Post event) {
        if (event.getEntity() instanceof Lord king && king.level() instanceof ServerLevel level) {
            var duel = DUELS.get(king.getUUID());
            if (duel != null && king.isAlive()) fight(level, king, duel);
            return;
        }
        if (!(event.getEntity() instanceof Villager king) || !is(king) || !(king.level() instanceof ServerLevel level) || !king.isAlive()) return;
        var duel = DUELS.get(king.getUUID());
        if (duel != null) {
            fight(level, king, duel);
            return;
        }
        if (king.tickCount % 10 != 0) return;
        if (king.getHealth() < king.getMaxHealth()) king.setHealth(king.getMaxHealth());
        king.setTarget(null);
        var post = post(king);
        double far = king.distanceToSqr(post.getX() + 0.5, king.getY(), post.getZ() + 0.5);
        if (Math.abs(king.getY() - post.getY()) > 2 || far > 20 * 20) home(king);
        else if (far > 1.5) king.getNavigation().moveTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5, 0.5);
        else {
            king.getNavigation().stop();
            var visitor = level.getNearestPlayer(king, 12);
            if (visitor != null) king.getLookControl().setLookAt(visitor);
            else king.getLookControl().setLookAt(king.getX(), king.getEyeY(), king.getZ() + 8);
        }
    }

    private static void home(Mob king) {
        var post = post(king);
        king.getNavigation().stop();
        king.teleportTo(post.getX() + 0.5, post.getY(), post.getZ() + 0.5);
    }

    /** Who the king is and where he stands, for operators. */
    public static Component describe(ServerLevel level) {
        var data = KingData.get(level);
        if (data.identity == null) return Component.translatable("command.medievalrpg.king.none");
        var post = Settlements.get(level).capital().map(capital -> RoyalHall.post(capital.center).toShortString()).orElse("?");
        return Component.translatable("command.medievalrpg.king.at", data.identity.name(), data.identity.race().toString(), post);
    }

    // ---- the duel

    /** Whether {@code one} is the king of those who fight on the side of {@code player}: the one of the tower or the one of the dark capital. */
    public static boolean serves(Player player, Entity one) {
        return Sides.evil(player) ? one instanceof Lord lord && lord.kind() == LordKind.DARK_KING : one instanceof Villager king && is(king);
    }

    /** The king standing nearest to {@code player} within reach of his voice, or null. */
    public static Villager near(ServerPlayer player, double reach) {
        return player.serverLevel().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(reach), King::is).stream()
                .findFirst().orElse(null);
    }

    public static boolean busy(Mob king) {
        return king != null && DUELS.containsKey(king.getUUID());
    }

    public static boolean fighting(ServerPlayer player) {
        return DUELS.values().stream().anyMatch(duel -> duel.player.equals(player.getUUID()));
    }

    /** Whether {@code player} is the one {@code king} is fighting. */
    public static boolean fighting(Mob king, Entity player) {
        var duel = DUELS.get(king.getUUID());
        return duel != null && player != null && duel.player.equals(player.getUUID());
    }

    /** Starts the duel; the caller has checked that the player may have one. */
    static void challenge(Mob king, ServerPlayer player) {
        var level = player.serverLevel();
        king.setHealth(king.getMaxHealth());
        king.setTarget(player);
        DUELS.put(king.getUUID(), new Duel(king, player, level.getGameTime(), false));
        level.playSound(null, king.blockPosition(), rpg.medievalrpg.sound.ModSounds.DUEL.get(), SoundSource.HOSTILE, 3, 1);
        say(king, player, "duel_start", ChatFormatting.GOLD, NpcLifeSettings.KING_DUEL_SECONDS.get());
    }

    /** An enemy of the Crown has raised a hand against him. */
    private static void war(Mob king, ServerPlayer player) {
        king.setHealth(king.getMaxHealth());
        king.setTarget(player);
        DUELS.put(king.getUUID(), new Duel(king, player, player.level().getGameTime(), true));
        player.level().playSound(null, king.blockPosition(), rpg.medievalrpg.sound.ModSounds.DUEL.get(), SoundSource.HOSTILE, 4, 0.8F);
        say(king, player, "war", ChatFormatting.RED);
    }

    /** Ends the duels whose king is dead or whose hall has gone to sleep: he judges them himself only while he is awake. */
    private static void watch(MinecraftServer server) {
        if (DUELS.isEmpty()) return;
        for (var duel : List.copyOf(DUELS.values())) {
            boolean gone = duel.king.isRemoved() || !duel.king.isAlive();
            if (!gone && ((ServerLevel) duel.king.level()).isPositionEntityTicking(duel.king.blockPosition())) continue;
            // With the king dead there is nobody left to say who has lost.
            end(duel.king, duel, server.getPlayerList().getPlayer(duel.player), duel.king.isDeadOrDying() ? "" : "duel_left");
        }
    }

    private static void fight(ServerLevel level, Mob king, Duel duel) {
        if (!(level.getPlayerByUUID(duel.player) instanceof ServerPlayer player) || !player.isAlive() || player.isSpectator()) {
            end(king, duel, level.getServer().getPlayerList().getPlayer(duel.player), "duel_left");
            return;
        }
        long now = level.getGameTime(), length = NpcLifeSettings.KING_DUEL_SECONDS.get() * 20L;
        float needed = duel.deadly ? king.getMaxHealth() : NpcLifeSettings.KING_DUEL_DAMAGE.get();
        if (duel.beaten) {
            end(king, duel, player, "duel_lost");
            return;
        }
        if (duel.deadly && duel.dealt >= needed) {
            fall(level, king, duel, player);
            return;
        }
        if (!duel.deadly && (duel.dealt >= needed || now - duel.start >= length)) {
            end(king, duel, player, null);
            return;
        }
        duel.bar.setProgress(Math.clamp(1 - duel.dealt / needed, 0, 1));
        if (now % 20 == 0 && !duel.deadly) duel.bar.setName(Component.translatable("king.medievalrpg.duel_bar", king.getDisplayName(), (duel.start + length - now) / 20));
        var post = post(king);
        double dx = player.getX() - post.getX(), dz = player.getZ() - post.getZ();
        duel.away = Math.abs(player.getY() - post.getY()) > 6 || dx * dx + dz * dz > 18 * 18 ? duel.away + 1 : 0;
        if (duel.away > AWAY_TICKS) {
            end(king, duel, player, "duel_left");
            return;
        }
        if (king.getY() < post.getY() - 2) home(king);
        // Nothing makes him forget whom he is fighting.
        if (king.getTarget() != player) king.setTarget(player);
        // The other one fights with the moves of the lords.
        if (king instanceof Lord) return;
        king.getLookControl().setLookAt(player, 30, 30);
        int each = duel.deadly ? SLAM_TICKS * 5 / 8 : SLAM_TICKS;
        long beat = (now - duel.start) % each;
        if (now - duel.start >= each - SLAM_WARNING && (beat >= each - SLAM_WARNING || beat == 0)) {
            king.getNavigation().stop();
            slam(level, king, player, beat, each, duel.deadly);
            return;
        }
        double reach = 1.6 + king.getBbWidth() / 2 + king.getBbHeight() * 0.4;
        if (king.distanceToSqr(player) > reach * reach * 0.7) {
            if (now % 5 == 0) king.getNavigation().moveTo(player, duel.deadly ? 0.95 : 0.75);
        } else king.getNavigation().stop();
        if (now - duel.lastBlow >= (duel.deadly ? BLOW_TICKS * 2 / 3 : BLOW_TICKS) && king.distanceToSqr(player) <= reach * reach && king.hasLineOfSight(player)) {
            duel.lastBlow = now;
            king.swing(InteractionHand.MAIN_HAND, true);
            player.hurt(level.damageSources().mobAttack(king), duel.deadly ? BLOW * 1.6F : BLOW);
        }
    }

    /** Raises his foot for a second and brings it down: whoever is close and on the ground is thrown into the air. */
    private static void slam(ServerLevel level, Mob king, ServerPlayer player, long beat, int each, boolean deadly) {
        if (beat != 0) {
            if (beat == each - SLAM_WARNING) level.playSound(null, king.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.HOSTILE, 1.5F, 0.8F);
            if (beat % 4 == 0) ring(level, king, SLAM_RADIUS, 40);
            return;
        }
        king.swing(InteractionHand.MAIN_HAND, true);
        for (double r = 1; r <= SLAM_RADIUS; r += 1) ring(level, king, r, (int) (r * 8));
        level.playSound(null, king.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 1, 0.7F);
        level.gameEvent(king, GameEvent.HIT_GROUND, king.position());
        double dx = player.getX() - king.getX(), dz = player.getZ() - king.getZ();
        if (dx * dx + dz * dz > SLAM_RADIUS * SLAM_RADIUS || !player.onGround()) return;
        if (player.hurt(level.damageSources().mobAttack(king), deadly ? SLAM * 1.8F : SLAM)) {
            player.push(0, 0.6, 0);
            player.hurtMarked = true;
        }
    }

    private static void ring(ServerLevel level, Mob king, double radius, int points) {
        for (int i = 0; i < points; i++) {
            double angle = i * Math.PI * 2 / points;
            level.sendParticles(ParticleTypes.CRIT, king.getX() + Math.cos(angle) * radius, king.getY() + 0.2,
                    king.getZ() + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
    }

    /** The king of the Crown is dead, until another of his blood takes the throne. */
    private static void fall(ServerLevel level, Mob king, Duel duel, ServerPlayer player) {
        DUELS.remove(king.getUUID());
        duel.bar.removeAllPlayers();
        var data = KingData.get(level);
        data.fallen = level.getGameTime();
        data.entity = null;
        data.identity = null;
        data.setDirty();
        level.getServer().getPlayerList().broadcastSystemMessage(Component.translatable("king.medievalrpg.slain", player.getDisplayName(), king.getDisplayName())
                .withStyle(ChatFormatting.DARK_PURPLE), false);
        level.playSound(null, king.blockPosition(), rpg.medievalrpg.sound.ModSounds.BOSS_FALL.get(), SoundSource.HOSTILE, 4, 0.8F);
        level.sendParticles(ParticleTypes.SOUL, king.getX(), king.getY() + 1.2, king.getZ(), 120, 0.6, 1, 0.6, 0.05);
        var table = level.getServer().reloadableRegistries().getLootTable(net.minecraft.resources.ResourceKey.create(net.minecraft.core.registries.Registries.LOOT_TABLE,
                net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("medievalrpg", "entities/king")));
        var context = new net.minecraft.world.level.storage.loot.LootParams.Builder(level).create(net.minecraft.world.level.storage.loot.parameters.LootContextParamSets.EMPTY);
        for (var item : table.getRandomItems(context)) king.spawnAtLocation(item);
        rpg.medievalrpg.player.wardrobe.Wardrobe.award(player, RegaliaItems.items());
        rpg.medievalrpg.player.Milestones.grant(player, "kill_king");
        king.discard();
    }

    /** Ends a duel: {@code reason} is why it was lost, empty if there is nothing to say, or null if the king is satisfied. */
    private static void end(Mob king, Duel duel, ServerPlayer player, String reason) {
        DUELS.remove(king.getUUID());
        duel.bar.removeAllPlayers();
        king.setTarget(null);
        king.getNavigation().stop();
        // Whoever is dying is not to be brought back.
        if (!king.isDeadOrDying()) king.setHealth(king.getMaxHealth());
        if (king instanceof Lord lord) lord.calm();
        if (player == null || duel.deadly) return;
        SPARED.put(player.getUUID(), king.level().getGameTime());
        if (reason != null) {
            if (!reason.isEmpty()) say(king, player, reason, ChatFormatting.RED);
            return;
        }
        player.heal(player.getMaxHealth());
        king.level().playSound(null, player.blockPosition(), rpg.medievalrpg.sound.ModSounds.BOSS_FALL.get(), SoundSource.PLAYERS, 1, 1);
        say(king, player, "duel_won", ChatFormatting.GREEN);
        RoyalQuests.approve(player);
    }

    static void say(Mob king, ServerPlayer player, String line, ChatFormatting colour, Object... arguments) {
        player.sendSystemMessage(Component.empty().append(king.getDisplayName()).append(": ")
                .append(Component.translatable((king instanceof Lord ? "king.medievalrpg.dark.say." : "king.medievalrpg.say.") + line, arguments).withStyle(colour)));
    }

    // ---- blows given and taken

    public void onIncomingDamage(LivingIncomingDamageEvent event) {
        // The void and /kill still work; he comes back to his hall.
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (event.getEntity() instanceof Lord king && king.kind() == LordKind.DARK_KING) {
            // Whoever fights against the Legion fights him like any other lord.
            if (!(event.getSource().getEntity() instanceof ServerPlayer player) || !Sides.evil(player) || fighting(king, player)) return;
            event.setCanceled(true);
            if (!player.isCreative() && !player.isSpectator() && !(player instanceof FakePlayer)) offended(king, player);
            return;
        }
        if (!(event.getEntity() instanceof Villager king) || !is(king)) return;
        var duel = DUELS.get(king.getUUID());
        if (event.getSource().getEntity() instanceof ServerPlayer player) {
            if (duel != null && duel.player.equals(player.getUUID())) {
                if (duel.deadly) event.setAmount(Math.min(event.getAmount(), king.getMaxHealth() / 8));
                return;
            }
            event.setCanceled(true);
            if (player.isCreative() || player.isSpectator() || player instanceof FakePlayer) return;
            if (!Sides.evil(player)) offended(king, player);
            else if (duel == null) war(king, player);
            return;
        }
        event.setCanceled(true);
    }

    private static void offended(Mob king, ServerPlayer player) {
        var level = player.serverLevel();
        long now = level.getGameTime();
        var spared = SPARED.get(player.getUUID());
        if (spared != null && now >= spared && now - spared < GRACE_TICKS) return;
        // One blow answered at a time: a volley of arrows is one offence.
        SPARED.put(player.getUUID(), now - GRACE_TICKS + 10);
        var state = RoyalQuests.state(player);
        RoyalQuests.change(player, state.withTrust(Math.max(0, state.trust() - TRUST_LOST)));
        say(king, player, "offended", ChatFormatting.RED);
        king.getLookControl().setLookAt(player);
        king.swing(InteractionHand.MAIN_HAND, true);
        level.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX(), player.getY() + 1, player.getZ(), 3, 0.3, 0.3, 0.3, 0);
        player.hurt(level.damageSources().mobAttack(king), WRATH);
        player.knockback(1.6, king.getX() - player.getX(), king.getZ() - player.getZ());
        player.hurtMarked = true;
        Settlements.get(level).capital(Sides.of(player)).ifPresent(capital -> NpcLaw.crime(level, player, capital.center, NpcLaw.ASSAULT, "king"));
    }

    public void onDamage(LivingDamageEvent.Pre event) {
        if (event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        if (event.getEntity() instanceof Mob king && DUELS.containsKey(king.getUUID())) {
            if (!fighting(king, event.getSource().getEntity())) return;
            var duel = DUELS.get(king.getUUID());
            if (duel == null) return;
            duel.dealt += event.getNewDamage();
            event.setNewDamage(Math.min(event.getNewDamage(), king.getHealth() - 1));
            return;
        }
        if (DUELS.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        for (var duel : DUELS.values()) {
            if (duel.deadly || !duel.player.equals(player.getUUID()) || player.getHealth() - event.getNewDamage() > MERCY) continue;
            event.setNewDamage(Math.max(0, player.getHealth() - MERCY));
            duel.beaten = true;
        }
    }

    public void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        // Whoever leaves in the middle of a duel has lost it.
        for (var duel : List.copyOf(DUELS.values())) if (duel.player.equals(event.getEntity().getUUID())) end(duel.king, duel, null, "duel_left");
        SPARED.remove(event.getEntity().getUUID());
    }

    public void onStopping(ServerStoppingEvent event) {
        DUELS.values().forEach(duel -> duel.bar.removeAllPlayers());
        DUELS.clear();
        SPARED.clear();
    }
}
