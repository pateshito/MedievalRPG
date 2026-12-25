package rpg.medievalrpg.village;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

/**
 * El nombre de cada pueblo del mundo, guardado la primera vez que alguien llega a él para que no cambie. Un pueblo nuevo
 * nunca recibe el nombre de otro: se sortea con la semilla del mundo y la clave del pueblo hasta dar con uno libre.
 */
final class VillageNameData extends SavedData {
    private static final Factory<VillageNameData> FACTORY = new Factory<>(VillageNameData::new, VillageNameData::load);
    static final int MAX_DRAWS = 64;
    private final Map<String, String> names = new LinkedHashMap<>();
    private final Set<String> taken = new HashSet<>();

    VillageNameData() {}

    static VillageNameData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FACTORY, "medievalrpg_village_names");
    }

    /** El nombre del pueblo {@code key}; lo inventa y lo guarda si aún no tenía. */
    String nameFor(String key, long worldSeed, VillageNames source) {
        var known = names.get(key);
        if (known != null) return known;
        var random = RandomSource.create(worldSeed ^ (key.hashCode() * 0x9E3779B97F4A7C15L));
        String name = null;
        for (int i = 0; i < MAX_DRAWS && name == null; i++) {
            String candidate = source.draw(random);
            if (!taken.contains(candidate)) name = candidate;
        }
        if (name == null) {
            String base = source.draw(random);
            int number = 2;
            while (taken.contains(base + " " + roman(number))) number++;
            name = base + " " + roman(number);
        }
        names.put(key, name);
        taken.add(name);
        setDirty();
        return name;
    }

    /** A village of a player has the name they give it. */
    void rename(String key, String name) {
        names.put(key, name);
        setDirty();
    }

    int size() {
        return names.size();
    }

    static String roman(int number) {
        int[] values = {1000, 900, 500, 400, 100, 90, 50, 40, 10, 9, 5, 4, 1};
        String[] symbols = {"M", "CM", "D", "CD", "C", "XC", "L", "XL", "X", "IX", "V", "IV", "I"};
        var text = new StringBuilder();
        for (int i = 0; i < values.length; i++) {
            while (number >= values[i]) {
                number -= values[i];
                text.append(symbols[i]);
            }
        }
        return text.toString();
    }

    static VillageNameData load(CompoundTag tag, HolderLookup.Provider registries) {
        var data = new VillageNameData();
        var rows = tag.getCompound("names");
        for (String key : rows.getAllKeys()) {
            String name = rows.getString(key).strip();
            if (!name.isEmpty() && name.length() <= 64) {
                data.names.put(key, name);
                data.taken.add(name);
            }
        }
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        var rows = new CompoundTag();
        names.forEach(rows::putString);
        tag.put("names", rows);
        return tag;
    }
}
