package rpg.medievalrpg.npc;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.BossEvent;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.RoyalQuests;
import rpg.medievalrpg.player.Milestones;
import rpg.medievalrpg.player.character.Betrayal;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.character.Sides;
import rpg.medievalrpg.stronghold.Foes;
import rpg.medievalrpg.village.Settlement;
import rpg.medievalrpg.village.Settlements;
import rpg.medievalrpg.village.VillageWelcome;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The assault on a village of the Crown, from the moment somebody of the Legion plants a war banner in its square: three
 * waves of defenders come besides its own guards, the last one led by its champion. With all of them beaten the village
 * falls ({@link Conquest}); if the attackers die or leave, it holds. A siege does not outlive a restart.
 */
public final class Siege {
    /** On those who come to defend the village: they are of no household and leave when it is over. */
    private static final String DEFENDER = "medievalrpg:defender";
    static final int WAVES = 3;
    /** How far from the centre of the village the banner may be planted. */
    static final int PLANT = 40;
    private static final int TURN = 10, BREATH = 100, ABANDONED = 600, HIDDEN = 1_200;
    private static final int TRUST = 6, XP = 900;
    private static final ResourceLocation CHAMPION = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "champion");
    private static final Map<Long, Siege> ACTIVE = new HashMap<>();

    private final Settlement village;
    private final BlockPos banner;
    private final ServerBossEvent bar;
    private final List<Villager> defenders = new ArrayList<>();
    private int wave = -1, size = 1;
    private long next, since, alone;

    private Siege(ServerLevel level, Settlement village, BlockPos banner) {
        this.village = village;
        this.banner = banner;
        this.bar = new ServerBossEvent(Component.translatable("siege.medievalrpg.bar", name(level, village)), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_6);
        this.next = level.getGameTime() + BREATH;
        this.alone = level.getGameTime();
    }

    private static String name(ServerLevel level, Settlement village) {
        return VillageWelcome.name(level, village.nameKey());
    }

    /** Whether {@code villager} came to defend a besieged village. */
    static boolean defender(Villager villager) {
        return villager.getPersistentData().getBoolean(DEFENDER);
    }

    /** Whether {@code player} may take villages of the Crown: one of the Legion, or who has sworn to go over to it. */
    static boolean attacker(ServerPlayer player) {
        return Sides.evil(player) || Betrayal.sworn(player) == Side.EVIL;
    }

    /** Whether {@code player} is an attacker of {@code village} while it is besieged. */
    static boolean attacks(BlockPos village, ServerPlayer player) {
        return ACTIVE.containsKey(village.asLong()) && attacker(player);
    }

    static boolean active(BlockPos village) {
        return ACTIVE.containsKey(village.asLong());
    }

    /** Plants the banner at {@code pos}: a siege begins, or the key of why it cannot. */
    public static String begin(ServerLevel level, ServerPlayer player, BlockPos pos) {
        if (!attacker(player)) return "side";
        var village = level.dimension() == Level.OVERWORLD ? Settlements.get(level).containing(pos).orElse(null) : null;
        if (village == null) return "nowhere";
        if (village.owned()) return "owned";
        if (village.dark()) return "own";
        if (village.capital()) return "capital";
        if (Conquest.fallen(level, village.center)) return "fallen";
        if (active(village.center) || War.fighting(village.center)) return "active";
        if (Conquest.rests(level, village.center)) return "rests";
        if (Math.hypot(pos.getX() - village.center.getX(), pos.getZ() - village.center.getZ()) > PLANT) return "far";
        var siege = new Siege(level, village, pos.immutable());
        ACTIVE.put(village.center.asLong(), siege);
        siege.tell(level, "begins", ChatFormatting.DARK_RED);
        level.playSound(null, pos, rpg.medievalrpg.sound.ModSounds.horn(true), SoundSource.HOSTILE, 64, 1);
        return null;
    }

    /** Whether {@code player} is where a village is being taken. */
    public static boolean around(ServerPlayer player) {
        return !ACTIVE.isEmpty() && ACTIVE.values().stream().anyMatch(siege -> siege.near(player));
    }

    private boolean near(ServerPlayer player) {
        return player.level().dimension() == Level.OVERWORLD && Math.hypot(player.getX() - village.center.getX(), player.getZ() - village.center.getZ()) <= village.radius() + 24;
    }

    private List<ServerPlayer> attackers(ServerLevel level) {
        return level.players().stream().filter(player -> player.isAlive() && !player.isSpectator() && attacker(player) && near(player)).toList();
    }

    private void tell(ServerLevel level, String key, ChatFormatting colour) {
        for (var player : level.players()) {
            if (near(player)) player.displayClientMessage(Component.translatable("siege.medievalrpg." + key, name(level, village)).withStyle(colour), false);
        }
    }

    // ---- the fight

    /** One turn of the siege; true when it is over. */
    private boolean turn(ServerLevel level) {
        long now = level.getGameTime();
        var attackers = attackers(level);
        for (var player : List.copyOf(bar.getPlayers())) if (!level.players().contains(player) || !near(player)) bar.removePlayer(player);
        for (var player : level.players()) if (near(player)) bar.addPlayer(player);
        if (!attackers.isEmpty()) alone = now;
        else if (now - alone > ABANDONED) {
            tell(level, "held", ChatFormatting.GOLD);
            Conquest.held(level, village.center);
            return true;
        } else return false;
        defenders.removeIf(one -> !one.isAlive() || one.isRemoved());
        if (defenders.isEmpty()) {
            if (wave >= 0 && since > 0) {
                // The last of this wave has fallen.
                since = 0;
                next = now + BREATH;
                if (wave == WAVES - 1) {
                    win(level, attackers);
                    return true;
                }
            }
            if (now >= next) muster(level, attackers.size());
        } else {
            for (var one : defenders) fight(level, one, attackers, now);
        }
        double strength = defenders.stream().mapToDouble(one -> one.getHealth() / one.getMaxHealth()).sum() / size;
        bar.setProgress((float) Math.clamp((WAVES - 1 - Math.max(0, wave) + (wave < 0 ? 1 : strength)) / WAVES, 0, 1));
        return false;
    }

    private void fight(ServerLevel level, Villager one, List<ServerPlayer> attackers, long now) {
        // Nobody has to look for the last one all over the village.
        if (now - since > HIDDEN) one.addEffect(new MobEffectInstance(MobEffects.GLOWING, 60, 0, false, false));
        LivingEntity target = attackers.stream().filter(player -> !player.isCreative()).min(Comparator.comparingDouble(one::distanceToSqr)).orElse(null);
        if (target == null) return;
        // The guards of the village hear it wherever they are.
        NpcGuards.alert(level, village.center, target);
        NpcGuards.defend(level, one, GuardKit.of(one), target);
        GuardMarch.of(one).settle(level, one);
    }

    private void muster(ServerLevel level, int attackers) {
        boolean last = wave + 1 == WAVES - 1;
        int count = GuardKit.of(village.race).garrison + wave + 2 + 2 * (attackers - 1);
        for (int k = 0; k < count; k++) call(level, false);
        if (last) call(level, true);
        // A wave of nobody is not a wave: it is called again.
        if (defenders.isEmpty()) {
            next = level.getGameTime() + BREATH;
            return;
        }
        wave++;
        since = level.getGameTime();
        size = defenders.size();
        tell(level, last ? "champion" : "wave", ChatFormatting.RED);
        level.playSound(null, village.center, SoundEvents.BELL_BLOCK, SoundSource.NEUTRAL, 4, 0.8F);
    }

    private void call(ServerLevel level, boolean champion) {
        var random = level.getRandom();
        for (int tries = 0; tries < 40; tries++) {
            double angle = random.nextDouble() * Math.PI * 2, reach = Math.min(1, village.radius() / 24.0),
                    far = (10 + random.nextDouble() * 12 - tries * 0.2) * reach;
            var at = foothold(level, village, banner.offset((int) (Math.cos(angle) * far), 0, (int) (Math.sin(angle) * far)));
            if (at == null) continue;
            var one = Medievalrpg.villagers().createDefender(level, village.race);
            if (one == null) return;
            one.moveTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, random.nextFloat() * 360, 0);
            if (!level.noCollision(one)) continue;
            enlist(one, village.center, champion);
            if (level.addFreshEntity(one)) defenders.add(one);
            return;
        }
    }

    /** Where a defender may stand in the column of {@code pos}: at its height, at that of the square, or on the land, wherever the banner is. */
    static BlockPos foothold(ServerLevel level, Settlement village, BlockPos pos) {
        var at = Conquest.ground(level, pos, 7);
        if (at == null) at = Conquest.ground(level, pos.atY(village.center.getY()), 7);
        if (at != null) return at;
        var top = Conquest.top(level, pos.atY(village.center.getY()));
        return top == null ? null : Conquest.ground(level, top.above(), 1);
    }

    /** Makes {@code one} a defender of {@code village}, or its champion: four times as hard to kill and half as strong again. */
    static void enlist(Villager one, BlockPos village, boolean champion) {
        var tag = one.getPersistentData();
        tag.putBoolean(DEFENDER, true);
        tag.putLong(NpcLife.VILLAGE, village.asLong());
        tag.putString(NpcLife.ROLE, "barracks");
        one.setVillagerData(one.getVillagerData().setProfession(NpcRoles.profession("barracks")));
        GuardKit.of(one).issue(one);
        if (!champion) return;
        tag.putBoolean(Foes.CHAMPION_TAG, true);
        one.getAttribute(Attributes.MAX_HEALTH).addOrReplacePermanentModifier(new AttributeModifier(CHAMPION, 3, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        one.getAttribute(Attributes.SCALE).addOrReplacePermanentModifier(new AttributeModifier(CHAMPION, 0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
        one.getAttribute(Attributes.KNOCKBACK_RESISTANCE).addOrReplacePermanentModifier(new AttributeModifier(CHAMPION, 0.6, AttributeModifier.Operation.ADD_VALUE));
        one.setHealth(one.getMaxHealth());
        one.setCustomName(Component.translatable("siege.medievalrpg.champion_name", one.getCustomName()));
        one.setCustomNameVisible(true);
    }

    private void win(ServerLevel level, List<ServerPlayer> attackers) {
        tell(level, "falls", ChatFormatting.DARK_RED);
        level.playSound(null, village.center, rpg.medievalrpg.sound.ModSounds.VICTORY.get(), SoundSource.HOSTILE, 4, 0.9F);
        Conquest.fall(level, village);
        for (var player : attackers) {
            reward(level, player, "conquest");
            if (Betrayal.sworn(player) == Side.EVIL) Betrayal.fulfil(player);
        }
    }

    /** What taking a village for one's side, setting it free or keeping it, is worth: experience, spoils and the trust of the king. */
    static void reward(ServerLevel level, ServerPlayer player, String how) {
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, player.position()).withParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.GIFT);
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "siege/" + how)));
        for (var stack : table.getRandomItems(params)) ItemHandlerHelper.giveItemToPlayer(player, stack);
        Medievalrpg.progression().awardXp(player, XP);
        var royal = RoyalQuests.state(player);
        if (royal.approved()) RoyalQuests.change(player, royal.withTrust(royal.trust() + TRUST));
        Milestones.grant(player, switch (how) {
            case "free" -> "free_village";
            case "defend" -> "defend_village";
            default -> "conquer_village";
        });
    }

    private void end() {
        bar.removeAllPlayers();
        for (var one : defenders) if (one.isAlive()) one.discard();
    }

    // ---- events

    public static void onTick(LevelTickEvent.Post event) {
        if (ACTIVE.isEmpty() || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % TURN != 0) return;
        for (var entry : List.copyOf(ACTIVE.entrySet())) {
            if (!entry.getValue().turn(level)) continue;
            ACTIVE.remove(entry.getKey());
            entry.getValue().end();
        }
    }

    /** The champion leaves what it carried to who beat it. */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager one) || !(one.level() instanceof ServerLevel level) || !one.getPersistentData().getBoolean(Foes.CHAMPION_TAG)
                || !(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        var params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, one.position()).withParameter(LootContextParams.THIS_ENTITY, player).create(LootContextParamSets.GIFT);
        var table = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "siege/champion")));
        for (var stack : table.getRandomItems(params)) one.spawnAtLocation(stack);
    }

    /** One saved with the world has nothing left to defend. */
    public static void onJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && event.loadedFromDisk() && event.getEntity() instanceof Villager villager && defender(villager)) event.setCanceled(true);
    }

    public static void onStopped(ServerStoppedEvent event) {
        ACTIVE.clear();
    }
}
