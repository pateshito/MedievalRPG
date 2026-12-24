package rpg.medievalrpg.npc;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.ai.behavior.EntityTracker;
import net.minecraft.world.entity.ai.memory.MemoryModuleType;
import net.minecraft.world.entity.ai.memory.WalkTarget;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.network.PacketDistributor;
import rpg.medievalrpg.networking.DialoguePackets;

import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Charlar con los aldeanos. Cada uno tiene un carácter, un ánimo que cambia cada día y temas que le encantan o que
 * detesta ({@link SocialTopics}). El jugador puede hablarle de varias formas ({@link DialoguePackets#INTERACTIONS}):
 * charlar, bromear, halagar, contar una historia, preguntarle por su vida o animarle, y en cada una elige una frase
 * concreta. Según lo que le guste y cómo esté de ánimo, sale bien y sube la amistad, o sale mal y baja. Repetir lo mismo aburre, y tras muchas seguidas el aldeano se cansa de hablar un rato.
 */
public final class NpcSocial {
    /** Caracteres de los aldeanos. Los tres primeros son los de versiones anteriores. */
    public static final List<String> PERSONALITIES =
            List.of("patient", "curious", "reserved", "cheerful", "grumpy", "proud", "shy");
    public static final int CHAT = 0, JOKE = 1, COMPLIMENT = 2, STORY = 3, ASK = 4, CHEER = 5;
    /** Probabilidad base de que salga bien, en %, por forma de hablar. */
    private static final int[] BASE = {75, 55, 55, 60, 65, 40};
    /** Amistad que se gana si sale bien. */
    private static final int[] GAIN = {2, 4, 4, 3, 3, 5};
    /** Amistad que se pierde si sale mal. */
    private static final int[] LOSS = {1, 3, 3, 2, 1, 2};
    /**
     * Cuánto le gusta cada forma de hablar a cada carácter, de -2 (lo detesta) a 2 (le encanta), en el orden de
     * {@link #PERSONALITIES} y de {@link DialoguePackets#INTERACTIONS}.
     */
    private static final int[][] AFFINITY = {
            // chat, joke, compliment, story, ask, cheer
            {1, 0, 0, 1, 1, 0},      // patient: escucha y le gusta que le escuchen
            {0, 0, -1, 2, 1, 0},     // curious: quiere historias, los halagos le parecen vacíos
            {0, -1, -2, 0, 1, -1},   // reserved: prefiere preguntas sencillas, odia que le adulen
            {1, 2, 1, 0, 0, 1},      // cheerful: todo le hace gracia
            {-1, -2, -1, 0, 1, 1},   // grumpy: le encanta quejarse si le preguntas, las bromas le irritan
            {0, -1, 2, -1, 2, -1},   // proud: adora hablar de sí mismo y que le halaguen
            {0, 1, -1, 1, -1, 1},    // shy: los halagos y las preguntas le dan vergüenza
    };
    /** Interacciones que caben en {@link #WINDOW} antes de que el aldeano se canse de hablar. */
    static final int PATIENCE = 8;
    static final long WINDOW = 2_400;
    private static final long MIN_GAP = 10;
    private static final String FRIENDSHIP = "medievalrpg:friendship";
    private static final Map<UUID, Map<UUID, Memory>> MEMORY = new HashMap<>();
    private static final RandomSource RANDOM = RandomSource.create();
    /** Aldeano → jugador con quien está hablando y hasta cuándo, por si el cliente no avisa al cerrar. */
    private static final Map<UUID, Conversation> TALKING = new HashMap<>();
    /** Una conversación sin cerrar se olvida tras cinco minutos. */
    private static final long CONVERSATION_TIMEOUT = 6_000;
    /** El aldeano se acerca hasta quedar a esta distancia del jugador. */
    static final double APPROACH = 2.5;

    private record Conversation(UUID player, long until) {}

    private NpcSocial() {}

    /** Lo que el aldeano recuerda de la charla reciente con un jugador; no se guarda al cerrar el mundo. */
    private static final class Memory {
        final ArrayDeque<Long> times = new ArrayDeque<>();
        /** Las últimas frases dichas: repetir una aburre. */
        final ArrayDeque<Integer> topics = new ArrayDeque<>();
        int last = -1;
        /** Buen o mal rato reciente: cada 2 puntos mueven el ánimo un paso. Se van perdiendo con el tiempo. */
        int points;
        long pointsTick;

        void forget(long now) {
            while (!times.isEmpty() && now - times.peekFirst() >= WINDOW) times.pollFirst();
            if (times.isEmpty()) {
                last = -1;
                topics.clear();
            }
            long steps = (now - pointsTick) / 1_200;
            if (steps > 0 && points != 0) {
                points = points > 0 ? (int) Math.max(0, points - steps) : (int) Math.min(0, points + steps);
                pointsTick = now;
            }
        }
    }

    public static String personality(UUID id, java.util.Optional<NpcIdentity> identity) {
        if (identity.isPresent() && PERSONALITIES.contains(identity.get().trait())) return identity.get().trait();
        long seed = id.getMostSignificantBits() ^ id.getLeastSignificantBits();
        return PERSONALITIES.get((int) Math.floorMod(seed >>> 13, PERSONALITIES.size()));
    }

    static int affinity(String personality, int interaction, boolean child) {
        int index = PERSONALITIES.indexOf(personality);
        int value = index < 0 ? 0 : AFFINITY[index][interaction];
        if (child && (interaction == JOKE || interaction == STORY)) value++;
        return Math.clamp(value, -2, 2);
    }

    /**
     * Ánimo de hoy, de -2 a 2: una tirada por aldeano y día, más alegre si es alegre y más torcido si es gruñón,
     * peor con lluvia o de noche, y movido por cómo le ha ido la charla reciente con este jugador.
     */
    static int mood(ServerLevel level, AbstractVillager villager, String personality, UUID player) {
        return mood(level, villager, personality, player, level.getGameTime());
    }

    static int mood(ServerLevel level, AbstractVillager villager, String personality, UUID player, long now) {
        long day = Math.floorDiv(level.getDayTime(), 24_000L);
        int roll = (int) Math.floorMod(mix(villager.getUUID().getMostSignificantBits()
                ^ villager.getUUID().getLeastSignificantBits() ^ day * 0x9E3779B97F4A7C15L), 10L);
        int mood = roll == 0 ? -2 : roll <= 2 ? -1 : roll <= 6 ? 0 : roll <= 8 ? 1 : 2;
        if (personality.equals("cheerful")) mood++;
        if (personality.equals("grumpy")) mood--;
        if (level.isRaining() && !personality.equals("cheerful")) mood--;
        long time = Math.floorMod(level.getDayTime(), 24_000L);
        if (time >= 13_000 && time < 23_000) mood--;
        var memory = memory(villager.getUUID(), player, now);
        if (memory != null) mood += memory.points / 2;
        return Math.clamp(mood, -2, 2);
    }

    /** Escalones de la amistad que cambian cómo trata el aldeano al jugador. */
    public static final int ENEMY = -50, HOSTILE = -20, FRIEND = 20, CLOSE = 50;
    /** Por encima de esta inquina innata, el aldeano es rencoroso: le cuesta el doble cambiar de opinión. */
    static final int GRUDGE = -30;

    /**
     * Lo que el aldeano piensa del jugador antes de conocerle, porque sí: la mayoría ni fu ni fa, pero algunos le
     * cogen manía y unos pocos le odian sin motivo, y otros le caen bien de entrada. Depende de la pareja
     * aldeano-jugador (siempre la misma) y del carácter: los gruñones y los orgullosos odian más fácilmente, los
     * alegres y los pacientes menos, y los niños son más confiados.
     */
    public static int disposition(UUID villager, UUID player, String personality, boolean child) {
        long seed = mix(villager.getMostSignificantBits() ^ Long.rotateLeft(villager.getLeastSignificantBits(), 21)
                ^ mix(player.getMostSignificantBits() ^ Long.rotateLeft(player.getLeastSignificantBits(), 9)));
        int roll = (int) Math.floorMod(seed, 100L) + switch (personality) {
            case "grumpy" -> -15;
            case "proud" -> -8;
            case "reserved" -> -5;
            case "curious" -> 3;
            case "patient" -> 5;
            case "cheerful" -> 10;
            default -> 0;
        } + (child ? 10 : 0);
        int spread = (int) Math.floorMod(seed >>> 40, 16L);
        if (roll < 8) return -60 + spread;          // le odia sin motivo
        if (roll < 18) return -35 + spread * 13 / 15; // le tiene manía
        if (roll < 30) return -15 + spread * 9 / 15;  // no le cae bien
        if (roll < 75) return -4 + spread / 2;       // le da igual
        if (roll < 92) return 6 + spread / 2;        // le cae bien
        return 20 + spread / 2;                      // le cae genial de entrada
    }

    /** La actitud innata de un aldeano cualquiera hacia el jugador. */
    public static int disposition(AbstractVillager villager, UUID player) {
        var identity = villager instanceof Villager brainy ? MedievalVillagers.identity(brainy)
                : java.util.Optional.<NpcIdentity>empty();
        return disposition(villager.getUUID(), player, personality(villager.getUUID(), identity), child(villager));
    }

    /** Cuánto se encarece lo que el jugador compra según la amistad: el doble de caro es lo máximo. */
    public static double purchaseFactor(int friendship) {
        if (friendship <= ENEMY) return 1.6;
        if (friendship <= HOSTILE) return 1.25;
        if (friendship >= CLOSE) return 0.9;
        return 1;
    }

    /** Cuánto paga el aldeano por lo que el jugador le vende, según la amistad. */
    public static double saleFactor(int friendship) {
        if (friendship <= ENEMY) return 0.6;
        if (friendship <= HOSTILE) return 0.8;
        if (friendship >= CLOSE) return 1.05;
        return 1;
    }

    /**
     * Parte de su mercancía que el aldeano no vende al jugador porque cree que no la merece: las más caras. Un aldeano
     * hostil se guarda la cuarta parte de mayor precio y un enemigo, la mitad.
     */
    public static double refusedShare(int friendship) {
        if (friendship <= ENEMY) return 0.5;
        if (friendship <= HOSTILE) return 0.25;
        return 0;
    }

    /** Si el aldeano se niega a enseñarle un oficio o darle misiones. */
    public static boolean refusesToTeach(int friendship) {
        return friendship <= HOSTILE;
    }

    /** Probabilidad, en %, de que una forma de hablar le siente bien. */
    static int chance(int interaction, int affinity, int mood, int friendship, boolean repeated, int recent) {
        int chance = BASE[interaction] + affinity * 15 + mood * 8 + Math.clamp(friendship / 5, -10, 15);
        if (interaction == CHEER) chance += mood < 0 ? 35 : mood > 0 ? -15 : 0;
        if (friendship <= -20) chance -= 10;
        if (repeated) chance -= 25;
        chance -= 8 * Math.max(0, recent - 3);
        return Math.clamp(chance, 5, 95);
    }

    public static int friendship(ServerPlayer player, AbstractVillager target) {
        if (!(target instanceof Villager villager)) return 0;
        if (Kinfolk.lines(player, villager) != null) return 100;
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        if (resident != null) return NpcLife.relationScore(player, villager);
        var scores = villager.getPersistentData().getCompound(FRIENDSHIP);
        String key = player.getStringUUID();
        return scores.contains(key) ? scores.getInt(key) : disposition(villager, player.getUUID());
    }

    static void changeFriendship(ServerPlayer player, Villager villager, int amount) {
        if (Kinfolk.lines(player, villager) != null) return;
        var resident = NpcPopulation.get(player.serverLevel()).residents.get(villager.getUUID());
        if (resident != null) {
            NpcLife.adjustRelation(player.serverLevel(), resident, player.getUUID(), amount,
                    disposition(villager, player.getUUID()));
            return;
        }
        var data = villager.getPersistentData();
        CompoundTag scores = data.getCompound(FRIENDSHIP);
        String key = player.getStringUUID();
        int score = scores.contains(key) ? scores.getInt(key) : disposition(villager, player.getUUID());
        scores.putInt(key, Math.clamp(score + amount, -100, 100));
        data.put(FRIENDSHIP, scores);
    }

    /** Fija la amistad, sea cual sea la actitud innata; para pruebas y comandos. */
    static void setFriendship(ServerPlayer player, Villager villager, int value) {
        changeFriendship(player, villager, value - friendship(player, villager));
    }

    /** Grupo de saludos según la amistad, la edad y el carácter. */
    static String lines(AbstractVillager target, String personality, int friendship, boolean child) {
        if (!(target instanceof Villager)) return "trader";
        if (friendship <= ENEMY) return "enemy";
        if (friendship <= HOSTILE) return "hostile";
        if (friendship >= 20) return "friend";
        return child ? "child" : personality;
    }

    static DialoguePackets.State state(ServerPlayer player, AbstractVillager target, String personality, boolean child) {
        int friendship = friendship(player, target);
        String kin = Kinfolk.lines(player, target);
        return new DialoguePackets.State(kin != null ? kin : lines(target, personality, friendship, child), personality,
                mood(player.serverLevel(), target, personality, player.getUUID()), friendship);
    }

    static boolean child(AbstractVillager target) {
        if (target instanceof Villager villager) {
            var identity = MedievalVillagers.identity(villager);
            return identity.map(found -> found.years() < 18).orElse(villager.isBaby());
        }
        return false;
    }

    /** El jugador le dice al aldeano una frase de {@link SocialTopics#ALL}. */
    static void interact(ServerPlayer player, AbstractVillager target, int topic) {
        interact(player, target, topic, player.serverLevel().getGameTime());
    }

    /**
     * Decide cómo le sienta la frase, cambia la amistad y le manda la respuesta. Cuenta lo que le gusta esa forma de
     * hablar a su carácter, su ánimo, la amistad, si la frase toca un tema que le encanta o que detesta, si es
     * arriesgada y si ya se la habían dicho hace poco.
     */
    static void interact(ServerPlayer player, AbstractVillager target, int topicIndex, long now) {
        if (!(target instanceof Villager villager) || topicIndex < 0 || topicIndex >= SocialTopics.ALL.size()) return;
        if (talking(villager)) startConversation(villager, player);
        var topic = SocialTopics.ALL.get(topicIndex);
        int interaction = topic.interaction();
        var level = player.serverLevel();
        var identity = MedievalVillagers.identity(villager);
        String personality = personality(villager.getUUID(), identity);
        boolean child = child(villager);
        var memory = MEMORY.computeIfAbsent(villager.getUUID(), ignored -> new HashMap<>())
                .computeIfAbsent(player.getUUID(), ignored -> new Memory());
        memory.forget(now);
        if (!memory.times.isEmpty() && now - memory.times.peekLast() < MIN_GAP) return;
        int outcome;
        int change = 0;
        String lines;
        if (memory.times.size() >= PATIENCE) {
            outcome = DialoguePackets.TIRED;
            lines = "social.medievalrpg.tired";
        } else {
            int friendship = friendship(player, villager);
            int mood = mood(level, villager, personality, player.getUUID(), now);
            int affinity = affinity(personality, interaction, child);
            int recent = memory.times.size();
            var liked = topic.tags().stream().filter(SocialTopics.likes(villager.getUUID())::contains).findFirst();
            var disliked = topic.tags().stream().filter(SocialTopics.dislikes(villager.getUUID())::contains).findFirst();
            int chance = chance(interaction, affinity, mood, friendship, memory.topics.contains(topicIndex), recent);
            chance = topicChance(chance, topic.bonus(), liked.isPresent(), disliked.isPresent(),
                    memory.last == interaction);
            int stake = Math.max(0, topic.stake());
            if (RANDOM.nextInt(100) < chance) {
                outcome = affinity >= 2 || liked.isPresent() ? DialoguePackets.GREAT : DialoguePackets.GOOD;
                change = GAIN[interaction] + Math.max(0, affinity) + topic.stake() + (liked.isPresent() ? 3 : 0);
                if (recent >= 4) change -= 2;
                change = Math.max(1, change);
                memory.points = Math.min(4, memory.points + (outcome == DialoguePackets.GREAT ? 2 : 1));
                lines = liked.map(tag -> "social.medievalrpg.likes." + tag)
                        .orElse("social.medievalrpg." + DialoguePackets.INTERACTIONS.get(interaction) + ".good");
            } else {
                outcome = DialoguePackets.BAD;
                change = -(LOSS[interaction] + stake + (affinity <= -2 ? 1 : 0) + (disliked.isPresent() ? 2 : 0));
                memory.points = Math.max(-4, memory.points - 2);
                lines = disliked.map(tag -> "social.medievalrpg.dislikes." + tag)
                        .orElse("social.medievalrpg." + DialoguePackets.INTERACTIONS.get(interaction) + ".bad");
            }
            if (change > 0 && disposition(villager, player.getUUID()) <= GRUDGE) {
                // Le odia sin motivo y le cuesta mucho cambiar de opinión.
                change = (change + 1) / 2;
            }
            if (friendship <= HOSTILE) {
                // Si le odia, le insulta cuando sale mal, y cuando sale bien lo reconoce a regañadientes.
                lines = outcome == DialoguePackets.BAD ? "social.medievalrpg.insult" : "social.medievalrpg.grudging";
            }
            memory.pointsTick = now;
            memory.last = interaction;
            memory.topics.addLast(topicIndex);
            if (memory.topics.size() > 3) memory.topics.pollFirst();
            memory.times.addLast(now);
            changeFriendship(player, villager, change);
        }
        prune(now);
        PacketDistributor.sendToPlayer(player, new DialoguePackets.Reply(villager.getId(), lines, outcome, change,
                state(player, villager, personality, child)));
    }

    /** Ajusta la probabilidad por la frase concreta: su riesgo y si toca un tema que le encanta o que detesta. */
    static int topicChance(int chance, int bonus, boolean liked, boolean disliked, boolean sameInteraction) {
        chance += bonus + (liked ? 30 : 0) - (disliked ? 35 : 0) - (sameInteraction ? 10 : 0);
        return Math.clamp(chance, 5, 95);
    }

    /** El aldeano deja lo que hace para atender al jugador: se le acerca, se para y le mira mientras hablan. */
    static void startConversation(AbstractVillager villager, ServerPlayer player) {
        TALKING.put(villager.getUUID(), new Conversation(player.getUUID(),
                villager.level().getGameTime() + CONVERSATION_TIMEOUT));
    }

    static void endConversation(AbstractVillager villager, ServerPlayer player) {
        var conversation = TALKING.get(villager.getUUID());
        if (conversation != null && conversation.player().equals(player.getUUID())) {
            TALKING.remove(villager.getUUID());
            stop(villager);
            if (villager instanceof Villager brainy) brainy.getBrain().eraseMemory(MemoryModuleType.LOOK_TARGET);
        }
    }

    /** Si el aldeano está atendiendo a un jugador. */
    public static boolean talking(AbstractVillager villager) {
        return TALKING.containsKey(villager.getUUID());
    }

    /**
     * Cada tick, después de que el aldeano decida qué hacer, se impone la conversación: si el jugador está lejos camina
     * hacia él; si está cerca, se para. Siempre le mira. Acaba si el jugador se va, muere o pasa demasiado tiempo.
     */
    public static void onConversationTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof AbstractVillager villager) || !(villager.level() instanceof ServerLevel level)
                || TALKING.isEmpty()) {
            return;
        }
        var conversation = TALKING.get(villager.getUUID());
        if (conversation == null) return;
        var player = level.getPlayerByUUID(conversation.player());
        double reach = DialoguePackets.REACH + 2;
        if (!villager.isAlive() || player == null || !player.isAlive() || level.getGameTime() > conversation.until()
                || player.distanceToSqr(villager) > reach * reach) {
            TALKING.remove(villager.getUUID());
            stop(villager);
            return;
        }
        if (villager.isSleeping()) return;
        boolean far = player.distanceToSqr(villager) > APPROACH * APPROACH;
        if (villager instanceof Villager brainy) {
            var brain = brainy.getBrain();
            brain.setMemory(MemoryModuleType.LOOK_TARGET, new EntityTracker(player, true));
            if (far) {
                boolean following = brain.getMemory(MemoryModuleType.WALK_TARGET)
                        .filter(walk -> walk.getTarget() instanceof EntityTracker tracker && tracker.getEntity() == player)
                        .isPresent();
                if (!following) {
                    brain.setMemory(MemoryModuleType.WALK_TARGET,
                            new WalkTarget(new EntityTracker(player, false), 0.55F, (int) APPROACH - 1));
                }
            } else {
                stop(villager);
            }
        } else if (far) {
            if (villager.getNavigation().isDone()) villager.getNavigation().moveTo(player, 0.55);
        } else {
            villager.getNavigation().stop();
        }
        villager.getLookControl().setLookAt(player, 30, 30);
    }

    private static void stop(AbstractVillager villager) {
        if (villager instanceof Villager brainy) {
            brainy.getBrain().eraseMemory(MemoryModuleType.WALK_TARGET);
            brainy.getBrain().eraseMemory(MemoryModuleType.PATH);
        }
        villager.getNavigation().stop();
    }

    /** Olvida las charlas viejas para que la memoria no crezca sin fin. */
    private static void prune(long now) {
        if (MEMORY.size() < 256) return;
        MEMORY.values().removeIf(players -> {
            players.values().removeIf(memory -> {
                memory.forget(now);
                return memory.times.isEmpty() && memory.points == 0;
            });
            return players.isEmpty();
        });
    }

    private static Memory memory(UUID villager, UUID player, long now) {
        var players = MEMORY.get(villager);
        var memory = players == null ? null : players.get(player);
        if (memory != null) memory.forget(now);
        return memory;
    }

    private static long mix(long value) {
        value = (value ^ (value >>> 30)) * 0xBF58476D1CE4E5B9L;
        value = (value ^ (value >>> 27)) * 0x94D049BB133111EBL;
        return value ^ (value >>> 31);
    }
}
