package rpg.medievalrpg.special;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.horse.AbstractHorse;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.skill.SkillService;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Map;
import java.util.WeakHashMap;

/** The companion of a beast master: who it is, how it grows and where it is. */
final class Beasts {
    private static final int RECOVERY = 60 * 20;
    private static final double GUARDS = 20;
    /** Those that walk beside their masters now. */
    private static final Map<ServerPlayer, Minion> OUT = new WeakHashMap<>();
    private static boolean sharing;

    private Beasts() {}

    static Bond bond(ServerPlayer player) {
        return player.getData(ModAttachments.BOND);
    }

    private static void keep(ServerPlayer player, Bond bond) {
        player.setData(ModAttachments.BOND, bond);
    }

    @Nullable
    static Minion of(ServerPlayer player) {
        var beast = OUT.get(player);
        return beast != null && beast.isAlive() && !beast.isRemoved() && beast.level() == player.level() ? beast : null;
    }

    /** The one a master who has not bonded yet is born with. */
    private static Species first(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).character().map(CharacterIdentity::race).map(ResourceLocation::getPath).filter("lizardman"::equals).isPresent() ? Species.SALAMANDER : Species.WOLF;
    }

    /** Calls the beast, bonds with the wild animal they look at, or sends the beast to rest if they crouch. */
    static boolean call(ServerPlayer player) {
        var wild = SpecialSkills.nearlyLooked(player, 6, target -> Species.of(target.getType()) != null && !(target instanceof TamableAnimal tame && tame.isTame())
                && !(target instanceof AbstractHorse) && !target.hasCustomName() && !target.isPassenger() && !target.isVehicle());
        var bond = bond(player);
        if (wild != null && bond.back() <= player.serverLevel().getGameTime()) {
            var species = Species.of(wild.getType());
            var before = of(player);
            if (before != null) before.crumble();
            keep(player, bond.with(species));
            player.serverLevel().sendParticles(ParticleTypes.HEART, wild.getX(), wild.getY(1), wild.getZ(), 10, 0.4, 0.3, 0.4, 0);
            var beast = appear(player);
            if (beast != null) beast.moveTo(wild.getX(), wild.getY(), wild.getZ(), wild.getYRot(), 0);
            wild.discard();
            player.displayClientMessage(Component.translatable("beast.medievalrpg.bonded", name(bond(player))), true);
            return true;
        }
        var out = of(player);
        if (out != null && player.isShiftKeyDown()) {
            keep(player, bond.state(out.getHealth() / out.getMaxHealth(), 0, false));
            out.crumble();
            player.displayClientMessage(Component.translatable("beast.medievalrpg.rests", name(bond)), true);
            return true;
        }
        long now = player.serverLevel().getGameTime();
        if (bond.back() > now) {
            player.displayClientMessage(Component.translatable("beast.medievalrpg.recovering", name(bond), (bond.back() - now) / 20 + 1), true);
            return false;
        }
        if (bond.species().isEmpty()) keep(player, bond.with(first(player)));
        else keep(player, bond.state(bond.health(), 0, true));
        if (out != null) out.come(player);
        else if (appear(player) == null) return false;
        player.level().playSound(null, player.blockPosition(), SoundEvents.WOLF_HOWL, player.getSoundSource(), 0.7F, 1.1F);
        return true;
    }

    /** Puts the beast beside its master. */
    @Nullable
    private static Minion appear(ServerPlayer player) {
        var bond = bond(player);
        if (bond.species().isEmpty()) return null;
        var species = bond.species().get();
        var beast = new Minion(Specials.MINION.get(), player.level());
        shape(player, beast, bond);
        beast.setHealth(Math.max(1, beast.getMaxHealth() * bond.health()));
        beast.setPos(player.position());
        beast.come(player);
        if (bond.names().containsKey(species)) beast.setCustomName(Component.literal(bond.names().get(species)));
        player.level().addFreshEntity(beast);
        OUT.put(player, beast);
        return beast;
    }

    /** Its size and strength at the level it has. */
    private static void shape(ServerPlayer player, Minion beast, Bond bond) {
        var species = bond.species().orElseThrow();
        int level = bond.level();
        beast.level = level;
        beast.species = species;
        beast.become(player, Minion.Kind.BEAST, form(species), species.health * (1 + 0.09 * (level - 1)), species.damage * (1 + 0.08 * (level - 1)), species.speed,
                species.scale * (0.9F + 0.015F * level), -1);
    }

    private static CompoundTag form(Species species) {
        var form = new CompoundTag();
        form.putString("id", net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(species.type).toString());
        // A hoglin or a goat of the calm kind, and never a young one.
        form.putInt("Age", 0);
        return form;
    }

    static Component name(Bond bond) {
        return bond.species().map(species -> bond.names().containsKey(species) ? Component.literal(bond.names().get(species)) : (Component) species(species))
                .orElse(Component.translatable("beast.medievalrpg.beast"));
    }

    static Component species(Species species) {
        return Component.translatable("beast.medievalrpg.species." + species.getSerializedName());
    }

    /** Spirits in the shape of the beast; without one, in that of the first it would have. */
    static boolean pack(ServerPlayer player, int count, int life, double stronger) {
        var bond = bond(player);
        var species = bond.species().orElse(first(player));
        double grown = 1 + 0.07 * (bond.level() - 1);
        for (int i = 0; i < count; i++) {
            var spirit = new Minion(Specials.MINION.get(), player.level());
            spirit.species = species;
            spirit.become(player, Minion.Kind.SPIRIT, form(species), species.health * 0.7 * grown, species.damage * 0.8 * grown * (1 + stronger), species.speed * 1.1, species.scale, life);
            spirit.setPos(player.position());
            spirit.come(player);
            player.level().addFreshEntity(spirit);
            player.serverLevel().sendParticles(ParticleTypes.SOUL, spirit.getX(), spirit.getY(0.5), spirit.getZ(), 20, 0.4, 0.5, 0.4, 0.03);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.WOLF_HOWL, player.getSoundSource(), 1, 0.7F);
        return true;
    }

    // ---- living with it

    /** Food heals it, a name tag names it and an empty hand asks how it is. */
    static void tend(ServerPlayer player, Minion beast, ItemStack held) {
        if (held.is(Items.NAME_TAG) && held.has(DataComponents.CUSTOM_NAME)) {
            var name = held.getHoverName().getString();
            keep(player, bond(player).named(name));
            beast.setCustomName(Component.literal(name));
            held.consume(1, player);
            return;
        }
        var food = held.get(DataComponents.FOOD);
        if (food != null && beast.getHealth() < beast.getMaxHealth()) {
            beast.heal(food.nutrition());
            held.consume(1, player);
            beast.playSound(SoundEvents.GENERIC_EAT, 0.8F, 1);
            player.serverLevel().sendParticles(ParticleTypes.HEART, beast.getX(), beast.getY(1), beast.getZ(), 3, 0.3, 0.2, 0.3, 0);
        }
        var bond = bond(player);
        int level = bond.level();
        player.displayClientMessage(Component.translatable("beast.medievalrpg.state", name(bond), level, Math.round(beast.getHealth()), Math.round(beast.getMaxHealth()),
                level >= Bond.MAX_LEVEL ? Component.translatable("beast.medievalrpg.grown") : Component.translatable("beast.medievalrpg.next", bond.experience() - Bond.start(level), Bond.start(level + 1) - Bond.start(level))), true);
    }

    static void fell(ServerPlayer player, Minion beast) {
        if (OUT.get(player) != beast) return;
        OUT.remove(player);
        keep(player, bond(player).state(0.5F, player.serverLevel().getGameTime() + RECOVERY, false));
        player.displayClientMessage(Component.translatable("beast.medievalrpg.fell", name(bond(player)), RECOVERY / 20).withStyle(ChatFormatting.RED), false);
    }

    /** It learns from what its master and itself bring down, if it was there. */
    static void learn(ServerPlayer player, LivingEntity victim) {
        var beast = of(player);
        if (beast == null || beast.distanceToSqr(victim) > 32 * 32) return;
        var bond = bond(player);
        int before = bond.level();
        double worth = Math.max(1, victim.getMaxHealth() / 5) * (1 + SkillService.bonus(player, "beast_xp"));
        var next = bond.taught((int) Math.min(60, Math.floor(worth + player.getRandom().nextDouble())));
        keep(player, next);
        if (next.level() == before) return;
        float share = beast.getHealth() / beast.getMaxHealth();
        shape(player, beast, next);
        beast.setHealth(Math.max(1, beast.getMaxHealth() * share));
        player.sendSystemMessage(Component.translatable("beast.medievalrpg.level", name(next), next.level()).withStyle(ChatFormatting.GOLD));
        for (int i = 0; i < Bond.TRICKS.length; i++) {
            if (before < Bond.TRICKS[i] && next.level() >= Bond.TRICKS[i]) player.sendSystemMessage(Component.translatable("beast.medievalrpg.trick." + (i + 1), name(next)).withStyle(ChatFormatting.YELLOW));
        }
        player.serverLevel().sendParticles(ParticleTypes.HAPPY_VILLAGER, beast.getX(), beast.getY(0.6), beast.getZ(), 20, 0.5, 0.5, 0.5, 0);
        beast.playSound(SoundEvents.PLAYER_LEVELUP, 0.7F, 1.3F);
    }

    /** The part of a blow to its master that the beast takes instead. */
    static float guard(ServerPlayer player, float amount) {
        double share = SkillService.bonus(player, "beast_guard");
        var beast = share <= 0 || sharing ? null : of(player);
        if (beast == null || beast.distanceToSqr(player) > GUARDS * GUARDS) return amount;
        float taken = (float) (amount * share);
        sharing = true;
        try {
            // It takes its part of every blow, also of one right after another; what it does not take is of its master.
            beast.invulnerableTime = 0;
            if (!beast.hurt(player.damageSources().generic(), taken)) return amount;
        } finally {
            sharing = false;
        }
        return amount - taken;
    }

    /** Every second: it is beside its master wherever they go, for as long as they are what they are. */
    static void tick(ServerPlayer player, boolean master) {
        var beast = OUT.get(player);
        if (!master || !player.isAlive() || player.isSpectator()) {
            if (beast != null) stash(player);
            return;
        }
        var bond = bond(player);
        if (beast != null && of(player) == null) {
            OUT.remove(player);
            if (beast.isDeadOrDying()) return;
            beast.discard();
        }
        if (bond.out() && of(player) == null && bond.back() <= player.serverLevel().getGameTime()) appear(player);
        beast = of(player);
        if (beast != null && Math.abs(bond.health() - beast.getHealth() / beast.getMaxHealth()) > 0.02) keep(player, bond.state(beast.getHealth() / beast.getMaxHealth(), 0, true));
    }

    /** Takes it out of the world, but remembers that it was there. */
    static void stash(ServerPlayer player) {
        var beast = OUT.remove(player);
        if (beast == null || beast.isRemoved() || beast.isDeadOrDying()) return;
        keep(player, bond(player).state(beast.getHealth() / beast.getMaxHealth(), 0, true));
        beast.discard();
    }
}
