package rpg.medievalrpg.arsenal;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.entity.PartEntity;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.ProfileSnapshot;
import rpg.medievalrpg.special.Later;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * The blows of the weapons. A player asks for one, the weapon takes its time to come down and only then, wherever they look, it reaches
 * all it goes through: the one aimed at whole, and the enemies around with what is left. The server decides whom.
 */
public final class Strikes {
    /** How far to the sides, above and below the eyes a blow reaches out of its own way, in blocks. */
    private static final double SIDE = .55, OVER = .7, UNDER = 1.1, HEIGHT = 65;
    /** Ticks a blow may be asked for too early, for the delays of the network. */
    private static final int EARLY = 4;

    /** The blow on its way of each one. */
    private static final Map<ServerPlayer, Object> COMING = new WeakHashMap<>();
    /** Whose blow is landing right now, with which hand and with how much of its strength. */
    @Nullable
    private static Player striker;
    private static boolean other, passing;
    private static double share = 1;

    private Strikes() {}

    // ---- what is sent

    /** Client to server: the blow number {@code step} of those given in a row. */
    public record Ask(int step) implements CustomPacketPayload {
        static final Type<Ask> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "strike"));
        static final StreamCodec<ByteBuf, Ask> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Ask::step, Ask::new);

        @Override
        public Type<Ask> type() {
            return TYPE;
        }
    }

    /** Server to those who see it: somebody strikes, and it lands in {@code ticks}. */
    public record Shown(int who, int way, boolean other, int ticks) implements CustomPacketPayload {
        static final Type<Shown> TYPE = new Type<>(ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "strike_shown"));
        static final StreamCodec<ByteBuf, Shown> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Shown::who, ByteBufCodecs.VAR_INT, Shown::way,
                ByteBufCodecs.BOOL, Shown::other, ByteBufCodecs.VAR_INT, Shown::ticks, Shown::new);

        @Override
        public Type<Shown> type() {
            return TYPE;
        }
    }

    /** What the client does with the blows of others. */
    public static Consumer<Shown> show = shown -> {};

    public static void register(RegisterPayloadHandlersEvent event) {
        var registrar = event.registrar(ProfileSnapshot.PROTOCOL);
        registrar.playToServer(Ask.TYPE, Ask.CODEC, (packet, context) -> {
            if (context.player() instanceof ServerPlayer player) begin(player, packet.step());
        });
        registrar.playToClient(Shown.TYPE, Shown.CODEC, (packet, context) -> show.accept(packet));
    }

    // ---- the blow

    /** Somebody with a weapon for one hand in each strikes with one and then with the other. */
    public static boolean takeTurns(Player player) {
        return single(player.getMainHandItem()) && single(player.getOffhandItem());
    }

    private static boolean single(ItemStack stack) {
        var kind = Armed.kind(stack);
        return Style.of(stack) != null && (kind == null || !kind.twoHanded);
    }

    /** Whether the blow landing right now is that of the other hand of {@code player}. */
    public static boolean other(Player player) {
        return striker == player && other;
    }

    /** Whether a blow of {@code player} is landing right now. */
    public static boolean landing(Player player) {
        return striker == player;
    }

    /** How much of the blow landing right now is for the one it reaches, from 0 to 1. */
    static double share(Player player) {
        return striker == player ? share : 1;
    }

    /** Whether the blow landing right now is not for the one aimed at but for those around. */
    static boolean passing(Player player) {
        return striker == player && passing;
    }

    /** Starts the blow number {@code step} of a player; false if they cannot give it. */
    public static boolean begin(ServerPlayer player, int step) {
        var weapon = player.getMainHandItem();
        var style = Style.of(weapon);
        float wait = player.getCurrentItemAttackStrengthDelay();
        if (style == null || !player.isAlive() || player.isSpectator() || player.isUsingItem() || player.getAttackStrengthScale(0) * wait < wait - EARLY) return false;
        boolean turns = takeTurns(player), second = turns && step % 2 != 0;
        var way = (second ? Style.of(player.getOffhandItem()) : style).way(step, turns);
        int ticks = Style.lands(player);
        player.resetAttackStrengthTicker();
        PacketDistributor.sendToPlayersTrackingEntity(player, new Shown(player.getId(), way.ordinal(), second, ticks));
        player.swing(second ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND, false);
        var blow = new Object();
        COMING.put(player, blow);
        int[] left = {ticks};
        Later.add(() -> {
            // Something else in the hand, or another blow, and this one is lost.
            if (COMING.get(player) != blow || !player.isAlive() || player.hasDisconnected() || !ItemStack.isSameItem(player.getMainHandItem(), weapon)) return false;
            if (--left[0] == Math.min(2, ticks - 1)) whoosh(player, wait);
            if (left[0] > 0) return true;
            COMING.remove(player);
            if (second) withOther(player, () -> land(player, way, true));
            else land(player, way, false);
            return false;
        });
        return true;
    }

    /** The heavier, the deeper. */
    private static void whoosh(ServerPlayer player, float wait) {
        float heavy = Mth.clamp((wait - 9) / 16, 0, 1);
        Fighting.sound(player, SoundEvents.PLAYER_ATTACK_SWEEP, .45F + .3F * heavy, 1.45F - .85F * heavy);
    }

    private static void land(ServerPlayer player, Style.Way way, boolean second) {
        var style = Style.of(player.getMainHandItem());
        if (style == null) return;
        var caught = caught(player, style, way);
        double ratio = Mth.clamp(player.getAttributeValue(Attributes.SWEEPING_DAMAGE_RATIO), 0, 1), rest = Mth.lerp(ratio, style.others(), 1);
        striker = player;
        other = second;
        try {
            for (int i = 0; i < caught.size(); i++) {
                passing = i > 0;
                share = passing ? rest : 1;
                if (caught.get(i).isAlive()) player.attack(caught.get(i));
            }
        } finally {
            striker = null;
            other = passing = false;
            share = 1;
        }
        if (caught.size() > 1 && way.level()) player.sweepAttack();
    }

    /** With what the other hand holds in the strong one, as whatever looks at a blow expects, and back again. */
    private static void withOther(ServerPlayer player, Runnable what) {
        exchange(player);
        try {
            what.run();
        } finally {
            exchange(player);
        }
    }

    private static void exchange(ServerPlayer player) {
        var bag = player.getInventory();
        var main = player.getMainHandItem();
        var off = player.getOffhandItem();
        main.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            var value = player.getAttribute(attribute);
            if (value != null) value.removeModifier(modifier.id());
        });
        bag.items.set(bag.selected, off);
        bag.offhand.set(0, main);
        off.forEachModifier(EquipmentSlot.MAINHAND, (attribute, modifier) -> {
            var value = player.getAttribute(attribute);
            if (value != null) value.addOrUpdateTransientModifier(modifier);
        });
    }

    // ---- whom it reaches

    /** First the one aimed at, whoever it is, or else the enemy nearest to the middle; then the other enemies. */
    static List<Entity> caught(ServerPlayer player, Style style, Style.Way way) {
        var aimed = aimed(player);
        var all = new ArrayList<Entity>();
        if (aimed != null) all.add(aimed);
        var look = player.getLookAngle();
        var eyes = player.getEyePosition();
        around(player, style, way, target -> Fighting.enemy(player, target)).stream()
                .sorted(Comparator.comparingDouble(target -> -target.getBoundingBox().getCenter().subtract(eyes).normalize().dot(look)))
                .filter(target -> target != whole(aimed)).forEach(all::add);
        return all;
    }

    /** All those {@code whom} says that a blow would go through. */
    public static List<LivingEntity> around(Player player, Style style, Style.Way way, Predicate<LivingEntity> whom) {
        double reach = player.entityInteractionRange();
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(reach + 1), target -> target != player && target.isAlive() && !target.isSpectator()
                && target.getRootVehicle() != player.getRootVehicle() && whom.test(target) && reaches(player, target.getBoundingBox(), reach, style, way) && player.hasLineOfSight(target));
    }

    /** What is under the crosshair, near enough. */
    @Nullable
    private static Entity aimed(Player player) {
        double reach = player.entityInteractionRange();
        var eyes = player.getEyePosition();
        var end = eyes.add(player.getLookAngle().scale(reach));
        var wall = player.level().clip(new ClipContext(eyes, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        if (wall.getType() != HitResult.Type.MISS) end = wall.getLocation();
        var hit = ProjectileUtil.getEntityHitResult(player, eyes, end, player.getBoundingBox().expandTowards(player.getLookAngle().scale(reach)).inflate(1),
                target -> !target.isSpectator() && target.isPickable() && target.isAttackable(), reach * reach);
        return hit == null ? null : hit.getEntity();
    }

    @Nullable
    private static Entity whole(@Nullable Entity target) {
        return target instanceof PartEntity<?> part ? part.getParent() : target;
    }

    /** Whether some of {@code body} is in the way of the blow, looking at points all over it. */
    static boolean reaches(Player player, AABB body, double reach, Style style, Style.Way way) {
        var eyes = player.getEyePosition();
        var ahead = player.getLookAngle();
        var right = Vec3.directionFromRotation(0, player.getYRot() + 90);
        var up = right.cross(ahead);
        for (int i = 0; i <= 4; i++) for (int j = 0; j <= 8; j++) for (int k = 0; k <= 4; k++) {
            var at = new Vec3(Mth.lerp(i / 4D, body.minX, body.maxX), Mth.lerp(j / 8D, body.minY, body.maxY), Mth.lerp(k / 4D, body.minZ, body.maxZ)).subtract(eyes);
            if (at.lengthSqr() > reach * reach) continue;
            double x = at.dot(right), y = at.dot(up), z = at.dot(ahead);
            boolean in = switch (way) {
                case ACROSS, BACK -> y < OVER && y > -UNDER && Math.abs(Math.toDegrees(Mth.atan2(x, z))) <= style.angle() / 2;
                case DOWN -> Math.abs(x) < SIDE && Math.abs(Math.toDegrees(Mth.atan2(y, z))) <= HEIGHT;
                case POINT -> z > 0 && Math.abs(x) < SIDE && Math.abs(y) < SIDE;
            };
            if (in) return true;
        }
        return false;
    }
}
