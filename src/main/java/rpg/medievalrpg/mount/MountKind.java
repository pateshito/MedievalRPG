package rpg.medievalrpg.mount;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.dragon.DragonKind;
import rpg.medievalrpg.robot.Robots;
import rpg.medievalrpg.sound.ModSounds;

import java.util.List;
import java.util.Locale;
import java.util.function.Supplier;

/** The mounts, one for each race, a goose of nobody's and the four dragons: how large and strong each is, what it eats and how long its gift rests. */
public enum MountKind {
    WAR_HORSE("human", 1.4F, 1.6F, seats(29.5, -0.5, 28, 9), 45, 0.26, 0.75, 6, 160, 1_200, 0x7A4A2A, 0x2B1B12, Items.APPLE, SoundEvents.HORSE_AMBIENT, SoundEvents.HORSE_HURT, SoundEvents.HORSE_ANGRY, 0.9F),
    STAG("elf", 1.3F, 1.6F, seats(29.5, -0.5, 28, 9), 34, 0.28, 1.0, 5, 120, 1_300, 0x8A5E36, 0xE9DCC0, Items.SWEET_BERRIES, SoundEvents.LLAMA_AMBIENT, SoundEvents.LLAMA_HURT, SoundEvents.LLAMA_ANGRY, 0.75F),
    SPIDER("dark_elf", 1.6F, 1.1F, seats(20, -1.2, 19, 9), 32, 0.24, 0.6, 7, 160, 1_400, 0x2A2030, 0x9A3AD0, Items.SPIDER_EYE, SoundEvents.SPIDER_AMBIENT, SoundEvents.SPIDER_HURT, SoundEvents.SPIDER_AMBIENT, 0.7F),
    GOAT("dwarf", 1.2F, 1.4F, seats(26, 0, 24, 8), 38, 0.22, 0.9, 6, 120, 1_100, 0xBDB3A2, 0x4A3A2C, Items.WHEAT, SoundEvents.GOAT_AMBIENT, SoundEvents.GOAT_HURT, SoundEvents.GOAT_SCREAMING_AMBIENT, 0.8F),
    DIRE_WOLF("orc", 1.2F, 1.35F, seats(25, 1.6, 22.5, 10), 38, 0.28, 0.75, 9, 110, 1_300, 0x5A554E, 0x2A2622, Items.BEEF, SoundEvents.WOLF_AMBIENT, SoundEvents.WOLF_HURT, SoundEvents.WOLF_GROWL, 0.6F),
    BOAR("goblin", 1.3F, 1.2F, seats(22, 2.4, 19, 10), 40, 0.25, 0.55, 7, 240, 1_000, 0x5C4030, 0xD8C8A8, Items.POTATO, SoundEvents.HOGLIN_AMBIENT, SoundEvents.HOGLIN_HURT, SoundEvents.HOGLIN_ANGRY, 1.25F),
    MAMMOTH("giant", 2.6F, 3.2F, seats(48, 1.5, 48, 9), 90, 0.19, 0.45, 12, 220, 2_500, 0x6A4630, 0xE8DEC4, Items.MELON_SLICE, SoundEvents.RAVAGER_AMBIENT, SoundEvents.RAVAGER_HURT, SoundEvents.RAVAGER_ROAR, 0.6F),
    GOOSE(null, 1.0F, 1.4F, seats(25, 0.4, 22, 8), 28, 0.22, 0.7, 4, 80, 1_100, 0xF0EEE6, 0xE88A20, Items.WHEAT_SEEDS, ModSounds.HONK, ModSounds.HONK, ModSounds.HONK, 1F),
    SPECTRAL_STEED("undead", 1.4F, 1.6F, seats(31.4, -0.4, 29.4, 8), 36, 0.28, 0.75, 6, 300, 1_600, 0xC8C8B4, 0x38C8B8, Items.BONE, SoundEvents.SKELETON_HORSE_AMBIENT, SoundEvents.SKELETON_HORSE_HURT, SoundEvents.SKELETON_HORSE_HURT, 0.8F),
    GIANT_RAT("ratman", 1.1F, 1.1F, seats(20.5, 0.6, 17.5, 8), 30, 0.26, 0.7, 6, 400, 1_000, 0x4A3E36, 0xC88A84, Items.BREAD, SoundEvents.BAT_AMBIENT, SoundEvents.BAT_HURT, SoundEvents.BAT_HURT, 0.5F),
    CROCODILE("lizardman", 1.6F, 0.9F, seats(18.6, 0, 15, 7.4), 50, 0.17, 0.4, 10, 200, 1_400, 0x4A6A34, 0xC8B878, Items.COD, SoundEvents.FROG_AMBIENT, SoundEvents.FROG_HURT, SoundEvents.HOGLIN_ANGRY, 0.45F),
    HELLBEAST("demon", 1.5F, 1.6F, seats(29, 0.6, 27, 9), 48, 0.25, 0.7, 9, 200, 1_700, 0x2A1614, 0xF06A18, Items.COAL, SoundEvents.ZOGLIN_AMBIENT, SoundEvents.ZOGLIN_HURT, SoundEvents.ZOGLIN_ANGRY, 0.7F),
    RHINO("troll", 1.9F, 2.0F, seats(34.4, 2, 32, 11), 75, 0.22, 0.5, 11, 240, 2_000, 0x7C766C, 0x4A463E, Items.SUGAR_CANE, SoundEvents.RAVAGER_AMBIENT, SoundEvents.RAVAGER_HURT, SoundEvents.RAVAGER_STUNNED, 1.2F),
    RUNNER_BIRD("beastfolk", 1.1F, 1.8F, seats(33, 0, 29, 7.4), 32, 0.33, 0.85, 5, 260, 1_400, 0x3A5A8A, 0xE0A030, Items.CARROT, SoundEvents.PARROT_AMBIENT, SoundEvents.PARROT_HURT, SoundEvents.PARROT_HURT, 0.55F),
    /** Not an animal: it is made of scrap or bought, carries two from the first day and is mended instead of fed. */
    STEAM_CAR("gnome", 1.5F, 1.4F, seats(11, 1.5, 14, 8), 42, 0.27, 0.55, 7, 260, 1_300, 0xB4623A, 0xD8B04A, Items.AIR, SoundEvents.FURNACE_FIRE_CRACKLE, SoundEvents.IRON_GOLEM_HURT, SoundEvents.FIRE_EXTINGUISH, 1F),
    /** Raised from an egg, never bought nor found: they fly. */
    FIRE_DRAGON(null, 2.0F, 2.3F, seats(27.5, 2, 24.5, 11), 80, 0.24, 0.8, 12, 170, 0, 0xAC261E, 0xFCB23C, Items.BLAZE_POWDER, voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.FIRE), voice(rpg.medievalrpg.dragon.DragonVoice.HURT, rpg.medievalrpg.dragon.DragonKind.FIRE), voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.FIRE), 1F),
    ICE_DRAGON(null, 2.0F, 2.3F, seats(27.5, 2, 24.5, 11), 84, 0.24, 0.8, 11, 170, 0, 0x96C4E4, 0xEEF6FA, Items.SALMON, voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.ICE), voice(rpg.medievalrpg.dragon.DragonVoice.HURT, rpg.medievalrpg.dragon.DragonKind.ICE), voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.ICE), 1F),
    VENOM_DRAGON(null, 2.0F, 2.3F, seats(27.5, 2, 24.5, 11), 90, 0.22, 0.8, 11, 170, 0, 0x588636, 0x964E96, Items.SPIDER_EYE, voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.VENOM), voice(rpg.medievalrpg.dragon.DragonVoice.HURT, rpg.medievalrpg.dragon.DragonKind.VENOM), voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.VENOM), 1F),
    STORM_DRAGON(null, 2.0F, 2.3F, seats(27.5, 2, 24.5, 11), 72, 0.26, 0.8, 11, 150, 0, 0x3E4870, 0xFFE86E, Items.COPPER_INGOT, voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.STORM), voice(rpg.medievalrpg.dragon.DragonVoice.HURT, rpg.medievalrpg.dragon.DragonKind.STORM), voice(rpg.medievalrpg.dragon.DragonVoice.GROWL, rpg.medievalrpg.dragon.DragonKind.STORM), 1F);

    @Nullable private final String race;
    final float wide, high;
    /** Where the two riders sit, from the feet of the mount. */
    final Vec3[] seats;
    final double health, speed, jump, attack;
    /** Ticks its gift rests, and copper it costs. */
    final int rest, price;
    final int back, spots;
    private final Item food;
    final Supplier<SoundEvent> ambient, hurt, angry;
    final float pitch;

    /** That of one that can just be ridden; {@link Mount} asks for those of the other stages. */
    private static Supplier<SoundEvent> voice(rpg.medievalrpg.dragon.DragonVoice what, rpg.medievalrpg.dragon.DragonKind kind) {
        return () -> what.of(kind, rpg.medievalrpg.dragon.DragonStage.YOUNG);
    }

    MountKind(@Nullable String race, float wide, float high, Vec3[] seats, double health, double speed, double jump, double attack, int rest, int price, int back, int spots, Item food,
              SoundEvent ambient, SoundEvent hurt, SoundEvent angry, float pitch) {
        this(race, wide, high, seats, health, speed, jump, attack, rest, price, back, spots, food, () -> ambient, () -> hurt, () -> angry, pitch);
    }

    MountKind(@Nullable String race, float wide, float high, Vec3[] seats, double health, double speed, double jump, double attack, int rest, int price, int back, int spots, Item food,
              Supplier<SoundEvent> ambient, Supplier<SoundEvent> hurt, Supplier<SoundEvent> angry, float pitch) {
        this.race = race;
        this.wide = wide;
        this.high = high;
        this.seats = seats;
        this.health = health;
        this.speed = speed;
        this.jump = jump;
        this.attack = attack;
        this.rest = rest;
        this.price = price;
        this.back = back;
        this.spots = spots;
        this.food = food;
        this.ambient = ambient;
        this.hurt = hurt;
        this.angry = angry;
        this.pitch = pitch;
    }

    /** From the pixels of the model: how high and how far back each of the two is. */
    private static Vec3[] seats(double high, double back, double secondHigh, double secondBack) {
        return new Vec3[]{new Vec3(0, high / 16, -back / 16), new Vec3(0, secondHigh / 16, -secondBack / 16)};
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** The race that rides it best; null for the goose and the dragons, which are nobody's. */
    @Nullable
    public ResourceLocation race() {
        return race == null ? null : ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, race);
    }

    /** The colour of its egg. */
    public int shell() {
        return back;
    }

    public Component title() {
        return Component.translatable("entity.medievalrpg." + id());
    }

    /** What only it does: first what it is always like and then what its key does. */
    public Component about() {
        return Component.translatable("mount.medievalrpg." + id() + ".about");
    }

    public Component gift() {
        return Component.translatable("mount.medievalrpg." + id() + ".gift");
    }

    public ItemStack food() {
        return new ItemStack(made() ? Robots.SCRAP.get() : food);
    }

    /** Whether it is a machine: neither tamed, nor bred, nor fed. */
    public boolean made() {
        return this == STEAM_CAR;
    }

    /** Whether it flies and grows slowly from an egg. */
    public boolean dragon() {
        return element() != null;
    }

    @Nullable
    public DragonKind element() {
        return switch (this) {
            case FIRE_DRAGON -> DragonKind.FIRE;
            case ICE_DRAGON -> DragonKind.ICE;
            case VENOM_DRAGON -> DragonKind.VENOM;
            case STORM_DRAGON -> DragonKind.STORM;
            default -> null;
        };
    }

    public boolean eats(ItemStack stack) {
        return stack.is(made() ? Robots.SCRAP.get() : food) || this == CROCODILE && stack.is(net.minecraft.tags.ItemTags.FISHES) || this == HELLBEAST && stack.is(net.minecraft.tags.ItemTags.COALS)
                || (this == DIRE_WOLF || dragon()) && stack.is(net.minecraft.tags.ItemTags.WOLF_FOOD) || dragon() && stack.is(DragonFood.FEAST);
    }

    /** How it sounds when nothing happens to it, and how deep. */
    public SoundEvent call() {
        return ambient.get();
    }

    public float voice() {
        return pitch;
    }

    /** Those that rear up like a horse. */
    boolean rears() {
        return this == WAR_HORSE || this == STAG || this == GOAT || this == SPECTRAL_STEED;
    }

    /** Those that no fall hurts. */
    boolean soft() {
        return this == GOAT || this == GOOSE || dragon();
    }

    public EntityType<Mount> type() {
        return Mounts.type(this);
    }

    static MountKind of(EntityType<?> type) {
        for (var kind : values()) if (Mounts.is(type, kind)) return kind;
        return WAR_HORSE;
    }

    /** The one of a race, or null for those of data packs. */
    @Nullable
    public static MountKind of(ResourceLocation race) {
        for (var kind : values()) if (race.equals(kind.race())) return kind;
        return null;
    }

    /** Those that a capital sells: the dark one, those of the races without villages. */
    static List<MountKind> capital(boolean dark) {
        return dark ? List.of(SPECTRAL_STEED, GIANT_RAT, CROCODILE, HELLBEAST, RHINO) : List.of(WAR_HORSE, STAG, GOAT, MAMMOTH, GOOSE, RUNNER_BIRD);
    }
}
