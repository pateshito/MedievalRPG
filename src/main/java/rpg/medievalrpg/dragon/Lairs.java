package rpg.medievalrpg.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.npc.NpcLifeSettings;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Every lair that has been seen, who lives in it and what they remember of each player. A lair outlives its dragon: some
 * time after one is slain another moves in, with its own name, that knows who killed the one before. A dragon away from
 * home, burning a village or fooled by a lie, has no body there until it comes back.
 */
public final class Lairs extends SavedData {
    private static final Factory<Lairs> FACTORY = new Factory<>(Lairs::new, Lairs::load);
    static final long DAY = 24_000;
    /** How long a tribute is respected, how long a theft or a lie is not forgiven, and how far what belongs to a hoard may be. */
    static final long TRUCE = 10 * DAY, FURY = 4 * DAY;
    private static final int HOARD = 30, EVERY = 40;
    private static final Map<DragonKind, String[]> NAMES = Map.of(
            DragonKind.FIRE, new String[]{"Ashkar", "Ignaroth", "Brasamir", "Vulkaris", "Cindrael", "Pyrrhos", "Emberyn"},
            DragonKind.ICE, new String[]{"Hielvar", "Nivareth", "Skjoldris", "Glaceon", "Ymirath", "Boreas", "Isvalen"},
            DragonKind.VENOM, new String[]{"Zisskar", "Morvenna", "Tosigar", "Vashneth", "Ophidis", "Mirelurk", "Sathrix"},
            DragonKind.STORM, new String[]{"Tronador", "Kelathar", "Fulgoris", "Raijeth", "Voltaryn", "Cirrael", "Tempesth"});

    /** What a dragon remembers of somebody. */
    static final class Memory {
        int goodwill, errand = -1;
        long truce, fury, riddle = -1;
        boolean fought, egg, slayer;
    }

    static final class Lair {
        final BlockPos home;
        final DragonKind kind;
        String name = "";
        /** Who lived here before, if they were slain. */
        String before = "";
        int coat;
        /** The stage of whoever lives here: the place is as large as it needs. */
        int stage = DragonStage.LAST;
        boolean alive = true, fromWorld;
        long returns, away;
        /** What is left of its strength, from 0 to 1. */
        float health = 1;
        @Nullable UUID body;
        int missing;
        final Map<UUID, Memory> memories = new HashMap<>();

        Lair(BlockPos home, DragonKind kind) {
            this.home = home;
            this.kind = kind;
        }

        Memory of(Player player) {
            return memories.computeIfAbsent(player.getUUID(), key -> new Memory());
        }

        Component title() {
            return Component.translatable("dragon.medievalrpg.named." + kind.getSerializedName(), name);
        }
    }

    final Map<Long, Lair> all = new HashMap<>();
    /** The raid being prepared, or when the next may be thought of. */
    @Nullable BlockPos target, raider;
    long arrives, next;

    static Lairs get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_dragons");
    }

    static Lairs load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new Lairs();
        data.next = tag.getLong("next");
        if (tag.contains("target")) {
            data.target = BlockPos.of(tag.getLong("target"));
            data.raider = BlockPos.of(tag.getLong("raider"));
            data.arrives = tag.getLong("arrives");
        }
        for (var each : tag.getList("lairs", Tag.TAG_COMPOUND)) {
            var saved = (CompoundTag) each;
            var lair = new Lair(BlockPos.of(saved.getLong("home")), DragonKind.values()[Math.floorMod(saved.getInt("kind"), DragonKind.values().length)]);
            lair.name = saved.getString("name");
            lair.before = saved.getString("before");
            lair.coat = saved.getInt("coat");
            if (saved.contains("stage")) lair.stage = DragonStage.check(saved.getInt("stage"));
            lair.alive = saved.getBoolean("alive");
            lair.fromWorld = saved.getBoolean("world");
            lair.returns = saved.getLong("returns");
            lair.away = saved.getLong("away");
            lair.health = saved.getFloat("health");
            if (saved.hasUUID("body")) lair.body = saved.getUUID("body");
            for (var one : saved.getList("memories", Tag.TAG_COMPOUND)) {
                var kept = (CompoundTag) one;
                var memory = new Memory();
                memory.goodwill = kept.getInt("goodwill");
                memory.errand = kept.getInt("errand");
                memory.truce = kept.getLong("truce");
                memory.fury = kept.getLong("fury");
                memory.riddle = kept.getLong("riddle");
                memory.fought = kept.getBoolean("fought");
                memory.egg = kept.getBoolean("egg");
                memory.slayer = kept.getBoolean("slayer");
                lair.memories.put(kept.getUUID("who"), memory);
            }
            data.all.put(lair.home.asLong(), lair);
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        tag.putLong("next", next);
        if (target != null && raider != null) {
            tag.putLong("target", target.asLong());
            tag.putLong("raider", raider.asLong());
            tag.putLong("arrives", arrives);
        }
        var list = new ListTag();
        for (var lair : all.values()) {
            var saved = new CompoundTag();
            saved.putLong("home", lair.home.asLong());
            saved.putInt("kind", lair.kind.ordinal());
            saved.putString("name", lair.name);
            saved.putString("before", lair.before);
            saved.putInt("coat", lair.coat);
            saved.putInt("stage", lair.stage);
            saved.putBoolean("alive", lair.alive);
            saved.putBoolean("world", lair.fromWorld);
            saved.putLong("returns", lair.returns);
            saved.putLong("away", lair.away);
            saved.putFloat("health", lair.health);
            if (lair.body != null) saved.putUUID("body", lair.body);
            var memories = new ListTag();
            lair.memories.forEach((who, memory) -> {
                var kept = new CompoundTag();
                kept.putUUID("who", who);
                kept.putInt("goodwill", memory.goodwill);
                kept.putInt("errand", memory.errand);
                kept.putLong("truce", memory.truce);
                kept.putLong("fury", memory.fury);
                kept.putLong("riddle", memory.riddle);
                kept.putBoolean("fought", memory.fought);
                kept.putBoolean("egg", memory.egg);
                kept.putBoolean("slayer", memory.slayer);
                memories.add(kept);
            });
            saved.put("memories", memories);
            list.add(saved);
        }
        tag.put("lairs", list);
        return tag;
    }

    // ---- what the dragons ask

    @Nullable
    static Lair of(Dragon dragon) {
        return dragon.home() == null || !(dragon.level() instanceof ServerLevel level) ? null : get(level).all.get(dragon.home().asLong());
    }

    /** Whether {@code dragon}, that has just come into the world, is the one that lives in its lair; a new one founds it. */
    static boolean known(Dragon dragon) {
        var level = (ServerLevel) dragon.level();
        var data = get(level);
        boolean first = dragon.home() == null;
        if (first) dragon.settle(dragon.blockPosition(), dragon.fromWorld());
        var home = dragon.home();
        var lair = data.all.get(home.asLong());
        if (lair == null || first && lair.kind != dragon.kind() && live(level, lair) == null) {
            lair = new Lair(home, dragon.kind());
            lair.fromWorld = dragon.fromWorld();
            lair.coat = dragon.coat();
            lair.stage = dragon.stage();
            lair.name = name(dragon.kind(), dragon.getRandom(), "");
            lair.body = dragon.getUUID();
            data.all.put(home.asLong(), lair);
        } else if (first && lair.kind == dragon.kind() && live(level, lair) == null) {
            // Somebody put a new one where another was.
            lair.alive = true;
            lair.away = 0;
            lair.stage = dragon.stage();
            lair.body = dragon.getUUID();
        } else if (!lair.alive || !dragon.getUUID().equals(lair.body)) return false;
        dragon.setCustomName(lair.title());
        data.setDirty();
        return true;
    }

    private static String name(DragonKind kind, RandomSource random, String not) {
        var names = NAMES.get(kind);
        int pick = random.nextInt(names.length);
        return names[pick].equals(not) ? names[(pick + 1) % names.length] : names[pick];
    }

    static boolean furious(Dragon dragon, ServerPlayer player) {
        var lair = of(dragon);
        return lair != null && lair.of(player).fury > dragon.level().getGameTime();
    }

    /** Whoever raises a hand against it has no truce any more. */
    static void attacked(Dragon dragon, ServerPlayer player) {
        var lair = of(dragon);
        if (lair == null) return;
        var memory = lair.of(player);
        if (memory.fought && memory.truce == 0 && memory.goodwill == 0) return;
        memory.fought = true;
        memory.truce = 0;
        memory.goodwill = 0;
        memory.errand = -1;
        get(player.serverLevel()).setDirty();
    }

    static void slain(Dragon dragon, List<ServerPlayer> by) {
        var lair = of(dragon);
        if (lair == null) return;
        var data = get((ServerLevel) dragon.level());
        lair.memories.clear();
        for (var player : by) lair.of(player).slayer = true;
        lair.alive = false;
        lair.body = null;
        lair.before = lair.name;
        lair.returns = dragon.level().getGameTime() + NpcLifeSettings.DRAGON_RETURN_DAYS.get() * DAY;
        // Only those that the world made are lived in again.
        if (!lair.fromWorld) data.all.remove(lair.home.asLong());
        data.setDirty();
    }

    /** It has gone with somebody: its lair is empty until another of its age finds it. */
    static void tamed(Dragon dragon) {
        slain(dragon, List.of());
    }

    /** It flies away, and is back in {@code ticks}. */
    static void leave(Dragon dragon, int ticks) {
        var lair = of(dragon);
        if (lair == null) return;
        var level = (ServerLevel) dragon.level();
        lair.health = dragon.getHealth() / dragon.getMaxHealth();
        lair.away = level.getGameTime() + ticks;
        lair.body = null;
        level.sendParticles(ParticleTypes.CLOUD, dragon.getX(), dragon.getY() + 1, dragon.getZ(), 120, 4, 1, 4, 0.1);
        level.playSound(null, dragon.blockPosition(), net.minecraft.sounds.SoundEvents.ENDER_DRAGON_FLAP, net.minecraft.sounds.SoundSource.HOSTILE, 5, 0.7F);
        dragon.discard();
        get(level).setDirty();
    }

    /** The one that lives in {@code lair}, if it is in the loaded world. */
    @Nullable
    static Dragon live(ServerLevel level, Lair lair) {
        return lair.body != null && level.getEntity(lair.body) instanceof Dragon dragon && dragon.isAlive() ? dragon : null;
    }

    // ---- time goes by

    public static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % EVERY != 0) return;
        var data = get(level);
        for (var lair : List.copyOf(data.all.values())) data.turn(level, lair);
        Raids.plan(level, data);
    }

    private void turn(ServerLevel level, Lair lair) {
        long now = level.getGameTime();
        boolean here = level.isPositionEntityTicking(lair.home);
        if (!lair.alive) {
            // Nobody sees it arrive.
            if (now < lair.returns || !here || level.hasNearbyAlivePlayer(lair.home.getX(), lair.home.getY(), lair.home.getZ(), 40)) return;
            var killers = new HashMap<>(lair.memories);
            killers.values().removeIf(memory -> !memory.slayer);
            lair.memories.clear();
            lair.memories.putAll(killers);
            lair.alive = true;
            lair.health = 1;
            lair.name = name(lair.kind, level.random, lair.before);
            lair.coat = level.random.nextInt(rpg.medievalrpg.mount.Mount.COATS);
            lair.away = 0;
            setDirty();
        }
        if (!here || now < lair.away || lair.home.equals(raider) && Raids.flying()) return;
        if (live(level, lair) != null) {
            lair.missing = 0;
            return;
        }
        // One that has just been loaded may not be there yet.
        if (lair.body != null && ++lair.missing < 4) return;
        lair.missing = 0;
        var dragon = body(level, lair);
        if (dragon == null) return;
        dragon.moveTo(lair.home.getX() + 0.5, lair.home.getY(), lair.home.getZ() + 0.5, level.random.nextFloat() * 360, 0);
        lair.body = dragon.getUUID();
        setDirty();
        level.addFreshEntity(dragon);
    }

    /** The one that lives in {@code lair}, as it was, still out of the world. */
    @Nullable
    static Dragon body(ServerLevel level, Lair lair) {
        var dragon = Dragons.wild(lair.kind).create(level);
        if (dragon == null) return null;
        dragon.settle(lair.home, lair.fromWorld);
        dragon.setCoat(lair.coat);
        dragon.stage(lair.stage);
        dragon.setHealth(Math.max(1, dragon.getMaxHealth() * lair.health));
        return dragon;
    }

    // ---- what belongs to them

    private static boolean treasure(BlockState state) {
        return state.is(Blocks.GOLD_BLOCK) || state.is(Blocks.RAW_GOLD_BLOCK) || state.is(Blocks.EMERALD_BLOCK) || state.is(Blocks.DIAMOND_BLOCK) || state.is(Tags.Blocks.CHESTS) || state.getBlock() instanceof DragonEggBlock;
    }

    public static void onBreak(BlockEvent.BreakEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && treasure(event.getState())) robbed(player, event.getPos());
    }

    public static void onOpen(PlayerInteractEvent.RightClickBlock event) {
        if (event.getEntity() instanceof ServerPlayer player && player.serverLevel().getBlockState(event.getPos()).is(Tags.Blocks.CHESTS)) robbed(player, event.getPos());
    }

    /** {@code player} has laid a hand on what is at {@code pos}: whoever goes on tiptoe may get away with it. */
    static void robbed(ServerPlayer player, BlockPos pos) {
        var level = player.serverLevel();
        if (level.dimension() != Level.OVERWORLD || player.isCreative() || player.isSpectator()) return;
        var data = get(level);
        for (var lair : data.all.values()) {
            if (!lair.alive || !lair.home.closerThan(pos, HOARD)) continue;
            var dragon = live(level, lair);
            boolean asleep = dragon != null && dragon.state() == Dragon.State.SLEEP;
            if (asleep && player.isShiftKeyDown() && player.getRandom().nextInt(4) != 0) return;
            var memory = lair.of(player);
            memory.fury = level.getGameTime() + FURY;
            memory.goodwill = 0;
            memory.truce = 0;
            data.setDirty();
            if (dragon == null || !asleep && dragon.state() != Dragon.State.AWAKE) return;
            player.displayClientMessage(Component.translatable("dragon.medievalrpg.thief", dragon.getDisplayName()).withStyle(ChatFormatting.RED), false);
            dragon.anger(player);
            return;
        }
    }

    // ---- what is said of them

    /** When each player may hear of a dragon again. */
    private static final Map<UUID, Long> HEARD = new HashMap<>();

    /** The neighbours of a village tell {@code player}, once a day at most, of the nearest dragon, while they have met none around. */
    public static void rumour(ServerPlayer player) {
        var level = player.serverLevel();
        long now = level.getGameTime();
        if (level.dimension() != Level.OVERWORLD || HEARD.getOrDefault(player.getUUID(), 0L) > now) return;
        HEARD.put(player.getUUID(), now + DAY);
        for (var lair : get(level).all.values()) if (lair.alive && lair.memories.containsKey(player.getUUID()) && lair.home.closerThan(player.blockPosition(), 3_000)) return;
        rpg.medievalrpg.stronghold.Foes.pointToLair(player);
    }

    static void forget() {
        HEARD.clear();
    }

    // ---- for the administration command

    /** One line for each lair that is known. */
    public static List<String> describe(ServerLevel level) {
        long now = level.getGameTime();
        return get(level).all.values().stream().map(lair -> lair.kind.getSerializedName() + " " + lair.name + ", stage " + lair.stage + " [" + lair.home.toShortString() + "] "
                + (lair.alive ? live(level, lair) != null ? "here" : "not loaded or away" : "slain, another in " + Math.max(0, (lair.returns - now) / DAY) + " days")).toList();
    }
}
