package rpg.medievalrpg.networking;

import io.netty.buffer.Unpooled;
import rpg.medievalrpg.economy.Currency;
import rpg.medievalrpg.player.training.TrainingTrack;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import rpg.medievalrpg.player.character.BodyShape;
import rpg.medievalrpg.player.character.CharacterAppearance;
import rpg.medievalrpg.player.character.CharacterCatalog;
import rpg.medievalrpg.player.character.CharacterIdentity;
import net.minecraft.nbt.StringTag;
import rpg.medievalrpg.config.ServerSettings;
import rpg.medievalrpg.player.PlayerProfile;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import rpg.medievalrpg.config.ProgressionSettings;
import rpg.medievalrpg.player.progression.DerivedAttributes;
import rpg.medievalrpg.player.progression.ProgressionRules;
import rpg.medievalrpg.player.progression.ProgressionState;
import rpg.medievalrpg.player.progression.RpgAttribute;

public final class FoundationChecks {
    private static final long FIRST_LOGIN = 1_800_000_000_000L;

    public static void main(String[] args) throws Exception {
        checkSettings();
        checkProfile();
        checkSnapshot();
        checkProgressionSettings();
        checkProgression();
        checkXpCurveAndSources();
        checkProfessionCatalog();
        checkVitals();
        checkLandmarkPacket();
        checkCharacterCatalog();
        checkSkillCatalog();
        checkCharacterIdentity();
        rpg.medievalrpg.client.BodyShapeChecks.check();
        rpg.medievalrpg.client.model.LimbChecks.check();
        rpg.medievalrpg.client.model.RaceTextureCacheChecks.check();
        checkRebirth();
        checkCurrency();
        checkTraining();
        checkStarterSurvey();
        checkVillagePlan();
        checkGuiSprites();
        checkDefaultCatalogsRoundTrip();
        rpg.medievalrpg.village.OrganicVillageChecks.check();
        rpg.medievalrpg.client.skin.SkinDownloadChecks.check();
        System.out.println("Medieval RPG foundation checks passed.");
    }

    private static void checkSettings() throws Exception {
        Path directory = Files.createTempDirectory("medieval-rpg-settings-check-");
        Path path = directory.resolve("settings.json");
        try {
            ServerSettings settings = new ServerSettings(path);
            require(settings.reload() && !settings.logPlayerSync(), "Missing configuration must use defaults");
            require(Files.isRegularFile(path), "Default settings file was not created");

            Files.writeString(path, "{\"schema_version\":1,\"log_player_sync\":true}");
            require(settings.reload() && settings.logPlayerSync(), "Valid configuration was not applied");

            for (String invalid : List.of(
                    "{",
                    "{\"schema_version\":1,}",
                    "{\"schema_version\":2,\"log_player_sync\":false}",
                    "{\"schema_version\":\"1\",\"log_player_sync\":false}",
                    "{\"schema_version\":1,\"log_player_sync\":\"false\"}",
                    "{\"schema_version\":1}",
                    "{\"schema_version\":1,\"log_player_sync\":false,\"extra\":1}",
                    "{\"schema_version\":1,\"log_player_sync\":true,\"log_player_sync\":false}",
                    "{\"schema_version\":1,\"log_player_sync\":false}{}")) {
                Files.writeString(path, invalid);
                require(!settings.reload() && settings.logPlayerSync(), "Invalid configuration replaced valid settings");
                require(invalid.equals(Files.readString(path)), "Invalid configuration was overwritten");
            }
            settings.loadAtStartup();
            require(!settings.logPlayerSync(), "Invalid configuration at startup must use defaults");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static void checkProfile() {
        var written = PlayerProfile.SERIALIZER.write(PlayerProfile.create(FIRST_LOGIN), null);
        var loaded = PlayerProfile.SERIALIZER.read(null, written, null);
        require(loaded.firstLoginEpochMillis().orElseThrow() == FIRST_LOGIN, "Timestamp failed to round-trip");

        var newer = new CompoundTag();
        newer.putInt("schema_version", 2);
        newer.putLong("first_login_epoch_millis", FIRST_LOGIN);
        newer.putString("future_field", "keep this");
        var unsupported = PlayerProfile.SERIALIZER.read(null, newer, null);
        require(unsupported.firstLoginEpochMillis().isEmpty(), "Unknown schema was accepted");
        require(newer.equals(PlayerProfile.SERIALIZER.write(unsupported, null)), "Unknown schema was overwritten");

        var malformedData = StringTag.valueOf("keep this too");
        var malformed = PlayerProfile.SERIALIZER.read(null, malformedData, null);
        require(malformed.firstLoginEpochMillis().isEmpty(), "Malformed profile was accepted");
        require(malformedData.equals(PlayerProfile.SERIALIZER.write(malformed, null)), "Malformed profile was overwritten");
    }

    private static void checkSnapshot() {
        var buffer = Unpooled.buffer();
        try {
            var snapshot = new ProfileSnapshot(FIRST_LOGIN);
            ProfileSnapshot.CODEC.encode(buffer, snapshot);
            require(buffer.readableBytes() == Long.BYTES, "Unexpected snapshot wire size");
            require(snapshot.equals(ProfileSnapshot.CODEC.decode(buffer)), "Snapshot failed to round-trip");
            require(!buffer.isReadable(), "Snapshot decoder left unexpected bytes");
        } finally {
            buffer.release();
        }
    }

    private static void checkProgressionSettings() throws Exception {
        Path directory = Files.createTempDirectory("medieval-rpg-progression-check-");
        Path path = directory.resolve("progression.json");
        try {
            var settings = new ProgressionSettings(path);
            settings.loadAtStartup();
            require(Files.isRegularFile(path) && settings.rules().equals(ProgressionRules.DEFAULT), "Defaults missing");
            String valid = """
                    {"schema_version":1,"max_level":3,"first_level_xp":10,"extra_xp_per_level":5,"points_per_level":2}
                    """;
            Files.writeString(path, valid);
            settings.loadAtStartup();
            require(settings.rules().equals(new ProgressionRules(3, 10, 5, ProgressionRules.DEFAULT_QUADRATIC, 2)),
                    "Custom progression rules were lost");
            Files.writeString(path, """
                    {"schema_version":1,"max_level":3,"first_level_xp":10,"extra_xp_per_level":5,"quadratic_xp_per_level":0,"points_per_level":2}
                    """);
            settings.loadAtStartup();
            require(settings.rules().equals(new ProgressionRules(3, 10, 5, 0, 2)), "The quadratic term was not read");
            String invalid = """
                    {"schema_version":1,"max_level":5,"max_level":0,"first_level_xp":10,"extra_xp_per_level":5,"points_per_level":2}
                    """;
            Files.writeString(path, invalid);
            settings.loadAtStartup();
            require(settings.rules().equals(ProgressionRules.DEFAULT), "Invalid rules were applied");
            require(Files.readString(path).equals(invalid), "Invalid rules were overwritten");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static void checkLandmarkPacket() {
        var packet = new MapPackets.Landmarks(java.util.List.of(
                new rpg.medievalrpg.village.VillageLandmark("guild", new net.minecraft.core.BlockPos(5, 70, -9))));
        var buffer = io.netty.buffer.Unpooled.buffer();
        MapPackets.Landmarks.CODEC.encode(buffer, packet);
        require(MapPackets.Landmarks.CODEC.decode(buffer).equals(packet), "Village landmarks did not survive the network");
    }

    private static void checkVitals() {
        var vitals = rpg.medievalrpg.player.progression.Vitals.FULL.resolve(40, 30);
        require(vitals.mana() == 40 && vitals.stamina() == 30, "Full vitals did not resolve to the maxima");
        var spent = vitals.with(rpg.medievalrpg.player.progression.Vitals.Resource.MANA, 10);
        require(spent.regenerate(1.5, 2, 40, 30).mana() == 11.5 && spent.regenerate(100, 2, 40, 30).mana() == 40,
                "Regeneration passed the maximum");
        require(new rpg.medievalrpg.player.progression.Vitals(50, 50).resolve(40, 30).mana() == 40,
                "Vitals stayed above a lowered maximum");
        var base = DerivedAttributes.calculate(attribute -> 0);
        require(base.staminaRegen() == DerivedAttributes.BASE_STAMINA_REGEN && base.manaRegen() == DerivedAttributes.BASE_MANA_REGEN,
                "Wrong base regeneration");
        require(DerivedAttributes.calculate(attribute -> attribute == RpgAttribute.RESISTANCE ? 10 : 0).staminaRegen() == 2.5,
                "Resistance must speed up stamina regeneration");
    }

    private static void checkProfessionCatalog() {
        var catalog = rpg.medievalrpg.player.training.ProfessionCatalog.DEFAULT;
        require(catalog.maxProfessions() == 2, "Players must start with two profession slots");
        require(catalog.taughtBy("smithy").equals(List.of(TrainingTrack.MINING, TrainingTrack.SMITHING))
                        && catalog.taughtBy("storehouse").equals(List.of(TrainingTrack.WOODCUTTING))
                        && catalog.taughtBy("home").isEmpty(), "Wrong masters");
        for (var track : TrainingTrack.values()) {
            require(track.profession() == catalog.professions().containsKey(track),
                    "Every profession needs a master and no mastery may have one: " + track);
        }
        var json = rpg.medievalrpg.player.training.ProfessionCatalog.CODEC
                .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, catalog).getOrThrow();
        require(rpg.medievalrpg.player.training.ProfessionCatalog.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow().equals(catalog), "Professions did not round-trip");
        var mastery = com.google.gson.JsonParser.parseString(
                "{\"schema_version\":1,\"max_professions\":2,\"professions\":{\"swords\":{\"master\":\"barracks\",\"costs\":[{\"item\":\"minecraft:iron_ingot\",\"count\":1}]}}}");
        require(rpg.medievalrpg.player.training.ProfessionCatalog.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, mastery).error().isPresent(), "A weapon mastery became a profession");
        require(catalog.professions().values().stream().flatMap(p -> p.costs().stream())
                .noneMatch(cost -> cost.item().map(id -> id.getPath().contains("emerald")).orElse(false)
                        || cost.tag().map(id -> id.getPath().contains("emerald")).orElse(false)),
                "A default lesson asks for emeralds");
        // A file from an older version: trading asked for an emerald, mining for coal.
        var old = rpg.medievalrpg.player.training.ProfessionCatalog.CODEC.parse(com.mojang.serialization.JsonOps.INSTANCE,
                com.google.gson.JsonParser.parseString("{\"schema_version\":1,\"max_professions\":2,\"professions\":{"
                        + "\"trading\":{\"master\":\"guild\",\"costs\":[{\"item\":\"minecraft:emerald\",\"count\":1}]},"
                        + "\"mining\":{\"master\":\"smithy\",\"costs\":[{\"item\":\"minecraft:coal\",\"count\":5}]}}}"))
                .getOrThrow();
        var fixed = old.withoutEmeralds();
        var trading = fixed.professions().get(rpg.medievalrpg.player.training.TrainingTrack.TRADING);
        require(trading.master().equals("guild") && trading.costs().equals(catalog.professions()
                .get(rpg.medievalrpg.player.training.TrainingTrack.TRADING).costs()), "The emerald lesson was not replaced");
        require(fixed.professions().get(rpg.medievalrpg.player.training.TrainingTrack.MINING).costs().getFirst().count() == 5,
                "A lesson without emeralds was changed");
        require(catalog.withoutEmeralds() == catalog, "The default catalog was rewritten");
    }

    private static void checkXpCurveAndSources() throws Exception {
        var rules = ProgressionRules.DEFAULT;
        require(rules.xpForNextLevel(1) == 126 && rules.xpForNextLevel(10) == 450 && rules.xpForNextLevel(49) == 3726,
                "Wrong quadratic level curve");
        long total = 0;
        for (int level = 0; level < rules.maxLevel(); level++) {
            total += rules.xpForNextLevel(level);
        }
        require(total == 76_050, "Wrong total XP to the default maximum level");
        var hardest = new ProgressionRules(ProgressionRules.LEVEL_LIMIT, 1_000_000, 100_000, ProgressionRules.QUADRATIC_LIMIT, 1);
        require(hardest.xpForNextLevel(ProgressionRules.LEVEL_LIMIT - 1) <= ProgressionRules.XP_PER_LEVEL_LIMIT,
                "A level can cost more than the stored XP limit");

        var sources = rpg.medievalrpg.player.progression.XpSources.DEFAULT;
        require(sources.monsterXp(20) == 10 && sources.monsterXp(300) == 150 && sources.monsterXp(1) == 1,
                "Monster XP must be half its health and at least 1");
        require(sources.oreXp(ResourceLocation.withDefaultNamespace("diamond_ore"), true) == 15
                        && sources.oreXp(ResourceLocation.withDefaultNamespace("deepslate_iron_ore"), true) == 3
                        && sources.oreXp(ResourceLocation.fromNamespaceAndPath("othermod", "tin_ore"), true) == 1
                        && sources.oreXp(ResourceLocation.withDefaultNamespace("diamond_ore"), false) == 0,
                "Wrong ore XP");
        var json = rpg.medievalrpg.player.progression.XpSources.CODEC
                .encodeStart(com.mojang.serialization.JsonOps.INSTANCE, sources).getOrThrow();
        require(rpg.medievalrpg.player.progression.XpSources.CODEC
                .parse(com.mojang.serialization.JsonOps.INSTANCE, json).getOrThrow().equals(sources), "XP sources did not round-trip");

        Path directory = Files.createTempDirectory("medieval-rpg-xp-check-");
        Path path = directory.resolve("xp_sources.json");
        try {
            var settings = new rpg.medievalrpg.config.XpSettings(path);
            settings.loadAtStartup();
            require(Files.isRegularFile(path) && settings.sources().equals(sources), "XP source defaults missing");
            String invalid = "{\"schema_version\":1}";
            Files.writeString(path, invalid);
            settings.loadAtStartup();
            require(settings.sources().equals(sources) && Files.readString(path).equals(invalid),
                    "Invalid XP sources were applied or overwritten");
        } finally {
            Files.deleteIfExists(path);
            Files.deleteIfExists(directory);
        }
    }

    private static void checkAttributeCurve() {
        require(DerivedAttributes.curve(10) == 10 && DerivedAttributes.curve(-2) == -2, "Curve changed the first points");
        require(Math.abs(DerivedAttributes.curve(50) - 37.73) < 0.01 && Math.abs(DerivedAttributes.curve(250) - 95.45) < 0.01,
                "Wrong diminishing returns");
        double previous = DerivedAttributes.curve(1000);
        require(DerivedAttributes.curve(1001) - previous >= DerivedAttributes.FLOOR - 1e-9, "A point fell below the floor");
        var strong = DerivedAttributes.calculate(attribute -> attribute == RpgAttribute.STRENGTH ? 10 : 0);
        require(Math.abs(strong.meleeDamage() - 1) < 1e-9, "Ten strength points must give one damage");
        var penalized = DerivedAttributes.calculate(attribute -> attribute == RpgAttribute.AGILITY ? -2 : 0);
        require(penalized.speedBonus() < 0, "A racial penalty was ignored");
        var extreme = DerivedAttributes.calculate(attribute -> 50_000);
        require(extreme.knockbackResistance() < 1 && extreme.tradeBonus() < 0.5 && extreme.criticalChance() == 1
                        && extreme.criticalDamage() > 1, "A percentage reached its limit or a critical overflow was lost");
        require(DerivedAttributes.calculate(attribute -> 0).criticalChance() == DerivedAttributes.BASE_CRIT_CHANCE,
                "Wrong base critical chance");
        for (double bonus : new double[]{-0.5, 0, 0.1, 0.35, 0.49}) {
            for (long price : new long[]{1, 3, 10, 999}) {
                require(rpg.medievalrpg.economy.CharismaPricing.sale(price, bonus, price)
                        <= rpg.medievalrpg.economy.CharismaPricing.purchase(price, bonus), "Charisma allowed resale profit");
                require(rpg.medievalrpg.economy.CharismaPricing.purchase(price, bonus) >= 1, "A purchase became free");
            }
        }
        require(rpg.medievalrpg.economy.CharismaPricing.purchase(100, 0.24) == 76
                && rpg.medievalrpg.economy.CharismaPricing.sale(50, 0.24, -1) == 62, "Wrong Charisma prices");
    }

    private static void checkProgression() {
        var baseProfile = PlayerProfile.create(FIRST_LOGIN);
        var initial = baseProfile.progression().orElseThrow();
        require(initial.equals(ProgressionState.INITIAL), "Old profile did not start at level zero");
        var rules = new ProgressionRules(3, 100, 25, 0, 5);
        var leveled = initial.gainXp(228, rules);
        require(leveled.level() == 2 && leveled.xp() == 3 && leveled.availablePoints() == 10, "Wrong multi-level reward");
        require(leveled.invested().isEmpty()
                        && DerivedAttributes.calculate(initial::pointsIn).equals(DerivedAttributes.calculate(leveled::pointsIn)),
                "Leveling changed an attribute automatically");
        require(leveled.assign(0, Map.of(RpgAttribute.STRENGTH, 1, RpgAttribute.VITALITY, -1)).isEmpty(),
                "Negative allocation was accepted");
        require(leveled.assign(0, Map.of(RpgAttribute.STRENGTH, 8, RpgAttribute.VITALITY, 3)).isEmpty(),
                "Overspending was accepted");
        require(leveled.assign(0, Map.of(RpgAttribute.STRENGTH, 1, RpgAttribute.VITALITY, Integer.MAX_VALUE)).isEmpty(),
                "An unbounded quantity was accepted");

        var allocation = new ProgressionPackets.Assign(leveled.revision(), Map.of(RpgAttribute.STRENGTH, 3, RpgAttribute.VITALITY, 2));
        var assigned = leveled.assign(allocation.revision(), allocation.investments()).orElseThrow();
        require(assigned.availablePoints() == 5 && assigned.pointsIn(RpgAttribute.VITALITY) == 2, "Wrong remaining balance");
        require(assigned.assign(allocation.revision(), allocation.investments()).isEmpty(), "Repeated request spent points");
        require(Math.abs(DerivedAttributes.calculate(assigned::pointsIn).healthBonus() - 0.4) < 1e-9,
                "Vitality did not affect health");
        checkAttributeCurve();

        var capped = assigned.gainXp(Integer.MAX_VALUE, rules);
        require(capped.level() == 3 && capped.xp() == 0 && capped.availablePoints() == 10, "Incorrect level cap");
        require(capped.gainXp(300, rules) == capped, "XP accrued past the configured cap");
        require(capped.invested().equals(assigned.invested()), "Leveling overwrote assigned attributes");
        var updated = baseProfile.withProgression(capped);
        var nbt = (CompoundTag) PlayerProfile.SERIALIZER.write(updated, null);
        var restored = PlayerProfile.SERIALIZER.read(null, nbt, null);
        require(restored.progression().orElseThrow().equals(capped), "Progression did not round-trip");
        require(restored.firstLoginEpochMillis().orElseThrow() == FIRST_LOGIN, "Progression modified the original profile");
        nbt.getCompound("progression").putInt("schema_version", 99);
        var newer = PlayerProfile.SERIALIZER.read(null, nbt, null);
        require(newer.progression().isEmpty(), "Unknown progression schema was accepted");
        require(nbt.equals(PlayerProfile.SERIALIZER.write(newer, null)), "Unknown progression data was overwritten");

        var buffer = Unpooled.buffer();
        try {
            ProgressionPackets.Assign.CODEC.encode(buffer, allocation);
            require(allocation.equals(ProgressionPackets.Assign.CODEC.decode(buffer)), "Allocation packet failed round trip");
            require(!buffer.isReadable(), "Unexpected bytes after allocation packet");
            var snapshot = new ProgressionPackets.Snapshot(assigned, rules.xpForNextLevel(assigned.level()));
            ProgressionPackets.Snapshot.CODEC.encode(buffer, snapshot);
            require(snapshot.equals(ProgressionPackets.Snapshot.CODEC.decode(buffer)), "Progression snapshot failed round trip");
            require(!buffer.isReadable(), "Unexpected bytes after progression snapshot");
        } finally {
            buffer.release();
        }
    }

    private static void checkCharacterCatalog() {
        var catalog = CharacterCatalog.loadBuiltIn();
        require(catalog.races().size() == 14 && catalog.classes().size() == 19, "Incomplete character catalog");
        var human = catalog.races().get(ResourceLocation.parse("medievalrpg:human"));
        require(human.standingScale() == 1 && human.multiplier(RpgAttribute.STRENGTH) == 1,
                "Human reference changed");
        var dwarf = catalog.races().get(ResourceLocation.parse("medievalrpg:dwarf"));
        require(Math.abs(dwarf.standingHeight(0) - 1.2) < 1.0E-6 && Math.abs(dwarf.standingHeight(4) - 1.5) < 1.0E-6
                        && human.scale(0) == 1 && human.scale(4) == 1, "Dwarves must stand between 1.2 and 1.5 blocks");
        require(dwarf.multiplier(RpgAttribute.RESISTANCE) == 1.5
                        && dwarf.professionAffinities().get(ResourceLocation.parse("medievalrpg:mining")) == 1.5
                        && dwarf.professionAffinities().get(ResourceLocation.parse("medievalrpg:woodcutting")) == 1.4,
                "Dwarf affinities changed");
        // A bonus under a name no track has would never be given.
        for (var race : catalog.races().entrySet()) {
            for (var id : race.getValue().professionAffinities().keySet()) {
                require(java.util.Arrays.stream(TrainingTrack.values()).anyMatch(track -> track.profession() && track.id().equals(id)),
                        race.getKey() + " has a bonus for the unknown profession " + id);
            }
            for (var id : race.getValue().masteryAffinities().keySet()) {
                require(java.util.Arrays.stream(TrainingTrack.values()).anyMatch(track -> !track.profession() && track.id().equals(id)),
                        race.getKey() + " has a bonus for the unknown mastery " + id);
            }
        }
        require(dwarf.professionAffinities().get(TrainingTrack.SMITHING.id()) == 1.35, "Dwarf smithing affinity missing");
        var gnome = ResourceLocation.parse("medievalrpg:gnome");
        var engineer = ResourceLocation.parse("medievalrpg:engineer");
        require(catalog.classesFor(gnome).equals(java.util.List.of(engineer)), "A gnome must be an engineer and nothing else");
        require(catalog.races().keySet().stream().allMatch(race -> race.equals(gnome) == catalog.allows(race, engineer)), "The engineer must be only for gnomes");
        checkSpecialClasses(catalog);
        checkSides(catalog);
        var mage = catalog.classes().get(ResourceLocation.parse("medievalrpg:mage"));
        require(catalog.skills().size() == 19, "Incomplete skill catalog");
        var arcaneBolt = ResourceLocation.parse("medievalrpg:arcane_bolt");
        require(mage.skills().contains(arcaneBolt) && catalog.skills().get(arcaneBolt).unlockLevel() == 2,
                "Mage skill or level requirement was not loaded");
        require(mage.multiplier(RpgAttribute.STRENGTH) > 0 && mage.multiplier(RpgAttribute.INTELLIGENCE) == 1.5,
                "Mage strengths and weaknesses changed");
    }

    /** Every race but the gnomes has the ten classes of all and at least one that few have, which comes first. */
    private static void checkSpecialClasses(CharacterCatalog catalog) {
        var special = java.util.Map.of("necromancer", "dark_elf demon undead", "plague_alchemist", "goblin ratman", "beast_master", "beastfolk lizardman", "colossus", "giant troll",
                "rune_guardian", "dwarf", "moon_dancer", "dark_elf elf", "totem_shaman", "orc", "monster_hunter", "human", "engineer", "gnome");
        special.forEach((archetype, races) -> {
            var id = ResourceLocation.parse("medievalrpg:" + archetype);
            require(catalog.special(id), archetype + " must be special");
            require(catalog.races().keySet().stream().filter(race -> catalog.allows(race, id)).map(ResourceLocation::getPath).sorted().collect(java.util.stream.Collectors.joining(" ")).equals(races),
                    archetype + " must be only for " + races);
        });
        for (var race : catalog.races().keySet()) {
            var classes = catalog.classesFor(race);
            long own = classes.stream().filter(catalog::special).count();
            require(own >= 1 && catalog.special(classes.getFirst()), race + " has no special class at the head of its list");
            require(race.getPath().equals("gnome") || classes.size() - own == 10, race + " must have the ten classes of all");
        }
    }

    /** Each people is in one of three groups, and only those in the middle can choose whom to fight for. */
    private static void checkSides(CharacterCatalog catalog) {
        var good = rpg.medievalrpg.player.character.Side.GOOD;
        var evil = rpg.medievalrpg.player.character.Side.EVIL;
        int listed = 0;
        for (var group : rpg.medievalrpg.player.character.Allegiance.values()) {
            var races = catalog.racesOf(group);
            require(races.size() >= 3, "Too few peoples in the group " + group);
            listed += races.size();
            for (var race : races) {
                require(catalog.allows(race, group.usual()), race + " cannot fight for its own side");
                require((catalog.allows(race, good) && catalog.allows(race, evil)) == (group == rpg.medievalrpg.player.character.Allegiance.NEUTRAL),
                        race + " chooses side when it should not, or the other way round");
                require(group != rpg.medievalrpg.player.character.Allegiance.EVIL || catalog.races().get(race).spawnWeight() == 0,
                        race + " would live among the villagers of the Crown");
            }
        }
        require(listed == catalog.races().size(), "Some people belongs to no group");
        require(!rpg.medievalrpg.village.StartPlace.RACE_VILLAGE.open(evil) && rpg.medievalrpg.village.StartPlace.CAPITAL.open(evil),
                "The Legion starts in its capital or at random, never in a village");
        require(!catalog.allows(ResourceLocation.parse("medievalrpg:nobody"), good), "An unknown race was accepted");
    }

    /** Every page of the manual is written in both languages and names the keys it is given, no more and no less. */
    /** The quests of a king have their texts and earn enough trust to go on. */
    private static void checkKing(rpg.medievalrpg.king.KingCatalog king, Iterable<com.google.gson.JsonObject> languages) {
        var royal = new java.util.ArrayList<>(king.quests());
        royal.add(king.pass());
        royal.add(king.last());
        for (var language : languages) {
            for (var quest : royal) {
                require(language.has(quest.translationKey()) && language.has(quest.translationKey() + ".description"),
                        "Missing translation " + quest.translationKey());
            }
            for (int level = 1; level <= rpg.medievalrpg.king.KingCatalog.MAX_LEVEL; level++) {
                require(language.has("king.medievalrpg.trust." + level), "Missing name of trust level " + level);
            }
        }
        // Without repeating any, the quests open at each level are enough to reach the next one.
        int trust = 0;
        for (int level = 1; level < king.last().level(); level++) {
            int at = level;
            trust += king.quests().stream().filter(quest -> quest.level() == at).mapToInt(rpg.medievalrpg.king.KingCatalog.Quest::trust).sum();
            require(king.level(trust) > level, "The king's quests of level " + level + " do not reach the next level");
        }
    }

    private static void checkManual(java.util.List<com.google.gson.JsonObject> languages, CharacterCatalog characters) {
        var keys = new java.util.HashMap<String, Integer>();
        for (var chapter : rpg.medievalrpg.manual.ManualChapter.values()) {
            keys.put(chapter.translationKey(), 0);
            for (int i = 0; i < chapter.keys().size(); i++) keys.put(chapter.translationKey() + "." + (i + 1), chapter.keys().get(i));
        }
        for (var step : rpg.medievalrpg.manual.FirstStep.values()) {
            keys.put(step.translationKey(), 0);
            keys.put(step.translationKey() + ".how", step.keys());
        }
        for (var race : characters.races().keySet()) keys.put("manual.medievalrpg.race." + race.getPath(), 0);
        for (var race : characters.races().keySet()) keys.put("character.medievalrpg.trait." + race.getPath(), 0);
        for (var archetype : characters.classes().keySet()) keys.put("manual.medievalrpg.class." + archetype.getPath(), 0);
        for (var language : languages) {
            keys.forEach((key, count) -> {
                require(language.has(key), "Missing translation " + key);
                require(language.get(key).getAsString().split("%s", -1).length - 1 == count, key + " does not name " + count + " keys");
            });
        }
    }

    private static void checkSkillCatalog() throws Exception {
        var characters = CharacterCatalog.loadBuiltIn();
        var skills = rpg.medievalrpg.player.skill.SkillCatalog.get();
        require(skills.list().size() == 19 * 21, "Nineteen classes have twenty skills each, and the king teaches one more");
        var languages = new java.util.ArrayList<com.google.gson.JsonObject>();
        for (var language : new String[]{"es_es", "en_us"}) {
            try (var reader = new java.io.InputStreamReader(FoundationChecks.class.getResourceAsStream(
                    "/assets/medievalrpg/lang/" + language + ".json"), java.nio.charset.StandardCharsets.UTF_8)) {
                languages.add(com.google.gson.JsonParser.parseReader(reader).getAsJsonObject());
            }
        }
        // With no points invested, every race and class combination can pay for each of its class's skills.
        for (var race : characters.races().keySet()) {
            for (var archetype : characters.classesFor(race)) {
                var identity = new rpg.medievalrpg.player.character.CharacterIdentity("Check", race, archetype);
                var pools = rpg.medievalrpg.player.progression.DerivedAttributes.calculate(attribute ->
                        RpgAttribute.BASE * characters.multiplier(identity, attribute) - RpgAttribute.BASE);
                var payable = new java.util.ArrayList<>(skills.of(archetype));
                payable.add(skills.ultimate(archetype).orElseThrow(() -> new IllegalStateException(archetype + " has no ultimate skill")));
                for (var skill : payable) {
                    if (!skill.active()) continue;
                    var cost = skill.cost().orElseThrow();
                    double pool = cost.resource() == rpg.medievalrpg.player.progression.Vitals.Resource.MANA
                            ? pools.mana() : pools.stamina();
                    require(cost.amount() <= pool + 1e-9, skill.id() + " costs more than a " + race.getPath() + " "
                            + archetype.getPath() + " has (" + pool + ")");
                }
            }
        }
        for (var entry : characters.classes().entrySet()) {
            var own = skills.of(entry.getKey());
            require(own.size() == 20 && own.stream().filter(rpg.medievalrpg.player.skill.SkillCatalog.Skill::active).count() == 10
                    && own.stream().anyMatch(rpg.medievalrpg.player.skill.SkillCatalog.Skill::active)
                    && own.stream().anyMatch(skill -> !skill.active()), entry.getKey() + " needs actives and a passive");
            require(own.getFirst().quest().after().isEmpty() && own.stream().skip(1)
                    .allMatch(skill -> skill.quest().after().isPresent()), entry.getKey() + " quest chain is broken");
            for (var signature : entry.getValue().skills()) {
                var skill = skills.skill(signature).orElseThrow(() -> new IllegalStateException("Missing " + signature));
                var listed = characters.skills().get(signature);
                require(skill.archetype().equals(entry.getKey()) && skill.active() == listed.kind().equals("active")
                        && skill.quest().minLevel() == listed.unlockLevel(), signature + " disagrees with the class catalog");
            }
        }
        checkManual(languages, characters);
        for (var side : rpg.medievalrpg.player.character.Side.values()) checkKing(rpg.medievalrpg.king.KingCatalog.get(side), languages);
        for (var skill : skills.list()) {
            var path = skill.id().getPath();
            for (var language : languages) {
                for (var key : new String[]{"skill.medievalrpg." + path, "skill.medievalrpg." + path + ".description",
                        "quest.medievalrpg." + path}) {
                    require(language.has(key), "Missing translation " + key);
                }
                var effect = skill.effect();
                if (effect.type().equals("bonus")) require(language.has("skill.medievalrpg.bonus." + effect.target().orElseThrow()),
                        "Missing bonus text for " + path);
                if (effect.type().equals("extra")) require(language.has("skill.medievalrpg.extra." + effect.target().orElseThrow()), "Missing extra text for " + path);
                if (effect.type().equals("trigger")) require(language.has("skill.medievalrpg.effect.trigger." + effect.kind().orElseThrow()), "Missing effect text for " + path);
                if (effect.type().equals("attribute")) require(language.has("skill.medievalrpg.effect.attribute."
                        + effect.target().orElseThrow().replace(':', '.')), "Missing attribute text for " + path);
                var objective = skill.quest().objective();
                if (objective.tag() || objective.target().filter("monster"::equals).isPresent()) {
                    String id = objective.tag() ? objective.targetId().replace(':', '.') : "monster";
                    require(language.has("quest.medievalrpg.target." + id), "Missing target text for " + path);
                }
            }
        }
        var power = skills.skill(ResourceLocation.parse("medievalrpg:power_strike")).orElseThrow().effect();
        require(power.power("damage", 10, 5) == 4 + 0.3 * 10 + 5 && power.power("damage", -3, 0) == 4,
                "Skill power is base + per point × points + weapon, never below base");

        var state = rpg.medievalrpg.player.skill.SkillState.EMPTY;
        var bolt = ResourceLocation.parse("medievalrpg:arcane_bolt");
        var nova = ResourceLocation.parse("medievalrpg:frost_nova");
        state = state.unlock(bolt).equipIfFree(bolt).unlock(nova).equipIfFree(nova);
        require(state.slot(0).orElseThrow().equals(bolt) && state.slot(1).orElseThrow().equals(nova), "Auto-equip order");
        state = state.equip(2, java.util.Optional.of(bolt));
        require(state.slot(0).isEmpty() && state.slot(2).orElseThrow().equals(bolt), "Equipping moves a skill between slots");
        state = state.withQuest(ResourceLocation.parse("medievalrpg:mana_flow"), new rpg.medievalrpg.player.skill.SkillState.QuestProgress(0,
                java.util.Optional.of(new net.minecraft.core.BlockPos(300, 70, -20))));
        var encoded = rpg.medievalrpg.player.skill.SkillState.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, state).getOrThrow();
        var decoded = rpg.medievalrpg.player.skill.SkillState.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, encoded).getOrThrow();
        require(decoded.equals(state), "Skill state does not survive saving");
        require(state.unlock(ResourceLocation.parse("medievalrpg:mana_flow")).quests().isEmpty(), "Unlocking ends the quest");
    }

    private static void checkCharacterIdentity() {
        var blank = PlayerProfile.create(FIRST_LOGIN);
        var dwarf = ResourceLocation.parse("medievalrpg:dwarf");
        var mage = ResourceLocation.parse("medievalrpg:mage");
        var identity = new CharacterIdentity("Éowyn del Valle", dwarf, mage);
        require(blank.character().isEmpty(), "Existing profiles must start without an identity");
        require(blank.createCharacter(new CharacterIdentity("", dwarf, mage)).isEmpty(), "Invalid name was saved");
        require(CharacterIdentity.validName("Steve_123") && CharacterIdentity.validName("Éowyn del Valle"),
                "An account name was not accepted as a character name");
        require(!CharacterIdentity.validName("<b>") && !CharacterIdentity.validName(" Steve"), "A bad name was accepted");
        var created = blank.createCharacter(identity).orElseThrow();
        require(created.createCharacter(identity).isEmpty(), "Duplicate identity was accepted");
        var progression = ProgressionState.INITIAL.gainXp(100, ProgressionRules.DEFAULT);
        var updated = created.withProgression(progression);
        var data = (CompoundTag) PlayerProfile.SERIALIZER.write(updated, null);
        var loaded = PlayerProfile.SERIALIZER.read(null, data, null);
        require(loaded.character().orElseThrow().equals(identity), "Identity failed to round-trip");
        require(loaded.progression().orElseThrow().equals(progression), "Saving identity changed progression");
        var shape = new BodyShape(1, 0, 3, 4);
        var appearance = CharacterAppearance.DEFAULT.withFemale(true).withShape(shape).withBuild(4).withHeight(1)
                .withColour(rpg.medievalrpg.player.character.CharacterAppearance.SKIN, 0xC08A60).withColour(rpg.medievalrpg.player.character.CharacterAppearance.CLOTH2, 0x123456)
                .withChoice(rpg.medievalrpg.player.character.CharacterAppearance.STYLE, 9).withChoice(rpg.medievalrpg.player.character.CharacterAppearance.EYE_SHAPE, 3).withChoice(rpg.medievalrpg.player.character.CharacterAppearance.MARKS, 0);
        require(appearance.shape().equals(shape) && appearance.withFemale(false).withFemale(true).equals(appearance),
                "Editing the appearance lost the body proportions");
        var oldLook = new CompoundTag();
        oldLook.putBoolean("female", true);
        oldLook.putInt("height", 3);
        require(CharacterAppearance.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, oldLook).getOrThrow()
                .equals(CharacterAppearance.DEFAULT.withFemale(true).withHeight(3)), "Legacy body defaults changed");
        require(!shape.withBust(5).valid() && !shape.withWaist(-1).valid()
                && !shape.withHips(5).valid() && !shape.withShoulders(-1).valid(), "Accepted invalid proportions");
        var looked = new CharacterIdentity("Brunilda", dwarf, mage, appearance);
        var lookedData = (CompoundTag) PlayerProfile.SERIALIZER.write(PlayerProfile.create(FIRST_LOGIN).createCharacter(looked).orElseThrow(), null);
        require(PlayerProfile.SERIALIZER.read(null, lookedData, null).character().orElseThrow().equals(looked),
                "Appearance failed to round-trip");
        require(loaded.character().orElseThrow().appearance().equals(rpg.medievalrpg.player.character.CharacterAppearance.DEFAULT),
                "A character without a saved look did not get the default one");
        require(!new rpg.medievalrpg.player.character.CharacterAppearance(false, 2, 2, new int[rpg.medievalrpg.player.character.CharacterAppearance.COLOURS],
                new int[] {0, 0, 0, 0, 0, 0, 0, 0, 64}).valid(), "An out-of-range look was accepted");
        require(!new rpg.medievalrpg.player.character.CharacterAppearance(false, 2, 2, new int[] {0, 0, 0, 0, 0, 0x1000000},
                new int[rpg.medievalrpg.player.character.CharacterAppearance.CHOICES]).valid(), "An out-of-range colour was accepted");
        require(!new rpg.medievalrpg.player.character.CharacterAppearance(false, 5, 2, new int[rpg.medievalrpg.player.character.CharacterAppearance.COLOURS], new int[rpg.medievalrpg.player.character.CharacterAppearance.CHOICES]).valid(),
                "An out-of-range build was accepted");
        require(rpg.medievalrpg.player.character.CharacterAppearance.random(42, true)
                .equals(rpg.medievalrpg.player.character.CharacterAppearance.random(42, true)), "Villager looks are not stable");
        try (var stream = FoundationChecks.class.getResourceAsStream("/assets/medievalrpg/sounds.json")) {
            var sounds = com.google.gson.JsonParser.parseReader(new java.io.InputStreamReader(java.util.Objects.requireNonNull(stream),
                    java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (var race : rpg.medievalrpg.player.character.CharacterCatalog.loadBuiltIn().races().keySet()) {
                require(rpg.medievalrpg.npc.NpcVoice.knownRace(race.getPath()), "Race without a voice: " + race);
                for (char vowel : "aeiou".toCharArray()) {
                    for (int variant = 0; variant < 2; variant++) {
                        require(sounds.has("voice." + race.getPath() + "." + vowel + variant),
                                "Missing voice sample for " + race + ": " + vowel + variant);
                    }
                }
            }
        } catch (java.io.IOException exception) {
            throw new IllegalStateException(exception);
        }
        for (var breed : rpg.medievalrpg.player.character.Breed.values()) {
            var one = CharacterAppearance.DEFAULT.withFemale(true).withBreed(breed).withColour(CharacterAppearance.SKIN, 0x123456);
            var saved = CharacterAppearance.CODEC.encodeStart(net.minecraft.nbt.NbtOps.INSTANCE, one).getOrThrow();
            require(CharacterAppearance.CODEC.parse(net.minecraft.nbt.NbtOps.INSTANCE, saved).getOrThrow().equals(one), "The species was not saved: " + breed);
            var sent = Unpooled.buffer();
            CharacterAppearance.STREAM_CODEC.encode(sent, one);
            require(CharacterAppearance.STREAM_CODEC.decode(sent).equals(one) && !sent.isReadable(), "The species was not sent: " + breed);
            sent.release();
        }
        var buffer = Unpooled.buffer();
        try {
            for (var start : rpg.medievalrpg.village.StartPlace.values()) {
                var request = new CharacterPackets.Create(identity.race(), identity.archetype(), looked.appearance(), rpg.medievalrpg.player.character.Side.EVIL, start);
                CharacterPackets.Create.CODEC.encode(buffer, request);
                require(request.equals(CharacterPackets.Create.CODEC.decode(buffer)), "Creation request failed round trip");
            }
            var status = new CharacterPackets.Status(false, java.util.Optional.of(looked.withSide(rpg.medievalrpg.player.character.Side.EVIL)));
            CharacterPackets.Status.CODEC.encode(buffer, status);
            require(status.equals(CharacterPackets.Status.CODEC.decode(buffer)), "Character status failed round trip");
            var view = new RaceLooks.Look(15, java.util.Optional.of(dwarf), java.util.Optional.of(mage), appearance, 3, 2,
                    rpg.medievalrpg.player.wardrobe.Outfit.CLASS_CLOTHES.with(rpg.medievalrpg.player.wardrobe.Part.CHEST, "minecraft:iron_chestplate"));
            RaceLooks.Look.CODEC.encode(buffer, view);
            require(view.equals(RaceLooks.Look.CODEC.decode(buffer)), "Other players lost the character's proportions");
            require(!buffer.isReadable(), "Unexpected bytes after character packets");
            CharacterAppearance.STREAM_CODEC.encode(buffer, appearance);
            buffer.setByte(buffer.writerIndex() - 2, 255); // the last proportion, before the species
            try {
                CharacterAppearance.STREAM_CODEC.decode(buffer);
                throw new AssertionError("Accepted an invalid body size over the network");
            } catch (io.netty.handler.codec.DecoderException expected) {
                // Rejected before the appearance can enter a player profile.
            }
        } finally {
            buffer.release();
        }
        data.putString("character", "unsupported");
        require(PlayerProfile.SERIALIZER.read(null, data, null).createCharacter(identity).isEmpty(),
                "Invalid character data was overwritten");
    }

    private static void checkRebirth() {
        var state = ProgressionState.INITIAL.gainXp(102, ProgressionRules.DEFAULT)
                .assign(0, Map.of(RpgAttribute.STRENGTH, 2, RpgAttribute.VITALITY, 1)).orElseThrow();
        var next = state.refundInvestments(state.revision()).orElseThrow();
        require(next.invested().isEmpty() && next.availablePoints() == 5, "Rebirth lost existing unspent points");
        require(next.level() == state.level() && next.xp() == state.xp(), "Rebirth affected level or XP");
        require(next.refundInvestments(state.revision()).isEmpty(), "Duplicate rebirth was not rejected");
        require(state.refundInvestments(0).isEmpty(), "Stale rebirth revision was accepted");
    }

    private static void checkCurrency() {
        require(Currency.GOLD.copperValue() == Currency.SILVER.copperValue() * 100, "Wrong gold conversion");
        require(Currency.SILVER.copperValue() == Currency.COPPER.copperValue() * 100, "Wrong silver conversion");
        long almostFull = Currency.MAX_BALANCE - 150;
        require(Currency.SILVER.acceptedCount(almostFull, 64) == 1, "Deposit exceeded capacity");
        require(Currency.GOLD.acceptedCount(almostFull, Integer.MAX_VALUE) == 0, "Oversized deposit accepted");
        require(Currency.COPPER.acceptedCount(-1, 1) == 0, "Invalid balance accepted");
        require(Currency.SILVER.canWithdraw(6_400, 64), "Exact balance was rejected");
        require(!Currency.SILVER.canWithdraw(6_399, 64), "An unfunded withdrawal was accepted");
        require(!Currency.COPPER.canWithdraw(65, 65) && !Currency.COPPER.canWithdraw(0, -1), "Invalid amount accepted");
        require(Currency.fromId("gold") == Currency.GOLD && Currency.fromId("diamond") == null, "Invalid denomination accepted");
        var request = new PouchPackets.Withdraw(java.util.UUID.randomUUID(), "silver", 64);
        var buffer = Unpooled.buffer();
        try {
            PouchPackets.Withdraw.CODEC.encode(buffer, request);
            require(request.equals(PouchPackets.Withdraw.CODEC.decode(buffer)), "Withdrawal request failed round trip");
        } finally {
            buffer.release();
        }
        require(Currency.GOLD.units(15_500) == 1 && Currency.SILVER.units(5_500) == 55, "Wrong withdrawal conversion");
    }

    private static void checkTraining() {
        require(TrainingTrack.MINING.profession() && !TrainingTrack.AXES.profession(), "Profession and mastery crossed");
        var race = CharacterCatalog.loadBuiltIn().races().get(ResourceLocation.parse("medievalrpg:dwarf"));
        require(TrainingTrack.MINING.experience(10, race.professionAffinities().get(TrainingTrack.MINING.id())) == 15,
                "Dwarf mining affinity incorrect");
        require(TrainingTrack.WOODCUTTING.experience(10, race.professionAffinities().get(TrainingTrack.WOODCUTTING.id())) == 14,
                "Dwarf woodcutting affinity incorrect");
        require(TrainingTrack.AXES.experience(10, race.masteryAffinities().get(TrainingTrack.AXES.id())) == 13,
                "Dwarf axe mastery affinity incorrect");
    }

    private static void checkStarterSurvey() {
        var origin = new net.minecraft.core.BlockPos(100, 70, 200);
        var flat = rpg.medievalrpg.village.StarterSiteSurvey.bestNear(origin, (x, z) -> 71).orElseThrow();
        require(flat.center().equals(origin.above()) && flat.relief() == 0, "Flat terrain must prefer the origin");
        require(rpg.medievalrpg.village.StarterSiteSurvey.bestNear(origin, (x, z) -> x).isEmpty(), "Steep terrain accepted");
        require(rpg.medievalrpg.village.StarterSiteSurvey.bestNear(origin,
                (x, z) -> rpg.medievalrpg.village.StarterSiteSurvey.INVALID_COLUMN).isEmpty(), "Incomplete terrain accepted");
    }

    private static void checkVillagePlan() {
        var center = new net.minecraft.core.BlockPos(0, 64, 0);
        var plan = rpg.medievalrpg.village.StarterVillagePlan.at(center);
        int radius = rpg.medievalrpg.village.StarterVillagePlan.FOOTPRINT / 2;
        require(rpg.medievalrpg.village.StarterSettlement.isWithinDistrict(center, center.offset(-radius, 0, radius - 1)),
                "Settlement bounds excluded inner blocks");
        require(!rpg.medievalrpg.village.StarterSettlement.isWithinDistrict(center, center.offset(radius, 0, 0))
                && !rpg.medievalrpg.village.StarterSettlement.isWithinDistrict(center, center.below(13)),
                "Protection extended outside the settlement or underground");
        require(plan.plots().size() == 49, "Incorrect settlement capacity");
        require(plan.plots().stream().map(plot -> plot.role()).distinct().count() == 10, "Required civic plots missing");
        for (var plot : plan.plots()) {
            require(plot.width() <= 20 && plot.depth() <= 20, "Plot exceeds street corridor");
            require(!plan.roadAt(plot.west(), plot.north()), "Plot overlaps road");
        }
        require(plan.fits((x, z) -> 64), "Flat plan failed");
        require(!plan.fits((x, z) -> x == 3 && z == 5 ? Integer.MIN_VALUE : 64), "Unsampled obstruction accepted");
    }

    private static void checkGuiSprites() throws Exception {
        var loader = FoundationChecks.class.getClassLoader();
        for (var race : rpg.medievalrpg.client.gui.MedievalGui.BENCHES) {
            var parts = new java.util.ArrayList<>(rpg.medievalrpg.client.gui.MedievalGui.BENCH_CORNERS);
            parts.add("back");
            for (var part : parts) {
                var sprite = rpg.medievalrpg.client.gui.MedievalGui.bench(race, part);
                require(loader.getResource("assets/" + sprite.getNamespace() + "/textures/gui/sprites/" + sprite.getPath() + ".png") != null, "missing bench sprite " + sprite);
            }
        }
        for (var sprite : rpg.medievalrpg.client.gui.MedievalGui.SPRITES) {
            String base = "assets/" + sprite.getNamespace() + "/textures/gui/sprites/" + sprite.getPath() + ".png";
            try (var png = loader.getResourceAsStream(base)) {
                require(png != null, "missing GUI sprite " + base);
                var image = javax.imageio.ImageIO.read(png);
                try (var meta = loader.getResourceAsStream(base + ".mcmeta")) {
                    if (meta == null) {
                        continue;
                    }
                    var scaling = com.google.gson.JsonParser.parseString(new String(meta.readAllBytes(),
                            java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject().getAsJsonObject("gui")
                            .getAsJsonObject("scaling");
                    require(scaling.get("width").getAsInt() == image.getWidth()
                            && scaling.get("height").getAsInt() == image.getHeight(), "GUI sprite size mismatch " + base);
                }
            }
        }
    }

    /** Every built-in catalog must be writable to its JSON file and read back unchanged. */
    private static void checkDefaultCatalogsRoundTrip() {
        roundTrip("guilds.json", rpg.medievalrpg.npc.GuildCatalog.CODEC, rpg.medievalrpg.npc.GuildCatalog.DEFAULT);
        roundTrip("errands.json", rpg.medievalrpg.npc.ErrandCatalog.CODEC, rpg.medievalrpg.npc.ErrandCatalog.DEFAULT);
        roundTrip("trade.json", rpg.medievalrpg.economy.TradeCatalog.CODEC, rpg.medievalrpg.economy.TradeCatalog.DEFAULT);
        roundTrip("professions.json", rpg.medievalrpg.player.training.ProfessionCatalog.CODEC,
                rpg.medievalrpg.player.training.ProfessionCatalog.DEFAULT);
        roundTrip("xp_sources.json", rpg.medievalrpg.player.progression.XpSources.CODEC,
                rpg.medievalrpg.player.progression.XpSources.DEFAULT);
    }

    private static <T> void roundTrip(String name, com.mojang.serialization.Codec<T> codec, T value) {
        var ops = com.mojang.serialization.JsonOps.INSTANCE;
        var json = codec.encodeStart(ops, value).getOrThrow(error -> new IllegalStateException(name + ": " + error));
        var back = codec.parse(ops, json).getOrThrow(error -> new IllegalStateException(name + ": " + error));
        require(value.equals(back), "The built-in " + name + " changed after a round trip");
    }

    private static void require(boolean condition, String message) {
        if (!condition) {
            throw new AssertionError(message);
        }
    }
}
