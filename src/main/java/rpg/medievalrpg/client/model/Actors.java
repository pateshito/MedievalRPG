package rpg.medievalrpg.client.model;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.TridentItem;
import net.neoforged.neoforge.common.ItemAbilities;
import rpg.medievalrpg.arsenal.Armed;
import rpg.medievalrpg.arsenal.ArsenalBow;

import java.util.Map;
import java.util.WeakHashMap;

/** Reads what a character of the world is doing, and keeps the {@link MotionState} of each one while it is loaded. */
final class Actors {
    private static final Map<LivingEntity, MotionState> STATES = new WeakHashMap<>();

    private Actors() {}

    static MotionState state(LivingEntity entity) {
        return STATES.computeIfAbsent(entity, key -> new MotionState());
    }

    static void read(Actor a, LivingEntity entity, float swing, float intensity, float ticks, float yaw, float pitch, float swim, boolean riding) {
        a.reset();
        float partial = ticks - entity.tickCount;
        a.swing = swing;
        a.intensity = intensity;
        a.ticks = ticks;
        a.seed = entity.getId() & 255;
        a.lookYaw = yaw * Mth.DEG_TO_RAD;
        a.lookPitch = pitch * Mth.DEG_TO_RAD;
        a.bodyYaw = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        double dx = entity.getX() - entity.xo, dz = entity.getZ() - entity.zo;
        a.speed = (float) Math.sqrt(dx * dx + dz * dz);
        a.rise = (float) (entity.getY() - entity.yo);
        if (a.speed > .01F) {
            float sin = Mth.sin(a.bodyYaw * Mth.DEG_TO_RAD), cos = Mth.cos(a.bodyYaw * Mth.DEG_TO_RAD);
            a.ahead = (float) (-sin * dx + cos * dz) / a.speed;
            a.aside = (float) (-cos * dx - sin * dz) / a.speed;
        }
        // The game never tells that a foe is sprinting: it charges when it has someone to go for.
        a.sprinting = entity.isSprinting() || entity instanceof Enemy && entity instanceof Mob mob && mob.isAggressive() && a.ahead > .5F;
        a.grounded = entity.onGround();
        a.crouching = entity.isCrouching();
        a.riding = riding;
        a.climbing = entity.onClimbable();
        a.wet = entity.isInWater() || entity.isInLava();
        a.hovering = entity instanceof Player player && player.getAbilities().flying || entity.isNoGravity();
        a.gliding = entity.isFallFlying();
        a.sleeping = entity.isSleeping();
        a.spinning = entity.isAutoSpinAttack();
        a.leftHanded = entity.getMainArm() == HumanoidArm.LEFT;
        a.child = entity.isBaby();
        a.worker = !(entity instanceof Player || entity instanceof Enemy);
        a.swim = swim;
        if (entity.hurtTime > 0 && entity.isAlive()) {
            a.hurt = Mth.sin(Mth.clamp((entity.hurtTime - partial) / Math.max(1, entity.hurtDuration), 0, 1) * Mth.PI);
        }
        a.main = hold(entity, InteractionHand.MAIN_HAND);
        a.off = hold(entity, InteractionHand.OFF_HAND);
        a.mainKind = Armed.kind(entity.getMainHandItem());
        a.offKind = Armed.kind(entity.getOffhandItem());
        if (a.main == Actor.Hold.CROSSBOW && (entity.swinging || !CrossbowItem.isCharged(entity.getMainHandItem()))) a.main = Actor.Hold.ITEM;
        if (a.off == Actor.Hold.CROSSBOW) a.off = Actor.Hold.ITEM;
        if (entity.isUsingItem()) {
            a.use = switch (entity.getUseItem().getUseAnimation()) {
                case EAT -> Actor.Use.EAT;
                case DRINK -> Actor.Use.DRINK;
                case BLOCK -> Actor.Use.BLOCK;
                case BOW -> Actor.Use.BOW;
                case SPEAR -> Actor.Use.SPEAR;
                case CROSSBOW -> Actor.Use.CROSSBOW;
                case SPYGLASS -> Actor.Use.SPYGLASS;
                case TOOT_HORN -> Actor.Use.HORN;
                case BRUSH -> Actor.Use.BRUSH;
                default -> Actor.Use.NONE;
            };
            a.useOff = entity.getUsedItemHand() == InteractionHand.OFF_HAND;
            a.useTicks = entity.getTicksUsingItem() + partial;
            // A long bow bends slowly and a short one at once.
            if (entity.getUseItem().getItem() instanceof ArsenalBow bow) a.useTicks *= 20F / bow.draw();
        }
        a.swinging = entity.swinging;
        a.swingTime = entity.swingTime;
        a.swingOff = entity.swingingArm == InteractionHand.OFF_HAND;
        var minecraft = Minecraft.getInstance();
        // Only for oneself is it known which button moved the hand.
        a.placing = entity == minecraft.player && minecraft.options.keyUse.isDown() && !minecraft.options.keyAttack.isDown();
    }

    private static Actor.Hold hold(LivingEntity entity, InteractionHand hand) {
        ItemStack stack = entity.getItemInHand(hand);
        if (stack.isEmpty()) return Actor.Hold.NONE;
        var item = stack.getItem();
        if (item instanceof BlockItem) return Actor.Hold.BLOCK;
        if (item instanceof CrossbowItem) return Actor.Hold.CROSSBOW;
        var kind = Armed.kind(stack);
        if (kind != null) return switch (kind) {
            case DAGGER, RAPIER, KATANA, SCIMITAR, GREATSWORD, THROWING_KNIFE -> Actor.Hold.BLADE;
            case BATTLEAXE, THROWING_AXE -> Actor.Hold.AXE;
            case WARHAMMER -> Actor.Hold.MACE;
            case SPEAR, HALBERD, SCYTHE, QUARTERSTAFF -> Actor.Hold.POLE;
            default -> Actor.Hold.ITEM;
        };
        if (item instanceof ShieldItem || stack.canPerformAction(ItemAbilities.SHIELD_BLOCK)) return Actor.Hold.SHIELD;
        if (item instanceof TridentItem) return Actor.Hold.POLE;
        if (item instanceof MaceItem) return Actor.Hold.MACE;
        if (item instanceof SwordItem || stack.canPerformAction(ItemAbilities.SWORD_SWEEP)) return Actor.Hold.BLADE;
        if (stack.canPerformAction(ItemAbilities.AXE_DIG)) return Actor.Hold.AXE;
        if (stack.canPerformAction(ItemAbilities.PICKAXE_DIG)) return Actor.Hold.PICK;
        if (stack.canPerformAction(ItemAbilities.SHOVEL_DIG)) return Actor.Hold.SHOVEL;
        if (stack.canPerformAction(ItemAbilities.HOE_DIG)) return Actor.Hold.HOE;
        return Actor.Hold.ITEM;
    }
}
