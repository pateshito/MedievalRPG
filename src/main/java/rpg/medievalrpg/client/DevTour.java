package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.PauseScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.king.RegaliaItems;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.player.PlayerProfile;
import rpg.medievalrpg.player.character.Breed;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.RacialScale;
import rpg.medievalrpg.player.character.Side;
import rpg.medievalrpg.player.progression.ProgressionState;
import rpg.medievalrpg.player.skill.SkillCatalog;
import rpg.medievalrpg.player.wardrobe.Outfit;
import rpg.medievalrpg.player.wardrobe.Part;
import rpg.medievalrpg.player.wardrobe.Wardrobe;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.robot.RobotModule;
import rpg.medievalrpg.robot.RobotSlot;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.robot.Specialty;
import rpg.medievalrpg.robot.SteamRobot;
import rpg.medievalrpg.rune.ForgeState;
import rpg.medievalrpg.rune.Rune;
import rpg.medievalrpg.rune.RuneItems;
import rpg.medievalrpg.stronghold.BossWeapon;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;

/**
 * Development aid: with the environment variable MEDIEVALRPG_DEVTOUR set, plays through the specialties of the engineer,
 * the rune forge, the skill icons, the regalia and the weapons of the bosses in a singleplayer world, logs what each
 * piece does and saves tour_{name}.png of all of it; with robots, screens, worn or looks, only that part. Closes the game at the end.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevTour {
    private static final boolean ENABLED = System.getenv("MEDIEVALRPG_DEVTOUR") != null;
    private static final double X = 6015.5, Y = 220, Z = 6015.5;
    private static final List<Step> STEPS = new ArrayList<>();
    private static int ticks, next, due, waited;
    private static LivingEntity target;

    private record Step(int pause, Runnable action) {}

    private DevTour() {}

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!ENABLED) return;
        if (game.player == null || game.getSingleplayerServer() == null) {
            if (++waited % 200 == 0) log("still waits before {}", game.screen);
            if (game.screen instanceof net.minecraft.client.gui.screens.DisconnectedScreen) {
                log("failed: thrown out of the world");
                game.stop();
                return;
            }
            // A world without a character asks for one before it lets anybody in.
            if (waited % 40 == 0 && game.screen instanceof CharacterCreationScreen sheet) sheet.submit();
            return;
        }
        // "enter" only gets into the world, for other aids to go on.
        if (System.getenv("MEDIEVALRPG_DEVTOUR").equals("enter")) return;
        game.options.pauseOnLostFocus = false;
        game.getToasts().clear();
        if (game.screen instanceof PauseScreen) game.setScreen(null);
        if (ticks++ == 0) {
            plan(game);
            due = 40;
        }
        if (ticks < due) return;
        if (next == STEPS.size()) {
            game.stop();
            return;
        }
        var step = STEPS.get(next++);
        try {
            step.action.run();
        } catch (RuntimeException problem) {
            LogUtils.getLogger().error("DevTour step {} failed", next, problem);
        }
        due = ticks + step.pause;
    }

    private static void then(int wait, Runnable action) {
        STEPS.add(new Step(wait, action));
    }

    private static void there(int wait, Consumer<ServerPlayer> action) {
        then(wait, () -> {
            var game = Minecraft.getInstance();
            var server = game.getSingleplayerServer();
            var id = game.player.getUUID();
            server.execute(() -> {
                try {
                    action.accept(server.getPlayerList().getPlayer(id));
                } catch (RuntimeException problem) {
                    LogUtils.getLogger().error("DevTour failed on the server", problem);
                }
            });
        });
    }

    private static void shot(String name) {
        then(3, () -> Screenshot.grab(Minecraft.getInstance().gameDirectory, "tour_" + name + ".png",
                Minecraft.getInstance().getMainRenderTarget(), message -> {}));
    }

    private static void command(int wait, String... commands) {
        then(wait, () -> {
            for (var command : commands) Minecraft.getInstance().player.connection.sendCommand(command);
        });
    }

    private static void log(String text, Object... with) {
        LogUtils.getLogger().info("DevTour " + text, with);
    }

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    private static void become(ServerPlayer player, String race, String archetype, int level) {
        become(player, race, archetype, level, CharacterAppearance.DEFAULT);
    }

    private static void become(ServerPlayer player, String race, String archetype, int level, CharacterAppearance look) {
        var profile = PlayerProfile.create(System.currentTimeMillis())
                .createCharacter(new CharacterIdentity(player.getGameProfile().getName(), id(race), id(archetype), look, Side.GOOD)).orElseThrow();
        var old = profile.progression().orElse(ProgressionState.INITIAL);
        var state = new ProgressionState(level, 0, old.earnedPoints(), old.revision() + ticks, old.invested());
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(state));
        RacialScale.applyAtSpawn(player, 0.5);
        CharacterPackets.synchronize(player);
        PacketDistributor.sendToPlayer(player, new ProgressionPackets.Snapshot(state, 100));
        var skills = player.getData(ModAttachments.SKILLS);
        for (var skill : SkillCatalog.get().of(id(archetype))) skills = skills.unlock(skill.id());
        player.setData(ModAttachments.SKILLS, skills);
        Medievalrpg.skills().synchronize(player);
    }

    private static Mob mob(ServerPlayer player, EntityType<? extends Mob> type, double x, double z) {
        var mob = type.create(player.serverLevel());
        mob.moveTo(x, Y, z, 180, 0);
        mob.setYHeadRot(180);
        mob.setNoAi(true);
        mob.setPersistenceRequired();
        player.serverLevel().addFreshEntity(mob);
        return mob;
    }

    private static Mob villager(ServerPlayer player, String race, double x, double z) {
        var villager = EntityType.VILLAGER.create(player.serverLevel());
        villager.moveTo(x, Y, z, 180, 0);
        villager.setNoAi(true);
        villager.setData(ModAttachments.NPC_IDENTITY, Optional.of(new rpg.medievalrpg.npc.NpcIdentity("Rey", id(race), "cheerful", false, 60, Optional.empty())));
        player.serverLevel().addFreshEntity(villager);
        return villager;
    }

    /** The player, in iron, as somebody of every race. */
    private static void armour(Minecraft game) {
        camera(1, CameraType.THIRD_PERSON_FRONT, true);
        String[][] all = {{"dwarf", "warrior"}, {"human", "knight"}, {"human", "mage"}, {"elf", "druid"}, {"dark_elf", "sorcerer"}, {"orc", "warrior"},
                {"goblin", "assassin"}, {"giant", "paladin"}, {"beastfolk", "ranger"}, {"gnome", "engineer"}};
        for (var one : all) {
            there(20, player -> {
                clear(player);
                become(player, one[0], one[1], 30);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                Item[] iron = {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS};
                for (var piece : iron) player.setItemSlot(((ArmorItem) piece).getEquipmentSlot(), new ItemStack(piece));
            });
            shot("iron_" + one[0] + "_" + one[1]);
        }
    }

    /** Makes the game believe that the pointer is there, without moving the real one. */
    private static void point(Minecraft game, int x, int y) {
        try {
            for (var each : java.util.Map.of("xpos", x, "ypos", y).entrySet()) {
                var field = net.minecraft.client.MouseHandler.class.getDeclaredField(each.getKey());
                field.setAccessible(true);
                field.setDouble(game.mouseHandler, each.getValue());
            }
        } catch (ReflectiveOperationException problem) {
            log("no pointer: {}", problem.toString());
        }
    }

    private static void press(Minecraft game, String name) {
        if (game.screen == null) {
            log("no screen for {}", name);
            return;
        }
        var text = net.minecraft.network.chat.Component.translatable((name.startsWith("talk.") ? "story" : "wardrobe") + ".medievalrpg." + name).getString();
        for (var each : game.screen.children()) {
            if (each instanceof net.minecraft.client.gui.components.AbstractButton button && button.getMessage().getString().equals(text)) {
                button.onPress();
                return;
            }
        }
        log("no button {}", text);
    }

    /** Wears armour once and shows its look. */
    private static void show(ServerPlayer player, String... pieces) {
        for (var slot : Wardrobe.SLOTS) player.setItemSlot(slot, ItemStack.EMPTY);
        player.setData(ModAttachments.WARDROBE, Wardrobe.EMPTY);
        var wardrobe = Wardrobe.EMPTY;
        for (var key : pieces) {
            var stack = Wardrobe.stack(key);
            if (stack.isEmpty()) continue;
            var slot = ((ArmorItem) stack.getItem()).getEquipmentSlot();
            player.setItemSlot(slot, stack);
            wardrobe = wardrobe.unlock(key).choose(Part.of(slot), key);
        }
        player.setData(ModAttachments.WARDROBE, wardrobe);
        CharacterPackets.synchronize(player);
    }

    private static String[] set(String name) {
        return new String[]{name + "_helmet", name + "_chestplate", name + "_leggings", name + "_boots"};
    }

    /** Dyes, weapons and outfits: the three pages of the wardrobe and what others see. */
    private static void wardrobe(Minecraft game) {
        camera(1, CameraType.THIRD_PERSON_FRONT, true);
        there(14, player -> {
            clear(player);
            become(player, "human", "knight", 30);
            player.getInventory().clearContent();
            show(player, set("minecraft:iron"));
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.STONE_AXE));
        });
        then(6, () -> {
            for (var part : Part.ARMOUR) rpg.medievalrpg.networking.RaceLooks.dye(part, new Outfit.Dye(0x7A2A24, 0xE0B040));
        });
        shot("dyed");
        there(4, player -> {
            Wardrobe.award(player, rpg.medievalrpg.king.RegaliaItems.items());
            player.setData(ModAttachments.WARDROBE, player.getData(ModAttachments.WARDROBE).unlock("boss:worldrender").unlock("minecraft:diamond_axe"));
        });
        then(8, () -> rpg.medievalrpg.networking.RaceLooks.choose(Part.AXE, "boss:worldrender"));
        shot("weapon_look");
        camera(4, CameraType.FIRST_PERSON, false);
        shot("weapon_look_hand");
        camera(1, CameraType.THIRD_PERSON_FRONT, true);
        then(6, () -> rpg.medievalrpg.networking.RaceLooks.saveOutfit("Hierro rojo"));
        then(6, () -> {
            for (var item : rpg.medievalrpg.king.RegaliaItems.items()) rpg.medievalrpg.networking.RaceLooks.choose(Part.of(new ItemStack(item)),
                    net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(item).toString());
            for (var part : Part.ARMOUR) rpg.medievalrpg.networking.RaceLooks.dye(part, Outfit.Dye.NONE);
        });
        shot("royal");
        then(6, () -> rpg.medievalrpg.networking.RaceLooks.saveOutfit("  Rey por un día  "));
        for (var mode : AppearanceScreen.Mode.values()) {
            for (var part : new Part[]{Part.CHEST, Part.AXE}) {
                if (mode == AppearanceScreen.Mode.OUTFITS && part == Part.AXE) continue;
                then(8, () -> {
                    AppearanceScreen.select(part, mode);
                    game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.WARDROBE));
                });
                shot("mode_" + mode.name().toLowerCase(java.util.Locale.ROOT) + "_" + part.getSerializedName());
            }
        }
        then(4, () -> rpg.medievalrpg.networking.RaceLooks.wearOutfit(0));
        then(6, () -> point(game, 760, 250));
        shot("mode_outfits_over");
        then(1, () -> log("outfits: {}", game.player.getData(ModAttachments.WARDROBE).saved()));
        then(4, () -> {
            point(game, 1, 1);
            AppearanceScreen.select(Part.HEAD, AppearanceScreen.Mode.LOOKS);
            game.setScreen(null);
        });
    }

    /** The special classes on each of their races: in their clothes, from the front and from behind, and in iron. */
    private static void outfits(Minecraft game) {
        String[][] all = {{"undead", "necromancer"}, {"demon", "necromancer"}, {"dark_elf", "necromancer"}, {"ratman", "plague_alchemist"}, {"goblin", "plague_alchemist"},
                {"beastfolk", "beast_master"}, {"lizardman", "beast_master"}, {"giant", "colossus"}, {"troll", "colossus"}, {"dwarf", "rune_guardian"},
                {"elf", "moon_dancer"}, {"dark_elf", "moon_dancer"}, {"orc", "totem_shaman"}, {"human", "monster_hunter"}};
        for (var one : all) {
            camera(1, CameraType.THIRD_PERSON_FRONT, true);
            there(9, player -> {
                clear(player);
                become(player, one[0], one[1], 30);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                show(player);
            });
            shot("outfit_" + one[1] + "_" + one[0]);
            camera(4, CameraType.THIRD_PERSON_BACK, true);
            shot("outfit_" + one[1] + "_" + one[0] + "_back");
            camera(1, CameraType.THIRD_PERSON_FRONT, true);
            there(6, player -> show(player, set("minecraft:iron")));
            shot("outfit_" + one[1] + "_" + one[0] + "_iron");
        }
    }

    /** Children of two races: each group is of a couple, with the parents at the left. */
    private static void mixed(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, true);
        String[][] couples = {{"human", "lizardman"}, {"elf", "orc"}, {"dwarf", "beastfolk"}, {"giant", "goblin"}, {"troll", "gnome"}, {"demon", "ratman"}, {"undead", "dark_elf"}};
        for (int group = 0; group < couples.length; group++) {
            var couple = couples[group];
            int years = group == 6 ? 8 : 25;
            there(9, player -> {
                clear(player);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                var random = net.minecraft.util.RandomSource.create(couple[0].hashCode());
                var parents = new rpg.medievalrpg.family.Genes[2];
                for (int i = 0; i < 2; i++) parents[i] = rpg.medievalrpg.family.Genes.villager(new java.util.UUID(random.nextLong(), random.nextLong()),
                        ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, couple[i]), i == 0, Breed.TIGER);
                for (int place = 0; place < 12; place++) {
                    var one = EntityType.VILLAGER.create(player.serverLevel());
                    boolean female = place % 2 == 0;
                    var genes = place < 2 ? parents[place] : rpg.medievalrpg.family.Genes.child(parents[0], parents[1], female, random);
                    var identity = rpg.medievalrpg.npc.NpcIdentity.born("Test", "curious", female, genes).aged(place < 2 ? 40 : years);
                    one.setData(ModAttachments.NPC_IDENTITY, Optional.of(identity));
                    if (place >= 2 && years < 18) one.setAge(-1_000_000);
                    if (place == 3) one.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
                    if (place == 4) for (var item : new Item[] {Items.IRON_HELMET, Items.IRON_CHESTPLATE, Items.IRON_LEGGINGS, Items.IRON_BOOTS}) one.setItemSlot(((ArmorItem) item).getEquipmentSlot(), new ItemStack(item));
                    one.setNoAi(true);
                    int row = place / 6;
                    one.moveTo(X + (place % 6 - 2.5 + row * .5) * -1.5, Y + row * 1.4, Z + 4.5 + row * 2, 180, 0);
                    one.setNoGravity(true);
                    one.setYHeadRot(180);
                    one.setYBodyRot(180);
                    player.serverLevel().addFreshEntity(one);
                }
            });
            then(12, () -> {});
            shot("mixed_" + couple[0]);
        }
    }

    /** A family by its hearth: the wedding, the children small and grown, the tree and a night of fighting. */
    private static void family(Minecraft game) {
        var spouse = new Villager[1];
        command(5, "time set 2000", "weather clear", "gamemode survival", "gamerule doMobSpawning false");
        there(20, player -> {
            clear(player);
            become(player, "human", "warrior", 20);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 100_000, 9));
            var level = player.serverLevel();
            var corner = BlockPos.containing(X, Y, Z);
            for (var pos : BlockPos.betweenClosed(corner.offset(-8, -1, -4), corner.offset(8, 5, 14))) {
                level.setBlockAndUpdate(pos, pos.getY() == corner.getY() - 1 ? Blocks.SPRUCE_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
            }
            for (int x = -5; x <= 5; x++) for (int y = 0; y < 4; y++) level.setBlockAndUpdate(corner.offset(x, y, 9), Blocks.STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(corner.offset(3, 0, 8), Blocks.CHEST.defaultBlockState());
            level.setBlockAndUpdate(corner.offset(5, 0, 5), Blocks.OAK_LOG.defaultBlockState());
            for (int x = -7; x < 8; x += 2) for (int row = 0; row < 2; row++) {
                var bed = Blocks.RED_BED.defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
                level.setBlockAndUpdate(corner.offset(x, 0, 11 + row * 2), bed);
                level.setBlockAndUpdate(corner.offset(x, 0, 12 + row * 2), bed.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD));
            }
            level.setBlockAndUpdate(corner.offset(0, 0, 8), rpg.medievalrpg.family.FamilyItems.hearth().defaultBlockState());
            player.teleportTo(level, X, Y, Z, 0, 8);
            rpg.medievalrpg.npc.Families.settle(player, corner.offset(0, 0, 8));
            spouse[0] = EntityType.VILLAGER.create(level);
            spouse[0].setData(ModAttachments.NPC_IDENTITY, Optional.of(new rpg.medievalrpg.npc.NpcIdentity("Zaira", id("lizardman"), "cheerful", !player.getData(ModAttachments.PLAYER_PROFILE).character().orElseThrow().appearance().female(), 24, Optional.empty())));
            spouse[0].setCustomName(net.minecraft.network.chat.Component.literal("Zaira"));
            var fond = new net.minecraft.nbt.CompoundTag();
            fond.putInt(player.getStringUUID(), 90);
            spouse[0].getPersistentData().put("medievalrpg:friendship", fond);
            spouse[0].moveTo(X + 1.5, Y, Z + 4, 180, 0);
            level.addFreshEntity(spouse[0]);
            log("proposal: {}", rpg.medievalrpg.npc.Families.propose(player, spouse[0]));
            player.getInventory().add(new ItemStack(Items.BREAD, 64));
        });
        camera(1, CameraType.FIRST_PERSON, false);
        shot("family_wedding");
        for (int i = 0; i < 5; i++) {
            boolean adopted = i == 4;
            there(5, player -> {
                log("child: {}", adopted ? rpg.medievalrpg.npc.Families.adopt(player) : rpg.medievalrpg.npc.Families.haveChild(player));
                rpg.medievalrpg.npc.Families.hasten(player);
            });
            // The first ones are grown by the time the last ones come.
            then(70, () -> {});
        }
        shot("family_home");
        there(5, player -> player.serverLevel().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(30)).stream().filter(one -> !one.isBaby() && one != spouse[0]).findFirst()
                .ifPresent(one -> log("match: {}", rpg.medievalrpg.npc.Families.propose(player, one))));
        there(10, player -> rpg.medievalrpg.npc.Families.open(player, true));
        then(15, () -> {});
        shot("family_tree");
        then(2, () -> {
            if (game.screen instanceof KinScreen tree) tree.choose(spouse[0].getUUID());
        });
        shot("family_spouse");
        for (int i = 0; i < 3; i++) {
            int which = i;
            then(2, () -> {
                if (game.screen instanceof KinScreen tree) tree.chooseChild(which);
            });
            shot("family_child_" + i);
        }
        then(2, () -> game.setScreen(null));
        then(60, () -> {});
        shot("family_grown");
        command(2, "time set 14000");
        there(5, player -> {
            for (var one : player.serverLevel().getEntitiesOfClass(Villager.class, player.getBoundingBox().inflate(30))) if (!one.isBaby()) one.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            for (int i = 0; i < 5; i++) {
                var foe = EntityType.HUSK.create(player.serverLevel());
                foe.moveTo(X - 4 + i * 2, Y, Z + 5, 180, 0);
                player.serverLevel().addFreshEntity(foe);
            }
        });
        for (int i = 0; i < 3; i++) {
            then(12, () -> {});
            shot("family_fight_" + i);
        }
        there(1, player -> log("in the chest: {}", player.serverLevel().getBlockEntity(BlockPos.containing(X, Y, Z).offset(3, 0, 8)) instanceof net.minecraft.world.level.block.entity.ChestBlockEntity chest
                ? java.util.stream.IntStream.range(0, 27).mapToObj(chest::getItem).filter(stack -> !stack.isEmpty()).toList() : "nothing"));
        there(1, player -> clear(player));
    }

    /** The species of the beastfolk: neighbours of each, men, women and children, and a player of each dressed and armoured. */
    private static void breeds(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, true);
        int[][] groups = {{0, 30}, {1, 30}, {0, 8}}; // female, years
        String[] names = {"men", "women", "children"};
        for (int group = 0; group < groups.length; group++) {
            int[] who = groups[group];
            there(9, player -> {
                clear(player);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                for (var breed : Breed.values()) {
                    var one = EntityType.VILLAGER.create(player.serverLevel());
                    int place = breed.ordinal(), row = place / 6;
                    one.setData(ModAttachments.NPC_IDENTITY, Optional.of(new rpg.medievalrpg.npc.NpcIdentity("Test", Breed.RACE, "curious", who[0] == 1, who[1],
                            Optional.empty(), Optional.of(breed), Optional.empty())));
                    if (who[1] < 18) one.setAge(-1_000_000);
                    one.setNoAi(true);
                    one.moveTo(X + (place % 6 - 2.5 + row * .5) * -1.5, Y + row * 1.4, Z + 4.5 + row * 2, 180, 0);
                    one.setNoGravity(true);
                    one.setYHeadRot(180);
                    one.setYBodyRot(180);
                    player.serverLevel().addFreshEntity(one);
                }
            });
            then(12, () -> {});
            shot("breed_" + names[group]);
        }
        String[] jobs = {"ranger", "warrior", "assassin", "knight", "paladin", "assassin", "druid", "beast_master", "mage", "archer", "sorcerer"};
        for (var breed : Breed.values()) {
            camera(1, CameraType.THIRD_PERSON_FRONT, true);
            there(9, player -> {
                clear(player);
                var look = CharacterAppearance.DEFAULT.withBreed(breed);
                if (breed == Breed.FROG) look = look.withChoice(CharacterAppearance.STYLE, 1).withChoice(CharacterAppearance.BEARD, 5).withColour(CharacterAppearance.HAIR, 0x3A6AD0);
                become(player, "beastfolk", jobs[breed.ordinal()], 30, look);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                show(player);
            });
            shot("breed_" + breed.getSerializedName());
            camera(4, CameraType.THIRD_PERSON_BACK, true);
            shot("breed_" + breed.getSerializedName() + "_back");
            camera(1, CameraType.THIRD_PERSON_FRONT, true);
            there(6, player -> show(player, set("minecraft:iron")));
            shot("breed_" + breed.getSerializedName() + "_iron");
        }
    }

    /** A frog catching a husk, seen from its eyes. */
    private static void tongue(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, true);
        there(45, player -> {
            clear(player);
            become(player, "beastfolk", "warrior", 30, CharacterAppearance.DEFAULT.withBreed(Breed.FROG));
            player.teleportTo(player.serverLevel(), X, Y, Z, 25, 5);
            show(player);
            var husk = EntityType.HUSK.create(player.serverLevel());
            var at = player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, 25).scale(7));
            husk.moveTo(at.x, Y, at.z, 180, 0);
            husk.setNoAi(true);
            player.serverLevel().addFreshEntity(husk);
        });
        there(3, player -> rpg.medievalrpg.player.character.FrogTongue.use(player));
        shot("tongue");
    }

    /** What each race does with its key, on three husks that stand still. */
    private static void powers(Minecraft game) {
        // How far back they stand, when the picture is taken and when the key is pressed again, if it is.
        var plans = new LinkedHashMap<String, int[]>();
        plans.put("human", new int[]{5, 14, 0});
        plans.put("elf", new int[]{8, 5, 0});
        plans.put("orc", new int[]{7, 0, 0});
        plans.put("dark_elf", new int[]{7, 12, 0});
        plans.put("goblin", new int[]{6, 5, 6});
        plans.put("giant", new int[]{5, 12, 14});
        plans.put("gnome", new int[]{5, 6, 0});
        plans.put("undead", new int[]{5, 14, 0});
        plans.put("ratman", new int[]{6, 14, 0});
        plans.put("lizardman", new int[]{5, 5, 0});
        plans.put("demon", new int[]{6, 12, 13});
        plans.put("troll", new int[]{4, 12, 14});
        camera(1, CameraType.THIRD_PERSON_BACK, true);
        var only = System.getenv("MEDIEVALRPG_POWERS");
        if (only != null) plans.keySet().retainAll(List.of(only.split(",")));
        plans.forEach((race, plan) -> {
            // Until what the one before left in the air is gone.
            there(only == null ? 12 : 60, player -> {
                clear(player);
                player.removeAllEffects();
                player.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                become(player, race, "warrior", 30);
                rpg.medievalrpg.player.character.BreedPowers.forget(player);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 12);
                show(player);
                for (int i = -1; i <= 1; i++) {
                    var husk = EntityType.HUSK.create(player.serverLevel());
                    husk.moveTo(X + i * 1.6, Y, Z + plan[0] + Math.abs(i) * 0.7, 180, 0);
                    husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                    husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
                    husk.setHealth(100);
                    player.serverLevel().addFreshEntity(husk);
                }
            });
            there(8, player -> {
                player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, player.getBoundingBox().inflate(12)).stream()
                        .min(java.util.Comparator.comparingDouble(husk -> husk.distanceToSqr(player))).ifPresent(husk -> player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, husk.getEyePosition()));
                log("power of {}: {}", race, rpg.medievalrpg.player.character.BreedPowers.use(player));
            });
            // From one side, not to have the player in front of it.
            if (!race.equals("demon")) look(1, 32, 16);
            then(plan[1], () -> {});
            shot("power_" + race);
            if (plan[2] > 0) {
                there(2, player -> log("again {}: {}", race, rpg.medievalrpg.player.character.BreedPowers.use(player)));
                then(5, () -> {});
                shot("power_" + race + "_again");
            }
        });
        there(5, player -> {
            clear(player);
            become(player, "dwarf", "warrior", 30);
            rpg.medievalrpg.player.character.BreedPowers.forget(player);
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 0);
            var level = player.serverLevel();
            for (var pos : BlockPos.betweenClosed(BlockPos.containing(X, Y, Z).offset(-4, 0, 3), BlockPos.containing(X, Y, Z).offset(4, 5, 9))) level.setBlock(pos, Blocks.STONE.defaultBlockState(), 3);
        });
        there(10, player -> log("power of dwarf: {}", rpg.medievalrpg.player.character.BreedPowers.use(player)));
        then(8, () -> {});
        shot("power_dwarf");
        there(2, player -> {
            clear(player);
            for (var pos : BlockPos.betweenClosed(BlockPos.containing(X, Y, Z).offset(-4, 0, 3), BlockPos.containing(X, Y, Z).offset(4, 5, 9))) player.serverLevel().setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
        });
    }

    /** Every mount ridden, still and doing what only it does, and the stable. MEDIEVALRPG_MOUNTS=stag,goose takes only those. */
    private static void mounts(Minecraft game) {
        var only = System.getenv("MEDIEVALRPG_MOUNTS");
        camera(1, CameraType.FIRST_PERSON, true);
        String[] metals = {"leather", "iron", "golden", "diamond", null, "netherite"};
        for (var kind : rpg.medievalrpg.mount.MountKind.values()) {
            if (only != null && !List.of(only.split(",")).contains(kind.id())) continue;
            var metal = metals[kind.ordinal() % metals.length];
            there(12, player -> {
                player.stopRiding();
                clear(player);
                if (kind.ordinal() % 5 == 0) rpg.medievalrpg.mount.Stable.forget(player);
                become(player, kind.race() == null ? "beastfolk" : kind.race().getPath(), "warrior", 30);
                player.teleportTo(player.serverLevel(), X, Y, Z, 45, 5);
                var mount = kind.type().spawn(player.serverLevel(), BlockPos.containing(X, Y, Z), net.minecraft.world.entity.MobSpawnType.COMMAND);
                mount.setAge(0);
                mount.tameWithName(player);
                mount.equipSaddle(new ItemStack(net.minecraft.world.item.Items.SADDLE), null);
                if (metal != null) mount.setBodyArmorItem(new ItemStack(metal.equals("netherite") ? rpg.medievalrpg.mount.Mounts.NETHERITE_ARMOR.get()
                        : net.minecraft.core.registries.BuiltInRegistries.ITEM.get(ResourceLocation.withDefaultNamespace(metal + "_horse_armor"))));
                mount.moveTo(X, Y, Z, 45, 0);
                player.startRiding(mount, true);
                for (int coat = 0; coat < 3; coat++) {
                    var other = kind.type().create(player.serverLevel());
                    other.pose(coat, coat == 2, coat == 2 ? 0 : 1 + coat, false, ItemStack.EMPTY);
                    other.setNoAi(true);
                    other.moveTo(X - 4.5 + coat * 4, Y, Z - 6, 60, 0);
                    other.setYBodyRot(60);
                    other.setYHeadRot(60);
                    player.serverLevel().addFreshEntity(other);
                }
            });
            look(6, 20, 8);
            aside(2, 3 + kind.type().getWidth() * 1.2 + kind.type().getHeight() * 0.8, 62);
            shot("mount_" + kind.id());
            there(2, player -> {
                var husk = EntityType.HUSK.create(player.serverLevel());
                var at = player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, 20).scale(4.5));
                husk.moveTo(at.x, Y, at.z, 180, 0);
                husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(100);
                husk.setHealth(100);
                player.serverLevel().addFreshEntity(husk);
            });
            there(3, player -> log("gift of {}: {}", kind, rpg.medievalrpg.mount.MountGifts.use(player)));
            shot("mount_" + kind.id() + "_gift");
        }
        then(1, () -> game.setCameraEntity(game.player));
        camera(5, CameraType.FIRST_PERSON, false);
        then(5, () -> Screenshot.grab(game.gameDirectory, "tour_mount_hud.png", game.getMainRenderTarget(), message -> {}));
        there(3, player -> rpg.medievalrpg.mount.Stable.act(player, rpg.medievalrpg.networking.MountPackets.LIST, player.getUUID()));
        then(8, () -> {});
        shot("mount_screen");
        then(2, () -> game.setScreen(null));
        there(2, player -> {
            if (player.getVehicle() instanceof rpg.medievalrpg.mount.Mount mount) mount.openCustomInventoryScreen(player);
        });
        then(6, () -> {});
        shot("mount_gear");
        then(2, () -> game.player.closeContainer());
        there(2, player -> {
            player.stopRiding();
            clear(player);
            rpg.medievalrpg.mount.Stable.forget(player);
        });
    }

    /** The world where a dragon does all it can: somebody to look at it, and pictures along the way. */
    private static void show(Minecraft game) {
        there(20, player -> {
            become(player, "human", "warrior", 30);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.teleportTo(player.serverLevel(), 0.5, -60, 32.5, 180, -4);
            var source = player.server.createCommandSourceStack().withPosition(new net.minecraft.world.phys.Vec3(0.5, -60, 0.5));
            for (var command : new String[]{"gamerule logAdminCommands false", "difficulty peaceful", "gamerule doDaylightCycle false", "gamerule doWeatherCycle false", "gamerule doMobSpawning false", "gamerule mobGriefing false", "gamerule doFireTick false",
                    "gamerule spawnRadius 0", "time set 5500", "weather clear", "setworldspawn 0 -60 32 180", "rpg dragons show"}) player.server.getCommands().performPrefixedCommand(source, command);
        });
        for (int k = 0; k < 44; k++) {
            then(40, () -> {});
            shot("show_" + (k < 10 ? "0" : "") + k);
        }
    }

    private static rpg.medievalrpg.dragon.Dragon wild(net.minecraft.server.level.ServerPlayer player, rpg.medievalrpg.dragon.DragonKind kind, int stage, BlockPos at, float yaw) {
        var dragon = rpg.medievalrpg.dragon.Dragons.wild(kind).spawn(player.serverLevel(), at, net.minecraft.world.entity.MobSpawnType.COMMAND);
        dragon.stage(stage);
        dragon.setYRot(yaw);
        dragon.setYBodyRot(yaw);
        dragon.setYHeadRot(yaw);
        return dragon;
    }

    /** All the stages of each kind, side by side: the wild ones, and those of somebody, from the cub to the last, ridden and in the air. */
    private static void stages(Minecraft game) {
        var only = System.getenv("MEDIEVALRPG_MOUNTS");
        camera(1, CameraType.FIRST_PERSON, true);
        for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) {
            if (only != null && !only.contains(kind.getSerializedName())) continue;
            there(8, player -> {
                player.stopRiding();
                clear(player);
                for (var left : player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, player.getBoundingBox().inflate(120))) left.discard();
                rpg.medievalrpg.mount.Stable.forget(player);
                become(player, "human", "warrior", 30);
                player.setNoGravity(true);
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.teleportTo(player.serverLevel(), X, Y + 5, Z + 22, 180, 8);
                double[] at = {0, -15, -9, 0, 13};
                for (int stage = 1; stage <= 4; stage++) {
                    var dragon = wild(player, kind, stage, BlockPos.containing(X + at[stage], Y, Z - (stage == 4 ? 4 : 0)), 40);
                    dragon.setNoAi(true);
                    dragon.rehearse(rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.NONE, player);
                }
            });
            then(20, () -> {});
            shot("stages_wild_" + kind.id());
            for (int stage = 0; stage <= 4; stage++) {
                int now = stage;
                there(8, player -> {
                    player.stopRiding();
                    clear(player);
                    for (var left : player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, player.getBoundingBox().inflate(120))) left.discard();
                    rpg.medievalrpg.mount.Stable.forget(player);
                    player.setNoGravity(false);
                    player.teleportTo(player.serverLevel(), X, Y, Z, 45, 0);
                    var mount = kind.mount().type().spawn(player.serverLevel(), BlockPos.containing(X, Y, Z), net.minecraft.world.entity.MobSpawnType.COMMAND);
                    mount.stage(now);
                    mount.tameWithName(player);
                    if (now > 0) mount.equipSaddle(new ItemStack(net.minecraft.world.item.Items.SADDLE), null);
                    if (now > 1) mount.setBodyArmorItem(new ItemStack(net.minecraft.world.item.Items.DIAMOND_HORSE_ARMOR));
                    mount.moveTo(X, Y, Z, 45, 0);
                    if (now > 0) player.startRiding(mount, true);
                });
                look(25, 45, 5);
                aside(3, 9 + 7 * rpg.medievalrpg.dragon.DragonStage.size(now), 62);
                shot("stages_own_" + kind.id() + "_" + now);
                if (now == 0) continue;
                then(1, () -> game.setCameraEntity(game.player));
                camera(1, CameraType.THIRD_PERSON_BACK, true);
                then(26, () -> game.options.keyJump.setDown(true));
                then(1, () -> {
                    game.options.keyJump.setDown(false);
                    game.options.keyUp.setDown(true);
                });
                look(1, 45, -20);
                then(12, () -> log("{} of stage {} has risen to {}", kind, now, game.player.getRootVehicle().getY() - Y));
                then(1, () -> log("and goes on at {} with {}", game.player.position(), game.player.getRootVehicle().getDeltaMovement()));
                shot("stages_back_" + kind.id() + "_" + now);
                camera(2, CameraType.FIRST_PERSON, true);
                shot("stages_eyes_" + kind.id() + "_" + now);
                aside(2, 12 + 9 * rpg.medievalrpg.dragon.DragonStage.size(now), 80);
                shot("stages_fly_" + kind.id() + "_" + now);
                then(1, () -> {
                    game.options.keyUp.setDown(false);
                    game.setCameraEntity(game.player);
                });
                camera(2, CameraType.FIRST_PERSON, true);
            }
            there(3, player -> rpg.medievalrpg.mount.Stable.act(player, rpg.medievalrpg.networking.MountPackets.LIST, player.getUUID()));
            then(8, () -> {});
            shot("stages_screen_" + kind.id());
            then(2, () -> game.setScreen(null));
        }
        there(2, player -> {
            player.stopRiding();
            clear(player);
            rpg.medievalrpg.mount.Stable.forget(player);
        });
    }

    /** The lairs of one kind, from the smallest to the largest, from above and from where one comes in. */
    private static void lairs(Minecraft game) {
        var only = System.getenv("MEDIEVALRPG_MOUNTS");
        String kind = only == null ? "fire" : only.split(",")[0];
        camera(1, CameraType.FIRST_PERSON, true);
        for (int stage = 1; stage <= 4; stage++) {
            String plan = "lair_" + kind + (stage == 4 ? "" : "_" + stage);
            var at = new BlockPos[1];
            there(180, player -> {
                clear(player);
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                at[0] = rpg.medievalrpg.stronghold.StrongholdStructure.nearest(player.serverLevel(), BlockPos.ZERO, rpg.medievalrpg.stronghold.StrongholdStructure.Kind.LAIR, plan, 24).orElse(null);
                log("{} at {}", plan, at[0]);
                if (at[0] != null) player.teleportTo(player.serverLevel(), at[0].getX() + 0.5, 180, at[0].getZ() + 0.5, 180, 40);
            });
            there(120, player -> {
                if (at[0] == null) return;
                player.serverLevel().getChunk(at[0].getX() >> 4, (at[0].getZ() + 8) >> 4);
                int y = player.serverLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, at[0].getX(), at[0].getZ() + 8);
                player.teleportTo(player.serverLevel(), at[0].getX() + 0.5, y + 34, at[0].getZ() + 50.5, 180, 38);
            });
            shot("lair_" + kind + "_" + stage);
        }
    }

    /** How a wild one walks and beats its wings, seen from its side a few instants apart. */
    private static void dragonMoves(Minecraft game) {
        var only = System.getenv("MEDIEVALRPG_MOUNTS");
        var kind = only == null ? rpg.medievalrpg.dragon.DragonKind.FIRE : rpg.medievalrpg.dragon.DragonKind.valueOf(only.toUpperCase(java.util.Locale.ROOT));
        camera(1, CameraType.FIRST_PERSON, true);
        there(8, player -> {
            player.stopRiding();
            clear(player);
            for (var left : player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, player.getBoundingBox().inflate(120))) left.discard();
            player.setNoGravity(true);
            player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            player.teleportTo(player.serverLevel(), X - 3, Y + 1.5, Z + 15, 180, -4);
            wild(player, kind, 4, BlockPos.containing(X + 9, Y, Z), 90);
        });
        there(12, player -> {
            dragon(player).rehearse(rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.NONE, player);
            dragon(player).getNavigation().moveTo(X - 14, Y, Z, 1.1);
        });
        for (int k = 0; k < 6; k++) {
            then(5, () -> {});
            shot("moves_walk_" + k);
        }
        there(20, player -> dragon(player).rehearse(rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.NONE, player));
        there(14, player -> dragon(player).kill());
        shot("moves_dying");
        then(38, () -> {});
        shot("moves_dead");
        there(50, player -> wild(player, kind, 4, BlockPos.containing(X - 6, Y, Z), 90));
        there(30, player -> {
            player.teleportTo(player.serverLevel(), X - 12, Y + 14, Z + 24, 200, 0);
            dragon(player).rehearse(rpg.medievalrpg.dragon.Dragon.State.RISE, rpg.medievalrpg.dragon.Dragon.Move.NONE, player);
        });
        for (int k = 0; k < 6; k++) {
            then(4, () -> {});
            shot("moves_fly_" + k);
        }
        there(1, DevTour::clear);
    }

    /** The wild dragons asleep, fighting and in the air, what they say, and a young one that grows. */
    private static void dragons(Minecraft game) {
        var only = System.getenv("MEDIEVALRPG_MOUNTS");
        camera(1, CameraType.FIRST_PERSON, true);
        command(1, "gamerule sendCommandFeedback false");
        for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) {
            if (only != null && !only.contains(kind.getSerializedName())) continue;
            var state = rpg.medievalrpg.dragon.Dragon.State.values();
            there(10, player -> {
                player.stopRiding();
                clear(player);
                for (var left : player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, player.getBoundingBox().inflate(120))) left.discard();
                become(player, "human", "warrior", 30);
                player.setNoGravity(true);
                player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                player.teleportTo(player.serverLevel(), X - 19, Y + 4, Z + 13, -124, 3);
                wild(player, kind, 4, BlockPos.containing(X, Y, Z), 80);
                var husk = EntityType.HUSK.create(player.serverLevel());
                husk.setNoAi(true);
                husk.moveTo(X - 13, Y, Z - 2, 0, 0);
                player.serverLevel().addFreshEntity(husk);
            });
            then(30, () -> {});
            shot("wild_" + kind.id() + "_sleep");
            Object[][] poses = {{"breath", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.BREATH, 34}, {"gust", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.GUST, 14}, {"slam", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.GUST, 30},
                    {"roar", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.ROAR, 26}, {"bite", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.BITE, 10}, {"stalk", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.NONE, 12},
                    {"stunned", rpg.medievalrpg.dragon.Dragon.State.STUNNED, rpg.medievalrpg.dragon.Dragon.Move.NONE, 20}, {"air", rpg.medievalrpg.dragon.Dragon.State.RISE, rpg.medievalrpg.dragon.Dragon.Move.NONE, 40}, {"dive", rpg.medievalrpg.dragon.Dragon.State.DIVE, rpg.medievalrpg.dragon.Dragon.Move.NONE, 34},
                    {"charge", rpg.medievalrpg.dragon.Dragon.State.GROUND, rpg.medievalrpg.dragon.Dragon.Move.CHARGE, 31}};
            for (var pose : poses) {
                there(4, player -> dragon(player).rehearse((rpg.medievalrpg.dragon.Dragon.State) pose[1], (rpg.medievalrpg.dragon.Dragon.Move) pose[2],
                        player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, player.getBoundingBox().inflate(60)).getFirst()));
                then((int) pose[3], () -> {
                    game.player.setYRot(-124);
                    game.player.setXRot(pose[0].equals("air") ? -26 : pose[0].equals("dive") ? -10 : 3);
                });
                shot("wild_" + kind.id() + "_" + pose[0]);
            }
            there(30, player -> dragon(player).kill());
            shot("wild_" + kind.id() + "_dying");
            then(34, () -> {});
            shot("wild_" + kind.id() + "_dead");
            camera(1, CameraType.FIRST_PERSON, false);
            there(6, player -> {
                clear(player);
                player.setNoGravity(false);
                player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                player.setShiftKeyDown(true);
                player.teleportTo(player.serverLevel(), X - 11, Y, Z + 11, -135, -6);
                wild(player, kind, 4, BlockPos.containing(X, Y, Z), 40);
            });
            there(8, player -> dragon(player).interact(player, net.minecraft.world.InteractionHand.MAIN_HAND));
            then(70, () -> {});
            shot("wild_" + kind.id() + "_talk");
            then(2, () -> {
                if (game.screen != null) game.screen.onClose();
            });
            camera(1, CameraType.FIRST_PERSON, true);
        }
        // Grown, with somebody on its back: up, onwards and breathing in flight.
        var ridden = only == null ? rpg.medievalrpg.dragon.DragonKind.ICE : rpg.medievalrpg.dragon.DragonKind.valueOf(only.toUpperCase(java.util.Locale.ROOT));
        there(4, player -> {
            clear(player);
            player.teleportTo(player.serverLevel(), X, Y, Z, 45, -10);
            player.setShiftKeyDown(false);
            var mount = ridden.mount().type().spawn(player.serverLevel(), BlockPos.containing(X, Y, Z), net.minecraft.world.entity.MobSpawnType.COMMAND);
            mount.setAge(0);
            mount.tameWithName(player);
            mount.equipSaddle(new ItemStack(net.minecraft.world.item.Items.SADDLE), null);
            mount.moveTo(X, Y, Z, 45, 0);
            player.startRiding(mount, true);
        });
        camera(2, CameraType.THIRD_PERSON_BACK, true);
        then(6, () -> game.options.keyJump.setDown(true));
        then(30, () -> {
            game.options.keyJump.setDown(false);
            game.options.keyUp.setDown(true);
        });
        look(1, 45, 0);
        then(14, () -> log("flying at {} with {}", game.player.position(), game.player.getRootVehicle().getDeltaMovement()));
        shot("dragon_flight");
        there(1, player -> log("breath in flight: {}", rpg.medievalrpg.mount.MountGifts.use(player)));
        camera(6, CameraType.THIRD_PERSON_FRONT, true);
        shot("dragon_flight_breath");
        then(1, () -> game.options.keyUp.setDown(false));
        camera(1, CameraType.FIRST_PERSON, true);
        there(8, player -> {
            player.stopRiding();
            clear(player);
            rpg.medievalrpg.mount.Stable.forget(player);
            player.teleportTo(player.serverLevel(), X, Y, Z + 3.4, 180, 24);
            int k = 0;
            for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) {
                rpg.medievalrpg.mount.Mount.hatch(player.serverLevel(), player, kind.mount(), new net.minecraft.world.phys.Vec3(X - 3.5 + 2 * k, Y, Z));
                player.serverLevel().setBlockAndUpdate(BlockPos.containing(X - 3.5 + 2 * k++, Y, Z - 2), rpg.medievalrpg.dragon.Dragons.egg(kind).defaultBlockState());
            }
        });
        then(6, () -> {});
        shot("dragon_young");
        there(2, player -> {
            clear(player);
            rpg.medievalrpg.mount.Stable.forget(player);
            player.setNoGravity(false);
        });
    }

    private static rpg.medievalrpg.dragon.Dragon dragon(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.dragon.Dragon.class, player.getBoundingBox().inflate(60)).getFirst();
    }

    /** What the villages of the world sell. */
    private static void stables(Minecraft game) {
        command(5, "time set noon", "weather clear", "gamemode creative");
        camera(1, CameraType.FIRST_PERSON, true);
        var found = new java.util.ArrayList<rpg.medievalrpg.village.Settlement>();
        // MEDIEVALRPG_STABLES=gnome builds a village of that race and looks only at it.
        var wanted = System.getenv("MEDIEVALRPG_STABLES");
        if (wanted != null) command(300, "rpg settlements build medievalrpg:" + wanted);
        there(10, player -> {
            var races = new java.util.HashSet<ResourceLocation>();
            rpg.medievalrpg.village.Settlements.get(player.serverLevel()).all().stream().sorted(java.util.Comparator.comparingDouble(village -> village.center.distSqr(player.blockPosition())))
                    .filter(village -> wanted == null || village.race.getPath().equals(wanted)).filter(village -> village.great() || races.add(village.race)).forEach(found::add);
            log("{} villages with stables", found.size());
        });
        for (int k = 0; k < 6; k++) {
            int number = k;
            there(120, player -> {
                player.setNoGravity(true);
                if (number >= found.size()) return;
                var at = found.get(number).center;
                player.teleportTo(player.serverLevel(), at.getX() + 0.5, at.getY() + 14, at.getZ() + 0.5, 180, 58);
            });
            there(15, player -> {
                if (number >= found.size()) return;
                var village = found.get(number);
                var sold = player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.mount.Mount.class, new net.minecraft.world.phys.AABB(village.center).inflate(60), mount -> mount.price() > 0);
                log("{} sells {}", village.race, sold.stream().map(mount -> mount.kind() + " at " + mount.blockPosition()).toList());
                if (sold.isEmpty()) return;
                var front = net.minecraft.world.phys.Vec3.directionFromRotation(0, sold.getFirst().getYRot());
                var eye = sold.getFirst().position().add(front.scale(7)).add(front.yRot(1.57F).scale(3)).add(0, 2.2, 0);
                player.teleportTo(player.serverLevel(), eye.x, eye.y, eye.z, 0, 0);
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, sold.getFirst().position().add(0, 1.2, 0));
            });
            shot("stable_" + k);
        }
        there(2, player -> player.setNoGravity(false));
        command(2, "gamemode survival");
    }

    /** The caravan of every race, still, on the platform. */
    private static void carts(Minecraft game) {
        // Away from what other tours leave behind.
        double x = X + 700;
        command(80, "gamemode creative", "time set 4000", "tp @s " + x + " " + (Y + 2) + " " + Z);
        command(10, "fill 6700 219 6000 6730 219 6030 minecraft:grass_block");
        camera(1, CameraType.FIRST_PERSON, true);
        var races = List.of("human", "elf", "dwarf", "dark_elf", "orc", "goblin", "giant", "gnome", "beastfolk");
        for (int k = 0; k < races.size(); k++) {
            var race = id(races.get(k));
            var convoy = new rpg.medievalrpg.caravan.Convoy[1];
            then(1, () -> game.setScreen(null));
            there(20, player -> {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                convoy[0] = rpg.medievalrpg.caravan.Convoy.form(player.serverLevel(), BlockPos.ZERO, race, BlockPos.containing(x, Y, Z), 90);
                convoy[0].load(4);
                player.teleportTo(player.serverLevel(), x - 1.5, Y + 0.6, Z + 6, 197, 8);
            });
            shot("cart_" + races.get(k));
            if (k == 0) {
                there(12, player -> player.teleportTo(player.serverLevel(), x + 7.5, Y + 1.6, Z - 3.5, 50, 20));
                shot("cart_behind");
                command(2, "time set 18000");
                there(12, player -> player.teleportTo(player.serverLevel(), x - 3, Y + 0.8, Z - 5, -40, 6));
                shot("cart_night");
                command(2, "time set 4000");
            }
            there(5, player -> convoy[0].disband());
        }
    }

    /** A caravan of the nearest village: by the storehouse, while it is loaded and on its way. */
    private static void caravans(Minecraft game) {
        command(5, "time set 1500", "weather clear", "gamemode spectator", "gamerule doDaylightCycle true");
        camera(1, CameraType.FIRST_PERSON, true);
        var wanted = System.getenv("MEDIEVALRPG_STABLES");
        there(160, player -> {
            var level = player.serverLevel();
            var village = rpg.medievalrpg.village.Settlements.get(level).all().stream().filter(one -> !one.great() && !one.habitat.underground() && rpg.medievalrpg.npc.NpcCaravans.describe(level).stream().anyMatch(line -> line.startsWith(one.center.toShortString())) && (wanted == null || one.race.getPath().equals(wanted)))
                    .min(java.util.Comparator.comparingDouble(one -> one.center.distSqr(player.blockPosition()))).orElse(null);
            log("caravan of {}", village == null ? null : village.race + " " + village.center);
            if (village != null) player.teleportTo(level, village.center.getX(), village.center.getY() + 25, village.center.getZ(), 0, 60);
        });
        command(20, "rpg caravans send");
        then(1, () -> game.setScreen(null));
        for (int k = 0; k < 10; k++) {
            int number = k;
            there(k == 0 ? 20 : 12, player -> {
                var level = player.serverLevel();
                var cart = level.getEntitiesOfClass(rpg.medievalrpg.caravan.CaravanCart.class, player.getBoundingBox().inflate(110)).stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
                log("cart {} at {} {}", number, cart == null ? null : cart.position(), rpg.medievalrpg.npc.NpcCaravans.describe(level));
                if (cart == null) return;
                var way = net.minecraft.world.phys.Vec3.directionFromRotation(0, cart.getYRot());
                var eye = cart.position().add(way.scale(number % 2 == 0 ? 6 : -5)).add(way.yRot(number % 4 < 2 ? 1.57F : -1.57F).scale(6)).add(0, 3.2, 0);
                player.teleportTo(level, eye.x, eye.y - 1.62, eye.z, 0, 0);
                player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, cart.position().add(way).add(0, 1, 0));
            });
            shot("caravan_" + k);
            then(k < 2 ? 20 : k == 2 ? 840 : 60, () -> {});
        }
        command(2, "gamerule doDaylightCycle false", "gamemode survival");
    }

    /** The mod's own lamps, wells and gardens, used in human villages when CTOV is not installed. */
    private static void decor(Minecraft game) {
        double x = X + 700;
        command(80, "gamemode creative", "time set 4000", "tp @s " + x + " " + (Y + 2) + " " + Z);
        command(10, "fill 6700 219 6000 6740 219 6030 minecraft:grass_block", "fill 6700 220 6000 6740 226 6030 minecraft:air");
        camera(1, CameraType.FIRST_PERSON, true);
        then(1, () -> game.setScreen(null));
        there(60, player -> {
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            var names = List.of("lamp_1", "lamp_2", "lamp_3", "lamp_4", "lamp_5", "bench", "well", "fountain", "flowerbed", "campfire_2");
            for (int k = 0; k < names.size(); k++) {
                var at = new BlockPos(6703 + k % 5 * 7, 220, k < 5 ? 6006 : 6012);
                rpg.medievalrpg.village.VillageDecor.place(player.serverLevel(), names.get(k), at, net.minecraft.world.level.block.Rotation.NONE, 2);
            }
            player.teleportTo(player.serverLevel(), 6718.5, 224, 6023.5, 180, 22);
        });
        shot("decor_day");
        there(15, player -> player.teleportTo(player.serverLevel(), 6715, 222.5, 6019, 170, 18));
        shot("decor_near");
        command(20, "time set 18000");
        there(15, player -> player.teleportTo(player.serverLevel(), 6718.5, 224, 6023.5, 180, 22));
        shot("decor_night");
        command(2, "time set 4000");
        then(5, () -> {
            var ids = List.of(java.util.UUID.randomUUID(), java.util.UUID.randomUUID(), java.util.UUID.randomUUID());
            var at = game.player.blockPosition();
            ErrandClient.targets = new rpg.medievalrpg.networking.ErrandPackets.Targets(List.of(
                    new rpg.medievalrpg.networking.ErrandPackets.Target(ids.get(0), at.offset(-180, 0, 160), "", 0),
                    new rpg.medievalrpg.networking.ErrandPackets.Target(ids.get(1), at.offset(12, 0, -30), "", 1)));
            var types = List.of("explore", "visit", "gather");
            var labels = List.of("6500, 6200", "Berta", "item.minecraft.wheat");
            var mine = new java.util.ArrayList<rpg.medievalrpg.networking.ErrandPackets.View>();
            for (int k = 0; k < 3; k++) mine.add(new rpg.medievalrpg.networking.ErrandPackets.View(ids.get(k), types.get(k), new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.PAPER),
                    labels.get(k), k == 2 ? 8 : 1, 0, 120, 30, rpg.medievalrpg.npc.NpcErrands.State.IN_PROGRESS.ordinal(), 900, "Anselmo", k == 0 ? 1 : -1, k == 0 ? 10 : 0, ""));
            game.setScreen(new ErrandScreen(new rpg.medievalrpg.networking.ErrandPackets.Journal(-1, "", List.of(), mine, 3, java.util.Optional.empty())));
        });
        shot("errands");
        then(1, () -> game.setScreen(null));
    }

    /** The whole journey of a caravan, with the clock four times as fast; the log says where it is. */
    private static void trek(Minecraft game) {
        command(5, "time set 1500", "weather clear", "gamemode spectator");
        camera(1, CameraType.FIRST_PERSON, true);
        there(120, player -> player.teleportTo(player.serverLevel(), 72, 125, 120, 0, 60));
        command(5, "rpg caravans send now", "tick rate 80");
        then(1, () -> game.setScreen(null));
        for (int k = 0; k < 45; k++) {
            there(18, player -> {
                var level = player.serverLevel();
                var cart = level.getEntitiesOfClass(rpg.medievalrpg.caravan.CaravanCart.class, player.getBoundingBox().inflate(110)).stream().min(java.util.Comparator.comparingDouble(player::distanceToSqr)).orElse(null);
                log("trek {} load {} {}", cart == null ? null : cart.position(), cart == null ? 0 : cart.load(), rpg.medievalrpg.npc.NpcCaravans.describe(level).stream().filter(line -> !line.contains("HOME")).toList());
                if (cart != null) player.teleportTo(level, cart.getX(), cart.getY() + 14, cart.getZ() + 9, 180, 55);
            });
            if (k % 5 == 4) shot("trek_" + k / 5);
        }
        command(2, "tick rate 20", "gamemode survival");
    }

    /** A rabbit leaping, first alone and then onto a husk; the log says how far each went. */
    private static void leap(Minecraft game) {
        camera(1, CameraType.THIRD_PERSON_BACK, true);
        for (boolean alone : new boolean[]{true, false}) {
            there(90, player -> {
                clear(player);
                become(player, "beastfolk", "warrior", 30, CharacterAppearance.DEFAULT.withBreed(Breed.RABBIT));
                player.teleportTo(player.serverLevel(), X, Y, Z, 25, 15);
                show(player);
                if (alone) return;
                var husk = EntityType.HUSK.create(player.serverLevel());
                var at = player.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, 25).scale(5));
                husk.moveTo(at.x, Y, at.z, 180, 0);
                husk.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED).setBaseValue(0);
                player.serverLevel().addFreshEntity(husk);
            });
            there(8, player -> rpg.medievalrpg.player.character.RabbitLeap.use(player));
            shot(alone ? "leap" : "leap_kick");
            there(30, player -> {});
            there(1, player -> {
                double way = Math.hypot(player.getX() - X, player.getZ() - Z);
                var husks = player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class, player.getBoundingBox().inflate(30));
                LogUtils.getLogger().info("Leap: {} blocks, health {} of {}, husks {}", way, player.getHealth(), player.getMaxHealth(),
                        husks.stream().map(husk -> Math.hypot(husk.getX() - X, husk.getZ() - Z) + " with " + husk.getHealth()).toList());
            });
        }
    }

    /** Every class in iron from the front and from behind, every armour on a few classes, every race, and the window. */
    /** The map of the war with villages of both sides, and an army of the Legion in the nearest. */
    private static void war(Minecraft game) {
        there(20, player -> {
            become(player, "human", "warrior", 20);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 100_000, 9));
        });
        then(20, () -> game.setScreen(new WarScreen(new rpg.medievalrpg.networking.WarPackets.Chart(List.of(
                place("Valdeoro", "human", 300, 200, 0), place("Piedrahonda", "dwarf", 900, -500, 0), place("Hojaluna", "elf", -700, 300, 4),
                place("Barrofresco", "goblin", 100, 900, 1), place("Cumbregris", "giant", -400, -800, 0), place("Altarreal, Capital", "", 1_500, 700, 2),
                place("Umbra, Capital Malvada", "", -1_600, -600, 3)), 384))));
        then(20, () -> point(game, 40, 40));
        shot("war_map");
        then(5, () -> game.setScreen(null));
        command(10, "rpg settlements attack 0", "gamemode creative");
        there(20, player -> rpg.medievalrpg.village.Settlements.get(player.serverLevel()).all().stream().filter(village -> !village.great())
                .min(java.util.Comparator.comparingDouble(village -> village.center.distSqr(player.blockPosition()))).ifPresent(village -> {
                    player.setNoGravity(true);
                    player.teleportTo(village.center.getX() - 15, village.center.getY() + 11, village.center.getZ() - 15);
                }));
        look(20, -45, 32);
        then(260, () -> {});
        shot("war_battle");
        for (int k = 0; k < 6; k++) {
            command(5, "tick sprint 200");
            there(70, player -> log("army {}", player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.stronghold.Renegade.class, player.getBoundingBox().inflate(90)).stream()
                    .map(one -> one.role() + " " + (int) Math.hypot(one.getX() - player.getX() - 15, one.getZ() - player.getZ() - 15) + " " + one.getBlockY() + (one.getTarget() == null ? "" : "!")).toList()));
        }
        shot("war_battle_2");
        there(10, player -> player.setNoGravity(false));
    }

    /** The feast of the nearest village: its square, a stall, the board, the goods and the three games. */
    private static void festival(Minecraft game) {
        var stall = new BlockPos[1];
        command(5, "time set 3000", "weather clear", "gamemode survival");
        there(20, player -> {
            become(player, "human", "warrior", 20);
            player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.DAMAGE_RESISTANCE, 100_000, 9));
        });
        then(5, () -> game.setScreen(null));
        there(200, player -> feasting(player).ifPresent(village -> player.teleportTo(village.spawn().getX() + 0.5, village.spawn().getY(), village.spawn().getZ() + 0.5)));
        there(200, player -> feasting(player).ifPresent(village -> rpg.medievalrpg.npc.Festival.begin(player.serverLevel(), village, 12_000)));
        there(20, player -> feasting(player).ifPresent(village -> {
            player.setNoGravity(true);
            player.teleportTo(village.center.getX() - 15, village.center.getY() + 11, village.center.getZ() - 15);
            stall[0] = counter(player.serverLevel(), village.center);
            log("the feast of {} at {}, stall at {}", village.race, village.center, stall[0]);
        }));
        look(40, -45, 32);
        shot("festival_square");
        there(5, player -> feasting(player).ifPresent(village -> player.teleportTo(village.center.getX() + 0.5, village.center.getY() + 17, village.center.getZ() + 0.5)));
        look(20, 180, 90);
        shot("festival_above");
        there(20, player -> {
            player.setNoGravity(false);
            if (stall[0] == null) return;
            var front = player.serverLevel().getBlockState(stall[0]).getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING);
            var at = stall[0].relative(front, 4);
            player.teleportTo(player.serverLevel(), at.getX() + 0.5, at.getY(), at.getZ() + 0.5, front.getOpposite().toYRot(), 5);
        });
        shot("festival_stall");
        for (int what : new int[]{-2, rpg.medievalrpg.networking.FestivalPackets.GOODS, 0, 1, 2}) {
            there(what == 0 ? 60 : what == 2 ? 130 : 20, player -> {
                if (stall[0] == null) return;
                var state = player.serverLevel().getBlockState(stall[0]);
                if (what == -2) state.useWithoutItem(player.serverLevel(), player, new net.minecraft.world.phys.BlockHitResult(stall[0].getCenter(), Direction.UP, stall[0], false));
                else rpg.medievalrpg.npc.FestivalGoods.choose(player, stall[0], what);
            });
            if (what >= 0) there(what == 1 ? 10 : 25, player -> feasting(player).ifPresent(village -> player.teleportTo(player.serverLevel(), village.spawn().getX() + 0.5, village.spawn().getY(), village.spawn().getZ() + 0.5, 180, what == 0 ? -20 : 0)));
            shot("festival_" + (what == -2 ? "board" : what < 0 ? "goods" : "game_" + what));
            then(3, () -> {
                if (game.screen != null) game.player.closeContainer();
                game.setScreen(null);
            });
            if (what < 0) continue;
            // The next game waits for this one to end: the feast begins again.
            there(10, player -> feasting(player).ifPresent(village -> {
                rpg.medievalrpg.npc.Festival.end(player.serverLevel(), village.center);
                rpg.medievalrpg.npc.Festival.begin(player.serverLevel(), village, 12_000);
            }));
            there(10, player -> feasting(player).ifPresent(village -> {
                stall[0] = counter(player.serverLevel(), village.center);
                if (stall[0] != null) player.teleportTo(stall[0].getX() + 0.5, stall[0].getY() + 1, stall[0].getZ() + 0.5);
            }));
        }
        there(20, player -> feasting(player).ifPresent(village -> rpg.medievalrpg.npc.Festival.end(player.serverLevel(), village.center)));
    }

    /** Every sound of the mod and every piece of music, told in the log: to be run with ALSOFT_DRIVERS=null. */
    private static void music(Minecraft game, boolean quick) {
        var master = game.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MASTER);
        var music = game.options.getSoundSourceOptionInstance(net.minecraft.sounds.SoundSource.MUSIC);
        double was = master.get(), wasMusic = music.get();
        then(5, () -> {
            master.set(1.0);
            music.set(0.5);
            game.setScreen(null);
        });
        if (!quick) for (var sound : rpg.medievalrpg.sound.ModSounds.all()) {
            if (sound.getLocation().getPath().startsWith("music.")) continue;
            var played = new net.minecraft.client.resources.sounds.SoundInstance[1];
            then(1, () -> game.getSoundManager().play(played[0] = net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(sound, 1)));
            then(2, () -> log("sound {} {}, {}", sound.getLocation().getPath(), game.getSoundManager().isActive(played[0]) ? "plays" : "IS NOT HEARD", game.getSoundManager().getDebugString()));
        }
        if (!quick) for (var mood : rpg.medievalrpg.sound.Mood.values()) {
            then(1, () -> MusicClient.hear(mood));
            then(30, () -> log("music, begun {}", MusicClient.playing()));
            then(80, () -> log("music, later {}", MusicClient.playing()));
        }
        then(5, () -> game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.DISPLAY)));
        shot("display");
        then(5, () -> game.setScreen(null));
        // And now as in a game: the feast of a village, and a lord who attacks there.
        there(5, player -> become(player, "human", "warrior", 20));
        command(5, "gamemode survival", "effect give @s minecraft:resistance 600 9");
        there(5, player -> feasting(player).ifPresent(village -> player.teleportTo(village.spawn().getX() + 0.5, village.spawn().getY(), village.spawn().getZ() + 0.5)));
        then(5, () -> game.setScreen(null));
        there(60, player -> feasting(player).ifPresent(village -> rpg.medievalrpg.npc.Festival.begin(player.serverLevel(), village, 12_000)));
        for (int k = 0; k < 6; k++) {
            then(20, () -> log("at the feast {}", MusicClient.playing()));
            there(1, player -> log("lords {}", player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.stronghold.Lord.class, player.getBoundingBox().inflate(60)).stream()
                    .map(lord -> lord.kind() + " " + (int) lord.distanceTo(player) + " after " + lord.getTarget()).toList()));
        }
        command(5, "summon medievalrpg:warlord ~3 ~ ~");
        then(80, () -> log("before a lord {}", MusicClient.playing()));
        command(5, "kill @e[type=medievalrpg:warlord]");
        then(60, () -> log("just after {}", MusicClient.playing()));
        then(400, () -> log("a while after {}", MusicClient.playing()));
        there(5, player -> feasting(player).ifPresent(village -> rpg.medievalrpg.npc.Festival.end(player.serverLevel(), village.center)));
        then(120, () -> log("the feast over {}", MusicClient.playing()));
        then(1, () -> {
            master.set(was);
            music.set(wasMusic);
        });
    }

    /** The square of the nearest village of each race on its feast day, from above. */
    private static void feasts(Minecraft game) {
        command(5, "time set 3000", "weather clear", "gamemode spectator");
        then(5, () -> game.setScreen(null));
        var found = new java.util.ArrayList<rpg.medievalrpg.village.Settlement>();
        there(10, player -> {
            var races = new java.util.HashSet<net.minecraft.resources.ResourceLocation>();
            rpg.medievalrpg.village.Settlements.get(player.serverLevel()).all().stream().filter(village -> rpg.medievalrpg.npc.Festival.peaceful(player.serverLevel(), village.center))
                    .sorted(java.util.Comparator.comparingDouble(village -> village.center.distSqr(player.blockPosition()))).filter(village -> races.add(village.race)).forEach(found::add);
            log("{} villages to dress", found.size());
        });
        for (int k = 0; k < 8; k++) {
            int number = k;
            there(5, player -> {
                if (number >= found.size()) return;
                var at = found.get(number).center;
                player.teleportTo(player.serverLevel(), at.getX() + 0.5, at.getY() + 19, at.getZ() + 14.5, 180, 58);
            });
            there(90, player -> {
                if (number < found.size()) rpg.medievalrpg.npc.Festival.begin(player.serverLevel(), found.get(number), 12_000);
            });
            there(20, player -> {
                if (number >= found.size()) return;
                log("feast number {}: {}", number, found.get(number).race);
                counter(player.serverLevel(), found.get(number).center);
            });
            shot("feast_" + k);
            there(2, player -> {
                if (number < found.size()) rpg.medievalrpg.npc.Festival.end(player.serverLevel(), found.get(number).center);
            });
        }
    }

    /** One of the counters of the feast, having told where they all are. */
    @org.jetbrains.annotations.Nullable
    private static BlockPos counter(net.minecraft.server.level.ServerLevel level, BlockPos center) {
        BlockPos first = null;
        for (var pos : BlockPos.betweenClosed(center.offset(-18, -4, -18), center.offset(18, 6, 18))) {
            var state = level.getBlockState(pos);
            if (!net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(state.getBlock()).getPath().equals("festival_stall")) continue;
            if (first == null) first = pos.immutable();
            log("counter at {} looking {}", pos.subtract(center), state.getValue(net.minecraft.world.level.block.HorizontalDirectionalBlock.FACING));
        }
        return first;
    }

    private static java.util.Optional<rpg.medievalrpg.village.Settlement> feasting(net.minecraft.server.level.ServerPlayer player) {
        return rpg.medievalrpg.village.Settlements.get(player.serverLevel()).all().stream().filter(village -> !village.great() && rpg.medievalrpg.npc.Festival.peaceful(player.serverLevel(), village.center))
                .min(java.util.Comparator.comparingDouble(village -> village.center.distSqr(player.blockPosition())));
    }

    private static void party(Minecraft game) {
        then(20, () -> {
            var you = new rpg.medievalrpg.networking.PartyPackets.Member(game.player.getUUID(), "Lidia", 0, 30, 34, 12);
            rpg.medievalrpg.networking.PartyPackets.show(new rpg.medievalrpg.networking.PartyPackets.State(List.of(you, mate("Bruno", 3, 38, 40, 18), mate("Alcaudón", 54, 9, 26, 9),
                    mate("Mirto", -1, 20, 40, 21), mate("Zarza", -2, 0, 0, 0)), ""));
        });
        shot("party_hud");
        then(5, () -> game.setScreen(new PartyScreen()));
        shot("party_screen");
        then(5, () -> rpg.medievalrpg.networking.PartyPackets.show(new rpg.medievalrpg.networking.PartyPackets.State(List.of(), "Alcaudón")));
        shot("party_asked");
        then(5, () -> game.setScreen(null));
    }

    private static rpg.medievalrpg.networking.PartyPackets.Member mate(String name, int far, int health, int most, int level) {
        return new rpg.medievalrpg.networking.PartyPackets.Member(java.util.UUID.nameUUIDFromBytes(name.getBytes(java.nio.charset.StandardCharsets.UTF_8)), name, far, health, most, level);
    }

    private static rpg.medievalrpg.networking.WarPackets.Place place(String name, String race, int x, int z, int state) {
        return new rpg.medievalrpg.networking.WarPackets.Place(name, race, new BlockPos(x, 70, z), state);
    }

    private static void trinkets(Minecraft game) {
        String[][] sets = {
                {"straw_hat healing_pendant archer_bracer gardener_gloves fisher_ring miner_ring forge_apron innkeeper_spoon rabbit_charm travelers_cloak", "human archer"},
                {"explorer_hat tooth_necklace spiked_bracelet builder_gloves giant_ring signet_ring scaffold_harness rider_belt hourglass gliding_cape", "dwarf warrior"},
                {"flower_crown pearl_necklace festival_bracelet venom_ring frost_ring leaf_brooch runner_sash night_cloak", "elf druid"},
                {"feathered_cap guild_medal gladiator_bracelet boxing_gloves militia_tabard champion_belt champion_relic war_cape", "human knight"},
                {"monocle sun_amulet storm_bracelet thief_gloves ember_ring blood_ring captain_coat potion_belt lucky_coin", "gnome engineer"},
                {"fallen_crown everflame_pendant claw_bracelet molten_gloves piglin_ring troll_hide rune_belt soul_lantern", "orc warrior"},
                {"plague_mask bone_trophy silk_gloves fur_mantle coin_pouch goblin_firecracker", "goblin assassin"},
                {"straw_hat moon_amulet storm_bracelet echo_charm war_cape potion_belt", "giant paladin"},
                {"explorer_hat pearl_necklace festival_bracelet tide_conch gliding_cape", "beastfolk ranger"},
                {"feathered_cap sun_amulet claw_bracelet cloud_feather night_cloak champion_belt", "dark_elf sorcerer"}};
        there(4, player -> player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8));
        command(4, "difficulty peaceful", "effect clear @s", "time set noon", "weather clear", "kill @e[type=!player]");
        command(30, "kill @e[type=!player]");
        then(30, () -> game.options.fov().set(38));
        boolean few = System.getenv("MEDIEVALRPG_DEVTOUR").contains("few");
        for (int i = few ? 3 : 0; i < (few ? 4 : sets.length); i++) for (int pass = 0; pass < (few ? 1 : 3); pass++) {
            // As they are, with armour, and with their own skin and armour.
            if (pass > 0 && i % 3 != 0) continue;
            int kind = pass;
            var set = sets[i];
            there(6, player -> {
                clear(player);
                var who = set[1].split(" ");
                become(player, who[0], who[1], 30);
                if (kind > 0) show(player, set("minecraft:iron"));
                else show(player);
                adorn(player, set[0].split(" "));
                player.getInventory().items.clear();
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
            });
            if (kind == 2) then(6, () -> press(game, "model.game", AppearanceScreen.Tab.CHARACTER));
            String name = "trinket_" + i + (kind == 0 ? "" : kind == 1 ? "_armour" : "_skin");
            camera(6, CameraType.THIRD_PERSON_FRONT, true);
            then(8, () -> {});
            shot(name + "_front");
            camera(1, CameraType.THIRD_PERSON_BACK, true);
            then(3, () -> {});
            shot(name + "_back");
            camera(1, CameraType.FIRST_PERSON, false);
            then(6, () -> {});
            if (i < 5) shot(name + "_hand");
            if (kind == 2) then(6, () -> press(game, "model.mod", AppearanceScreen.Tab.CHARACTER));
        }
        then(1, () -> game.options.fov().set(70));
        // The slots and what is said of one.
        then(4, () -> game.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(game.player)));
        shot("trinket_inventory");
        then(4, () -> game.setScreen(null));
        then(4, () -> {
            for (var key : game.options.keyMappings) if (key.getName().equals("key.curios.open.desc")) {
                log("the accessories open with {}", key.getTranslatedKeyMessage().getString());
                net.minecraft.client.KeyMapping.click(key.getKey());
            }
        });
        then(12, () -> {});
        shot("trinket_slots");
        // Over the medal, to read what is said of it.
        then(6, () -> point(game, 270, 215));
        shot("trinket_said");
        then(2, () -> game.setScreen(null));
        // Gliding, with the key of the jump held.
        there(6, player -> {
            become(player, "elf", "ranger", 30);
            adorn(player, "gliding_cape", "straw_hat");
            player.teleportTo(player.serverLevel(), X, Y + 40, Z, 0, 12);
        });
        camera(1, CameraType.THIRD_PERSON_BACK, true);
        then(8, () -> game.options.keyJump.setDown(true));
        then(25, () -> log("glides at {} with {}", game.player.position(), game.player.getDeltaMovement()));
        shot("trinket_glide");
        camera(8, CameraType.THIRD_PERSON_FRONT, true);
        shot("trinket_glide_front");
        then(2, () -> game.options.keyJump.setDown(false));
        there(4, player -> {
            clear(player);
            become(player, "gnome", "engineer", 30);
            adorn(player);
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
            var legs = new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.armor(net.minecraft.world.entity.EquipmentSlot.LEGS));
            legs.set(rpg.medievalrpg.gadget.Gadgets.FITTED.get(), rpg.medievalrpg.gadget.Gadget.STEAM_THRUSTERS);
            player.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, legs);
        });
        then(20, () -> {});
        shot("thrusters_front");
        camera(1, CameraType.THIRD_PERSON_BACK, true);
        shot("thrusters_back");
        then(4, () -> game.setScreen(ManualScreen.at(rpg.medievalrpg.manual.ManualChapter.ACCESSORIES)));
        shot("trinket_manual");
        then(2, () -> game.setScreen(null));
    }

    /** Puts on what is said, and takes off the rest. */
    private static void adorn(ServerPlayer player, String... names) {
        var slots = top.theillusivec4.curios.api.CuriosApi.getCuriosInventory(player).orElseThrow().getCurios();
        for (var handler : slots.values()) for (int i = 0; i < handler.getSlots(); i++) handler.getStacks().setStackInSlot(i, net.minecraft.world.item.ItemStack.EMPTY);
        for (var name : names) {
            var stack = new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("medievalrpg", name)));
            boolean on = false;
            for (var entry : slots.entrySet()) {
                if (entry.getKey().equals("curio") || !stack.is(net.minecraft.tags.TagKey.create(net.minecraft.core.registries.Registries.ITEM, net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("curios", entry.getKey())))) continue;
                for (int i = 0; i < entry.getValue().getSlots() && !on; i++) if (entry.getValue().getStacks().getStackInSlot(i).isEmpty()) {
                    entry.getValue().getStacks().setStackInSlot(i, stack);
                    on = true;
                }
            }
            if (!on) log("no room for {} ({})", name, stack);
        }
    }

    private static void press(Minecraft game, String name, AppearanceScreen.Tab tab) {
        game.setScreen(AppearanceScreen.at(tab));
        press(game, name);
        game.setScreen(null);
    }

    private static void looks(Minecraft game) {
        String[] kinds = {"minecraft:leather", "minecraft:chainmail", "minecraft:golden", "minecraft:diamond", "minecraft:netherite", "medievalrpg:scrap", "medievalrpg:hunter"};
        camera(1, CameraType.THIRD_PERSON_FRONT, true);
        for (var archetype : new String[]{"warrior", "knight", "paladin", "archer", "ranger", "assassin", "mage", "sorcerer", "cleric", "druid", "engineer"}) {
            there(12, player -> {
                clear(player);
                become(player, archetype.equals("engineer") ? "gnome" : "human", archetype, 30);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                show(player, set("minecraft:iron"));
            });
            shot("look_" + archetype + "_front");
            camera(4, CameraType.THIRD_PERSON_BACK, true);
            shot("look_" + archetype + "_back");
            camera(1, CameraType.THIRD_PERSON_FRONT, true);
        }
        there(12, player -> {
            become(player, "human", "sorcerer", 30);
            show(player);
        });
        shot("plain_sorcerer");
        for (var archetype : new String[]{"knight", "mage", "assassin"}) {
            for (var kind : kinds) {
                there(10, player -> {
                    become(player, "human", archetype, 30);
                    show(player, set(kind));
                });
                shot("kind_" + archetype + "_" + kind.substring(kind.indexOf(':') + 1));
            }
        }
        String[][] races = {{"dwarf", "warrior"}, {"elf", "druid"}, {"dark_elf", "sorcerer"}, {"orc", "knight"}, {"goblin", "assassin"}, {"giant", "paladin"}, {"beastfolk", "ranger"}, {"dwarf", "mage"},
                {"goblin", "knight"}, {"beastfolk", "knight"}, {"orc", "assassin"}, {"gnome", "engineer"}};
        for (var one : races) {
            there(12, player -> {
                become(player, one[0], one[1], 30);
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
                show(player, set("minecraft:diamond"));
            });
            shot("body_" + one[0] + "_" + one[1]);
        }
        there(12, player -> {
            become(player, "human", "knight", 30);
            player.getInventory().clearContent();
            show(player, set("minecraft:iron"));
        });
        then(1, () -> {
            for (var item : new Item[]{Items.LEATHER_HELMET, Items.IRON_CHESTPLATE, Items.GOLDEN_LEGGINGS, Items.DIAMOND_BOOTS, Items.NETHERITE_HELMET}) {
                log("icon of {}: {}", item, rpg.medievalrpg.client.model.ArmorLooks.icon((ArmorItem) item).stream().map(Integer::toHexString).toList());
            }
        });
        for (var tab : AppearanceScreen.Tab.values()) {
            then(12, () -> game.setScreen(AppearanceScreen.at(tab)));
            shot("window_" + tab.name().toLowerCase(java.util.Locale.ROOT));
        }
        then(4, () -> game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.WARDROBE)));
        for (int[] at : new int[][]{{842, 172}, {546, 172}, {1, 1}}) {
            then(6, () -> point(game, at[0], at[1]));
            if (at[0] > 1) shot("window_over_" + at[0]);
        }
        then(8, () -> game.setScreen(ManualScreen.at(rpg.medievalrpg.manual.ManualChapter.APPEARANCE)));
        shot("window_manual");
        // The buttons themselves, up to what everybody is told.
        then(8, () -> game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.CHARACTER)));
        for (var name : new String[]{"model.game", "model.mod", "motion.game", "motion.mod"}) {
            then(8, () -> press(game, name));
            then(1, () -> log("{}: {}", name, rpg.medievalrpg.networking.RaceLooks.look(game.player.getId()).map(look -> look.ownSkin() + " " + look.gameMotion())));
            shot("press_" + name.replace('.', '_'));
        }
        then(8, () -> game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.WARDROBE)));
        then(8, () -> press(game, "class_clothes"));
        then(1, () -> log("class clothes: {}", rpg.medievalrpg.networking.RaceLooks.look(game.player.getId()).map(rpg.medievalrpg.networking.RaceLooks.PlayerLook::outfit)));
        shot("press_class_clothes");
        there(8, player -> show(player, set("minecraft:iron")));
        then(2, () -> game.setScreen(null));
        // The same player, with the animations of the game and then with their own skin.
        for (int step = 0; step < 3; step++) {
            int now = step;
            then(8, () -> rpg.medievalrpg.networking.RaceLooks.drawAs(now == 2, now == 1));
            then(6, () -> {
                game.options.keyUp.setDown(true);
                game.options.keyAttack.setDown(true);
            });
            shot("drawn_" + new String[]{"mod", "game_motion", "own_skin"}[now]);
            then(2, () -> {
                game.options.keyUp.setDown(false);
                game.options.keyAttack.setDown(false);
            });
            camera(4, CameraType.FIRST_PERSON, false);
            shot("hand_" + new String[]{"mod", "game_motion", "own_skin"}[now]);
            camera(1, CameraType.THIRD_PERSON_FRONT, true);
        }
        then(12, () -> game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.WARDROBE)));
        shot("window_own_skin");
        then(5, () -> {
            game.setScreen(null);
            rpg.medievalrpg.networking.RaceLooks.drawAs(false, false);
        });
        then(10, () -> game.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(game.player)));
        shot("window_inventory");
        then(5, () -> game.setScreen(null));
    }

    private static void clear(ServerPlayer player) {
        for (var entity : player.serverLevel().getEntities(player, player.getBoundingBox().inflate(60))) entity.discard();
    }

    private static SteamRobot robot(ServerPlayer player) {
        return player.serverLevel().getEntitiesOfClass(SteamRobot.class, player.getBoundingBox().inflate(40)).getFirst();
    }

    /** The camera to one side of what the player rides, {@code angle} degrees from where it looks, on something that is only here. */
    private static void aside(int wait, double far, float angle) {
        then(wait, () -> {
            var game = Minecraft.getInstance();
            var seen = game.player.getRootVehicle();
            float yaw = game.player.getYRot() + angle;
            var stand = new net.minecraft.world.entity.decoration.ArmorStand(EntityType.ARMOR_STAND, game.level);
            var at = seen.position().add(net.minecraft.world.phys.Vec3.directionFromRotation(0, yaw).scale(far * 0.55)).add(0, seen.getBbHeight() * 0.8 - 1.2, 0);
            stand.moveTo(at.x, at.y, at.z, yaw + 180, 6);
            stand.setYHeadRot(yaw + 180);
            stand.setOldPosAndRot();
            stand.yHeadRotO = yaw + 180;
            game.setCameraEntity(stand);
        });
    }

    private static void camera(int wait, CameraType type, boolean hidden) {
        then(wait, () -> {
            Minecraft.getInstance().options.setCameraType(type);
            Minecraft.getInstance().options.hideGui = hidden;
        });
    }

    /** A village of a player in a meadow: how it is founded, how it looks, its table, a feast by night and the plan of a house. */
    private static void hold(Minecraft game) {
        var only = System.getenv("MEDIEVALRPG_DEVTOUR");
        var at = new BlockPos[1];
        var style = java.util.Arrays.stream(rpg.medievalrpg.village.Culture.Habitat.values()).filter(one -> only.contains(one.getSerializedName())).findFirst().orElse(rpg.medievalrpg.village.Culture.Habitat.TOWNS);
        var name = "hold_" + style.getSerializedName() + "_";
        camera(1, CameraType.FIRST_PERSON, false);
        command(1, "time set 2000", "weather clear", "gamemode creative", "effect clear @s", "clear @s");
        there(5, player -> {
            var level = player.serverLevel();
            player.setNoGravity(false);
            rpg.medievalrpg.hold.HoldCommands.clear(player);
            int best = 999;
            for (int k = 0; k < 6 && best > 5; k++) {
                var from = new BlockPos(3_000 + k * 900, 70, -4_000 + style.ordinal() * 2_500 + (only.contains("again") ? 900 : only.contains("third") ? 9_000 : only.contains("flat") ? 4_600 : 0));
                var found = level.findClosestBiome3d(biome -> biome.is(net.minecraft.world.level.biome.Biomes.PLAINS) || biome.is(net.minecraft.world.level.biome.Biomes.MEADOW), from, 900, 64, 64);
                if (found == null) continue;
                for (int x = -128; x <= 128; x += 32) for (int z = -128; z <= 128; z += 32) {
                    int low = 999, high = 0;
                    for (int i = -32; i <= 32; i += 16) for (int j = -32; j <= 32; j += 16) {
                        int y = level.getChunkSource().getGenerator().getBaseHeight(found.getFirst().getX() + x + i, found.getFirst().getZ() + z + j, net.minecraft.world.level.levelgen.Heightmap.Types.WORLD_SURFACE_WG, level, level.getChunkSource().randomState());
                        low = Math.min(low, y);
                        high = Math.max(high, y);
                    }
                    if (low <= 63 || high - low >= best) continue;
                    best = high - low;
                    at[0] = new BlockPos(found.getFirst().getX() + x, high, found.getFirst().getZ() + z);
                }
            }
            log("slope {}", best);
            log("hold at {}", at[0]);
            if (at[0] != null) player.teleportTo(level, at[0].getX(), at[0].getY() + 2, at[0].getZ(), 0, 0);
        });
        then(1, () -> game.setScreen(null));
        // With "flat", a clearing with nothing in front of the houses.
        if (only.contains("flat")) there(260, player -> {
            var level = player.serverLevel();
            var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
            for (int x = -48; x <= 48; x++) for (int z = -44; z <= 56; z++) {
                double edge = Math.max(Math.abs(x) / 48.0, Math.abs(z - 6) / 50.0);
                if (edge > 0.93 + 0.07 * Math.sin(x * 0.5) * Math.cos(z * 0.4)) continue;
                for (int y = 40; y >= -6; y--) {
                    var pos = at[0].offset(x, y, z);
                    var want = y >= 0 ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState() : y == -1 ? grass : net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState();
                    if (level.getBlockState(pos) != want && (y >= -1 || level.getBlockState(pos).isAir())) level.setBlock(pos, want, 18);
                }
            }
        });
        there(260, player -> log("sample: {}", rpg.medievalrpg.hold.HoldCommands.sample(player, style)));
        then(120, () -> {});
        double[][] views = {{0, 26, 52, 180, 32}, {-34, 14, 38, -140, 20}, {2, 2, 24, 180, 0}, {-6, 3, 4, -20, 6}, {34, 20, -30, 50, 26}};
        for (int k = 0; k < views.length; k++) {
            var view = views[k];
            there(5, player -> {
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                player.teleportTo(player.serverLevel(), at[0].getX() + view[0], at[0].getY() + view[1], at[0].getZ() + view[2], (float) view[3], (float) view[4]);
            });
            then(70, () -> game.options.hideGui = true);
            shot(name + k);
        }
        if (!only.contains("screens")) return;
        then(1, () -> game.options.hideGui = false);
        there(5, player -> rpg.medievalrpg.hold.HoldCommands.table(player));
        then(30, () -> {});
        for (int k = 0; k < 5; k++) {
            int which = k;
            then(3, () -> HoldScreen.show(which));
            shot("hold_tab_" + k);
        }
        then(3, () -> game.setScreen(ManualScreen.at(rpg.medievalrpg.manual.ManualChapter.HOLD)));
        shot("hold_manual");
        then(3, () -> game.setScreen(new FoundScreen(new rpg.medievalrpg.networking.HoldPackets.Found(at[0], "roof", ""))));
        shot("hold_found_no");
        then(3, () -> game.setScreen(null));
        there(5, player -> {
            player.getInventory().add(new ItemStack(Items.BLUE_BANNER));
            player.getInventory().add(new ItemStack(Items.RED_BANNER));
        });
        then(10, () -> game.setScreen(new FoundScreen(new rpg.medievalrpg.networking.HoldPackets.Found(at[0], "", "Robledal"))));
        shot("hold_found_yes");
        then(3, () -> game.setScreen(null));
        // The plan of a house, on the ground.
        there(5, player -> {
            player.getAbilities().flying = false;
            player.onUpdateAbilities();
            rpg.medievalrpg.hold.HoldCommands.plan(player, style);
            var ground = player.serverLevel().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at[0].offset(-26, 0, -4));
            player.teleportTo(player.serverLevel(), ground.getX(), ground.getY(), ground.getZ(), 180, 22);
        });
        then(60, () -> {});
        shot("hold_plan");
        command(1, "time set 13500", "rpg hold feast");
        there(5, player -> {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            player.getAbilities().flying = true;
            player.onUpdateAbilities();
            player.teleportTo(player.serverLevel(), at[0].getX() + 9, at[0].getY() + 7, at[0].getZ() + 25, 155, 20);
        });
        then(200, () -> game.options.hideGui = true);
        shot("hold_feast");
        then(1, () -> game.options.hideGui = false);
        command(1, "time set 4000", "rpg hold attack army");
        then(560, () -> {});
        there(5, player -> player.teleportTo(player.serverLevel(), at[0].getX() + 8, at[0].getY() + 6, at[0].getZ() + 24, 150, 20));
        then(60, () -> {});
        shot("hold_attack");
        then(200, () -> {});
        shot("hold_attack2");
    }

    /** Where the pool of the ships is, away from everything else. */
    private static final int SEA = 6400;

    /** The three ships at rest, and one that is sailed and walked on. */
    private static void sea(Minecraft game) {
        // Other tours take the weight off whoever plays, and the world remembers it.
        there(1, player -> player.setNoGravity(false));
        command(1, "tp @s " + X + " 140 " + SEA);
        int x = (int) X, z = SEA;
        for (int k = 0; k < 8; k++) for (int side = 0; side < 2; side++) command(1, "fill " + (x - 64 + k * 16) + " 119 " + (z - 64 + side * 64) + " " + (x - 49 + k * 16) + " 124 " + (z - 1 + side * 64) + " minecraft:water",
                "fill " + (x - 64 + k * 16) + " 118 " + (z - 64 + side * 64) + " " + (x - 49 + k * 16) + " 118 " + (z - 1 + side * 64) + " minecraft:sand");
        command(2, "gamemode creative");
        camera(1, CameraType.FIRST_PERSON, true);
        var only = System.getenv("MEDIEVALRPG_DEVTOUR");
        for (var kind : rpg.medievalrpg.sea.ShipKind.values()) {
            if (!only.contains("sea") && kind != rpg.medievalrpg.sea.ShipKind.CARAVEL) continue;
            var name = kind.getSerializedName();
            there(5, player -> {
                rpg.medievalrpg.sea.Fleet.get(player.server).forget(player.getUUID());
                var hull = rpg.medievalrpg.sea.Fleet.get(player.server).build(player.getUUID(), kind, "");
                hull.better[2] = kind.ordinal();
                hull.health = hull.most();
                rpg.medievalrpg.sea.Fleet.get(player.server).launch(player.serverLevel(), hull, new Vec3(X, 125, SEA), 0).setSails(3);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
                int far = 17 + kind.ordinal() * 9;
                player.teleportTo(player.serverLevel(), X + far, 127 + far / 3.0, SEA + far, 135, 14);
            });
            shot("sea_" + name + "_bow");
            shot("sea_" + name + "_bow2");
            there(40, player -> {
                int far = 13 + kind.ordinal() * 7;
                player.teleportTo(player.serverLevel(), X - far, 129 + far / 2.0, SEA - far * 1.4, -36, 22);
            });
            shot("sea_" + name + "_stern");
            command(1, "time set midnight");
            then(70, () -> {});
            shot("sea_" + name + "_night");
            command(1, "time set noon");
            there(40, player -> {
                var ship = rpg.medievalrpg.sea.Ships.all(player.serverLevel()).getFirst();
                ship.setSails(0);
                player.getAbilities().flying = false;
                player.onUpdateAbilities();
                var at = ship.toWorld(new Vec3(0, ship.shape().plan.deck() + 1.2, 0));
                player.teleportTo(player.serverLevel(), at.x, at.y, at.z, ship.getYRot() + 180, 5);
            });
            shot("sea_" + name + "_deck");
        }
        helm(game);
    }

    /** The harbours nearest to three places, from the sea and from the quay, with the shipwright; and the docks of the villages. */
    private static void harbours(Minecraft game) {
        command(2, "gamemode spectator", "time set 4000");
        camera(1, CameraType.FIRST_PERSON, true);
        int[][] from = {{0, 0}, {3000, 0}, {-2500, 2500}};
        var at = new BlockPos[1];
        for (int k = 0; k < from.length; k++) {
            int[] start = from[k];
            there(5, player -> {
                long began = System.nanoTime();
                at[0] = rpg.medievalrpg.stronghold.StrongholdStructure.nearest(player.serverLevel(), new BlockPos(start[0], 63, start[1]), rpg.medievalrpg.stronghold.StrongholdStructure.Kind.HARBOUR, null, 6).orElse(null);
                log("harbour {} in {} ms", at[0], (System.nanoTime() - began) / 1_000_000);
                if (at[0] != null) player.teleportTo(player.serverLevel(), at[0].getX(), 130, at[0].getZ(), 0, 90);
            });
            then(400, () -> {});
            shot("harbour_" + k + "_above");
            int number = k;
            there(5, player -> {
                var folk = player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.sea.SeaFolk.class, player.getBoundingBox().inflate(100));
                log("folk {}", folk.stream().map(one -> one.blockPosition().toShortString() + " " + one.builds() + " " + one.race().getPath() + " " + one.sea()).toList());
                if (folk.isEmpty()) return;
                var sea = folk.getFirst().sea();
                var side = sea.getClockWise();
                var eye = Vec3.atCenterOf(at[0]).add(Vec3.atLowerCornerOf(sea.getNormal()).scale(68)).add(Vec3.atLowerCornerOf(side.getNormal()).scale(30)).add(0, 28, 0);
                player.teleportTo(player.serverLevel(), eye.x, eye.y, eye.z, sea.getOpposite().toYRot() - 24, 20);
            });
            then(160, () -> {});
            shot("harbour_" + k + "_sea");
            there(5, player -> player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.sea.SeaFolk.class, player.getBoundingBox().inflate(120)).stream().filter(rpg.medievalrpg.sea.SeaFolk::builds).findFirst().ifPresent(wright -> {
                if (number == 0) {
                    rpg.medievalrpg.sea.Fleet.get(player.server).forget(player.getUUID());
                    player.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
                }
                var look = wright.position().add(Vec3.atLowerCornerOf(wright.sea().getNormal()).scale(3.4));
                player.teleportTo(player.serverLevel(), look.x, look.y, look.z, wright.sea().getOpposite().toYRot(), 8);
            }));
            then(60, () -> {});
            shot("harbour_" + k + "_wright");
        }
    }

    /** A caravel at deep sea and the pirates that come for it: the chase, the hooks, the fight on deck and how it ends. */
    private static void corsairs(Minecraft game) {
        boolean cursed = System.getenv("MEDIEVALRPG_DEVTOUR").contains("cursed");
        camera(1, CameraType.FIRST_PERSON, true);
        command(2, "gamemode survival", "effect give @s minecraft:resistance infinite 4 true", "time set " + (cursed ? 15000 : 12300));
        var ships = new rpg.medievalrpg.sea.Ship[2];
        there(5, player -> {
            var found = player.serverLevel().findClosestBiome3d(biome -> biome.is(net.minecraft.tags.BiomeTags.IS_DEEP_OCEAN), new BlockPos(-2600, 60, 3400), 6400, 64, 64);
            log("sea at {}", found == null ? null : found.getFirst());
            if (found != null) player.teleportTo(player.serverLevel(), found.getFirst().getX(), 64, found.getFirst().getZ(), 0, 0);
        });
        there(240, player -> {
            rpg.medievalrpg.sea.Fleet.get(player.server).forget(player.getUUID());
            ships[0] = rpg.medievalrpg.sea.SeaCommands.give(player, rpg.medievalrpg.sea.ShipKind.CARAVEL, false);
            if (ships[0] == null) return;
            ships[0].setSails(2);
            var at = ships[0].toWorld(new Vec3(1.5, ships[0].shape().plan.deck() + 1.1, 1));
            player.teleportTo(player.serverLevel(), at.x, at.y, at.z, 0, 0);
        });
        there(20, player -> {
            ships[1] = ships[0] == null ? null : rpg.medievalrpg.sea.Pirates.come(player.serverLevel(), ships[0], rpg.medievalrpg.sea.ShipKind.CARAVEL, cursed);
            log("pirates {}", ships[1] == null ? null : ships[1].position());
        });
        // Seen from a gull: whoever plays stays aboard, or there would be nobody to rob.
        var gull = new net.minecraft.world.entity.decoration.ArmorStand[1];
        for (int k = 0; k < 13; k++) {
            int number = k;
            there(k < 6 ? 40 : 30, player -> {
                if (ships[1] == null) return;
                // Hurt enough for them to come aboard.
                if (number == 3) ships[0].harm(140, null);
                log("{} | {}", player.tickCount, ships[1].isRemoved() ? "gone" : rpg.medievalrpg.sea.Pirates.tells(ships[1]));
                player.setHealth(player.getMaxHealth());
                if (rpg.medievalrpg.sea.Ships.under(player) == null && ships[0].solid()) {
                    var at = ships[0].toWorld(new Vec3(1.5, ships[0].shape().plan.deck() + 1.1, 1));
                    player.teleportTo(player.serverLevel(), at.x, at.y, at.z, 0, 0);
                }
                var captain = player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.sea.Pirate.class, player.getBoundingBox().inflate(120), rpg.medievalrpg.sea.Pirate::captain).stream().findFirst().orElse(null);
                if (number == 11 && captain != null) captain.hurt(player.damageSources().playerAttack(player), 10000);
                if (number == 12 && !ships[1].isRemoved()) ships[1].harm(10000, null);
            });
            for (int step = 0; step < 32; step++) then(1, () -> {
                if (ships[1] == null) return;
                Vec3 mine = ships[0].position(), foe = ships[1].position();
                var middle = mine.add(foe).scale(0.5);
                var along = foe.subtract(mine);
                double far = Math.max(16, along.length() * 0.75);
                var out = new Vec3(-along.z, 0, along.x).normalize().scale(number < 6 ? far : -far);
                var eye = middle.add(out).add(0, number > 5 ? 8 : 6 + far * 0.15, 0);
                if (number == 7 || number == 9) {
                    // On the deck of the pirates, before their captain.
                    var one = ships[1];
                    eye = one.toWorld(new Vec3(number == 9 ? 2.2 : -1.8, one.shape().plan.deck() + (number == 9 ? 3 : 5.4), number == 9 ? 7 : -3.4));
                    middle = one.toWorld(new Vec3(0, one.shape().plan.deck() + (number == 9 ? 1.5 : 5), number == 9 ? 0 : -7));
                }
                var way = middle.add(0, number == 7 || number == 9 ? 0 : 4, 0).subtract(eye);
if (gull[0] == null) gull[0] = new net.minecraft.world.entity.decoration.ArmorStand(game.level, 0, 0, 0);
                gull[0].setPos(eye.x, eye.y - 1.7775, eye.z);
                gull[0].xo = gull[0].xOld = gull[0].getX();
                gull[0].yo = gull[0].yOld = gull[0].getY();
                gull[0].zo = gull[0].zOld = gull[0].getZ();
                gull[0].setYRot((float) Math.toDegrees(Math.atan2(-way.x, way.z)));
                gull[0].setXRot((float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
                gull[0].yHeadRot = gull[0].yHeadRotO = gull[0].yRotO = gull[0].getYRot();
                gull[0].xRotO = gull[0].getXRot();
                if (game.getCameraEntity() != gull[0]) game.setCameraEntity(gull[0]);
            });
            shot((cursed ? "cursed_" : "corsair_") + (k < 10 ? "0" : "") + k);
        }
        then(1, () -> game.setCameraEntity(game.player));
    }

    /** A map unfolded by hand, a bottle on the water, and what wakes with the treasure of the skull and that of the mountain. */
    private static void hoards(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, false);
        command(2, "gamemode survival", "effect give @s minecraft:resistance infinite 4 true", "time set 13500");
        for (var plan : new String[]{"isle_skull", "isle_fire"}) {
            var at = new BlockPos[1];
            there(5, player -> {
                clear(player);
                player.getInventory().clearContent();
                at[0] = rpg.medievalrpg.stronghold.StrongholdStructure.nearest(player.serverLevel(), new BlockPos(FAR_OUT, 63, FAR_OUT), rpg.medievalrpg.stronghold.StrongholdStructure.Kind.ISLE, plan, 12).orElse(null);
                if (at[0] != null) player.teleportTo(player.serverLevel(), at[0].getX() + 0.5, 66, at[0].getZ() + 0.5, 0, 0);
            });
            then(1, () -> game.setScreen(null));
            there(200, player -> {
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, rpg.medievalrpg.sea.SeaThings.MAP.toStack());
                player.getMainHandItem().use(player.level(), player, net.minecraft.world.InteractionHand.MAIN_HAND);
            });
            there(60, player -> log("{}: in hand {} {}", plan, player.getMainHandItem(), player.getMainHandItem().get(net.minecraft.core.component.DataComponents.LORE)));
            shot("hoard_" + plan + "_map");
            there(5, player -> {
                var level = player.serverLevel();
                player.getInventory().clearContent();
                for (var pos : BlockPos.betweenClosed(at[0].offset(-14, 0, -14), at[0].offset(14, 8, 14))) {
                    if (!(level.getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity chest) || chest.getLootTable() == null || !chest.getLootTable().location().getPath().endsWith("isle/treasure")) continue;
                    var front = pos.relative(chest.getBlockState().getValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.HORIZONTAL_FACING), 2);
                    player.teleportTo(level, front.getX() + 0.5, front.getY(), front.getZ() + 0.5, 0, 0);
                    player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, Vec3.atCenterOf(pos));
                    var result = player.gameMode.useItemOn(player, level, player.getMainHandItem(), net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos.immutable(), false));
                    log("{}: opened {} {} plundered {}", plan, pos.toShortString(), result, rpg.medievalrpg.sea.Isles.get(player.server).plundered(new BlockPos(at[0].getX(), 63, at[0].getZ())));
                    return;
                }
                log("{}: no treasure left", plan);
            });
            then(8, () -> {});
            shot("hoard_" + plan + "_chest");
            then(5, () -> game.player.closeContainer());
            there(5, player -> player.setYRot(player.getYRot() + 180));
            command(1, "tp @s ~ ~ ~ ~180 0");
            then(25, () -> {});
            shot("hoard_" + plan + "_wakes");
            there(5, player -> log("{}: pirates near {} health {}", plan, player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.sea.Pirate.class, player.getBoundingBox().inflate(16)).size(), player.getHealth()));
        }
        there(5, player -> {
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            player.teleportTo(player.serverLevel(), player.getX(), 66, player.getZ() + 60, 0, 10);
        });
        there(60, player -> log("bottle {}", rpg.medievalrpg.sea.Isles.drift(player)));
        then(40, () -> {});
        shot("hoard_bottle");
    }

    /** Leaves a world ready to try the sea: at the first harbour, with a ship, money, maps and bottles. */
    private static void trial(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, false);
        command(2, "gamemode creative", "time set 1000", "weather clear");
        there(5, player -> rpg.medievalrpg.stronghold.StrongholdStructure.nearest(player.serverLevel(), new BlockPos(0, 63, 0), rpg.medievalrpg.stronghold.StrongholdStructure.Kind.HARBOUR, null, 8)
                .ifPresent(at -> player.teleportTo(player.serverLevel(), at.getX() + 0.5, 65, at.getZ() + 0.5, 0, 0)));
        then(1, () -> game.setScreen(null));
        there(300, player -> {
            var level = player.serverLevel();
            var folk = level.getEntitiesOfClass(rpg.medievalrpg.sea.SeaFolk.class, player.getBoundingBox().inflate(60)).stream().filter(rpg.medievalrpg.sea.SeaFolk::builds).findFirst();
            folk.ifPresent(wright -> player.teleportTo(level, wright.getX() + 1.5, wright.getY(), wright.getZ() + 1.5, 0, 0));
            level.setDefaultSpawnPos(player.blockPosition(), 0);
            player.getInventory().clearContent();
            for (var stack : new ItemStack[]{rpg.medievalrpg.sea.SeaThings.SABRE.toStack(), rpg.medievalrpg.sea.SeaThings.TRICORNE.toStack(), rpg.medievalrpg.sea.SeaThings.MAP.toStack(4), rpg.medievalrpg.sea.SeaThings.BOTTLE.toStack(6), new ItemStack(Items.DIAMOND_SHOVEL),
                    new ItemStack(Items.COOKED_BEEF, 32), new ItemStack(Items.SPRUCE_PLANKS, 64), new ItemStack(rpg.medievalrpg.registry.ModItems.coin(rpg.medievalrpg.economy.Currency.GOLD), 64)}) player.getInventory().add(stack);
            var ship = rpg.medievalrpg.sea.SeaCommands.give(player, rpg.medievalrpg.sea.ShipKind.CARAVEL, false);
            log("trial: at {} shipwright {} ship {}", player.position(), folk.isPresent(), ship == null ? null : ship.position());
        });
        then(60, () -> {});
        shot("trial");
    }

    /** Where nobody has been in the world of the photographs, so that the land is made anew. */
    private static final int FAR_OUT = Integer.parseInt(System.getenv().getOrDefault("MEDIEVALRPG_FAR", "5000"));

    /** The four islands: from the air, from the water, at night, and from within. */
    private static void isles(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, true);
        // Distance and height of the view, and where the eye stands and looks for the view from within, from the middle of the drawing.
        record View(String plan, double[] eye, double[] to) {}
        for (var view : new View[]{new View("isle_palms", new double[]{9, 5, 11}, new double[]{0, 3, 2}), new View("isle_skull", new double[]{0, 6, 6}, new double[]{0, 5, -10}),
                new View("isle_reef", new double[]{14, 4, 14}, new double[]{0, 6, -4}), new View("isle_fire", new double[]{0, 5, 9}, new double[]{0, 2, -2})}) {
            command(2, "gamemode spectator", "time set " + (view.plan.equals("isle_skull") ? 13200 : 3000));
            var at = new BlockPos[1];
            there(5, player -> {
                long began = System.nanoTime();
                at[0] = rpg.medievalrpg.stronghold.StrongholdStructure.nearest(player.serverLevel(), new BlockPos(FAR_OUT, 63, FAR_OUT), rpg.medievalrpg.stronghold.StrongholdStructure.Kind.ISLE, view.plan, 12).orElse(null);
                log("{} at {} in {} ms", view.plan, at[0], (System.nanoTime() - began) / 1_000_000);
                if (at[0] != null) player.teleportTo(player.serverLevel(), at[0].getX(), 100, at[0].getZ(), 0, 40);
            });
            then(260, () -> {});
            java.util.function.Consumer<double[][]> look = eyes -> there(4, player -> {
                if (at[0] == null) return;
                var start = player.serverLevel().structureManager().startsForStructure(new net.minecraft.world.level.ChunkPos(at[0]), one -> one instanceof rpg.medievalrpg.stronghold.StrongholdStructure).stream().findFirst().orElse(null);
                if (start == null || !(start.getPieces().getFirst() instanceof rpg.medievalrpg.stronghold.StrongholdPiece piece)) {
                    log("{} is not there", view.plan);
                    return;
                }
                var eye = Vec3.atCenterOf(piece.place((int) eyes[0][0], (int) eyes[0][1], (int) eyes[0][2]));
                var to = Vec3.atCenterOf(piece.place((int) eyes[1][0], (int) eyes[1][1], (int) eyes[1][2]));
                var way = to.subtract(eye);
                player.teleportTo(player.serverLevel(), eye.x, eye.y - player.getEyeHeight(), eye.z, (float) Math.toDegrees(Math.atan2(-way.x, way.z)), (float) -Math.toDegrees(Math.atan2(way.y, way.horizontalDistance())));
            });
            look.accept(new double[][]{{34, 26, 40}, {0, 4, 0}});
            then(50, () -> {});
            shot(view.plan + "_1");
            look.accept(new double[][]{{-6, 3, 42}, {0, 9, 0}});
            then(30, () -> {});
            shot(view.plan + "_2");
            look.accept(new double[][]{view.eye, view.to});
            then(30, () -> {});
            shot(view.plan + "_3");
        }
    }

    /** What the shipwright of the first harbour offers, and a ship bought from them. */
    private static void yard(Minecraft game) {
        camera(1, CameraType.FIRST_PERSON, true);
        var at = new BlockPos[1];
        there(5, player -> {
            var level = player.serverLevel();
            at[0] = rpg.medievalrpg.stronghold.StrongholdStructure.nearest(level, new BlockPos(0, 63, 0), rpg.medievalrpg.stronghold.StrongholdStructure.Kind.HARBOUR, null, 6).orElse(null);
            if (at[0] != null) player.teleportTo(level, at[0].getX(), 66, at[0].getZ(), 0, 0);
        });
        then(1, () -> game.setScreen(null));
        there(240, player -> log("yard: at {} in {} folk {}", player.position(), at[0], player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.sea.SeaFolk.class, player.getBoundingBox().inflate(60)).size()));
        there(5, player -> player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.sea.SeaFolk.class, player.getBoundingBox().inflate(60)).stream().filter(rpg.medievalrpg.sea.SeaFolk::builds).findFirst().ifPresent(wright -> {
            rpg.medievalrpg.sea.Fleet.get(player.server).forget(player.getUUID());
            player.getInventory().add(new ItemStack(rpg.medievalrpg.registry.ModItems.coin(rpg.medievalrpg.economy.Currency.GOLD), 60));
            log("yard: funds {} screen {}", rpg.medievalrpg.economy.Wallet.funds(player), game.screen);
            player.teleportTo(player.serverLevel(), wright.getX() + 1, wright.getY(), wright.getZ() + 1, 0, 0);
            rpg.medievalrpg.sea.Shipyard.open(player, wright);
        }));
        then(20, () -> {});
        shot("yard_offer");
        there(2, player -> rpg.medievalrpg.sea.Shipyard.act(player, new rpg.medievalrpg.networking.SeaPackets.Order(rpg.medievalrpg.networking.SeaPackets.BUY, new java.util.UUID(0, 0), 1, "Gaviota Negra")));
        there(20, player -> {
            var hull = rpg.medievalrpg.sea.Fleet.get(player.server).of(player.getUUID()).getFirst();
            hull.health *= 0.6F;
            rpg.medievalrpg.sea.Shipyard.act(player, new rpg.medievalrpg.networking.SeaPackets.Order(rpg.medievalrpg.networking.SeaPackets.IMPROVE, hull.id, 2, ""));
            rpg.medievalrpg.sea.Shipyard.act(player, new rpg.medievalrpg.networking.SeaPackets.Order(rpg.medievalrpg.networking.SeaPackets.PAINT, hull.id, 14, ""));
        });
        then(20, () -> {});
        shot("yard_mine");
        then(2, () -> game.setScreen(null));
        there(5, player -> {
            var ships = rpg.medievalrpg.sea.Ships.all(player.serverLevel());
            log("ship at {}", ships.stream().map(one -> one.position() + " " + one.getYRot()).toList());
            if (ships.isEmpty()) return;
            var ship = ships.getFirst();
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            var eye = ship.toWorld(new Vec3(-24, 14, -26));
            player.teleportTo(player.serverLevel(), eye.x, eye.y, eye.z, ship.getYRot() - 43, 20);
        });
        then(60, () -> {});
        shot("harbour_ship");
    }

    /** The docks of the villages nearest to where the world begins. */
    private static void docks(Minecraft game) {
        command(2, "gamemode spectator", "time set 4000");
        camera(1, CameraType.FIRST_PERSON, true);
        // On the natural coasts beside three harbours, as if there were villages.
        int[][] coasts = {{-736, 508}, {-640, 640}, {-2872, 3124}, {3444, -1152}};
        for (int k = 0; k < coasts.length; k++) {
            int[] at = coasts[k];
            there(5, player -> player.teleportTo(player.serverLevel(), at[0], 100, at[1], 0, 90));
            there(170, player -> {
                long began = System.nanoTime();
                var dock = rpg.medievalrpg.stronghold.Docks.raise(player.serverLevel(), new BlockPos(at[0], 64, at[1]), 90);
                log("dock {} in {} ms", dock, (System.nanoTime() - began) / 1_000_000);
                if (dock != null) player.teleportTo(player.serverLevel(), dock.getX() - 20, dock.getY() + 17, dock.getZ() - 20, -45, 32);
            });
            then(40, () -> {});
            shot("coast_" + k);
        }
        if (!System.getenv("MEDIEVALRPG_DEVTOUR").contains("villages")) return;
        var all = new java.util.ArrayList<rpg.medievalrpg.village.Settlement>();
        there(5, player -> all.addAll(rpg.medievalrpg.village.Settlements.get(player.serverLevel()).all()));
        for (int k = 0; k < 9; k++) {
            int number = k;
            there(5, player -> {
                if (number < all.size()) player.teleportTo(player.serverLevel(), all.get(number).center.getX(), all.get(number).center.getY() + 40, all.get(number).center.getZ(), 0, 90);
            });
            there(260, player -> {
                if (number >= all.size()) return;
                var dock = rpg.medievalrpg.stronghold.Docks.of(player.serverLevel(), all.get(number));
                log("village {} {} dock {}", all.get(number).race, all.get(number).center.toShortString(), dock);
                if (dock != null) player.teleportTo(player.serverLevel(), dock.getX() - 24, dock.getY() + 20, dock.getZ() - 24, -45, 32);
            });
            then(50, () -> {});
            shot("dock_" + k);
        }
    }

    private static void helm(Minecraft game) {
        // At the helm, and then along the deck while it sails on and turns.
        there(30, player -> player.startRiding(rpg.medievalrpg.sea.Ships.all(player.serverLevel()).getFirst(), true));
        camera(5, CameraType.THIRD_PERSON_BACK, false);
        there(2, player -> {
            var ship = rpg.medievalrpg.sea.Ships.all(player.serverLevel()).getFirst();
            ship.setSails(3);
            ship.turnFor(200, 0.6F);
        });
        shot("sea_helm");
        then(40, () -> log("helm: {} {}", game.player.position(), rpg.medievalrpg.sea.Ships.all(game.level).getFirst().toLocal(game.player.position())));
        shot("sea_helm_sailing");
        there(5, player -> player.stopRiding());
        camera(2, CameraType.FIRST_PERSON, true);
        for (int k = 0; k < 24; k++) {
            boolean walks = k >= 6;
            then(k < 6 ? 1 : 3, () -> {
                game.options.keyUp.setDown(walks);
                var ship = rpg.medievalrpg.sea.Ships.all(game.level).getFirst();
                log("deck: tick {} ground {} rides {} moves {} loaded {} screen {} at {} yaw {}", game.player.tickCount, game.player.onGround(), game.player.getVehicle(), game.player.getDeltaMovement(), game.level.hasChunkAt(game.player.blockPosition()), game.screen, ship.toLocal(game.player.position()), ship.getYRot());
            });
        }
        then(1, () -> game.options.keyUp.setDown(false));
        shot("sea_walks");
    }

    private static void look(int wait, float yaw, float pitch) {
        then(wait, () -> {
            Minecraft.getInstance().player.setYRot(yaw);
            Minecraft.getInstance().player.setXRot(pitch);
        });
    }

    private static void plan(Minecraft game) {
        if (System.getenv("MEDIEVALRPG_DEVTOUR").equals("show")) {
            show(game);
            return;
        }
        command(60, "gamemode creative", "time set noon", "weather clear", "gamerule doMobSpawning false", "gamerule doDaylightCycle false",
                "effect give @s minecraft:resistance infinite 4 true", "tp @s " + X + " " + (Y + 1) + " " + Z + " 0 0");
        command(10, "fill 6000 219 6000 6030 219 6030 minecraft:smooth_stone", "fill 6000 220 6000 6030 230 6030 minecraft:air",
                "tp @s " + X + " " + Y + " " + Z + " 0 0", "gamemode survival");
        var only = System.getenv("MEDIEVALRPG_DEVTOUR");
        boolean all = only.equals("1");
        if (all || only.contains("robots")) for (var specialty : Specialty.values()) specialty(game, specialty);
        if (all || only.contains("screens")) screens(game);
        if (all || only.contains("worn")) {
            armour(game);
            dressed(game);
        }
        if (all || only.contains("looks")) looks(game);
        if (all || only.contains("wardrobe")) wardrobe(game);
        if (all || only.contains("trinkets")) trinkets(game);
        if (all || only.contains("arms")) arms(game);
        if (all || only.contains("dancer")) dancer(game);
        if (all || only.contains("lords")) lords(game);
        if (all || only.contains("special")) special(game);
        if (all || only.contains("outfits")) outfits(game);
        if (all || only.contains("breeds")) breeds(game);
        if (only.contains("mixed")) mixed(game);
        if (only.contains("family")) family(game);
        if (all || only.contains("tongue")) tongue(game);
        if (all || only.contains("powers")) powers(game);
        if (all || only.contains("leap")) leap(game);
        if (all || only.contains("mounts")) mounts(game);
        if (only.contains("dragons")) dragons(game);
        if (only.contains("flights")) dragonMoves(game);
        if (only.contains("stages")) stages(game);
        if (only.contains("lairs")) lairs(game);
        if (only.contains("sea") || only.contains("deckwalk")) sea(game);
        if (only.contains("handbook")) {
            then(20, () -> game.setScreen(ManualScreen.at(rpg.medievalrpg.manual.ManualChapter.HOLD)));
            shot("hold_manual");
        }
        if (only.contains("hold")) hold(game);
        if (only.contains("harbours")) harbours(game);
        if (only.contains("corsair")) corsairs(game);
        if (only.contains("isles")) isles(game);
        if (only.contains("trial")) trial(game);
        if (only.contains("hoards")) hoards(game);
        if (only.contains("yard")) yard(game);
        if (only.contains("docks")) docks(game);
        if (only.contains("stables")) stables(game);
        if (only.contains("carts")) carts(game);
        if (only.contains("caravans")) caravans(game);
        if (only.contains("trek")) trek(game);
        if (only.contains("decor")) decor(game);
        if (all || only.contains("war")) war(game);
        if (all || only.contains("festival")) festival(game);
        if (only.contains("feasts")) feasts(game);
        if (only.contains("music") || only.contains("moods")) music(game, only.contains("moods"));
        if (all || only.contains("story")) story(game);
        if (all || only.contains("margin")) margin(game);
        if (all || only.contains("party")) party(game);
        // The next time the world opens it asks for a character: MEDIEVALRPG_DEVSHOTS shows that window.
        if (only.contains("forget")) there(20, player -> player.setData(ModAttachments.PLAYER_PROFILE, PlayerProfile.create(System.currentTimeMillis())));
    }

    /** A moon dancer with a weapon in each hand against a husk that stands still, and a scythe among several: what each blow takes goes to the log. */
    private static void dancer(Minecraft game) {
        for (var held : new String[][]{{"iron_scimitar", "iron_scimitar"}, {"steel_scythe", null}}) {
            boolean alone = held[1] == null;
            camera(1, CameraType.FIRST_PERSON, true);
            command(2, "difficulty normal");
            there(40, player -> {
                clear(player);
                become(player, "elf", "moon_dancer", 30);
                player.getInventory().clearContent();
                player.connection.teleport(X, Y, Z, 0, 6);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(BuiltInRegistries.ITEM.get(id(held[0]))));
                if (!alone) player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(BuiltInRegistries.ITEM.get(id(held[1]))));
                for (int i = alone ? -1 : 0; i <= (alone ? 1 : 0); i++) {
                    var foe = mob(player, EntityType.HUSK, X + i * 1.3, Z + 2);
                    foe.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(1000);
                    foe.setHealth(1000);
                }
            });
            // Not from aside(): what the player strikes is what the camera looks at.
            camera(2, CameraType.THIRD_PERSON_BACK, true);
            for (int blow = 0; blow < 6; blow++) {
                int number = blow;
                then(3, () -> net.minecraft.client.KeyMapping.click(game.options.keyAttack.getKey()));
                shot("dancer_" + held[0] + "_" + blow + "a");
                shot("dancer_" + held[0] + "_" + blow + "b");
                then(alone ? 16 : 6, () -> {});
                then(1, () -> log("{} hand {}", held[0], game.player.swingingArm));
                there(1, player -> log("{} blow {}: health {}, attack {}, reach {}", held[0], number, player.serverLevel().getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                        player.getBoundingBox().inflate(8)).stream().map(LivingEntity::getHealth).toList(), player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE), player.entityInteractionRange()));
            }
            camera(12, CameraType.FIRST_PERSON, false);
            then(5, () -> net.minecraft.client.KeyMapping.click(game.options.keyAttack.getKey()));
            shot("dancer_" + held[0] + "_in");
        }
    }

    /** Every weapon in the hands of a row of neighbours. */
    private static void row(ServerPlayer player, List<Item> items) {
        clear(player);
        player.teleportTo(player.serverLevel(), X, Y, Z, 0, 6);
        String[] races = {"human", "elf", "orc", "dwarf", "human", "dark_elf", "human", "human"};
        for (int i = 0; i < items.size(); i++) {
            int place = i % 8, row = i / 8;
            var one = villager(player, races[place], X + (place - 3.5) * -1.6, Z + 5 + row * 2.4);
            one.moveTo(one.getX(), Y + row * 2.1, one.getZ(), 150, 0);
            one.setNoGravity(true);
            one.setYHeadRot(150);
            one.setYBodyRot(150);
            one.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(items.get(i)));
        }
    }

    /** The weapons: at rest in every hand, in each of their blows from outside and from inside, drawn, thrown, and their metals in the ground. */
    private static void arms(Minecraft game) {
        // "arms" is all of it; "armsrow", "armsblows", "armsbows", "armsrest" and "armstable" only that part.
        var asked = System.getenv("MEDIEVALRPG_DEVTOUR");
        Predicate<String> does = name -> asked.contains("arms" + name) || !asked.matches(".*arms(row|blows|bows|rest|table).*");
        var kinds = rpg.medievalrpg.arsenal.Kind.values();
        camera(1, CameraType.FIRST_PERSON, true);
        if (does.test("row")) there(14, player -> row(player, java.util.Arrays.stream(kinds).map(kind -> rpg.medievalrpg.arsenal.Arsenal.item(kind, rpg.medievalrpg.arsenal.Make.STEEL)).toList()));
        if (does.test("row")) shot("arms_kinds");
        var relics = rpg.medievalrpg.arsenal.Relic.values();
        for (int from = 0; from < relics.length && does.test("row"); from += 16) {
            var some = java.util.Arrays.stream(relics, from, Math.min(relics.length, from + 16)).map(rpg.medievalrpg.arsenal.Arsenal::item).toList();
            there(14, player -> row(player, some));
            shot("arms_relics_" + from / 16);
        }
        there(10, player -> {
            clear(player);
            become(player, System.getenv("MEDIEVALRPG_DEVTOUR").contains("orc") ? "orc" : "human", "warrior", 30);
            player.getInventory().clearContent();
            player.getInventory().setItem(9, new ItemStack(Items.ARROW, 64));
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 6);
        });
        for (var kind : kinds) {
            if (!does.test(kind.melee() || kind.thrown() ? "blows" : "bows")) continue;
            there(12, player -> player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(kind, rpg.medievalrpg.arsenal.Make.STEEL))));
            camera(34, CameraType.FIRST_PERSON, false);
            shot("arms_in_" + kind.id());
            boolean shoots = !kind.melee() && !kind.thrown();
            if (shoots) {
                then(36, () -> {
                    game.options.keyUse.setDown(true);
                    game.gameMode.useItem(game.player, net.minecraft.world.InteractionHand.MAIN_HAND);
                });
                shot("arms_in_" + kind.id() + "_blow");
                aside(2, 5.5, 90);
                then(1, () -> game.options.hideGui = true);
                shot("arms_out_" + kind.id() + "_blow");
                then(1, () -> game.setCameraEntity(game.player));
                then(4, () -> game.options.keyUse.setDown(false));
            } else {
                then(4, () -> game.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND));
                shot("arms_in_" + kind.id() + "_blow");
                camera(1, CameraType.FIRST_PERSON, true);
                aside(20, 5.5, 60);
                shot("arms_out_" + kind.id());
                for (int blow = 0; blow < 3; blow++) {
                    then(4, () -> game.player.swing(net.minecraft.world.InteractionHand.MAIN_HAND));
                    shot("arms_out_" + kind.id() + "_blow" + blow);
                    then(9, () -> {});
                }
                then(1, () -> game.setCameraEntity(game.player));
            }
        }
        if (asked.contains("armstable")) {
            // The table on the ground, and then what it shows with a few things in the bag and with none.
            there(10, player -> {
                clear(player);
                player.getInventory().clearContent();
                player.serverLevel().setBlockAndUpdate(BlockPos.containing(X, Y, Z + 2), rpg.medievalrpg.arsenal.Arsenal.TABLE.get().defaultBlockState());
                // From a step, to see what is on it.
                player.serverLevel().setBlockAndUpdate(BlockPos.containing(X, Y, Z), Blocks.STONE.defaultBlockState());
                player.connection.teleport(X, Y + 1, Z, 0, 40);
                for (var item : new ItemStack[]{new ItemStack(rpg.medievalrpg.arsenal.Arsenal.TABLE.get()), new ItemStack(BuiltInRegistries.ITEM.get(id("steel_ingot")), 9), new ItemStack(Items.STICK, 3), new ItemStack(Items.LEATHER, 2), new ItemStack(Items.STRING, 1),
                        new ItemStack(rpg.medievalrpg.arsenal.Arsenal.fitting(rpg.medievalrpg.arsenal.Make.STEEL))}) player.getInventory().add(item);
            });
            camera(4, CameraType.FIRST_PERSON, true);
            then(6, () -> game.player.setXRot(38));
            shot("arms_table_block");
            for (var look : new Object[][]{{rpg.medievalrpg.arsenal.Kind.GREATSWORD, rpg.medievalrpg.arsenal.Make.STEEL}, {rpg.medievalrpg.arsenal.Kind.HEAVY_CROSSBOW, rpg.medievalrpg.arsenal.Make.DIAMOND},
                    {rpg.medievalrpg.arsenal.Kind.WARHAMMER, rpg.medievalrpg.arsenal.Make.NETHERITE}, {rpg.medievalrpg.arsenal.Kind.SPEAR, rpg.medievalrpg.arsenal.Make.COPPER}}) {
                there(4, player -> player.openMenu(rpg.medievalrpg.arsenal.Arsenal.TABLE.get().defaultBlockState().getMenuProvider(player.level(), BlockPos.containing(X, Y, Z + 2))));
                then(6, () -> {
                    if (game.screen instanceof WeaponTableScreen screen) screen.choose((rpg.medievalrpg.arsenal.Kind) look[0], (rpg.medievalrpg.arsenal.Make) look[1]);
                });
                shot("arms_table_" + ((rpg.medievalrpg.arsenal.Kind) look[0]).id());
                // With JEI: how to make what is under the mouse, in the middle of the window, and what it is for.
                if (look[0] != rpg.medievalrpg.arsenal.Kind.GREATSWORD || !net.neoforged.fml.ModList.get().isLoaded("jei")) continue;
                for (int key : new int[]{org.lwjgl.glfw.GLFW.GLFW_KEY_R, org.lwjgl.glfw.GLFW.GLFW_KEY_U}) {
                    then(10, () -> game.keyboardHandler.keyPress(game.getWindow().getWindow(), key, 0, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0));
                    shot("arms_table_jei_" + (char) key);
                    then(6, () -> game.keyboardHandler.keyPress(game.getWindow().getWindow(), org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE, 0, org.lwjgl.glfw.GLFW.GLFW_PRESS, 0));
                }
            }
            then(4, () -> game.player.closeContainer());
            there(4, player -> player.serverLevel().setBlockAndUpdate(BlockPos.containing(X, Y, Z), Blocks.AIR.defaultBlockState()));
        }
        if (!does.test("rest")) return;
        then(4, () -> game.setScreen(ManualScreen.at(rpg.medievalrpg.manual.ManualChapter.ARSENAL)));
        shot("arms_manual");
        then(2, () -> game.setScreen(null));
        there(8, player -> player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Kind.QUARTERSTAFF, rpg.medievalrpg.arsenal.Make.STEEL))));
        aside(2, 5.5, 60);
        then(8, () -> {
            game.options.keyUse.setDown(true);
            game.gameMode.useItem(game.player, net.minecraft.world.InteractionHand.MAIN_HAND);
        });
        shot("arms_out_quarterstaff_block");
        then(4, () -> {
            game.options.keyUse.setDown(false);
            game.setCameraEntity(game.player);
        });
        // Knives and axes on their way, and then in a wall.
        camera(1, CameraType.FIRST_PERSON, true);
        there(4, player -> {
            clear(player);
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 4; y++) player.serverLevel().setBlockAndUpdate(BlockPos.containing(X + x, Y + y, Z + 6), Blocks.OAK_PLANKS.defaultBlockState());
        });
        var thrown = new Item[]{rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Kind.THROWING_KNIFE, rpg.medievalrpg.arsenal.Make.IRON),
                rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Kind.THROWING_AXE, rpg.medievalrpg.arsenal.Make.IRON)};
        for (var item : thrown) {
            there(6, player -> {
                player.setYRot(item == thrown[0] ? -10 : 12);
                player.connection.teleport(X, Y, Z, item == thrown[0] ? -10 : 12, 0);
                player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(item));
            });
            then(3, () -> game.options.keyUse.setDown(true));
            then(2, () -> game.options.keyUse.setDown(false));
            shot("arms_thrown_" + (item == thrown[0] ? 0 : 1));
            then(12, () -> {});
        }
        there(8, player -> player.connection.teleport(X, Y, Z + 3, 0, 0));
        shot("arms_stuck");
        there(12, player -> {
            clear(player);
            var blocks = new String[]{"silver_ore", "deepslate_silver_ore", "mithril_ore", "silver_block", "bronze_block", "steel_block", "mithril_block"};
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 4; y++) player.serverLevel().setBlockAndUpdate(BlockPos.containing(X + x, Y + y, Z + 6),
                    y == 1 ? BuiltInRegistries.BLOCK.get(id(blocks[x + 3])).defaultBlockState() : Blocks.STONE.defaultBlockState());
            player.connection.teleport(X, Y, Z + 1, 0, 0);
            player.setItemSlot(EquipmentSlot.MAINHAND, ItemStack.EMPTY);
        });
        shot("arms_metals");
        there(6, player -> {
            for (int x = -3; x <= 3; x++) for (int y = 0; y < 4; y++) player.serverLevel().setBlockAndUpdate(BlockPos.containing(X + x, Y + y, Z + 6), Blocks.AIR.defaultBlockState());
            player.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Relic.SOUL_SCYTHE)));
        });
        for (var part : new Part[]{Part.CHEST, Part.SCYTHE}) {
            then(8, () -> {
                AppearanceScreen.select(part, AppearanceScreen.Mode.LOOKS);
                game.setScreen(AppearanceScreen.at(AppearanceScreen.Tab.WARDROBE));
            });
            shot("arms_wardrobe_" + part.getSerializedName());
        }
        then(4, () -> game.setScreen(null));
        for (var stack : new ItemStack[]{new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Relic.SOUL_SCYTHE)),
                new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Kind.RAPIER, rpg.medievalrpg.arsenal.Make.SILVER)),
                new ItemStack(rpg.medievalrpg.arsenal.Arsenal.item(rpg.medievalrpg.arsenal.Kind.LONGBOW, rpg.medievalrpg.arsenal.Make.MITHRIL))}) {
            then(4, () -> game.setScreen(new net.minecraft.client.gui.screens.Screen(net.minecraft.network.chat.Component.empty()) {
                @Override
                public void render(net.minecraft.client.gui.GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
                    super.render(graphics, mouseX, mouseY, partialTick);
                    graphics.renderTooltip(font, stack, 40, 60);
                }
            }));
            shot("arms_tip_" + BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath());
        }
        then(4, () -> game.setScreen(null));
    }

    private static void specialty(Minecraft game, Specialty specialty) {
        var name = specialty.name().toLowerCase(java.util.Locale.ROOT);
        there(30, player -> {
            player.stopRiding();
            clear(player);
            player.getInventory().clearContent();
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 0);
            become(player, "gnome", "engineer", 30);
            player.setData(ModAttachments.SPECIALTY, Optional.of(specialty));
            player.getInventory().add(new ItemStack(Robots.GEAR.get(), 20));
            var robot = SteamRobot.place(player.serverLevel(), new Vec3(X, Y, Z), 0, player.getUUID());
            robot.assemble();
            robot.repair(1000);
            for (var module : RobotModule.values()) {
                if (module.specialty() != specialty) continue;
                for (var slot : RobotSlot.values()) {
                    if (!slot.accepts(module) || !robot.modules().getItem(slot.ordinal()).isEmpty()) continue;
                    robot.modules().setItem(slot.ordinal(), new ItemStack(Robots.item(module)));
                    break;
                }
            }
            robot.addPressure(5000);
            log("{}: mounted {}", name, player.startRiding(robot, true));
        });
        look(1, 0, 5);
        camera(10, CameraType.THIRD_PERSON_FRONT, true);
        shot(name + "_front");
        camera(10, CameraType.THIRD_PERSON_BACK, true);
        shot(name + "_back");
        camera(5, CameraType.FIRST_PERSON, false);
        then(15, () -> game.player.sendOpenInventory());
        shot(name + "_panel");
        then(5, () -> game.player.closeContainer());
        camera(5, CameraType.THIRD_PERSON_BACK, false);
        switch (specialty) {
            case ARTILLERY -> {
                there(5, player -> target = mob(player, EntityType.HUSK, X, Z + 9));
                there(5, player -> mob(player, EntityType.HUSK, X + 2, Z + 10));
                look(1, 0, 12);
                then(4, () -> game.options.keyAttack.setDown(true));
                for (int i = 0; i < 4; i++) shot(name + "_shot" + i);
                then(30, () -> game.options.keyAttack.setDown(false));
                shot(name + "_after");
                there(5, player -> log("mortar and shoulder gun: the husk has {} of {}, steam {}", target.getHealth(), target.getMaxHealth(), robot(player).pressure()));
            }
            case EXCAVATION -> {
                there(5, player -> {
                    var level = player.serverLevel();
                    for (var pos : BlockPos.betweenClosed(6010, 220, 6018, 6020, 227, 6022)) level.setBlockAndUpdate(pos, Blocks.STONE.defaultBlockState());
                    level.setBlockAndUpdate(new BlockPos(6017, 221, 6021), Blocks.DIAMOND_ORE.defaultBlockState());
                });
                look(30, 0, 0);
                shot(name + "_ore");
                then(30, () -> game.options.keyAttack.setDown(true));
                shot(name + "_borer");
                then(20, () -> game.options.keyAttack.setDown(false));
                there(10, player -> {
                    int left = 0;
                    for (var pos : BlockPos.betweenClosed(6010, 220, 6018, 6020, 227, 6022)) if (!player.level().getBlockState(pos).isAir()) left++;
                    log("borer: {} blocks of 440 left, steam {}", left, robot(player).pressure());
                    for (var pos : BlockPos.betweenClosed(6010, 220, 6018, 6020, 227, 6022)) player.level().setBlockAndUpdate(pos, Blocks.AIR.defaultBlockState());
                });
            }
            case BULWARK -> {
                look(1, 0, 5);
                camera(1, CameraType.THIRD_PERSON_FRONT, true);
                then(10, () -> game.options.keyAttack.setDown(true));
                shot(name + "_shield");
                there(2, player -> {
                    var foe = mob(player, EntityType.HUSK, X, Z + 2.2);
                    target = foe;
                    var robot = robot(player);
                    float before = robot.getHealth();
                    robot.hurt(robot.damageSources().mobAttack(foe), 8);
                    log("shield and plates: a blow of 8 took {}, the husk has {} of {}", before - robot.getHealth(), foe.getHealth(), foe.getMaxHealth());
                });
                shot(name + "_burst");
                then(10, () -> game.options.keyAttack.setDown(false));
            }
            case INVENTION -> {
                there(5, player -> {
                    player.stopRiding();
                    player.teleportTo(player.serverLevel(), X, Y, Z + 9, 180, 5);
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Robots.GEAR.get(), 3));
                });
                there(5, player -> robot(player).interact(player, net.minecraft.world.InteractionHand.MAIN_HAND));
                camera(50, CameraType.FIRST_PERSON, false);
                shot(name + "_follows");
                there(40, player -> {
                    log("pilot: {} blocks away, alone {}", robot(player).distanceTo(player), robot(player).alone());
                    target = mob(player, EntityType.HUSK, X + 3, Z + 5);
                });
                shot(name + "_fights");
                there(5, player -> {
                    log("pilot: the husk has {} of {}", target.getHealth(), target.getMaxHealth());
                    target.discard();
                    robot(player).discard();
                    target = mob(player, EntityType.HUSK, X - 5, Z - 1);
                    player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(rpg.medievalrpg.gadget.Gadgets.WALKING_MINE.get(), 4));
                });
                look(5, 180, 45);
                then(6, () -> game.gameMode.useItemOn(game.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        new Vec3(X, Y, Z + 7), net.minecraft.core.Direction.UP, BlockPos.containing(X, Y - 1, Z + 7), false)));
                shot(name + "_mine");
                then(20, () -> {});
                shot(name + "_mine_runs");
                there(5, player -> {});
                then(60, () -> {});
                there(5, player -> log("mine: the husk has {} of {}", target.getHealth(), target.getMaxHealth()));
            }
        }
    }

    /** The windows: the specialties, the skills of every class, the forge, a new character and the manual. */
    private static void screens(Minecraft game) {
        camera(5, CameraType.FIRST_PERSON, false);
        then(15, () -> game.setScreen(new SpecialtyScreen(null)));
        shot("specialties");
        for (var archetype : SkillCatalog.get().list().stream().map(SkillCatalog.Skill::archetype).distinct().toList()) {
            there(8, player -> become(player, "human", archetype.getPath(), 30));
            then(12, () -> {
                ProgressionScreen.show(ProgressionScreen.Tab.SKILLS);
                game.setScreen(new ProgressionScreen());
            });
            shot("skills_" + archetype.getPath());
        }
        for (String race : new String[]{"gnome", "human"}) {
            there(12, player -> become(player, race, race.equals("gnome") ? "engineer" : "warrior", 30));
            for (var chapter : new rpg.medievalrpg.manual.ManualChapter[]{rpg.medievalrpg.manual.ManualChapter.ROBOT, rpg.medievalrpg.manual.ManualChapter.HUNTER}) {
                then(6, () -> game.setScreen(ManualScreen.at(chapter)));
                then(6, () -> game.screen.mouseScrolled(0, 0, 0, -1000));
                shot("own_" + race + "_" + chapter.name().toLowerCase(java.util.Locale.ROOT));
            }
        }
        then(5, () -> game.setScreen(null));
        there(20, player -> {
            become(player, "dwarf", "warrior", 30);
            player.setData(ModAttachments.FORGE, new ForgeState(700, Set.of(Rune.FURY, Rune.FROST, Rune.EMBER)));
            player.getInventory().clearContent();
            var sword = new ItemStack(Items.DIAMOND_SWORD);
            sword.set(RuneItems.RUNES.get(), List.of(Rune.FURY, Rune.EMBER));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, sword);
            player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
            for (var item : RuneItems.items()) player.getInventory().add(new ItemStack(item, Math.min(4, item.getDefaultMaxStackSize())));
            player.serverLevel().setBlockAndUpdate(new BlockPos(6015, 220, 6027), RuneItems.FORGE.get().defaultBlockState());
            player.teleportTo(player.serverLevel(), X, Y, 6024.5, 0, 25);
        });
        shot("forge_block");
        then(15, () -> game.gameMode.useItemOn(game.player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                new Vec3(X, Y + 0.9, 6027.5), net.minecraft.core.Direction.UP, new BlockPos(6015, 220, 6027), false)));
        shot("forge");
        then(5, () -> game.player.closeContainer());
        for (var chapter : rpg.medievalrpg.manual.ManualChapter.values()) {
            then(8, () -> game.setScreen(ManualScreen.at(chapter)));
            shot("manual_" + chapter.name().toLowerCase(java.util.Locale.ROOT));
        }
        then(5, () -> game.setScreen(null));
    }

    /** Uses {@code skill} whatever it costs. */
    private static void use(ServerPlayer player, String skill) {
        player.setData(ModAttachments.VITALS, rpg.medievalrpg.player.progression.Vitals.FULL);
        player.getData(ModAttachments.SKILL_COOLDOWNS).clear();
        player.setData(ModAttachments.SKILLS, player.getData(ModAttachments.SKILLS).equip(0, Optional.of(id(skill))));
        log("{}: {}", skill, Medievalrpg.skills().use(player, 0));
    }

    /** A class with some monsters in front; {@code foes} is their distance. */
    private static void scene(Minecraft game, String race, String archetype, double foes, EntityType<? extends Mob> type, int many) {
        then(2, () -> {
            game.setScreen(null);
            game.gui.getChat().clearMessages(false);
        });
        camera(1, CameraType.FIRST_PERSON, false);
        there(25, player -> {
            clear(player);
            player.getInventory().clearContent();
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 12);
            become(player, race, archetype, 30);
            for (int i = 0; i < many; i++) {
                var foe = mob(player, type, X + (i - (many - 1) / 2.0) * 2, Z + foes);
                foe.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400);
                foe.setHealth(400);
            }
        });
    }

    /** What only the special classes can do. */
    private static void special(Minecraft game) {
        scene(game, "undead", "necromancer", 9, EntityType.PILLAGER, 1);
        there(10, player -> {
            var level = player.serverLevel();
            for (var type : List.of(EntityType.HUSK, rpg.medievalrpg.stronghold.Strongholds.type(rpg.medievalrpg.stronghold.Faction.ORC), EntityType.SPIDER)) {
                mob(player, type, X + (type == EntityType.HUSK ? -2.5 : type == EntityType.SPIDER ? 2.5 : 0), Z + 4).hurt(player.damageSources().playerAttack(player), 5000);
            }
        });
        there(14, player -> use(player, "mass_grave"));
        shot("special_risen");
        there(6, player -> use(player, "withering_cloud"));
        shot("special_cloud");
        scene(game, "ratman", "plague_alchemist", 7, EntityType.PILLAGER, 3);
        there(7, player -> use(player, "plague_flask"));
        shot("special_flask");
        then(45, () -> {});
        shot("special_plague");
        there(8, player -> use(player, "miasma"));
        shot("special_miasma");
        then(30, () -> {});
        shot("special_sick");
        then(1, () -> log("gauge {}", rpg.medievalrpg.special.Gauge.shown()));
        for (var species : List.of(EntityType.WOLF, EntityType.POLAR_BEAR, EntityType.AXOLOTL, EntityType.FROG, EntityType.HOGLIN, EntityType.OCELOT)) {
            scene(game, species == EntityType.AXOLOTL || species == EntityType.FROG ? "lizardman" : "beastfolk", "beast_master", 9, EntityType.PILLAGER, 1);
            there(4, player -> mob(player, species, X, Z + 3));
            there(18, player -> {
                player.setXRot(20);
                use(player, "call_beast");
            });
            then(1, () -> log("beast {}", game.level.getEntitiesOfClass(rpg.medievalrpg.special.Minion.class, game.player.getBoundingBox().inflate(20)).stream().map(one -> one.form().getString("id")).toList()));
            shot("special_beast_" + EntityType.getKey(species).getPath());
        }
        there(25, player -> use(player, "spirit_pack"));
        shot("special_spirits");
        scene(game, "troll", "colossus", 8, EntityType.PILLAGER, 3);
        there(4, player -> use(player, "great_boulder"));
        shot("special_boulder");
        there(6, player -> use(player, "stone_rain"));
        shot("special_rocks");
        there(6, player -> use(player, "fissure"));
        shot("special_fissure");
        scene(game, "dwarf", "rune_guardian", 6, EntityType.PILLAGER, 2);
        there(6, player -> {
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 24);
            use(player, "ward_rune");
            player.setXRot(18);
            player.setYRot(-20);
            use(player, "fire_rune");
            player.setYRot(22);
            use(player, "anchor_rune");
            player.setYRot(0);
        });
        then(12, () -> {});
        shot("special_runes");
        there(12, player -> {
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            player.teleportTo(player.serverLevel(), X, Y + 9, Z + 2, 0, 80);
        });
        shot("special_runes_above");
        there(4, player -> player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
        for (var archetype : new String[]{"totem_shaman", "monster_hunter"}) {
            boolean totems = archetype.equals("totem_shaman");
            scene(game, totems ? "orc" : "human", archetype, 8, EntityType.PILLAGER, 1);
            var set = totems ? List.of("healing_totem", "storm_totem", "war_totem", "earth_totem") : List.of("snare_trap", "fire_trap", "spike_trap");
            for (int i = 0; i < set.size(); i++) {
                int at = i;
                there(8, player -> {
                    player.teleportTo(player.serverLevel(), X + (at - (set.size() - 1) / 2.0) * 2, Y, Z + 2, 0, 12);
                    use(player, set.get(at));
                });
            }
            there(14, player -> {
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, totems ? 8 : 26);
                if (!totems) {
                    player.setXRot(0);
                    use(player, "mark_prey");
                    use(player, "silver_oil");
                    player.setXRot(20);
                }
            });
            shot("special_" + archetype);
        }
        scene(game, "elf", "moon_dancer", 2.6, EntityType.PILLAGER, 2);
        there(10, player -> {
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
            player.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(Items.GOLDEN_SWORD));
            player.setYRot(20);
        });
        there(12, player -> use(player, "hundred_cuts"));
        shot("special_cuts");
        there(3, player -> use(player, "eclipse"));
        shot("special_eclipse");
        for (var archetype : new String[]{"necromancer", "plague_alchemist", "beast_master", "colossus", "rune_guardian", "moon_dancer", "totem_shaman", "monster_hunter"}) {
            there(8, player -> become(player, "human", archetype, 30));
            then(12, () -> {
                ProgressionScreen.show(ProgressionScreen.Tab.SKILLS);
                game.setScreen(new ProgressionScreen());
            });
            shot("special_page_" + archetype);
        }
        then(3, () -> game.setScreen(null));
    }

    /** The lords of the evil peoples, two by two, their soldiers and a moment of each fight. */
    private static void lords(Minecraft game) {
        var kinds = rpg.medievalrpg.stronghold.LordKind.values();
        there(10, player -> become(player, "human", "knight", 30));
        then(2, () -> game.setScreen(null));
        camera(1, CameraType.FIRST_PERSON, true);
        boolean only = System.getenv("MEDIEVALRPG_DEVTOUR").equals("lords fight");
        for (int k = 0; k < kinds.length && !only; k += 2) {
            int first = k;
            there(22, player -> {
                clear(player);
                player.getInventory().clearContent();
                player.teleportTo(player.serverLevel(), X, Y, Z, 0, 2);
                for (int i = first; i < Math.min(first + 2, kinds.length); i++) mob(player, rpg.medievalrpg.stronghold.Strongholds.lord(kinds[i]), X + (i == first ? 1.4 : -1.4), Z + 4.6);
            });
            shot("lords_" + k / 2);
        }
        there(22, player -> {
            clear(player);
            var factions = rpg.medievalrpg.stronghold.Faction.values();
            for (int i = 0; i < 4; i++) {
                var faction = factions[factions.length - 4 + i];
                mob(player, rpg.medievalrpg.stronghold.Strongholds.type(faction), X + 3.6 - i * 2.4, Z + 5);
                var captain = (rpg.medievalrpg.stronghold.Renegade) mob(player, rpg.medievalrpg.stronghold.Strongholds.type(faction), X + 4.8 - i * 2.4, Z + 6.4);
                captain.takeUp(rpg.medievalrpg.stronghold.Faction.Role.CAPTAIN);
            }
        });
        shot("soldiers");
        for (var kind : kinds) {
            there(26, player -> {
                clear(player);
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.teleportTo(player.serverLevel(), X, Y + 9, Z - 5, 0, 42);
                var golem = mob(player, EntityType.HUSK, X + 1, Z + 1);
                golem.setInvulnerable(true);
                var lord = (rpg.medievalrpg.stronghold.Lord) mob(player, rpg.medievalrpg.stronghold.Strongholds.lord(kind), X, Z + 8);
                lord.setNoAi(false);
                lord.station(lord.blockPosition(), 25);
                lord.rehearse(golem);
            });
            shot("fight_" + kind.id());
        }
        there(5, player -> player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
    }

    /** What is worn and held: the regalia, the weapons of the bosses and every new item in a frame. */
    /** The main story: those who are in it, what they say, the journal and the Margin. */
    private static void story(Minecraft game) {
        var kinds = rpg.medievalrpg.story.FigureKind.values();
        there(20, player -> become(player, "human", "warrior", 20));
        then(2, () -> game.setScreen(null));
        camera(1, CameraType.FIRST_PERSON, true);
        there(24, player -> {
            clear(player);
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 6);
            for (int i = 0; i < 6; i++) rpg.medievalrpg.story.StoryThings.show(player.serverLevel(), kinds[i], new net.minecraft.world.phys.Vec3(X + 4 - i * 1.6, Y, Z + 5.2), player);
            for (int i = 0; i < 3; i++) mob(player, rpg.medievalrpg.story.StoryThings.blot(), X + 2 - i * 2, Z + 8);
        });
        shot("story_people");
        there(24, player -> {
            clear(player);
            for (int i = 0; i < 3; i++) mob(player, rpg.medievalrpg.story.StoryThings.blot(), X + 1.6 - i * 1.6, Z + 3.4);
        });
        shot("story_blots");
        camera(1, CameraType.FIRST_PERSON, false);
        there(30, player -> {
            clear(player);
            rpg.medievalrpg.story.Story.jump(player, rpg.medievalrpg.story.StoryStep.MEET, rpg.medievalrpg.story.Ending.NAME);
            rpg.medievalrpg.story.Story.talk(player, rpg.medievalrpg.story.StoryThings.show(player.serverLevel(), kinds[0], new net.minecraft.world.phys.Vec3(X, Y, Z + 3), player));
        });
        then(4, () -> game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0));
        shot("story_meet");
        then(4, () -> game.setScreen(null));
        command(24, "rpg story first_coin");
        shot("story_hud");
        for (var one : new String[] {"small_favour", "three", "the_chair", "done"}) {
            command(6, "rpg story " + one + " name");
            then(6, () -> game.setScreen(new StoryScreen()));
            shot("story_journal_" + one);
            then(2, () -> game.setScreen(null));
        }
        there(16, player -> rpg.medievalrpg.story.Story.talk(player, rpg.medievalrpg.story.StoryThings.show(player.serverLevel(), kinds[0], new net.minecraft.world.phys.Vec3(X, Y, Z + 3), player)));
        then(6, () -> press(game, "talk.ask"));
        shot("story_ask");
        then(2, () -> game.setScreen(null));
    }

    /** The end of the story: the page, the Corrector fighting and the chair. */
    private static void margin(Minecraft game) {
        var kinds = rpg.medievalrpg.story.FigureKind.values();
        there(20, player -> become(player, "human", "warrior", 20));
        then(2, () -> game.setScreen(null));
        there(50, player -> {
            rpg.medievalrpg.story.Story.jump(player, rpg.medievalrpg.story.StoryStep.MARGIN, rpg.medievalrpg.story.Ending.NAME);
            rpg.medievalrpg.story.StoryThings.margin(player);
        });
        camera(1, CameraType.FIRST_PERSON, true);
        shot("margin_gate");
        there(40, player -> player.teleportTo(player.serverLevel(), player.getX(), player.getY(), -11, 0, 0));
        camera(6, CameraType.FIRST_PERSON, false);
        then(4, () -> { if (game.screen != null) game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0); });
        shot("margin_meet");
        then(30, () -> { if (game.screen != null) game.screen.onClose(); });
        there(1, player -> {
            player.setInvulnerable(true);
            player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
            var lord = player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.stronghold.Lord.class, player.getBoundingBox().inflate(60)).getFirst();
            var husk = EntityType.HUSK.create(player.serverLevel());
            husk.moveTo(lord.getX(), lord.getY(), lord.getZ() - 5, 0, 0);
            husk.setInvulnerable(true);
            husk.setPersistenceRequired();
            player.serverLevel().addFreshEntity(husk);
            lord.rehearse(husk);
            player.teleportTo(player.serverLevel(), lord.getX() + 9, lord.getY() + 8, lord.getZ() - 9, 45, 35);
        });
        for (int k = 0; k < 7; k++) {
            then(24, () -> {});
            shot("margin_fight_" + k);
        }
        there(60, player -> {
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            player.teleportTo(player.serverLevel(), Math.round(player.getX() / 1024) * 1024 + 0.5, 65, 15, 0, -4);
            for (var one : player.serverLevel().getEntitiesOfClass(Mob.class, player.getBoundingBox().inflate(80))) {
                if (one instanceof rpg.medievalrpg.stronghold.Lord) one.hurt(player.level().damageSources().genericKill(), Float.MAX_VALUE);
                else if (one.getType() == EntityType.HUSK) one.discard();
            }
        });
        camera(1, CameraType.FIRST_PERSON, true);
        shot("margin_chair");
        there(12, player -> player.teleportTo(player.serverLevel(), Math.round(player.getX() / 1024) * 1024 - 14.5, 65, 6.5, 90, 0));
        shot("margin_seat");
        // All of it from outside: where from, seen from the middle of the page, and where to.
        double[][] views = {{0, 100, -62, 0, 32}, {0, 122, -4, 0, 90}, {-50, 92, -30, -58, 20}, {30, 84, 8, 38, 14}, {-26, 82, 22, 70, 12}, {24, 78, -20, -110, 8}, {-22, 78, -24, 60, 10}, {0, 68, 14, 180, 2}};
        for (int k = 0; k < views.length; k++) {
            var view = views[k];
            there(14, player -> {
                player.setGameMode(net.minecraft.world.level.GameType.SPECTATOR);
                player.teleportTo(player.serverLevel(), Math.round(player.getX() / 1024) * 1024 + 0.5 + view[0], view[1], view[2], (float) view[3], (float) view[4]);
            });
            shot("margin_view_" + k);
        }
        there(4, player -> player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL));
        camera(1, CameraType.FIRST_PERSON, false);
        there(16, player -> {
            var her = player.serverLevel().getEntitiesOfClass(rpg.medievalrpg.story.Figure.class, player.getBoundingBox().inflate(60), one -> one.kind() == kinds[0]).getFirst();
            player.teleportTo(player.serverLevel(), her.getX(), her.getY(), her.getZ() - 3, 0, 0);
            rpg.medievalrpg.story.Story.talk(player, her);
        });
        then(6, () -> press(game, "talk.skip"));
        then(12, () -> { if (game.screen != null) game.screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0); });
        shot("margin_choice");
        then(2, () -> game.setScreen(null));
        there(20, player -> {
            player.setInvulnerable(false);
            player.teleportTo(player.server.overworld(), X, Y, Z, 0, 0);
            rpg.medievalrpg.story.Story.jump(player, rpg.medievalrpg.story.StoryStep.MEET, rpg.medievalrpg.story.Ending.NAME);
        });
    }

    private static void dressed(Minecraft game) {
        there(10, player -> {
            clear(player);
            player.getInventory().clearContent();
            player.teleportTo(player.serverLevel(), X, Y, Z, 0, 8);
            var king = villager(player, "human", X - 1, Z + 3);
            var dwarf = villager(player, "dwarf", X + 1, Z + 3);
            for (Item piece : RegaliaItems.items()) {
                var slot = ((ArmorItem) piece).getEquipmentSlot();
                for (var wearer : new Mob[]{king, dwarf}) wearer.setItemSlot(slot, new ItemStack(piece));
                player.setItemSlot(slot, new ItemStack(piece));
            }
        });
        camera(30, CameraType.FIRST_PERSON, true);
        shot("king");
        camera(15, CameraType.THIRD_PERSON_FRONT, true);
        shot("regalia");
        there(30, player -> {
            clear(player);
            var weapons = BossWeapon.values();
            for (int i = 0; i < weapons.length; i++) {
                var holder = mob(player, EntityType.SKELETON, X - (weapons.length - 1) / 2.0 * 1.1 + i * 1.1, Z + 3);
                holder.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET));
                holder.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, weapons[i].stack(player.registryAccess()));
            }
        });
        camera(15, CameraType.FIRST_PERSON, true);
        shot("weapons_held");
        there(20, player -> {
            clear(player);
            player.getInventory().clearContent();
            player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
            var stacks = new ArrayList<ItemStack>();
            for (var weapon : BossWeapon.values()) stacks.add(weapon.stack(player.registryAccess()));
            for (var item : RegaliaItems.items()) stacks.add(new ItemStack(item));
            for (var item : RuneItems.items()) stacks.add(new ItemStack(item));
            for (var module : RobotModule.values()) if (module.specialty() != null) stacks.add(new ItemStack(Robots.item(module)));
            stacks.add(new ItemStack(rpg.medievalrpg.gadget.Gadgets.WALKING_MINE.get()));
            for (var stack : stacks) if (!player.getInventory().add(stack)) log("no room for {}", stack);
        });
        then(15, () -> game.setScreen(new net.minecraft.client.gui.screens.inventory.InventoryScreen(game.player)));
        shot("items");
        then(5, () -> game.setScreen(null));
        then(5, () -> {
            for (var item : BuiltInRegistries.ITEM) {
                if (!BuiltInRegistries.ITEM.getKey(item).getNamespace().equals(Medievalrpg.MODID)) continue;
                var model = game.getItemRenderer().getItemModelShaper().getItemModel(item);
                if (model == null || model == game.getModelManager().getMissingModel()) log("no model for {}", item);
                if (item.getDescription().getString().contains("medievalrpg")) log("no name for {}", item.getDescriptionId());
            }
            for (Block block : BuiltInRegistries.BLOCK) {
                if (!BuiltInRegistries.BLOCK.getKey(block).getNamespace().equals(Medievalrpg.MODID)) continue;
                for (var state : block.getStateDefinition().getPossibleStates()) {
                    if (state.getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL
                            && game.getBlockRenderer().getBlockModel(state) == game.getModelManager().getMissingModel()) log("no model for {}", state);
                }
            }
            log("done");
        });
    }
}
