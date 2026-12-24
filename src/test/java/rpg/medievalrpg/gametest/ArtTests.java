package rpg.medievalrpg.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.King;
import rpg.medievalrpg.king.RegaliaItems;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.stronghold.BossWeapon;

import javax.imageio.ImageIO;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.HashMap;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/** The art of the mod is its own: skill icons, the regalia of the king and the named weapons. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class ArtTests {
    private static final String PLATFORM = "rpg_platform";

    private ArtTests() {}

    @GameTest(template = PLATFORM)
    public static void everySkillHasAnIconOfItsOwn(GameTestHelper helper) {
        var seen = new HashMap<ByteBuffer, String>();
        for (var skill : SkillCatalog.get().list()) {
            var name = skill.id().getPath();
            var bytes = read("textures/gui/skill/" + name + ".png");
            size(bytes, name, 16, 16);
            var twin = seen.put(ByteBuffer.wrap(bytes), name);
            check(twin == null, name + " has the same icon as " + twin);
        }
        helper.succeed();
    }

    /** Also a king saved when he still wore gold. */
    @GameTest(template = PLATFORM)
    public static void theKingWearsHisRegalia(GameTestHelper helper) {
        var level = helper.getLevel();
        var king = EntityType.VILLAGER.create(level);
        King.mark(king);
        king.setPos(helper.absolutePos(new BlockPos(4, 2, 4)).getCenter());
        king.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.GOLDEN_HELMET));
        level.addLegacyChunkEntities(Stream.of(king));
        var regalia = Set.copyOf(RegaliaItems.items());
        check(regalia.size() == 4, "the regalia has " + regalia.size() + " pieces");
        for (var slot : new EquipmentSlot[] {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET}) {
            check(regalia.contains(king.getItemBySlot(slot).getItem()), "the king wears " + king.getItemBySlot(slot) + " on his " + slot.getName());
        }
        check(RegaliaItems.items().stream().mapToInt(piece -> ((ArmorItem) piece).getDefense()).sum() == 7, "the regalia changes how hard the duel is");
        var chances = king.saveWithoutId(new CompoundTag()).getList("ArmorDropChances", Tag.TAG_FLOAT);
        check(chances.size() == 4, "the drop chances of the king were not saved");
        for (int i = 0; i < chances.size(); i++) check(chances.getFloat(i) == 0, "the king can drop his regalia");
        king.discard();
        for (var recipe : level.getRecipeManager().getRecipes()) {
            check(!regalia.contains(recipe.value().getResultItem(level.registryAccess()).getItem()), recipe.id() + " makes the regalia of the king");
        }
        for (var item : regalia) {
            var name = BuiltInRegistries.ITEM.getKey(item).getPath();
            size(read("textures/item/" + name + ".png"), name, 16, 16);
            for (var layer : ((ArmorItem) item).getMaterial().value().layers()) {
                for (boolean inner : new boolean[] {false, true}) size(read(layer.texture(inner).getPath()), name, 64, 32);
            }
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void namedWeaponsAreKnownByTheirName(GameTestHelper helper) {
        for (var weapon : BossWeapon.values()) {
            var stack = weapon.stack(helper.getLevel().registryAccess());
            stack.set(DataComponents.CUSTOM_NAME, Component.literal("Renamed"));
            check(BossWeapon.of(stack) == weapon, weapon + " is not known once renamed");
            check(BossWeapon.of(new ItemStack(weapon.base())) == null, "a plain item passes for " + weapon);
            size(read("textures/item/" + weapon.id() + ".png"), weapon.id(), 16, 16);
            read("models/item/" + weapon.id() + ".json");
        }
        var looks = Stream.of(BossWeapon.values()).map(weapon -> ByteBuffer.wrap(read("textures/item/" + weapon.id() + ".png"))).collect(Collectors.toSet());
        check(looks.size() == BossWeapon.values().length, "two named weapons look the same");
        helper.succeed();
    }

    private static byte[] read(String path) {
        try (var in = ArtTests.class.getResourceAsStream("/assets/medievalrpg/" + path)) {
            check(in != null, "there is no " + path);
            return in.readAllBytes();
        } catch (IOException failure) {
            throw new GameTestAssertException(path + ": " + failure);
        }
    }

    private static void size(byte[] bytes, String name, int width, int height) {
        try {
            var image = ImageIO.read(new java.io.ByteArrayInputStream(bytes));
            check(image != null && image.getWidth() == width && image.getHeight() == height, "the picture of " + name + " is not " + width + " x " + height);
        } catch (IOException failure) {
            throw new GameTestAssertException(name + ": " + failure);
        }
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }
}
