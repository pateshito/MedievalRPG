package rpg.medievalrpg.arsenal;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import rpg.medievalrpg.Medievalrpg;

/** What weapons leave on whoever they hit: a wound, cracked armour or a ringing head. */
final class Affliction extends MobEffect {
    private static final int DROPS = 15;
    private final boolean bleeds;

    private Affliction(int color, boolean bleeds) {
        super(MobEffectCategory.HARMFUL, color);
        this.bleeds = bleeds;
    }

    static MobEffect bleeding() {
        return new Affliction(0xA01818, true);
    }

    static MobEffect cracked() {
        return new Affliction(0x8A8F98, false).addAttributeModifier(Attributes.ARMOR, id("cracked"), -0.2, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    static MobEffect stunned() {
        return new Affliction(0xE8D25A, false).addAttributeModifier(Attributes.MOVEMENT_SPEED, id("stunned"), -0.5, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    @Override
    public boolean shouldApplyEffectTickThisTick(int duration, int level) {
        return bleeds && duration % DROPS == 0;
    }

    @Override
    public boolean applyEffectTick(LivingEntity who, int level) {
        if (bleeds && !who.level().isClientSide()) Fighting.drop(who, level);
        return true;
    }
}
