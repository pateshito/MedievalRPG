package rpg.medievalrpg.client;

import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import net.minecraft.client.CameraType;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.player.RemotePlayer;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.arsenal.Arsenal;
import rpg.medievalrpg.arsenal.Kind;
import rpg.medievalrpg.arsenal.Make;
import rpg.medievalrpg.networking.RaceLooks;
import rpg.medievalrpg.player.character.CharacterAppearance;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Development aid, in dev runs only: with MEDIEVALRPG_DEVMOTION set to 1 or to how the names of the wanted scenes start, makes a flat world of its own, lines up on a floor above it a player of
 * each race and sex and photographs them walking, running and striking, then the blows from inside and the real player
 * walking and running. Leaves {@code screenshots/motion_*.png} in the game folder and closes the game. Use it with
 * {@code -PgameDir=run-shots}.
 */
@EventBusSubscriber(modid = Medievalrpg.MODID, value = Dist.CLIENT)
final class DevMotion {
    private static final boolean ENABLED = System.getenv("MEDIEVALRPG_DEVMOTION") != null;
    private static final String[] RACES = {"human", "elf", "dark_elf", "dwarf", "goblin", "orc", "giant", "beastfolk"};
    /** Who is in the scene "sizes", before a wall with a stripe per block: the dwarf from the shortest to the tallest. */
    private static final String[] SIZES = {"human", "dwarf", "dwarf", "dwarf", "goblin", "orc", "giant", "elf"};
    private static final int[] HEIGHTS = {2, 0, 2, 4, 2, 2, 2, 2};
    private static final double GROUND = 100, WALK = .2158, RUN = .2806;
    private static final List<RemotePlayer> cast = new ArrayList<>();
    private static final List<Scene> scenes = new ArrayList<>();
    private static boolean asked;
    /** Each scene opens with a while of getting into step, not photographed. */
    private static final int START = 18;
    private static int ticks, scene, age = START;
    private static double x;

    /** With {@code only}, the scene is of the real player as that race; otherwise, of the whole cast. */
    private record Scene(String name, boolean female, double speed, Item item, boolean armor, boolean front, String only, int strikes, int... shots) {}

    /** The scenes "arms": the same person with a weapon of each sort, all striking at once. */
    private static final Kind[] ARMS = {Kind.DAGGER, Kind.RAPIER, Kind.KATANA, Kind.GREATSWORD, Kind.WARHAMMER, Kind.SPEAR, Kind.HALBERD, Kind.SCYTHE};

    private DevMotion() {}

    /** Not from a tick: the game runs more ticks while it opens the world, and would stay waiting inside this one. */
    @SubscribeEvent
    static void open(RenderFrameEvent.Post event) {
        var game = Minecraft.getInstance();
        if (!ENABLED || asked || game.getOverlay() != null || !(game.screen instanceof TitleScreen title)) return;
        asked = true;
        String name = "motion" + System.currentTimeMillis();
        game.createWorldOpenFlows().createFreshLevel(name, new LevelSettings(name, GameType.CREATIVE, false, Difficulty.PEACEFUL, true,
                new GameRules(), WorldDataConfiguration.DEFAULT), new WorldOptions(1, false, false), registries ->
                registries.registryOrThrow(Registries.WORLD_PRESET).getHolderOrThrow(WorldPresets.FLAT).value().createWorldDimensions(), title);
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (!ENABLED) return;
        var game = Minecraft.getInstance();
        if (game.player == null) return;
        if (game.screen != null) game.setScreen(null);
        if (++ticks == 1) script();
        if (ticks == 40) {
            for (String command : new String[] {"time set noon", "weather clear", "gamerule doDaylightCycle false", "tick rate 40",
                    "fill -25 99 -12 45 99 10 grass_block"}) game.player.connection.sendCommand(command);
        }
        if (ticks < 100) return;
        if (scene >= scenes.size()) {
            LogUtils.getLogger().info("DevMotion done");
            game.stop();
            return;
        }
        var now = scenes.get(scene);
        // Hiding the interface hides the hands too.
        game.options.hideGui = now.only == null || now.front;
        game.options.fov().set(now.only == null ? 50 : 70);
        if (now.only == null) lineUp(game, now);
        else alone(game, now);
        for (int shot : now.shots) {
            if (age == shot && !now.name.startsWith("film_")) Screenshot.grab(game.gameDirectory, "motion_" + now.name + "_" + shot + ".png", game.getMainRenderTarget(), text -> {});
        }
        if (++age > now.shots[now.shots.length - 1] + 2) {
            age = START;
            scene++;
            for (var player : cast) player.discard();
            cast.clear();
            game.options.keyUp.setDown(false);
            game.options.keySprint.setDown(false);
        }
    }

    private static void script() {
        for (boolean female : new boolean[] {false, true}) {
            String sex = female ? "f" : "m";
            scenes.add(new Scene("walk_" + sex, female, WALK, null, false, false, null, 0, 40, 43, 46));
            scenes.add(new Scene("run_" + sex, female, RUN, null, false, false, null, 0, 40, 42, 44));
            scenes.add(new Scene("runfront_" + sex, female, RUN, null, false, true, null, 0, 40, 43));
            scenes.add(new Scene("sword_" + sex, female, 0, Items.IRON_SWORD, true, false, null, 3, 42, 44, 46, 54, 56, 58, 66, 68, 70));
            scenes.add(new Scene("fists_" + sex, female, 0, null, false, false, null, 3, 42, 44, 46, 54, 56, 58, 66, 68, 70));
        }
        scenes.add(new Scene("sizes_m", false, 0, null, false, false, null, 0, 40));
        scenes.add(new Scene("sizes_f", true, 0, null, false, false, null, 0, 40));
        scenes.add(new Scene("axe_m", false, WALK, Items.IRON_AXE, false, false, null, 2, 42, 44, 46, 54, 56, 58));
        // The strikes of each weapon: as a human, as the game's own figure to compare, and at a run; then those of one weapon as each race.
        int[] three = {38, 42, 44, 46, 48, 50, 53, 56, 62, 64, 66, 68, 70, 73, 76, 82, 84, 86, 88, 90, 93, 96};
        for (String who : new String[] {"arms", "armsgame"}) {
            scenes.add(new Scene(who + "_side", false, 0, null, false, false, null, 3, three));
            scenes.add(new Scene(who + "_front", false, 0, null, false, true, null, 3, three));
        }
        scenes.add(new Scene("arms_run", false, RUN, null, false, false, null, 3, three));
        for (Kind kind : new Kind[] {Kind.GREATSWORD, Kind.HALBERD, Kind.KATANA, Kind.RAPIER}) {
            scenes.add(new Scene("each_" + kind.id(), false, 0, Arsenal.item(kind, Make.IRON), false, false, null, 3, three));
            scenes.add(new Scene("eachfront_" + kind.id(), true, 0, Arsenal.item(kind, Make.IRON), false, true, null, 3, three));
        }
        for (String race : new String[] {"human", "orc", "goblin", "giant"}) {
            scenes.add(new Scene("in_sword_" + race, false, 0, Items.IRON_SWORD, false, false, race, 3, 38, 41, 43, 45, 47, 53, 55, 57, 59, 65, 67, 69, 71));
            scenes.add(new Scene("in_fists_" + race, false, 0, null, false, false, race, 3, 38, 41, 43, 45, 47, 53, 55, 57, 59, 65, 67, 69, 71));
        }
        scenes.add(new Scene("own_walk", false, WALK, null, false, true, "human", 0, 40, 43, 46));
        scenes.add(new Scene("own_run", false, RUN, null, false, true, "human", 0, 40, 43, 46));
        // The real player striking: from behind, from inside, as other races and with the left hand.
        int[] two = {38, 42, 44, 46, 48, 50, 54, 58, 62, 64, 66, 68, 70, 74, 78};
        for (Kind kind : new Kind[] {Kind.GREATSWORD, Kind.SPEAR, Kind.RAPIER}) {
            scenes.add(new Scene("bc_out_" + kind.id(), false, 0, Arsenal.item(kind, Make.IRON), false, true, "human", 2, two));
            scenes.add(new Scene("bc_in_" + kind.id(), false, 0, Arsenal.item(kind, Make.IRON), false, false, "human", 2, two));
        }
        for (String race : new String[] {"orc", "goblin", "giant"}) scenes.add(new Scene("bc_in_" + race, false, 0, Arsenal.item(Kind.GREATSWORD, Make.IRON), false, false, race, 2, two));
        scenes.add(new Scene("bc_left_in", false, 0, Arsenal.item(Kind.GREATSWORD, Make.IRON), false, false, "human", 2, two));
        scenes.add(new Scene("bc_left_out", false, 0, Arsenal.item(Kind.GREATSWORD, Make.IRON), false, true, "human", 2, two));
        // The same as a film, three pictures a tick: with the game's own figure ("game") and as some races.
        for (String who : new String[] {"game", "human", "goblin", "giant"}) {
            for (Kind kind : new Kind[] {Kind.GREATSWORD, Kind.SPEAR, Kind.KATANA, Kind.DAGGER}) scenes.add(new Scene("film_" + kind.id() + "_" + who, false, 0, Arsenal.item(kind, Make.IRON), false, false, who, 2, 39, 74));
            scenes.add(new Scene("film_sword_" + who, false, 0, Items.IRON_SWORD, false, false, who, 2, 39, 74));
            scenes.add(new Scene("film_fists_" + who, false, 0, null, false, false, who, 3, 39, 74));
        }
        // Every weapon at its own pace, three blows, from inside and from behind.
        for (boolean out : new boolean[] {false, true}) {
            String where = out ? "film_out_" : "film_all_";
            for (Kind kind : Kind.values()) if (kind.melee()) scenes.add(new Scene(where + kind.id(), false, 0, Arsenal.item(kind, Make.IRON), false, out, "human", 3, 39, 40 + 3 * pace(Arsenal.item(kind, Make.IRON)) + 4));
            scenes.add(new Scene(where + "sword", false, 0, Items.IRON_SWORD, false, out, "human", 3, 39, 40 + 3 * pace(Items.IRON_SWORD) + 4));
            scenes.add(new Scene(where + "axe", false, 0, Items.IRON_AXE, false, out, "human", 3, 39, 40 + 3 * pace(Items.IRON_AXE) + 4));
        }
        scenes.add(new Scene("film_combo", false, 0, Items.IRON_SWORD, false, false, "human", 4, 39, 98));
        scenes.add(new Scene("film_lefty", false, 0, Arsenal.item(Kind.GREATSWORD, Make.IRON), false, false, "orc", 3, 39, 100));
        scenes.add(new Scene("film_dual", false, 0, Arsenal.item(Kind.DAGGER, Make.IRON), false, false, "elf", 4, 39, 98));
        scenes.add(new Scene("film_guard", false, 0, Arsenal.item(Kind.QUARTERSTAFF, Make.IRON), false, false, "human", 0, 39, 50));
        scenes.add(new Scene("film_left", false, 0, null, false, false, "orc", 2, 39, 64));
        String only = System.getenv("MEDIEVALRPG_DEVMOTION");
        if (!only.equals("1")) scenes.removeIf(scene -> java.util.Arrays.stream(only.split(",")).noneMatch(scene.name::startsWith));
    }

    /** One of each race side by side, seen from the side or from ahead; the camera goes along with them. */
    private static void lineUp(Minecraft game, Scene now) {
        if (cast.isEmpty()) {
            x = 0;
            boolean sizes = now.name.startsWith("sizes");
            for (int y = 0; y < 4; y++) {
                game.player.connection.sendCommand("fill -9 %1$d -2 9 %1$d -2 %2$s".formatted((int) GROUND + y, !sizes ? "air" : y % 2 == 0 ? "white_wool" : "gray_wool"));
            }
            var catalog = rpg.medievalrpg.player.character.CharacterCatalog.loadBuiltIn();
            for (int i = 0; i < RACES.length; i++) {
                String race = sizes ? SIZES[i] : arms(now) ? "human" : RACES[i];
                int height = sizes ? HEIGHTS[i] : 2;
                var player = new RemotePlayer(game.level, new GameProfile(UUID.randomUUID(), race));
                player.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.SCALE).setBaseValue(catalog.races()
                        .get(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, race)).scale(height));
                player.setId(-1000 - scene * 10 - i);
                if (!now.name.startsWith("armsgame")) dress(player.getId(), race, now.female, height);
                player.setPos(place(now, i)[0], GROUND, place(now, i)[1]);
                player.setYRot(-90);
                player.yBodyRot = player.yHeadRot = -90;
                player.setOldPosAndRot();
                if (arms(now)) player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Arsenal.item(ARMS[i], Make.IRON)));
                if (now.item != null) player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(now.item));
                if (now.armor) {
                    player.setItemSlot(EquipmentSlot.CHEST, new ItemStack(Items.IRON_CHESTPLATE));
                    player.setItemSlot(EquipmentSlot.LEGS, new ItemStack(Items.IRON_LEGGINGS));
                    player.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
                }
                game.level.addEntity(player);
                cast.add(player);
            }
        }
        x += now.speed;
        for (int i = 0; i < cast.size(); i++) {
            var player = cast.get(i);
            player.setOnGround(true);
            player.setSprinting(now.speed == RUN);
            player.lerpTo(place(now, i)[0], GROUND, place(now, i)[1], -90, 0, 1);
            player.lerpHeadTo(-90, 1);
            boolean slow = arms(now) || now.name.startsWith("each");
            int every = slow ? 20 : 12;
            if (age < 40 || (age - 40) % every != 0 || (age - 40) / every >= now.strikes) continue;
            swing(player, (age - 40) / every);
        }
        game.options.setCameraType(CameraType.FIRST_PERSON);
        game.player.getAbilities().flying = true;
        game.player.setInvisible(true);
        game.player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        game.player.setDeltaMovement(0, 0, 0);
        // The cast shows the position it was given a tick later.
        double at = x - now.speed;
        if (now.front) look(game, at + 9.5, GROUND + .05, 0, 90, 6);
        else look(game, at, GROUND + .05, 9.5, 180, 6);
    }

    private static boolean arms(Scene now) {
        return now.name.startsWith("arms");
    }

    private static double[] place(Scene now, int i) {
        double along = (i - 3.5) * (arms(now) ? 2.1 : 1.75);
        return now.front ? new double[] {x, along} : new double[] {x + along, 0};
    }

    private static int filmed;

    /** Ticks between one blow and the next, as fast as the weapon lets. */
    private static int pace(Item item) {
        double[] speed = {4};
        new ItemStack(item).forEachModifier(EquipmentSlot.MAINHAND, (attribute, change) -> {
            if (attribute.is(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_SPEED)) speed[0] += change.amount();
        });
        return (int) Math.ceil(20 / speed[0]);
    }

    /** Three pictures a tick, with the ticks slowed down for them all to be drawn. */
    @SubscribeEvent
    static void film(RenderFrameEvent.Post event) {
        if (!ENABLED || ticks < 100 || scene >= scenes.size() || !scenes.get(scene).name.startsWith("film_")) return;
        var now = scenes.get(scene);
        int at = (int) ((age - 1 + event.getPartialTick().getGameTimeDeltaPartialTick(true)) * 3);
        if (at < now.shots[0] * 3 || at > now.shots[1] * 3 || at == filmed) return;
        filmed = at;
        var game = Minecraft.getInstance();
        Screenshot.grab(game.gameDirectory, "motion_%s_%03d.png".formatted(now.name, at - now.shots[0] * 3), game.getMainRenderTarget(), text -> {});
    }

    /** The real player: their own hands, or walking with their own keys seen from behind. */
    private static void alone(Minecraft game, Scene now) {
        var player = game.player;
        boolean film = now.name.startsWith("film_");
        dress(player.getId(), now.only.equals("game") ? null : now.only, now.female, 2);
        if (age == START || film && age == 36) player.connection.sendCommand("tick rate " + (film && age == 36 ? now.name.matches("film_(all|out)_.*") ? 12 : 6 : 40));
        player.setInvisible(false);
        player.getAbilities().flying = false;
        if (age == START) {
            look(game, 0, GROUND, 0, -90, 5);
            player.setItemInHand(InteractionHand.MAIN_HAND, now.item == null ? ItemStack.EMPTY : new ItemStack(now.item));
            player.setItemInHand(InteractionHand.OFF_HAND, now.name.equals("film_dual") ? new ItemStack(now.item) : ItemStack.EMPTY);
        }
        game.options.setCameraType(now.front ? CameraType.THIRD_PERSON_BACK : CameraType.FIRST_PERSON);
        game.options.keyUp.setDown(now.speed > 0);
        game.options.keySprint.setDown(now.speed == RUN);
        boolean attack = now.name.startsWith("bc") || film && now.item != null;
        game.options.keyUse.setDown(now.name.equals("film_guard") && age > 40);
        if (attack || film) player.setMainArm(now.name.startsWith("bc_left") || now.name.startsWith("film_left") ? net.minecraft.world.entity.HumanoidArm.LEFT : net.minecraft.world.entity.HumanoidArm.RIGHT);
        boolean combo = now.name.equals("film_combo") || now.name.equals("film_dual");
        boolean paced = now.name.startsWith("film_all_") || now.name.startsWith("film_out_");
        int every = paced ? pace(now.item) : combo ? 13 : attack ? 20 : 12, first = attack ? 40 : 39;
        if (age >= first && (age - first) % every == 0 && (age - first) / every < now.strikes) swing(player, (age - first) / every);
        game.gui.getChat().clearMessages(true);
        game.getToasts().clear();
        if (now.speed > 0 && age == 40) {
            LogUtils.getLogger().info("DevMotion {} speed {} intensity {}", now.name, player.position().distanceTo(new net.minecraft.world.phys.Vec3(player.xo, player.yo, player.zo)),
                    player.walkAnimation.speed());
        }
    }

    /** The blow that comes after {@code before} others: that of the weapon, or whatever the hand does. */
    private static void swing(net.minecraft.client.player.AbstractClientPlayer player, int before) {
        if (rpg.medievalrpg.arsenal.Style.of(player.getMainHandItem()) == null) player.swing(InteractionHand.MAIN_HAND);
        else StrikeClient.give(player, before);
    }

    private static void look(Minecraft game, double x, double y, double z, float yaw, float pitch) {
        var player = game.player;
        double fromX = player.getX(), fromY = player.getY(), fromZ = player.getZ();
        player.setPos(x, y, z);
        player.setYRot(yaw);
        player.setXRot(pitch);
        player.setOldPosAndRot();
        if (Math.abs(fromX - x) < 1 && Math.abs(fromZ - z) < 1) {
            player.xo = player.xOld = fromX;
            player.yo = player.yOld = fromY;
            player.zo = player.zOld = fromZ;
        }
    }

    @SuppressWarnings("unchecked")
    private static void dress(int entity, String race, boolean female, int height) {
        try {
            var field = RaceLooks.class.getDeclaredField("CLIENT");
            field.setAccessible(true);
            var looks = (Map<Integer, RaceLooks.PlayerLook>) field.get(null);
            if (race == null) looks.remove(entity);
            else looks.put(entity, new RaceLooks.PlayerLook(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, race), net.minecraft.resources.ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "warrior"),
                    CharacterAppearance.DEFAULT.withFemale(female).withHeight(height), 0, 0, rpg.medievalrpg.player.wardrobe.Outfit.CLASS_CLOTHES));
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException(e);
        }
    }
}
