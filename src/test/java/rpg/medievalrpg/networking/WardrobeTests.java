package rpg.medievalrpg.networking;

import com.google.gson.JsonParser;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestAssertException;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.NbtOps;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.gametest.TestPlayers;
import rpg.medievalrpg.hunter.GearState;
import rpg.medievalrpg.hunter.HunterItems;
import rpg.medievalrpg.hunter.Prey;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.wardrobe.Outfit;
import rpg.medievalrpg.player.wardrobe.Part;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.BossWeapon;

import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;

/** The looks that armour unlocks, those a player chooses and how each one asks to be drawn. */
@GameTestHolder(Medievalrpg.MODID)
@PrefixGameTestTemplate(false)
public final class WardrobeTests {
    private static final String PLATFORM = "rpg_platform";
    private static final String HELMET = "minecraft:iron_helmet";

    private WardrobeTests() {}

    private static void check(boolean condition, String message) {
        if (!condition) throw new GameTestAssertException(message);
    }

    private static ServerPlayer player(GameTestHelper helper, String name) {
        var player = TestPlayers.join(helper, new GameProfile(UUID.randomUUID(), name));
        TestPlayers.moveTo(helper, player, 3, 2, 3);
        return player;
    }

    private static Wardrobe wardrobe(ServerPlayer player) {
        return player.getData(ModAttachments.WARDROBE);
    }

    @GameTest(template = PLATFORM)
    public static void wearingArmourUnlocksItsLook(GameTestHelper helper) {
        var player = player(helper, "Wearer");
        var hide = new ItemStack(HunterItems.armor(EquipmentSlot.CHEST));
        hide.set(HunterItems.GEAR.get(), new GearState(List.of(), List.of(Prey.SPIDER, Prey.ZOMBIE)));
        player.getInventory().add(new ItemStack(Items.DIAMOND_HELMET));
        player.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
        player.setItemSlot(EquipmentSlot.CHEST, hide);
        player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.STONE));
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.GOLDEN_SWORD));
        player.setItemSlot(EquipmentSlot.MAINHAND, BossWeapon.NIGHTFANG.stack(helper.getLevel().registryAccess()));
        helper.runAfterDelay(2, () -> {
            player.doTick();
            check(wardrobe(player).unlocked().equals(Set.of(HELMET, "medievalrpg:hunter_chestplate#spider", "boss:nightfang")), "unlocked " + wardrobe(player).unlocked());
            check(wardrobe(player).worn().looks().isEmpty(), "the new armour changed the clothes by itself");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void onlyUnlockedLooksOfThatPartCanBeChosen(GameTestHelper helper) {
        var player = player(helper, "Chooser");
        player.setData(ModAttachments.WARDROBE, Wardrobe.EMPTY.unlock(HELMET).unlock("other_mod:gone_helmet"));
        Wardrobe.change(player, now -> now.choose(Part.HEAD, "minecraft:diamond_helmet"));
        Wardrobe.change(player, now -> now.choose(Part.CHEST, HELMET));
        Wardrobe.change(player, now -> now.choose(Part.SWORD, HELMET));
        Wardrobe.change(player, now -> now.choose(Part.HEAD, "other_mod:gone_helmet"));
        Wardrobe.change(player, now -> now.choose(Part.HEAD, "not a name#at all"));
        check(wardrobe(player).worn().looks().isEmpty(), "chose " + wardrobe(player).worn().looks());
        Wardrobe.change(player, now -> now.choose(Part.HEAD, HELMET));
        check(wardrobe(player).shown(Part.HEAD).equals(HELMET), "the helmet was not chosen");
        var saved = Wardrobe.CODEC.encodeStart(NbtOps.INSTANCE, wardrobe(player)).getOrThrow();
        check(Wardrobe.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(wardrobe(player)), "the wardrobe is not saved whole");
        Wardrobe.change(player, now -> now.choose(Part.HEAD, ""));
        check(wardrobe(player).worn().looks().isEmpty() && wardrobe(player).unlocked().contains(HELMET), "the look was lost on taking it off");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theWardrobeAndTheChoicesOutliveDeath(GameTestHelper helper) {
        var player = player(helper, "Fallen");
        player.setData(ModAttachments.WARDROBE, Wardrobe.EMPTY.unlock(HELMET).choose(Part.HEAD, HELMET));
        RaceLooks.drawAs(player, RaceLooks.PlayerLook.OWN_SKIN | 64);
        check(player.getData(ModAttachments.DRAWN_AS) == RaceLooks.PlayerLook.OWN_SKIN, "kept unknown ways of drawing");
        player.setHealth(0);
        var reborn = player.getServer().getPlayerList().respawn(player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        check(wardrobe(reborn).shown(Part.HEAD).equals(HELMET), "the look was lost on dying");
        check(reborn.getData(ModAttachments.DRAWN_AS) == RaceLooks.PlayerLook.OWN_SKIN, "the skin was lost on dying");
        TestPlayers.leave(reborn);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void hiddenPiecesShowNoLook(GameTestHelper helper) {
        var look = new RaceLooks.PlayerLook(null, null, rpg.medievalrpg.player.character.CharacterAppearance.DEFAULT,
                1 << EquipmentSlot.HEAD.getIndex(), RaceLooks.PlayerLook.GAME_MOTION, Outfit.CLASS_CLOTHES.with(Part.HEAD, HELMET).with(Part.CHEST, "minecraft:iron_chestplate"));
        check(look.armor(EquipmentSlot.HEAD).isEmpty(), "a hidden helmet is shown");
        check(look.armor(EquipmentSlot.CHEST).equals("minecraft:iron_chestplate"), "the chestplate is not shown");
        check(look.gameMotion() && !look.ownSkin(), "the ways of drawing are mixed up");
        var buffer = Unpooled.buffer();
        RaceLooks.ChooseLook.CODEC.encode(buffer, new RaceLooks.ChooseLook(Part.AXE, HELMET));
        check(RaceLooks.ChooseLook.CODEC.decode(buffer).equals(new RaceLooks.ChooseLook(Part.AXE, HELMET)), "the choice is lost on its way");
        helper.succeed();
    }

    /** Every class has a design for every part, and every armour of the game and of the mod its own surface. */
    @GameTest(template = PLATFORM)
    public static void everyClassAndArmourHasADesign(GameTestHelper helper) {
        try (var stream = Medievalrpg.class.getResourceAsStream("/assets/medievalrpg/armor_looks.json")) {
            var data = JsonParser.parseReader(new InputStreamReader(stream, StandardCharsets.UTF_8)).getAsJsonObject();
            for (var archetype : CharacterCatalog.loadBuiltIn().classes().keySet()) {
                var pieces = data.getAsJsonObject("looks").getAsJsonObject(archetype.getPath());
                check(pieces != null, archetype + " has no designs");
                for (var slot : Wardrobe.SLOTS) {
                    check(pieces.has(slot.getName()) && !pieces.getAsJsonObject(slot.getName()).getAsJsonArray("boxes").isEmpty(),
                            archetype + " has nothing for its " + slot.getName());
                }
            }
            var kinds = data.getAsJsonObject("kinds");
            var used = new HashSet<String>();
            for (var item : BuiltInRegistries.ITEM) {
                var id = BuiltInRegistries.ITEM.getKey(item);
                if (!(item instanceof ArmorItem armor) || Wardrobe.key(new ItemStack(item)).isEmpty()
                        || !id.getNamespace().equals("minecraft") && !id.getNamespace().equals(Medievalrpg.MODID)) continue;
                var material = armor.getMaterial().unwrapKey().orElseThrow().location().toString();
                check(kinds.has(material), id + " has no surface of its own");
                used.add(kinds.get(material).getAsString());
            }
            for (var kind : used) {
                check(data.getAsJsonObject("palettes").has(kind), kind + " has no colours");
                check(Medievalrpg.class.getResource("/assets/medievalrpg/textures/entity/looks/" + kind + ".png") != null, kind + " has no texture");
            }
        } catch (IOException problem) {
            throw new GameTestAssertException(problem.toString());
        }
        for (var slot : Wardrobe.SLOTS) {
            var all = Wardrobe.EMPTY.catalogue(Part.of(slot));
            check(all.contains(Wardrobe.key(new ItemStack(HunterItems.armor(slot))).orElseThrow()), "no hunter armour for the " + slot.getName());
        }
        for (var weapon : BossWeapon.values()) {
            var part = Part.of(weapon.bare());
            check(part != null && part.weapon() && Wardrobe.EMPTY.catalogue(part).contains("boss:" + weapon.id()), weapon + " has no look");
        }
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void weaponsAreShownAsOthersOfTheirSort(GameTestHelper helper) {
        var wardrobe = Wardrobe.EMPTY.unlock("minecraft:diamond_sword").unlock("boss:gutsplitter");
        check(wardrobe.choose(Part.AXE, "minecraft:diamond_sword") == wardrobe, "an axe looks like a sword");
        check(wardrobe.choose(Part.AXE, "boss:gutsplitter").shown(Part.AXE).equals("boss:gutsplitter"), "the axe of the captain is not shown");
        var shown = Wardrobe.disguise("boss:gutsplitter", false);
        check(BossWeapon.of(shown) == BossWeapon.GUTSPLITTER && !shown.hasFoil(), "the axe looks like something else");
        check(Wardrobe.disguise("other_mod:gone_sword", true).isEmpty(), "something is made of a weapon that is gone");
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void outfitsAreKeptWithTheirDyes(GameTestHelper helper) {
        var player = player(helper, "Dresser");
        var red = new Outfit.Dye(0x7A2A24, Outfit.Dye.NATURAL);
        Wardrobe.change(player, now -> now.unlock(HELMET).choose(Part.HEAD, HELMET));
        Wardrobe.change(player, now -> now.wear(now.worn().with(Part.HEAD, red).with(Part.SWORD, red)));
        check(wardrobe(player).worn().dyes().equals(java.util.Map.of(Part.HEAD, red)), "dyed " + wardrobe(player).worn().dyes());
        var kept = wardrobe(player).worn();
        Wardrobe.change(player, now -> now.save("  Red  "));
        Wardrobe.change(player, now -> now.save("   ").wear(Outfit.CLASS_CLOTHES));
        check(wardrobe(player).saved().size() == 1 && wardrobe(player).saved().getFirst().name().equals("Red"), "saved " + wardrobe(player).saved());
        var saved = Wardrobe.CODEC.encodeStart(NbtOps.INSTANCE, wardrobe(player)).getOrThrow();
        check(Wardrobe.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(wardrobe(player)), "the outfits are not saved whole");
        check(!Wardrobe.change(player, now -> now.wearSaved(5).wearSaved(-1).forget(9)), "an outfit that is not there did something");
        Wardrobe.change(player, now -> now.wearSaved(0));
        check(wardrobe(player).worn().equals(kept), "the outfit came back different");
        var buffer = Unpooled.buffer();
        Outfit.STREAM_CODEC.encode(buffer, kept);
        check(Outfit.STREAM_CODEC.decode(buffer).equals(kept), "others see another outfit");
        // The same name takes its place, and there is an end to them.
        for (int i = 0; i < 9; i++) {
            String name = "n" + i;
            Wardrobe.change(player, now -> now.save(name));
        }
        Wardrobe.change(player, now -> now.wear(Outfit.CLASS_CLOTHES).save("Red"));
        check(wardrobe(player).saved().size() == Wardrobe.MOST_SAVED, "kept " + wardrobe(player).saved().size());
        check(wardrobe(player).saved().getFirst().outfit().equals(Outfit.CLASS_CLOTHES), "the outfit was not replaced");
        TestPlayers.leave(player);
        helper.succeed();
    }
}
