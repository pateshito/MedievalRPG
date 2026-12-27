package rpg.medievalrpg.special;

import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.player.skill.SkillService;

import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/** What the special classes need: their creatures, runes and missiles, and what happens as they fight. */
public final class Specials {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(Registries.ENTITY_TYPE, Medievalrpg.MODID);
    private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(Medievalrpg.MODID);

    public static final ResourceLocation NECROMANCER = id("necromancer"), PLAGUE_ALCHEMIST = id("plague_alchemist"), BEAST_MASTER = id("beast_master"),
            RUNE_GUARDIAN = id("rune_guardian"), MOON_DANCER = id("moon_dancer"), TOTEM_SHAMAN = id("totem_shaman"), MONSTER_HUNTER = id("monster_hunter");

    public static final DeferredHolder<EntityType<?>, EntityType<Minion>> MINION = ENTITIES.register("minion",
            () -> EntityType.Builder.<Minion>of(Minion::new, MobCategory.MISC).sized(0.6F, 1.8F).clientTrackingRange(8).noSave().noSummon().build("minion"));
    public static final DeferredHolder<EntityType<?>, EntityType<Fixture>> FIXTURE = ENTITIES.register("fixture",
            () -> EntityType.Builder.<Fixture>of(Fixture::new, MobCategory.MISC).sized(0.6F, 0.6F).fireImmune().clientTrackingRange(6).updateInterval(20).noSave().noSummon().build("fixture"));
    public static final DeferredHolder<EntityType<?>, EntityType<Missile>> MISSILE = ENTITIES.register("missile",
            () -> EntityType.Builder.<Missile>of(Missile::new, MobCategory.MISC).sized(0.4F, 0.4F).clientTrackingRange(5).updateInterval(10).noSave().noSummon().build("missile"));
    /** Only what a flask looks like in the air: nobody can have one. */
    public static final DeferredItem<Item> PLAGUE_FLASK = ITEMS.registerSimpleItem("plague_flask");

    private static final Map<ServerPlayer, Gauge> TOLD = new WeakHashMap<>();

    private Specials() {}

    private static ResourceLocation id(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
        ITEMS.register(bus);
        bus.addListener(Gauge::register);
        bus.addListener((EntityAttributeCreationEvent event) -> event.put(MINION.get(), Minion.attributes().build()));
        var game = NeoForge.EVENT_BUS;
        game.addListener(Specials::onIncomingDamage);
        game.addListener(Specials::onDamage);
        game.addListener(Specials::onDamaged);
        game.addListener(EventPriority.LOWEST, Specials::onDeath);
        game.addListener(Specials::onPlayerTick);
        game.addListener((PlayerEvent.PlayerLoggedOutEvent event) -> {
            if (event.getEntity() instanceof ServerPlayer player) leave(player);
        });
        game.addListener((PlayerEvent.Clone event) -> {
            if (event.getOriginal() instanceof ServerPlayer player) leave(player);
        });
        game.addListener(Later::onTick);
        game.addListener((ServerTickEvent.Post event) -> Plague.tick());
        game.addListener(Later::onStopped);
        game.addListener((ServerStoppedEvent event) -> {
            Plague.clear();
            Fixture.clear();
        });
    }

    static boolean is(ServerPlayer player, ResourceLocation archetype) {
        return SkillService.archetype(player).filter(archetype::equals).isPresent();
    }

    private static void leave(ServerPlayer player) {
        Beasts.stash(player);
        Graves.forget(player);
        Hunt.forget(player);
        Fixture.forget(player);
        Minion.forget(player);
        Dance.forget(player);
        Plague.forget(player.getUUID());
        TOLD.remove(player);
    }

    // ---- fighting

    /** Whether the blow is of the hand of {@code player}, not of something that fights for them. */
    private static boolean own(ServerPlayer player, net.minecraft.world.damagesource.DamageSource source) {
        return source.getDirectEntity() == player && source.is(DamageTypes.PLAYER_ATTACK);
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getSource().getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || event.getEntity() == player) return;
        boolean own = own(player, event.getSource());
        if (own && is(player, MOON_DANCER)) event.setAmount((float) (event.getAmount() * Dance.harder(player) * Dance.other(player)));
        if (!is(player, MONSTER_HUNTER)) return;
        double amount = event.getAmount();
        if (own || event.getSource().getDirectEntity() instanceof AbstractArrow) amount += Hunt.oil(player, event.getEntity());
        event.setAmount((float) (amount * Hunt.harder(player, event.getEntity())));
    }

    private static void onDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && event.getNewDamage() > 0 && is(player, BEAST_MASTER)) {
            event.setNewDamage(Beasts.guard(player, event.getNewDamage()));
        }
    }

    private static void onDamaged(LivingDamageEvent.Post event) {
        if (event.getNewDamage() > 0 && event.getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer) && event.getEntity() != player
                && own(player, event.getSource()) && is(player, MOON_DANCER)) {
            Dance.step(player, event.getEntity(), !SkillService.striking());
        }
    }

    private static void onDeath(LivingDeathEvent event) {
        if (event.isCanceled() || !(event.getEntity() instanceof LivingEntity victim) || !(victim.level() instanceof net.minecraft.server.level.ServerLevel level) || victim instanceof ServerPlayer) return;
        for (var player : level.players()) {
            if (is(player, NECROMANCER) && Graves.near(player, victim)) Graves.bury(player, victim);
        }
        if (event.getSource().getEntity() instanceof ServerPlayer killer && is(killer, BEAST_MASTER)) Beasts.learn(killer, victim);
    }

    // ---- what they see

    private static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || player.connection == null || player.tickCount % 5 != 0) return;
        if (player.tickCount % 20 == 0) Beasts.tick(player, is(player, BEAST_MASTER));
        if (player.tickCount % 20 == 0 && !is(player, NECROMANCER) && !Graves.risen(player).isEmpty()) Graves.forget(player);
        var now = gauge(player);
        var before = TOLD.put(player, now);
        if (!now.equals(before) && !(before == null && now.equals(Gauge.NONE))) PacketDistributor.sendToPlayer(player, now);
    }

    /** The few numbers a player of a special class needs to see as they fight. */
    static Gauge gauge(ServerPlayer player) {
        var archetype = SkillService.archetype(player).orElse(null);
        if (archetype == null) return Gauge.NONE;
        String name = archetype.getNamespace().equals(Medievalrpg.MODID) ? archetype.getPath() : "";
        return switch (name) {
            case "necromancer" -> new Gauge(name, List.of(Graves.risen(player).size(), Graves.limit(player), Graves.fallen(player)));
            case "plague_alchemist" -> new Gauge(name, List.of(Plague.sick(player)));
            case "beast_master" -> {
                var bond = Beasts.bond(player);
                var beast = Beasts.of(player);
                int left = (int) Math.max(0, (bond.back() - player.level().getGameTime() + 19) / 20);
                yield new Gauge(name, List.of(bond.species().isEmpty() ? 0 : bond.level(), beast == null ? -1 : Math.round(beast.getHealth() / beast.getMaxHealth() * 100), left));
            }
            case "rune_guardian" -> new Gauge(name, List.of(Fixture.count(player, FixtureKind.Family.RUNE), Fixture.limit(player, FixtureKind.Family.RUNE)));
            case "totem_shaman" -> new Gauge(name, List.of(Fixture.count(player, FixtureKind.Family.TOTEM), Fixture.limit(player, FixtureKind.Family.TOTEM)));
            case "moon_dancer" -> new Gauge(name, List.of(Dance.steps(player), Dance.most(player), Dance.night(player) ? 1 : 0));
            case "monster_hunter" -> {
                var prey = Hunt.prey(player);
                yield new Gauge(name, List.of(Fixture.count(player, FixtureKind.Family.TRAP), Fixture.limit(player, FixtureKind.Family.TRAP), Hunt.oiled(player),
                        prey == null ? -1 : Math.round(prey.getHealth() / prey.getMaxHealth() * 100)));
            }
            default -> Gauge.NONE;
        };
    }
}
