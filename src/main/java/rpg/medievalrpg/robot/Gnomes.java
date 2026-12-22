package rpg.medievalrpg.robot;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;

/** What sets gnomes apart: weapons are of no use to them, and they build and ride steam robots. */
public final class Gnomes {
    public static final ResourceLocation RACE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "gnome");
    /** What is left of the damage of a weapon in the hands of a gnome. */
    public static final float WEAPON_DAMAGE = 0.2F;
    /** Chance for an engineer to find scrap on an enemy, before the skill. */
    private static final double SCRAP_CHANCE = 0.2;

    private Gnomes() {}

    public static boolean is(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).character().filter(character -> character.race().equals(RACE)).isPresent();
    }

    /** The robot takes what was meant for its rider. */
    static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof ServerPlayer rider && rider.getVehicle() instanceof SteamRobot robot && takes(event.getSource())) {
            event.setCanceled(true);
            rider.clearFire();
            robot.hurt(event.getSource(), event.getAmount());
        }
    }

    /** Hunger, drowning and poison are the rider's own. */
    private static boolean takes(DamageSource source) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY) || source.is(DamageTypes.STARVE) || source.is(DamageTypeTags.IS_DROWNING)) return false;
        return source.getDirectEntity() != null || !source.is(DamageTypes.MAGIC) && !source.is(DamageTypes.WITHER);
    }

    /** After every bonus: a sword or a bow in the hands of a gnome does next to nothing. */
    static void onWeapon(LivingIncomingDamageEvent event) {
        var source = event.getSource();
        if (!(source.getEntity() instanceof ServerPlayer gnome) || event.getEntity() == gnome || !is(gnome)) return;
        boolean melee = source.getDirectEntity() == gnome && source.is(DamageTypes.PLAYER_ATTACK);
        if (melee || source.getDirectEntity() instanceof AbstractArrow) event.setAmount(event.getAmount() * WEAPON_DAMAGE);
    }

    /** Engineers find scrap on what they defeat. */
    static void onKill(LivingDeathEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer
                || !(event.getEntity() instanceof Enemy) || !is(player)) return;
        if (player.getRandom().nextDouble() < SCRAP_CHANCE + SkillService.bonus(player, "scrap_find")) {
            event.getEntity().spawnAtLocation(new ItemStack(Robots.SCRAP.get(), 1 + player.getRandom().nextInt(2)));
        }
    }

    /** What a gnome sets out with, once: enough to put its first robot together and light it. */
    public static List<ItemStack> kit() {
        return List.of(new ItemStack(Robots.FRAME.get()), new ItemStack(Robots.WRENCH.get()), new ItemStack(Robots.SCRAP.get(), 16),
                new ItemStack(Items.COAL, 12), new ItemStack(Robots.item(RobotModule.IRON_FIST)));
    }

    static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 7 || player instanceof FakePlayer
                || player.isSpectator() || !player.isAlive() || player.getData(ModAttachments.ROBOT_KIT) || !is(player)) return;
        player.setData(ModAttachments.ROBOT_KIT, true);
        for (var stack : kit()) player.getInventory().placeItemBackInInventory(stack);
        player.sendSystemMessage(Component.translatable("robot.medievalrpg.kit"));
    }
}
