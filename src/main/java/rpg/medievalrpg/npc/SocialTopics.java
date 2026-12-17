package rpg.medievalrpg.npc;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

/**
 * Las frases concretas que el jugador puede decirle a un aldeano. Cada forma de hablar
 * ({@link rpg.medievalrpg.networking.DialoguePackets#INTERACTIONS}) tiene ocho, y la conversación ofrece unas pocas al
 * azar cada vez. Cada frase toca uno o dos temas: a cada aldeano le encantan dos y detesta otros dos, sorteados a
 * partir de su UUID. Algunas frases son arriesgadas: salen bien menos a menudo, pero ganan (o pierden) más amistad.
 * Se comparte entre cliente (que elige cuáles ofrecer) y servidor (que decide cómo le sientan).
 */
public final class SocialTopics {
    public static final List<String> TAGS = List.of("food", "work", "family", "adventure", "nature", "gossip", "faith",
            "money", "animals", "music");
    /** Frases que se ofrecen a la vez de cada forma de hablar. */
    public static final int OFFERED = 4;

    /**
     * Una frase: {@code bonus} suma a la probabilidad de que salga bien, {@code stake} a la amistad que se gana o se
     * pierde (las arriesgadas tienen {@code bonus} negativo y {@code stake} positivo).
     */
    public record Topic(String id, int interaction, int bonus, int stake, List<String> tags) {
        public String key() {
            return "social.medievalrpg.topic." + id;
        }
    }

    public static final List<Topic> ALL = List.of(
            // Charlar
            topic("chat.weather", 0, 0, 0, "nature"),
            topic("chat.harvest", 0, 0, 0, "food", "work"),
            topic("chat.village", 0, 0, 0, "gossip"),
            topic("chat.food", 0, 0, 0, "food"),
            topic("chat.festival", 0, 0, 0, "music", "faith"),
            topic("chat.animals", 0, 0, 0, "animals", "nature"),
            topic("chat.prices", 0, -5, 1, "money"),
            topic("chat.travel", 0, 0, 0, "adventure"),
            // Bromear
            topic("joke.chicken", 1, 0, 0, "animals", "food"),
            topic("joke.knight", 1, 0, 0, "adventure"),
            topic("joke.friar", 1, -10, 2, "faith"),
            topic("joke.smith", 1, 0, 0, "work"),
            topic("joke.tax", 1, 0, 0, "money"),
            topic("joke.self", 1, 5, -1, "adventure"),
            topic("joke.miller", 1, -15, 3, "gossip"),
            topic("joke.pig", 1, 0, 0, "animals", "music"),
            // Halagar
            topic("compliment.looks", 2, 0, 0),
            topic("compliment.work", 2, 0, 0, "work"),
            topic("compliment.home", 2, 0, 0, "family"),
            topic("compliment.cooking", 2, 0, 0, "food"),
            topic("compliment.advice", 2, 5, -1),
            topic("compliment.family", 2, 0, 0, "family"),
            topic("compliment.voice", 2, 0, 0, "music"),
            topic("compliment.clothes", 2, -5, 1, "money"),
            // Contar algo
            topic("story.dragon", 3, -10, 2, "adventure"),
            topic("story.skeletons", 3, 0, 0, "adventure"),
            topic("story.treasure", 3, 0, 0, "money", "adventure"),
            topic("story.forest", 3, 0, 0, "nature", "animals"),
            topic("story.capital", 3, 0, 0, "gossip"),
            topic("story.shrine", 3, 0, 0, "faith"),
            topic("story.feast", 3, 0, 0, "food", "music"),
            topic("story.wolf", 3, 0, 0, "animals"),
            // Preguntar
            topic("ask.day", 4, 5, -1),
            topic("ask.family", 4, 0, 0, "family"),
            topic("ask.work", 4, 0, 0, "work"),
            topic("ask.dream", 4, 0, 0, "adventure"),
            topic("ask.past", 4, 0, 0, "gossip"),
            topic("ask.gods", 4, -10, 2, "faith"),
            topic("ask.money", 4, -15, 1, "money"),
            topic("ask.dish", 4, 0, 0, "food"),
            // Animar
            topic("cheer.tomorrow", 5, 0, 0),
            topic("cheer.here", 5, 5, 0, "family"),
            topic("cheer.walk", 5, 0, 0, "nature"),
            topic("cheer.song", 5, -5, 2, "music"),
            topic("cheer.meal", 5, 0, 0, "food"),
            topic("cheer.gods", 5, 0, 0, "faith"),
            topic("cheer.joke", 5, -5, 1, "gossip"),
            topic("cheer.cat", 5, 0, 0, "animals"));

    private SocialTopics() {}

    private static Topic topic(String id, int interaction, int bonus, int stake, String... tags) {
        return new Topic(id, interaction, bonus, stake, List.of(tags));
    }

    /** Índices en {@link #ALL} de las frases de una forma de hablar. */
    public static List<Integer> of(int interaction) {
        var found = new ArrayList<Integer>();
        for (int i = 0; i < ALL.size(); i++) {
            if (ALL.get(i).interaction() == interaction) found.add(i);
        }
        return found;
    }

    /** Los dos temas que le encantan al aldeano. */
    public static List<String> likes(UUID id) {
        var order = order(id);
        return List.of(order.get(0), order.get(1));
    }

    /** Los dos temas que detesta. */
    public static List<String> dislikes(UUID id) {
        var order = order(id);
        return List.of(order.get(2), order.get(3));
    }

    /** Los temas barajados con una semilla propia del aldeano. */
    private static List<String> order(UUID id) {
        var tags = new ArrayList<>(TAGS);
        long seed = id.getMostSignificantBits() * 0x9E3779B97F4A7C15L ^ id.getLeastSignificantBits();
        for (int i = tags.size() - 1; i > 0; i--) {
            seed = seed * 6364136223846793005L + 1442695040888963407L;
            int j = (int) Math.floorMod(seed >>> 33, (long) (i + 1));
            var swap = tags.get(i);
            tags.set(i, tags.get(j));
            tags.set(j, swap);
        }
        return tags;
    }
}
