package rpg.medievalrpg.special;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.FlyingMob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.stronghold.Lord;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** Those who fell near a necromancer, and those already raised. */
final class Graves {
    /** What stays of someone that fell. */
    private record Corpse(CompoundTag form, double health, double damage, ResourceKey<Level> world, Vec3 at, long until) {}

    private static final double REACH = 24;
    private static final int FRESH = 60 * 20, MOST = 8, THRALLS = 2;
    /** The only things of the dead that show in how they look. */
    private static final String[] LOOKS = {"HandItems", "ArmorItems", "Role", "Size", "Variant", "variant", "Type", "VillagerData", "IsBaby", "Color", "type"};
    private static final Map<ServerPlayer, ArrayDeque<Corpse>> FALLEN = new WeakHashMap<>();
    private static final Map<ServerPlayer, List<Minion>> RISEN = new WeakHashMap<>();

    private Graves() {}

    static boolean near(ServerPlayer player, LivingEntity victim) {
        return player.distanceToSqr(victim) <= REACH * REACH;
    }

    /** Remembers {@code victim} for a while. What cannot walk, and the great ones, leave only bones. */
    static void bury(ServerPlayer player, LivingEntity victim) {
        if (victim instanceof Minion || !(victim instanceof Mob mob)) return;
        CompoundTag form;
        boolean whole = victim instanceof Enemy && !(victim instanceof Lord) && !(victim instanceof FlyingMob) && !victim.isNoGravity() && victim.getMaxHealth() <= 120 && victim.getBbWidth() < 2.2;
        if (whole) {
            var all = mob.saveWithoutId(new CompoundTag());
            form = new CompoundTag();
            for (var key : LOOKS) if (all.contains(key)) form.put(key, all.get(key));
            form.putString("id", BuiltInRegistries.ENTITY_TYPE.getKey(mob.getType()).toString());
            // The people of the strongholds look like themselves because of it.
            form.putUUID("Was", mob.getUUID());
        } else {
            form = bones();
        }
        var damage = victim.getAttribute(Attributes.ATTACK_DAMAGE) == null ? 3 : victim.getAttributeValue(Attributes.ATTACK_DAMAGE);
        var fallen = FALLEN.computeIfAbsent(player, any -> new ArrayDeque<>());
        fallen.addFirst(new Corpse(form, victim.getMaxHealth(), damage, victim.level().dimension(), victim.position(), victim.level().getGameTime() + FRESH));
        while (fallen.size() > MOST) fallen.removeLast();
    }

    private static CompoundTag bones() {
        var form = new CompoundTag();
        form.putString("id", "minecraft:skeleton");
        return form;
    }

    static List<Minion> risen(ServerPlayer player) {
        var risen = RISEN.computeIfAbsent(player, any -> new ArrayList<>());
        risen.removeIf(minion -> !minion.isAlive() || minion.isRemoved() || minion.level() != player.level());
        return risen;
    }

    static int limit(ServerPlayer player) {
        return THRALLS + SkillService.extra(player, "thralls");
    }

    /** How many of those fallen near can still be raised. */
    static int fallen(ServerPlayer player) {
        var fallen = FALLEN.get(player);
        if (fallen == null) return 0;
        long now = player.level().getGameTime();
        fallen.removeIf(corpse -> corpse.until() < now || corpse.world() != player.level().dimension());
        return (int) fallen.stream().filter(corpse -> corpse.at().distanceToSqr(player.position()) <= REACH * REACH).count();
    }

    /** Raises up to as many as {@code effect} says; false if nobody has fallen near and it needs them. */
    static boolean raise(ServerPlayer player, SkillCatalog.Effect effect, double power) {
        boolean always = effect.value("always") > 0;
        if (fallen(player) == 0 && !always) return false;
        var fallen = FALLEN.computeIfAbsent(player, any -> new ArrayDeque<>());
        var risen = risen(player);
        int count = (int) Math.max(1, effect.value("count"));
        // An ultimate brings its own, over those that may be kept.
        int room = always ? limit(player) + count : limit(player);
        for (int i = 0; i < count; i++) {
            var corpse = fallen.stream().filter(each -> each.at().distanceToSqr(player.position()) <= REACH * REACH).findFirst().orElse(null);
            if (corpse == null && !always) break;
            if (corpse != null) fallen.remove(corpse);
            else corpse = new Corpse(bones(), 24, 4, player.level().dimension(), around(player, i, count), 0);
            while (risen.size() >= room) {
                var oldest = risen.stream().max(Comparator.comparingInt(minion -> minion.tickCount)).orElseThrow();
                oldest.crumble();
                risen.remove(oldest);
            }
            var minion = new Minion(Specials.MINION.get(), player.level());
            minion.moveTo(corpse.at().x, corpse.at().y, corpse.at().z, player.getYRot(), 0);
            minion.become(player, Minion.Kind.RISEN, corpse.form(), Math.clamp(corpse.health() * effect.value("share") + power, 6, 90), Math.clamp(corpse.damage() * 0.5, 1, 8) + power, 0.31, 1,
                    (int) (effect.value("seconds") * 20 * (1 + SkillService.bonus(player, "minion_time"))));
            if (!player.level().noCollision(minion)) minion.come(player);
            player.level().addFreshEntity(minion);
            risen.add(minion);
            player.serverLevel().sendParticles(ParticleTypes.SOUL, minion.getX(), minion.getY() + 0.3, minion.getZ(), 24, 0.4, 0.6, 0.4, 0.04);
            player.serverLevel().sendParticles(ParticleTypes.SCULK_SOUL, minion.getX(), minion.getY() + 0.3, minion.getZ(), 6, 0.3, 0.3, 0.3, 0.02);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.WITHER_SKELETON_AMBIENT, player.getSoundSource(), 1, 0.6F);
        return true;
    }

    private static Vec3 around(ServerPlayer player, int i, int count) {
        double angle = Math.PI * 2 * i / count;
        var at = Fixture.floor(player.serverLevel(), player.position().add(Math.cos(angle) * 2.5, 0.5, Math.sin(angle) * 2.5));
        return at == null ? player.position() : at;
    }

    static void forget(ServerPlayer player) {
        risen(player).forEach(Minion::crumble);
        RISEN.remove(player);
        FALLEN.remove(player);
    }
}
