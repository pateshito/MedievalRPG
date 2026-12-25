package rpg.medievalrpg.story;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobSpawnType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.minecraft.core.HolderSet;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.progress.LoggerChunkProgressListener;
import net.minecraft.world.level.dimension.LevelStem;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;
import net.minecraft.world.level.storage.DerivedLevelData;
import rpg.medievalrpg.mixin.ServerAccessor;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.party.Parties;
import rpg.medievalrpg.stronghold.Lord;
import rpg.medievalrpg.stronghold.LordKind;
import rpg.medievalrpg.stronghold.Strongholds;

import java.util.ArrayList;
import java.util.List;

/**
 * The Margin: a dimension of nothing but white, where nothing has been written yet and the story ends. Each player who comes has
 * a page of their own there ({@link MarginPage}), shared with those of the party who stand beside them, far from the others.
 * Nobody dies in it: whoever would is crossed out, and finds themselves back where they came from.
 */
public final class Margin {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "margin"));
    /** Blocks between a page and the next, and how many there are before they are used again. */
    static final int APART = 1_024, PAGES = 4_096;
    private static final String AWAKE = "medievalrpg:awake", SLEPT = "medievalrpg:slept";
    private static final int PATIENCE = 1_200;

    private Margin() {}

    public static boolean in(Level level) {
        return level.dimension() == LEVEL;
    }

    /** The centre of the floor of the page of {@code player}. */
    static BlockPos page(ServerPlayer player) {
        return new BlockPos((int) Math.floorMod(player.getUUID().getLeastSignificantBits() ^ player.getUUID().getMostSignificantBits() >>> 7, (long) PAGES) * APART, MarginPage.FLOOR, 0);
    }

    /** The centre of the page that holds {@code pos}. */
    static BlockPos around(BlockPos pos) {
        return new BlockPos(Math.floorDiv(pos.getX() + APART / 2, APART) * APART, MarginPage.FLOOR, 0);
    }

    /**
     * Makes the Margin when the server starts. As a file of the mod it would do as well, but then the game would take every
     * world for an experimental one and warn of it before opening it.
     */
    private static void open(MinecraftServer server) {
        if (server.getLevel(LEVEL) != null) return;
        var registries = server.registryAccess();
        var place = LEVEL.location();
        var type = registries.registryOrThrow(Registries.DIMENSION_TYPE).getHolderOrThrow(ResourceKey.create(Registries.DIMENSION_TYPE, place));
        var biome = registries.registryOrThrow(Registries.BIOME).getHolderOrThrow(ResourceKey.create(Registries.BIOME, place));
        var nothing = new FlatLevelGeneratorSettings(java.util.Optional.of(HolderSet.direct()), biome, List.of());
        var inside = (ServerAccessor) server;
        var level = new ServerLevel(server, inside.getExecutor(), inside.getStorageSource(), new DerivedLevelData(server.getWorldData(), server.getWorldData().overworldData()), LEVEL,
                new LevelStem(type, new FlatLevelSource(nothing)), LoggerChunkProgressListener.create(0), false, server.overworld().getSeed(), List.of(), false, server.overworld().getRandomSequences());
        server.forgeGetWorldMap().put(LEVEL, level);
        server.markWorldsDirty();
        NeoForge.EVENT_BUS.post(new LevelEvent.Load(level));
    }

    // ---- in and out

    /** Takes {@code player}, and those of the party beside them, to the page of the first. */
    static void enter(ServerPlayer player) {
        var margin = player.server.getLevel(LEVEL);
        if (margin == null || in(player.level())) return;
        if (margin.getDifficulty() == net.minecraft.world.Difficulty.PEACEFUL && Story.state(player).step() == StoryStep.MARGIN) {
            player.displayClientMessage(Component.translatable("story.medievalrpg.peaceful"), false);
            return;
        }
        var page = page(player);
        MarginPage.write(margin, page);
        var all = new ArrayList<ServerPlayer>(List.of(player));
        all.addAll(Parties.mates(player, 24));
        for (int k = 0; k < all.size(); k++) {
            var one = all.get(k);
            Story.change(one, Story.state(one).withBack(from(one)));
            one.stopRiding();
            var at = Vec3.atBottomCenterOf(MarginPage.gate(page).offset(k % 2 == 0 ? k / 2 : -(k + 1) / 2, 0, 0));
            one.teleportTo(margin, at.x, at.y, at.z, 0, 0);
            border(one);
            one.resetFallDistance();
            one.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 2, 0.5F);
        }
    }

    /** The game tells everybody of the border of the overworld, and outside of it one can do nothing: here there is none. */
    private static void border(ServerPlayer player) {
        player.connection.send(new net.minecraft.network.protocol.game.ClientboundInitializeBorderPacket(player.serverLevel().getWorldBorder()));
    }

    private static java.util.Optional<GlobalPos> from(ServerPlayer player) {
        return java.util.Optional.of(Story.here(player));
    }

    /** Back to where the player came from, or to where they would wake up if that is gone. */
    static void leave(ServerPlayer player) {
        if (!in(player.level())) return;
        var back = Story.state(player).back().orElse(null);
        var left = left(player);
        if (back == null || back.dimension() == LEVEL || !StoryThings.travel(player, back)) {
            var overworld = player.server.overworld();
            overworld.getChunk(overworld.getSharedSpawnPos());
            var spawn = Story.surface(overworld, overworld.getSharedSpawnPos());
            if (!StoryThings.travel(player, GlobalPos.of(Level.OVERWORLD, spawn))) player.teleportTo(overworld, spawn.getX() + 0.5, spawn.getY(), spawn.getZ() + 0.5, 0, 0);
        }
        Story.change(player, Story.state(player).withBack(java.util.Optional.empty()));
        for (var stack : left) Story.give(player, stack);
        player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 2, 0.7F);
    }

    /** What lies on the page, for the last one who leaves it: nobody can go back for it once the story is over. */
    private static List<net.minecraft.world.item.ItemStack> left(ServerPlayer player) {
        var page = around(player.blockPosition());
        var all = new ArrayList<net.minecraft.world.item.ItemStack>();
        if (player.serverLevel().players().stream().anyMatch(other -> other != player && around(other.blockPosition()).equals(page))) return all;
        for (var item : fallen(player.serverLevel(), page)) {
            all.add(item.getItem().copy());
            item.discard();
        }
        return all;
    }

    private static List<net.minecraft.world.entity.item.ItemEntity> fallen(ServerLevel level, BlockPos page) {
        return level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new AABB(page).inflate(MarginPage.HALF_LONG + MarginPage.RIBBON + 16, 160, MarginPage.HALF_LONG + MarginPage.RIBBON + 16), item -> item.isAlive());
    }

    /** The Corrector strikes {@code player} off the page. */
    private static void strike(ServerPlayer player) {
        player.setHealth(Math.max(1, player.getMaxHealth() / 2));
        player.clearFire();
        player.removeAllEffects();
        leave(player);
        player.displayClientMessage(Component.translatable("story.medievalrpg.struck").withStyle(net.minecraft.ChatFormatting.DARK_RED), false);
    }

    // ---- what goes on there

    /** Once a second for each player there. */
    static void visit(ServerPlayer player) {
        var level = player.serverLevel();
        var page = around(player.blockPosition());
        if (player.getY() < page.getY() - 12) {
            var at = Vec3.atBottomCenterOf(MarginPage.gate(page));
            player.teleportTo(level, at.x, at.y, at.z, 0, 0);
            player.resetFallDistance();
        }
        border(player);
        // Nothing falls off the page for good.
        for (var item : fallen(level, page)) if (item.getY() < page.getY() - 4) {
            item.setDeltaMovement(Vec3.ZERO);
            item.moveTo(Vec3.atBottomCenterOf(page.offset(0, 1, 0)));
        }
        // All of it, also where the server lets nobody see so far.
        level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, new ChunkPos(page), 4, page);
        if (!level.areEntitiesLoaded(ChunkPos.asLong(page)) || !level.areEntitiesLoaded(ChunkPos.asLong(MarginPage.gate(page))) || !level.areEntitiesLoaded(ChunkPos.asLong(MarginPage.chair(page)))) return;
        var step = Story.state(player).step();
        var corrector = corrector(level, page);
        if (corrector == null && step == StoryStep.MARGIN) corrector = seat(level, page);
        if (corrector != null && !corrector.getPersistentData().getBoolean(AWAKE)) {
            long slept = level.getGameTime() - corrector.getPersistentData().getLong(SLEPT);
            if (step == StoryStep.MARGIN && player.distanceToSqr(corrector) < 13 * 13 && !corrector.getPersistentData().getBoolean(SLEPT + "_met")) {
                corrector.getPersistentData().putBoolean(SLEPT + "_met", true);
                corrector.getPersistentData().putLong(SLEPT, level.getGameTime());
                Story.meet(player, corrector);
            } else if (corrector.getPersistentData().getBoolean(SLEPT + "_met") && slept > PATIENCE) wake(corrector);
        }
        // She waits at the gate until the page is free, and then by the chair that was hers.
        var place = Vec3.atBottomCenterOf(corrector != null ? MarginPage.gate(page).offset(-4, 0, 1) : MarginPage.chair(page).offset(2, 0, -3));
        var there = Story.near(level, player.position(), FigureKind.CHRONICLER, 90);
        for (var one : there) if (one.position().distanceToSqr(place) > 12 * 12) one.vanish();
        if (there.stream().noneMatch(one -> one.isAlive()) && Story.wants(player, FigureKind.CHRONICLER)) Story.appear(level, FigureKind.CHRONICLER, place, player);
        if (corrector == null && step == StoryStep.THE_CHAIR && Story.near(level, player.position(), FigureKind.CORRECTOR, 90).isEmpty()) {
            Story.appear(level, FigureKind.CORRECTOR, Vec3.atBottomCenterOf(page.offset(-MarginPage.HALF_WIDE + 3, 0, 6)), null);
        }
    }

    @Nullable
    static Lord corrector(ServerLevel level, BlockPos page) {
        return level.getEntitiesOfClass(Lord.class, new AABB(page).inflate(MarginPage.HALF_LONG + 8, 40, MarginPage.HALF_LONG + 8), lord -> lord.isAlive() && lord.kind() == LordKind.CORRECTOR)
                .stream().findFirst().orElse(null);
    }

    /** Puts him in the middle of the page, waiting. */
    private static Lord seat(ServerLevel level, BlockPos page) {
        var lord = Strongholds.lord(LordKind.CORRECTOR).create(level);
        if (lord == null) return null;
        lord.moveTo(page.getX() + 0.5, page.getY(), page.getZ() + 0.5, 180, 0);
        lord.finalizeSpawn(level, level.getCurrentDifficultyAt(page), MobSpawnType.TRIGGERED, null);
        lord.setYHeadRot(180);
        lord.yBodyRot = 180;
        lord.station(page, 18);
        lord.setNoAi(true);
        lord.getPersistentData().putLong(SLEPT, level.getGameTime());
        level.addFreshEntity(lord);
        return lord;
    }

    static void wake(Mob corrector) {
        if (corrector.getPersistentData().getBoolean(AWAKE)) return;
        corrector.getPersistentData().putBoolean(AWAKE, true);
        corrector.setNoAi(false);
        corrector.playSound(rpg.medievalrpg.sound.ModSounds.BOSS_APPEAR.get(), 3, 1);
    }

    static void register(IEventBus game) {
        game.addListener(EventPriority.HIGHEST, (ServerStartedEvent event) -> open(event.getServer()));
        game.addListener(EventPriority.HIGH, (LivingIncomingDamageEvent event) -> {
            // Whoever strikes first has said all there was to say.
            if (event.getEntity() instanceof Lord lord && lord.kind() == LordKind.CORRECTOR && in(lord.level()) && event.getSource().getEntity() instanceof ServerPlayer) wake(lord);
        });
        game.addListener(EventPriority.LOWEST, (LivingDamageEvent.Pre event) -> {
            if (!(event.getEntity() instanceof ServerPlayer player) || !in(player.level()) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.FELL_OUT_OF_WORLD)
                    || event.getNewDamage() < player.getHealth()) return;
            event.setNewDamage(0);
            // Not in the middle of the blow that did it.
            player.server.tell(new net.minecraft.server.TickTask(player.server.getTickCount(), () -> {
                if (player.isAlive() && in(player.level())) strike(player);
            }));
        });
        game.addListener((BlockEvent.BreakEvent event) -> {
            if (event.getPlayer().level() instanceof ServerLevel level && in(level) && !event.getPlayer().isCreative()) event.setCanceled(true);
        });
        game.addListener((BlockEvent.EntityPlaceEvent event) -> {
            if (event.getLevel() instanceof ServerLevel level && in(level) && !(event.getEntity() instanceof ServerPlayer player && player.isCreative())) event.setCanceled(true);
        });
        game.addListener((PlayerInteractEvent.RightClickItem event) -> {
            if (in(event.getLevel()) && !event.getEntity().isCreative() && event.getItemStack().getItem() instanceof net.minecraft.world.item.BucketItem) event.setCanceled(true);
        });
        game.addListener((ExplosionEvent.Detonate event) -> {
            if (in(event.getLevel())) event.getAffectedBlocks().clear();
        });
    }
}
