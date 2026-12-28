package rpg.medievalrpg;

import com.mojang.logging.LogUtils;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import rpg.medievalrpg.npc.NpcLife;
import rpg.medievalrpg.npc.NpcGuards;
import rpg.medievalrpg.npc.NpcLifeSettings;
import rpg.medievalrpg.networking.FamilySnapshot;
import net.neoforged.fml.loading.FMLPaths;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import org.slf4j.Logger;
import rpg.medievalrpg.command.RpgCommands;
import rpg.medievalrpg.config.ServerSettings;
import rpg.medievalrpg.config.ProgressionSettings;
import rpg.medievalrpg.networking.ProfileSnapshot;
import rpg.medievalrpg.networking.CharacterPackets;
import rpg.medievalrpg.networking.RebirthPackets;
import rpg.medievalrpg.networking.PouchPackets;
import rpg.medievalrpg.networking.TradePackets;
import rpg.medievalrpg.config.TradeSettings;
import rpg.medievalrpg.npc.NpcTrade;
import rpg.medievalrpg.registry.ModItems;
import rpg.medievalrpg.registry.ModComponents;
import rpg.medievalrpg.networking.CharacterOnboarding;
import rpg.medievalrpg.networking.ProgressionPackets;
import rpg.medievalrpg.player.PlayerProfiles;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.progression.ProgressionService;
import rpg.medievalrpg.player.training.TrainingService;
import rpg.medievalrpg.npc.VillagerSkinSettings;
import rpg.medievalrpg.npc.MedievalVillagers;
import rpg.medievalrpg.village.StarterSettlement;
import rpg.medievalrpg.registry.ExampleContent;
import rpg.medievalrpg.registry.ModAttachments;

@Mod(Medievalrpg.MODID)
public final class Medievalrpg {
    public static final String MODID = "medievalrpg";
    private static TrainingService training;
    private static ProgressionService progression;
    private static rpg.medievalrpg.player.progression.XpRewards xpRewards;
    private static rpg.medievalrpg.player.progression.VitalsService vitals;
    private static rpg.medievalrpg.player.skill.SkillService skills;
    private static rpg.medievalrpg.player.skill.ClassQuests quests;
    private static rpg.medievalrpg.king.RoyalQuests royal;
    private static rpg.medievalrpg.king.King king;
    private static MedievalVillagers villagers;
    private static final Logger LOGGER = LogUtils.getLogger();

    public Medievalrpg(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.SERVER, NpcLifeSettings.SPEC);
        var configDirectory = FMLPaths.CONFIGDIR.get().resolve("medieval_rpg");
        var settings = new ServerSettings(configDirectory.resolve("settings.json"));
        var progressionSettings = new ProgressionSettings(configDirectory.resolve("progression.json"));
        var tradeSettings = new TradeSettings(configDirectory.resolve("trade.json"));
        var xpSettings = new rpg.medievalrpg.config.XpSettings(configDirectory.resolve("xp_sources.json"));
        var professionSettings = new rpg.medievalrpg.config.ProfessionSettings(configDirectory.resolve("professions.json"));
        NpcTrade.setCatalog(tradeSettings::catalog);
        var errandSettings = new rpg.medievalrpg.config.ErrandSettings(configDirectory.resolve("errands.json"));
        rpg.medievalrpg.npc.NpcErrands.setCatalog(errandSettings::catalog);
        var guildSettings = new rpg.medievalrpg.config.GuildSettings(configDirectory.resolve("guilds.json"));
        rpg.medievalrpg.npc.NpcGuilds.setCatalog(guildSettings::catalog);
        var catalog = CharacterCatalog.loadBuiltIn();
        training = new TrainingService(catalog, professionSettings::catalog);
        var progression = new ProgressionService(progressionSettings, catalog);
        Medievalrpg.progression = progression;
        xpRewards = new rpg.medievalrpg.player.progression.XpRewards(progression, xpSettings::sources);
        vitals = new rpg.medievalrpg.player.progression.VitalsService(progression);
        skills = new rpg.medievalrpg.player.skill.SkillService(progression, vitals);
        quests = new rpg.medievalrpg.player.skill.ClassQuests(progression, skills);
        royal = new rpg.medievalrpg.king.RoyalQuests(progression, skills);
        var profiles = new PlayerProfiles(settings, progression);

        var onboarding = new CharacterOnboarding(catalog, progression);
        modBus.addListener(onboarding::registerPackets);
        modBus.addListener(onboarding::registerTask);
        ExampleContent.register(modBus);
        ModComponents.register(modBus);
        rpg.medievalrpg.registry.ModBlocks.register(modBus);
        var skinSettings = new VillagerSkinSettings(configDirectory.resolve("villager_skins.json"));
        rpg.medievalrpg.npc.NpcNames.setOverride(configDirectory.resolve("villager_names.json"));
        rpg.medievalrpg.village.VillageNames.setOverride(configDirectory.resolve("village_names.json"));
        var villagers = new MedievalVillagers(catalog, skinSettings);
        Medievalrpg.villagers = villagers;
        ModItems.register(modBus, villagers);
        rpg.medievalrpg.stronghold.Strongholds.register(modBus);
        rpg.medievalrpg.robot.Robots.register(modBus);
        rpg.medievalrpg.gadget.Gadgets.register(modBus);
        rpg.medievalrpg.accessory.Trinkets.register(modBus);
        rpg.medievalrpg.arsenal.Arsenal.register(modBus);
        rpg.medievalrpg.mount.Mounts.register(modBus);
        rpg.medievalrpg.dragon.Dragons.register(modBus);
        rpg.medievalrpg.sea.SeaThings.register(modBus, NeoForge.EVENT_BUS);
        rpg.medievalrpg.caravan.CaravanThings.register(modBus);
        rpg.medievalrpg.hold.HoldThings.register(modBus, NeoForge.EVENT_BUS);
        rpg.medievalrpg.story.StoryThings.register(modBus, NeoForge.EVENT_BUS);
        rpg.medievalrpg.hunter.HunterItems.register(modBus);
        rpg.medievalrpg.rune.RuneItems.register(modBus);
        rpg.medievalrpg.special.Specials.register(modBus);
        rpg.medievalrpg.king.RegaliaItems.register(modBus);
        rpg.medievalrpg.registry.ModCreativeTab.register(modBus);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> RebirthPackets.register(event, progression));
        ModAttachments.register(modBus);
        modBus.addListener(ProfileSnapshot::register);
        modBus.addListener((RegisterPayloadHandlersEvent event) -> ProgressionPackets.register(event, progression));

        modBus.addListener(CharacterPackets::register);
        modBus.addListener(PouchPackets::register);
        modBus.addListener(rpg.medievalrpg.accessory.Accessories::onCommonSetup);
        modBus.addListener(TradePackets::register);
        modBus.addListener(rpg.medievalrpg.networking.VitalsPackets::register);
        modBus.addListener(rpg.medievalrpg.arsenal.Strikes::register);
        modBus.addListener(rpg.medievalrpg.networking.MapPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.BreedPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.WarPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.FestivalPackets::register);
        rpg.medievalrpg.npc.FestivalGoods.register(modBus);
        rpg.medievalrpg.family.FamilyItems.register(modBus);
        modBus.addListener(rpg.medievalrpg.networking.KinPackets::register);
        rpg.medievalrpg.sound.ModSounds.register(modBus);
        modBus.addListener((net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event) -> rpg.medievalrpg.sound.Moods.register(event));
        modBus.addListener(rpg.medievalrpg.networking.PartyPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.SkillPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.RoyalPackets::register);
        modBus.addListener(FamilySnapshot::register);
        modBus.addListener(rpg.medievalrpg.networking.DialoguePackets::register);
        modBus.addListener(rpg.medievalrpg.networking.ErrandPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.LockPackets::register);
        modBus.addListener(rpg.medievalrpg.networking.StoryPackets::register);

        var gameBus = NeoForge.EVENT_BUS;
        rpg.medievalrpg.item.Unusable.register(gameBus);
        rpg.medievalrpg.manual.Manual.register(gameBus);
        gameBus.addListener((ServerAboutToStartEvent event) -> {
            settings.loadAtStartup();
            skinSettings.reload();
            progressionSettings.loadAtStartup();
            tradeSettings.loadAtStartup();
            errandSettings.loadAtStartup();
            guildSettings.loadAtStartup();
            xpSettings.loadAtStartup();
            professionSettings.loadAtStartup();
            LOGGER.info("Medieval RPG foundations initialized");
        });
        gameBus.addListener(new RpgCommands(settings, profiles, progression, catalog, skinSettings)::register);
        var settlement = new StarterSettlement(villagers);
        gameBus.addListener(rpg.medievalrpg.networking.RaceLooks::onStartTracking);
        gameBus.addListener(rpg.medievalrpg.player.wardrobe.Wardrobe::onEquipmentChange);
        gameBus.addListener(settlement::onServerStarted);
        gameBus.addListener(settlement::onTick);
        gameBus.addListener(settlement::onStopping);
        var worldVillages = new rpg.medievalrpg.village.WorldVillages(villagers);
        gameBus.addListener(worldVillages::onTick);
        gameBus.addListener(worldVillages::onStopping);
        var capital = new rpg.medievalrpg.village.Capital(villagers);
        gameBus.addListener(capital::onTick);
        gameBus.addListener(capital::onStopping);
        var tower = new rpg.medievalrpg.village.CapitalTower();
        gameBus.addListener(tower::onPlayerTick);
        gameBus.addListener(tower::onLogout);
        gameBus.addListener(tower::onBreak);
        gameBus.addListener(tower::onPlace);
        gameBus.addListener(tower::onExplosion);
        gameBus.addListener(tower::onUse);
        var arrival = new rpg.medievalrpg.stronghold.StrongholdArrival();
        gameBus.addListener(arrival::onPlayerTick);
        gameBus.addListener(arrival::onLogout);
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> rpg.medievalrpg.stronghold.StrongholdStructure.forget());
        var dark = new rpg.medievalrpg.village.DarkCapital(villagers);
        gameBus.addListener(dark::onTick);
        gameBus.addListener(dark::onStopping);
        king = new rpg.medievalrpg.king.King(villagers);
        gameBus.addListener(king::onServerTick);
        gameBus.addListener(king::onJoin);
        gameBus.addListener(king::onTick);
        gameBus.addListener(king::onMount);
        gameBus.addListener(EventPriority.HIGHEST, king::onIncomingDamage);
        gameBus.addListener(EventPriority.LOWEST, king::onDamage);
        gameBus.addListener(king::onLogout);
        gameBus.addListener(king::onStopping);
        var welcome = new rpg.medievalrpg.village.VillageWelcome();
        gameBus.addListener(welcome::onPlayerTick);
        gameBus.addListener(welcome::onLogin);
        gameBus.addListener(welcome::onRespawn);
        gameBus.addListener(welcome::onDimensionChanged);
        gameBus.addListener(welcome::onLogout);
        gameBus.addListener(onboarding::onTick);
        gameBus.addListener(onboarding::onStopping);
        gameBus.addListener(EventPriority.LOWEST, settlement::protectPlaza);
        gameBus.addListener(EventPriority.HIGHEST, rpg.medievalrpg.npc.Siege::onJoin);
        gameBus.addListener(EventPriority.HIGHEST, rpg.medievalrpg.npc.Conquest::onJoin);
        gameBus.addListener(rpg.medievalrpg.npc.Siege::onTick);
        gameBus.addListener(rpg.medievalrpg.npc.Conquest::onTick);
        gameBus.addListener(EventPriority.HIGHEST, rpg.medievalrpg.npc.War::onJoin);
        gameBus.addListener(rpg.medievalrpg.npc.War::onTarget);
        gameBus.addListener(rpg.medievalrpg.npc.War::onTick);
        gameBus.addListener(rpg.medievalrpg.npc.Festival::onTick);
        rpg.medievalrpg.npc.FestivalGames.register(gameBus);
        rpg.medievalrpg.sound.Moods.register(gameBus);
        gameBus.addListener(rpg.medievalrpg.npc.War::onStopped);
        gameBus.addListener(EventPriority.HIGHEST, rpg.medievalrpg.party.Parties::onIncomingDamage);
        gameBus.addListener(rpg.medievalrpg.party.Parties::onTick);
        gameBus.addListener(rpg.medievalrpg.party.Parties::onLogout);
        gameBus.addListener(rpg.medievalrpg.party.Parties::onStopped);
        gameBus.addListener(rpg.medievalrpg.npc.Siege::onStopped);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.npc.Siege::onDeath);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.npc.Conquest::onDeath);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.player.character.Betrayal::onDeath);
        gameBus.addListener(EventPriority.HIGHEST, rpg.medievalrpg.npc.Families::onJoin);
        gameBus.addListener(rpg.medievalrpg.npc.Families::onTick);
        gameBus.addListener(rpg.medievalrpg.npc.Families::onStopped);
        gameBus.addListener(rpg.medievalrpg.npc.Kinfolk::onTick);
        gameBus.addListener(EventPriority.HIGH, rpg.medievalrpg.npc.Kinfolk::onIncomingDamage);
        gameBus.addListener(EventPriority.HIGH, rpg.medievalrpg.npc.Kinfolk::onDeath);
        gameBus.addListener(EventPriority.LOW, rpg.medievalrpg.npc.Kinfolk::onDrops);
        gameBus.addListener(villagers::onJoin);
        gameBus.addListener(villagers::onCure);
        gameBus.addListener(villagers::onConversion);
        var life = new NpcLife(villagers, catalog);
        gameBus.addListener(EventPriority.LOW, life::onJoin);
        gameBus.addListener(life::onTick);
        gameBus.addListener(life::onVillagerTick);
        gameBus.addListener(rpg.medievalrpg.npc.NpcSocial::onConversationTick);
        gameBus.addListener(NpcGuards::onTick);
        gameBus.addListener(NpcGuards::onJoin);
        gameBus.addListener(NpcGuards::onIncomingDamage);
        gameBus.addListener(NpcGuards::onDamage);
        gameBus.addListener(EventPriority.LOWEST, NpcGuards::onDeath);
        gameBus.addListener(EventPriority.HIGH, rpg.medievalrpg.npc.VillageLocks::onUse);
        gameBus.addListener(EventPriority.HIGH, rpg.medievalrpg.npc.VillageLocks::onBreak);
        gameBus.addListener(rpg.medievalrpg.npc.VillageLocks::onExplosion);
        gameBus.addListener(rpg.medievalrpg.npc.VillageLocks::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.npc.VillageLocks::onLogout);
        gameBus.addListener(rpg.medievalrpg.npc.VillageLocks::onStopped);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.npc.NpcLaw::onPlace);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.npc.NpcLaw::onBreak);
        gameBus.addListener(EventPriority.LOWEST, life::onDeath);
        gameBus.addListener(life::onDamage);
        gameBus.addListener(villagers::onTalk);
        gameBus.addListener(villagers::onSize);
        gameBus.addListener(profiles::onLogin);
        gameBus.addListener(profiles::onRespawn);
        gameBus.addListener(profiles::onDimensionChanged);
        gameBus.addListener(progression::onPlayerTick);
        var attributeEffects = new rpg.medievalrpg.player.progression.AttributeEffects(progression);
        gameBus.addListener(attributeEffects::onIncomingDamage);
        gameBus.addListener(attributeEffects::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedGifts::onIncomingDamage);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedGifts::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedGifts::onVisibility);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedGifts::onDamaged);
        gameBus.addListener(rpg.medievalrpg.player.character.RabbitLeap::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedPowers::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.player.character.RabbitLeap::onLogout);
        gameBus.addListener(EventPriority.HIGHEST, rpg.medievalrpg.player.character.RacePowers::onIncomingDamage);
        gameBus.addListener(rpg.medievalrpg.player.character.RacePowers::onFall);
        gameBus.addListener(rpg.medievalrpg.player.character.RacePowers::onStopped);
        gameBus.addListener(rpg.medievalrpg.player.character.Props::onJoin);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedGifts::onJoin);
        gameBus.addListener(rpg.medievalrpg.player.character.BreedGifts::onTarget);
        gameBus.addListener(EventPriority.LOW, rpg.medievalrpg.player.character.BreedGifts::onDrops);
        gameBus.addListener(vitals::onPlayerTick);
        gameBus.addListener(skills::onPlayerTick);
        gameBus.addListener(skills::onIncomingDamage);
        gameBus.addListener(quests::onPlayerTick);
        gameBus.addListener(EventPriority.LOWEST, quests::onKill);
        gameBus.addListener(EventPriority.LOWEST, royal::onKill);
        gameBus.addListener(rpg.medievalrpg.npc.NpcErrands::onServerTick);
        gameBus.addListener(rpg.medievalrpg.npc.NpcLogistics::onServerTick);
        gameBus.addListener(rpg.medievalrpg.npc.NpcCaravans::onServerTick);
        gameBus.addListener((net.neoforged.neoforge.event.server.ServerStoppedEvent event) -> rpg.medievalrpg.npc.CaravanRoads.forget());
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.npc.NpcErrands::onKill);
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                vitals.synchronize(player, true);
                skills.applyPassives(player);
                skills.synchronize(player);
                rpg.medievalrpg.king.RoyalQuests.synchronize(player);
                rpg.medievalrpg.networking.MapPackets.synchronize(player);
                rpg.medievalrpg.networking.CharacterOnboarding.onLogin(player);
                rpg.medievalrpg.player.character.BreedPowers.onLogin(player);
                rpg.medievalrpg.manual.Manual.onLogin(player);
                rpg.medievalrpg.player.Milestones.onLogin(player);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                vitals.synchronize(player, true);
                skills.applyPassives(player);
                skills.synchronize(player);
                rpg.medievalrpg.king.RoyalQuests.synchronize(player);
                rpg.medievalrpg.networking.MapPackets.synchronize(player);
            }
        });
        gameBus.addListener((net.neoforged.neoforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) -> {
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) {
                vitals.synchronize(player, true);
                skills.applyPassives(player);
                skills.synchronize(player);
                rpg.medievalrpg.king.RoyalQuests.synchronize(player);
                rpg.medievalrpg.networking.MapPackets.synchronize(player);
            }
        });
        gameBus.addListener(EventPriority.LOWEST, xpRewards::onMonsterDeath);
        gameBus.addListener(EventPriority.LOWEST, xpRewards::onItemFished);
        gameBus.addListener(EventPriority.LOWEST, training::onPlace);
        gameBus.addListener(EventPriority.LOWEST, training::onKill);
        gameBus.addListener(EventPriority.LOWEST, training::onCrafted);
        gameBus.addListener(EventPriority.LOWEST, training::onSmelted);
        gameBus.addListener(EventPriority.LOWEST, training::onShieldBlock);
        gameBus.addListener(rpg.medievalrpg.player.training.ProfessionPerks::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.player.training.ProfessionPerks::onIncomingDamage);
        gameBus.addListener(rpg.medievalrpg.player.training.ProfessionPerks::onShieldBlock);
        gameBus.addListener(EventPriority.LOW, rpg.medievalrpg.player.training.ProfessionPerks::onBlockDrops);
        gameBus.addListener(EventPriority.LOW, rpg.medievalrpg.player.training.ProfessionPerks::onLivingDrops);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.player.training.ProfessionPerks::onCrafted);
        gameBus.addListener(EventPriority.LOWEST, rpg.medievalrpg.player.training.ProfessionPerks::onSmelted);
        gameBus.addListener(rpg.medievalrpg.item.WeaponEffects::onIncomingDamage);
        gameBus.addListener(rpg.medievalrpg.accessory.Accessories::onPlayerTick);
        gameBus.addListener(rpg.medievalrpg.economy.Wallet::onPickup);
    }
    public static TrainingService training() {
        return training;
    }

    public static MedievalVillagers villagers() {
        return villagers;
    }

    public static ProgressionService progression() {
        return progression;
    }

    public static rpg.medievalrpg.player.progression.VitalsService vitals() {
        return vitals;
    }

    public static rpg.medievalrpg.player.skill.SkillService skills() {
        return skills;
    }

    public static rpg.medievalrpg.player.skill.ClassQuests quests() {
        return quests;
    }

    public static rpg.medievalrpg.king.King king() {
        return king;
    }

    public static rpg.medievalrpg.king.RoyalQuests royal() {
        return royal;
    }

    public static rpg.medievalrpg.player.progression.XpRewards xpRewards() {
        return xpRewards;
    }

    public static void logCharacterLoadFailure(Throwable failure) {
        LOGGER.error("Unable to load Medieval RPG identity before joining", failure);
    }
}
