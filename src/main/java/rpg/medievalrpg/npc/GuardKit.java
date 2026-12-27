package rpg.medievalrpg.npc;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Make;
import rpg.medievalrpg.gadget.Gadgets;

import java.util.Locale;
import java.util.Map;
import java.util.function.Supplier;

/**
 * How the guards of each race fight. Between them they do for a village what an iron golem did: few and hard where the
 * race is big, several where it is small.
 */
enum GuardKit {
    /** Spear and shield, the measure of the rest. */
    HUMAN(2, 44, 7, 1, 20, 1.7, 0.4, () -> Arsenal.item(Kind.SPEAR, Make.IRON), Map.of(EquipmentSlot.OFFHAND, () -> Items.SHIELD, EquipmentSlot.HEAD, () -> Items.IRON_HELMET,
            EquipmentSlot.CHEST, () -> Items.CHAINMAIL_CHESTPLATE)),
    /** Archers: they stay where they see the enemy and shoot. */
    ELF(2, 32, 6, 1.1, 30, 16, 0, () -> Arsenal.item(Kind.LONGBOW, Make.IRON), Map.of(EquipmentSlot.CHEST, () -> Items.LEATHER_CHESTPLATE)),
    /** Quick and with poison on the blade. */
    DARK_ELF(2, 34, 5, 1.2, 10, 1.7, 0, () -> Arsenal.item(Kind.SCIMITAR, Make.IRON), Map.of(EquipmentSlot.LEGS, () -> Items.LEATHER_LEGGINGS)),
    /** Slow, and in iron from head to toe. */
    DWARF(2, 50, 8, 0.85, 20, 1.6, 0.4, () -> Items.IRON_AXE, Map.of(EquipmentSlot.OFFHAND, () -> Items.SHIELD, EquipmentSlot.HEAD, () -> Items.IRON_HELMET,
            EquipmentSlot.CHEST, () -> Items.IRON_CHESTPLATE, EquipmentSlot.LEGS, () -> Items.IRON_LEGGINGS, EquipmentSlot.FEET, () -> Items.IRON_BOOTS)),
    /** Heavy blows with a great axe. */
    ORC(2, 56, 11, 0.95, 30, 1.9, 0.8, () -> Arsenal.item(Kind.BATTLEAXE, Make.STEEL), Map.of(EquipmentSlot.LEGS, () -> Items.CHAINMAIL_LEGGINGS)),
    /** Runs the enemy down and keeps them at the point of a spear. */
    BEASTFOLK(2, 38, 6, 1.25, 20, 3, 0.2, () -> Arsenal.item(Kind.SPEAR, Make.BRONZE), Map.of()),
    /** Weak alone, but they come in a band. */
    GOBLIN(4, 22, 3, 1.25, 10, 1.4, 0, () -> Arsenal.item(Kind.DAGGER, Make.BRONZE), Map.of(EquipmentSlot.HEAD, () -> Items.LEATHER_HELMET)),
    /** One blow of the hammer sends anybody flying. */
    GIANT(2, 90, 15, 0.8, 40, 2.2, 1.8, () -> Arsenal.item(Kind.WARHAMMER, Make.IRON), Map.of(EquipmentSlot.CHEST, () -> Items.IRON_CHESTPLATE)),
    /** On foot, no more than a rivet gun. Their strength is the robot ({@link GuardRobots}). */
    GNOME(2, 20, 4, 1, 20, 12, 0, () -> Gadgets.RIVET_GUN.get(), Map.of(EquipmentSlot.HEAD, () -> Items.LEATHER_HELMET));

    private static final String ISSUED = "medievalrpg:guard_kit";
    private static final ResourceLocation HEALTH = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "guard_health");

    /** Guards each barracks keeps. */
    final int garrison;
    final double health;
    final float damage;
    final double speed;
    /** Ticks between two blows or shots, a multiple of ten. */
    final int interval;
    /** Blocks between the bodies at which a blow lands, or how far they shoot. */
    final double reach;
    final double knockback;
    private final Supplier<Item> weapon;
    private final Map<EquipmentSlot, Supplier<Item>> outfit;

    GuardKit(int garrison, double health, float damage, double speed, int interval, double reach, double knockback, Supplier<Item> weapon,
             Map<EquipmentSlot, Supplier<Item>> outfit) {
        this.garrison = garrison;
        this.health = health;
        this.damage = damage;
        this.speed = speed;
        this.interval = interval;
        this.reach = reach;
        this.knockback = knockback;
        this.weapon = weapon;
        this.outfit = outfit;
    }

    /** How hard a garrison is to beat, for a village that is left to itself. */
    double might() {
        return this == GNOME ? 1_200 : garrison * health * damage;
    }

    boolean shoots() {
        return this == ELF || this == GNOME;
    }

    static GuardKit of(ResourceLocation race) {
        for (var kit : values()) if (kit.name().toLowerCase(Locale.ROOT).equals(race.getPath())) return kit;
        return HUMAN;
    }

    static GuardKit of(Villager guard) {
        return MedievalVillagers.identity(guard).map(identity -> of(identity.race())).orElse(HUMAN);
    }

    /** A guard who serves no more: what they wear is theirs, the strength of the post is not. */
    static void retire(Villager guard) {
        guard.getPersistentData().remove(ISSUED);
        guard.getAttribute(Attributes.MAX_HEALTH).removeModifier(HEALTH);
    }

    /** Dresses and arms a guard the first time, also one from before each race had its own way. None of it drops. */
    void issue(Villager guard) {
        if (guard.getPersistentData().getString(ISSUED).equals(name())) {
            // Villagers empty their hand after showing somebody their wares.
            if (guard.getMainHandItem().isEmpty() && weapon != null) guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(weapon.get()));
            return;
        }
        guard.getPersistentData().putString(ISSUED, name());
        for (var slot : new EquipmentSlot[]{EquipmentSlot.MAINHAND, EquipmentSlot.OFFHAND, EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            var item = slot == EquipmentSlot.MAINHAND ? weapon : outfit.get(slot);
            guard.setItemSlot(slot, item == null ? ItemStack.EMPTY : new ItemStack(item.get()));
            guard.setDropChance(slot, 0);
        }
        guard.getAttribute(Attributes.MAX_HEALTH).addOrReplacePermanentModifier(
                new AttributeModifier(HEALTH, health - guard.getAttributeBaseValue(Attributes.MAX_HEALTH), AttributeModifier.Operation.ADD_VALUE));
        guard.setHealth(guard.getMaxHealth());
    }
}
