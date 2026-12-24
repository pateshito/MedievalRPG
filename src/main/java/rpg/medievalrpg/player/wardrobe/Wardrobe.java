package rpg.medievalrpg.player.wardrobe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.hunter.GearState;
import rpg.medievalrpg.hunter.HunterGear;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.Prey;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.BossWeapon;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.UnaryOperator;

/**
 * The looks a player has unlocked by wearing armour and holding weapons, what they show now and the outfits they saved. A
 * look is named after its item, with the monster after a # for hunter gear with an essence, or "boss:" and its own name
 * for the weapon of a boss. Nothing here changes how much an armour protects or how hard a weapon hits.
 */
public record Wardrobe(Set<String> unlocked, Outfit worn, List<Saved> saved) {
    /** An outfit the player gave a name to. */
    public record Saved(String name, Outfit outfit) {
        static final Codec<Saved> CODEC = RecordCodecBuilder.create(instance -> instance.group(
                Codec.STRING.fieldOf("name").forGetter(Saved::name), Outfit.MAP_CODEC.forGetter(Saved::outfit)).apply(instance, Saved::new));
    }

    public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    public static final int MOST_SAVED = 6, LONGEST_NAME = 24;
    private static final String BOSS = "boss:";
    public static final Wardrobe EMPTY = new Wardrobe(Set.of(), Outfit.CLASS_CLOTHES, List.of());
    public static final Codec<Wardrobe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().optionalFieldOf("unlocked", List.of()).forGetter(wardrobe -> List.copyOf(wardrobe.unlocked)),
            Outfit.MAP_CODEC.forGetter(Wardrobe::worn),
            Saved.CODEC.listOf().optionalFieldOf("saved", List.of()).forGetter(Wardrobe::saved)
    ).apply(instance, (unlocked, worn, saved) -> new Wardrobe(new LinkedHashSet<>(unlocked), worn, saved)));

    public Wardrobe {
        unlocked = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(unlocked));
        saved = List.copyOf(saved);
    }

    /** The name of the look of {@code stack}, if it has one. */
    public static Optional<String> key(ItemStack stack) {
        if (Part.of(stack) == null) return Optional.empty();
        var boss = BossWeapon.of(stack);
        if (boss != null) return Optional.of(BOSS + boss.id());
        String name = BuiltInRegistries.ITEM.getKey(stack.getItem()).toString();
        var essences = HunterGear.of(stack).essences();
        return Optional.of(essences.isEmpty() ? name : name + "#" + essences.getFirst().getSerializedName());
    }

    /** The armour a look comes from, or nothing if it is of a weapon or its mod is no longer there. */
    public static Optional<ArmorItem> item(String key) {
        return stack(key).getItem() instanceof ArmorItem armor && Part.of(armor.getEquipmentSlot()) != null ? Optional.of(armor) : Optional.empty();
    }

    /** The monster whose essence a look shows. */
    public static Optional<Prey> prey(String key) {
        int end = key.indexOf('#');
        if (end < 0) return Optional.empty();
        for (var prey : Prey.values()) if (prey.getSerializedName().equals(key.substring(end + 1))) return Optional.of(prey);
        return Optional.empty();
    }

    /** The thing a look comes from, for its picture and its name; empty if it is no longer there. */
    public static ItemStack stack(String key) {
        if (key.startsWith(BOSS)) {
            for (var weapon : BossWeapon.values()) if (key.equals(BOSS + weapon.id())) return weapon.bare();
            return ItemStack.EMPTY;
        }
        int end = key.indexOf('#');
        var id = ResourceLocation.tryParse(end < 0 ? key : key.substring(0, end));
        if (id == null || !BuiltInRegistries.ITEM.containsKey(id)) return ItemStack.EMPTY;
        var stack = new ItemStack(BuiltInRegistries.ITEM.get(id));
        prey(key).ifPresent(prey -> stack.set(HunterItems.GEAR.get(), new GearState(List.of(), List.of(prey))));
        return stack;
    }

    /** Where a look goes, or null if it is no longer there. */
    @Nullable
    public static Part part(String key) {
        return Part.of(stack(key));
    }

    /** All that can be unlocked for {@code part}: what this player has first, and then the rest. */
    public List<String> catalogue(Part part) {
        var all = new ArrayList<String>();
        for (var key : unlocked) if (part(key) == part) all.add(key);
        for (var item : BuiltInRegistries.ITEM) {
            String key = BuiltInRegistries.ITEM.getKey(item).toString();
            if (Part.of(new ItemStack(item)) == part && !all.contains(key)) all.add(key);
        }
        for (var weapon : BossWeapon.values()) {
            String key = BOSS + weapon.id();
            if (Part.of(weapon.bare()) == part && !all.contains(key)) all.add(key);
        }
        return all;
    }

    /** The look chosen for {@code part}, or an empty text for the clothes of the class or the weapon as it is. */
    public String shown(Part part) {
        return worn.look(part);
    }

    public Wardrobe unlock(String key) {
        if (unlocked.contains(key)) return this;
        var more = new LinkedHashSet<>(unlocked);
        more.add(key);
        return new Wardrobe(more, worn, saved);
    }

    public Wardrobe wear(Outfit outfit) {
        return new Wardrobe(unlocked, outfit, saved);
    }

    /** With {@code key} on {@code part}, or nothing if it is empty. The same if it is not one of theirs. */
    public Wardrobe choose(Part part, String key) {
        if (key.equals(shown(part)) || !key.isEmpty() && (!unlocked.contains(key) || part(key) != part)) return this;
        return wear(worn.with(part, key));
    }

    /** Keeps what is worn under {@code name}, in place of the outfit that had it. The same if there is no room or no name. */
    public Wardrobe save(String name) {
        String clean = StringUtil.filterText(name).strip();
        if (clean.length() > LONGEST_NAME) clean = clean.substring(0, LONGEST_NAME).strip();
        if (clean.isEmpty()) return this;
        var now = new ArrayList<>(saved);
        for (int i = 0; i < now.size(); i++) {
            if (!now.get(i).name.equals(clean)) continue;
            now.set(i, new Saved(clean, worn));
            return new Wardrobe(unlocked, worn, now);
        }
        if (now.size() >= MOST_SAVED) return this;
        now.add(new Saved(clean, worn));
        return new Wardrobe(unlocked, worn, now);
    }

    public Wardrobe forget(int index) {
        if (index < 0 || index >= saved.size()) return this;
        var now = new ArrayList<>(saved);
        now.remove(index);
        return new Wardrobe(unlocked, worn, now);
    }

    public Wardrobe wearSaved(int index) {
        return index < 0 || index >= saved.size() ? this : wear(saved.get(index).outfit);
    }

    /** Whoever wears an armour, even if its look is not shown, or takes a weapon in their hand may show it from then on. */
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) return;
        var part = Part.of(event.getTo());
        if (part == null || (part.weapon() ? EquipmentSlot.MAINHAND : part.slot()) != event.getSlot()) return;
        var key = key(event.getTo()).orElseThrow();
        if (change(player, wardrobe -> wardrobe.unlock(key))) {
            player.displayClientMessage(Component.translatable("wardrobe.medievalrpg.unlocked", event.getTo().getHoverName(),
                    Component.keybind("key.medievalrpg.appearance")), true);
        }
    }

    /** Looks nobody finds on an armour of their own: a prize. */
    public static void award(ServerPlayer player, List<? extends Item> items) {
        change(player, wardrobe -> {
            for (var item : items) wardrobe = wardrobe.unlock(BuiltInRegistries.ITEM.getKey(item).toString());
            return wardrobe;
        });
    }

    /** Changes the wardrobe of {@code player} and tells everybody if they look different; false if it stays the same. */
    public static boolean change(ServerPlayer player, UnaryOperator<Wardrobe> change) {
        var before = player.getData(ModAttachments.WARDROBE);
        var after = change.apply(before);
        if (after.equals(before)) return false;
        player.setData(ModAttachments.WARDROBE, after);
        if (!after.worn.equals(before.worn)) RaceLooks.broadcast(player);
        return true;
    }

    /** {@code look} in the hand of somebody who holds {@code real}: it shines if the real one does. */
    public static ItemStack disguise(String look, boolean shines) {
        var stack = stack(look);
        if (!stack.isEmpty()) stack.set(DataComponents.ENCHANTMENT_GLINT_OVERRIDE, shines);
        return stack;
    }
}
