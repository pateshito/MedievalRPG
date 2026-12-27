package rpg.medievalrpg.player.progression;

import com.mojang.logging.LogUtils;
import net.minecraft.core.Holder;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import org.slf4j.Logger;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.config.ProgressionSettings;
import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.Map;
import net.minecraft.world.item.ItemStack;
import java.util.WeakHashMap;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import rpg.medievalrpg.player.character.RacialScale;

public final class ProgressionService {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final ResourceLocation HEALTH = modifierId("vitality");
    private static final ResourceLocation RACE_HEALTH = modifierId("race_health");
    private static final ResourceLocation DAMAGE = modifierId("strength");
    private static final ResourceLocation ARMOR = modifierId("resistance");
    private static final ResourceLocation SPEED = modifierId("agility");
    private static final ResourceLocation KNOCKBACK = modifierId("strength_knockback");
    private static final ResourceLocation KNOCKBACK_RESISTANCE = modifierId("resistance_knockback");
    private static final ResourceLocation ATTACK_SPEED = modifierId("agility_attack_speed");
    private static final ResourceLocation SAFE_FALL = modifierId("agility_safe_fall");
    private static final ResourceLocation LUCK = modifierId("luck");
    private final ProgressionSettings settings;
    private final CharacterCatalog catalog;
    private final Map<ServerPlayer, Double> pendingScale = new WeakHashMap<>();
    private final Map<ServerPlayer, Integer> lastAssignmentTick = new WeakHashMap<>();

    public ProgressionService(ProgressionSettings settings, CharacterCatalog catalog) {
        this.settings = settings;
        this.catalog = catalog;
    }

    public void restore(ServerPlayer player) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        profile.character().filter(identity -> catalog.races().containsKey(identity.race())).ifPresent(identity -> {
            double scale = catalog.races().get(identity.race()).scale(identity.appearance().height());
            if (RacialScale.apply(player, scale)) {
                pendingScale.remove(player);
            } else {
                pendingScale.put(player, scale);
            }
        });
        rpg.medievalrpg.player.character.BreedGifts.apply(player);
        player.getData(ModAttachments.PLAYER_PROFILE).progression().ifPresentOrElse(state -> {
            applyAttributes(player, state);
            synchronize(player, state);
        }, () -> LOGGER.warn("Medieval RPG progression unavailable for {}", player.getUUID()));
    }

    public void onPlayerTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % 20 == 0) {
            var scale = pendingScale.get(player);
            if (scale != null && RacialScale.apply(player, scale)) {
                pendingScale.remove(player);
            }
        }
    }

    public boolean awardXp(ServerPlayer player, int amount) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var state = profile.progression().orElse(null);
        if (state == null) {
            return false;
        }
        var next = state.gainXp(rpg.medievalrpg.accessory.TrinketPowers.experience(player, amount), settings.rules());
        if (next == state) {
            return false;
        }
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(next));
        synchronize(player, next);
        if (next.level() > state.level()) {
            player.displayClientMessage(Component.translatable("progression.medievalrpg.level_up",
                    next.level(), next.earnedPoints() - state.earnedPoints()), false);
            rpg.medievalrpg.player.Milestones.level(player, next.level());
            rpg.medievalrpg.robot.Specialty.onLevel(player, state.level(), next.level());
        }
        return true;
    }

    public void assign(ServerPlayer player, long revision, Map<RpgAttribute, Integer> points) {
        int tick = player.serverLevel().getServer().getTickCount();
        Integer last = lastAssignmentTick.get(player);
        if (last != null && tick - last < 4) {
            return;
        }
        lastAssignmentTick.put(player, tick);
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        profile.progression().ifPresent(state -> {
            var next = state.assign(revision, points);
            if (next.isPresent()) {
                var updated = next.orElseThrow();
                player.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(updated));
                applyAttributes(player, updated);
                synchronize(player, updated);
                rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.ATTRIBUTE);
            } else {
                synchronize(player, state);
                player.displayClientMessage(Component.translatable("progression.medievalrpg.rejected"), true);
            }
        });
    }

    public boolean rebirth(ServerPlayer player, long revision, ItemStack scroll) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var refunded = profile.progression().flatMap(state -> state.refundInvestments(revision));
        if (scroll.isEmpty() || refunded.isEmpty()) {
            return false;
        }
        var next = refunded.orElseThrow();
        player.setData(ModAttachments.PLAYER_PROFILE, profile.withProgression(next));
        scroll.shrink(1);
        applyAttributes(player, next);
        synchronize(player, next);
        return true;
    }

    private void synchronize(ServerPlayer player, ProgressionState state) {
        if (!(player instanceof FakePlayer)) {
            PacketDistributor.sendToPlayer(player, new ProgressionPackets.Snapshot(state,
                    settings.rules().xpForNextLevel(state.level())));
        }
    }

    public void applyCharacterAttributes(ServerPlayer player) {
        player.getData(ModAttachments.PLAYER_PROFILE).progression().ifPresent(state -> applyAttributes(player, state));
    }

    /** Secondary statistics of a player from its invested points and racial and class multipliers. */
    public DerivedAttributes stats(ServerPlayer player) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var state = profile.progression().orElse(ProgressionState.INITIAL);
        return stats(profile.character().orElse(null), state);
    }

    /** Effective points of one attribute above the base, after the diminishing-returns curve. Skills scale with it. */
    public double effectivePoints(ServerPlayer player, RpgAttribute attribute) {
        var profile = player.getData(ModAttachments.PLAYER_PROFILE);
        var state = profile.progression().orElse(ProgressionState.INITIAL);
        var identity = profile.character().orElse(null);
        double multiplier = identity == null ? 1 : catalog.multiplier(identity, attribute);
        return DerivedAttributes.curve((RpgAttribute.BASE + state.pointsIn(attribute)) * multiplier - RpgAttribute.BASE);
    }

    /** Current level, 0 without a valid profile. */
    public static int level(ServerPlayer player) {
        return player.getData(ModAttachments.PLAYER_PROFILE).progression().map(ProgressionState::level).orElse(0);
    }

    private DerivedAttributes stats(CharacterIdentity identity, ProgressionState state) {
        return DerivedAttributes.calculate(attribute -> {
            double multiplier = identity == null ? 1 : catalog.multiplier(identity, attribute);
            return (RpgAttribute.BASE + state.pointsIn(attribute)) * multiplier - RpgAttribute.BASE;
        });
    }

    private void applyAttributes(ServerPlayer player, ProgressionState state) {
        var stats = stats(player.getData(ModAttachments.PLAYER_PROFILE).character().orElse(null), state);
        float previousHealth = player.getHealth();
        apply(player, Attributes.MAX_HEALTH, HEALTH, stats.healthBonus());
        apply(player, Attributes.MAX_HEALTH, RACE_HEALTH, raceHealth(player.getData(ModAttachments.PLAYER_PROFILE).character().orElse(null)));
        apply(player, Attributes.ATTACK_DAMAGE, DAMAGE, stats.meleeDamage());
        apply(player, Attributes.ATTACK_KNOCKBACK, KNOCKBACK, stats.knockback());
        apply(player, Attributes.ARMOR, ARMOR, stats.armor());
        apply(player, Attributes.KNOCKBACK_RESISTANCE, KNOCKBACK_RESISTANCE, stats.knockbackResistance());
        apply(player, Attributes.MOVEMENT_SPEED, SPEED, stats.speedBonus());
        apply(player, Attributes.ATTACK_SPEED, ATTACK_SPEED, stats.attackSpeed());
        apply(player, Attributes.SAFE_FALL_DISTANCE, SAFE_FALL, stats.safeFall());
        apply(player, Attributes.LUCK, LUCK, stats.luck());
        if (previousHealth > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    /** What takes a new character of a race with a starting health of its own to it; the points invested add from there. */
    private double raceHealth(CharacterIdentity identity) {
        var race = identity == null ? null : catalog.races().get(identity.race());
        if (race == null || race.startingHealth().isEmpty()) return 0;
        return race.startingHealth().get() - Attributes.MAX_HEALTH.value().getDefaultValue() - stats(identity, ProgressionState.INITIAL).healthBonus();
    }

    private static void apply(ServerPlayer player, Holder<Attribute> attribute, ResourceLocation id, double amount) {
        var instance = player.getAttribute(attribute);
        if (instance != null) {
            instance.removeModifier(id);
            if (amount != 0) {
                instance.addPermanentModifier(new AttributeModifier(id, amount, AttributeModifier.Operation.ADD_VALUE));
            }
        }
    }

    private static ResourceLocation modifierId(String path) {
        return ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, path);
    }
}
