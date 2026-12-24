package rpg.medievalrpg.special;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Vector3f;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** A rune, a totem, a trap or a cloud set by a player: it works by itself for a while, and only while they are in the same world. */
public final class Fixture extends Entity {
    private static final EntityDataAccessor<Integer> KIND = SynchedEntityData.defineId(Fixture.class, EntityDataSerializers.INT);
    private static final EntityDataAccessor<Float> RADIUS = SynchedEntityData.defineId(Fixture.class, EntityDataSerializers.FLOAT);
    /** Height above and below it that still counts as its circle. */
    private static final double HEIGHT = 2.5;
    /** Ticks before a trap is ready: whoever sets it must not be under it. */
    private static final int ARMING = 15;
    private static final double STEP = 0.9;
    private static final Map<ServerPlayer, List<Fixture>> STANDING = new WeakHashMap<>();
    @Nullable
    private ServerPlayer owner;
    private SkillCatalog.Effect effect;
    private double power;
    private int life, lasts, interval;
    /** One that comes with an ultimate skill and does not count among those that may stand at once. */
    private boolean free;

    public Fixture(EntityType<? extends Fixture> type, Level level) {
        super(type, level);
        noPhysics = true;
    }

    /** {@code power} is the damage or healing of each time it acts. */
    static Fixture set(ServerPlayer owner, FixtureKind kind, SkillCatalog.Effect effect, double power, Vec3 at) {
        var level = owner.serverLevel();
        var fixture = new Fixture(Specials.FIXTURE.get(), level);
        fixture.owner = owner;
        fixture.effect = effect;
        fixture.power = power * (kind.kind ? 1 : 1 + SkillService.bonus(owner, "fixture_damage"));
        fixture.free = effect.value("free") > 0;
        fixture.lasts = fixture.life = (int) Math.round(effect.value("seconds") * 20 * (1 + SkillService.bonus(owner, "fixture_time")));
        fixture.interval = Math.max(1, (int) Math.round(20 * (effect.value("interval") > 0 ? effect.value("interval") : kind.interval)));
        fixture.entityData.set(KIND, kind.ordinal());
        fixture.entityData.set(RADIUS, (float) (effect.value("radius") * (1 + SkillService.bonus(owner, "fixture_radius"))));
        fixture.moveTo(at.x, at.y, at.z, owner.getYRot(), 0);
        level.addFreshEntity(fixture);
        STANDING.computeIfAbsent(owner, any -> new ArrayList<>()).add(fixture);
        fixture.playSound(kind.family == FixtureKind.Family.TOTEM ? SoundEvents.WOOD_PLACE : kind.family == FixtureKind.Family.RUNE ? SoundEvents.ENCHANTMENT_TABLE_USE
                : kind.family == FixtureKind.Family.TRAP ? SoundEvents.CHAIN_PLACE : SoundEvents.FIRE_EXTINGUISH, 1, 0.8F);
        if (!fixture.free) {
            var standing = of(owner, kind.family).stream().filter(other -> !other.free).sorted(Comparator.comparingInt(other -> -other.tickCount)).toList();
            for (int i = 0; i < standing.size() - limit(owner, kind.family); i++) standing.get(i).fade();
        }
        return fixture;
    }

    static int limit(ServerPlayer owner, FixtureKind.Family family) {
        return family.limit + (family.extra == null ? 0 : SkillService.extra(owner, family.extra));
    }

    /** Those {@code owner} has in the ground of their world. */
    static List<Fixture> of(ServerPlayer owner, FixtureKind.Family family) {
        var all = STANDING.get(owner);
        if (all == null) return List.of();
        all.removeIf(fixture -> fixture.isRemoved() || fixture.level() != owner.level());
        return all.stream().filter(fixture -> fixture.kind().family == family).toList();
    }

    /** How many of them count among those that may stand at once. */
    static int count(ServerPlayer owner, FixtureKind.Family family) {
        return (int) of(owner, family).stream().filter(fixture -> !fixture.free).count();
    }

    /** Takes away all that {@code owner} set. Each one holds its owner, so the map alone would never let go of them. */
    static void forget(ServerPlayer owner) {
        var all = STANDING.remove(owner);
        if (all != null) all.forEach(Fixture::fade);
    }

    static void clear() {
        STANDING.clear();
    }

    public FixtureKind kind() {
        return FixtureKind.values()[Mth.clamp(entityData.get(KIND), 0, FixtureKind.values().length - 1)];
    }

    public float radius() {
        return entityData.get(RADIUS);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(KIND, 0);
        builder.define(RADIUS, 1F);
    }

    // It is never saved: who set it may not come back.
    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public void tick() {
        super.tick();
        if (!(level() instanceof ServerLevel level)) {
            shimmer();
            return;
        }
        if (owner == null || owner.isRemoved() || owner.level() != level || --life <= 0) {
            fade();
            return;
        }
        if (kind().family == FixtureKind.Family.TRAP) {
            if (tickCount > ARMING && enemies(level, Math.min(STEP, radius())).stream().findAny().isPresent()) spring(level);
        } else if (tickCount % interval == 0) {
            act(level);
        }
    }

    private boolean inside(LivingEntity target, double radius) {
        double reach = radius + target.getBbWidth() / 2;
        double x = target.getX() - getX(), z = target.getZ() - getZ();
        // Lightning looks for its victims at any height it reaches.
        double height = kind() == FixtureKind.TOTEM_STORM ? radius : HEIGHT;
        return x * x + z * z <= reach * reach && target.getY() - getY() < height && getY() - target.getY(1) < height;
    }

    private List<LivingEntity> enemies(ServerLevel level, double radius) {
        return level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius + 1), target -> inside(target, radius) && Blows.threatens(owner, target));
    }

    /** The owner, the players on their side and the creatures that fight for them. */
    private List<LivingEntity> friends(ServerLevel level) {
        return level.getEntitiesOfClass(LivingEntity.class, getBoundingBox().inflate(radius() + 1), target -> inside(target, radius()) && SpecialSkills.friend(owner, target));
    }

    /** What it does each time. */
    void act(ServerLevel level) {
        switch (kind()) {
            case RUNE_WARD, TOTEM_WAR, TOTEM_WIND -> friends(level).forEach(friend -> Blows.affect(effect, friend));
            case RUNE_MEND, TOTEM_HEAL -> {
                for (var friend : friends(level)) {
                    if (friend.getHealth() >= friend.getMaxHealth()) continue;
                    friend.heal((float) (power * (1 + SkillService.bonus(owner, "healing"))));
                    level.sendParticles(ParticleTypes.HEART, friend.getX(), friend.getY(1), friend.getZ(), 1, 0.3, 0.1, 0.3, 0);
                }
            }
            case RUNE_THUNDER, TOTEM_STORM -> {
                var from = position().add(0, kind() == FixtureKind.TOTEM_STORM ? 2.1 : 7, 0);
                enemies(level, radius()).stream().filter(target -> kind() != FixtureKind.TOTEM_STORM || SpecialSkills.clear(level, from, target))
                        .min(Comparator.comparingDouble(this::distanceToSqr)).ifPresent(target -> {
                            SpecialSkills.spark(level, from, target.getBoundingBox().getCenter());
                            Blows.strike(owner, this, target, effect, power, position());
                            playSound(SoundEvents.LIGHTNING_BOLT_IMPACT, 0.5F, 1.6F);
                        });
            }
            case RUNE_ANCHOR -> {
                for (var target : enemies(level, radius())) {
                    var way = position().subtract(target.position()).multiply(1, 0, 1);
                    if (way.lengthSqr() > 0.6) target.setDeltaMovement(target.getDeltaMovement().add(way.normalize().scale(0.32 * (1 - target.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE)))));
                    target.hurtMarked = true;
                    Blows.strike(owner, this, target, effect, power, position());
                }
            }
            default -> enemies(level, radius()).forEach(target -> Blows.strike(owner, this, target, effect, power, position()));
        }
    }

    /** A trap goes off under whoever stepped on it. */
    private void spring(ServerLevel level) {
        enemies(level, radius()).forEach(target -> Blows.strike(owner, this, target, effect, power, position()));
        ParticleOptions what = kind() == FixtureKind.TRAP_FIRE ? ParticleTypes.FLAME : ParticleTypes.CRIT;
        level.sendParticles(what, getX(), getY() + 0.4, getZ(), 50, radius() / 2, 0.4, radius() / 2, 0.15);
        SoundEvent sound = switch (kind()) {
            case TRAP_FIRE -> SoundEvents.GENERIC_EXPLODE.value();
            case TRAP_SPIKES -> SoundEvents.PLAYER_ATTACK_CRIT;
            default -> SoundEvents.CHAIN_BREAK;
        };
        playSound(sound, 1, kind() == FixtureKind.TRAP_FIRE ? 1.4F : 0.8F);
        discard();
    }

    /** Acts {@code times} times at once and starts its time again. */
    void pulse(int times) {
        for (int i = 0; i < times; i++) act((ServerLevel) level());
        life = lasts;
        ring((ServerLevel) level(), radius());
        playSound(SoundEvents.BELL_BLOCK, 1, 0.7F);
    }

    /** A rune breaks and hurts whoever is near. */
    void shatter(SkillCatalog.Effect with, double damage) {
        var level = (ServerLevel) level();
        double radius = with.value("radius") * (1 + SkillService.bonus(owner, "fixture_radius"));
        for (var target : enemies(level, radius)) Blows.strike(owner, this, target, with, damage * (1 + SkillService.bonus(owner, "fixture_damage")), position());
        ring(level, radius);
        level.sendParticles(ParticleTypes.EXPLOSION, getX(), getY() + 0.5, getZ(), 2, 0.4, 0.2, 0.4, 0);
        playSound(SoundEvents.GLASS_BREAK, 1, 0.6F);
        discard();
    }

    private void ring(ServerLevel level, double radius) {
        int points = (int) Math.min(60, 10 + radius * 6);
        for (int i = 0; i < points; i++) {
            double angle = Math.PI * 2 * i / points;
            level.sendParticles(dust(1.3F), getX() + Math.cos(angle) * radius, getY() + 0.2, getZ() + Math.sin(angle) * radius, 1, 0, 0.1, 0, 0);
        }
    }

    private DustParticleOptions dust(float size) {
        int colour = kind().colour;
        return new DustParticleOptions(new Vector3f((colour >> 16 & 255) / 255F, (colour >> 8 & 255) / 255F, (colour & 255) / 255F), size);
    }

    void fade() {
        if (level() instanceof ServerLevel level && kind().family != FixtureKind.Family.CLOUD) {
            level.sendParticles(ParticleTypes.POOF, getX(), getY() + 0.3, getZ(), 6, 0.3, 0.2, 0.3, 0.01);
        }
        discard();
    }

    /** What its owner and the others see of its reach. */
    private void shimmer() {
        var kind = kind();
        float radius = radius();
        if (kind.family == FixtureKind.Family.TRAP) return;
        int count = kind.family == FixtureKind.Family.CLOUD ? Math.max(2, (int) (radius * radius / 3)) : 1 + (int) (radius / 4);
        for (int i = 0; i < count; i++) {
            double angle = random.nextDouble() * Math.PI * 2;
            // Clouds fill their circle; the others draw its edge.
            double away = kind.family == FixtureKind.Family.CLOUD ? Math.sqrt(random.nextDouble()) * radius : radius;
            double x = getX() + Math.cos(angle) * away, z = getZ() + Math.sin(angle) * away;
            level().addParticle(dust(kind.family == FixtureKind.Family.CLOUD ? 2.6F : 0.9F), x, getY() + 0.15 + (kind.family == FixtureKind.Family.CLOUD ? random.nextDouble() * 1.4 : 0), z, 0, 0.02, 0);
        }
    }

    @Override
    public boolean isPickable() {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    /** The floor a fixture can stand on near {@code at}, or null. */
    @Nullable
    public static Vec3 floor(ServerLevel level, Vec3 at) {
        var pos = BlockPos.containing(at.x, at.y + 0.6, at.z);
        for (int i = 0; i < 6; i++, pos = pos.below()) {
            var under = pos.below();
            var shape = level.getBlockState(under).getCollisionShape(level, under);
            if (!shape.isEmpty() && level.getBlockState(pos).getCollisionShape(level, pos).isEmpty()) {
                return new Vec3(at.x, under.getY() + shape.max(net.minecraft.core.Direction.Axis.Y), at.z);
            }
        }
        return null;
    }
}
