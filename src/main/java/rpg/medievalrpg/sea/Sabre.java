package rpg.medievalrpg.sea;

import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.SwordItem;
import net.minecraft.world.item.Tiers;
import net.minecraft.world.item.TooltipFlag;
import rpg.medievalrpg.party.Parties;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What a captain of pirates fights with: every third blow in a row goes all around, as theirs did. */
public final class Sabre extends SwordItem {
    private static final int BLOWS = 3, SOON = 50;
    private static final Map<LivingEntity, int[]> ROW = new WeakHashMap<>();

    Sabre(Properties properties) {
        super(Tiers.DIAMOND, properties);
    }

    @Override
    public void postHurtEnemy(ItemStack stack, LivingEntity target, LivingEntity attacker) {
        super.postHurtEnemy(stack, target, attacker);
        if (!(attacker instanceof Player player) || !(attacker.level() instanceof ServerLevel level)) return;
        var row = ROW.computeIfAbsent(attacker, key -> new int[2]);
        row[0] = attacker.tickCount - row[1] > SOON || attacker.tickCount < row[1] ? 1 : row[0] + 1;
        row[1] = attacker.tickCount;
        if (row[0] < BLOWS) return;
        row[0] = 0;
        level.playSound(null, player.blockPosition(), SoundEvents.PLAYER_ATTACK_SWEEP, SoundSource.PLAYERS, 1.4F, 0.7F);
        for (int k = 0; k < 8; k++) level.sendParticles(ParticleTypes.SWEEP_ATTACK, player.getX() + Mth.cos(k * 0.785F) * 2, player.getY() + 1, player.getZ() + Mth.sin(k * 0.785F) * 2, 1, 0, 0, 0, 0);
        for (var near : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(3, 1, 3), near -> near != player && near.isAlive() && !friend(player, near))) {
            near.invulnerableTime = near == target ? 0 : near.invulnerableTime;
            if (near.hurt(level.damageSources().playerAttack(player), 8)) near.knockback(0.9, player.getX() - near.getX(), player.getZ() - near.getZ());
        }
    }

    /** Nobody who has done nothing is struck by accident. */
    private static boolean friend(Player player, LivingEntity other) {
        return other instanceof AbstractVillager || other instanceof SeaFolk || other instanceof TamableAnimal pet && pet.isTame() || player.isAlliedTo(other)
                || other instanceof ServerPlayer one && (!one.server.isPvpAllowed() || Parties.together((ServerPlayer) player, one)) || other instanceof net.minecraft.world.entity.animal.Animal;
    }

    @Override
    public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> lines, TooltipFlag flag) {
        lines.add(Component.translatable("item.medievalrpg.captain_sabre.does").withStyle(ChatFormatting.GRAY));
    }
}
