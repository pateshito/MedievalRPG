package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.capabilities.Capabilities;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.items.ItemHandlerHelper;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.family.Gift;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.stronghold.Renegade;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.Predicate;

/**
 * How those of the {@linkplain Families family} of a player behave: the grown ones go along and fight with what they are
 * given, or work around the hearth and leave what they get in a chest by it; the little ones stay at home. Each
 * {@link Gift} they were born with shows in one thing or the other.
 */
public final class Kinfolk {
    private static final String TOKEN = "medievalrpg:kin", READY = "medievalrpg:kin_ready_", TOOL = "medievalrpg:kin_tool";
    private static final ResourceLocation HEALTH = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "kin_health");
    private static final double HEARTS = 40, SIGHT = 14, WATCH = 12, YARD = 20, SHOT = 15, REACH = 1.8;
    /** Ticks between two loads of work, and at each. */
    private static final int WORK_REST = 5_000, WORK_TIME = 100;
    private static final double ARROW_SPEED = 1.6;

    /** What a grown one does at home. */
    enum Trade {
        FARM(Items.IRON_HOE, state -> state.getBlock() instanceof CropBlock || state.is(net.minecraft.world.level.block.Blocks.FARMLAND)),
        MINE(Items.IRON_PICKAXE, state -> state.is(BlockTags.BASE_STONE_OVERWORLD) || state.is(net.minecraft.world.level.block.Blocks.COBBLESTONE)),
        WOOD(Items.IRON_AXE, state -> state.is(BlockTags.LOGS)),
        FISH(Items.FISHING_ROD, state -> state.is(net.minecraft.world.level.block.Blocks.WATER)),
        HUNT(Items.BOW, state -> state.is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK));

        final Item tool;
        final Predicate<BlockState> place;

        Trade(Item tool, Predicate<BlockState> place) {
            this.tool = tool;
            this.place = place;
        }

        /** The one that suits the gifts of {@code member}, or any. */
        static Trade any(RandomSource random, Families.Member member) {
            if (member.has(Gift.STONE_SKIN) || member.has(Gift.TINKER)) return MINE;
            if (member.has(Gift.MARKSMAN) || member.has(Gift.KEEN_SENSES)) return HUNT;
            if (member.has(Gift.MIGHT)) return WOOD;
            return values()[random.nextInt(values().length)];
        }

        List<ItemStack> goods(RandomSource random) {
            var goods = new ArrayList<ItemStack>();
            switch (this) {
                case FARM -> {
                    goods.add(new ItemStack(Items.WHEAT, 5 + random.nextInt(6)));
                    goods.add(new ItemStack(List.of(Items.CARROT, Items.POTATO, Items.BEETROOT, Items.PUMPKIN).get(random.nextInt(4)), 2 + random.nextInt(4)));
                    goods.add(new ItemStack(Items.BREAD, 1 + random.nextInt(3)));
                }
                case MINE -> {
                    goods.add(new ItemStack(Items.COBBLESTONE, 8 + random.nextInt(9)));
                    goods.add(new ItemStack(Items.COAL, 2 + random.nextInt(4)));
                    goods.add(new ItemStack(Items.RAW_IRON, 1 + random.nextInt(3)));
                    if (random.nextInt(8) == 0) goods.add(new ItemStack(Items.RAW_GOLD, 1 + random.nextInt(2)));
                    if (random.nextInt(40) == 0) goods.add(new ItemStack(Items.DIAMOND));
                }
                case WOOD -> {
                    goods.add(new ItemStack(Items.OAK_LOG, 6 + random.nextInt(7)));
                    goods.add(new ItemStack(Items.STICK, 2 + random.nextInt(5)));
                    if (random.nextInt(3) == 0) goods.add(new ItemStack(Items.APPLE, 1 + random.nextInt(2)));
                }
                case FISH -> {
                    goods.add(new ItemStack(Items.COD, 2 + random.nextInt(3)));
                    goods.add(new ItemStack(Items.SALMON, 1 + random.nextInt(3)));
                    if (random.nextInt(4) == 0) goods.add(new ItemStack(Items.INK_SAC, 1 + random.nextInt(2)));
                }
                case HUNT -> {
                    goods.add(new ItemStack(random.nextBoolean() ? Items.BEEF : Items.PORKCHOP, 2 + random.nextInt(3)));
                    goods.add(new ItemStack(Items.LEATHER, 1 + random.nextInt(3)));
                    goods.add(new ItemStack(List.of(Items.FEATHER, Items.STRING, Items.BONE).get(random.nextInt(3)), 1 + random.nextInt(4)));
                }
            }
            return goods;
        }
    }

    /** Where somebody is with their work; not saved. */
    static final class Labour {
        @Nullable BlockPos spot;
        int done, tries;
        final List<ItemStack> load = new ArrayList<>();

        void reset() {
            spot = null;
            done = tries = 0;
        }
    }

    private Kinfolk() {}

    // ---- their bodies

    /** Whether {@code entity} is of the family of a player; only the server can tell. */
    public static boolean is(@Nullable Entity entity) {
        return entity instanceof Villager && entity.getPersistentData().contains(TOKEN);
    }

    static int token(Villager villager) {
        return villager.getPersistentData().getInt(TOKEN);
    }

    @Nullable
    static Villager find(MinecraftServer server, UUID id) {
        for (var level : server.getAllLevels()) if (level.getEntity(id) instanceof Villager villager && !villager.isRemoved()) return villager;
        return null;
    }

    /** Makes a member out of a villager who is in the world. */
    static void adopt(ServerLevel level, Villager villager, Families.Member member) {
        if (NpcLaw.guard(villager)) GuardRobots.abandon(level, villager);
        GuardKit.retire(villager);
        NpcRoles.dropJobSites(villager);
        villager.releasePoi(MemoryModuleType.HOME);
        villager.getBrain().eraseMemory(MemoryModuleType.HOME);
        villager.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
        var tag = villager.getPersistentData();
        for (var key : new String[]{NpcLife.VILLAGE, NpcLife.ROLE, NpcLife.ASSIGNMENT, NpcLife.WORK_AREA, NpcLife.WORKER_BED, NpcLife.HOUSEHOLD, NpcLife.PARENT_A, NpcLife.PARENT_B, NpcLife.TRADE, NpcLife.SURNAME}) tag.remove(key);
        prepare(level, villager, member);
    }

    private static void prepare(ServerLevel level, Villager villager, Families.Member member) {
        villager.getPersistentData().putInt(TOKEN, member.token);
        villager.setVillagerData(villager.getVillagerData().setProfession(VillagerProfession.NONE));
        double most = member.has(Gift.MIGHT) || member.has(Gift.UNDYING) ? HEARTS + 20 : HEARTS;
        villager.getAttribute(Attributes.MAX_HEALTH).addOrReplacePermanentModifier(new AttributeModifier(HEALTH, most - villager.getAttributeBaseValue(Attributes.MAX_HEALTH), AttributeModifier.Operation.ADD_VALUE));
        villager.setHealth(villager.getMaxHealth());
        villager.setPersistenceRequired();
        villager.setCanPickUpLoot(false);
        for (var slot : EquipmentSlot.values()) villager.setDropChance(slot, 0);
        villager.refreshBrain(level);
    }

    static CompoundTag copy(Villager villager) {
        var tag = villager.saveWithoutId(new CompoundTag());
        for (var key : new String[]{"SleepingX", "SleepingY", "SleepingZ", "Fire", "FallDistance", "Motion", "Passengers", "active_effects"}) tag.remove(key);
        return tag;
    }

    /** Takes the body of {@code member} out of the world, to be made again somewhere else. */
    static void withdraw(Villager villager, Families.Member member) {
        member.body = copy(villager);
        member.labour.reset();
        if (villager.level() instanceof ServerLevel level) level.sendParticles(ParticleTypes.POOF, villager.getX(), villager.getY() + 0.9, villager.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
        villager.stopRiding();
        villager.discard();
    }

    /** A body for {@code member} next to {@code near}. The one they may have left somewhere no longer counts. */
    @Nullable
    static Villager summon(ServerLevel level, Families.Member member, BlockPos near) {
        var villager = EntityType.VILLAGER.create(level);
        if (villager == null) return null;
        if (member.body != null) villager.load(member.body);
        villager.setUUID(member.id);
        Medievalrpg.villagers().configure(villager, member.identity);
        if (member.adult() && villager.isBaby()) villager.setAge(0);
        member.token++;
        prepare(level, villager, member);
        villager.setDeltaMovement(Vec3.ZERO);
        var spot = spot(level, near, villager);
        villager.moveTo(spot.x, spot.y, spot.z, level.random.nextFloat() * 360, 0);
        if (!level.addFreshEntity(villager)) return null;
        level.sendParticles(ParticleTypes.POOF, spot.x, spot.y + 0.9, spot.z, 12, 0.3, 0.6, 0.3, 0.02);
        member.body = copy(villager);
        return villager;
    }

    /** Somewhere to stand next to {@code near}, or right there if there is no room. */
    static Vec3 spot(ServerLevel level, BlockPos near, Villager villager) {
        Vec3 found = null;
        for (var pos : BlockPos.withinManhattan(near, 4, 2, 4)) {
            if (pos.equals(near) || !level.getBlockState(pos.below()).isFaceSturdy(level, pos.below(), Direction.UP) || !level.getFluidState(pos).isEmpty()) continue;
            villager.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
            if (!level.noCollision(villager)) continue;
            found = villager.position();
            // Not on the other side of a wall if it can be helped.
            var eye = Vec3.atCenterOf(near).add(0, 0.8, 0);
            if (level.clip(new net.minecraft.world.level.ClipContext(eye, villager.getEyePosition(), net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, villager))
                    .getType() == net.minecraft.world.phys.HitResult.Type.MISS) return found;
        }
        return found != null ? found : Vec3.atBottomCenterOf(near);
    }

    // ---- what a player does with them

    /** {@code player} uses what they have in the hand on one of their family; true if that is all there is to it. */
    static boolean touch(ServerPlayer player, Villager villager) {
        if (!is(villager)) return false;
        var data = Families.get(player.server);
        var member = data.member(villager.getUUID());
        if (member == null || data.house(player.getUUID()) != data.house(member.id)) return false;
        var stack = player.getMainHandItem();
        if (stack.isEmpty()) {
            if (!player.isShiftKeyDown()) return false;
            Families.open(player, true);
            return true;
        }
        if (stack.is(Items.NAME_TAG) && stack.has(net.minecraft.core.component.DataComponents.CUSTOM_NAME)) {
            String name = stack.getHoverName().getString().strip();
            if (name.isEmpty() || name.length() > 24) return true;
            member.identity = Medievalrpg.villagers().refreshLifeStage(villager, member.identity.named(name));
            data.setDirty();
            stack.consume(1, player);
            return true;
        }
        var food = stack.getFoodProperties(villager);
        if (food != null) {
            if (villager.getHealth() >= villager.getMaxHealth()) return false;
            villager.heal(food.nutrition());
            player.serverLevel().sendParticles(new ItemParticleOption(ParticleTypes.ITEM, stack.copyWithCount(1)), villager.getX(), villager.getEyeY() - 0.2, villager.getZ(), 8, 0.1, 0.1, 0.1, 0.05);
            villager.playSound(SoundEvents.GENERIC_EAT, 0.6F, 1);
            stack.consume(1, player);
            return true;
        }
        var slot = slot(villager, stack);
        if (slot == null || !member.adult()) return false;
        putAway(villager);
        var old = villager.getItemBySlot(slot).copy();
        villager.setItemSlot(slot, stack.copyWithCount(1));
        villager.setDropChance(slot, 0);
        stack.consume(1, player);
        if (!old.isEmpty()) ItemHandlerHelper.giveItemToPlayer(player, old);
        member.body = copy(villager);
        data.setDirty();
        player.displayClientMessage(Component.translatable("kin.medievalrpg.equipped", member.identity.name()).withStyle(net.minecraft.ChatFormatting.GREEN), true);
        return true;
    }

    @Nullable
    private static EquipmentSlot slot(Villager villager, ItemStack stack) {
        if (stack.getItem() instanceof ShieldItem) return EquipmentSlot.OFFHAND;
        if (stack.getItem() instanceof ArmorItem) return villager.getEquipmentSlotForItem(stack);
        return ranged(stack) || strength(stack) > 0 ? EquipmentSlot.MAINHAND : null;
    }

    private static boolean ranged(ItemStack stack) {
        return stack.getItem() instanceof BowItem || stack.getItem() instanceof CrossbowItem;
    }

    /** The damage a weapon adds. */
    private static double strength(ItemStack stack) {
        var total = new double[1];
        stack.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            if (attribute.is(Attributes.ATTACK_DAMAGE) && modifier.operation() == AttributeModifier.Operation.ADD_VALUE) total[0] += modifier.amount();
        });
        return total[0];
    }

    /** All they carry goes back to {@code player}. */
    static void undress(ServerPlayer player, Villager villager) {
        putAway(villager);
        for (var slot : EquipmentSlot.values()) {
            var worn = villager.getItemBySlot(slot);
            if (worn.isEmpty()) continue;
            villager.setItemSlot(slot, ItemStack.EMPTY);
            ItemHandlerHelper.giveItemToPlayer(player, worn);
        }
    }

    // ---- what they do

    public static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Villager villager) || (villager.tickCount + villager.getId()) % 10 != 0 || !(villager.level() instanceof ServerLevel level) || !is(villager)) return;
        var data = Families.get(level.getServer());
        var member = data.member(villager.getUUID());
        if (member == null) return;
        var house = data.house(member.id);
        if ((villager.tickCount + villager.getId()) % 200 < 10) {
            member.body = copy(villager);
            data.setDirty();
        }
        act(level, house, member, villager);
        GuardMarch.of(villager).settle(level, villager);
    }

    private static void act(ServerLevel level, Families.House house, Families.Member member, Villager villager) {
        if (ready(villager, "heal", member.has(Gift.REGROWTH) ? 10 : 60)) villager.heal(1);
        if (!member.adult()) {
            if (house.hearth != null && house.hearth.dimension().equals(level.dimension()) && !house.hearth.pos().closerThan(villager.blockPosition(), YARD)) {
                GuardMarch.of(villager).go(level, villager, house.hearth.pos(), 4, 0.5, false);
            }
            return;
        }
        var leader = member.leader == null ? null : level.getServer().getPlayerList().getPlayer(member.leader);
        if (leader != null && (leader.level() != level || leader.isSpectator() || !leader.isAlive())) leader = null;
        favours(level, member, villager, leader);
        var threat = threat(level, house, villager, leader);
        if (threat != null) {
            putAway(villager);
            fight(level, house, member, villager, leader, threat);
            return;
        }
        if (NpcSocial.talking(villager) || villager.isTrading()) return;
        if (leader != null) {
            putAway(villager);
            double far = villager.distanceTo(leader);
            // Those who go along sleep when their leader does.
            if (far > 4) GuardMarch.of(villager).go(level, villager, leader.blockPosition(), 3, (far > 9 ? 0.85 : 0.65) * (member.has(Gift.SWIFTNESS) ? 1.25 : 1), true);
            else GuardMarch.of(villager).hold(level, villager);
            return;
        }
        if (member.leader != null || house.hearth == null || !house.hearth.dimension().equals(level.dimension()) || villager.isSleeping()) return;
        if (work(level, house, member, villager)) return;
        putAway(villager);
        if (!house.hearth.pos().closerThan(villager.blockPosition(), YARD)) GuardMarch.of(villager).go(level, villager, house.hearth.pos(), 5, 0.5, false);
    }

    /** What their gifts do for those around them all the time. */
    private static void favours(ServerLevel level, Families.Member member, Villager villager, @Nullable ServerPlayer leader) {
        if (member.has(Gift.HEALER)) {
            LivingEntity hurt = null;
            for (var near : level.getEntitiesOfClass(LivingEntity.class, villager.getBoundingBox().inflate(10), one -> one != villager && one.isAlive() && Families.related(villager, one))) {
                if (near.getHealth() < near.getMaxHealth() * 0.85F && (hurt == null || near.getHealth() / near.getMaxHealth() < hurt.getHealth() / hurt.getMaxHealth())) hurt = near;
            }
            if (hurt != null && ready(villager, "healer", 80)) {
                hurt.heal(Math.max(4, hurt.getMaxHealth() * 0.12F));
                trail(level, villager, hurt, ParticleTypes.HAPPY_VILLAGER);
                level.sendParticles(ParticleTypes.HEART, hurt.getX(), hurt.getY() + hurt.getBbHeight(), hurt.getZ(), 5, 0.3, 0.2, 0.3, 0);
                villager.swing(InteractionHand.MAIN_HAND);
                level.playSound(null, hurt, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.NEUTRAL, 1, 1.3F);
            }
        }
        if (leader == null || villager.distanceToSqr(leader) > 16 * 16) return;
        if (member.has(Gift.SWIFTNESS)) leader.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 60, 0, true, false, true));
        if (member.has(Gift.KEEN_SENSES) && ready(villager, "senses", 40)) {
            for (var foe : level.getEntitiesOfClass(Mob.class, villager.getBoundingBox().inflate(28), one -> one.isAlive() && one instanceof Enemy)) foe.addEffect(new MobEffectInstance(MobEffects.GLOWING, 70, 0, true, false));
        }
        if (member.has(Gift.TINKER)) {
            for (var slot : EquipmentSlot.values()) {
                var stack = leader.getItemBySlot(slot);
                if (!stack.isDamaged() || stack.getDamageValue() < stack.getMaxDamage() / 20 || !ready(villager, "tinker", 160)) continue;
                stack.setDamageValue(Math.max(0, stack.getDamageValue() - Math.max(2, stack.getMaxDamage() / 25)));
                level.sendParticles(ParticleTypes.CRIT, leader.getX(), leader.getY() + 1, leader.getZ(), 10, 0.3, 0.4, 0.3, 0.1);
                level.playSound(null, leader, SoundEvents.ANVIL_USE, SoundSource.NEUTRAL, 0.25F, 1.7F);
                break;
            }
        }
    }

    // ---- fighting

    /** Who to fight: what is after the family, what the leader fights, and any monster nearby. */
    @Nullable
    private static LivingEntity threat(ServerLevel level, Families.House house, Villager villager, @Nullable ServerPlayer leader) {
        if (leader != null) {
            for (var one : new LivingEntity[]{leader.tickCount - leader.getLastHurtByMobTimestamp() < 200 ? leader.getLastHurtByMob() : null, leader.tickCount - leader.getLastHurtMobTimestamp() < 200 ? leader.getLastHurtMob() : null}) {
                if (one != null && one.level() == level && one.distanceToSqr(villager) < 20 * 20 && target(villager, leader, one)) return one;
            }
        }
        double sight = leader != null ? SIGHT : WATCH;
        return level.getEntitiesOfClass(Mob.class, villager.getBoundingBox().inflate(sight, 6, sight), mob -> foe(house, villager, leader, mob) && villager.hasLineOfSight(mob))
                .stream().min(Comparator.comparingDouble(villager::distanceToSqr)).orElse(null);
    }

    private static boolean foe(Families.House house, Villager villager, @Nullable ServerPlayer leader, Mob mob) {
        if (!mob.isAlive()) return false;
        var after = mob.getTarget();
        if (after != null && (house.heads.containsKey(after.getUUID()) || house.members.containsKey(after.getUUID()))) return target(villager, leader, mob);
        if (!(mob instanceof Enemy) || mob instanceof NeutralMob) return false;
        // The soldiers of the side the family is on are no enemies.
        if (mob instanceof Renegade soldier) for (var id : house.heads.keySet()) {
            var head = villager.getServer().getPlayerList().getPlayer(id);
            if (head == null || soldier.isAlliedTo(head)) return false;
        }
        return true;
    }

    /** Whether {@code one} may be hurt at all, for having touched the leader or been touched by them. */
    private static boolean target(Villager villager, @Nullable ServerPlayer leader, LivingEntity one) {
        if (one == villager || !one.isAlive() || one instanceof net.minecraft.world.entity.npc.AbstractVillager || one instanceof net.minecraft.world.entity.decoration.ArmorStand || Families.related(villager, one)) return false;
        if (one instanceof Player player) return leader != null && !player.isCreative() && !player.isSpectator() && leader.canHarmPlayer(player) && player instanceof ServerPlayer other
                && !rpg.medievalrpg.party.Parties.together(leader, other) && leader.getLastHurtByMob() == player;
        return !(one instanceof OwnableEntity pet && pet.getOwnerUUID() != null);
    }

    private static void fight(ServerLevel level, Families.House house, Families.Member member, Villager villager, @Nullable ServerPlayer leader, LivingEntity threat) {
        var march = GuardMarch.of(villager);
        villager.getLookControl().setLookAt(threat);
        boolean sees = villager.hasLineOfSight(threat);
        double gap = villager.distanceTo(threat) - (villager.getBbWidth() + threat.getBbWidth()) / 2;
        var weapon = villager.getMainHandItem();
        if (member.has(Gift.SHADOW) && sees && gap > 2 && gap < 14 && ready(villager, "shadow", 120) && blink(level, villager, threat)) {
            villager.getPersistentData().putBoolean(READY + "ambush", true);
            gap = 0;
        }
        if (member.has(Gift.EMBER) && sees && gap < 12 && ready(villager, "ember", 60)) {
            trail(level, villager, threat, ParticleTypes.FLAME);
            level.playSound(null, villager, SoundEvents.BLAZE_SHOOT, SoundSource.NEUTRAL, 0.7F, 1.2F);
            villager.swing(InteractionHand.MAIN_HAND);
            strike(level, house, villager, leader, threat, 6);
            threat.igniteForSeconds(5);
            march.hold(level, villager);
            return;
        }
        boolean marksman = member.has(Gift.MARKSMAN);
        // A marksman with a blade in the hand uses it on whoever comes close.
        if (sees && gap < SHOT && (ranged(weapon) || marksman && (weapon.isEmpty() || gap > 3.5))) {
            march.hold(level, villager);
            if (!ready(villager, "blow", marksman ? 20 : 40)) return;
            villager.swing(InteractionHand.MAIN_HAND);
            var arrow = ProjectileUtil.getMobArrow(villager, new ItemStack(Items.ARROW), 1, ranged(weapon) ? weapon : new ItemStack(Items.BOW));
            arrow.setBaseDamage((marksman ? 9 : 5) * skill(house, villager) / ARROW_SPEED);
            if (leader != null) threat.setLastHurtByPlayer(leader);
            NpcGuards.shoot(level, villager, threat, arrow, (float) ARROW_SPEED);
            villager.playSound(SoundEvents.ARROW_SHOOT, 1, 0.9F + level.random.nextFloat() * 0.3F);
            return;
        }
        if (gap > REACH || !sees) {
            march.go(level, villager, threat.blockPosition(), 0, 0.7 * (member.has(Gift.SWIFTNESS) ? 1.35 : 1), true);
            return;
        }
        march.hold(level, villager);
        if (!ready(villager, "blow", member.has(Gift.SWIFTNESS) ? 10 : 20)) return;
        villager.swing(InteractionHand.MAIN_HAND);
        double damage = 4 + strength(weapon);
        if (member.has(Gift.MIGHT)) damage *= 1.6;
        if (villager.getPersistentData().getBoolean(READY + "ambush")) {
            villager.getPersistentData().remove(READY + "ambush");
            damage *= 2.5;
            level.sendParticles(ParticleTypes.CRIT, threat.getX(), threat.getY(0.6), threat.getZ(), 14, 0.3, 0.4, 0.3, 0.2);
        }
        if (strike(level, house, villager, leader, threat, damage) && member.has(Gift.MIGHT)) {
            threat.knockback(1.3, villager.getX() - threat.getX(), villager.getZ() - threat.getZ());
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, threat.getX(), threat.getY(0.5), threat.getZ(), 1, 0, 0, 0, 0);
            level.playSound(null, threat, SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1, 0.8F);
        }
    }

    /** They learn from the players of the house: how much harder they hit for it. */
    private static double skill(Families.House house, Villager villager) {
        int best = 0;
        for (var id : house.heads.keySet()) if (villager.getServer().getPlayerList().getPlayer(id) instanceof ServerPlayer head) best = Math.max(best, ProgressionService.level(head));
        return 1 + best / 50.0;
    }

    private static boolean strike(ServerLevel level, Families.House house, Villager villager, @Nullable ServerPlayer leader, LivingEntity threat, double damage) {
        var source = level.damageSources().mobAttack(villager);
        // What they kill counts as fought by the player.
        if (leader != null) threat.setLastHurtByPlayer(leader);
        return threat.hurt(source, EnchantmentHelper.modifyDamage(level, villager.getMainHandItem(), threat, source, (float) (damage * skill(house, villager))));
    }

    private static boolean blink(ServerLevel level, Villager villager, LivingEntity threat) {
        var from = villager.position();
        var behind = threat.position().subtract(Vec3.directionFromRotation(0, threat.getYRot()).scale(threat.getBbWidth() / 2 + 1));
        for (double up : new double[]{0, 1, -1}) {
            var to = behind.add(0, up, 0);
            if (!level.noCollision(villager, villager.getDimensions(villager.getPose()).makeBoundingBox(to)) || level.noCollision(villager, villager.getDimensions(villager.getPose()).makeBoundingBox(to.subtract(0, 1.1, 0)))) continue;
            level.sendParticles(ParticleTypes.LARGE_SMOKE, from.x, from.y + 0.9, from.z, 16, 0.3, 0.6, 0.3, 0.01);
            villager.teleportTo(to.x, to.y, to.z);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, to.x, to.y + 0.9, to.z, 16, 0.3, 0.6, 0.3, 0.01);
            level.playSound(null, villager, SoundEvents.ENDERMAN_TELEPORT, SoundSource.NEUTRAL, 0.5F, 1.4F);
            return true;
        }
        return false;
    }

    private static void trail(ServerLevel level, Entity from, Entity to, ParticleOptions what) {
        var start = from.getEyePosition().subtract(0, 0.3, 0);
        var way = to.getBoundingBox().getCenter().subtract(start);
        int steps = Math.max(1, (int) (way.length() * 3));
        // Not all the way: it would cover the eyes of whoever it reaches.
        for (int i = 1; i <= steps * 3 / 4; i++) {
            var at = start.add(way.scale((double) i / steps));
            level.sendParticles(what, at.x, at.y, at.z, 1, 0.04, 0.04, 0.04, 0.005);
        }
    }

    /** Whether {@code interval} ticks went by since the last time; if so, this one counts. */
    private static boolean ready(Villager villager, String what, int interval) {
        long now = villager.level().getGameTime();
        var tag = villager.getPersistentData();
        if (now < tag.getLong(READY + what) && tag.getLong(READY + what) - now <= interval) return false;
        tag.putLong(READY + what, now + interval);
        return true;
    }

    // ---- working

    /** Goes to where there is something to do, does it, and takes what came of it to a chest by the hearth; false when it is no time for it. */
    private static boolean work(ServerLevel level, Families.House house, Families.Member member, Villager villager) {
        var labour = member.labour;
        long now = level.getServer().overworld().getGameTime();
        long hour = level.getDayTime() % Families.DAY;
        if (labour.load.isEmpty() && (now < member.nextWork || hour > 11_500)) return false;
        var trade = Trade.values()[member.trade];
        var hearth = house.hearth.pos();
        if (!labour.load.isEmpty()) {
            var chest = chest(level, hearth, labour.load.getFirst());
            if (chest == null) {
                // Nowhere to leave it: they wait for somebody to make room.
                if (ready(villager, "full", 6_000)) Families.tell(level.getServer(), house, Component.translatable("kin.medievalrpg.no_chest", member.identity.name()).withStyle(net.minecraft.ChatFormatting.YELLOW));
                return false;
            }
            if (GuardMarch.of(villager).go(level, villager, chest, 2.5, 0.5, true) == GuardMarch.Step.WALKING && ++labour.tries < 60) return true;
            store(level, hearth, labour.load);
            villager.swing(InteractionHand.MAIN_HAND);
            level.playSound(null, chest, SoundEvents.CHEST_CLOSE, SoundSource.BLOCKS, 0.5F, 1);
            labour.tries = 0;
            return true;
        }
        if (labour.spot == null) {
            labour.reset();
            var middle = hearth.offset(level.random.nextInt(9) - 4, 0, level.random.nextInt(9) - 4);
            labour.spot = BlockPos.findClosestMatch(middle, 14, 5, pos -> trade.place.test(level.getBlockState(pos)) && !level.getBlockState(pos.above()).isSolidRender(level, pos.above())).map(BlockPos::immutable).orElse(hearth);
        }
        if (villager.getMainHandItem().isEmpty()) {
            villager.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(trade.tool));
            villager.setDropChance(EquipmentSlot.MAINHAND, 0);
            villager.getPersistentData().putBoolean(TOOL, true);
        }
        if (labour.done == 0 && GuardMarch.of(villager).go(level, villager, labour.spot, 2.5, 0.5, false) == GuardMarch.Step.WALKING && ++labour.tries < 60) return true;
        GuardMarch.of(villager).hold(level, villager);
        villager.getLookControl().setLookAt(Vec3.atCenterOf(labour.spot));
        labour.done += 10;
        if (labour.done % 20 == 0) {
            villager.swing(InteractionHand.MAIN_HAND);
            var state = level.getBlockState(labour.spot);
            if (!state.isAir()) level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, state), labour.spot.getX() + 0.5, labour.spot.getY() + 1.05, labour.spot.getZ() + 0.5, 8, 0.25, 0.1, 0.25, 0.05);
            level.playSound(null, labour.spot, trade == Trade.FISH ? SoundEvents.FISHING_BOBBER_SPLASH : state.getSoundType().getHitSound(), SoundSource.NEUTRAL, 0.4F, 1);
        }
        if (labour.done < WORK_TIME) return true;
        labour.reset();
        labour.load.addAll(trade.goods(level.random));
        if (member.has(Gift.FORTUNE)) for (var stack : labour.load) stack.setCount(Math.min(stack.getMaxStackSize(), stack.getCount() * 2));
        member.nextWork = now + (member.has(Gift.SWIFTNESS) ? WORK_REST * 3 / 5 : WORK_REST);
        return true;
    }

    /** The tool of the trade goes away; nobody gave it to them. */
    private static void putAway(Villager villager) {
        if (!villager.getPersistentData().getBoolean(TOOL)) return;
        villager.getPersistentData().remove(TOOL);
        villager.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
    }

    private static List<BlockPos> chests(ServerLevel level, BlockPos hearth) {
        var found = new ArrayList<BlockPos>();
        for (var pos : BlockPos.withinManhattan(hearth, 8, 4, 8)) {
            var block = level.getBlockState(pos).getBlock();
            if (block instanceof ChestBlock || block instanceof BarrelBlock) found.add(pos.immutable());
        }
        return found;
    }

    @Nullable
    private static BlockPos chest(ServerLevel level, BlockPos hearth, ItemStack stack) {
        for (var pos : chests(level, hearth)) {
            var room = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            if (room != null && ItemHandlerHelper.insertItemStacked(room, stack.copy(), true).getCount() < stack.getCount()) return pos;
        }
        return null;
    }

    /** Leaves {@code load} in the chests by the hearth, as much as fits. */
    static void store(ServerLevel level, BlockPos hearth, List<ItemStack> load) {
        for (var pos : chests(level, hearth)) {
            var room = level.getCapability(Capabilities.ItemHandler.BLOCK, pos, null);
            if (room != null) load.replaceAll(stack -> ItemHandlerHelper.insertItemStacked(room, stack, false));
            load.removeIf(ItemStack::isEmpty);
            if (load.isEmpty()) return;
        }
    }

    // ---- harm

    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        var attacker = event.getSource().getEntity();
        var victim = event.getEntity();
        if (attacker != null && attacker != victim && (is(attacker) || is(victim))) {
            boolean friends = Families.related(attacker, victim);
            // Not a stray arrow of theirs on a neighbour, nor on whoever they have nothing against.
            if (is(attacker) && !friends) friends = victim instanceof net.minecraft.world.entity.npc.AbstractVillager || victim instanceof OwnableEntity pet && pet.getOwnerUUID() != null
                    || victim instanceof ServerPlayer player && !target((Villager) attacker, leader((Villager) attacker), player);
            if (is(victim) && attacker instanceof ServerPlayer player && !player.server.isPvpAllowed()) friends = true;
            if (friends) {
                event.setCanceled(true);
                return;
            }
        }
        if (victim instanceof Villager villager && is(villager) && gifted(villager, Gift.STONE_SKIN) && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            event.setAmount(event.getAmount() / 2);
            ((ServerLevel) villager.level()).sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()), villager.getX(), villager.getY(0.6), villager.getZ(), 8, 0.25, 0.3, 0.25, 0.02);
        }
    }

    @Nullable
    private static ServerPlayer leader(Villager villager) {
        var member = Families.get(villager.getServer()).member(villager.getUUID());
        return member == null || member.leader == null ? null : villager.getServer().getPlayerList().getPlayer(member.leader);
    }

    private static boolean gifted(Villager villager, Gift gift) {
        var member = Families.get(villager.getServer()).member(villager.getUUID());
        return member != null && member.has(gift);
    }

    /** Nobody of a family dies. */
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof Villager villager) || !(villager.level() instanceof ServerLevel level) || !is(villager)) return;
        var data = Families.get(level.getServer());
        var member = data.member(villager.getUUID());
        if (member == null) return;
        event.setCanceled(true);
        if (member.has(Gift.UNDYING) && !event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY) && ready(villager, "undying", 6_000)) {
            villager.setHealth(villager.getMaxHealth() * 0.6F);
            villager.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE, 100, 1));
            level.sendParticles(ParticleTypes.SOUL, villager.getX(), villager.getY() + 1, villager.getZ(), 30, 0.4, 0.8, 0.4, 0.05);
            level.playSound(null, villager, SoundEvents.TOTEM_USE, SoundSource.NEUTRAL, 0.6F, 0.8F);
            return;
        }
        data.wound(level, villager, member);
    }

    /** With somebody lucky at hand, the monsters the family beats leave twice as much. */
    public static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof Enemy) || !(event.getEntity().level() instanceof ServerLevel level) || !event.isRecentlyHit()) return;
        var fallen = event.getEntity();
        var killer = event.getSource().getEntity();
        if (killer == null || level.getEntitiesOfClass(Villager.class, fallen.getBoundingBox().inflate(20), one -> is(one) && (one == killer || Families.related(one, killer)) && gifted(one, Gift.FORTUNE)
                && Families.get(level.getServer()).member(one.getUUID()).leader != null).isEmpty()) return;
        for (var drop : List.copyOf(event.getDrops())) {
            // Never what somebody may have lost to it.
            if (drop.getItem().getMaxStackSize() == 1) continue;
            event.getDrops().add(new ItemEntity(level, drop.getX(), drop.getY(), drop.getZ(), drop.getItem().copy()));
        }
        level.sendParticles(ParticleTypes.WAX_ON, fallen.getX(), fallen.getY() + 0.6, fallen.getZ(), 12, 0.4, 0.4, 0.4, 0.1);
    }

    /** The lines somebody of the family greets {@code player} with; null if they are not of theirs. */
    @Nullable
    static String lines(ServerPlayer player, Entity villager) {
        if (!is(villager) || !Families.related(player, villager)) return null;
        var data = Families.get(player.server);
        var member = data.member(villager.getUUID());
        return player.getUUID().equals(member.partner) ? "kin_spouse" : member.adult() ? "kin_grown" : "kin_child";
    }

    static boolean goesAlong(ServerPlayer player, Villager villager) {
        var member = Families.get(player.server).member(villager.getUUID());
        return member != null && player.getUUID().equals(member.leader);
    }

    /** What the work of {@code trade} is called. */
    public static Component trade(int trade) {
        return Component.translatable("kin.medievalrpg.trade." + Trade.values()[Math.floorMod(trade, Trade.values().length)].name().toLowerCase(java.util.Locale.ROOT));
    }
}
