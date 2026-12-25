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
import net.minecraft.world.entity.monster.ZombieVillager;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.entity.npc.VillagerProfession;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.event.entity.EntityEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingConversionEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.DialoguePackets;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.List;

public final class MedievalVillagers {
    private static final String LEGACY_IDENTITY = "medievalrpg:npc_identity";
    private static final ResourceLocation SCALE = ResourceLocation.parse("medievalrpg:npc_racial_scale");
    private static final List<String> PERSONALITIES = NpcSocial.PERSONALITIES;
    private final CharacterCatalog catalog;
    private final VillagerSkinSettings skins;

    public MedievalVillagers(CharacterCatalog catalog, VillagerSkinSettings skins) {
        this.catalog = catalog;
        this.skins = skins;
        DialoguePackets.setActionHandler(MedievalVillagers::act);
        DialoguePackets.setInteractHandler(NpcSocial::interact);
    }

    public boolean spawn(ServerLevel level, BlockPos pos, boolean child) {
        return spawn(level, pos, child, null, null, null, "", -1, VillagerProfession.NONE, null, null, null);
    }

    public boolean spawnResident(ServerLevel level, BlockPos pos, BlockPos center, BlockPos assignment, String role,
                                 BlockPos household, int residentIndex, VillagerProfession profession, int[] workArea,
                                 BlockPos workerBed, ResourceLocation race) {
        // Dos de cada cinco casas son un viudo o una viuda con su hijo; el resto, un matrimonio. Un niño nunca vive
        // solo: si el adulto de la casa no llegó a aparecer, el segundo habitante también es adulto.
        boolean child = household != null && residentIndex == 1 && NpcLife.foundingFamily(household) < 2
                && NpcPopulation.get(level).living.stream().anyMatch(other -> household.equals(other.household)
                && center.equals(other.village) && other.adult());
        return spawn(level, pos, child, center, assignment, household, role, residentIndex, profession, workArea, workerBed,
                race);
    }

    private boolean spawn(ServerLevel level, BlockPos pos, boolean child, BlockPos center, BlockPos assignment,
                          BlockPos household, String role, int residentIndex, VillagerProfession profession,
                          int[] workArea, BlockPos workerBed, ResourceLocation race) {
        Villager villager = EntityType.VILLAGER.create(level);
        if (villager == null) {
            return false;
        }
        villager.setPos(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5);
        var random = level.getRandom();
        var races = catalog.races().entrySet().stream().sorted(java.util.Map.Entry.comparingByKey()).toList();
        double draw = random.nextDouble() * races.stream().mapToDouble(entry -> entry.getValue().spawnWeight()).sum();
        var selected = races.getFirst();
        // A village is of a single race; only loose villagers (spawn eggs, the creative tab) are drawn by weight.
        var fixed = race == null ? null : races.stream().filter(entry -> entry.getKey().equals(race)).findFirst().orElse(null);
        if (fixed != null) {
            selected = fixed;
        } else {
            for (var entry : races) {
                draw -= entry.getValue().spawnWeight();
                if (draw < 0) {
                    selected = entry;
                    break;
                }
            }
        }
        boolean female = household == null ? random.nextBoolean()
                : (Math.floorMod(household.hashCode(), 2) == 0) == (residentIndex == 0);
        int years;
        if (household == null) {
            years = child ? 5 + random.nextInt(10)
                    : 18 + random.nextInt(Math.max(1, selected.getValue().lifeExpectancy() - 18));
        } else {
            years = child ? 5 + random.nextInt(7) : 30 + random.nextInt(12);
        }
        var identity = new NpcIdentity(NpcNames.firstName(female, random, NpcLife.namesIn(level, center)), selected.getKey(),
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

    /**
     * The king, not yet in the world: an adult of {@code identity}'s race, taller than any of its people, who belongs to
     * no village record, so he neither ages nor marries nor leaves his post.
     */
    public Villager createKing(ServerLevel level, NpcIdentity identity) {
        var king = EntityType.VILLAGER.create(level);
        if (king == null) return null;
        rpg.medievalrpg.king.King.mark(king);
        configure(king, identity);
        return king;
    }

    /** Somebody who comes to defend a village of {@code race}, not yet in the world. */
    Villager createDefender(ServerLevel level, ResourceLocation race) {
        var one = EntityType.VILLAGER.create(level);
        if (one == null) return null;
        var random = level.getRandom();
        boolean female = random.nextBoolean();
        configure(one, new NpcIdentity(NpcNames.firstName(female, random, java.util.Set.of()), race, PERSONALITIES.get(random.nextInt(PERSONALITIES.size())), female,
                20 + random.nextInt(15), skins.pick(female, false, random)));
        return one;
    }

    /** Someone to be king of {@code side}: a man of any race that fights for it, in the middle of his life. */
    public NpcIdentity royalIdentity(net.minecraft.util.RandomSource random, rpg.medievalrpg.player.character.Side side) {
        var races = catalog.races().entrySet().stream().filter(entry -> entry.getValue().allegiance().allows(side)).sorted(java.util.Map.Entry.comparingByKey()).toList();
        var race = races.get(random.nextInt(races.size()));
        return new NpcIdentity(NpcNames.firstName(false, random, java.util.Set.of()), race.getKey(),
                PERSONALITIES.get(random.nextInt(PERSONALITIES.size())), false, Math.max(30, race.getValue().lifeExpectancy() / 2),
                java.util.Optional.empty());
    }

    /** A newborn in the householder's house, apprentice of {@code trade} (empty for none). */
    boolean spawnChild(ServerLevel level, BlockPos bed, NpcPopulation.Resident householder, NpcPopulation.Resident mother,
                       NpcPopulation.Resident father, String trade) {
        var child = EntityType.VILLAGER.create(level);
        if (child == null) return false;
        var random = level.getRandom();
        boolean female = random.nextBoolean();
        // Each part of one or of the other, in their colours.
        var identity = NpcIdentity.born(NpcNames.firstName(female, random, NpcLife.namesIn(level, householder.village)),
                PERSONALITIES.get(random.nextInt(PERSONALITIES.size())), female, Genes.child(mother.identity.heritage(mother.id), father.identity.heritage(father.id), female, random));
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
            tag.putString(NpcLife.SURNAME, father.surname);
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
                    identity.years(), skins.pick(identity.female(), false, villager.getRandom()), identity.known(), identity.genes());
            configure(villager, grown);
            return grown;
        } else {
            configure(villager, identity);
            return identity;
        }
    }

    /** Any race with people of its own. */
    ResourceLocation anyRace(net.minecraft.util.RandomSource random) {
        var races = catalog.races().entrySet().stream().filter(entry -> entry.getValue().spawnWeight() > 0).map(java.util.Map.Entry::getKey).sorted().toList();
        return races.get(random.nextInt(races.size()));
    }

    /** The peoples that fight for {@code side} and how often each is met; those of one side alone, who found no villages, are as common as any. */
    java.util.Map<ResourceLocation, Double> peoples(rpg.medievalrpg.player.character.Side side) {
        var all = new java.util.TreeMap<ResourceLocation, Double>();
        catalog.races().forEach((race, found) -> {
            if (found.allegiance().allows(side)) all.put(race, found.spawnWeight() > 0 ? (double) found.spawnWeight() : 12.0);
        });
        return all;
    }

    void configure(Villager villager, NpcIdentity identity) {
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
            // The king stands as tall among his people whatever his looks say.
            double size = rpg.medievalrpg.king.King.is(villager) ? race.standingScale() * rpg.medievalrpg.king.King.STATURE
                    : stature(villager, identity, race) * (identity.years() < 18 ? 0.55 : 1);
            var current = scale.getModifier(SCALE);
            if (current != null && current.amount() == size - 1) return;
            scale.removeModifier(SCALE);
            scale.addPermanentModifier(new AttributeModifier(SCALE, size - 1, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
            villager.refreshDimensions();
        }
    }

    /** The size of an adult: with parts of several races, something between all of them. */
    private double stature(Villager villager, NpcIdentity identity, CharacterCatalog.Race race) {
        var genes = identity.genes().orElse(null);
        if (genes == null) return race.scale(CharacterAppearance.villager(villager.getUUID(), identity.female()).height());
        double sum = 0;
        for (int part = 0; part < Genes.PARTS; part++) {
            var strain = genes.part(part);
            sum += catalog.races().getOrDefault(strain.race(), race).scale(strain.look().height());
        }
        return sum / Genes.PARTS;
    }

    /**
     * Only the mod's people come into the world: a plain villager is turned away wherever it comes from (a structure, a
     * spawn egg, a command, a cure, a birth). Those already saved in a world stay.
     */
    public void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || !(event.getEntity() instanceof Villager villager)) {
            return;
        }
        if (identity(villager).isPresent()) {
            // Saved when its race had another size.
            updateScale(villager, identity(villager).get());
            return;
        }
        if (!villager.getPersistentData().contains(LEGACY_IDENTITY, 10)) {
            if (!event.loadedFromDisk()) event.setCanceled(true);
            return;
        }
        var old = villager.getPersistentData().getCompound(LEGACY_IDENTITY);
        var race = ResourceLocation.tryParse(old.getString("race"));
        if (race != null && catalog.races().containsKey(race)) {
            String name = old.getString("name");
            configure(villager, new NpcIdentity(name, race, old.getString("personality"), NpcNames.isFemaleName(name),
                    25, java.util.Optional.empty()));
            villager.getPersistentData().remove(LEGACY_IDENTITY);
        }
    }

    /** A zombie villager cannot be cured, so it does not take the golden apple. */
    public void onCure(PlayerInteractEvent.EntityInteract event) {
        if (event.getTarget() instanceof ZombieVillager && event.getItemStack().is(Items.GOLDEN_APPLE)) {
            event.setCancellationResult(InteractionResult.FAIL);
            event.setCanceled(true);
        }
    }

    /** One whose cure had already begun stays a zombie instead of vanishing. */
    public void onConversion(LivingConversionEvent.Pre event) {
        if (event.getOutcome() == EntityType.VILLAGER) {
            event.setConversionTimer(Integer.MAX_VALUE);
            event.setCanceled(true);
        }
    }

    public void onSize(EntityEvent.Size event) {
        if (event.getEntity() instanceof Villager villager && event.getPose() == Pose.STANDING && identity(villager).isPresent()) {
            var size = EntityDimensions.scalable(0.60F, 1.80F).withEyeHeight(1.62F).scale(villager.getScale());
            // In the village of a player those of the tall peoples stoop to go through a door like any other.
            event.setNewSize(size.height() > 1.95F && Townsfolk.theirs(villager) ? EntityDimensions.scalable(Math.min(size.width(), 0.9F), 1.95F).withEyeHeight(1.7F) : size);
        }
    }

    /** A guard on a robot is hard to reach: talking to the robot is talking to them. */
    private static net.minecraft.world.entity.Entity clicked(net.minecraft.world.entity.Entity target) {
        return target instanceof rpg.medievalrpg.robot.SteamRobot robot && robot.guard() != null ? robot.guard() : target;
    }

    public void onTalk(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() == InteractionHand.MAIN_HAND && event.getEntity() instanceof ServerPlayer server && event.getTarget() instanceof rpg.medievalrpg.stronghold.Renegade soldier
                && rpg.medievalrpg.stronghold.Audience.talk(server, soldier)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (event.getHand() != InteractionHand.MAIN_HAND || !(event.getEntity() instanceof ServerPlayer player)
                || !(clicked(event.getTarget()) instanceof AbstractVillager target)) {
            return;
        }
        if (target instanceof Villager villager && rpg.medievalrpg.king.King.is(villager)) {
            // Whatever is in the hand: nobody names, feeds or trades with the king.
            if (!rpg.medievalrpg.story.Story.audience(player, villager)) rpg.medievalrpg.king.RoyalQuests.open(player, villager);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (target instanceof Villager villager && !player.isCreative() && rpg.medievalrpg.player.character.Sides.enemies(player, villager)) {
            // There is a war between them: neither trade nor talk.
            boolean guard = NpcLaw.guard(villager);
            player.displayClientMessage(Component.translatable("siege.medievalrpg.enemy." + (guard ? "guard" : rpg.medievalrpg.player.character.Sides.evil(player) ? "good" : "evil"),
                    villager.getDisplayName()).withStyle(net.minecraft.ChatFormatting.RED), true);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (target instanceof Villager villager && Townsfolk.guest(villager)) {
            talk(player, villager);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (target instanceof Villager villager && player.getMainHandItem().is(rpg.medievalrpg.family.FamilyItems.ring())) {
            if (Families.answer(player, Families.propose(player, villager))) player.getMainHandItem().consume(1, player);
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (target instanceof Villager villager && Kinfolk.touch(player, villager)) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (target instanceof Villager villager && player.isShiftKeyDown()
                && (NpcWork.offerMaterial(player, villager) || NpcLife.offerBread(player, villager))) {
            event.setCancellationResult(InteractionResult.SUCCESS);
            event.setCanceled(true);
            return;
        }
        if (!player.getMainHandItem().isEmpty()) return;
        if (target instanceof Villager villager && villager.getPersistentData().getString(NpcLife.ROLE).equals("barracks")) {
            var guard = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
            if (guard != null && guard.alive && NpcLaw.surrender(player.serverLevel(), player, guard.village)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
        }
        if (target instanceof Villager villager) {
            if (player.isShiftKeyDown() && NpcLife.showFamily(player, villager)) {
                event.setCancellationResult(InteractionResult.SUCCESS);
                event.setCanceled(true);
                return;
            }
            NpcLife.changeRelation(player.serverLevel(), villager, player, 1, 1_200);
        }
        talk(player, target);
        event.setCancellationResult(InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /**
     * Abre la conversación con cualquier aldeano: los del mod con su nombre, edad y carácter; los vanilla y el
     * comerciante ambulante con un género y un carácter sorteados a partir de su UUID. Desde ahí se comercia, se
     * piden misiones o se ve la familia, según lo que ofrezca.
     */
    private static void talk(ServerPlayer player, AbstractVillager target) {
        var uuid = target.getUUID();
        long seed = uuid.getMostSignificantBits() ^ uuid.getLeastSignificantBits();
        var identity = target instanceof Villager villager ? identity(villager) : java.util.Optional.<NpcIdentity>empty();
        boolean female = Math.floorMod(seed >>> 7, 2) == 0;
        String name = target.hasCustomName() ? target.getCustomName().getString()
                : target instanceof Villager ? NpcNames.stableFirstName(female, seed) : "";
        int years = -1;
        String trait = NpcSocial.personality(uuid, identity);
        if (identity.isPresent()) {
            var resident = NpcPopulation.get(player.serverLevel()).residents.get(uuid);
            name = identity.get().name() + (resident != null && !resident.surname.isEmpty() ? " " + resident.surname : "");
            female = identity.get().female();
            years = identity.get().years();
        }
        boolean kin = target instanceof Villager villager && Kinfolk.lines(player, villager) != null;
        if (years < 0 && target instanceof Villager villager && villager.isBaby()) years = 8;
        int actions = 0;
        if (target instanceof Villager) actions |= DialoguePackets.SOCIAL;
        if (target instanceof Villager villager
                && (kin || NpcPopulation.get(player.serverLevel()).residents.containsKey(villager.getUUID()))) {
            actions |= DialoguePackets.FAMILY;
        }
        if (NpcTrade.available(player, target)) actions |= DialoguePackets.TRADE;
        if (target instanceof Villager villager && NpcLife.instructor(villager)
                && rpg.medievalrpg.Medievalrpg.quests() != null
                && !NpcSocial.refusesToTeach(NpcSocial.friendship(player, villager))) {
            actions |= DialoguePackets.QUESTS;
        }
        if (target instanceof Villager villager && NpcErrands.concerns(player, villager)) {
            actions |= DialoguePackets.ERRANDS;
        }
        if (target instanceof Villager villager && NpcGuilds.capitalMaster(player.serverLevel(), villager)) actions |= DialoguePackets.ROYAL_PASS;
        if (kin && years >= 18) actions |= Kinfolk.goesAlong(player, (Villager) target) ? DialoguePackets.STAY : DialoguePackets.FOLLOW;
        var state = NpcSocial.state(player, target, trait, years >= 0 && years < 18);
        if (target instanceof Villager villager) {
            actions |= rpg.medievalrpg.hold.Strangers.offers(player, villager);
            var lines = rpg.medievalrpg.hold.Strangers.lines(villager);
            if (lines != null) state = new DialoguePackets.State(lines, state.personality(), state.mood(), state.friendship());
        }
        NpcSocial.startConversation(target, player);
        rpg.medievalrpg.manual.Manual.done(player, rpg.medievalrpg.manual.FirstStep.TALK);
        PacketDistributor.sendToPlayer(player, new DialoguePackets.Open(target.getId(), name, years,
                NpcVoice.of(uuid, female).ordinal(),
                identity.map(found -> found.race().getPath()).filter(NpcVoice::knownRace).orElse("human"), actions, state));
    }

    private static void act(ServerPlayer player, AbstractVillager target, int action) {
        NpcSocial.endConversation(target, player);
        switch (action) {
            case DialoguePackets.FAMILY -> {
                if (target instanceof Villager villager && Kinfolk.lines(player, villager) != null) Families.open(player, true);
                else if (target instanceof Villager villager) NpcLife.showFamily(player, villager);
            }
            case DialoguePackets.FOLLOW, DialoguePackets.STAY -> {
                if (target instanceof Villager villager && Kinfolk.lines(player, villager) != null) {
                    var member = Families.get(player.server).member(villager.getUUID());
                    Families.answer(player, action == DialoguePackets.FOLLOW ? Families.follow(player, member) : Families.stay(player, member));
                }
            }
            case DialoguePackets.TRADE -> NpcTrade.open(player, target);
            case DialoguePackets.SETTLE, DialoguePackets.ESCORT -> {
                if (target instanceof Villager villager) rpg.medievalrpg.hold.Strangers.answer(player, villager, action);
            }
            case DialoguePackets.ROYAL_PASS -> {
                if (target instanceof Villager villager && NpcGuilds.capitalMaster(player.serverLevel(), villager)) {
                    rpg.medievalrpg.king.RoyalQuests.open(player, villager);
                }
            }
            case DialoguePackets.ERRANDS -> {
                if (target instanceof Villager villager) NpcErrands.open(player, villager);
            }
            case DialoguePackets.QUESTS -> {
                if (target instanceof Villager villager && NpcLife.instructor(villager)
                        && rpg.medievalrpg.Medievalrpg.quests() != null
                        && !NpcSocial.refusesToTeach(NpcSocial.friendship(player, villager))) {
                    rpg.medievalrpg.Medievalrpg.quests().open(player, new rpg.medievalrpg.player.skill.ClassQuests.Giver(
                            java.util.Optional.of(villager), java.util.Optional.empty()),
                            identity(villager).map(NpcIdentity::name).orElse(""));
                }
            }
            default -> {
            }
        }
    }

    public static boolean isSettlementResident(Villager villager) {
        return villager.getPersistentData().contains(NpcLife.VILLAGE);
    }

    public static java.util.Optional<NpcIdentity> identity(Villager villager) {
        return villager.getExistingData(ModAttachments.NPC_IDENTITY).orElseGet(java.util.Optional::empty);
    }
}
