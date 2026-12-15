package rpg.medievalrpg.npc;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.InteractionResult;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;

public final class MedievalVillagers {
    private static final String LEGACY_IDENTITY = "medievalrpg:npc_identity";
    private static final ResourceLocation SCALE = ResourceLocation.parse("medievalrpg:npc_racial_scale");
    private static final List<String> MALE_NAMES = List.of("Alaric", "Rowan", "Cedric");
    private static final List<String> FEMALE_NAMES = List.of("Elin", "Maela", "Isolde");
    private static final List<String> PERSONALITIES = List.of("patient", "curious", "reserved");
    private final CharacterCatalog catalog;
    private final VillagerSkinSettings skins;

    public MedievalVillagers(CharacterCatalog catalog, VillagerSkinSettings skins) {
        this.catalog = catalog;
        this.skins = skins;
    }

    public boolean spawn(ServerLevel level, BlockPos pos, boolean child) {
        return spawn(level, pos, child, null, null, null, "", -1, VillagerProfession.NONE, null, null);
    }

    public boolean spawnResident(ServerLevel level, BlockPos pos, BlockPos center, BlockPos assignment, String role,
                                 BlockPos household, int residentIndex, VillagerProfession profession, int[] workArea,
                                 BlockPos workerBed) {
        boolean child = household != null && residentIndex == 1 && NpcLife.foundingFamily(household) < 2;
        return spawn(level, pos, child, center, assignment, household, role, residentIndex, profession, workArea, workerBed);
    }

    private boolean spawn(ServerLevel level, BlockPos pos, boolean child, BlockPos center, BlockPos assignment,
                          BlockPos household, String role, int residentIndex, VillagerProfession profession,
                          int[] workArea, BlockPos workerBed) {
        Villager villager = EntityType.VILLAGER.create(level);
        if (villager == null) {
            return false;
        }
        villager.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var random = level.getRandom();
        var races = catalog.races().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).toList();
        double draw = random.nextDouble() * races.stream().mapToDouble(entry -> entry.getValue().spawnWeight()).sum();
        var selected = races.getFirst();
        for (var race : races) {
            draw -= race.getValue().spawnWeight();
            if (draw < 0) {
                selected = race;
                break;
            }
        }
        boolean female = household == null ? random.nextBoolean()
                : (Math.floorMod(household.hashCode(), 2) == 0) == (residentIndex == 0);
        var names = female ? FEMALE_NAMES : MALE_NAMES;
        int years;
        if (household == null) {
            years = child ? 5 + random.nextInt(10)
                    : 18 + random.nextInt(Math.max(1, selected.getValue().lifeExpectancy() - 18));
        } else {
            years = child ? 5 + random.nextInt(7) : 30 + random.nextInt(12);
        }
        var identity = new NpcIdentity(names.get(random.nextInt(names.size())), selected.getKey(),
                PERSONALITIES.get(random.nextInt(PERSONALITIES.size())), female, years, skins.pick(female, child, random));
        configure(villager, identity);
        if (!level.noCollision(villager) || !level.getFluidState(pos).isEmpty()) {
            return false;
        }
        if (center != null) {
            villager.getPersistentData().putLong(NpcLife.VILLAGE, center.asLong());
            villager.getPersistentData().putString(NpcLife.ROLE, role);
            villager.getPersistentData().putLong(NpcLife.ASSIGNMENT, assignment.asLong());
            if (household != null) {
                villager.getPersistentData().putLong(NpcLife.HOUSEHOLD, household.asLong());
            }
            if (workArea != null) {
                villager.getPersistentData().putIntArray(NpcLife.WORK_AREA, workArea);
            }
            if (workerBed != null) {
                villager.getPersistentData().putLong(NpcLife.WORKER_BED, workerBed.asLong());
            }
            villager.setVillagerData(villager.getVillagerData().setProfession(profession));
        }
        return level.addFreshEntity(villager);
    }

    /** A newborn in the householder's house, apprentice of {@code trade} (empty for none). */
    boolean spawnChild(ServerLevel level, BlockPos bed, NpcPopulation.Resident householder, NpcPopulation.Resident mother,
                       NpcPopulation.Resident father, String trade) {
        var child = EntityType.VILLAGER.create(level);
        if (child == null) return false;
        var random = level.getRandom();
        boolean female = random.nextBoolean();
        var names = female ? FEMALE_NAMES : MALE_NAMES;
        var race = random.nextBoolean() ? mother.identity.race() : father.identity.race();
        var identity = new NpcIdentity(names.get(random.nextInt(names.size())), race,
                PERSONALITIES.get(random.nextInt(PERSONALITIES.size())), female, 0, skins.pick(female, true, random));
        configure(child, identity);
        for (var position : BlockPos.withinManhattan(bed, 2, 1, 2)) {
            if (!level.hasChunkAt(position) || !level.getBlockState(position).isAir()
                    || !level.getBlockState(position.below()).isFaceSturdy(level, position.below(), Direction.UP)) {
                continue;
            }
            child.setPos(position.getX() + 0.5, position.getY(), position.getZ() + 0.5);
            if (!level.noCollision(child)) continue;
            var tag = child.getPersistentData();
            tag.putLong(NpcLife.VILLAGE, householder.village.asLong());
            tag.putLong(NpcLife.ASSIGNMENT, bed.asLong());
            tag.putString(NpcLife.ROLE, NpcRoles.NEIGHBOR);
            tag.putLong(NpcLife.HOUSEHOLD, householder.household.asLong());
            if (!trade.isEmpty()) tag.putString(NpcLife.TRADE, trade);
            tag.putUUID(NpcLife.PARENT_A, mother.id);
            tag.putUUID(NpcLife.PARENT_B, father.id);
            return level.addFreshEntity(child);
        }
        return false;
    }

    NpcIdentity refreshLifeStage(Villager villager, NpcIdentity identity) {
        var old = identity(villager).orElse(null);
        if (identity.equals(old)) return identity;
        if (old != null && old.years() < 18 && identity.years() >= 18) {
            villager.setAge(0);
            var grown = new NpcIdentity(identity.name(), identity.race(), identity.trait(), identity.female(),
                    identity.years(), skins.pick(identity.female(), false, villager.getRandom()));
            configure(villager, grown);
            return grown;
        } else {
            configure(villager, identity);
            return identity;
        }
    }

    private void configure(Villager villager, NpcIdentity identity) {
        villager.setData(ModAttachments.NPC_IDENTITY, java.util.Optional.of(identity));
        if (identity.years() < 18 && !villager.isBaby()) {
            villager.setAge(-1_000_000_000);
        }
        updateScale(villager, identity);
        villager.setCustomName(Component.literal(identity.name()));
        villager.setPersistenceRequired();
    }

    private void updateScale(Villager villager, NpcIdentity identity) {
        var race = catalog.races().get(identity.race());
        var scale = villager.getAttribute(Attributes.SCALE);
        if (race != null && scale != null) {
            double stage = identity.years() < 18 ? 0.55 : 1;
            scale.removeModifier(SCALE);
            scale.addPermanentModifier(new AttributeModifier(SCALE, race.standingScale() * stage - 1,
                    AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            villager.refreshDimensions();
        }
    }

    public void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Villager villager)
                || identity(villager).isPresent() || !villager.getPersistentData().contains(LEGACY_IDENTITY, 10)) {
            return;
        }
        var old = villager.getPersistentData().getCompound(LEGACY_IDENTITY);
        var race = ResourceLocation.tryParse(old.getString("race"));
        if (race != null && catalog.races().containsKey(race)) {
            String name = old.getString("name");
            configure(villager, new NpcIdentity(name, race, old.getString("personality"), FEMALE_NAMES.contains(name),
                    25, java.util.Optional.empty()));
            villager.getPersistentData().remove(LEGACY_IDENTITY);
        }
    }

    public void onSize(EntityEvent.Size event) {
        if (event.getEntity() instanceof Villager villager && event.getPose() == Pose.STANDING && identity(villager).isPresent()) {
            event.setNewSize(EntityDimensions.scalable(0.60F, 1.80F).withEyeHeight(1.62F).scale(villager.getScale()));
        }
    }

    public void onTalk(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
                && event.getTarget() instanceof net.minecraft.world.entity.npc.WanderingTrader trader
                && player.getMainHandItem().isEmpty() && NpcTrade.open(player, trader)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer player
                && event.getTarget() instanceof Villager villager) {
            if (player.isShiftKeyDown() && (NpcWork.offerMaterial(player, villager) || NpcLife.offerBread(player, villager))) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
            if (!player.getMainHandItem().isEmpty()) return;
            if (player.isShiftKeyDown() && NpcLife.showFamily(player, villager)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
            NpcLife.changeRelation(player.serverLevel(), villager, player, 1, 1_200);
            if (NpcLife.instructor(villager) && rpg.medievalrpg.Medievalrpg.quests() != null) {
                rpg.medievalrpg.Medievalrpg.quests().open(player, new rpg.medievalrpg.player.skill.ClassQuests.Giver(
                        java.util.Optional.of(villager), java.util.Optional.empty()),
                        identity(villager).map(NpcIdentity::name).orElse(""));
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
            if (NpcTrade.open(player, villager)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
            identity(villager).ifPresent(identity -> {
                String trait = PERSONALITIES.contains(identity.trait()) ? identity.trait() : "reserved";
                int relation = NpcLife.relationScore(player, villager);
                String key = relation <= -20 ? "hostile" : relation >= 20 ? "friend"
                        : identity.years() < 18 ? "child" : trait;
                player.displayClientMessage(Component.translatable("dialogue.medievalrpg." + key, identity.name(), identity.years()), false);
            });
        }
    }

    public static boolean isSettlementResident(Villager villager) {
        return villager.getPersistentData().contains(NpcLife.VILLAGE);
    }

    public static java.util.Optional<NpcIdentity> identity(Villager villager) {
        return villager.getExistingData(ModAttachments.NPC_IDENTITY).orElseGet(java.util.Optional::empty);
    }
}
