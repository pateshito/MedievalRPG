package rpg.medievalrpg.command;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import rpg.medievalrpg.config.ServerSettings;
import rpg.medievalrpg.networking.ProfileSnapshot;
import rpg.medievalrpg.player.PlayerProfile;
import rpg.medievalrpg.player.PlayerProfiles;
import rpg.medievalrpg.player.progression.ProgressionService;

import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.npc.VillagerSkinSettings;
import rpg.medievalrpg.registry.ModAttachments;
import rpg.medievalrpg.story.Ending;
import rpg.medievalrpg.story.Story;
import rpg.medievalrpg.story.StoryStep;

import java.time.Instant;
import net.minecraft.core.BlockPos;
import rpg.medievalrpg.village.StarterSiteSurvey;
import rpg.medievalrpg.village.StarterVillagePlan;
import rpg.medievalrpg.village.StarterPlaza;
import java.util.Set;

import static net.minecraft.commands.Commands.literal;
import static net.minecraft.commands.Commands.argument;

public final class RpgCommands {
    private final ServerSettings settings;
    private final PlayerProfiles profiles;

    private final ProgressionService progression;
    private final CharacterCatalog catalog;
    private final VillagerSkinSettings villagerSkins;

    public RpgCommands(ServerSettings settings, PlayerProfiles profiles, ProgressionService progression, CharacterCatalog catalog, VillagerSkinSettings villagerSkins) {
        this.settings = settings;
        this.profiles = profiles;
        this.progression = progression;
        this.catalog = catalog;
        this.villagerSkins = villagerSkins;
    }

    public void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(literal("rpg")
                .then(literal("story").requires(source -> source.hasPermission(2)).then(argument("step", com.mojang.brigadier.arguments.StringArgumentType.word())
                        .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggest(java.util.Arrays.stream(StoryStep.values()).map(StoryStep::getSerializedName), builder))
                        .executes(context -> story(context, Ending.NAME))
                        .then(literal("name").executes(context -> story(context, Ending.NAME)))
                        .then(literal("burn").executes(context -> story(context, Ending.BURN)))
                        .then(literal("chair").executes(context -> story(context, Ending.CHAIR)))))
                .then(rpg.medievalrpg.sea.SeaCommands.tree())
                .then(rpg.medievalrpg.hold.HoldCommands.tree())
                .then(literal("dragons").requires(source -> source.hasPermission(2)).then(shows(literal("show"))).then(literal("stage").then(argument("stage", IntegerArgumentType.integer(0, 4)).executes(RpgCommands::age))).then(literal("list").executes(context -> {
                    var lairs = rpg.medievalrpg.dragon.Lairs.describe(context.getSource().getServer().overworld());
                    if (lairs.isEmpty()) context.getSource().sendFailure(Component.translatable("command.medievalrpg.dragons.none"));
                    for (var line : lairs) context.getSource().sendSuccess(() -> Component.literal(line), false);
                    return lairs.size();
                })).then(literal("raid").executes(context -> raid(context, 10)).then(argument("seconds", IntegerArgumentType.integer(1, 3600)).executes(context -> raid(context, IntegerArgumentType.getInteger(context, "seconds"))))))
                .then(literal("player").then(literal("info").executes(context -> {
                    var source = context.getSource();
                    var firstLogin = profiles.synchronize(source.getPlayerOrException());
                    if (firstLogin.isEmpty()) {
                        source.sendFailure(Component.translatable("command.medievalrpg.profile.unavailable"));
                        return 0;
                    }
                    String date = Instant.ofEpochMilli(firstLogin.getAsLong()).toString();
                    source.sendSuccess(() -> Component.translatable("command.medievalrpg.profile.info", date), false);
                    return 1;
                })).then(literal("vitals").executes(context -> {
                    var player = context.getSource().getPlayerOrException();
                    var service = rpg.medievalrpg.Medievalrpg.vitals();
                    var stats = progression.stats(player);
                    var current = service.current(player);
                    context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.vitals.info",
                            String.format(java.util.Locale.ROOT, "%.1f", current.mana()), String.format(java.util.Locale.ROOT, "%.0f", stats.mana()),
                            String.format(java.util.Locale.ROOT, "%.1f", current.stamina()), String.format(java.util.Locale.ROOT, "%.0f", stats.stamina()),
                            String.format(java.util.Locale.ROOT, "%.2f", stats.manaRegen()),
                            String.format(java.util.Locale.ROOT, "%.2f", stats.staminaRegen())), false);
                    return 1;
                })).then(literal("drain").requires(source -> source.hasPermission(2))
                        .then(argument("player", EntityArgument.player()).executes(context -> {
                            var player = EntityArgument.getPlayer(context, "player");
                            rpg.medievalrpg.Medievalrpg.vitals().drain(player);
                            context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.vitals.drained",
                                    player.getDisplayName()), true);
                            return 1;
                        }))).then(literal("addxp").requires(source -> source.hasPermission(2))
                        .then(argument("player", EntityArgument.player())
                                .then(argument("amount", IntegerArgumentType.integer(1, 1_000_000))
                                        .executes(context -> {
                                            var player = EntityArgument.getPlayer(context, "player");
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            if (!progression.awardXp(player, amount)) {
                                                context.getSource().sendFailure(Component.translatable("command.medievalrpg.addxp.unavailable"));
                                                return 0;
                                            }
                                            context.getSource().sendSuccess(() -> Component.translatable(
                                                    "command.medievalrpg.addxp.success", amount, player.getDisplayName()), true);
                                            return 1;
                                        })))))
                .then(literal("party")
                        .then(literal("invite").then(argument("player", EntityArgument.player()).executes(context -> party(context, rpg.medievalrpg.party.Parties.invite(
                                context.getSource().getPlayerOrException(), EntityArgument.getPlayer(context, "player"))))))
                        .then(literal("accept").executes(context -> party(context, rpg.medievalrpg.party.Parties.accept(context.getSource().getPlayerOrException()))))
                        .then(literal("decline").executes(context -> party(context, rpg.medievalrpg.party.Parties.decline(context.getSource().getPlayerOrException()))))
                        .then(literal("leave").executes(context -> party(context, rpg.medievalrpg.party.Parties.leave(context.getSource().getPlayerOrException())))))
                .then(literal("family").executes(context -> {
                    rpg.medievalrpg.npc.Families.open(context.getSource().getPlayerOrException(), true);
                    return 1;
                })
                        .then(literal("accept").executes(context -> family(context, rpg.medievalrpg.npc.Families.accept(context.getSource().getPlayerOrException()))))
                        .then(literal("decline").executes(context -> family(context, rpg.medievalrpg.npc.Families.decline(context.getSource().getPlayerOrException()))))
                        .then(literal("hasten").requires(source -> source.hasPermission(2)).executes(context -> rpg.medievalrpg.npc.Families.hasten(context.getSource().getPlayerOrException()))))
                .then(literal("character").then(literal("options").executes(context -> {
                    var source = context.getSource();
                    source.sendSuccess(() -> options("races", catalog.races().keySet()), false);
                    source.sendSuccess(() -> options("classes", catalog.classes().keySet()), false);
                    return 1;
                }))
                        .then(literal("info").executes(this::characterInfo)))
                .then(literal("skin").requires(source -> source.hasPermission(2))
                        .then(literal("reload").executes(context -> {
                            var source = context.getSource();
                            if (villagerSkins.reload()) {
                                source.sendSuccess(() -> Component.translatable("skin.medievalrpg.reloaded"), false);
                                return 1;
                            }
                            source.sendFailure(Component.translatable("skin.medievalrpg.reload_failed"));
                            return 0;
                        })))
                .then(literal("village").requires(source -> source.hasPermission(2))
                        .then(literal("survey").executes(context -> surveyVillage(context.getSource())))
                        .then(literal("build_plaza").requires(source -> source.hasPermission(4))
                                .executes(context -> buildPlaza(context.getSource()))))
                .then(literal("errands").requires(source -> source.hasPermission(2))
                        .then(literal("list").executes(context -> listErrands(context.getSource())))
                        .then(literal("round").executes(context -> {
                            var source = context.getSource();
                            int offered = rpg.medievalrpg.npc.NpcErrands.round(source.getServer().overworld(), true);
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.errands.round", offered), true);
                            return offered;
                        })))
                .then(literal("settlements").requires(source -> source.hasPermission(2))
                        .then(literal("list").executes(context -> {
                            var source = context.getSource();
                            var all = rpg.medievalrpg.village.Settlements.get(source.getServer().overworld()).all();
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.settlements.list", all.size()), false);
                            for (var settlement : all) {
                                var center = settlement.center;
                                source.sendSuccess(() -> Component.literal(" • " + settlement.race + " (" + settlement.habitat.getSerializedName()
                                        + (settlement.capital() ? ", capital" : settlement.starter ? ", starter" : "") + ") " + center.getX() + " " + center.getY() + " " + center.getZ()), false);
                            }
                            return all.size();
                        }))
                        .then(literal("fall").executes(context -> conquest(context.getSource(), true)))
                        .then(literal("recover").executes(context -> conquest(context.getSource(), false)))
                        .then(literal("attack").executes(context -> attack(context.getSource(), 60))
                                .then(argument("seconds", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 3_600))
                                        .executes(context -> attack(context.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "seconds")))))
                        .then(literal("festival").executes(context -> festival(context.getSource())))
                        .then(literal("capital").executes(context -> {
                            var source = context.getSource();
                            var found = rpg.medievalrpg.village.Settlements.get(source.getServer().overworld()).capital();
                            if (found.isEmpty()) {
                                source.sendFailure(Component.translatable("command.medievalrpg.capital.none"));
                                return 0;
                            }
                            var c = found.get().center;
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.capital.at", c.getX(), c.getY(), c.getZ()), false);
                            return 1;
                        }).then(literal("build").executes(context -> {
                            // Near whoever asks, instead of somewhere around the world spawn. There is only ever one.
                            var source = context.getSource();
                            rpg.medievalrpg.village.Capital.request(BlockPos.containing(source.getPosition()), settlement -> {
                                if (settlement == null) {
                                    source.sendFailure(Component.translatable("command.medievalrpg.capital.none"));
                                } else {
                                    var c = settlement.center;
                                    source.sendSuccess(() -> Component.translatable("command.medievalrpg.capital.at", c.getX(), c.getY(), c.getZ()), true);
                                }
                            });
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.capital.searching"), false);
                            return 1;
                        })))
                        .then(literal("build").then(net.minecraft.commands.Commands.argument("race", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                                        rpg.medievalrpg.village.Culture.all().keySet(), builder))
                                .executes(context -> {
                                    var source = context.getSource();
                                    var race = net.minecraft.commands.arguments.ResourceLocationArgument.getId(context, "race");
                                    var culture = rpg.medievalrpg.village.Culture.all().get(race);
                                    if (culture == null) {
                                        source.sendFailure(Component.translatable("command.medievalrpg.settlements.unsupported", race.toString()));
                                        return 0;
                                    }
                                    rpg.medievalrpg.village.StarterSettlement.request(new rpg.medievalrpg.village.StarterSettlement.Request(
                                            BlockPos.containing(source.getPosition()), race, rpg.medievalrpg.village.ProceduralSettlement.Size.WORLD,
                                            settlement -> {
                                                if (settlement == null) {
                                                    source.sendFailure(Component.translatable("command.medievalrpg.settlements.none", race.toString()));
                                                } else {
                                                    var c = settlement.center;
                                                    source.sendSuccess(() -> Component.translatable("command.medievalrpg.settlements.built",
                                                            race.toString(), c.getX(), c.getY(), c.getZ()), true);
                                                }
                                            }));
                                    source.sendSuccess(() -> Component.translatable("command.medievalrpg.settlements.searching", race.toString()), false);
                                    return 1;
                                })))
                        .then(literal("starter").then(net.minecraft.commands.Commands.argument("race", net.minecraft.commands.arguments.ResourceLocationArgument.id())
                                .suggests((context, builder) -> net.minecraft.commands.SharedSuggestionProvider.suggestResource(
                                        rpg.medievalrpg.village.Culture.all().keySet(), builder))
                                .executes(context -> {
                                    // Prepares a race's starter village near the world spawn, as the first player of that race would.
                                    var source = context.getSource();
                                    var race = net.minecraft.commands.arguments.ResourceLocationArgument.getId(context, "race");
                                    if (!rpg.medievalrpg.village.Culture.all().containsKey(race)) {
                                        source.sendFailure(Component.translatable("command.medievalrpg.settlements.unsupported", race.toString()));
                                        return 0;
                                    }
                                    var level = source.getServer().overworld();
                                    var existing = rpg.medievalrpg.village.Settlements.get(level).starter(race);
                                    if (existing.isPresent()) {
                                        var c = existing.get().center;
                                        source.sendSuccess(() -> Component.translatable("command.medievalrpg.settlements.built",
                                                race.toString(), c.getX(), c.getY(), c.getZ()), false);
                                        return 1;
                                    }
                                    rpg.medievalrpg.village.StarterSettlement.requestStarter(level, race);
                                    source.sendSuccess(() -> Component.translatable("command.medievalrpg.settlements.searching", race.toString()), false);
                                    return 1;
                                }))))
                .then(literal("caravans").requires(source -> source.hasPermission(2))
                        .then(literal("list").executes(context -> {
                            var source = context.getSource();
                            var lines = rpg.medievalrpg.npc.NpcCaravans.describe(source.getServer().overworld());
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.caravans.list", lines.size()), false);
                            for (var line : lines) source.sendSuccess(() -> Component.literal(" • " + line), false);
                            return lines.size();
                        }))
                        .then(literal("send").executes(context -> sendCaravan(context.getSource(), false))
                                .then(literal("now").executes(context -> sendCaravan(context.getSource(), true)))))
                .then(literal("guilds").requires(source -> source.hasPermission(2))
                        .then(literal("list").executes(context -> {
                            var source = context.getSource();
                            var lines = rpg.medievalrpg.npc.NpcGuilds.describe(source.getServer());
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.guilds.list", lines.size()), false);
                            for (var line : lines) source.sendSuccess(() -> Component.literal(" • " + line), false);
                            return lines.size();
                        }))
                        .then(literal("post").executes(context -> {
                            var source = context.getSource();
                            int posted = rpg.medievalrpg.npc.NpcGuilds.postAll(source.getServer().overworld());
                            source.sendSuccess(() -> Component.translatable("command.medievalrpg.guilds.post", posted), true);
                            return posted;
                        }))
                        .then(literal("reputation").then(net.minecraft.commands.Commands.argument("amount",
                                        com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 1_000_000))
                                .executes(context -> {
                                    var source = context.getSource();
                                    var player = source.getPlayerOrException();
                                    int amount = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(context, "amount");
                                    var village = rpg.medievalrpg.npc.NpcGuilds.setReputation(player, amount);
                                    if (village == null) {
                                        source.sendFailure(Component.translatable("command.medievalrpg.guilds.no_village"));
                                        return 0;
                                    }
                                    source.sendSuccess(() -> Component.translatable("command.medievalrpg.guilds.reputation",
                                            amount, village.toShortString()), true);
                                    return 1;
                                }))))
                .then(literal("king").requires(source -> source.hasPermission(2))
                        .then(literal("status").executes(context -> {
                            var source = context.getSource();
                            source.sendSuccess(() -> rpg.medievalrpg.king.King.describe(source.getServer().overworld()), false);
                            return 1;
                        }).then(argument("player", EntityArgument.player()).executes(context -> royal(context, state -> state))))
                        .then(literal("pass").then(argument("player", EntityArgument.player())
                                .executes(context -> royal(context, state -> state.withPass(true)))))
                        .then(literal("approve").then(argument("player", EntityArgument.player())
                                .executes(context -> royal(context, state -> state.withPass(true).withApproval(true)))))
                        .then(literal("reset").then(argument("player", EntityArgument.player())
                                .executes(context -> royal(context, state -> rpg.medievalrpg.king.RoyalState.EMPTY))))
                        .then(literal("trust").then(argument("player", EntityArgument.player())
                                .then(argument("amount", IntegerArgumentType.integer(0, rpg.medievalrpg.king.KingCatalog.MAX_TRUST))
                                        .executes(context -> {
                                            int amount = IntegerArgumentType.getInteger(context, "amount");
                                            return royal(context, state -> state.withTrust(amount));
                                        })))))
                .then(literal("hunter").requires(source -> source.hasPermission(2))
                        .then(literal("complete").then(argument("player", EntityArgument.player())
                                .executes(context -> hunter(context, true))))
                        .then(literal("reset").then(argument("player", EntityArgument.player())
                                .executes(context -> hunter(context, false)))))
                .then(literal("debug").requires(source -> source.hasPermission(2))
                        .executes(context -> debug(context.getSource())))
                .then(literal("reload").requires(source -> source.hasPermission(2))
                        .executes(context -> reload(context.getSource()))));
    }

    /** Fills the bestiary of a human, or empties it. */
    private static int hunter(CommandContext<CommandSourceStack> context, boolean complete) throws com.mojang.brigadier.exceptions.CommandSyntaxException {
        var player = EntityArgument.getPlayer(context, "player");
        if (!rpg.medievalrpg.hunter.Hunter.is(player)) {
            context.getSource().sendFailure(Component.translatable("hunter.medievalrpg.only_humans"));
            return 0;
        }
        rpg.medievalrpg.hunter.Hunter.set(player, complete);
        context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.hunter." + (complete ? "complete" : "reset"), player.getDisplayName()), true);
        return 1;
    }

    /** Changes how a player stands with the king and shows it. */
    private static int royal(CommandContext<CommandSourceStack> context,
                             java.util.function.UnaryOperator<rpg.medievalrpg.king.RoyalState> change) throws CommandSyntaxException {
        var player = EntityArgument.getPlayer(context, "player");
        var state = change.apply(rpg.medievalrpg.king.RoyalQuests.state(player));
        rpg.medievalrpg.king.RoyalQuests.change(player, state);
        context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.king.player", player.getDisplayName(),
                state.pass(), state.approved(), state.trust(), state.quest().map(rpg.medievalrpg.king.RoyalState.Active::id).orElse("–")), true);
        return 1;
    }

    /** Has the village where the source stands taken by the Legion, or gives it back. */
    private static int conquest(net.minecraft.commands.CommandSourceStack source, boolean fall) {
        var level = source.getServer().overworld();
        var village = rpg.medievalrpg.village.Settlements.get(level).containing(net.minecraft.core.BlockPos.containing(source.getPosition())).orElse(null);
        if (village == null || !rpg.medievalrpg.npc.Conquest.order(level, village, fall)) {
            source.sendFailure(Component.translatable("command.medievalrpg.settlements.no_change"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.settlements." + (fall ? "fallen" : "recovered")), true);
        return 1;
    }

    private static int family(CommandContext<CommandSourceStack> context, String problem) throws CommandSyntaxException {
        return rpg.medievalrpg.npc.Families.answer(context.getSource().getPlayerOrException(), problem) ? 1 : 0;
    }

    private static int party(CommandContext<CommandSourceStack> context, String problem) throws CommandSyntaxException {
        return rpg.medievalrpg.party.Parties.answer(context.getSource().getPlayerOrException(), problem) ? 1 : 0;
    }

    /** Sends an army to the nearest village: of the Legion, or of the Crown if it has fallen. */
    private static int attack(CommandSourceStack source, int seconds) {
        var level = source.getServer().overworld();
        var at = source.getPosition();
        var village = rpg.medievalrpg.village.Settlements.get(level).all().stream().filter(found -> !found.great())
                .min(java.util.Comparator.comparingDouble(found -> found.center.distToCenterSqr(at))).orElse(null);
        if (village == null) {
            source.sendFailure(Component.translatable("command.medievalrpg.settlements.no_change"));
            return 0;
        }
        boolean fallen = rpg.medievalrpg.npc.Conquest.fallen(level, village.center);
        rpg.medievalrpg.npc.War.march(level, village, fallen ? rpg.medievalrpg.player.character.Side.GOOD : rpg.medievalrpg.player.character.Side.EVIL, seconds * 20);
        return 1;
    }

    /** The feast of the nearest village begins, or ends if it is on. */
    private static int festival(CommandSourceStack source) {
        var level = source.getServer().overworld();
        var at = source.getPosition();
        var village = rpg.medievalrpg.village.Settlements.get(level).all().stream().min(java.util.Comparator.comparingDouble(found -> found.center.distToCenterSqr(at))).orElse(null);
        if (village == null || !rpg.medievalrpg.npc.Festival.peaceful(level, village.center)) {
            source.sendFailure(Component.translatable("command.medievalrpg.settlements.no_change"));
            return 0;
        }
        if (rpg.medievalrpg.npc.Festival.on(level, village.center)) rpg.medievalrpg.npc.Festival.end(level, village.center);
        else rpg.medievalrpg.npc.Festival.begin(level, village, 12_000);
        return 1;
    }

    private int listErrands(CommandSourceStack source) {
        var server = source.getServer();
        var lines = rpg.medievalrpg.npc.NpcErrands.describe(server);
        long next = rpg.medievalrpg.npc.NpcErrands.secondsToNextRound(server);
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.errands.list", lines.size(), next), false);
        for (var line : lines) source.sendSuccess(() -> Component.literal(" • " + line), false);
        return lines.size();
    }

    private int characterInfo(CommandContext<CommandSourceStack> context) throws CommandSyntaxException {
        var source = context.getSource();
        var character = source.getPlayerOrException().getData(ModAttachments.PLAYER_PROFILE).character();
        if (character.isEmpty()) {
            source.sendFailure(Component.translatable("command.medievalrpg.character.missing"));
            return 0;
        }
        var identity = character.orElseThrow();
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.character.info", identity.name(),
                optionName("races", identity.race()), optionName("classes", identity.archetype())), false);
        return 1;
    }

    private static Component optionName(String category, ResourceLocation id) {
        return Component.translatable("character." + id.getNamespace() + "." + category + "." + id.getPath());
    }

    private static Component options(String category, Set<ResourceLocation> ids) {
        var names = ids.stream().sorted().map(id -> optionName(category, id)).toList();
        return Component.translatable("command.medievalrpg.character." + category, ComponentUtils.formatList(names, name -> name));
    }

    private int surveyVillage(CommandSourceStack source) {
        var result = StarterSiteSurvey.find(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (result.isEmpty()) {
            source.sendFailure(Component.translatable("command.medievalrpg.village.no_candidate"));
            return 0;
        }
        var site = result.orElseThrow();
        var plan = StarterVillagePlan.at(site.center());
        if (!plan.fits((x, z) -> StarterSiteSurvey.sample(source.getLevel(), x, z))) {
            source.sendFailure(Component.translatable("command.medievalrpg.village.plan_blocked"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.village.candidate",
                site.center().getX(), site.center().getY(), site.center().getZ(), plan.plots().size()), false);
        return 1;
    }

    private int buildPlaza(CommandSourceStack source) {
        var result = StarterPlaza.build(source.getLevel(), BlockPos.containing(source.getPosition()));
        if (result.isEmpty()) {
            source.sendFailure(Component.translatable("command.medievalrpg.village.plaza_refused"));
            return 0;
        }
        var center = result.orElseThrow();
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.village.plaza_built",
                center.getX(), center.getY(), center.getZ()), true);
        return 1;
    }

    private int debug(CommandSourceStack source) {
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.debug",
                PlayerProfile.SCHEMA_VERSION, ProfileSnapshot.PROTOCOL,
                Boolean.toString(settings.logPlayerSync())), false);
        return 1;
    }

    private int reload(CommandSourceStack source) {
        if (!settings.reload()) {
            source.sendFailure(Component.translatable("command.medievalrpg.reload.failed"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.reload.success"), true);
        return 1;
    }

    /** Takes whoever asks to a step of the main story, with the ending given if it is past it. */
    /** The dragon of the nearest lair goes for the village nearest to who asks. */
    /** One that goes through all it can do: of every kind in turn, or always of the same. */
    private static com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> shows(com.mojang.brigadier.builder.LiteralArgumentBuilder<CommandSourceStack> show) {
        show.executes(context -> show(context, null, 0)).then(argument("stage", IntegerArgumentType.integer(1, 4)).executes(context -> show(context, null, IntegerArgumentType.getInteger(context, "stage"))));
        for (var kind : rpg.medievalrpg.dragon.DragonKind.values()) show.then(literal(kind.getSerializedName()).executes(context -> show(context, kind, 0))
                .then(argument("stage", IntegerArgumentType.integer(1, 4)).executes(context -> show(context, kind, IntegerArgumentType.getInteger(context, "stage")))));
        return show.then(literal("stop").executes(context -> {
            var source = context.getSource();
            int gone = rpg.medievalrpg.dragon.DragonShow.stop(source.getLevel(), net.minecraft.core.BlockPos.containing(source.getPosition()));
            source.sendSuccess(() -> Component.translatable("command.medievalrpg.dragons.show_stop"), false);
            return gone;
        }));
    }

    private static int show(CommandContext<CommandSourceStack> context, @org.jetbrains.annotations.Nullable rpg.medievalrpg.dragon.DragonKind kind, int stage) {
        var source = context.getSource();
        rpg.medievalrpg.dragon.DragonShow.begin(source.getLevel(), net.minecraft.core.BlockPos.containing(source.getPosition()), kind, stage);
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.dragons.show"), false);
        return 1;
    }

    /** The nearest dragon, wild or not, is at once in another stage of its life. */
    private static int age(CommandContext<CommandSourceStack> context) {
        var source = context.getSource();
        int stage = IntegerArgumentType.getInteger(context, "stage");
        var here = source.getPosition();
        var near = source.getLevel().getEntitiesOfClass(net.minecraft.world.entity.Mob.class, new net.minecraft.world.phys.AABB(here, here).inflate(32),
                one -> one instanceof rpg.medievalrpg.dragon.Dragon && stage > 0 || one instanceof rpg.medievalrpg.mount.Mount mount && mount.kind().dragon()).stream().min(java.util.Comparator.comparingDouble(one -> one.distanceToSqr(here))).orElse(null);
        if (near == null) {
            source.sendFailure(Component.translatable("command.medievalrpg.dragons.nobody"));
            return 0;
        }
        if (near instanceof rpg.medievalrpg.dragon.Dragon wild) wild.stage(stage);
        else ((rpg.medievalrpg.mount.Mount) near).stage(stage);
        source.sendSuccess(() -> Component.translatable("dragon.medievalrpg.stage", near.getDisplayName(), stage), true);
        return 1;
    }

    private static int raid(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> context, int seconds) {
        var source = context.getSource();
        var level = source.getServer().overworld();
        var village = rpg.medievalrpg.village.Settlements.get(level).nearest(net.minecraft.core.BlockPos.containing(source.getPosition()), null).orElse(null);
        var dragon = village == null ? null : rpg.medievalrpg.dragon.Raids.order(level, village, seconds * 20);
        if (dragon == null) {
            source.sendFailure(Component.translatable("command.medievalrpg.dragons.cannot"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("command.medievalrpg.dragons.raid", dragon, village.center.toShortString()), true);
        return 1;
    }

    private static int story(CommandContext<CommandSourceStack> context, Ending ending) throws CommandSyntaxException {
        var player = context.getSource().getPlayerOrException();
        var id = com.mojang.brigadier.arguments.StringArgumentType.getString(context, "step");
        for (var step : StoryStep.values()) if (step.getSerializedName().equals(id)) {
            Story.jump(player, step, ending);
            context.getSource().sendSuccess(() -> Component.translatable("command.medievalrpg.story", Component.translatable(step.key() + ".title")), true);
            return 1;
        }
        context.getSource().sendFailure(Component.translatable("command.medievalrpg.story.unknown", id));
        return 0;
    }

    private static int sendCaravan(CommandSourceStack source, boolean now) {
        var why = rpg.medievalrpg.npc.NpcCaravans.send(source.getServer().overworld(), net.minecraft.core.BlockPos.containing(source.getPosition()), now);
        if (why.isEmpty()) return 1;
        source.sendFailure(Component.translatable("command.medievalrpg.caravans." + why));
        return 0;
    }
}
