package rpg.medievalrpg.hunter;

import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.boss.enderdragon.EnderDragon;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameRules;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import rpg.medievalrpg.Medievalrpg;
import rpg.medievalrpg.item.Unusable;
import rpg.medievalrpg.player.progression.XpRewards;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.stronghold.Faction;
import rpg.medievalrpg.stronghold.Renegade;
import rpg.medievalrpg.stronghold.Lord;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

/**
 * What sets humans apart: they have no gift of their own, but they learn from the monsters they hunt. Every kind they
 * kill raises the level of their race, apart from the general one, and that level limits how many essences work at once.
 */
public final class Hunter {
    public static final ResourceLocation RACE = ResourceLocation.fromNamespaceAndPath(Medievalrpg.MODID, "human");
    static final int CAPTAIN_XP = 100, WARDEN_XP = 200, WARLORD_XP = 300;
    private static final double MATERIAL_CHANCE = 0.75, ESSENCE_CHANCE = 0.1;
    /** How far from the monster somebody who hurt it still learns from its death. */
    private static final double PARTY_REACH = 64;
    private static final EquipmentSlot[] ARMOR = {EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET};
    /** Who has hurt each monster. */
    private static final Map<LivingEntity, Set<UUID>> HURT_BY = new WeakHashMap<>();

    private Hunter() {}

    /** Whether {@code player} is a human. Known on both sides for the player of each client. */
    public static boolean is(Player player) {
        var character = player.level().isClientSide() ? player.getData(ModAttachments.CHARACTER_STATUS).identity()
                : player.getData(ModAttachments.PLAYER_PROFILE).character();
        return character.filter(identity -> identity.race().equals(RACE)).isPresent();
    }

    public static HunterState state(Player player) {
        return player.getData(ModAttachments.HUNTER);
    }

    /** The essences and mixes that work for somebody, the points they take up and how many essences are left out. */
    public record Loadout(Set<Prey> weapon, Set<Mix> weaponMixes, Set<Prey> armor, Set<Mix> armorMixes, int used, int asleep) {
        static final Loadout NONE = new Loadout(Set.of(), Set.of(), Set.of(), Set.of(), 0, 0);
    }

    /**
     * What works for {@code player} with {@code weapon}. The armour goes first, from the head down, so that changing
     * weapons never turns it off; the same ability twice in the armour counts, and is paid for, once.
     */
    public static Loadout loadout(Player player, ItemStack weapon) {
        if (!is(player)) return Loadout.NONE;
        var state = state(player);
        var armor = EnumSet.noneOf(Prey.class);
        var armorMixes = EnumSet.noneOf(Mix.class);
        int left = state.points(), asleep = 0;
        for (var slot : ARMOR) {
            var gear = player.getItemBySlot(slot);
            if (!(gear.getItem() instanceof HunterGear item) || item.weapon() || Unusable.is(gear)) continue;
            var awake = EnumSet.noneOf(Prey.class);
            int place = 0;
            for (var essence : HunterGear.of(gear).essences()) {
                if (place++ >= state.slots()) asleep++;
                else if (armor.contains(essence)) awake.add(essence);
                else if (essence.cost() > left) asleep++;
                else {
                    left -= essence.cost();
                    armor.add(essence);
                    awake.add(essence);
                }
            }
            armorMixes.addAll(Mix.in(awake));
        }
        var held = EnumSet.noneOf(Prey.class);
        if (weapon.getItem() instanceof HunterGear item && item.weapon() && !Unusable.is(weapon)) {
            int place = 0;
            for (var essence : HunterGear.of(weapon).essences()) {
                if (place++ >= state.slots() || essence.cost() > left) {
                    asleep++;
                    continue;
                }
                left -= essence.cost();
                held.add(essence);
            }
        }
        return new Loadout(held, Mix.in(held), armor, armorMixes, state.points() - left, asleep);
    }

    // ---- learning from the kills

    static void onHurt(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof Enemy && event.getSource().getEntity() instanceof ServerPlayer player && !(player instanceof FakePlayer)
                && event.getNewDamage() > 0) {
            HURT_BY.computeIfAbsent(event.getEntity(), monster -> new HashSet<>()).add(player.getUUID());
        }
    }

    static void onDeath(LivingDeathEvent event) {
        var monster = event.getEntity();
        var hunters = HURT_BY.remove(monster);
        if (hunters == null || !(monster instanceof Enemy) || monster.level().isClientSide() || !XpRewards.rewardedSpawn(monster)) return;
        ServerPlayer butcher = null;
        var knives = new ArrayList<ServerPlayer>();
        for (var id : hunters) {
            if (!(monster.level().getPlayerByUUID(id) instanceof ServerPlayer player) || !is(player) || player.isCreative() || player.isSpectator()
                    || player.distanceToSqr(monster) > PARTY_REACH * PARTY_REACH) continue;
            learn(player, monster);
            if (knife(player).isEmpty()) continue;
            knives.add(player);
            if (butcher == null || event.getSource().getEntity() == player) butcher = player;
        }
        if (butcher == null || !monster.level().getGameRules().getBoolean(GameRules.RULE_DOMOBLOOT)) return;
        for (var player : knives) butcher(player, monster, player == butcher);
    }

    /** One more kill for {@code player}, and the news of what it teaches. */
    static void learn(ServerPlayer player, LivingEntity monster) {
        var before = state(player);
        String species = Prey.species(monster.getType());
        var after = before.withKill(species, bonus(monster));
        player.setData(ModAttachments.HUNTER, after);
        var prey = Prey.of(monster.getType());
        int kills = after.kills(species);
        if (prey != null) {
            String news = kills == prey.studied() ? "studied" : kills == prey.understood() ? "understood" : kills == prey.mastered() ? "mastered"
                    : kills == HunterState.KNOWN ? "known" : null;
            if (news != null) {
                player.sendSystemMessage(Component.translatable("hunter.medievalrpg.news." + news, prey.title()).withStyle(ChatFormatting.GOLD));
                player.playNotifySound(SoundEvents.BOOK_PAGE_TURN, SoundSource.PLAYERS, 1, 1);
            }
        }
        if (after.level() > before.level()) {
            if (after.level() >= rpg.medievalrpg.player.Milestones.HUNTER_LEVEL) rpg.medievalrpg.player.Milestones.grant(player, "hunter_level_3");
            player.sendSystemMessage(Component.translatable("hunter.medievalrpg.level_up", after.level(), title(after.level()), after.points())
                    .withStyle(ChatFormatting.GOLD));
            player.playNotifySound(SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 0.8F);
        }
    }

    /** What a boss teaches on top of its species. */
    private static int bonus(LivingEntity monster) {
        if (monster instanceof Lord || monster instanceof WitherBoss || monster instanceof EnderDragon) return WARLORD_XP;
        if (monster instanceof Warden) return WARDEN_XP;
        return monster instanceof ElderGuardian || monster instanceof Renegade renegade && renegade.role() == Faction.Role.CAPTAIN ? CAPTAIN_XP : 0;
    }

    public static Component title(int level) {
        return Component.translatable("hunter.medievalrpg.level." + level);
    }

    /** The knife {@code player} carries, anywhere in the inventory. */
    private static ItemStack knife(ServerPlayer player) {
        var inventory = player.getInventory();
        for (int slot = 0; slot < inventory.getContainerSize(); slot++) {
            var stack = inventory.getItem(slot);
            if (stack.is(HunterItems.KNIFE.get()) && !Unusable.is(stack)) return stack;
        }
        return ItemStack.EMPTY;
    }

    /**
     * Takes what is useful out of {@code monster}. Every tenth of its species gives {@code player} the essence for sure;
     * the rest is for one alone, the {@code first} of those who have a knife. A boss gives its essence to everybody.
     */
    private static void butcher(ServerPlayer player, LivingEntity monster, boolean first) {
        var prey = Prey.of(monster.getType());
        if (prey == null) return;
        var random = player.getRandom();
        boolean sure = state(player).kills(prey) % prey.studied() == 0;
        if (prey.boss()) {
            // To hand: a dragon dies high above the ground, over a portal.
            player.getInventory().placeItemBackInInventory(new ItemStack(HunterItems.essence(prey)));
            if (first) player.getInventory().placeItemBackInInventory(new ItemStack(HunterItems.material(prey), 6 + random.nextInt(4)));
            knife(player).hurtAndBreak(1, player.serverLevel(), player, item -> {});
            return;
        }
        boolean material = first && random.nextDouble() < MATERIAL_CHANCE, essence = sure || first && random.nextDouble() < ESSENCE_CHANCE;
        if (material) monster.spawnAtLocation(new ItemStack(HunterItems.material(prey), 1 + random.nextInt(2)));
        if (essence) monster.spawnAtLocation(new ItemStack(HunterItems.essence(prey)));
        if (material || essence) knife(player).hurtAndBreak(1, player.serverLevel(), player, item -> {});
    }

    /** Fills the bestiary of {@code player}, to try things out, or empties it. */
    public static void set(ServerPlayer player, boolean complete) {
        player.setData(ModAttachments.HUNTER, complete ? HunterState.complete() : HunterState.EMPTY);
    }

    static void forget() {
        HURT_BY.clear();
    }
}
