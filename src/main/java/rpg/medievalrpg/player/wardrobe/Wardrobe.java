package rpg.medievalrpg.player.wardrobe;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.event.entity.living.LivingEquipmentChangeEvent;
import rpg.medievalrpg.hunter.GearState;
import rpg.medievalrpg.hunter.HunterGear;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.Prey;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

/**
 * The looks a player has unlocked by wearing armour and the one chosen for each part of the body; a part without one shows
 * the clothes of the class. A look is named after its item, with the monster after a # for hunter armour with an essence.
 * Nothing here changes how much an armour protects.
 */
public record Wardrobe(Set<String> unlocked, Map<EquipmentSlot, String> chosen) {
    public static final Wardrobe EMPTY = new Wardrobe(Set.of(), Map.of());
    public static final List<EquipmentSlot> SLOTS = List.of(EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET);
    public static final Codec<Wardrobe> CODEC = RecordCodecBuilder.create(instance -> instance.group(
            Codec.STRING.listOf().optionalFieldOf("unlocked", List.of()).forGetter(wardrobe -> List.copyOf(wardrobe.unlocked)),
            Codec.unboundedMap(EquipmentSlot.CODEC, Codec.STRING).optionalFieldOf("chosen", Map.of()).forGetter(Wardrobe::chosen)
    ).apply(instance, (unlocked, chosen) -> new Wardrobe(new LinkedHashSet<>(unlocked), chosen)));

    public Wardrobe {
        unlocked = java.util.Collections.unmodifiableSet(new LinkedHashSet<>(unlocked));
        chosen = Map.copyOf(chosen);
    }

    /** The name of the look of {@code stack}, if it is armour a person wears. */
    public static Optional<String> key(ItemStack stack) {
        if (!(stack.getItem() instanceof ArmorItem armor) || !SLOTS.contains(armor.getEquipmentSlot())) return Optional.empty();
        String name = BuiltInRegistries.ITEM.getKey(armor).toString();
        var essences = HunterGear.of(stack).essences();
        return Optional.of(essences.isEmpty() ? name : name + "#" + essences.getFirst().getSerializedName());
    }

    /** The armour a look comes from, or nothing if its mod is no longer there. */
    public static Optional<ArmorItem> item(String key) {
        int end = key.indexOf('#');
        var id = ResourceLocation.tryParse(end < 0 ? key : key.substring(0, end));
        return id != null && BuiltInRegistries.ITEM.get(id) instanceof ArmorItem armor && SLOTS.contains(armor.getEquipmentSlot())
                ? Optional.of(armor) : Optional.empty();
    }

    /** The monster whose essence a look shows. */
    public static Optional<Prey> prey(String key) {
        int end = key.indexOf('#');
        if (end < 0) return Optional.empty();
        for (var prey : Prey.values()) if (prey.getSerializedName().equals(key.substring(end + 1))) return Optional.of(prey);
        return Optional.empty();
    }

    /** The armour of a look, for its picture and its name. */
    public static ItemStack stack(String key) {
        var stack = item(key).map(ItemStack::new).orElse(ItemStack.EMPTY);
        if (!stack.isEmpty()) prey(key).ifPresent(prey -> stack.set(HunterItems.GEAR.get(), new GearState(List.of(), List.of(prey))));
        return stack;
    }

    /** All that can be unlocked for {@code slot}: what this player has first, and then the rest that players can get. */
    public List<String> catalogue(EquipmentSlot slot, Collection<? extends Item> unreachable) {
        var all = new ArrayList<String>();
        for (var key : unlocked) if (item(key).filter(armor -> armor.getEquipmentSlot() == slot).isPresent()) all.add(key);
        for (var item : BuiltInRegistries.ITEM) {
            if (!(item instanceof ArmorItem armor) || armor.getEquipmentSlot() != slot || unreachable.contains(item)) continue;
            String key = BuiltInRegistries.ITEM.getKey(item).toString();
            if (!all.contains(key)) all.add(key);
        }
        return all;
    }

    /** The look chosen for {@code slot}, or an empty text for the clothes of the class. */
    public String shown(EquipmentSlot slot) {
        return chosen.getOrDefault(slot, "");
    }

    public Wardrobe unlock(String key) {
        if (unlocked.contains(key)) return this;
        var more = new LinkedHashSet<>(unlocked);
        more.add(key);
        return new Wardrobe(more, chosen);
    }

    /** With {@code key} on {@code slot}, or the clothes of the class if it is empty. The same if it is not one of theirs. */
    public Wardrobe choose(EquipmentSlot slot, String key) {
        if (!SLOTS.contains(slot) || key.equals(shown(slot))) return this;
        if (!key.isEmpty() && (!unlocked.contains(key) || item(key).filter(armor -> armor.getEquipmentSlot() == slot).isEmpty())) return this;
        var now = new LinkedHashMap<>(chosen);
        if (key.isEmpty()) now.remove(slot);
        else now.put(slot, key);
        return new Wardrobe(unlocked, now);
    }

    /** Whoever wears an armour, even if its look is not shown, may wear its look from then on. */
    public static void onEquipmentChange(LivingEquipmentChangeEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !SLOTS.contains(event.getSlot())) return;
        var key = key(event.getTo()).orElse(null);
        if (key == null) return;
        var wardrobe = player.getData(ModAttachments.WARDROBE);
        var after = wardrobe.unlock(key);
        if (after == wardrobe) return;
        player.setData(ModAttachments.WARDROBE, after);
        player.displayClientMessage(Component.translatable("wardrobe.medievalrpg.unlocked", event.getTo().getHoverName(),
                Component.keybind("key.medievalrpg.appearance")), true);
    }

    public static void choose(ServerPlayer player, EquipmentSlot slot, String key) {
        var wardrobe = player.getData(ModAttachments.WARDROBE);
        var after = wardrobe.choose(slot, key);
        if (after == wardrobe) return;
        player.setData(ModAttachments.WARDROBE, after);
        RaceLooks.broadcast(player);
    }
}
