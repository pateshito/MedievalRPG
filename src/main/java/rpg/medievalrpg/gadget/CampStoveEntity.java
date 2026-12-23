package rpg.medievalrpg.gadget;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

import java.util.Map;
import java.util.WeakHashMap;

/** The coal of a stove. It heals those around slowly, and only burns while there is somebody to warm. */
public final class CampStoveEntity extends BlockEntity {
    private static final double REACH = 6;
    /** Ticks between one point of health and the next. */
    private static final int HEALS = 60;
    /** Ticks a piece of coal lasts, and how many fit. */
    private static final int COAL = 900;
    private static final int MOST = 16;
    private static final int STEP = 20;
    /** When each one was last healed by any stove: more of them do not heal faster. */
    private static final Map<LivingEntity, Long> WARMED = new WeakHashMap<>();
    private int coal;
    private int burning;

    public CampStoveEntity(BlockPos pos, BlockState state) {
        super(Gadgets.STOVE_ENTITY.get(), pos, state);
    }

    public int coal() {
        return coal;
    }

    /** One more piece of coal, if it fits. */
    boolean stoke() {
        if (coal >= MOST) return false;
        coal++;
        setChanged();
        light();
        return true;
    }

    Component left() {
        return Component.translatable("gadget.medievalrpg.stove", coal, Mth.positiveCeilDiv(coal * COAL + burning, 1200));
    }

    private void light() {
        boolean lit = coal > 0 || burning > 0;
        if (level != null && getBlockState().getValue(CampStoveBlock.LIT) != lit) level.setBlockAndUpdate(worldPosition, getBlockState().setValue(CampStoveBlock.LIT, lit));
    }

    static void tick(Level level, BlockPos pos, BlockState state, CampStoveEntity stove) {
        if (!(level instanceof ServerLevel world) || !state.getValue(CampStoveBlock.LIT) || (level.getGameTime() + pos.asLong()) % STEP != 0) return;
        var near = level.getEntitiesOfClass(LivingEntity.class, new AABB(pos).inflate(REACH), CampStoveEntity::friend);
        if (near.isEmpty()) return;
        if (stove.burning <= 0 && stove.coal > 0) {
            stove.coal--;
            stove.burning += COAL;
        }
        stove.burning = Math.max(0, stove.burning - STEP);
        stove.setChanged();
        long now = level.getGameTime();
        for (var each : near) {
            if (each.getHealth() >= each.getMaxHealth() || now - WARMED.getOrDefault(each, -HEALS - 1L) < HEALS) continue;
            WARMED.put(each, now);
            each.heal(1);
            world.sendParticles(ParticleTypes.HEART, each.getX(), each.getY(1.1), each.getZ(), 1, 0.2, 0.1, 0.2, 0);
        }
        stove.light();
    }

    private static boolean friend(LivingEntity each) {
        return each.isAlive() && !each.isSpectator() && (each instanceof Player || each instanceof AbstractVillager || each instanceof TamableAnimal pet && pet.isTame());
    }

    @Override
    protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.saveAdditional(tag, registries);
        tag.putInt("Coal", coal);
        tag.putInt("Burning", burning);
    }

    @Override
    protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
        super.loadAdditional(tag, registries);
        coal = Mth.clamp(tag.getInt("Coal"), 0, MOST);
        burning = Mth.clamp(tag.getInt("Burning"), 0, COAL);
    }
}
