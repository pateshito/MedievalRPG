package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.projectile.FireworkRocketEntity;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.FireworkExplosion;
import net.minecraft.world.item.component.Fireworks;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.networking.MapPackets;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The feast day of each village. Every {@link NpcLifeSettings#FESTIVAL_DAYS} days, each on its own, a village dresses its
 * square with stalls and lamps, the neighbours gather there and there are games to play ({@link FestivalGames}) for tokens that
 * buy what only that people makes ({@link FestivalGoods}). The morning brings the news to everybody not too far away. What was
 * put up is taken down when the day is over, and only that.
 */
public final class Festival {
    static final long DAY = 24_000;
    /** The hours of the feast, and until when the news is told. */
    static final int OPENS = 1_000, CLOSES = 13_000, EVENING = 10_500;
    private static final int NEWS = 2_000, STALLS = 3, POLES = 8, TURN = 20;
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;

    /** How each people feasts: the colours of its square and the game it loves best, which gives twice the tokens. */
    public enum Custom {
        HUMAN(DyeColor.YELLOW, DyeColor.RED, FestivalGames.Kind.RACE),
        ELF(DyeColor.LIME, DyeColor.WHITE, FestivalGames.Kind.TARGETS),
        DWARF(DyeColor.ORANGE, DyeColor.BROWN, FestivalGames.Kind.TOURNAMENT),
        GIANT(DyeColor.LIGHT_BLUE, DyeColor.WHITE, FestivalGames.Kind.TOURNAMENT),
        GOBLIN(DyeColor.GREEN, DyeColor.ORANGE, FestivalGames.Kind.TARGETS),
        GNOME(DyeColor.CYAN, DyeColor.YELLOW, FestivalGames.Kind.TARGETS),
        ORC(DyeColor.RED, DyeColor.BLACK, FestivalGames.Kind.TOURNAMENT),
        BEASTFOLK(DyeColor.BROWN, DyeColor.LIME, FestivalGames.Kind.RACE),
        DARK_ELF(DyeColor.PURPLE, DyeColor.BLACK, FestivalGames.Kind.RACE),
        /** The two capitals. */
        CROWN(DyeColor.BLUE, DyeColor.YELLOW, FestivalGames.Kind.TOURNAMENT),
        LEGION(DyeColor.BLACK, DyeColor.RED, FestivalGames.Kind.TOURNAMENT);

        final DyeColor first, second;
        final FestivalGames.Kind loved;

        Custom(DyeColor first, DyeColor second, FestivalGames.Kind loved) {
            this.first = first;
            this.second = second;
            this.loved = loved;
        }

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public Component title() {
            return Component.translatable("festival.medievalrpg." + key());
        }

        static Custom of(Settlement village) {
            if (village.dark()) return LEGION;
            if (village.capital()) return CROWN;
            for (var one : values()) if (one.key().equals(village.race.getPath())) return one;
            return HUMAN;
        }
    }

    private record Change(BlockState was, BlockState is) {}

    /** What stands in a square, and how each has done in each game: the best mark and the tokens it has given. */
    static final class Feast {
        long until;
        final LinkedHashMap<Long, Change> changes = new LinkedHashMap<>();
        final Map<UUID, int[]> marks = new HashMap<>(), paid = new HashMap<>();

        int mark(UUID player, FestivalGames.Kind game) {
            return marks.containsKey(player) ? marks.get(player)[game.ordinal()] : 0;
        }

        int paid(UUID player, FestivalGames.Kind game) {
            return paid.containsKey(player) ? paid.get(player)[game.ordinal()] : 0;
        }
    }

    private static final class Data extends SavedData {
        private static final Factory<Data> FACTORY = new Factory<>(Data::new, Data::load);
        final Map<Long, Feast> feasts = new LinkedHashMap<>();
        /** The last day whose news was told. */
        long told = -1;

        static Data get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_festivals");
        }

        static Data load(CompoundTag tag, HolderLookup.Provider registries) {
            var data = new Data();
            data.told = tag.getLong("told");
            var blocks = registries.lookupOrThrow(Registries.BLOCK);
            for (var element : tag.getList("feasts", Tag.TAG_COMPOUND)) {
                var row = (CompoundTag) element;
                var feast = new Feast();
                feast.until = row.getLong("until");
                for (var one : row.getList("changes", Tag.TAG_COMPOUND)) {
                    var change = (CompoundTag) one;
                    feast.changes.put(change.getLong("pos"), new Change(NbtUtils.readBlockState(blocks, change.getCompound("was")), NbtUtils.readBlockState(blocks, change.getCompound("is"))));
                }
                for (var one : row.getList("players", Tag.TAG_COMPOUND)) {
                    var player = (CompoundTag) one;
                    feast.marks.put(player.getUUID("id"), java.util.Arrays.copyOf(player.getIntArray("marks"), FestivalGames.Kind.values().length));
                    feast.paid.put(player.getUUID("id"), java.util.Arrays.copyOf(player.getIntArray("paid"), FestivalGames.Kind.values().length));
                }
                data.feasts.put(row.getLong("village"), feast);
            }
            return data;
        }

        @Override
        public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
            tag.putLong("told", told);
            var rows = new ListTag();
            feasts.forEach((village, feast) -> {
                var row = new CompoundTag();
                row.putLong("village", village);
                row.putLong("until", feast.until);
                var changes = new ListTag();
                feast.changes.forEach((pos, change) -> {
                    var one = new CompoundTag();
                    one.putLong("pos", pos);
                    one.put("was", NbtUtils.writeBlockState(change.was));
                    one.put("is", NbtUtils.writeBlockState(change.is));
                    changes.add(one);
                });
                row.put("changes", changes);
                var players = new ListTag();
                feast.marks.forEach((id, marks) -> {
                    var one = new CompoundTag();
                    one.putUUID("id", id);
                    one.putIntArray("marks", marks);
                    one.putIntArray("paid", feast.paid.getOrDefault(id, new int[marks.length]));
                    players.add(one);
                });
                row.put("players", players);
                rows.add(row);
            });
            tag.put("feasts", rows);
            return tag;
        }
    }

    private Festival() {}

    // ---- the calendar

    /** Whether the day {@code day} is the one of the village centred at {@code village}. */
    static boolean dayOf(BlockPos village, long day) {
        int every = NpcLifeSettings.FESTIVAL_DAYS.get();
        return every > 0 && day > 0 && Math.floorMod(day + ((village.getX() * 0x9E3779B97F4A7C15L ^ village.getZ() * 0xC2B2AE3D27D4EB4FL) >>> 40), (long) every) == 0;
    }

    /** No village feasts while it is taken, besieged or waiting for an army. */
    public static boolean peaceful(ServerLevel level, BlockPos village) {
        var campaign = War.campaign(level);
        return !Conquest.fallen(level, village) && !Siege.active(village) && !War.fighting(village) && (campaign == null || !campaign.village().equals(village));
    }

    /** Whether a village feasts today, now or later. */
    public static boolean today(ServerLevel level, BlockPos village) {
        long time = Math.floorMod(level.getDayTime(), DAY);
        return on(level, village) || time < CLOSES && dayOf(village, level.getDayTime() / DAY) && peaceful(level, village);
    }

    /** Whether the feast is on in the village centred at {@code village}. */
    public static boolean on(ServerLevel level, BlockPos village) {
        var feast = Data.get(level).feasts.get(village.asLong());
        return feast != null && level.getGameTime() < feast.until;
    }

    /** The village that feasts where {@code pos} is, or null. */
    @Nullable
    static Settlement at(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return null;
        return Settlements.get(level).containing(pos).filter(village -> on(level, village.center)).orElse(null);
    }

    @Nullable
    static Feast feast(ServerLevel level, BlockPos village) {
        return Data.get(level).feasts.get(village.asLong());
    }

    /** Ticks left of the feast of {@code village}. */
    static int left(ServerLevel level, BlockPos village) {
        var feast = feast(level, village);
        return feast == null ? 0 : (int) Math.max(0, feast.until - level.getGameTime());
    }

    // ---- the square

    /** The feast begins in {@code village} and lasts {@code ticks}. */
    public static void begin(ServerLevel level, Settlement village, int ticks) {
        var data = Data.get(level);
        var before = data.feasts.get(village.center.asLong());
        if (before != null) takeDown(level, before);
        var feast = new Feast();
        feast.until = level.getGameTime() + ticks;
        data.feasts.put(village.center.asLong(), feast);
        dress(level, village, feast);
        data.setDirty();
        MapPackets.broadcast(level.getServer());
        for (var player : guests(level, village)) {
            player.displayClientMessage(Component.translatable("festival.medievalrpg.begins", Custom.of(village).title(), VillageWelcome.name(level, village.nameKey())).withStyle(ChatFormatting.GOLD), false);
        }
        level.playSound(null, village.square(), rpg.medievalrpg.sound.ModSounds.FEAST.get(), SoundSource.NEUTRAL, 4, 1);
    }

    /** Ends the feast, if there is one, as soon as the square can be seen to. */
    public static void end(ServerLevel level, BlockPos village) {
        var data = Data.get(level);
        var feast = data.feasts.get(village.asLong());
        if (feast == null) return;
        FestivalGames.close(level, village);
        feast.until = 0;
        data.setDirty();
        if (!level.isLoaded(village)) return;
        if (takeDown(level, feast)) data.feasts.remove(village.asLong());
        MapPackets.broadcast(level.getServer());
    }

    /** Whether everything is as it was before. */
    private static boolean takeDown(ServerLevel level, Feast feast) {
        for (var entry : new ArrayList<>(feast.changes.entrySet()).reversed()) {
            var pos = BlockPos.of(entry.getKey());
            if (!level.isLoaded(pos)) continue;
            // What somebody has built or broken there since then is theirs.
            if (level.getBlockState(pos) == entry.getValue().is) level.setBlock(pos, entry.getValue().was, FLAGS);
            feast.changes.remove(entry.getKey());
        }
        return feast.changes.isEmpty();
    }

    private static void put(ServerLevel level, Feast feast, BlockPos pos, BlockState next) {
        var was = level.getBlockState(pos);
        if (!free(was) || was.hasBlockEntity() || feast.changes.containsKey(pos.asLong())) return;
        if (level.setBlock(pos, next, FLAGS)) feast.changes.put(pos.asLong(), new Change(was, next));
    }

    /** Air, or grass and flowers, which come back later. */
    public static boolean free(BlockState state) {
        return state.isAir() || state.canBeReplaced() && state.getFluidState().isEmpty();
    }

    /** Where something may stand in the column of {@code pos}, near its height, or null. */
    @Nullable
    public static BlockPos floor(ServerLevel level, BlockPos pos) {
        if (!level.isLoaded(pos)) return null;
        for (int k = 0; k <= 6; k++) {
            var at = pos.above(k % 2 == 0 ? k / 2 : -(k + 1) / 2);
            if (free(level.getBlockState(at)) && free(level.getBlockState(at.above())) && level.getBlockState(at.below()).isFaceSturdy(level, at.below(), Direction.UP)) return at;
        }
        return null;
    }

    /** Stalls around the square, looking at its middle, and lamp posts with the colours of the people between them. */
    private static void dress(ServerLevel level, Settlement village, Feast feast) {
        var custom = Custom.of(village);
        double turn = RandomSource.create(village.center.asLong()).nextDouble() * Math.PI * 2;
        var stalls = new ArrayList<BlockPos>();
        // Where there is no room for a whole stall there may be for one without a back, or at least for a counter.
        for (var size : Size.values()) for (int apart = 9; apart >= 5 && stalls.size() < STALLS; apart -= 4) for (var at : around(village, 5, 17)) {
            if (stalls.size() == STALLS) break;
            int gap = apart;
            if (stalls.stream().anyMatch(other -> other.distSqr(at) < gap * gap)) continue;
            if (stall(level, village, feast, custom, at, size)) stalls.add(at);
        }
        for (int k = 0; k < POLES; k++) pole(level, village, feast, custom, turn + (k + 0.5) * Math.PI * 2 / POLES, k);
    }

    /** The columns around the middle of the village, the nearest first. */
    public static List<BlockPos> around(Settlement village, int from, int to) {
        int most = Math.min(to, village.radius() - 2);
        var all = new ArrayList<BlockPos>();
        for (int x = -most; x <= most; x++) for (int z = -most; z <= most; z++) {
            int far = x * x + z * z;
            if (far >= from * from && far <= most * most) all.add(village.square().offset(x, 0, z));
        }
        all.sort(java.util.Comparator.comparingDouble(at -> at.distSqr(village.square())));
        return all;
    }

    /** A stall with its roof on four posts, one with only the front ones, and a counter alone. */
    private enum Size {
        WHOLE(1, 2), NARROW(1, 0), COUNTER(0, 0);

        final int wide, deep;

        Size(int wide, int deep) {
            this.wide = wide;
            this.deep = deep;
        }
    }

    private static boolean stall(ServerLevel level, Settlement village, Feast feast, Custom custom, BlockPos column, Size size) {
        var back = Direction.getNearest(column.getX() - village.square().getX(), 0, column.getZ() - village.square().getZ());
        var side = back.getClockWise();
        var at = floor(level, column);
        if (at == null || !room(level, village, at, back, side, size)) return false;
        for (int s = -size.wide; s <= size.wide; s++) {
            put(level, feast, at.relative(side, s), FestivalGoods.stall().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, back.getOpposite()));
            if (size != Size.COUNTER) for (int b = 0; b <= size.deep; b++) put(level, feast, at.relative(side, s).relative(back, b).above(3), wool(s == 0 ? custom.second : custom.first));
        }
        if (size == Size.COUNTER) {
            put(level, feast, at.above(), Blocks.LANTERN.defaultBlockState());
            return true;
        }
        for (int s = -1; s <= 1; s += 2) for (int h = 0; h <= 2; h++) {
            if (h > 0) put(level, feast, at.relative(side, s).above(h), Blocks.SPRUCE_FENCE.defaultBlockState());
            if (size == Size.WHOLE) put(level, feast, at.relative(side, s).relative(back, 2).above(h), Blocks.SPRUCE_FENCE.defaultBlockState());
        }
        put(level, feast, at.relative(back, size.deep / 2).above(2), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
        if (size == Size.WHOLE) put(level, feast, at.relative(back, 2), Blocks.BARREL.defaultBlockState());
        return true;
    }

    /** Flat ground and nothing over it for a stall, with somewhere to stand before it, and on no path of the guards. */
    private static boolean room(ServerLevel level, Settlement village, BlockPos at, Direction back, Direction side, Size size) {
        for (int s = -size.wide; s <= size.wide; s++) for (int b = -1; b <= size.deep; b++) {
            var foot = at.relative(side, s).relative(back, b);
            if (!level.isLoaded(foot) || !level.getBlockState(foot.below()).isFaceSturdy(level, foot.below(), Direction.UP)) return false;
            for (int h = 0; h <= (b < 0 ? 1 : size == Size.COUNTER ? 2 : 3); h++) if (!free(level.getBlockState(foot.above(h)))) return false;
            if (b >= 0 && (foot.equals(village.spawn()) || village.patrol().contains(foot))) return false;
        }
        // Nobody is walled in: neither who stands there nor who lives behind.
        for (int s = -size.wide - 1; s <= size.wide + 1; s++) for (int b = 0; b <= size.deep + 2; b++) for (int h = 0; h < 2; h++) {
            var state = level.getBlockState(at.relative(side, s).relative(back, b).above(h));
            if (state.is(net.minecraft.tags.BlockTags.DOORS) || state.is(net.minecraft.tags.BlockTags.FENCE_GATES)) return false;
        }
        return level.getEntitiesOfClass(net.minecraft.world.entity.LivingEntity.class, new AABB(at).inflate(size.wide, 1, size.wide).expandTowards(net.minecraft.world.phys.Vec3.atLowerCornerOf(back.getNormal()).scale(size.deep))).isEmpty();
    }

    private static void pole(ServerLevel level, Settlement village, Feast feast, Custom custom, double angle, int number) {
        for (int far = 6; far <= Math.min(13, village.radius() - 1); far++) {
            var at = floor(level, village.square().offset((int) Math.round(Math.cos(angle) * far), 0, (int) Math.round(Math.sin(angle) * far)));
            if (at == null || at.equals(village.spawn()) || village.patrol().contains(at)) continue;
            boolean free = true;
            for (var around : BlockPos.betweenClosed(at.offset(-1, 0, -1), at.offset(1, 4, 1))) free &= free(level.getBlockState(around));
            if (!free) continue;
            for (int h = 0; h < 3; h++) put(level, feast, at.above(h), Blocks.SPRUCE_FENCE.defaultBlockState());
            put(level, feast, at.above(3), wool(number % 2 == 0 ? custom.first : custom.second));
            for (var side : new Direction[]{Direction.getNearest(Math.cos(angle), 0, Math.sin(angle)).getClockWise(), Direction.getNearest(Math.cos(angle), 0, Math.sin(angle)).getCounterClockWise()}) {
                put(level, feast, at.above(3).relative(side), Blocks.SPRUCE_FENCE.defaultBlockState().setValue(net.minecraft.world.level.block.PipeBlock.PROPERTY_BY_DIRECTION.get(side.getOpposite()), true));
                put(level, feast, at.above(2).relative(side), Blocks.LANTERN.defaultBlockState().setValue(LanternBlock.HANGING, true));
            }
            return;
        }
    }

    private static BlockState wool(DyeColor colour) {
        return net.minecraft.core.registries.BuiltInRegistries.BLOCK.get(net.minecraft.resources.ResourceLocation.withDefaultNamespace(colour.getName() + "_wool")).defaultBlockState();
    }

    // ---- the day

    static List<ServerPlayer> guests(ServerLevel level, Settlement village) {
        return level.players().stream().filter(player -> !player.isSpectator()
                && Math.hypot(player.getX() - village.center.getX(), player.getZ() - village.center.getZ()) <= village.radius() + 24).toList();
    }

    /** Fire in the sky with the colours of the people, over {@code at}. */
    static void firework(ServerLevel level, Custom custom, BlockPos at) {
        var random = level.getRandom();
        var rocket = new ItemStack(Items.FIREWORK_ROCKET);
        var shape = FireworkExplosion.Shape.values()[random.nextInt(FireworkExplosion.Shape.values().length)];
        rocket.set(DataComponents.FIREWORKS, new Fireworks(1, List.of(new FireworkExplosion(shape, it.unimi.dsi.fastutil.ints.IntList.of(custom.first.getFireworkColor()),
                it.unimi.dsi.fastutil.ints.IntList.of(custom.second.getFireworkColor()), true, random.nextBoolean()))));
        level.addFreshEntity(new FireworkRocketEntity(level, at.getX() + 0.5, at.getY() + 1, at.getZ() + 0.5, rocket));
    }

    /** Fire in the sky over {@code village}. */
    public static void sky(ServerLevel level, Settlement village, BlockPos at) {
        firework(level, Custom.of(village), at);
    }

    /** The neighbours in the square dance, and when night falls there are fireworks. */
    private static void enjoy(ServerLevel level, Settlement village) {
        var random = level.getRandom();
        for (var one : level.getEntitiesOfClass(Villager.class, new AABB(village.square()).inflate(14, 6, 14))) {
            if (one.isSleeping() || one.isPassenger() || Siege.defender(one) || random.nextInt(4) != 0) continue;
            if (one.onGround() && one.getNavigation().isDone()) {
                one.getJumpControl().jump();
                one.setYBodyRot(random.nextFloat() * 360);
            }
            level.sendParticles(ParticleTypes.NOTE, one.getX(), one.getEyeY() + 0.7, one.getZ(), 0, random.nextDouble(), 0, 0, 1);
        }
        long time = Math.floorMod(level.getDayTime(), DAY);
        if ((time >= EVENING || left(level, village.center) < 1_200) && random.nextInt(4) == 0 && village.habitat != rpg.medievalrpg.village.Culture.Habitat.CAVERN) {
            firework(level, Custom.of(village), village.square().offset(random.nextInt(17) - 8, 4, random.nextInt(17) - 8));
        }
    }

    /** Tells everybody not too far away which villages feast today. */
    private static void news(ServerLevel level, Data data, long day) {
        if (data.told == day) return;
        data.told = day;
        data.setDirty();
        for (var village : Settlements.get(level).all()) {
            if (!dayOf(village.center, day) || !peaceful(level, village.center)) continue;
            for (var player : level.players()) {
                double x = village.center.getX() - player.getX(), z = village.center.getZ() - player.getZ();
                if (Math.hypot(x, z) > NEWS || Sides.of(player) != village.side()) continue;
                player.displayClientMessage(Component.translatable("festival.medievalrpg.news", Custom.of(village).title(), VillageWelcome.name(level, village.nameKey()), (int) Math.hypot(x, z),
                        War.direction(x, z)).withStyle(ChatFormatting.GOLD), false);
            }
        }
    }

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        FestivalGames.tick(level);
        if (level.getGameTime() % TURN != 0) return;
        var data = Data.get(level);
        long day = level.getDayTime() / DAY, time = Math.floorMod(level.getDayTime(), DAY);
        boolean open = time >= OPENS && time < CLOSES;
        if (open) news(level, data, day);
        for (var village : Settlements.get(level).everywhere()) {
            var feast = data.feasts.get(village.center.asLong());
            if (feast == null) {
                // In the village of a player it is they who say when.
                if (open && !village.owned() && dayOf(village.center, day) && peaceful(level, village.center) && level.isPositionEntityTicking(village.center)
                        && !guests(level, village).isEmpty()) begin(level, village, (int) (CLOSES - time));
            } else if (level.getGameTime() >= feast.until || !peaceful(level, village.center)) {
                end(level, village.center);
            } else if (level.isPositionEntityTicking(village.center)) {
                enjoy(level, village);
            }
        }
    }
}
