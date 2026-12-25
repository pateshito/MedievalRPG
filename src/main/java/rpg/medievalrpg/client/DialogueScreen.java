package rpg.medievalrpg.client;

import net.minecraft.Util;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.network.chat.Component;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.npc.AbstractVillager;
import net.neoforged.neoforge.network.PacketDistributor;
import org.lwjgl.glfw.GLFW;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.networking.DialoguePackets;
import rpg.medievalrpg.npc.NpcVoice;
import rpg.medievalrpg.npc.SocialTopics;

import java.util.ArrayList;
import java.util.List;

/**
 * Conversación con un aldeano: el texto aparece letra a letra mientras el aldeano balbucea con su voz, una sílaba
 * por letra. Un clic sobre el diálogo (o Espacio) muestra la frase entera al instante. Desde «Socializar» se le habla
 * de varias formas; la respuesta y el cambio de amistad los decide el servidor según su carácter y su ánimo.
 */
final class DialogueScreen extends MedievalScreen {
    private static final int TEXT_LINES = 4;
    private static final int BUTTONS_PER_ROW = 4;
    private final DialoguePackets.Open open;
    private final Speech speech;
    private final boolean female;
    private final RandomSource random = RandomSource.create();
    private DialoguePackets.State state;
    private boolean social;
    /** Ya se ha avisado al servidor de que la conversación acaba. */
    private boolean ended;
    /** Frases ofrecidas ahora (índices de {@link SocialTopics#ALL}), o null si se eligen las formas de hablar. */
    private List<Integer> topics;
    private List<Integer> lastTopics = List.of();
    private boolean waiting;
    private boolean tired;
    private int change;
    private long changeTime;
    private String lastKey = "";
    private int lineIndex = -1;

    DialogueScreen(DialoguePackets.Open open) {
        super(heading(open));
        this.open = open;
        var voice = NpcVoice.byId(open.voice());
        this.speech = new Speech(voice, open.race(), open.child() ? 1.2F : 1, open.child() ? 1.15F : 1);
        this.female = voice.female;
        this.state = open.state();
    }

    /** La respuesta del aldeano a lo que le ha dicho el jugador. */
    void reply(DialoguePackets.Reply reply) {
        if (reply.entityId() != open.entityId()) return;
        state = reply.state();
        waiting = false;
        if (reply.outcome() == DialoguePackets.TIRED) {
            tired = true;
            social = false;
            rebuildWidgets();
            sayFrom("social.medievalrpg.tired");
            return;
        }
        change = reply.change();
        changeTime = Util.getMillis();
        sayFrom(reply.lines());
    }

    private static Component heading(DialoguePackets.Open open) {
        Component name = open.name().isEmpty()
                ? Component.translatable("trader".equals(open.state().lines()) ? "dialogue.medievalrpg.wandering_trader"
                        : "dialogue.medievalrpg.villager")
                : Component.literal(open.name());
        return open.years() < 0 ? name : Component.translatable("dialogue.medievalrpg.heading", name, open.years());
    }


    @Override
    protected void init() {
        var buttons = new ArrayList<Component>();
        var presses = new ArrayList<Runnable>();
        if (social && topics != null) {
            for (int topic : topics) {
                buttons.add(Component.translatable(SocialTopics.ALL.get(topic).key()));
                presses.add(() -> interact(topic));
            }
            buttons.add(Component.translatable("social.medievalrpg.button.back"));
            presses.add(() -> {
                topics = null;
                rebuildWidgets();
            });
        } else if (social) {
            for (int i = 0; i < DialoguePackets.INTERACTIONS.size(); i++) {
                int interaction = i;
                buttons.add(Component.translatable("social.medievalrpg.button." + DialoguePackets.INTERACTIONS.get(i)));
                presses.add(() -> offer(interaction));
            }
            buttons.add(Component.translatable("social.medievalrpg.button.back"));
            presses.add(() -> {
                social = false;
                rebuildWidgets();
            });
        } else {
            if (open.offers(DialoguePackets.SOCIAL)) {
                buttons.add(Component.translatable("social.medievalrpg.button.social"));
                presses.add(() -> {
                    social = true;
                    rebuildWidgets();
                });
            } else {
                buttons.add(Component.translatable("dialogue.medievalrpg.chat"));
                presses.add(this::nextLine);
            }
            if (open.offers(DialoguePackets.TRADE)) {
                buttons.add(Component.translatable("dialogue.medievalrpg.trade"));
                presses.add(() -> request(DialoguePackets.TRADE));
            }
            if (open.offers(DialoguePackets.QUESTS)) {
                buttons.add(Component.translatable("dialogue.medievalrpg.quests"));
                presses.add(() -> request(DialoguePackets.QUESTS));
            }
            if (open.offers(DialoguePackets.ERRANDS)) {
                buttons.add(Component.translatable("dialogue.medievalrpg.errands"));
                presses.add(() -> request(DialoguePackets.ERRANDS));
            }
            if (open.offers(DialoguePackets.ROYAL_PASS)) {
                buttons.add(KingScreen.say("pass_button"));
                presses.add(() -> request(DialoguePackets.ROYAL_PASS));
            }
            for (int order : new int[]{DialoguePackets.FOLLOW, DialoguePackets.STAY}) {
                if (!open.offers(order)) continue;
                buttons.add(Component.translatable(order == DialoguePackets.FOLLOW ? "kin.medievalrpg.follow" : "kin.medievalrpg.stay"));
                presses.add(() -> request(order));
            }
            for (int order : new int[]{DialoguePackets.SETTLE, DialoguePackets.ESCORT}) {
                if (!open.offers(order)) continue;
                buttons.add(Component.translatable(order == DialoguePackets.SETTLE ? "hold.medievalrpg.talk.settle" : "hold.medievalrpg.talk.escort"));
                presses.add(() -> request(order));
            }
            if (open.offers(DialoguePackets.FAMILY)) {
                buttons.add(Component.translatable("dialogue.medievalrpg.family"));
                presses.add(() -> request(DialoguePackets.FAMILY));
            }
            buttons.add(Component.translatable("dialogue.medievalrpg.bye"));
            presses.add(this::onClose);
        }
        int count = buttons.size();
        boolean list = social && topics != null;
        int perRow = list ? 1 : social || count > 5 ? BUTTONS_PER_ROW : count;
        int rows = (count + perRow - 1) / perRow;
        panelWidth = Math.min(width - 8, 340);
        panelHeight = infoTop() + 14 + rows * 22 + 6;
        left = (width - panelWidth) / 2;
        top = height - panelHeight - 8;
        int buttonWidth = list ? panelWidth - 28 : Math.min(80, (panelWidth - 28 - 4 * (perRow - 1)) / perRow);
        for (int i = 0; i < count; i++) {
            var press = presses.get(i);
            int row = i / perRow;
            int inRow = Math.min(perRow, count - row * perRow);
            int x = left + panelWidth - 14 - buttonWidth * inRow - 4 * (inRow - 1);
            var button = button(buttons.get(i), ignored -> press.run(), x + (i % perRow) * (buttonWidth + 4),
                    top + infoTop() + 14 + row * 22, buttonWidth, 18);
            if (social && i < count - 1) button.active = !tired;
        }
        if (lineIndex < 0) {
            nextLine();
        } else {
            wrap();
        }
    }

    /** Altura, desde arriba del panel, de la línea con el carácter, el ánimo y la amistad. */
    private static int infoTop() {
        return 12 + TEXT_LINES * 11 + 4 + 4;
    }

    /** Ofrece unas pocas frases al azar de esa forma de hablar, distintas de las de la última vez si se puede. */
    private void offer(int interaction) {
        var pool = new ArrayList<>(SocialTopics.of(interaction));
        List<Integer> chosen;
        int tries = 0;
        do {
            java.util.Collections.shuffle(pool, new java.util.Random(random.nextLong()));
            chosen = List.copyOf(pool.subList(0, Math.min(SocialTopics.OFFERED, pool.size())));
        } while (++tries < 5 && new java.util.HashSet<>(chosen).equals(new java.util.HashSet<>(lastTopics)));
        lastTopics = chosen;
        topics = chosen;
        rebuildWidgets();
    }

    private void interact(int topic) {
        if (waiting || tired) return;
        waiting = true;
        topics = null;
        rebuildWidgets();
        PacketDistributor.sendToServer(new DialoguePackets.Interact(open.entityId(), topic));
    }

    /** Cierra la conversación y pide al servidor la pantalla de la acción (comercio, misiones, familia). */
    private void request(int action) {
        ended = true;
        onClose();
        PacketDistributor.sendToServer(new DialoguePackets.Action(open.entityId(), action));
    }

    /** Elige otro saludo de su repertorio (nunca el mismo dos veces seguidas) y empieza a decirlo. */
    private void nextLine() {
        sayFrom("dialogue.medievalrpg." + state.lines());
    }

    /** Dice una de las frases {@code prefix.0}, {@code prefix.1}... sin repetir la última. */
    private void sayFrom(String prefix) {
        var keys = new ArrayList<String>();
        for (int i = 0; I18n.exists(prefix + "." + i); i++) keys.add(prefix + "." + i);
        if (keys.isEmpty()) {
            say("…");
            return;
        }
        if (keys.size() > 1) keys.remove(lastKey);
        String key = keys.get(random.nextInt(keys.size()));
        lastKey = key;
        lineIndex = 0;
        String player = minecraft != null && minecraft.player != null ? minecraft.player.getName().getString() : "";
        say(Component.translatable(key, player).getString());
    }

    private void say(String line) {
        speech.say(line);
        wrap();
    }

    private void wrap() {
        if (font != null) speech.wrap(font, panelWidth - 32);
    }

    /** Al cerrarse por cualquier motivo (Adiós, Escape, alejarse), el aldeano deja de esperar al jugador. */
    @Override
    public void removed() {
        super.removed();
        if (!ended) {
            ended = true;
            PacketDistributor.sendToServer(new DialoguePackets.Action(open.entityId(), DialoguePackets.END));
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (minecraft == null || minecraft.level == null || minecraft.player == null
                || !(minecraft.level.getEntity(open.entityId()) instanceof AbstractVillager villager) || !villager.isAlive()
                || minecraft.player.distanceToSqr(villager) > DialoguePackets.REACH * DialoguePackets.REACH) {
            onClose();
        }
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (super.mouseClicked(mouseX, mouseY, button)) return true;
        if (mouseX >= left && mouseX < left + panelWidth && mouseY >= top && mouseY < top + panelHeight) {
            if (!speech.finished()) speech.skip();
            return true;
        }
        return false;
    }

    @Override
    public boolean keyPressed(int key, int scanCode, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE && !speech.finished()) {
            speech.skip();
            return true;
        }
        return super.keyPressed(key, scanCode, modifiers);
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        // Solo se oscurece la franja inferior: el aldeano sigue visible en el mundo mientras habla.
        graphics.fillGradient(0, top - 40, width, height, 0x00140D08, 0xB0120B07);
        MedievalGui.panel(graphics, left, top, panelWidth, panelHeight);
        MedievalGui.banner(graphics, font, title, left + 16 + Math.min(150, panelWidth / 2) / 2, top - 8,
                Math.min(150, panelWidth / 2));
        MedievalGui.inset(graphics, left + 10, top + 12, panelWidth - 20, TEXT_LINES * 11 - 4 + 8);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        boolean angry = "hostile".equals(state.lines()) || "enemy".equals(state.lines()) || state.mood() <= -2;
        speech.render(graphics, font, left + 16, top + 17, TEXT_LINES, MedievalGui.INK, angry ? 0.94F : 1);
        if (open.offers(DialoguePackets.SOCIAL)) renderInfo(graphics);
        if (speech.finished() && (Util.getMillis() / 400) % 2 == 0) {
            graphics.drawString(font, "▼", left + panelWidth - 22, top + 12 + TEXT_LINES * 11 - 6, MedievalGui.CRIMSON, false);
        }
    }

    /** Carácter y ánimo a la izquierda; amistad con su barra a la derecha, y lo que acaba de cambiar. */
    private void renderInfo(GuiGraphics graphics) {
        int y = top + infoTop();
        String gender = female ? ".female" : "";
        var personality = Component.translatable(genderKey("social.medievalrpg.personality." + state.personality(), gender));
        var mood = Component.translatable("social.medievalrpg.mood." + (state.mood() + 2));
        graphics.drawString(font, Component.translatable("social.medievalrpg.info", personality, mood), left + 16, y,
                MedievalGui.INK_SOFT, false);
        int friendship = state.friendship();
        var label = Component.translatable(genderKey("social.medievalrpg.friendship." + level(friendship), gender));
        int barWidth = 50;
        int barX = left + panelWidth - 16 - barWidth;
        MedievalGui.bar(graphics, barX, y + 1, barWidth, 6, Math.max(0, friendship) / 100.0);
        int labelX = barX - 6 - font.width(label);
        graphics.drawString(font, label, labelX, y, friendship < 0 ? MedievalGui.CRIMSON : MedievalGui.INK, false);
        long since = Util.getMillis() - changeTime;
        if (change != 0 && since < 2_000) {
            String text = (change > 0 ? "+" : "") + change + " ♥";
            int rise = (int) (since / 120);
            graphics.drawString(font, text, barX + barWidth - font.width(text), y - 10 - rise,
                    change > 0 ? 0xFF2E7D32 : MedievalGui.CRIMSON, false);
        }
    }

    private static String genderKey(String key, String gender) {
        return !gender.isEmpty() && I18n.exists(key + gender) ? key + gender : key;
    }

    /** Escalón de amistad: 0 enemigo, 1 hostil, 2 desconocido, 3 conocido, 4 amigo, 5 buen amigo, 6 mejor amigo. */
    static int level(int friendship) {
        if (friendship <= -50) return 0;
        if (friendship <= -20) return 1;
        if (friendship < 5) return 2;
        if (friendship < 20) return 3;
        if (friendship < 50) return 4;
        if (friendship < 80) return 5;
        return 6;
    }
}
