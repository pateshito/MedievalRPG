package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.Screen;

import java.util.function.Consumer;

/**
 * Development aid: with the environment variable MEDIEVALRPG_DEVSHOTS set, the character screen turns the figure to a
 * few angles and saves a screenshot of each in the screenshots folder, so the screen can be checked without looking
 * at the window.
 */
final class DevShots {
    private static final boolean ENABLED = System.getenv("MEDIEVALRPG_DEVSHOTS") != null;
    private static final float[] ANGLES = numbers("MEDIEVALRPG_DEVANGLES", "0,45,90,135,180,270");
    private static int ticks;

    private DevShots() {}

    /** The race to show, the variable's value when it names one. */
    static String race() {
        String value = System.getenv("MEDIEVALRPG_DEVSHOTS");
        return value == null || value.isBlank() || value.equals("1") ? null : value;
    }

    /** The look choices to show, from MEDIEVALRPG_DEVLOOK (comma-separated). */
    static int[] look() {
        float[] values = numbers("MEDIEVALRPG_DEVLOOK", "-1,-1,-1,-1,-1,-1,-1,-1,-1");
        int[] out = new int[values.length];
        for (int i = 0; i < values.length; i++) out[i] = (int) values[i];
        return out;
    }

    /** The number of the species to show, from MEDIEVALRPG_DEVBREED. */
    static int breed() {
        return (int) numbers("MEDIEVALRPG_DEVBREED", "0")[0];
    }

    /** The look tab to open, from MEDIEVALRPG_DEVTAB. */
    static int tab() {
        return (int) numbers("MEDIEVALRPG_DEVTAB", "0")[0];
    }

    /** The class to show, by its place in the sorted list, from MEDIEVALRPG_DEVCLASS. */
    static int archetype() {
        return (int) numbers("MEDIEVALRPG_DEVCLASS", "0")[0];
    }

    /** Where the character starts, a name of StartPlace, from MEDIEVALRPG_DEVSTART; null for the default. */
    static String start() {
        return System.getenv("MEDIEVALRPG_DEVSTART");
    }

    /** The colour whose free picker starts open, or -1, from MEDIEVALRPG_DEVPICKER. */
    static int picker() {
        return (int) numbers("MEDIEVALRPG_DEVPICKER", "-1")[0];
    }

    private static float[] numbers(String variable, String fallback) {
        String value = System.getenv(variable);
        String[] parts = (value == null || value.isBlank() ? fallback : value).split(",");
        float[] out = new float[parts.length];
        for (int i = 0; i < parts.length; i++) out[i] = Float.parseFloat(parts[i].trim());
        return out;
    }

    static boolean first() {
        return ticks == 0;
    }

    /**
     * In the world, with MEDIEVALRPG_DEVWORLD set: dresses the player in the armour it names (comma-separated items for
     * head, chest, legs and feet), turns the camera to face the player and saves dev_w0 (all armour shown), dev_w1 (the
     * helmet hidden with its toggle) and dev_w2 (from behind).
     */
    @net.neoforged.fml.common.EventBusSubscriber(modid = rpg.medievalrpg.Medievalrpg.MODID, value = net.neoforged.api.distmarker.Dist.CLIENT)
    static final class InWorld {
        private static int worldTicks;

        @net.neoforged.bus.api.SubscribeEvent
        static void tick(net.neoforged.neoforge.client.event.ClientTickEvent.Post event) {
            String armour = System.getenv("MEDIEVALRPG_DEVWORLD");
            var minecraft = Minecraft.getInstance();
            if (System.getenv("MEDIEVALRPG_DEVVILLAGE") != null) {
                village(minecraft, System.getenv("MEDIEVALRPG_DEVVILLAGE"));
                return;
            }
            if (System.getenv("MEDIEVALRPG_DEVMANUAL") != null) {
                manual(minecraft);
                return;
            }
            if (System.getenv("MEDIEVALRPG_DEVHUNTER") != null) {
                hunter(minecraft);
                return;
            }
            if (System.getenv("MEDIEVALRPG_DEVGUARDS") != null) {
                guards(minecraft);
                return;
            }
            if (System.getenv("MEDIEVALRPG_DEVGADGETS") != null) {
                gadgets(minecraft);
                return;
            }
            if (System.getenv("MEDIEVALRPG_DEVROBOT") != null) {
                robot(minecraft);
                return;
            }
            if (armour == null || minecraft.player == null || minecraft.screen != null
                    || rpg.medievalrpg.networking.RaceLooks.look(minecraft.player.getId()).isEmpty()) {
                return;
            }
            worldTicks++;
            var player = minecraft.player;
            String[] slots = {"armor.head", "armor.chest", "armor.legs", "armor.feet"};
            String[] items = armour.split(",");
            switch (worldTicks) {
                case 40 -> {
                    player.connection.sendCommand("time set noon");
                    player.connection.sendCommand("weather clear");
                    for (int i = 0; i < Math.min(items.length, slots.length); i++) {
                        player.connection.sendCommand("item replace entity @s " + slots[i] + " with " + items[i].trim());
                    }
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                    minecraft.options.hideGui = true;
                }
                case 100 -> grab(minecraft, "dev_w0.png");
                case 105 -> rpg.medievalrpg.networking.RaceLooks.toggleOwn(net.minecraft.world.entity.EquipmentSlot.HEAD);
                case 140 -> grab(minecraft, "dev_w1.png");
                case 145 -> {
                    rpg.medievalrpg.networking.RaceLooks.toggleOwn(net.minecraft.world.entity.EquipmentSlot.HEAD);
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_BACK);
                }
                case 180 -> grab(minecraft, "dev_w2.png");
                case 185, 260 -> {
                    // Where a character that chose its start stands, and where it comes back after dying.
                    if (start() == null) return;
                    com.mojang.logging.LogUtils.getLogger().info("DevShots start {}: at {}", worldTicks == 185 ? "before dying" : "after dying",
                            player.blockPosition());
                    if (worldTicks == 185) {
                        player.connection.sendCommand("gamerule doImmediateRespawn true");
                        player.connection.sendCommand("kill @s");
                    }
                }
                default -> {}
            }
            if (worldTicks > 40) {
                player.setXRot(12);
            }
        }

        private static final java.util.List<String> QUEUE = new java.util.ArrayList<>();
        private static String race;
        private static int since;
        private static int trip;

        /**
         * For every race of the comma-separated list: builds a village some way from the last one, then visits the
         * viewpoints its layout left in {@link rpg.medievalrpg.village.DevViews} and saves shot_{race}_{n}.png from
         * each. Closes the game at the end.
         */
        private static void village(Minecraft minecraft, String races) {
            var player = minecraft.player;
            if (player == null) return;
            if (minecraft.screen != null) {
                if (!(minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen)) return;
                minecraft.setScreen(null);
            }
            worldTicks++;
            if (worldTicks == 40) {
                minecraft.options.hideGui = true;
                minecraft.options.pauseOnLostFocus = false;
                for (String command : new String[]{"gamemode spectator", "time set noon", "weather clear", "gamerule doDaylightCycle false",
                        "gamerule doWeatherCycle false", "gamerule doMobSpawning false"}) player.connection.sendCommand(command);
                QUEUE.addAll(java.util.List.of(races.split(",")));
            }
            if (worldTicks < 60) return;
            var views = rpg.medievalrpg.village.DevViews.VIEWS;
            if (race == null) {
                if (QUEUE.isEmpty()) {
                    minecraft.stop();
                    return;
                }
                race = QUEUE.removeFirst();
                since = 0;
                trip++;
                rpg.medievalrpg.village.DevViews.reset();
                player.connection.sendCommand("tp @s " + trip * 1500 + " 200 " + trip * 700);
            }
            since++;
            // A race with a "!" after it gets its starting village, the big one, near the world's spawn.
            if (since == 20) {
                if (race.equals("capital")) minecraft.options.renderDistance().set(20);
                player.connection.sendCommand(race.equals("capital") ? "rpg settlements capital build" : "rpg settlements " + (race.endsWith("!") ? "starter" : "build") + " medievalrpg:" + race.replace("!", ""));
            }
            if (!rpg.medievalrpg.village.DevViews.ready || race.equals("capital") && !rpg.medievalrpg.village.DevViews.capital) {
                if (since > 20 * 240) race = null;
                else if (since > 20) since = 21;
                return;
            }
            // Three seconds at the first view, while the chunks arrive; then two a view.
            if (since == 22 && !views.isEmpty()) player.connection.sendCommand("tp @s " + views.getFirst());
            if (since < 90) return;
            int step = (since - 90) / 40, phase = (since - 90) % 40;
            if (race.equals("capital") && step >= views.size()) {
                trespass(minecraft, since - 90 - views.size() * 40);
                return;
            }
            if (step >= views.size() + Math.min(2, views.size())) {
                race = null;
                return;
            }
            if (phase == 0) player.connection.sendCommand("tp @s " + views.get(step % views.size()));
            if (phase == 37) light(minecraft, step);
            if (phase == 38) grab(minecraft, "shot_" + trip + "_" + race.replace("!", "") + "_" + step + ".png");
        }

        /**
         * With MEDIEVALRPG_DEVROBOT set: makes the player a gnome engineer on a platform high in the air, with a robot of
         * each frame and a wreck, and saves robot_{n}.png of the gnome, of the rider from all sides, of what the rider
         * sees, of the panel of the robot, of the robots and of six gnome neighbours, of the gadget bench, of its block and of
         * a flight with the jetpack, which it also logs. Closes the game at the end.
         */
        private static void robot(Minecraft minecraft) {
            var player = minecraft.player;
            var server = minecraft.getSingleplayerServer();
            if (player == null || server == null) return;
            if (minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen) minecraft.setScreen(null);
            worldTicks++;
            var front = net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
            var back = net.minecraft.client.CameraType.THIRD_PERSON_BACK;
            switch (worldTicks) {
                case 40 -> {
                    minecraft.options.pauseOnLostFocus = false;
                    for (String command : new String[]{"gamemode creative", "time set noon", "weather clear", "gamerule doMobSpawning false",
                            "tp @s 5015.5 221 5015.5 0 0"}) player.connection.sendCommand(command);
                    player.getAbilities().flying = true;
                }
                case 100 -> {
                    player.connection.sendCommand("fill 5000 219 5000 5030 219 5030 minecraft:smooth_stone");
                    player.connection.sendCommand("tp @s 5015.5 220 5015.5 0 0");
                }
                case 110 -> server.execute(() -> engineer(server.getPlayerList().getPlayer(player.getUUID())));
                case 130 -> {
                    minecraft.options.hideGui = true;
                    minecraft.options.setCameraType(front);
                }
                case 150 -> grab(minecraft, "robot_0.png");
                case 155 -> minecraft.options.setCameraType(back);
                case 170 -> grab(minecraft, "robot_1.png");
                case 175 -> server.execute(() -> {
                    var rider = server.getPlayerList().getPlayer(player.getUUID());
                    var near = rider.serverLevel().getEntitiesOfClass(rpg.medievalrpg.robot.SteamRobot.class, rider.getBoundingBox().inflate(4));
                    if (!near.isEmpty()) rider.startRiding(near.getFirst(), true);
                });
                case 200 -> minecraft.options.setCameraType(front);
                case 220 -> grab(minecraft, "robot_2.png");
                case 225 -> minecraft.options.setCameraType(back);
                case 240 -> grab(minecraft, "robot_3.png");
                case 245 -> {
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    minecraft.options.hideGui = false;
                }
                case 260 -> grab(minecraft, "robot_4.png");
                case 265 -> player.sendOpenInventory();
                case 290 -> grab(minecraft, "robot_5.png");
                case 300 -> {
                    player.closeContainer();
                    minecraft.options.hideGui = true;
                    player.connection.sendCommand("ride @s dismount");
                }
                case 310 -> player.connection.sendCommand("gamemode spectator");
                case 315 -> player.connection.sendCommand("tp @s 5015.5 221.5 5027.5 180 12");
                case 345 -> grab(minecraft, "robot_6.png");
                case 350 -> player.connection.sendCommand("tp @s 5025.5 219.6 5012.5 180 10");
                case 375 -> grab(minecraft, "robot_7.png");
                case 380 -> {
                    minecraft.options.hideGui = false;
                    minecraft.options.setCameraType(front);
                    for (String command : new String[]{"gamemode survival", "tp @s 5003.5 220 5003.5 0 0", "give @s coal 8", "give @s diamond_pickaxe[damage=1561,medievalrpg:unusable={}]", "give @s bow[damage=384,medievalrpg:unusable={}]",
                            "setblock 5004 220 5005 medievalrpg:gadget_bench"}) player.connection.sendCommand(command);
                }
                case 400 -> minecraft.gameMode.useItemOn(player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                        new net.minecraft.world.phys.Vec3(5004.5, 220.8, 5005.5), net.minecraft.core.Direction.UP, new net.minecraft.core.BlockPos(5004, 220, 5005), false));
                case 420 -> grab(minecraft, "robot_8.png");
                case 425 -> {
                    player.closeContainer();
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                }
                case 430 -> grab(minecraft, "robot_9.png");
                case 435 -> minecraft.options.setCameraType(back);
                default -> {}
            }
            if (worldTicks >= 440 && worldTicks < 560) {
                // Jumps, lets go, and holds the key until the jetpack stops by itself.
                minecraft.options.keyJump.setDown(worldTicks < 443 || worldTicks > 445);
                if (worldTicks % 10 == 0) com.mojang.logging.LogUtils.getLogger().info("DevShots jetpack {}: {} blocks up, {}, health {}", worldTicks,
                        String.format("%.1f", player.getY() - 220), player.getData(rpg.medievalrpg.registry.ModAttachments.CLIENT_JETPACK), player.getHealth());
                if (worldTicks == 475) grab(minecraft, "robot_10.png");
            }
            if (worldTicks == 560) {
                minecraft.options.keyJump.setDown(false);
                minecraft.stop();
            }
        }

        private static net.minecraft.core.BlockPos lock;

        /**
         * With MEDIEVALRPG_DEVGUARDS set: a row of guards of every race on a platform high in the air, at rest and fighting
         * (guards_{n}.png); then goes to the nearest village, logs who lives there and tries the pick at every angle of the
         * lock of a chest until it opens (lock_{n}.png), or until somebody catches the thief.
         */
        private static void guards(Minecraft minecraft) {
            var player = minecraft.player;
            var server = minecraft.getSingleplayerServer();
            if (player == null || server == null) return;
            minecraft.options.pauseOnLostFocus = false;
            if (minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen) minecraft.setScreen(null);
            worldTicks++;
            var log = com.mojang.logging.LogUtils.getLogger();
            var where = net.minecraft.core.BlockPos.containing(5003, 220, 5010);
            switch (worldTicks) {
                case 40 -> {
                    for (String command : new String[]{"gamemode spectator", "time set noon", "weather clear", "gamerule doMobSpawning false",
                            "gamerule doDaylightCycle false", "tp @s 5015.5 222 5022.5 180 15"}) player.connection.sendCommand(command);
                    minecraft.options.hideGui = true;
                }
                case 100 -> player.connection.sendCommand("fill 5000 219 4996 5030 219 5024 minecraft:smooth_stone");
                case 110 -> server.execute(() -> rpg.medievalrpg.npc.NpcGuards.parade(server.overworld(), where));
                case 135 -> grab(minecraft, "guards_0.png");
                case 140 -> player.connection.sendCommand("tp @s 5009.5 221.2 5016.5 180 8");
                case 150 -> grab(minecraft, "guards_1.png");
                case 155 -> player.connection.sendCommand("tp @s 5021.5 221.2 5016.5 180 8");
                case 165 -> grab(minecraft, "guards_2.png");
                case 170 -> player.connection.sendCommand("tp @s 5015.5 226 5022.5 180 30");
                case 400 -> grab(minecraft, "guards_3.png");
                case 405 -> {
                    for (int i = 0; i < 8; i++) player.connection.sendCommand("summon husk " + (5004 + i * 3) + " 220 4999");
                }
                case 440 -> grab(minecraft, "guards_4.png");
                case 470 -> grab(minecraft, "guards_5.png");
                case 540 -> {
                    grab(minecraft, "guards_6.png");
                    server.execute(() -> {
                        var level = server.overworld();
                        log.info("DevShots guards: {} husks left", level.getEntitiesOfClass(net.minecraft.world.entity.monster.Husk.class,
                                new net.minecraft.world.phys.AABB(where).inflate(60)).size());
                        var village = rpg.medievalrpg.village.Settlements.get(level).nearest(level.getSharedSpawnPos(), null).orElseThrow();
                        log.info("DevShots village: {} at {}", village.race, village.center);
                        server.getPlayerList().getPlayer(player.getUUID()).teleportTo(level, village.center.getX(), village.center.getY() + 12, village.center.getZ(), 0, 40);
                    });
                }
                case 840, 1_000 -> server.execute(() -> {
                    var level = server.overworld();
                    var village = rpg.medievalrpg.village.Settlements.get(level).nearest(level.getSharedSpawnPos(), null).orElseThrow();
                    var around = new net.minecraft.world.phys.AABB(village.center).inflate(80);
                    log.info("DevShots village: {} golems, {} guards", level.getEntitiesOfClass(net.minecraft.world.entity.animal.IronGolem.class, around).size(),
                            level.getEntitiesOfClass(net.minecraft.world.entity.npc.Villager.class, around, villager -> villager.getPersistentData()
                                    .getString("medievalrpg:village_role").equals("barracks")).stream().map(guard -> guard.blockPosition() + " " + guard.getMainHandItem()
                                    + " " + guard.getHealth()).toList());
                    if (worldTicks < 900) return;
                    var chests = rpg.medievalrpg.npc.VillageLocks.near(level, village.center, 60);
                    log.info("DevShots locks: {}", chests);
                    for (var chest : chests) {
                        for (var side : net.minecraft.core.Direction.Plane.HORIZONTAL) {
                            var foot = chest.relative(side);
                            if (lock != null || !level.getBlockState(foot).isAir() || !level.getBlockState(foot.above()).isAir()) continue;
                            lock = chest;
                            var thief = server.getPlayerList().getPlayer(player.getUUID());
                            thief.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                            thief.getInventory().add(new net.minecraft.world.item.ItemStack(rpg.medievalrpg.registry.ModItems.lockpick(), 40));
                            thief.teleportTo(level, foot.getX() + 0.5, foot.getY(), foot.getZ() + 0.5, side.getOpposite().toYRot(), 35);
                        }
                    }
                });
                case 1_030 -> {
                    minecraft.options.hideGui = false;
                    if (lock != null) minecraft.gameMode.useItemOn(player, net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
                            net.minecraft.world.phys.Vec3.atCenterOf(lock), net.minecraft.core.Direction.UP, lock, false));
                }
                case 1_045 -> grab(minecraft, "lock_0.png");
                default -> {}
            }
            if (worldTicks > 3_010) minecraft.stop();
            if (worldTicks <= 1_050 || worldTicks >= 3_000) return;
            int turn = (worldTicks - 1_050) / 25, step = (worldTicks - 1_050) % 25;
            if (minecraft.screen instanceof LockpickScreen screen) {
                double way = Math.toRadians(180 - Math.min(180, turn * 9));
                double x = screen.width / 2.0 + Math.cos(way) * 60, y = screen.height / 2.0 - 20 - Math.sin(way) * 60;
                if (step == 2) {
                    screen.mouseMoved(x, y);
                    screen.keyPressed(org.lwjgl.glfw.GLFW.GLFW_KEY_SPACE, 0, 0);
                }
                if (step == 9) grab(minecraft, "lock_turn_" + turn + ".png");
            } else if (step == 20) {
                log.info("DevShots lock ended after {} turns with {}", turn, minecraft.screen);
                grab(minecraft, "lock_end.png");
                worldTicks = 3_000;
            }
        }

        /**
         * With MEDIEVALRPG_DEVMANUAL set: saves every chapter of the manual as a gnome engineer reads it (manual_g*), from
         * its top and from its end.
         */
        private static void manual(Minecraft minecraft) {
            var player = minecraft.player;
            var server = minecraft.getSingleplayerServer();
            if (player == null || server == null) return;
            minecraft.options.pauseOnLostFocus = false;
            if (minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen) minecraft.setScreen(null);
            worldTicks++;
            if (worldTicks == 30) player.connection.sendCommand("give @s medievalrpg:adventurers_manual");
            if (worldTicks == 50) grab(minecraft, "manual_hand.png");
            if (worldTicks == 55) minecraft.gameMode.useItem(player, net.minecraft.world.InteractionHand.MAIN_HAND);
            if (worldTicks == 65) grab(minecraft, "manual_own.png");
            if (worldTicks == 70) server.execute(() -> {
                var reader = server.getPlayerList().getPlayer(player.getUUID());
                var gnome = net.minecraft.resources.ResourceLocation.parse("medievalrpg:gnome");
                reader.setData(rpg.medievalrpg.registry.ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(System.currentTimeMillis())
                        .createCharacter(new rpg.medievalrpg.player.character.CharacterIdentity("Gnomo", gnome,
                                net.minecraft.resources.ResourceLocation.parse("medievalrpg:engineer"))).orElseThrow());
                rpg.medievalrpg.networking.CharacterPackets.synchronize(reader);
                for (var step : new rpg.medievalrpg.manual.FirstStep[]{rpg.medievalrpg.manual.FirstStep.TALK, rpg.medievalrpg.manual.FirstStep.ROBOT}) {
                    rpg.medievalrpg.manual.Manual.done(reader, step);
                }
            });
            if (worldTicks < 90) return;
            var chapters = rpg.medievalrpg.manual.ManualChapter.values();
            int page = (worldTicks - 90) / 20, step = (worldTicks - 90) % 20;
            if (page >= chapters.length) {
                minecraft.stop();
                return;
            }
            if (step == 1) minecraft.setScreen(ManualScreen.at(chapters[page]));
            if (step == 8) grab(minecraft, "manual_g" + page + ".png");
            if (step == 10) minecraft.screen.mouseScrolled(0, 0, 0, -1000);
            if (step == 18) grab(minecraft, "manual_g" + page + "_end.png");
        }

        /**
         * With MEDIEVALRPG_DEVHUNTER set: makes the player a human hunter on a platform high in the air and saves
         * hunter_{n}.png of the gear worn, the table, its block, the bestiary, the chapter of the manual and the bow.
         */
        private static void hunter(Minecraft minecraft) {
            var player = minecraft.player;
            var server = minecraft.getSingleplayerServer();
            if (player == null || server == null) return;
            minecraft.options.pauseOnLostFocus = false;
            if (minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen) minecraft.setScreen(null);
            worldTicks++;
            java.util.function.Consumer<java.util.function.Consumer<net.minecraft.server.level.ServerPlayer>> there =
                    action -> server.execute(() -> action.accept(server.getPlayerList().getPlayer(player.getUUID())));
            var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
            var table = new net.minecraft.core.BlockPos(5000, 200, 5003);
            minecraft.getToasts().clear();
            switch (worldTicks) {
                case 30 -> there.accept(human -> {
                    var level = human.serverLevel();
                    level.setDayTime(6000);
                    for (var pos : net.minecraft.core.BlockPos.betweenClosed(4992, 199, 4992, 5008, 199, 5008)) level.setBlockAndUpdate(pos, net.minecraft.world.level.block.Blocks.STONE_BRICKS.defaultBlockState());
                    level.setBlockAndUpdate(table, rpg.medievalrpg.hunter.HunterItems.TABLE.get().defaultBlockState());
                    human.setData(rpg.medievalrpg.registry.ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(System.currentTimeMillis())
                            .createCharacter(new rpg.medievalrpg.player.character.CharacterIdentity("Cazador", rpg.medievalrpg.hunter.Hunter.RACE,
                                    net.minecraft.resources.ResourceLocation.parse("medievalrpg:warrior"))).orElseThrow());
                    rpg.medievalrpg.networking.CharacterPackets.synchronize(human);
                    rpg.medievalrpg.hunter.Hunter.set(human, true);
                    human.getInventory().clearContent();
                    for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                            net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET}) {
                        human.setItemSlot(slot, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.hunter.HunterItems.armor(slot)));
                    }
                    human.setItemInHand(hand, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.hunter.HunterItems.SWORD.get()));
                    human.teleportTo(level, 5000.5, 200, 5000.5, 0, 25);
                });
                case 90 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                case 110 -> grab(minecraft, "hunter_0.png");
                case 112 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                case 130 -> grab(minecraft, "hunter_1.png");
                case 135 -> there.accept(human -> {
                    var gear = new net.minecraft.world.item.ItemStack(rpg.medievalrpg.hunter.HunterItems.SWORD.get());
                    gear.set(rpg.medievalrpg.hunter.HunterItems.GEAR.get(), new rpg.medievalrpg.hunter.GearState(java.util.List.of(rpg.medievalrpg.hunter.Prey.ZOMBIE,
                            rpg.medievalrpg.hunter.Prey.SPIDER), java.util.List.of(rpg.medievalrpg.hunter.Prey.SPIDER, rpg.medievalrpg.hunter.Prey.SKELETON)));
                    for (var item : rpg.medievalrpg.hunter.HunterItems.items()) if (human.getInventory().getFreeSlot() >= 0) human.getInventory().add(new net.minecraft.world.item.ItemStack(item, Math.min(12, item.getDefaultMaxStackSize())));
                    human.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
                    var chest = human.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
                    chest.set(rpg.medievalrpg.hunter.HunterItems.GEAR.get(), new rpg.medievalrpg.hunter.GearState(java.util.List.of(rpg.medievalrpg.hunter.Prey.ZOMBIE),
                            java.util.List.of(rpg.medievalrpg.hunter.Prey.CREEPER)));
                    human.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, opener) -> {
                        var menu = new rpg.medievalrpg.hunter.HunterTableMenu(id, inventory, net.minecraft.world.inventory.ContainerLevelAccess.create(human.level(), table));
                        menu.getSlot(rpg.medievalrpg.hunter.HunterTableMenu.WEAPON).set(gear);
                        return menu;
                    }, net.minecraft.network.chat.Component.translatable("block.medievalrpg.hunter_table")));
                });
                case 160 -> grab(minecraft, "hunter_2.png");
                // With an essence on the mouse: where it fits.
                case 165 -> {
                    for (var slot : player.containerMenu.slots) {
                        if (slot.container != player.getInventory() || !slot.getItem().is(rpg.medievalrpg.hunter.HunterItems.essence(rpg.medievalrpg.hunter.Prey.BLAZE))) continue;
                        minecraft.gameMode.handleInventoryMouseClick(player.containerMenu.containerId, slot.index, 1, net.minecraft.world.inventory.ClickType.PICKUP, player);
                        break;
                    }
                }
                case 185 -> {
                    grab(minecraft, "hunter_3.png");
                    // Only the gear and the table.
                    if ("table".equals(System.getenv("MEDIEVALRPG_DEVHUNTER"))) {
                        minecraft.stop();
                        return;
                    }
                }
                case 190 -> player.closeContainer();
                case 200 -> minecraft.setScreen(BestiaryScreen.at(null, false));
                case 210 -> grab(minecraft, "hunter_4.png");
                case 215 -> minecraft.setScreen(BestiaryScreen.at(rpg.medievalrpg.hunter.Prey.TROLL, false));
                case 225 -> grab(minecraft, "hunter_5.png");
                case 230 -> minecraft.setScreen(BestiaryScreen.at(null, true));
                case 240 -> grab(minecraft, "hunter_6.png");
                case 245 -> minecraft.setScreen(ManualScreen.at(rpg.medievalrpg.manual.ManualChapter.HUNTER));
                case 255 -> grab(minecraft, "hunter_7.png");
                case 260 -> {
                    minecraft.setScreen(null);
                    there.accept(human -> {
                        human.setItemInHand(hand, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.hunter.HunterItems.BOW.get()));
                        human.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.ARROW, 8));
                        human.teleportTo(human.serverLevel(), 5000.5, 200, 5000.5, 0, 0);
                    });
                }
                case 285 -> grab(minecraft, "hunter_8.png");
                case 290 -> minecraft.options.keyUse.setDown(true);
                case 325 -> grab(minecraft, "hunter_9.png");
                case 326 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                case 335 -> grab(minecraft, "hunter_10.png");
                // The bow of the game in the same pose, to compare.
                case 336 -> {
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    minecraft.options.keyUse.setDown(false);
                    there.accept(human -> human.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BOW)));
                }
                case 350 -> minecraft.options.keyUse.setDown(true);
                case 385 -> grab(minecraft, "hunter_13.png");
                case 386 -> minecraft.options.setCameraType(net.minecraft.client.CameraType.THIRD_PERSON_FRONT);
                case 395 -> grab(minecraft, "hunter_14.png");
                case 400 -> {
                    minecraft.options.keyUse.setDown(false);
                    minecraft.options.setCameraType(net.minecraft.client.CameraType.FIRST_PERSON);
                    minecraft.options.hideGui = true;
                    there.accept(human -> gallery(human));
                }
                case 440 -> grab(minecraft, "hunter_11.png");
                case 442 -> there.accept(human -> human.teleportTo(human.serverLevel(), 5000.5, 201.2, 5007.9, 180, 5));
                case 460 -> grab(minecraft, "hunter_12.png");
                case 462 -> there.accept(human -> {
                    // A wall to climb with the essence of a spider.
                    for (int y = 0; y < 12; y++) for (int x = -1; x <= 1; x++) {
                        human.serverLevel().setBlockAndUpdate(new net.minecraft.core.BlockPos(5000 + x, 200 + y, 4996), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState());
                    }
                    var chest = new net.minecraft.world.item.ItemStack(rpg.medievalrpg.hunter.HunterItems.armor(net.minecraft.world.entity.EquipmentSlot.CHEST));
                    chest.set(rpg.medievalrpg.hunter.HunterItems.GEAR.get(), new rpg.medievalrpg.hunter.GearState(java.util.List.of(),
                            java.util.List.of(rpg.medievalrpg.hunter.Prey.SPIDER, rpg.medievalrpg.hunter.Prey.BLAZE)));
                    human.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, chest);
                    human.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
                    human.teleportTo(human.serverLevel(), 5000.5, 200, 4998.5, 180, 0);
                });
                case 480 -> {
                    minecraft.options.keyUp.setDown(true);
                    minecraft.options.keyJump.setDown(true);
                }
                case 500, 540 -> com.mojang.logging.LogUtils.getLogger().info("DevShots climb: at {} after {} ticks", player.getY(), worldTicks - 480);
                case 542 -> {
                    minecraft.options.keyUp.setDown(false);
                    minecraft.options.keyJump.setDown(false);
                    minecraft.stop();
                }
                default -> {}
            }
        }

        /** The armour with the essence of each monster, on stands in two rows. */
        private static void gallery(net.minecraft.server.level.ServerPlayer human) {
            var level = human.serverLevel();
            level.removeBlock(new net.minecraft.core.BlockPos(5000, 200, 5003), false);
            var all = rpg.medievalrpg.hunter.Prey.values();
            for (var prey : all) {
                int place = prey.ordinal();
                var stand = new net.minecraft.world.entity.decoration.ArmorStand(level, 4994.5 + place % 6 * 2.2, 200 + place / 6 * 2.1, 5005.5 + place / 6 * 0.01);
                stand.setNoGravity(true);
                stand.setYRot(180);
                stand.setShowArms(true);
                for (var slot : new net.minecraft.world.entity.EquipmentSlot[]{net.minecraft.world.entity.EquipmentSlot.HEAD, net.minecraft.world.entity.EquipmentSlot.CHEST,
                        net.minecraft.world.entity.EquipmentSlot.LEGS, net.minecraft.world.entity.EquipmentSlot.FEET, net.minecraft.world.entity.EquipmentSlot.MAINHAND}) {
                    var item = slot != net.minecraft.world.entity.EquipmentSlot.MAINHAND ? rpg.medievalrpg.hunter.HunterItems.armor(slot)
                            : rpg.medievalrpg.hunter.HunterItems.gear().get(place % 3);
                    var stack = new net.minecraft.world.item.ItemStack(item);
                    stack.set(rpg.medievalrpg.hunter.HunterItems.GEAR.get(), new rpg.medievalrpg.hunter.GearState(java.util.List.of(),
                            place < 6 ? java.util.List.of(prey) : java.util.List.of(prey, all[place - 6], all[(place + 2) % 12])));
                    stand.setItemSlot(slot, stack);
                }
                level.addFreshEntity(stand);
            }
            human.teleportTo(level, 5000.3, 200.6, 5000.2, 0, 0);
        }

        private static void press(int key) {
            net.minecraft.client.KeyMapping.click(com.mojang.blaze3d.platform.InputConstants.getKey(key, 0));
        }

        private static void wear(net.minecraft.server.level.ServerPlayer player, rpg.medievalrpg.gadget.Gadget... gadgets) {
            for (var gadget : gadgets) {
                var piece = new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.armor(gadget.slot()));
                piece.set(rpg.medievalrpg.gadget.Gadgets.FITTED.get(), gadget);
                player.setItemSlot(gadget.slot(), piece);
            }
        }

        /**
         * With MEDIEVALRPG_DEVGADGETS set: the same gnome with the inventions that came later, and saves gadget_{n}.png of
         * them worn, of the backpack, of the turret, the mine and the stove, of the cable and the blowtorch, of a climb with
         * the claws (which it logs, like the pull of the cable) and of the robot seen by its rider, from their eyes and its own.
         */
        private static int bench;

        private static void gadgets(Minecraft minecraft) {
            var player = minecraft.player;
            var server = minecraft.getSingleplayerServer();
            if (player == null || server == null) return;
            if (minecraft.screen instanceof net.minecraft.client.gui.screens.PauseScreen) minecraft.setScreen(null);
            worldTicks++;
            var front = net.minecraft.client.CameraType.THIRD_PERSON_FRONT;
            var back = net.minecraft.client.CameraType.THIRD_PERSON_BACK;
            var own = net.minecraft.client.CameraType.FIRST_PERSON;
            var log = com.mojang.logging.LogUtils.getLogger();
            java.util.function.Consumer<java.util.function.Consumer<net.minecraft.server.level.ServerPlayer>> there =
                    action -> server.execute(() -> action.accept(server.getPlayerList().getPlayer(player.getUUID())));
            // With "armor", only the scrap armour with nothing on it.
            boolean plain = "armor".equals(System.getenv("MEDIEVALRPG_DEVGADGETS"));
            if (bench > 0) {
                var at = new net.minecraft.core.BlockPos(5015, 220, 5018);
                switch (bench++) {
                    case 1 -> there.accept(gnome -> {
                        gnome.serverLevel().setBlockAndUpdate(at, rpg.medievalrpg.gadget.Gadgets.BENCH.get().defaultBlockState());
                        gnome.serverLevel().setBlockAndUpdate(at.east(2), rpg.medievalrpg.hunter.HunterItems.TABLE.get().defaultBlockState());
                        gnome.teleportTo(gnome.serverLevel(), 5016.5, 220, 5015.5, 0, 25);
                        gnome.getInventory().clearOrCountMatchingItems(stack -> !(stack.getItem() instanceof net.minecraft.world.item.ArmorItem), -1, gnome.inventoryMenu.getCraftSlots());
                        gnome.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST).set(rpg.medievalrpg.gadget.Gadgets.FITTED.get(), rpg.medievalrpg.gadget.Gadget.REINFORCED_PLATES);
                        for (var gadget : rpg.medievalrpg.gadget.Gadget.values()) gnome.getInventory().add(new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.item(gadget)));
                        for (var slot : rpg.medievalrpg.gadget.GadgetMenu.PIECES) gnome.getInventory().add(new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.armor(slot)));
                    });
                    case 5 -> minecraft.options.setCameraType(own);
                    case 25 -> grab(minecraft, "bench_0.png");
                    case 28 -> {
                        minecraft.options.hideGui = false;
                        there.accept(gnome -> gnome.openMenu(new net.minecraft.world.SimpleMenuProvider((id, inventory, opener) -> new rpg.medievalrpg.gadget.GadgetMenu(id, inventory,
                                net.minecraft.world.inventory.ContainerLevelAccess.create(gnome.level(), at)), net.minecraft.network.chat.Component.translatable("block.medievalrpg.gadget_bench"))));
                    }
                    case 45 -> grab(minecraft, "bench_1.png");
                    case 50 -> minecraft.stop();
                    default -> {}
                }
                return;
            }
            switch (worldTicks) {
                case 40 -> {
                    minecraft.options.pauseOnLostFocus = false;
                    for (String command : new String[]{"gamemode creative", "time set noon", "weather clear", "gamerule doMobSpawning false",
                            "tp @s 5015.5 221 5015.5 0 0"}) player.connection.sendCommand(command);
                    player.getAbilities().flying = true;
                }
                case 100 -> {
                    for (String command : new String[]{"fill 5000 219 5000 5030 219 5030 minecraft:smooth_stone", "fill 5003 220 5012 5007 227 5012 minecraft:stone_bricks",
                            "tp @s 5015.5 220 5015.5 0 0"}) player.connection.sendCommand(command);
                }
                case 110 -> there.accept(InWorld::engineer);
                case 120 -> there.accept(gnome -> wear(gnome, plain ? new rpg.medievalrpg.gadget.Gadget[0] : new rpg.medievalrpg.gadget.Gadget[]{rpg.medievalrpg.gadget.Gadget.DIVING_HELMET, rpg.medievalrpg.gadget.Gadget.BACKPACK,
                        rpg.medievalrpg.gadget.Gadget.LEG_POCKETS, rpg.medievalrpg.gadget.Gadget.CLIMBING_CLAWS}));
                case 130 -> {
                    minecraft.options.hideGui = true;
                    minecraft.options.setCameraType(front);
                    if (plain) there.accept(gnome -> gnome.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY));
                }
                case 150 -> grab(minecraft, "gadget_0.png");
                case 155 -> minecraft.options.setCameraType(back);
                case 170 -> grab(minecraft, "gadget_1.png");
                case 175 -> {
                    if (plain) {
                        bench = 1;
                        return;
                    }
                    minecraft.options.hideGui = false;
                    player.connection.sendCommand("gamemode survival");
                    player.connection.sendCommand("give @s coal 40");
                    player.connection.sendCommand("give @s medievalrpg:scrap 20");
                    press(org.lwjgl.glfw.GLFW.GLFW_KEY_N);
                }
                case 195 -> {
                    log.info("DevShots backpack: {}", minecraft.screen);
                    if (minecraft.screen != null) for (int i = 0; i < player.containerMenu.slots.size(); i++) {
                        if (player.containerMenu.getSlot(i).container == player.getInventory() && player.containerMenu.getSlot(i).getItem().is(net.minecraft.world.item.Items.COAL)) {
                            minecraft.gameMode.handleInventoryMouseClick(player.containerMenu.containerId, i, 0, net.minecraft.world.inventory.ClickType.QUICK_MOVE, player);
                        }
                    }
                }
                case 210 -> grab(minecraft, "gadget_2.png");
                case 215 -> {
                    player.closeContainer();
                    minecraft.options.hideGui = true;
                    there.accept(gnome -> {
                        wear(gnome, rpg.medievalrpg.gadget.Gadget.SAFETY_VALVE);
                        gnome.getInventory().clearOrCountMatchingItems(stack -> !(stack.getItem() instanceof net.minecraft.world.item.ArmorItem), -1, gnome.inventoryMenu.getCraftSlots());
                        gnome.teleportTo(gnome.serverLevel(), 5010.5, 220, 5004.5, 0, 0);
                    });
                    minecraft.options.setCameraType(front);
                }
                case 235 -> grab(minecraft, "gadget_3.png");
                // Down on the floor: a turret, a mine and a stove, lit.
                case 240 -> {
                    minecraft.options.setCameraType(own);
                    there.accept(gnome -> {
                        gnome.getInventory().selected = 0;
                        var hand = net.minecraft.world.InteractionHand.MAIN_HAND;
                        var items = new net.minecraft.world.item.Item[]{rpg.medievalrpg.gadget.Gadgets.RIVET_TURRET.get(), rpg.medievalrpg.gadget.Gadgets.STEAM_MINE.get(),
                                rpg.medievalrpg.gadget.Gadgets.STOVE.get().asItem()};
                        for (int i = 0; i < 3; i++) {
                            gnome.setItemInHand(hand, new net.minecraft.world.item.ItemStack(items[i]));
                            var pos = new net.minecraft.core.BlockPos(5012 - i * 2, 219, 5007);
                            gnome.getMainHandItem().useOn(new net.minecraft.world.item.context.UseOnContext(gnome, hand, new net.minecraft.world.phys.BlockHitResult(
                                    net.minecraft.world.phys.Vec3.atCenterOf(pos).add(0, 0.5, 0), net.minecraft.core.Direction.UP, pos, false)));
                        }
                        gnome.setItemInHand(hand, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 8));
                        var stove = new net.minecraft.core.BlockPos(5008, 220, 5007);
                        gnome.serverLevel().getBlockState(stove).useItemOn(gnome.getMainHandItem(), gnome.serverLevel(), gnome, hand,
                                new net.minecraft.world.phys.BlockHitResult(stove.getCenter(), net.minecraft.core.Direction.UP, stove, false));
                        for (var turret : gnome.serverLevel().getEntitiesOfClass(rpg.medievalrpg.gadget.RivetTurret.class, gnome.getBoundingBox().inflate(9))) {
                            gnome.interactOn(turret, hand);
                            gnome.setItemInHand(hand, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.robot.Robots.SCRAP.get(), 30));
                            gnome.interactOn(turret, hand);
                        }
                        gnome.setItemInHand(hand, net.minecraft.world.item.ItemStack.EMPTY);
                        gnome.teleportTo(gnome.serverLevel(), 5010.5, 220, 5004, 0, 22);
                    });
                }
                case 265 -> grab(minecraft, "gadget_4.png");
                case 270 -> player.connection.sendCommand("summon husk 5012.5 220 5011.5 {NoAI:1b}");
                case 300 -> grab(minecraft, "gadget_5.png");
                // The blowtorch, and the cable up the wall.
                case 305 -> {
                    there.accept(gnome -> {
                        gnome.getInventory().setItem(9, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 8));
                        gnome.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.BLOWTORCH.get()));
                        gnome.teleportTo(gnome.serverLevel(), 5012.5, 220, 5009.4, 0, -5);
                    });
                    minecraft.options.hideGui = false;
                }
                case 320 -> minecraft.options.keyUse.setDown(true);
                case 332 -> grab(minecraft, "gadget_6.png");
                case 340 -> {
                    minecraft.options.keyUse.setDown(false);
                    there.accept(gnome -> {
                        gnome.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.CABLE_HOOK.get()));
                        gnome.teleportTo(gnome.serverLevel(), 5005.5, 220, 5002.5, 0, -30);
                    });
                }
                case 360 -> minecraft.gameMode.useItem(player, net.minecraft.world.InteractionHand.MAIN_HAND);
                case 367 -> {
                    grab(minecraft, "gadget_7.png");
                    minecraft.options.setCameraType(back);
                }
                case 374 -> grab(minecraft, "gadget_14.png");
                case 364, 372, 380, 400 -> log.info("DevShots cable {}: {}", worldTicks, player.position());
                case 405 -> {
                    minecraft.gameMode.useItem(player, net.minecraft.world.InteractionHand.MAIN_HAND);
                    there.accept(gnome -> {
                        gnome.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
                        gnome.teleportTo(gnome.serverLevel(), 5005.5, 220, 5011.6, 0, 0);
                    });
                }
                case 425 -> {
                    minecraft.options.keyUp.setDown(true);
                    minecraft.options.keyJump.setDown(true);
                }
                case 429 -> minecraft.options.keyJump.setDown(false);
                case 440 -> grab(minecraft, "gadget_8.png");
                case 430, 445, 460, 475 -> log.info("DevShots claws {}: {}", worldTicks, player.position());
                case 480 -> {
                    minecraft.options.keyUp.setDown(false);
                    minecraft.options.setCameraType(own);
                    player.connection.sendCommand("gamemode creative");
                    there.accept(gnome -> {
                        gnome.teleportTo(gnome.serverLevel(), 5018, 220, 5014, 0, 0);
                        var near = gnome.serverLevel().getEntitiesOfClass(rpg.medievalrpg.robot.SteamRobot.class, gnome.getBoundingBox().inflate(3));
                        if (!near.isEmpty()) gnome.startRiding(near.getFirst(), true);
                        gnome.getInventory().selected = 0;
                        gnome.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.CABLE_HOOK.get()));
                        gnome.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
                    });
                }
                case 500 -> {
                    minecraft.options.hideGui = false; // It would hide the hands too.
                    player.setXRot(20);
                }
                case 505 -> grab(minecraft, "gadget_9.png");
                case 510 -> press(org.lwjgl.glfw.GLFW.GLFW_KEY_R);
                case 530 -> grab(minecraft, "gadget_10.png");
                case 535 -> player.setXRot(50);
                case 545 -> grab(minecraft, "gadget_11.png");
                case 546 -> {
                    player.setXRot(0);
                    minecraft.options.keyAttack.setDown(true);
                }
                case 556 -> grab(minecraft, "gadget_12.png");
                case 560 -> {
                    minecraft.options.keyAttack.setDown(false);
                    log.info("DevShots eyes: robot {}, eyes {}", player.getVehicle(), player.getEyePosition());
                    press(org.lwjgl.glfw.GLFW.GLFW_KEY_R);
                }
                case 575 -> grab(minecraft, "gadget_13.png");
                // Again through its eyes, with the chat and with the panel open.
                case 580 -> press(org.lwjgl.glfw.GLFW.GLFW_KEY_R);
                case 590 -> minecraft.setScreen(new net.minecraft.client.gui.screens.ChatScreen(""));
                case 600 -> grab(minecraft, "gadget_15.png");
                case 602 -> {
                    minecraft.setScreen(null);
                    player.sendOpenInventory();
                }
                case 615 -> grab(minecraft, "gadget_16.png");
                case 620 -> minecraft.stop();
                default -> {}
            }
            // MEDIEVALRPG_DEVGADGETS=robot shows only the views from the robot, and =arms tries only its left arm.
            String only = System.getenv("MEDIEVALRPG_DEVGADGETS");
            if (worldTicks == 170 && (only.equals("robot") || only.equals("arms"))) worldTicks = 479;
            if (worldTicks == 501 && only.equals("arms")) worldTicks = 1_000;
            if (worldTicks > 1_000) arms(minecraft, player, there, log);
        }

        private static final String[] ARM_CASES = {"held", "held with the sprint key", "held with the sprint key and empty hands",
                "held while an item is in use", "three quick clicks", "held with the key of the hands",
                "coal with the key of the hands", "at a barrel", "at a barrel, through the eyes of the robot"};
        private static int blows, swung;

        /** Counts the blows of the left arm with the right button pressed in every way: the last four are not for it. */
        private static void arms(Minecraft minecraft, net.minecraft.client.player.LocalPlayer player,
                                 java.util.function.Consumer<java.util.function.Consumer<net.minecraft.server.level.ServerPlayer>> there, org.slf4j.Logger log) {
            if (!(player.getVehicle() instanceof rpg.medievalrpg.robot.SteamRobot robot)) {
                log.info("DevShots arm: not on the robot");
                minecraft.stop();
                return;
            }
            var use = minecraft.options.keyUse;
            var main = net.minecraft.world.InteractionHand.MAIN_HAND;
            var off = net.minecraft.world.InteractionHand.OFF_HAND;
            int step = (worldTicks - 1_001) % 60, turn = (worldTicks - 1_001) / 60;
            if (robot.swing[1] > swung) blows++;
            swung = robot.swing[1];
            if (turn == ARM_CASES.length) {
                minecraft.stop();
                return;
            }
            boolean quick = turn == 4;
            if (step == 0) {
                blows = 0;
                player.setXRot(turn < 7 ? -60 : 10); // Away from the other robots: the hands would go to them.
                if (turn == 7) player.connection.sendCommand("fill 5017 221 5018 5018 221 5018 minecraft:barrel");
                if (turn == 8) press(org.lwjgl.glfw.GLFW.GLFW_KEY_R);
                there.accept(gnome -> {
                    robot(gnome).addPressure(5_000);
                    gnome.setItemInHand(main, turn == 2 ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(turn == 6
                            ? net.minecraft.world.item.Items.COAL : net.minecraft.world.item.Items.BREAD));
                    gnome.setItemInHand(off, turn == 2 ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.SHIELD));
                });
            }
            if (step == 8) {
                minecraft.options.keySprint.setDown(turn == 1 || turn == 2);
                if (turn == 3) player.startUsingItem(off);
                RobotClient.HANDS.setDown(turn == 5 || turn == 6);
                if (!quick) use.setDown(true);
            }
            if (quick && (step == 8 || step == 22 || step == 36)) net.minecraft.client.KeyMapping.click(use.getKey());
            if (step == 25) log.info("DevShots arm {}: using {}, in front {}, fuel {}, screen {}", ARM_CASES[turn], player.getUseItem(),
                    minecraft.hitResult == null ? null : minecraft.hitResult.getType(), robot.fuelLeft(), minecraft.screen == null ? null : minecraft.screen.getTitle().getString());
            if (step == 45) {
                use.setDown(false);
                RobotClient.HANDS.setDown(false);
                minecraft.options.keySprint.setDown(false);
                if (minecraft.screen != null) player.closeContainer();
            }
            if (step == 59) log.info("DevShots arm {}: {} blows", ARM_CASES[turn], blows);
        }

        private static rpg.medievalrpg.robot.SteamRobot robot(net.minecraft.server.level.ServerPlayer rider) {
            return (rpg.medievalrpg.robot.SteamRobot) rider.getVehicle();
        }

        private static void engineer(net.minecraft.server.level.ServerPlayer player) {
            var level = player.serverLevel();
            var id = new java.util.function.Function<String, net.minecraft.resources.ResourceLocation>() {
                @Override
                public net.minecraft.resources.ResourceLocation apply(String name) {
                    return net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(rpg.medievalrpg.Medievalrpg.MODID, name);
                }
            };
            player.setData(rpg.medievalrpg.registry.ModAttachments.PLAYER_PROFILE, rpg.medievalrpg.player.PlayerProfile.create(System.currentTimeMillis())
                    .createCharacter(new rpg.medievalrpg.player.character.CharacterIdentity(player.getGameProfile().getName(), id.apply("gnome"), id.apply("engineer")))
                    .orElseThrow());
            rpg.medievalrpg.player.character.RacialScale.applyAtSpawn(player, 0.5);
            rpg.medievalrpg.networking.RaceLooks.broadcast(player);
            for (var gadget : new rpg.medievalrpg.gadget.Gadget[]{rpg.medievalrpg.gadget.Gadget.SPY_GOGGLES, rpg.medievalrpg.gadget.Gadget.JETPACK,
                    rpg.medievalrpg.gadget.Gadget.LEG_PISTONS, rpg.medievalrpg.gadget.Gadget.BOOT_SPRINGS}) {
                var piece = new net.minecraft.world.item.ItemStack(rpg.medievalrpg.gadget.Gadgets.armor(gadget.slot()));
                piece.set(rpg.medievalrpg.gadget.Gadgets.FITTED.get(), gadget);
                player.setItemSlot(gadget.slot(), piece);
            }
            for (int i = 0; i < 6; i++) {
                var neighbour = net.minecraft.world.entity.EntityType.VILLAGER.create(level);
                if (neighbour == null) continue;
                neighbour.moveTo(5023 + i, 220, 5009.5, 0, 0);
                neighbour.setNoAi(true);
                neighbour.setData(rpg.medievalrpg.registry.ModAttachments.NPC_IDENTITY, java.util.Optional.of(new rpg.medievalrpg.npc.NpcIdentity(
                        "Gnomo", id.apply("gnome"), "cheerful", i % 2 == 1, 60, java.util.Optional.empty())));
                level.addFreshEntity(neighbour);
            }
            var chassis = rpg.medievalrpg.robot.RobotChassis.values();
            var modules = rpg.medievalrpg.robot.RobotModule.values();
            for (int i = 0; i <= chassis.length; i++) {
                boolean own = i == chassis.length;
                var at = new net.minecraft.world.phys.Vec3(own ? 5018 : 5009.5 + i * 4, 220, own ? 5015.5 : 5020.5);
                var robot = rpg.medievalrpg.robot.SteamRobot.place(level, at, 0, own ? player.getUUID() : java.util.UUID.randomUUID());
                if (robot == null) continue;
                if (i == 0) { // The first one is still a frame with some of its pieces.
                    var tag = robot.saveWithoutId(new net.minecraft.nbt.CompoundTag());
                    tag.putInt("Parts", 0b01011);
                    robot.load(tag);
                    continue;
                }
                robot.assemble();
                robot.setChassis(chassis[own ? 1 : i]);
                robot.repair(1000);
                // The own one carries a saw and a cannon; the others, whatever comes next in the list.
                int next = own ? 0 : i * 4;
                for (var slot : rpg.medievalrpg.robot.RobotSlot.values()) {
                    for (int k = 0; k < modules.length; k++) {
                        var module = modules[(next + k) % modules.length];
                        if (!slot.accepts(module) || robot.has(module)) continue;
                        robot.modules().setItem(slot.ordinal(), new net.minecraft.world.item.ItemStack(rpg.medievalrpg.robot.Robots.item(module)));
                        break;
                    }
                }
                robot.fuel().setItem(0, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.COAL, 40));
                robot.fuel().setItem(1, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.OAK_LOG, 12));
                robot.addPressure(300);
            }
        }

        /** On foot and in survival, walks at the door of the tower five times and logs how far it got. */
        private static void trespass(Minecraft minecraft, int tick) {
            var player = minecraft.player;
            var c = rpg.medievalrpg.village.DevViews.capitalAt;
            if (tick == 0) {
                player.connection.sendCommand("tp @s " + (c.getX() + 0.5) + " " + (c.getY() + 1) + " " + (c.getZ() + 26.5) + " 180 0");
                player.connection.sendCommand("gamemode survival");
                minecraft.options.hideGui = false;
            }
            minecraft.options.keyUp.setDown(tick > 60 && tick < 460);
            if (tick % 20 == 0) com.mojang.logging.LogUtils.getLogger().info("DevShots tower: {} blocks from the centre, health {}",
                    String.format("%.1f", Math.hypot(player.getX() - c.getX() - 0.5, player.getZ() - c.getZ() - 0.5)), player.getHealth());
            if (tick == 100 || tick == 300 || tick == 450) grab(minecraft, "shot_" + trip + "_capital_9" + tick + ".png");
            if (tick < 500) return;
            minecraft.options.keyUp.setDown(false);
            minecraft.options.hideGui = true;
            player.connection.sendCommand("gamemode spectator");
            race = null;
        }

        /** Logs how many lamps around the camera do not light the air beside them, on the server and on the client. */
        private static void light(Minecraft minecraft, int step) {
            var server = minecraft.getSingleplayerServer();
            if (server == null || minecraft.level == null || minecraft.player == null) return;
            var centre = minecraft.player.blockPosition();
            int lamps = 0, darkServer = 0, darkClient = 0;
            for (var pos : net.minecraft.core.BlockPos.betweenClosed(centre.offset(-24, -14, -24), centre.offset(24, 14, 24))) {
                int emission = minecraft.level.getBlockState(pos).getLightEmission(minecraft.level, pos);
                if (emission < 10) continue;
                for (var side : net.minecraft.core.Direction.values()) {
                    var beside = pos.relative(side);
                    if (!minecraft.level.getBlockState(beside).isAir()) continue;
                    lamps++;
                    var type = net.minecraft.world.level.LightLayer.BLOCK;
                    if (server.overworld().getBrightness(type, beside) < emission - 1) darkServer++;
                    if (minecraft.level.getBrightness(type, beside) < emission - 1) darkClient++;
                    break;
                }
            }
            com.mojang.logging.LogUtils.getLogger().info("DevShots light {} {}: {} lamps, {} dark on the server, {} on the client",
                    race, step, lamps, darkServer, darkClient);
        }

        private static void grab(Minecraft minecraft, String name) {
            Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(), message -> {});
        }
    }

    /** Whether the character screen confirms the character once its shots are taken (MEDIEVALRPG_DEVCONFIRM). */
    static boolean confirmAfter() {
        return ENABLED && System.getenv("MEDIEVALRPG_DEVCONFIRM") != null && ticks / 20 - 2 > ANGLES.length;
    }

    static void tick(Screen screen, Minecraft minecraft, Consumer<Float> turn) {
        if (!ENABLED) {
            return;
        }
        ticks++;
        int step = ticks / 20 - 2;
        if (step < 0 || step > ANGLES.length) {
            return;
        }
        if (ticks % 20 == 0) {
            if (step > 0) {
                Screenshot.grab(minecraft.gameDirectory, "dev_" + (step - 1) + ".png", minecraft.getMainRenderTarget(), message -> {});
            }
            if (step < ANGLES.length) {
                turn.accept(ANGLES[step]);
            }
        }
    }
}
