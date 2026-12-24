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
import rpg.medievalrpg.king.RegaliaItems;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.registry.ModAttachments;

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
        player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.GOLDEN_BOOTS));
        helper.runAfterDelay(2, () -> {
            player.doTick();
            check(wardrobe(player).unlocked().equals(Set.of(HELMET, "medievalrpg:hunter_chestplate#spider")), "unlocked " + wardrobe(player).unlocked());
            check(wardrobe(player).chosen().isEmpty(), "the new armour changed the clothes by itself");
            player.setItemSlot(EquipmentSlot.HEAD, ItemStack.EMPTY);
            TestPlayers.leave(player);
            helper.succeed();
        });
    }

    @GameTest(template = PLATFORM)
    public static void onlyUnlockedLooksOfThatPartCanBeChosen(GameTestHelper helper) {
        var player = player(helper, "Chooser");
        player.setData(ModAttachments.WARDROBE, Wardrobe.EMPTY.unlock(HELMET).unlock("other_mod:gone_helmet"));
        Wardrobe.choose(player, EquipmentSlot.HEAD, "minecraft:diamond_helmet");
        Wardrobe.choose(player, EquipmentSlot.CHEST, HELMET);
        Wardrobe.choose(player, EquipmentSlot.MAINHAND, HELMET);
        Wardrobe.choose(player, EquipmentSlot.HEAD, "other_mod:gone_helmet");
        Wardrobe.choose(player, EquipmentSlot.HEAD, "not a name#at all");
        check(wardrobe(player).chosen().isEmpty(), "chose " + wardrobe(player).chosen());
        Wardrobe.choose(player, EquipmentSlot.HEAD, HELMET);
        check(wardrobe(player).shown(EquipmentSlot.HEAD).equals(HELMET), "the helmet was not chosen");
        var saved = Wardrobe.CODEC.encodeStart(NbtOps.INSTANCE, wardrobe(player)).getOrThrow();
        check(Wardrobe.CODEC.parse(NbtOps.INSTANCE, saved).getOrThrow().equals(wardrobe(player)), "the wardrobe is not saved whole");
        Wardrobe.choose(player, EquipmentSlot.HEAD, "");
        check(wardrobe(player).chosen().isEmpty() && wardrobe(player).unlocked().contains(HELMET), "the look was lost on taking it off");
        TestPlayers.leave(player);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void theWardrobeAndTheChoicesOutliveDeath(GameTestHelper helper) {
        var player = player(helper, "Fallen");
        player.setData(ModAttachments.WARDROBE, Wardrobe.EMPTY.unlock(HELMET).choose(EquipmentSlot.HEAD, HELMET));
        RaceLooks.drawAs(player, RaceLooks.PlayerLook.OWN_SKIN | 64);
        check(player.getData(ModAttachments.DRAWN_AS) == RaceLooks.PlayerLook.OWN_SKIN, "kept unknown ways of drawing");
        player.setHealth(0);
        var reborn = player.getServer().getPlayerList().respawn(player, false, net.minecraft.world.entity.Entity.RemovalReason.KILLED);
        check(wardrobe(reborn).shown(EquipmentSlot.HEAD).equals(HELMET), "the look was lost on dying");
        check(reborn.getData(ModAttachments.DRAWN_AS) == RaceLooks.PlayerLook.OWN_SKIN, "the skin was lost on dying");
        TestPlayers.leave(reborn);
        helper.succeed();
    }

    @GameTest(template = PLATFORM)
    public static void hiddenPiecesShowNoLook(GameTestHelper helper) {
        var look = new RaceLooks.PlayerLook(null, null, rpg.medievalrpg.player.character.CharacterAppearance.DEFAULT,
                1 << EquipmentSlot.HEAD.getIndex(), RaceLooks.PlayerLook.GAME_MOTION, List.of(HELMET, "minecraft:iron_chestplate", "", ""));
        check(look.armor(EquipmentSlot.HEAD).isEmpty(), "a hidden helmet is shown");
        check(look.armor(EquipmentSlot.CHEST).equals("minecraft:iron_chestplate"), "the chestplate is not shown");
        check(look.gameMotion() && !look.ownSkin(), "the ways of drawing are mixed up");
        var buffer = Unpooled.buffer();
        RaceLooks.ChooseLook.CODEC.encode(buffer, new RaceLooks.ChooseLook(3, HELMET));
        check(RaceLooks.ChooseLook.CODEC.decode(buffer).equals(new RaceLooks.ChooseLook(3, HELMET)), "the choice is lost on its way");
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
            var all = Wardrobe.EMPTY.catalogue(slot, RegaliaItems.items());
            check(all.contains(Wardrobe.key(new ItemStack(HunterItems.armor(slot))).orElseThrow()), "no hunter armour for the " + slot.getName());
            check(all.stream().noneMatch(key -> key.contains("royal")), "the regalia of the king is offered");
        }
        helper.succeed();
    }
}
