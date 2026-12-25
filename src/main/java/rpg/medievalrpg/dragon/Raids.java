package rpg.medievalrpg.dragon;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.npc.Conquest;
import rpg.medievalrpg.npc.NpcGuards;
import rpg.medievalrpg.npc.NpcLifeSettings;
import rpg.medievalrpg.npc.War;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

/**
 * Now and then a dragon whose lair has been seen, and who has no truce with anybody, goes for a village near some player.
 * There is time to get there; it burns roofs, which are mended afterwards ({@link Scorch}), and leaves when it has had
 * enough or when it is hurt. Neighbours may die of it, but not those of a player's own village, who are only wounded.
 */
public final class Raids {
    static final int WARNING = 3_600, LASTS = 4_200;
    /** How far from its lair a dragon goes, and how far from a player what it burns may be. */
    private static final int FLIES = 1_600, NEAR = 420;
    /** How much of its strength it is ready to lose. */
    private static final float ENOUGH = 0.35F;
    private static final int XP = 400;
    @Nullable private static Dragon flying;

    private Raids() {}

    /** One dragon over one village. */
    static final class Flight {
        private final BlockPos village;
        private final int radius;
        private final String name;
        private final long ends;
        private final float began;
        private final Set<UUID> fighters = new HashSet<>();
        private int leaving;

        Flight(ServerLevel level, Settlement village, float began) {
            this.village = village.center;
            radius = Math.min(48, village.radius());
            name = VillageWelcome.name(level, village.nameKey());
            ends = level.getGameTime() + LASTS;
            this.began = began;
        }

        BlockPos village() {
            return village;
        }

        int radius() {
            return radius;
        }

        void fought(ServerPlayer player) {
            fighters.add(player.getUUID());
        }

        /** False while it is on its way out, or gone. */
        boolean tick(ServerLevel level, Dragon dragon) {
            if (leaving > 0) {
                var away = dragon.position().subtract(Vec3.atCenterOf(village)).multiply(1, 0, 1);
                away = away.lengthSqr() < 1 ? new Vec3(1, 0, 0) : away.normalize();
                dragon.depart(away.scale(0.8).add(0, 0.4, 0));
                if (++leaving > 90) home(level, dragon);
                return false;
            }
            if (dragon.tickCount % 100 == 1) NpcGuards.alert(level, village, dragon);
            float left = dragon.getHealth() / dragon.getMaxHealth();
            boolean beaten = left < began - ENOUGH;
            if (!beaten && level.getGameTime() < ends) return true;
            leaving = 1;
            tell(level, Component.translatable("dragon.medievalrpg.raid." + (beaten ? "driven" : "leaves"), dragon.getDisplayName(), name).withStyle(beaten ? ChatFormatting.GOLD : ChatFormatting.GRAY));
            if (beaten) reward(level);
            return false;
        }

        /** It burns one of the houses it flies over. */
        void burn(ServerLevel level, Dragon dragon) {
            for (int tries = 0; tries < 24; tries++) {
                double angle = level.random.nextDouble() * Math.PI * 2, far = Math.sqrt(level.random.nextDouble()) * radius;
                var at = Scorch.roof(level, village.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)));
                if (at == null) continue;
                Scorch.burn(level, village, at, dragon.kind(), 2.2 + level.random.nextDouble());
                var mouth = dragon.mouth();
                var way = Vec3.atCenterOf(at).subtract(mouth);
                dragon.kind().breathe(level, mouth, way.normalize(), way.length(), 0.6);
                dragon.kind().burst(level, Vec3.atBottomCenterOf(at.above()), 3);
                level.playSound(null, at, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.HOSTILE, 2, 0.7F);
                return;
            }
        }

        void won(ServerLevel level) {
            reward(level);
            end(level);
        }

        private void reward(ServerLevel level) {
            for (var player : level.players()) {
                if (!fighters.contains(player.getUUID()) || !player.isAlive()) continue;
                gift(player, "siege/dragon");
                Medievalrpg.progression().awardXp(player, XP);
                Milestones.grant(player, "drive_dragon");
            }
        }

        private static void home(ServerLevel level, Dragon dragon) {
            var data = Lairs.get(level);
            var lair = Lairs.of(dragon);
            if (lair != null) lair.health = Math.max(0.3F, dragon.getHealth() / dragon.getMaxHealth());
            dragon.discard();
            end(level);
            data.setDirty();
        }

        private static void end(ServerLevel level) {
            flying = null;
            var data = Lairs.get(level);
            data.target = data.raider = null;
            rest(level, data);
        }
    }

    /** What {@code table} holds goes to {@code player}. */
    static void gift(ServerPlayer player, String table) {
        var level = player.serverLevel();
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, player.position()).withParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.GIFT);
        var loot = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, table)));
        for (var stack : loot.getRandomItems(params)) ItemHandlerHelper.giveItemToPlayer(player, stack);
    }

    /** Whether a dragon is on its way to {@code village} or over it. */
    public static boolean against(ServerLevel level, BlockPos village) {
        return village.equals(Lairs.get(level).target);
    }

    static boolean flying() {
        return flying != null && !flying.isRemoved();
    }

    /** Whether a dragon is over the village where {@code player} is. */
    public static boolean around(ServerPlayer player) {
        return flying() && flying.level() == player.level() && flying.raid != null && player.blockPosition().closerThan(flying.raid.village(), flying.raid.radius() + 50);
    }

    private static void rest(ServerLevel level, Lairs data) {
        data.next = level.getGameTime() + (long) (NpcLifeSettings.DRAGON_DAYS.get() * Lairs.DAY * (0.6 + level.random.nextDouble() * 0.8));
        data.setDirty();
    }

    private static void tell(ServerLevel level, Component text) {
        for (var player : level.players()) player.displayClientMessage(text, false);
    }

    /** Every two seconds: the next raid is thought of, announced and begun. */
    static void plan(ServerLevel level, Lairs data) {
        if (flying != null) {
            // Taken out of the world by something else than us.
            if (flying.isRemoved() || flying.raid == null || level.getGameTime() > flying.raid.ends + 400) {
                flying.discard();
                Flight.end(level);
            } else if (!level.isPositionEntityTicking(flying.blockPosition())) {
                // Beyond where things move it would hang in the air for good.
                if (flying.raid.leaving > 0) Flight.home(level, flying);
                else flying.moveTo(flying.raid.village.getX() + 0.5, flying.raid.village.getY() + 17, flying.raid.village.getZ() + 0.5);
            }
            return;
        }
        long now = level.getGameTime();
        if (data.target != null) {
            if (now >= data.arrives) arrive(level, data);
            return;
        }
        if (NpcLifeSettings.DRAGON_DAYS.get() <= 0 || data.all.isEmpty()) return;
        if (data.next == 0) rest(level, data);
        if (now < data.next) return;
        for (var lair : data.all.values()) if (ready(level, lair)) {
            var village = village(level, lair.home);
            if (village != null) {
                announce(level, data, lair, village, WARNING);
                return;
            }
        }
        data.next = now + 2_400;
        data.setDirty();
    }

    /** From which stage on they go for a village. */
    private static final int DARES = 3;

    private static boolean ready(ServerLevel level, Lairs.Lair lair) {
        long now = level.getGameTime();
        var dragon = Lairs.live(level, lair);
        // The young ones do not dare.
        return lair.alive && lair.stage >= DARES && now >= lair.away && lair.health > 0.6F && (dragon == null || dragon.state() == Dragon.State.SLEEP) && lair.memories.values().stream().noneMatch(memory -> memory.truce > now);
    }

    @Nullable
    private static Settlement village(ServerLevel level, BlockPos home) {
        var army = War.campaign(level);
        return Settlements.get(level).all().stream().filter(village -> !village.great() && !Conquest.fallen(level, village.center) && !(army != null && army.village().equals(village.center)))
                .filter(village -> Math.sqrt(village.center.distSqr(home)) < FLIES && level.players().stream().anyMatch(player -> !player.isSpectator() && player.blockPosition().closerThan(village.center, NEAR)))
                .min(Comparator.comparingDouble(village -> village.center.distSqr(home))).orElse(null);
    }

    private static void announce(ServerLevel level, Lairs data, Lairs.Lair lair, Settlement village, int ticks) {
        data.target = village.center;
        data.raider = lair.home;
        data.arrives = level.getGameTime() + ticks;
        data.setDirty();
        var name = VillageWelcome.name(level, village.nameKey());
        for (var player : level.players()) {
            double x = village.center.getX() - player.getX(), z = village.center.getZ() - player.getZ();
            player.displayClientMessage(Component.translatable("dragon.medievalrpg.raid.comes", lair.title(), name, Math.max(1, ticks / 1200)).withStyle(ChatFormatting.RED)
                    .append(" ").append(Component.translatable("dragon.medievalrpg.raid.where", (int) Math.hypot(x, z), War.direction(x, z)).withStyle(ChatFormatting.GRAY)), false);
            player.playNotifySound(DragonVoice.GROWL.of(lair.kind, lair.stage), SoundSource.HOSTILE, 0.8F, 0.8F);
        }
    }

    private static void arrive(ServerLevel level, Lairs data) {
        var lair = data.raider == null ? null : data.all.get(data.raider.asLong());
        var village = Settlements.get(level).at(data.target).orElse(null);
        if (lair == null || !lair.alive || village == null || !level.isPositionEntityTicking(village.center)) {
            // With nobody there it only flies by.
            if (village != null && lair != null && lair.alive) tell(level, Component.translatable("dragon.medievalrpg.raid.passes", lair.title(), VillageWelcome.name(level, village.nameKey())).withStyle(ChatFormatting.GRAY));
            data.target = data.raider = null;
            rest(level, data);
            return;
        }
        var home = Lairs.live(level, lair);
        if (home != null) {
            // Whoever is fighting it at home keeps it there.
            if (home.state() != Dragon.State.SLEEP) {
                data.target = data.raider = null;
                rest(level, data);
                return;
            }
            home.discard();
        }
        lair.body = null;
        var dragon = Lairs.body(level, lair);
        if (dragon == null) return;
        dragon.setCustomName(lair.title());
        dragon.raid = new Flight(level, village, lair.health);
        double angle = Math.atan2(lair.home.getZ() - village.center.getZ(), lair.home.getX() - village.center.getX());
        // From as far as things move around there.
        double far = 45;
        while (far > 4 && !level.isPositionEntityTicking(village.center.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)))) far -= 8;
        dragon.swoop(new Vec3(village.center.getX() + Math.cos(angle) * far, village.center.getY() + 32, village.center.getZ() + Math.sin(angle) * far));
        flying = dragon;
        data.setDirty();
        level.addFreshEntity(dragon);
        level.playSound(null, village.center, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 4, 0.7F);
        level.playSound(null, village.center, DragonVoice.ROAR.of(lair.kind, lair.stage), SoundSource.HOSTILE, 8, 0.8F);
        tell(level, Component.translatable("dragon.medievalrpg.raid.begins", lair.title(), VillageWelcome.name(level, village.nameKey())).withStyle(ChatFormatting.RED));
    }

    /** One of the dragons that live near enough and have no truce with anybody goes for {@code village} in {@code ticks}; false if there is none. */
    public static boolean visit(ServerLevel level, Settlement village, int ticks) {
        var data = Lairs.get(level);
        if (NpcLifeSettings.DRAGON_DAYS.get() <= 0 || flying() || data.target != null) return false;
        for (var lair : data.all.values()) if (ready(level, lair) && Math.sqrt(village.center.distSqr(lair.home)) < FLIES) {
            announce(level, data, lair, village, ticks);
            return true;
        }
        return false;
    }

    /** For the administration command: the nearest lair sends its dragon to {@code village} in {@code ticks}: who comes, or null if there is none ready. */
    @Nullable
    public static Component order(ServerLevel level, Settlement village, int ticks) {
        var data = Lairs.get(level);
        var lair = flying() ? null : data.all.values().stream().filter(one -> one.alive && one.stage >= DARES).min(Comparator.comparingDouble(one -> one.home.distSqr(village.center))).orElse(null);
        if (lair == null) return null;
        announce(level, data, lair, village, ticks);
        return lair.title();
    }

    static void onStopped() {
        flying = null;
    }
}
