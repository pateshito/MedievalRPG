package rpg.medievalrpg.dragon;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.entity.PartEntity;

/** A piece of a wild dragon that sticks out of its body, so that its head and its tail can be struck too. */
public final class DragonPart extends PartEntity<Dragon> {
    /** How far ahead of the middle of the dragon and how high it is in the last stage, and how much more a blow there hurts. */
    final double ahead, high;
    /** The same while it sleeps: ahead, up and to its right. */
    final net.minecraft.world.phys.Vec3 curled;
    private final float times;
    private final EntityDimensions size;

    DragonPart(Dragon dragon, double ahead, double high, net.minecraft.world.phys.Vec3 curled, float size, float times) {
        super(dragon);
        this.ahead = ahead;
        this.high = high;
        this.curled = curled;
        this.times = times;
        this.size = EntityDimensions.scalable(size, size);
        refreshDimensions();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}

    @Override
    public boolean isPickable() {
        return !getParent().isRemoved();
    }

    @Override
    public boolean hurt(DamageSource source, float amount) {
        return !isInvulnerableTo(source) && getParent().hurt(source, amount * times);
    }

    @Override
    public InteractionResult interact(Player player, InteractionHand hand) {
        return getParent().interact(player, hand);
    }

    @Override
    public boolean is(Entity other) {
        return this == other || getParent() == other;
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return size.scale(DragonStage.part(getParent().stage()));
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }
}
