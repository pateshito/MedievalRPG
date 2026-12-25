package rpg.medievalrpg.sea;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.ChatFormatting;
import net.minecraft.Util;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundSetSubtitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitleTextPacket;
import net.minecraft.network.protocol.game.ClientboundSetTitlesAnimationPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.MapItem;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.maps.MapDecorationTypes;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.stronghold.Foes;
import rpg.medievalrpg.stronghold.StrongholdStructure;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;

/**
 * The islands where the pirates hid what they robbed, and how one hears of them: maps with a red cross, and bottles that drift
 * with somebody's last words. Whoever opens a treasure wakes those who keep it.
 */
public final class Isles extends SavedData {
    private static final String NAME = "medievalrpg_isles";
    private static final Factory<Isles> FACTORY = new Factory<>(Isles::new, Isles::load);
    /** How many cells of the map a treasure map may lead to, letters there are, and seconds between bottles, more or less. */
    private static final int SEARCH = 9, BOTTLES = 420;
    public static final int LETTERS = 8;
    private static final int QUAKE = 340;
    /** Those that have a map already, and those with nothing left. */
    private final LongOpenHashSet mapped = new LongOpenHashSet(), plundered = new LongOpenHashSet();

    /** The mountain that somebody has woken, and how long it will go on. */
    private static final Map<UUID, Integer> QUAKES = new HashMap<>();
    private static final List<ItemEntity> ADRIFT = new ArrayList<>();

    public static Isles get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
    }

    private static Isles load(CompoundTag tag, HolderLookup.Provider registries) {
        var isles = new Isles();
        for (long one : tag.getLongArray("mapped")) isles.mapped.add(one);
        for (long one : tag.getLongArray("plundered")) isles.plundered.add(one);
        return isles;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLongArray("mapped", mapped.toLongArray());
        tag.putLongArray("plundered", plundered.toLongArray());
        return tag;
    }

    private static long key(BlockPos at) {
        return BlockPos.asLong(at.getX(), 0, at.getZ());
    }

    public boolean plundered(BlockPos centre) {
        return plundered.contains(key(centre));
    }

    static void onStopped() {
        QUAKES.clear();
        ADRIFT.clear();
    }

    // ---- maps

    /** Works out where a map leads, away from the thread of the server, and then draws it. */
    static void unfold(ServerPlayer player) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD) {
            player.displayClientMessage(Component.translatable("item.medievalrpg.treasure_map.elsewhere").withStyle(ChatFormatting.GRAY), true);
            return;
        }
        var isles = get(level.getServer());
        // Copies: the search goes on while the game does.
        var gone = new LongOpenHashSet(isles.plundered);
        var known = new LongOpenHashSet(isles.mapped);
        var from = player.blockPosition();
        CompletableFuture.supplyAsync(() -> StrongholdStructure.isle(level, from, SEARCH, at -> !gone.contains(key(at)) && !known.contains(key(at)))
                .or(() -> StrongholdStructure.isle(level, from, SEARCH, at -> !gone.contains(key(at)))), Util.backgroundExecutor()).thenAcceptAsync(found -> {
            if (player.hasDisconnected() || !player.isAlive()) return;
            if (found.isEmpty()) {
                player.displayClientMessage(Component.translatable("item.medievalrpg.treasure_map.nowhere").withStyle(ChatFormatting.GRAY), true);
                return;
            }
            int slot = player.getInventory().findSlotMatchingItem(SeaThings.MAP.toStack());
            var hand = slot >= 0 ? player.getInventory().getItem(slot) : player.getOffhandItem();
            if (!hand.is(SeaThings.MAP.get())) return;
            var drawn = draw(level, found.get(), from);
            hand.shrink(1);
            if (!player.getInventory().add(drawn)) player.drop(drawn, false);
            player.playNotifySound(SoundEvents.UI_CARTOGRAPHY_TABLE_TAKE_RESULT, SoundSource.PLAYERS, 1, 0.8F);
            tell(player, found.get().at(), "map");
        }, level.getServer()).exceptionally(failure -> {
            com.mojang.logging.LogUtils.getLogger().warn("A treasure map could not be drawn", failure);
            return null;
        });
    }

    /** A map of the sea around an island, with the cross on it. */
    static ItemStack draw(ServerLevel level, StrongholdStructure.Isle isle, BlockPos from) {
        var isles = get(level.getServer());
        isles.mapped.add(key(isle.at()));
        isles.setDirty();
        var map = MapItem.create(level, isle.at().getX(), isle.at().getZ(), (byte) 2, true, true);
        MapItem.renderBiomePreviewMap(level, map);
        MapItemSavedData.addTargetDecoration(map, isle.at(), "+", MapDecorationTypes.RED_X);
        map.set(DataComponents.ITEM_NAME, Component.translatable("item.medievalrpg.treasure_map.of", Component.translatable("stronghold.medievalrpg." + isle.plan())).withStyle(ChatFormatting.GOLD));
        map.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.medievalrpg.treasure_map.where", isle.at().getX(), isle.at().getZ()).withStyle(style -> style.withColor(ChatFormatting.GRAY).withItalic(false)),
                Component.translatable("item.medievalrpg.treasure_map.hint." + isle.plan()).withStyle(style -> style.withColor(ChatFormatting.DARK_GRAY).withItalic(true)))));
        return map;
    }

    private static void tell(ServerPlayer player, BlockPos at, String key) {
        var from = player.blockPosition();
        int far = (int) Math.round(Math.hypot(at.getX() - from.getX(), at.getZ() - from.getZ()) / 10) * 10;
        player.displayClientMessage(Component.translatable("ship.medievalrpg.isle." + key, far, Component.translatable("stronghold.medievalrpg.way." + Foes.way(at.getX() - from.getX(), at.getZ() - from.getZ()))).withStyle(ChatFormatting.GOLD), false);
    }

    /** A map nobody has looked at yet: where it leads is known when it is unfolded. */
    static final class TreasureMap extends Item {
        TreasureMap(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server) {
                player.getCooldowns().addCooldown(this, 40);
                unfold(server);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("item.medievalrpg.treasure_map.does").withStyle(ChatFormatting.GRAY));
        }
    }

    // ---- bottles

    /** What somebody threw into the sea. */
    static final class Bottle extends Item {
        Bottle(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResultHolder<ItemStack> use(Level level, Player player, InteractionHand hand) {
            var stack = player.getItemInHand(hand);
            if (player instanceof ServerPlayer server) {
                stack.shrink(1);
                read(server);
            }
            return InteractionResultHolder.sidedSuccess(stack, level.isClientSide);
        }

        @Override
        public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, net.minecraft.world.item.TooltipFlag flag) {
            lines.add(Component.translatable("item.medievalrpg.message_bottle.does").withStyle(ChatFormatting.GRAY));
        }
    }

    private static void read(ServerPlayer player) {
        var random = player.getRandom();
        player.serverLevel().playSound(null, player.blockPosition(), SoundEvents.BOTTLE_EMPTY, SoundSource.PLAYERS, 1, 0.8F);
        give(player, new ItemStack(Items.GLASS_BOTTLE));
        player.displayClientMessage(Component.translatable("ship.medievalrpg.letter." + random.nextInt(LETTERS)).withStyle(ChatFormatting.ITALIC, ChatFormatting.GRAY), false);
        if (random.nextInt(100) < 55) {
            give(player, SeaThings.MAP.toStack());
            player.displayClientMessage(Component.translatable("ship.medievalrpg.letter.map").withStyle(ChatFormatting.GOLD), false);
        } else {
            give(player, new ItemStack(rpg.medievalrpg.registry.ModItems.coin(rpg.medievalrpg.economy.Currency.SILVER), 3 + random.nextInt(6)));
            Foes.pointToHarbour(player, false);
        }
        Milestones.grant(player, "read_bottle");
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        if (!player.getInventory().add(stack)) player.drop(stack, false);
    }

    /** Something glitters on the water ahead of {@code player}. Null if there is no water there. */
    @Nullable
    public static ItemEntity drift(ServerPlayer player) {
        var level = player.serverLevel();
        var way = player.getRootVehicle() == player && Ships.under(player) == null ? player.getYRot() : Ships.under(player) != null ? Ships.under(player).getYRot() : player.getRootVehicle().getYRot();
        for (int k = 0; k < 8; k++) {
            var at = player.position().add(Ship.turn(new Vec3(level.random.nextInt(17) - 8, 0, 34 + level.random.nextInt(14)), way));
            var pos = BlockPos.containing(at);
            if (!level.isLoaded(pos)) continue;
            int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING, pos.getX(), pos.getZ()) - 1;
            if (!level.getFluidState(pos.atY(top)).is(FluidTags.WATER)) continue;
            var bottle = new ItemEntity(level, at.x, top + 0.8, at.z, SeaThings.BOTTLE.toStack(), 0, 0, 0);
            bottle.setGlowingTag(true);
            level.addFreshEntity(bottle);
            ADRIFT.add(bottle);
            player.displayClientMessage(Component.translatable("ship.medievalrpg.bottle").withStyle(ChatFormatting.AQUA), true);
            return bottle;
        }
        return null;
    }

    static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        quakes(level);
        if (level.getGameTime() % 10 != 0) return;
        ADRIFT.removeIf(ItemEntity::isRemoved);
        for (var bottle : ADRIFT) if (bottle.level() == level) {
            level.sendParticles(ParticleTypes.GLOW, bottle.getX(), bottle.getY() + 0.4, bottle.getZ(), 2, 0.2, 0.2, 0.2, 0);
            // From a deck one cannot stoop for it: they fish it out with a hook as they pass.
            for (var player : level.players()) {
                if (!player.isAlive() || player.isSpectator() || Math.hypot(player.getX() - bottle.getX(), player.getZ() - bottle.getZ()) > 9 || Math.abs(player.getY() - bottle.getY()) > 12) continue;
                level.playSound(null, player.blockPosition(), SoundEvents.FISHING_BOBBER_RETRIEVE, SoundSource.PLAYERS, 1, 0.8F);
                bottle.setPos(player.position());
                bottle.setNoPickUpDelay();
                bottle.playerTouch(player);
                break;
            }
        }
        if (level.getGameTime() % 20 != 0) return;
        for (var player : level.players()) {
            if (level.random.nextInt(BOTTLES) != 0 || player.isSpectator() || !level.getBiome(player.blockPosition()).is(BiomeTags.IS_OCEAN)) continue;
            if (Ships.under(player) != null || player.getVehicle() instanceof net.minecraft.world.entity.vehicle.Boat) drift(player);
        }
    }

    // ---- the treasure

    static void onOpen(PlayerInteractEvent.RightClickBlock event) {
        if (event.isCanceled() || !(event.getEntity() instanceof ServerPlayer player) || player.isSpectator() || player.isSecondaryUseActive() && !player.getMainHandItem().isEmpty()) return;
        if (ChestBlock.isChestBlockedAt(player.level(), event.getPos())) return;
        if (treasure(player.serverLevel(), event.getPos())) find(player, event.getPos());
    }

    static void onBreak(BlockEvent.BreakEvent event) {
        if (!event.isCanceled() && event.getPlayer() instanceof ServerPlayer player && treasure(player.serverLevel(), event.getPos())) find(player, event.getPos());
    }

    /** Whether nobody has touched the treasure of an island that lies at {@code pos}. */
    private static boolean treasure(ServerLevel level, BlockPos pos) {
        return level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest && chest.getLootTable() != null && chest.getLootTable().location().getPath().endsWith("isle/treasure");
    }

    private static void find(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        var isle = StrongholdStructure.isleAt(level, pos).orElse(null);
        if (isle != null) {
            var isles = get(level.getServer());
            isles.plundered.add(key(isle.at()));
            isles.setDirty();
        }
        level.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, pos.getX() + 0.5, pos.getY() + 1, pos.getZ() + 0.5, 50, 0.3, 0.3, 0.3, 0.35);
        for (var near : level.players()) if (near.distanceToSqr(Vec3.atCenterOf(pos)) < 40 * 40) {
            near.playNotifySound(SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8F, 1);
            Milestones.grant(near, "isle_treasure");
        }
        wake(player, pos, isle == null ? "" : isle.plan());
    }

    /** What each island does to whoever opens its treasure. */
    static void wake(ServerPlayer player, BlockPos pos, String plan) {
        var level = player.serverLevel();
        if (plan.isEmpty() || level.getDifficulty() == Difficulty.PEACEFUL) return;
        String said = plan;
        switch (plan) {
            case "isle_fire" -> {
                QUAKES.put(player.getUUID(), QUAKE);
                level.playSound(null, pos, SoundEvents.WARDEN_ROAR, SoundSource.HOSTILE, 2, 0.5F);
            }
            case "isle_palms" -> {
                Ship own = null;
                for (var ship : Ships.all(level)) if (!ship.pirate() && ship.hull() != null && ship.sinking() < 0 && ship.position().distanceToSqr(player.position()) < 120 * 120) own = ship;
                if (own == null || Pirates.come(level, own, false) == null) {
                    said = "isle_palms.ashore";
                    rise(level, pos, 4, false);
                } else level.playSound(null, player.blockPosition(), SoundEvents.BELL_BLOCK, SoundSource.HOSTILE, 3, 0.5F);
            }
            default -> {
                rise(level, pos, 5, true);
                level.playSound(null, pos, SoundEvents.WARDEN_EMERGE, SoundSource.HOSTILE, 1.6F, 0.8F);
            }
        }
        for (var near : level.players()) if (near.distanceToSqr(Vec3.atCenterOf(pos)) < 40 * 40) {
            near.connection.send(new ClientboundSetTitlesAnimationPacket(5, 60, 20));
            near.connection.send(new ClientboundSetSubtitleTextPacket(Component.translatable("ship.medievalrpg.isle.wakes." + said).withStyle(ChatFormatting.RED)));
            near.connection.send(new ClientboundSetTitleTextPacket(Component.empty()));
        }
    }

    /** Those who are still there come out of the ground around the treasure. */
    static int rise(ServerLevel level, BlockPos pos, int count, boolean cursed) {
        int up = 0;
        for (int k = 0; k < 60 && up < count; k++) {
            double angle = level.random.nextDouble() * Math.PI * 2, far = (cursed ? 3 : 8) + level.random.nextDouble() * 5;
            var at = BlockPos.containing(pos.getX() + Math.cos(angle) * far, pos.getY() + 4, pos.getZ() + Math.sin(angle) * far);
            for (int down = 0; down < 9 && level.getBlockState(at.below()).getCollisionShape(level, at.below()).isEmpty(); down++) at = at.below();
            var floor = level.getBlockState(at.below());
            if (floor.getCollisionShape(level, at.below()).isEmpty() || !level.getBlockState(at).getCollisionShape(level, at).isEmpty() || !level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty()
                    || level.getFluidState(at).is(FluidTags.LAVA)) continue;
            if (Pirate.settle(level, at, false, cursed) == null) continue;
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, floor), at.getX() + 0.5, at.getY() + 0.2, at.getZ() + 0.5, 40, 0.4, 0.3, 0.4, 0.1);
            if (cursed) level.sendParticles(ParticleTypes.SOUL, at.getX() + 0.5, at.getY() + 0.5, at.getZ() + 0.5, 12, 0.3, 0.6, 0.3, 0.03);
            up++;
        }
        return up;
    }

    /** The mountain shakes and throws stones at whoever woke it until they leave or it tires. */
    private static void quakes(ServerLevel level) {
        if (QUAKES.isEmpty()) return;
        for (var one : new ArrayList<>(QUAKES.entrySet())) {
            var player = level.getServer().getPlayerList().getPlayer(one.getKey());
            int left = one.getValue() - 1;
            if (player == null || !player.isAlive() || player.level() != level || left <= 0) {
                QUAKES.remove(one.getKey());
                continue;
            }
            QUAKES.put(one.getKey(), left);
            if (left % 30 == 0) level.playSound(null, player.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 1.2F, 0.4F);
            if (left % 6 == 0) level.sendParticles(ParticleTypes.LAVA, player.getX(), player.getY() + 1, player.getZ(), 3, 6, 2, 6, 0);
            if (left % 14 != 0) continue;
            var at = BlockPos.containing(player.getX() + level.random.nextGaussian() * 2.5, player.getY() + 2, player.getZ() + level.random.nextGaussian() * 2.5);
            int high = 0;
            while (high < 14 && level.isEmptyBlock(at.above())) {
                at = at.above();
                high++;
            }
            if (high < 3) continue;
            // Dust first, where it is going to fall.
            level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, at.getX() + 0.5, player.getY() + 0.3, at.getZ() + 0.5, 6, 0.3, 0.1, 0.3, 0.01);
            var stone = FallingBlockEntity.fall(level, at, Blocks.MAGMA_BLOCK.defaultBlockState());
            stone.disableDrop();
            stone.setHurtsEntities(0.8F, 9);
        }
    }

    /** Whether the mountain is after {@code player}. */
    static boolean shaking(ServerPlayer player) {
        return QUAKES.containsKey(player.getUUID());
    }
}
