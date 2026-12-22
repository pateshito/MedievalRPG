package rpg.medievalrpg.client;

import com.mojang.logging.LogUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.networking.RoyalPackets;
import rpg.medievalrpg.networking.SkillPackets;
import rpg.medievalrpg.village.Settlements;

import java.util.Locale;

/**
 * Development aid, in dev runs only: with MEDIEVALRPG_DEVKING set, walks the road to the king on foot and in survival
 * (building the capital first if the world has none): up the whole stair of the tower, the audience, the duel, the quests
 * and the ultimate skill. Saves king_*.png screenshots, logs each step and closes the game.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevKing {
    private static final boolean ON = System.getenv("MEDIEVALRPG_DEVKING") != null;
    /** With the value "audience", goes straight to the hall instead of walking up. */
    private static final boolean AUDIENCE = "audience".equals(System.getenv("MEDIEVALRPG_DEVKING"));
    private static volatile BlockPos capital, master;
    private static volatile java.util.UUID masterId;
    private static int ticks, stage, since;
    private static double highest;

    private DevKing() {}

    private static void next(String name) {
        LogUtils.getLogger().info("DevKing: {} after {} ticks", name, since);
        stage++;
        since = 0;
    }

    private static void run(String... commands) {
        for (var command : commands) Minecraft.getInstance().player.connection.sendCommand(command);
    }

    private static void grab(String name) {
        var game = Minecraft.getInstance();
        Screenshot.grab(game.gameDirectory, "king_" + name + ".png", game.getMainRenderTarget(), message -> {});
    }

    private static void tp(double x, double y, double z, double yaw, double pitch) {
        run(String.format(Locale.ROOT, "tp @s %.2f %.2f %.2f %.1f %.1f", capital.getX() + 0.5 + x, capital.getY() + y, capital.getZ() + 0.5 + z, yaw, pitch));
    }

    /** Looks at a point relative to the centre of the capital and walks if asked to. */
    private static void walk(double x, double z, boolean go) {
        var game = Minecraft.getInstance();
        double dx = capital.getX() + 0.5 + x - game.player.getX(), dz = capital.getZ() + 0.5 + z - game.player.getZ();
        game.player.setYRot((float) Math.toDegrees(Math.atan2(-dx, dz)));
        game.options.keyUp.setDown(go);
        // Some steps of the stair are a whole block high near the pillar: hop over them like anyone would.
        game.options.keyJump.setDown(go && game.player.horizontalCollision && game.player.onGround());
    }

    private static void press(net.minecraft.client.gui.screens.Screen screen, String button) {
        screen.children().stream().filter(child -> child instanceof net.minecraft.client.gui.components.AbstractWidget widget
                && widget.getMessage().getString().equals(button)).findFirst().ifPresent(child -> {
            var widget = (net.minecraft.client.gui.components.AbstractWidget) child;
            screen.mouseClicked(widget.getX() + 4, widget.getY() + 4, 0);
        });
    }

    private static Villager king() {
        for (var entity : Minecraft.getInstance().level.entitiesForRendering()) {
            if (entity instanceof Villager villager && villager.getMaxHealth() > 400) return villager;
        }
        return null;
    }

    private static void talk() {
        var game = Minecraft.getInstance();
        var king = king();
        LogUtils.getLogger().info("DevKing: talking to {} from {}, {} away, reach {}", king, game.player.position(), king == null ? 0 : king.distanceTo(game.player),
                game.player.entityInteractionRange());
        if (king != null) game.gameMode.interact(game.player, king, InteractionHand.MAIN_HAND);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!ON || game.player == null) return;
        if (game.screen instanceof net.minecraft.client.gui.screens.PauseScreen) game.setScreen(null);
        ticks++;
        since++;
        var player = game.player;
        var server = game.getSingleplayerServer();
        double x = capital == null ? 0 : player.getX() - capital.getX() - 0.5, z = capital == null ? 0 : player.getZ() - capital.getZ() - 0.5;
        double height = capital == null ? 0 : player.getY() - capital.getY() - 3;
        switch (stage) {
            case 0 -> {
                if (since == 40) {
                    game.options.pauseOnLostFocus = false;
                    run("gamemode spectator", "time set noon", "weather clear", "gamerule doDaylightCycle false", "gamerule doMobSpawning false", "rpg king reset @s");
                }
                if (since < 60) return;
                if (since % 20 == 0) server.execute(() -> Settlements.get(server.overworld()).capital().ifPresent(found -> capital = found.center));
                if (since == 100 && capital == null) run("tp @s 1500 200 700");
                if (since == 200 && capital == null) run("rpg settlements capital build");
                if (capital != null) {
                    next("capital at " + capital.toShortString());
                    if (AUDIENCE) {
                        tp(0, 86, 5, 180, 0);
                        run("gamemode survival", "rpg king pass @s");
                        stage = 3;
                        since = -60;
                    }
                }
            }
            case 1 -> {
                if (since == 1) tp(0, 5, 30, 180, -10);
                if (since == 100) run("rpg king status", "gamemode survival", "clear @s", "effect give @s minecraft:saturation infinite 5 true");
                // Without the pass the guards still throw everyone out.
                if (since > 120) walk(0, 0, since < 260);
                if (since == 280) {
                    LogUtils.getLogger().info("DevKing: without the pass it got to {} blocks from the middle", Math.hypot(x, z));
                    grab("0_expelled");
                    next("expelled");
                }
            }
            case 2 -> {
                if (since == 1) run("rpg king pass @s");
                if (since == 10) tp(0, 1, 24, 180, 0);
                if (since < 40) return;
                // In by the door and round to the foot of the stair, then up: always a little ahead along the spiral.
                double r = Math.hypot(x, z), angle = Math.atan2(z, x);
                if (height < 0.4 && r > 3.3) walk(0, 2.4, true);
                else {
                    double ahead = angle + 0.45;
                    walk(Math.cos(ahead) * 2.4, Math.sin(ahead) * 2.4, true);
                }
                if (height > highest + 10) {
                    highest = height;
                    LogUtils.getLogger().info("DevKing: at height {} of {}", height, 83);
                }
                if (since == 400) grab("1_stair");
                if (height > 82.9) next("climbed the stair on foot, at " + x + " " + z);
                if (since > 1_500) {
                    LogUtils.getLogger().error("DevKing: stuck on the stair at height {}, {} {}", height, x, z);
                    grab("1_stuck");
                    tp(0, 86, 5, 180, 0);
                    next("stuck");
                }
            }
            case 3 -> {
                // Off the stair by the west, round the opening and to the throne.
                if (AUDIENCE && since < 60) return;
                if (since < 25) walk(-5.4, 0.5, true);
                else if (since < 60) walk(-3.5, -3.5, true);
                else walk(0, -4, false);
                if (since == 70) {
                    LogUtils.getLogger().info("DevKing: in the hall at {} {} {}, king {}", x, height, z, king());
                    walk(0, -4, false);
                    grab("2_king_close");
                    tp(0, 86, 6.4, 180, 0);
                }
                if (since == 100) grab("3_hall");
                if (since == 105) tp(-5, 89, 5, -135, 20);
                if (since == 108) grab("4_hall_side");
                if (since == 130) tp(2.8, 86, -4, 90, -20);
                if (since == 150) grab("5_king");
                if (since == 155) talk();
                if (since == 175) grab("6_screen_low_level");
                if (since == 180) run("rpg player addxp @s 1000000");
                if (since == 200) grab("7_screen_duel");
                if (since == 210) next("audience");
            }
            case 4 -> {
                if (since == 1) {
                    game.setScreen(null);
                    run("effect give @s minecraft:resistance 90 4 true", "item replace entity @s weapon.mainhand with minecraft:diamond_sword");
                    PacketDistributor.sendToServer(new RoyalPackets.Action(RoyalPackets.Action.Kind.DUEL, ""));
                }
                var king = king();
                if (king != null) player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, king.getEyePosition());
                if (since == 60 || since == 145 || since == 158) grab("8_duel_" + since);
                if (since > 60 && since % 15 == 0 && king != null && king.distanceTo(player) < 4) {
                    game.gameMode.attack(player, king);
                    player.swing(InteractionHand.MAIN_HAND);
                }
                var state = KingScreen.snapshot();
                if (state != null && state.approved()) next("won the duel");
                else if (since > 1_400) next("DUEL NOT WON");
            }
            case 5 -> {
                if (since == 5) tp(2.8, 86, -4, 90, -20);
                if (since == 30) talk();
                // The mouse on the second quest, for its tooltip.
                if (since == 45) org.lwjgl.glfw.GLFW.glfwSetCursorPos(game.getWindow().getWindow(), 500, 320);
                if (since == 50) {
                    LogUtils.getLogger().info("DevKing: screen {}", game.screen);
                    grab("9_quests");
                }
                if (since == 52) PacketDistributor.sendToServer(new RoyalPackets.Action(RoyalPackets.Action.Kind.ACCEPT, "royal_granary"));
                if (since == 60) run("give @s minecraft:hay_block 32", "give @s minecraft:golden_carrot 7");
                if (since == 75) grab("10_quest_taken");
                if (since == 80) run("give @s minecraft:golden_carrot 9");
                if (since == 95) PacketDistributor.sendToServer(new RoyalPackets.Action(RoyalPackets.Action.Kind.TURN_IN, ""));
                if (since == 110) run("rpg king trust @s 140");
                if (since == 125) grab("11_trusted");
                if (since == 130) PacketDistributor.sendToServer(new RoyalPackets.Action(RoyalPackets.Action.Kind.ACCEPT, "crown_oath"));
                if (since == 145) grab("12_oath");
                if (since == 150) game.setScreen(null);
                if (since == 160) next("quests");
            }
            case 6 -> {
                // The last quest is done against the real enemies: its targets, whatever the class.
                if (since == 1) run("gamemode creative");
                if (since == 10) server.execute(DevKing::finishOath);
                if (since == 20) talk();
                if (since == 30) PacketDistributor.sendToServer(new RoyalPackets.Action(RoyalPackets.Action.Kind.TURN_IN, ""));
                if (since == 45) {
                    LogUtils.getLogger().info("DevKing: skills known {}", SkillClient.snapshot().unlocked());
                    game.setScreen(null);
                    run("gamemode survival");
                }
                if (since == 50) grab("13_hud");
                if (since == 55) run("execute at @s run summon minecraft:zombie ~ ~ ~2 {NoAI:1b,PersistenceRequired:1b,equipment:{}}");
                if (since == 70) PacketDistributor.sendToServer(new SkillPackets.Use(3));
                if (since == 73) grab("14_ultimate");
                if (since == 100) {
                    LogUtils.getLogger().info("DevKing: cooldowns {}", SkillClient.snapshot().cooldowns());
                    game.getToasts().clear();
                    var menu = new ProgressionScreen();
                    game.setScreen(menu);
                    press(menu, "Habilidades");
                }
                if (since == 110) next("ultimate");
            }
            case 7 -> {
                if (since == 5) {
                    grab("15_menu");
                    game.screen.mouseClicked(194, 176, 0);
                }
                if (since == 8) grab("15_ultimate_page");
                if (since == 10) {
                    game.setScreen(null);
                    run("rpg king reset @s", "clear @s", "gamemode creative");
                    server.execute(() -> {
                        var found = rpg.medievalrpg.npc.NpcPopulationAid.guildMaster(server.overworld(), capital);
                        LogUtils.getLogger().info("DevKing: the guild master is at {}", found);
                        master = found;
                        masterId = rpg.medievalrpg.npc.NpcPopulationAid.guildMasterId(server.overworld(), capital);
                    });
                }
                // Twice: the first time loads the place, and by then it may have walked.
                if (since == 30 && master != null) run("tp @s " + master.getX() + " " + master.getY() + " " + (master.getZ() + 1));
                if (since == 80) server.execute(() -> {
                    var entity = server.overworld().getEntity(masterId);
                    if (entity != null) server.getPlayerList().getPlayers().getFirst().teleportTo(server.overworld(), entity.getX(), entity.getY(), entity.getZ() + 1.2, 180, 0);
                });
                if (since == 85) {
                    for (var entity : game.level.entitiesForRendering()) {
                        if (entity instanceof Villager villager && villager.getUUID().equals(masterId)) {
                            game.gameMode.interact(player, villager, InteractionHand.MAIN_HAND);
                        }
                    }
                }
                if (since == 98) grab("16_master");
                if (since == 100 && game.screen instanceof DialogueScreen dialogue) press(dialogue, "La Torre");
                if (since == 115) grab("17_pass");
                if (since == 120) game.stop();
            }
            default -> game.stop();
        }
    }

    /** Kills one of each target of the quest in progress as many times as it asks. */
    private static void finishOath() {
        var server = Minecraft.getInstance().getSingleplayerServer();
        var player = server.getPlayerList().getPlayers().getFirst();
        var skills = rpg.medievalrpg.player.skill.SkillService.archetype(player).orElseThrow();
        for (var objective : rpg.medievalrpg.king.KingCatalog.get().lastFor(skills).objectives()) {
            var id = net.minecraft.resources.ResourceLocation.parse(objective.targetId());
            if (objective.type().equals("gather")) {
                player.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.core.registries.BuiltInRegistries.ITEM.get(id), objective.count()));
                continue;
            }
            for (int i = 0; i < objective.count(); i++) {
                var victim = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.get(id).create(server.overworld());
                victim.moveTo(player.position());
                server.overworld().addFreshEntity(victim);
                victim.hurt(player.damageSources().playerAttack(player), 100_000);
                victim.discard();
            }
        }
    }
}
