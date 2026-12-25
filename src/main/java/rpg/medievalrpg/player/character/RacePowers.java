package rpg.medievalrpg.player.character;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Display;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.CommonHooks;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.special.Fixture;
import rpg.medievalrpg.special.Later;
import rpg.medievalrpg.special.Rats;
import rpg.medievalrpg.village.Settlements;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import static rpg.medievalrpg.player.character.BreedPowers.aimed;
import static rpg.medievalrpg.player.character.BreedPowers.allies;
import static rpg.medievalrpg.player.character.BreedPowers.calm;
import static rpg.medievalrpg.player.character.BreedPowers.enemies;
import static rpg.medievalrpg.player.character.BreedPowers.firm;
import static rpg.medievalrpg.player.character.BreedPowers.push;
import static rpg.medievalrpg.player.character.BreedPowers.strike;

/** What each race does with its key: see {@link RacePower}. Some are used again while they last, to end them when wanted. */
public final class RacePowers {
    static final int BANNER_LASTS = 240, SHADOW_LASTS = 120, FUSE = 30, HOLD = 100, SMALL_LASTS = 200, GRAVE_LASTS = 80, STONE_LASTS = 80;
    private static final double BANNER_RADIUS = 8, ARROW_REACH = 24, SHADOW_REACH = 20, SHADOW_BACK = 48, ROCK_REACH = 5, AXE_REACH = 14, BLAST = 4.5, GRAB_REACH = 7, RAY_REACH = 18,
            GRAVE_RADIUS = 7, WAVE_REACH = 16, METEOR = 5, SHARDS = 6;
    private static final int ARROWS = 7, RATS = 8, DEPTH = 4;
    private static final ResourceLocation SMALL = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "shrunk");
    private static final ParticleOptions WATER = new DustParticleOptions(new Vector3f(0.16F, 0.45F, 0.95F), 3.2F), FOAM = new DustParticleOptions(new Vector3f(0.75F, 0.92F, 1), 2.2F);

    /** What a player has going on and pressing the key again does something to; nothing of it outlives the world. */
    private static final Map<UUID, Runnable> AGAIN = new HashMap<>();
    /** Those whose next fall does not hurt, and until when. */
    private static final Map<UUID, Long> SOFT = new HashMap<>();
    /** The trolls that are a rock now. */
    private static final Set<UUID> STONE = new HashSet<>();
    /** Those a giant has in the hand. */
    private static final Set<UUID> HELD = new HashSet<>();
    /** Those who are small, each with the ray that did it last: only that one ends it. */
    private static final Map<UUID, Object> SHRUNK = new HashMap<>();

    private RacePowers() {}

    /** Whether there was something going on to use the key on. */
    static boolean again(ServerPlayer player) {
        var next = AGAIN.remove(player.getUUID());
        if (next == null) return false;
        next.run();
        return true;
    }

    static boolean use(ServerPlayer player, RacePower power) {
        return switch (power) {
            case HUMAN -> banner(player);
            case ELF -> arrows(player);
            case DARK_ELF -> shadow(player);
            case DWARF -> mountain(player);
            case ORC -> axe(player);
            case GOBLIN -> keg(player);
            case GIANT -> grab(player);
            case GNOME -> shrink(player);
            case UNDEAD -> graves(player);
            case RATMAN -> Rats.swarm(player, RATS, BreedPowers.strength(player));
            case LIZARDMAN -> wave(player);
            case DEMON -> meteor(player);
            case TROLL -> stone(player);
        };
    }

    // ---- humans: a standard those of their side rally to

    private static boolean banner(ServerPlayer human) {
        var level = human.serverLevel();
        var at = Fixture.floor(level, human.position().add(Vec3.directionFromRotation(0, human.getYRot()).scale(1.6)).add(0, 0.5, 0));
        if (at == null || Math.abs(at.y - human.getY()) > 2) at = human.position();
        var foot = at;
        var body = Props.item(level, standard(human), foot.add(0, 0.75, 0), 1.5F, new Quaternionf());
        body.setYRot(human.getYRot());
        for (var enemy : enemies(human, 5)) {
            strike(human, enemy, 3);
            enemy.knockback(1.2, human.getX() - enemy.getX(), human.getZ() - enemy.getZ());
        }
        ring(level, ParticleTypes.CLOUD, foot, 1, 24);
        show(human, ParticleTypes.TOTEM_OF_UNDYING, foot.add(0, 1.5, 0), 40, 0.6, SoundEvents.RAID_HORN.value(), 1.1F);
        int[] age = {0};
        Later.add(() -> {
            if (++age[0] > BANNER_LASTS || human.isRemoved() || human.level() != level) {
                level.sendParticles(ParticleTypes.POOF, foot.x, foot.y + 1, foot.z, 16, 0.3, 0.7, 0.3, 0.03);
                body.discard();
                return false;
            }
            if (age[0] % 10 == 1) ring(level, Sides.evil(human) ? ParticleTypes.SOUL_FIRE_FLAME : ParticleTypes.WAX_ON, foot, BANNER_RADIUS, 48);
            if (age[0] % 20 != 1) return true;
            for (var ally : allies(human, BANNER_RADIUS * 2 + 8)) {
                if (ally.distanceToSqr(foot) > BANNER_RADIUS * BANNER_RADIUS) continue;
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 50, 0), human);
                ally.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 50, 0), human);
                ally.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 50, 0), human);
                ally.heal(1);
            }
            for (var enemy : around(human, foot, BANNER_RADIUS)) enemy.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 50, 0), human);
            return true;
        });
        return true;
    }

    private static ItemStack standard(ServerPlayer human) {
        boolean evil = Sides.evil(human);
        var stack = new ItemStack(evil ? Items.BLACK_BANNER : Items.BLUE_BANNER);
        var patterns = human.registryAccess().lookupOrThrow(Registries.BANNER_PATTERN);
        var layers = new BannerPatternLayers.Builder();
        for (var pattern : List.<net.minecraft.resources.ResourceKey<BannerPattern>>of(BannerPatterns.BORDER, BannerPatterns.STRAIGHT_CROSS, BannerPatterns.CIRCLE_MIDDLE)) {
            patterns.get(pattern).ifPresent(found -> layers.add(found, evil ? DyeColor.RED : pattern == BannerPatterns.CIRCLE_MIDDLE ? DyeColor.WHITE : DyeColor.YELLOW));
        }
        stack.set(net.minecraft.core.component.DataComponents.BANNER_PATTERNS, layers.build());
        return stack;
    }

    // ---- elves: arrows of light that look for their enemy

    private static final class Arrow {
        Vec3 at, way;
        LivingEntity prey;
    }

    private static boolean arrows(ServerPlayer elf) {
        var level = elf.serverLevel();
        var prey = new ArrayList<>(enemies(elf, ARROW_REACH).stream().filter(elf::hasLineOfSight).sorted(Comparator.comparingDouble(elf::distanceToSqr)).toList());
        var looked = aimed(elf, ARROW_REACH);
        if (looked != null && !calm(elf, looked)) {
            prey.remove(looked);
            prey.addFirst(looked);
        }
        if (prey.isEmpty()) return nobody(elf);
        var ahead = Vec3.directionFromRotation(0, elf.getYRot());
        var side = new Vec3(-ahead.z, 0, ahead.x);
        var arrows = new ArrayList<Arrow>();
        for (int i = 0; i < ARROWS; i++) {
            var arrow = new Arrow();
            double fan = (i - (ARROWS - 1) / 2.0) / ((ARROWS - 1) / 2.0);
            arrow.at = elf.getEyePosition().add(side.scale(fan * 0.9)).add(0, 0.3, 0);
            arrow.way = ahead.scale(0.25).add(side.scale(fan * 0.7)).add(0, 0.75 - Math.abs(fan) * 0.3, 0);
            arrow.prey = prey.get(i % prey.size());
            arrows.add(arrow);
        }
        elf.swing(InteractionHand.MAIN_HAND, true);
        show(elf, ParticleTypes.GLOW, elf.getEyePosition(), 20, 0.6, SoundEvents.AMETHYST_BLOCK_CHIME, 1.4F);
        level.playSound(null, elf.blockPosition(), SoundEvents.ARROW_SHOOT, SoundSource.PLAYERS, 1, 1.5F);
        int[] age = {0};
        Later.add(() -> {
            age[0]++;
            if (elf.isRemoved() || elf.level() != level) return false;
            arrows.removeIf(arrow -> !fly(elf, level, arrow, age[0]));
            return !arrows.isEmpty() && age[0] < 70;
        });
        return true;
    }

    private static boolean fly(ServerPlayer elf, ServerLevel level, Arrow arrow, int age) {
        if (!arrow.prey.isAlive() || arrow.prey.level() != level) {
            var next = around(elf, arrow.at, 12);
            if (next.isEmpty()) {
                level.sendParticles(ParticleTypes.GLOW, arrow.at.x, arrow.at.y, arrow.at.z, 6, 0.2, 0.2, 0.2, 0);
                return false;
            }
            arrow.prey = next.getFirst();
        }
        var goal = arrow.prey.getBoundingBox().getCenter();
        double turn = Math.min(0.75, age * 0.05);
        arrow.way = arrow.way.scale(1 - turn).add(goal.subtract(arrow.at).normalize().scale(1.25 * turn));
        var from = arrow.at;
        // Never past its prey.
        double left = goal.distanceTo(from), step = arrow.way.length();
        arrow.at = step >= left && turn > 0.4 ? goal : from.add(arrow.way);
        for (int i = 1; i <= 3; i++) {
            var dot = from.lerp(arrow.at, i / 3.0);
            level.sendParticles(i == 3 ? ParticleTypes.END_ROD : ParticleTypes.GLOW, dot.x, dot.y, dot.z, 1, 0, 0, 0, 0);
        }
        if (!arrow.prey.getBoundingBox().inflate(0.4).contains(arrow.at)) return true;
        strike(elf, arrow.prey, 4);
        level.sendParticles(ParticleTypes.FIREWORK, arrow.at.x, arrow.at.y, arrow.at.z, 8, 0.1, 0.1, 0.1, 0.12);
        level.playSound(null, BlockPos.containing(arrow.at), SoundEvents.AMETHYST_BLOCK_HIT, SoundSource.PLAYERS, 1, 1.6F);
        return false;
    }

    // ---- dark elves: from shadow to shadow, and back

    private static boolean shadow(ServerPlayer elf) {
        if (elf.isPassenger()) return false;
        var level = elf.serverLevel();
        var from = elf.position();
        var enemy = aimed(elf, SHADOW_REACH);
        var to = enemy == null ? null : beside(elf, enemy);
        if (to == null) to = landing(elf, SHADOW_REACH);
        if (to == null || to.distanceTo(from) < 3) {
            tell(elf, "no_room");
            return false;
        }
        // Whoever was after them goes for the shadow they left.
        var fooled = level.getEntitiesOfClass(Mob.class, elf.getBoundingBox().inflate(24), mob -> mob.getTarget() == elf && !firm(mob));
        step(elf, to);
        int[] age = {0};
        Later.add(() -> {
            boolean back = AGAIN.get(elf.getUUID()) instanceof Back mine && mine.from == from;
            if (++age[0] > SHADOW_LASTS || !back || elf.isRemoved() || !elf.isAlive() || elf.level() != level) {
                if (back) AGAIN.remove(elf.getUUID());
                level.sendParticles(ParticleTypes.POOF, from.x, from.y + 0.9, from.z, 10, 0.2, 0.5, 0.2, 0.02);
                return false;
            }
            if (age[0] % 2 == 0) {
                level.sendParticles(ParticleTypes.SQUID_INK, from.x, from.y + 0.8, from.z, 5, 0.13, 0.4, 0.13, 0);
                level.sendParticles(ParticleTypes.WITCH, from.x, from.y + 1, from.z, 1, 0.3, 0.6, 0.3, 0);
            }
            if (age[0] > 70) return true;
            for (var mob : fooled) {
                if (!mob.isAlive() || mob.getLastHurtByMob() == elf && mob.tickCount - mob.getLastHurtByMobTimestamp() < age[0]) continue;
                mob.setTarget(null);
                mob.getLookControl().setLookAt(from.x, from.y + 1, from.z);
                if (age[0] % 5 == 1) mob.getNavigation().moveTo(from.x, from.y, from.z, 1.1);
            }
            return true;
        });
        AGAIN.put(elf.getUUID(), new Back(elf, from));
        return true;
    }

    /** Back to the shadow that was left. */
    private record Back(ServerPlayer elf, Vec3 from) implements Runnable {
        @Override
        public void run() {
            if (elf.isPassenger() || elf.position().distanceTo(from) > SHADOW_BACK || !elf.level().noCollision(elf, elf.getBoundingBox().move(from.subtract(elf.position())))) tell(elf, "no_room");
            else step(elf, from);
        }
    }

    private static void step(ServerPlayer elf, Vec3 to) {
        var from = elf.position();
        show(elf, ParticleTypes.LARGE_SMOKE, from.add(0, 0.9, 0), 24, 0.4, SoundEvents.ENDERMAN_TELEPORT, 0.6F);
        for (double at = 0; at <= 1; at += 0.05) show(elf, ParticleTypes.WITCH, from.lerp(to, at).add(0, 0.9, 0), 1, 0.05, null, 1);
        elf.teleportTo(elf.serverLevel(), to.x, to.y, to.z, elf.getYRot(), elf.getXRot());
        soften(elf, 60);
        show(elf, ParticleTypes.SQUID_INK, to.add(0, 0.9, 0), 24, 0.5, SoundEvents.PHANTOM_SWOOP, 0.8F);
        for (var enemy : enemies(elf, 3.5)) {
            strike(elf, enemy, 5);
            enemy.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60, 0), elf);
            enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 60, 2), elf);
            show(elf, ParticleTypes.SWEEP_ATTACK, enemy.getBoundingBox().getCenter(), 1, 0, null, 1);
        }
    }

    /** Behind {@code enemy}, or as near to its back as there is room; or null. */
    private static Vec3 beside(ServerPlayer player, LivingEntity enemy) {
        double away = enemy.getBbWidth() / 2 + player.getBbWidth() / 2 + 0.5;
        for (int turn : new int[]{180, 135, 225, 90, 270, 45, 315, 0}) {
            var there = Fixture.floor(player.serverLevel(), enemy.position().add(Vec3.directionFromRotation(0, enemy.getYRot() + turn).scale(away)).add(0, 0.5, 0));
            if (there != null && Math.abs(there.y - enemy.getY()) < 2 && free(player, there)) return there;
        }
        return null;
    }

    /** The farthest place where they look with ground just below and room for {@code player}; or null. */
    private static Vec3 landing(ServerPlayer player, double reach) {
        var eye = player.getEyePosition();
        var look = player.getLookAngle();
        var hit = player.level().clip(new ClipContext(eye, eye.add(look.scale(reach)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        double far = hit.getLocation().distanceTo(eye);
        for (double step = far; step > 1; step -= 0.25) {
            var there = eye.add(look.scale(step));
            // Feet where they look, then body there, so that both floors and ledges are reached.
            for (double below : new double[]{0, 0.5, 1, player.getEyeHeight()}) {
                var feet = there.subtract(0, Math.min(below, player.getEyeHeight()), 0);
                if (!free(player, feet)) continue;
                boolean ground = false;
                for (double down = 0; down < 4 && !ground; down += 0.25) {
                    ground = !free(player, feet.subtract(0, 0.25, 0));
                    if (!ground) feet = feet.subtract(0, 0.25, 0);
                }
                // Never over a precipice.
                if (ground) return feet;
                break;
            }
        }
        return null;
    }

    private static boolean free(ServerPlayer player, Vec3 feet) {
        return player.level().noCollision(player, player.getBoundingBox().move(feet.subtract(player.position())));
    }

    // ---- dwarves: a blow that opens the mountain

    private static boolean mountain(ServerPlayer dwarf) {
        var level = dwarf.serverLevel();
        var eye = dwarf.getEyePosition();
        var look = dwarf.getLookAngle();
        var hit = level.clip(new ClipContext(eye, eye.add(look.scale(ROCK_REACH)), ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, dwarf));
        var struck = enemies(dwarf, 6).stream().filter(enemy -> {
            var way = enemy.getBoundingBox().getCenter().subtract(eye);
            return way.length() < 2 || way.normalize().dot(look) > 0.5 && dwarf.hasLineOfSight(enemy);
        }).toList();
        boolean rock = hit.getType() == HitResult.Type.BLOCK && dwarf.mayBuild() && rock(level.getBlockState(hit.getBlockPos()));
        if (rock && Settlements.get(level).containing(hit.getBlockPos()).filter(village -> !village.owned()).isPresent() && level == level.getServer().overworld()) {
            rock = false;
            if (struck.isEmpty()) {
                tell(dwarf, "village_rock");
                return false;
            }
        }
        if (!rock && struck.isEmpty()) {
            tell(dwarf, "no_rock");
            return false;
        }
        for (var enemy : struck) {
            strike(dwarf, enemy, 7);
            enemy.knockback(0.9, -look.x, -look.z);
            enemy.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 50, 6), dwarf);
            show(dwarf, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), enemy.getBoundingBox().getCenter(), 30, 0.4, null, 1);
        }
        if (rock) dig(dwarf, level, hit);
        dwarf.swing(InteractionHand.MAIN_HAND, true);
        show(dwarf, ParticleTypes.EXPLOSION, eye.add(look.scale(2)), 2, 0.4, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.7F);
        level.playSound(null, dwarf.blockPosition(), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.7F, 0.6F);
        return true;
    }

    /** A tunnel three blocks wide and high from where the blow lands, with all that was in it. */
    private static void dig(ServerPlayer dwarf, ServerLevel level, BlockHitResult hit) {
        var in = hit.getDirection().getOpposite();
        var centre = hit.getBlockPos();
        // Along the floor they stand on, not under it.
        if (in.getAxis().isHorizontal()) centre = centre.atY(Math.clamp(centre.getY(), dwarf.getBlockY() + 1, dwarf.getBlockY() + 3));
        else soften(dwarf, 60);
        var across = in.getAxis() == Direction.Axis.X ? Direction.SOUTH : Direction.EAST;
        var other = in.getAxis().isHorizontal() ? Direction.UP : Direction.SOUTH;
        for (int deep = 0; deep < DEPTH; deep++) for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) {
            var pos = centre.relative(in, deep).relative(across, a).relative(other, b);
            var state = level.getBlockState(pos);
            if (!rock(state) || !level.mayInteract(dwarf, pos) || Settlements.get(level).containing(pos).filter(village -> !village.owned()).isPresent() && level == level.getServer().overworld()) continue;
            var tool = tool(dwarf, state);
            if (tool == null || CommonHooks.fireBlockBreak(level, dwarf.gameMode.getGameModeForPlayer(), dwarf, pos, state).isCanceled()) continue;
            level.setBlock(pos, state.getFluidState().createLegacyBlock(), Block.UPDATE_ALL);
            if (!dwarf.isCreative()) {
                Block.dropResources(state, level, pos, null, dwarf, tool);
                // As if each had been mined with it.
                if (tool == dwarf.getMainHandItem()) tool.hurtAndBreak(1, dwarf, EquipmentSlot.MAINHAND);
            }
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 6, 0.3, 0.3, 0.3, 0.05);
        }
    }

    /** What the mountain itself is made of: bricks, planks and whatever else has been worked are left alone. */
    private static boolean rock(BlockState state) {
        return state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(BlockTags.BASE_STONE_NETHER) || state.is(Tags.Blocks.ORES) || state.is(Blocks.CALCITE) || state.is(Blocks.DRIPSTONE_BLOCK);
    }

    /** What is in their hand if it is good for it, and if not a fist as hard as iron; null if neither is enough. */
    private static ItemStack tool(ServerPlayer dwarf, BlockState state) {
        if (dwarf.getMainHandItem().isCorrectToolForDrops(state)) return dwarf.getMainHandItem();
        var iron = new ItemStack(Items.IRON_PICKAXE);
        return !state.requiresCorrectToolForDrops() || iron.isCorrectToolForDrops(state) ? iron : null;
    }

    // ---- orcs: an axe that comes back

    private static boolean axe(ServerPlayer orc) {
        var level = orc.serverLevel();
        var way = orc.getLookAngle();
        // Its two faces look up and down as it whirls.
        var body = Props.item(level, new ItemStack(Items.IRON_AXE), orc.getEyePosition().add(way), 2.8F, new Quaternionf().rotateX((float) Math.PI / 2));
        orc.swing(InteractionHand.MAIN_HAND, true);
        show(orc, ParticleTypes.SWEEP_ATTACK, orc.getEyePosition().add(way), 1, 0, SoundEvents.TRIDENT_THROW.value(), 0.6F);
        var hit = new HashSet<Integer>();
        double[] gone = {0};
        int[] age = {0};
        boolean[] back = {false};
        Later.add(() -> {
            age[0]++;
            var mine = orc.position().add(0, orc.getBbHeight() * 0.6, 0);
            if (orc.isRemoved() || !orc.isAlive() || orc.level() != level || age[0] > 80 || back[0] && body.position().distanceTo(mine) < 1.6) {
                if (!orc.isRemoved()) level.playSound(null, orc.blockPosition(), SoundEvents.TRIDENT_RETURN, SoundSource.PLAYERS, 1, 0.7F);
                body.discard();
                return false;
            }
            var from = body.position();
            var step = back[0] ? mine.subtract(from).normalize().scale(1.3) : way.scale(1.1);
            if (!back[0]) {
                gone[0] += 1.1;
                boolean wall = level.clip(new ClipContext(from, from.add(step), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, orc)).getType() != HitResult.Type.MISS;
                if (wall || gone[0] >= AXE_REACH) {
                    back[0] = true;
                    hit.clear();
                    if (wall) level.playSound(null, BlockPos.containing(from), SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 0.4F, 1.4F);
                    return true;
                }
            }
            var to = from.add(step);
            body.setPos(to);
            body.setYRot(age[0] * 55F);
            if (age[0] % 3 == 0) level.playSound(null, BlockPos.containing(to), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 0.7F, 0.7F);
            level.sendParticles(ParticleTypes.CRIT, to.x, to.y, to.z, 3, 0.6, 0.05, 0.6, 0.02);
            for (var enemy : around(orc, to, 2)) {
                if (!hit.add(enemy.getId())) continue;
                strike(orc, enemy, back[0] ? 5 : 7);
                show(orc, ParticleTypes.SWEEP_ATTACK, enemy.getBoundingBox().getCenter(), 1, 0, SoundEvents.PLAYER_ATTACK_CRIT, 0.7F);
                if (back[0] && !firm(enemy)) {
                    var home = orc.position().subtract(enemy.position());
                    fling(enemy, home.multiply(1, 0, 1).scale(0.16), 0.3);
                }
            }
            return true;
        });
        return true;
    }

    // ---- goblins: a keg that bursts when they say

    private static boolean keg(ServerPlayer goblin) {
        var level = goblin.serverLevel();
        var body = Props.block(level, Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP), goblin.getEyePosition(), 0.6F, 0.7F);
        Vec3[] way = {goblin.getLookAngle().scale(0.85).add(0, 0.18, 0)};
        goblin.swing(InteractionHand.MAIN_HAND, true);
        show(goblin, ParticleTypes.SMOKE, goblin.getEyePosition(), 6, 0.1, SoundEvents.TNT_PRIMED, 1.4F);
        int[] age = {0};
        boolean[] now = {false};
        Runnable light = () -> now[0] = true;
        AGAIN.put(goblin.getUUID(), light);
        Later.add(() -> {
            if (goblin.isRemoved() || goblin.level() != level) {
                body.discard();
                AGAIN.remove(goblin.getUUID(), light);
                return false;
            }
            age[0]++;
            var at = body.position();
            if (now[0] || age[0] > FUSE || !around(goblin, at, 0.8).isEmpty()) {
                AGAIN.remove(goblin.getUUID(), light);
                body.discard();
                blast(goblin, level, at);
                return false;
            }
            var to = at.add(way[0]);
            var bump = level.clip(new ClipContext(at, to, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, goblin));
            if (bump.getType() != HitResult.Type.MISS) {
                var axis = bump.getDirection().getAxis();
                var normal = Vec3.atLowerCornerOf(bump.getDirection().getNormal());
                to = bump.getLocation().add(normal.scale(0.36));
                way[0] = new Vec3(way[0].x * (axis == Direction.Axis.X ? -0.45 : 0.7), way[0].y * (axis == Direction.Axis.Y ? -0.45 : 0.9), way[0].z * (axis == Direction.Axis.Z ? -0.45 : 0.7));
                if (way[0].length() > 0.15) level.playSound(null, BlockPos.containing(to), SoundEvents.WOOD_HIT, SoundSource.PLAYERS, 0.8F, 0.8F);
            }
            way[0] = way[0].add(0, -0.055, 0).scale(0.985);
            body.setPos(to);
            body.setYRot(age[0] * 22F);
            level.sendParticles(ParticleTypes.FLAME, to.x, to.y + 0.45, to.z, 2, 0.04, 0.04, 0.04, 0.01);
            level.sendParticles(ParticleTypes.SMOKE, to.x, to.y + 0.55, to.z, 2, 0.05, 0.1, 0.05, 0.01);
            return true;
        });
        return true;
    }

    /** It breaks no block. A goblin close to it flies, and lands on its feet. */
    private static void blast(ServerPlayer goblin, ServerLevel level, Vec3 at) {
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, at.x, at.y + 0.3, at.z, 1, 0, 0, 0, 0);
        level.sendParticles(ParticleTypes.FLAME, at.x, at.y + 0.3, at.z, 50, 0.8, 0.6, 0.8, 0.12);
        level.playSound(null, BlockPos.containing(at), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 2, 1.2F);
        for (var enemy : around(goblin, at, BLAST)) {
            double far = Math.sqrt(enemy.getBoundingBox().distanceToSqr(at)) / BLAST;
            strike(goblin, enemy, (float) (11 - 5 * far));
            if (!firm(enemy)) fling(enemy, away(at, enemy.position()).scale(0.9 - 0.4 * far), 0.65 - 0.25 * far);
        }
        if (goblin.isAlive() && goblin.getBoundingBox().distanceToSqr(at) < BLAST * BLAST) {
            push(goblin, away(at, goblin.position()).scale(0.9), 1.05);
            soften(goblin, 200);
        }
    }

    // ---- giants: they pick them up and throw them

    private static boolean grab(ServerPlayer giant) {
        var level = giant.serverLevel();
        if (!(aimed(giant, GRAB_REACH) instanceof Mob mob) || calm(giant, mob)) return nobody(giant);
        if (firm(mob) || mob.getBbHeight() > 4 || mob.getBbWidth() > 3) {
            tell(giant, "too_big");
            return false;
        }
        // Another giant has it.
        if (!HELD.add(mob.getUUID())) return nobody(giant);
        mob.stopRiding();
        mob.ejectPassengers();
        giant.swing(InteractionHand.MAIN_HAND, true);
        show(giant, ParticleTypes.CLOUD, mob.position(), 12, 0.4, SoundEvents.RAVAGER_ATTACK, 0.6F);
        int[] age = {0};
        boolean[] now = {false};
        Runnable let = () -> now[0] = true;
        AGAIN.put(giant.getUUID(), let);
        Later.add(() -> {
            boolean gone = giant.isRemoved() || !giant.isAlive() || giant.level() != level || mob.level() != level;
            // It is always where there is room for it, so it can be let go at any moment.
            if (gone || !mob.isAlive()) {
                AGAIN.remove(giant.getUUID(), let);
                HELD.remove(mob.getUUID());
                return false;
            }
            var there = hand(giant, mob);
            mob.setPos(there);
            mob.setDeltaMovement(Vec3.ZERO);
            mob.fallDistance = 0;
            mob.setTarget(null);
            mob.getNavigation().stop();
            if (age[0] % 10 == 0) level.sendParticles(ParticleTypes.CRIT, there.x, there.y + 0.3, there.z, 4, 0.3, 0.3, 0.3, 0.1);
            if (!now[0] && ++age[0] < HOLD) return true;
            AGAIN.remove(giant.getUUID(), let);
            HELD.remove(mob.getUUID());
            hurl(giant, level, mob);
            return false;
        });
        return true;
    }

    /** Where {@code giant} holds {@code mob}: before them, as high as there is room, or over the head; and if there is none, where it is. */
    private static Vec3 hand(ServerPlayer giant, Mob mob) {
        var ahead = giant.position().add(Vec3.directionFromRotation(0, giant.getYRot()).scale(giant.getBbWidth() * 0.5 + mob.getBbWidth() * 0.5 + 0.2));
        double high = giant.getBbHeight();
        for (var there : List.of(ahead.add(0, high * 0.8, 0), ahead.add(0, high * 0.4, 0), ahead.add(0, 0.05, 0), giant.position().add(0, high * 0.8, 0), giant.position().add(0, 0.05, 0))) {
            if (giant.level().noCollision(mob, mob.getBoundingBox().move(there.subtract(mob.position())))) return there;
        }
        return mob.position();
    }

    private static void hurl(ServerPlayer giant, ServerLevel level, Mob mob) {
        var look = giant.getLookAngle();
        fling(mob, look.scale(1.9), look.y * 1.9 + 0.3);
        giant.swing(InteractionHand.MAIN_HAND, true);
        show(giant, ParticleTypes.SWEEP_ATTACK, mob.position(), 1, 0, SoundEvents.RAVAGER_ROAR, 1.3F);
        var run = new HashSet<Integer>(Set.of(mob.getId()));
        int[] age = {0};
        Later.add(() -> {
            if (!mob.isAlive() || mob.level() != level || giant.isRemoved()) return false;
            mob.fallDistance = 0;
            level.sendParticles(ParticleTypes.CLOUD, mob.getX(), mob.getY(0.5), mob.getZ(), 2, 0.2, 0.2, 0.2, 0);
            for (var enemy : around(giant, mob.getBoundingBox().getCenter(), 0.8 + mob.getBbWidth() / 2)) {
                if (!run.add(enemy.getId())) continue;
                strike(giant, enemy, 7);
                fling(enemy, mob.getDeltaMovement().multiply(1, 0, 1).scale(0.7), 0.35);
                show(giant, ParticleTypes.CRIT, enemy.getBoundingBox().getCenter(), 12, 0.3, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 0.7F);
            }
            if (++age[0] < 3 || !mob.onGround() && !mob.horizontalCollision && !mob.isInWater() && age[0] < 60) return true;
            var ground = mob.getBlockStateOn();
            show(giant, new BlockParticleOption(ParticleTypes.BLOCK, ground.isAir() ? Blocks.STONE.defaultBlockState() : ground), mob.position(), 60, 1, SoundEvents.MACE_SMASH_GROUND_HEAVY, 0.8F);
            strike(giant, mob, 10);
            for (var enemy : around(giant, mob.position(), 3)) {
                if (enemy == mob) continue;
                strike(giant, enemy, 5);
                fling(enemy, away(mob.position(), enemy.position()).scale(0.5), 0.35);
            }
            return false;
        });
    }

    // ---- gnomes: everybody else down to their size

    private static boolean shrink(ServerPlayer gnome) {
        var level = gnome.serverLevel();
        var target = aimed(gnome, RAY_REACH);
        if (target == null || calm(gnome, target)) return nobody(gnome);
        if (firm(target)) {
            tell(gnome, "too_big");
            return false;
        }
        var from = gnome.getEyePosition().subtract(0, 0.15, 0);
        var to = target.getBoundingBox().getCenter();
        int dots = (int) (from.distanceTo(to) * 5);
        for (int i = 2; i <= dots; i++) {
            var at = from.lerp(to, i / (double) dots);
            level.sendParticles(i % 2 == 0 ? ParticleTypes.ELECTRIC_SPARK : ParticleTypes.WAX_OFF, at.x, at.y, at.z, 1, 0.02, 0.02, 0.02, 0);
        }
        gnome.swing(InteractionHand.MAIN_HAND, true);
        show(gnome, ParticleTypes.ELECTRIC_SPARK, from, 6, 0.1, SoundEvents.BEACON_POWER_SELECT, 1.8F);
        var small = new ArrayList<LivingEntity>(around(gnome, to, 3));
        if (!small.contains(target)) small.add(target);
        small.removeIf(BreedPowers::firm);
        var ray = new Object();
        for (var one : small) {
            SHRUNK.put(one.getUUID(), ray);
            resize(one, true);
            show(gnome, ParticleTypes.POOF, one.getBoundingBox().getCenter(), 16, 0.4, SoundEvents.PUFFER_FISH_BLOW_OUT, 1.6F);
        }
        Later.in(SMALL_LASTS, () -> {
            for (var one : small) {
                if (!SHRUNK.remove(one.getUUID(), ray) || !one.isAlive() || one.isRemoved()) continue;
                resize(one, false);
                level.sendParticles(ParticleTypes.POOF, one.getX(), one.getY(0.5), one.getZ(), 10, 0.3, 0.3, 0.3, 0.02);
            }
        });
        return true;
    }

    private static void resize(LivingEntity one, boolean small) {
        set(one, Attributes.SCALE, small, -0.65);
        set(one, Attributes.ATTACK_DAMAGE, small, -0.65);
        set(one, Attributes.MOVEMENT_SPEED, small, -0.35);
        set(one, Attributes.ARMOR, small, -1);
        one.refreshDimensions();
    }

    /** Never saved: whoever leaves the world comes back with their size. */
    private static void set(LivingEntity one, net.minecraft.core.Holder<Attribute> attribute, boolean on, double amount) {
        var instance = one.getAttribute(attribute);
        if (instance == null) return;
        instance.removeModifier(SMALL);
        if (on) instance.addTransientModifier(new AttributeModifier(SMALL, amount, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
    }

    // ---- the undead: hands out of the ground

    private static boolean graves(ServerPlayer undead) {
        var level = undead.serverLevel();
        var held = enemies(undead, GRAVE_RADIUS).stream().sorted(Comparator.comparingDouble(undead::distanceToSqr)).limit(10).toList();
        if (held.isEmpty()) return nobody(undead);
        record Grave(Vec3 at, List<Display> fingers) {}
        var bones = new HashMap<LivingEntity, Grave>();
        for (var one : held) {
            var fingers = new ArrayList<Display>();
            double wide = one.getBbWidth() / 2 + 0.25;
            for (int i = 0; i < 4; i++) {
                double angle = Math.PI / 2 * i + 0.4;
                // The bone is drawn from corner to corner: a quarter less a half stands it up.
                var body = Props.item(level, new ItemStack(Items.BONE), one.position().add(Math.cos(angle) * wide, -0.7, Math.sin(angle) * wide), 1.3F, new Quaternionf().rotateZ((float) Math.PI / 4));
                body.setYRot((float) Math.toDegrees(angle));
                fingers.add(body);
            }
            bones.put(one, new Grave(one.position(), fingers));
            show(undead, ParticleTypes.SCULK_SOUL, one.position(), 12, 0.4, null, 1);
        }
        show(undead, ParticleTypes.SOUL, undead.position().add(0, 0.2, 0), 30, 2.5, SoundEvents.EVOKER_PREPARE_ATTACK, 0.7F);
        int[] age = {0};
        Later.add(() -> {
            age[0]++;
            boolean over = age[0] > GRAVE_LASTS || undead.isRemoved() || !undead.isAlive() || undead.level() != level;
            bones.entrySet().removeIf(entry -> {
                var one = entry.getKey();
                // Whoever has got away from the hands, or the undead from it, is free.
                boolean free = over || !one.isAlive() || one.level() != level || one.position().distanceTo(entry.getValue().at) > 3 || one.distanceTo(undead) > GRAVE_RADIUS * 2;
                if (free) {
                    entry.getValue().fingers.forEach(Display::discard);
                    level.sendParticles(ParticleTypes.POOF, one.getX(), one.getY(), one.getZ(), 6, 0.3, 0.1, 0.3, 0.01);
                    return true;
                }
                if (age[0] <= 6) for (var bone : entry.getValue().fingers) bone.setPos(bone.position().add(0, 0.2, 0));
                if (firm(one)) one.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 1), undead);
                else {
                    one.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20, 9, false, false), undead);
                    one.setDeltaMovement(0, Math.min(0, one.getDeltaMovement().y), 0);
                }
                if (age[0] % 20 == 10) {
                    strike(undead, one, 2.5F);
                    // The blow does not free it.
                    if (!firm(one)) one.setDeltaMovement(Vec3.ZERO);
                    undead.heal(1);
                    var from = one.getBoundingBox().getCenter();
                    var to = undead.getBoundingBox().getCenter();
                    for (double at = 0; at < 1; at += 0.12) level.sendParticles(ParticleTypes.SOUL, from.x + (to.x - from.x) * at, from.y + (to.y - from.y) * at, from.z + (to.z - from.z) * at, 1, 0, 0, 0, 0);
                    level.playSound(null, one.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.5F, 0.8F);
                }
                return false;
            });
            return !bones.isEmpty();
        });
        return true;
    }

    // ---- lizardmen: a wave

    private static boolean wave(ServerPlayer lizard) {
        var level = lizard.serverLevel();
        var way = Vec3.directionFromRotation(0, lizard.getYRot());
        var side = new Vec3(-way.z, 0, way.x);
        // At home in the water: there, and in the rain, it is larger.
        boolean wet = lizard.isInWaterOrRain();
        double half = wet ? 4 : 2.8, reach = WAVE_REACH * (wet ? 1.5 : 1);
        show(lizard, ParticleTypes.SPLASH, lizard.position().add(way), 60, 1, SoundEvents.PLAYER_SPLASH_HIGH_SPEED, 0.7F);
        level.playSound(null, lizard.blockPosition(), SoundEvents.TRIDENT_RIPTIDE_2.value(), SoundSource.PLAYERS, 1, 0.7F);
        Vec3[] front = {lizard.position().add(way.scale(0.5))};
        double[] gone = {0};
        var hit = new HashSet<Integer>();
        Later.add(() -> {
            if (lizard.isRemoved() || lizard.level() != level) return false;
            var next = front[0].add(way.scale(0.8));
            gone[0] += 0.8;
            var wall = level.clip(new ClipContext(front[0].add(0, 1.3, 0), next.add(0, 1.3, 0), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, lizard));
            if (gone[0] > reach || wall.getType() != HitResult.Type.MISS) {
                level.sendParticles(ParticleTypes.CLOUD, next.x, next.y + 0.8, next.z, 40, half / 2, 0.5, half / 2, 0.1);
                level.playSound(null, BlockPos.containing(next), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 1.5F, 0.6F);
                return false;
            }
            // Up the steps and down the slopes.
            var ground = Fixture.floor(level, next.add(0, 0.6, 0));
            if (ground != null) next = new Vec3(next.x, Math.max(ground.y, next.y - 1), next.z);
            front[0] = next;
            for (double across = -half; across <= half; across += 0.7) {
                double high = 1.9 - Math.abs(across) / half * 0.7;
                var foot = next.add(side.scale(across));
                level.sendParticles(WATER, foot.x, foot.y + high * 0.35, foot.z, 3, 0.2, high * 0.3, 0.2, 0);
                level.sendParticles(FOAM, foot.x + way.x * 0.4, foot.y + high, foot.z + way.z * 0.4, 1, 0.15, 0.1, 0.15, 0);
                level.sendParticles(ParticleTypes.SPLASH, foot.x, foot.y + high, foot.z, 3, 0.2, 0.2, 0.2, 0.1);
                for (int up = 0; up < 3; up++) {
                    var pos = BlockPos.containing(foot).above(up);
                    if (level.getBlockState(pos).getBlock() instanceof BaseFireBlock) level.removeBlock(pos, false);
                }
            }
            if ((int) (gone[0] / 0.8) % 4 == 0) level.playSound(null, BlockPos.containing(next), SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 1.2F, 0.6F);
            for (var one : level.getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(next, next).inflate(half + 1.5, 2.5, half + 1.5), LivingEntity::isAlive)) {
                var off = one.position().subtract(next);
                if (Math.abs(off.x * way.x + off.z * way.z) > 1.3 + one.getBbWidth() / 2 || Math.abs(off.x * side.x + off.z * side.z) > half + one.getBbWidth() / 2) continue;
                one.clearFire();
                // As with every other power, it does nothing else to players nor to who is calm.
                if (!SkillService.enemy(lizard, one) || calm(lizard, one)) continue;
                if (hit.add(one.getId())) strike(lizard, one, 6);
                if (!firm(one)) fling(one, way.scale(0.95), 0.12);
            }
            return true;
        });
        lizard.clearFire();
        lizard.swing(InteractionHand.MAIN_HAND, true);
        return true;
    }

    // ---- demons: up, and down as a ball of fire

    private static boolean meteor(ServerPlayer demon) {
        if (!demon.onGround() || demon.isPassenger()) return false;
        var level = demon.serverLevel();
        push(demon, Vec3.directionFromRotation(0, demon.getYRot()).scale(0.55), 1.3);
        soften(demon, 160);
        show(demon, ParticleTypes.FLAME, demon.position(), 50, 0.6, SoundEvents.BLAZE_SHOOT, 0.6F);
        level.playSound(null, demon.blockPosition(), SoundEvents.ENDER_DRAGON_FLAP, SoundSource.PLAYERS, 1.2F, 0.8F);
        int[] age = {0};
        boolean[] down = {false};
        Runnable fall = () -> down[0] = true;
        AGAIN.put(demon.getUUID(), fall);
        Later.add(() -> {
            age[0]++;
            boolean landed = age[0] > 5 && demon.onGround();
            if (demon.isRemoved() || !demon.isAlive() || demon.level() != level || demon.isPassenger() || demon.isInWater() || age[0] > 100 || demon.isFallFlying() || landed) {
                AGAIN.remove(demon.getUUID(), fall);
                if (landed && demon.isAlive() && !demon.isRemoved()) crash(demon, level);
                return false;
            }
            var side = Vec3.directionFromRotation(0, demon.getYRot() + 90);
            for (int wing = -1; wing <= 1; wing += 2) for (double out = 0.4; out < 1.9; out += 0.5) {
                var tip = demon.position().add(side.scale(wing * out)).add(0, 1.1 + out * 0.45, 0);
                level.sendParticles(ParticleTypes.FLAME, tip.x, tip.y, tip.z, 1, 0.05, 0.1, 0.05, 0);
            }
            if (age[0] >= 16) down[0] = true;
            if (!down[0]) return true;
            var look = demon.getLookAngle();
            // Where they look, but always down.
            push(demon, look.multiply(1, 0, 1).scale(1.1), -1.9);
            soften(demon, 160);
            level.sendParticles(ParticleTypes.LAVA, demon.getX(), demon.getY(0.5), demon.getZ(), 3, 0.3, 0.3, 0.3, 0);
            level.sendParticles(ParticleTypes.FLAME, demon.getX(), demon.getY(1), demon.getZ(), 12, 0.35, 0.5, 0.35, 0.02);
            return true;
        });
        return true;
    }

    private static void crash(ServerPlayer demon, ServerLevel level) {
        var at = demon.position();
        for (var enemy : enemies(demon, METEOR)) {
            strike(demon, enemy, 10);
            enemy.igniteForSeconds(5);
            if (!firm(enemy)) fling(enemy, away(at, enemy.position()).scale(0.7), 0.5);
        }
        ring(level, ParticleTypes.FLAME, at.add(0, 0.2, 0), 2, 30);
        ring(level, ParticleTypes.FLAME, at.add(0, 0.2, 0), METEOR, 60);
        level.sendParticles(ParticleTypes.LAVA, at.x, at.y + 0.3, at.z, 30, 1.5, 0.2, 1.5, 0);
        level.sendParticles(ParticleTypes.EXPLOSION, at.x, at.y + 0.5, at.z, 5, 1.5, 0.3, 1.5, 0);
        level.playSound(null, demon.blockPosition(), SoundEvents.GENERIC_EXPLODE.value(), SoundSource.PLAYERS, 1.6F, 0.7F);
    }

    // ---- trolls: to stone, and out of it

    private static boolean stone(ServerPlayer troll) {
        var level = troll.serverLevel();
        var rock = new ArrayList<Display>();
        float wide = troll.getBbWidth() * 1.45F, high = troll.getBbHeight() * 0.56F;
        rock.add(Props.block(level, Blocks.COBBLED_DEEPSLATE.defaultBlockState(), troll.position().add(0, high * 0.5, 0), wide, high));
        rock.add(Props.block(level, Blocks.STONE.defaultBlockState(), troll.position().add(0, high * 1.45, 0), wide * 0.86F, high));
        STONE.add(troll.getUUID());
        troll.clearFire();
        show(troll, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), troll.position().add(0, 1, 0), 80, 0.8, SoundEvents.DEEPSLATE_PLACE, 0.5F);
        level.playSound(null, troll.blockPosition(), SoundEvents.RAVAGER_ROAR, SoundSource.PLAYERS, 1.2F, 0.6F);
        int[] age = {0};
        boolean[] now = {false};
        Runnable burst = () -> now[0] = true;
        AGAIN.put(troll.getUUID(), burst);
        Later.add(() -> {
            boolean gone = troll.isRemoved() || !troll.isAlive() || troll.level() != level;
            if (!gone && !now[0] && ++age[0] <= STONE_LASTS) {
                troll.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 5, 9, false, false, false));
                rock.get(0).setPos(troll.position().add(0, high * 0.5, 0));
                rock.get(1).setPos(troll.position().add(0, high * 1.45, 0));
                if (age[0] % 10 == 1) for (var enemy : enemies(troll, 12)) if (enemy instanceof Mob mob && !firm(mob)) mob.setTarget(troll);
                return true;
            }
            AGAIN.remove(troll.getUUID(), burst);
            STONE.remove(troll.getUUID());
            rock.forEach(Display::discard);
            if (gone) return false;
            troll.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            troll.heal(8);
            for (var enemy : enemies(troll, SHARDS)) {
                strike(troll, enemy, 10);
                if (!firm(enemy)) fling(enemy, away(troll.position(), enemy.position()).scale(1.1), 0.45);
            }
            show(troll, new BlockParticleOption(ParticleTypes.BLOCK, Blocks.STONE.defaultBlockState()), troll.position().add(0, 1.2, 0), 220, 2.4, SoundEvents.DEEPSLATE_BREAK, 0.5F);
            show(troll, ParticleTypes.EXPLOSION, troll.position().add(0, 1, 0), 2, 2, SoundEvents.GENERIC_EXPLODE.value(), 0.8F);
            return false;
        });
        return true;
    }

    // ---- what they share

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (STONE.isEmpty() || !STONE.contains(event.getEntity().getUUID()) || event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return;
        event.setCanceled(true);
        if (event.getEntity().level() instanceof ServerLevel level) level.playSound(null, event.getEntity().blockPosition(), SoundEvents.STONE_HIT, SoundSource.PLAYERS, 1, 0.7F);
    }

    public static void onFall(LivingFallEvent event) {
        if (SOFT.isEmpty() || !(event.getEntity() instanceof ServerPlayer player)) return;
        var until = SOFT.get(player.getUUID());
        if (until == null) return;
        boolean late = player.level().getGameTime() > until;
        // A step down that would not have hurt anyway is not the fall it is meant for.
        if (!late && event.getDistance() <= 3) return;
        SOFT.remove(player.getUUID());
        if (!late) event.setCanceled(true);
    }

    public static void onStopped(ServerStoppedEvent event) {
        AGAIN.clear();
        SOFT.clear();
        STONE.clear();
        HELD.clear();
        SHRUNK.clear();
        BreedPowers.onStopped();
    }

    static void soften(ServerPlayer player, int ticks) {
        player.resetFallDistance();
        SOFT.put(player.getUUID(), player.level().getGameTime() + ticks);
    }

    private static boolean nobody(ServerPlayer player) {
        tell(player, "nobody");
        return false;
    }

    private static void tell(ServerPlayer player, String what) {
        player.displayClientMessage(Component.translatable("power.medievalrpg." + what), true);
    }

    /** The enemies of {@code player} around a place, the nearest first. */
    private static List<LivingEntity> around(ServerPlayer player, Vec3 at, double radius) {
        return player.level().getEntitiesOfClass(LivingEntity.class, new net.minecraft.world.phys.AABB(at, at).inflate(radius), enemy -> SkillService.enemy(player, enemy) && !calm(player, enemy)
                && enemy.getBoundingBox().distanceToSqr(at) <= radius * radius).stream().sorted(Comparator.comparingDouble(enemy -> enemy.distanceToSqr(at))).toList();
    }

    private static Vec3 away(Vec3 from, Vec3 to) {
        var way = to.subtract(from).multiply(1, 0, 1);
        return way.lengthSqr() < 0.01 ? Vec3.ZERO : way.normalize();
    }

    private static void fling(LivingEntity one, Vec3 way, double up) {
        one.setDeltaMovement(way.x, up, way.z);
        one.hasImpulse = true;
        one.hurtMarked = true;
    }

    private static void ring(ServerLevel level, ParticleOptions particle, Vec3 at, double radius, int dots) {
        for (int i = 0; i < dots; i++) {
            double angle = Math.PI * 2 * i / dots;
            level.sendParticles(particle, at.x + Math.cos(angle) * radius, at.y + 0.15, at.z + Math.sin(angle) * radius, 1, 0, 0, 0, 0);
        }
    }

    private static void show(ServerPlayer player, ParticleOptions particle, Vec3 at, int count, double spread, SoundEvent sound, float pitch) {
        BreedPowers.show(player, particle, at, count, spread, sound, pitch);
    }
}
