package rpg.medievalrpg.client;

import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.Villager;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.family.Genes;
import rpg.medievalrpg.networking.KinPackets;
import rpg.medievalrpg.networking.KinPackets.Person;
import rpg.medievalrpg.npc.Families;
import rpg.medievalrpg.npc.Kinfolk;
import rpg.medievalrpg.registry.ModAttachments;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The tree of the family of the player, which can be dragged about, and what each of them is like and may be asked. */
final class KinScreen extends MedievalScreen {
    private static final String KEY = "kin.medievalrpg.";
    private static final int CARD = 72, HIGH = 24, GAP = 8, COUPLE = 6, ROW = 48, SIDE = 156;
    private static final int LINE = 0xFF8A5F2C;

    private record Spot(int x, int y) {}

    private KinPackets.State state;
    private final Map<UUID, Spot> spots = new HashMap<>();
    private int treeWidth, treeHeight;
    private double panX, panY;
    private boolean moved;
    @Nullable private UUID chosen;
    @Nullable private Villager portrait;
    /** Saying goodbye takes two presses. */
    private boolean sure;

    private KinScreen(KinPackets.State state) {
        super(Component.translatable(KEY + "title", state.surname()));
        this.state = state;
        chosen = Minecraft.getInstance().player == null ? null : Minecraft.getInstance().player.getUUID();
        arrange();
    }

    static void receive(KinPackets.State state) {
        var minecraft = Minecraft.getInstance();
        if (minecraft.screen instanceof KinScreen open) {
            open.state = state;
            open.arrange();
            open.portrait = null;
            open.sure = false;
            open.rebuildWidgets();
        } else if (state.show()) {
            minecraft.setScreen(new KinScreen(state));
        }
    }

    /** Chooses who is shown on the right; for the pictures of the tour too. */
    void choose(@Nullable UUID who) {
        chosen = who;
        portrait = null;
        sure = false;
        rebuildWidgets();
    }

    /** Shows the child number {@code which} of the players. */
    void chooseChild(int which) {
        state.people().stream().filter(person -> person.age() == 1 && person.parentA().isPresent()).skip(which).findFirst().ifPresent(person -> choose(person.id()));
    }

    @Nullable
    private Person person(@Nullable UUID id) {
        for (var person : state.people()) if (person.id().equals(id)) return person;
        return null;
    }

    // ---- the tree

    /** A row for each generation: couples side by side, and children under their parents as far as there is room. */
    private void arrange() {
        spots.clear();
        int least = state.people().stream().mapToInt(Person::age).min().orElse(0), most = state.people().stream().mapToInt(Person::age).max().orElse(0);
        for (int age = Math.min(0, least); age <= most; age++) {
            var units = new ArrayList<List<Person>>();
            var seen = new ArrayList<UUID>();
            for (var person : state.people()) {
                if (person.age() != age || seen.contains(person.id())) continue;
                var unit = new ArrayList<>(List.of(person));
                seen.add(person.id());
                var partner = person.partner().map(this::person).orElse(null);
                if (partner != null && partner.age() == age && !seen.contains(partner.id())) {
                    unit.add(partner);
                    seen.add(partner.id());
                }
                units.add(unit);
            }
            var wanted = new HashMap<List<Person>, Double>();
            for (var unit : units) wanted.put(unit, wanted(unit));
            units.sort(java.util.Comparator.comparingDouble(wanted::get));
            int row = (age - least) * ROW;
            double total = 0;
            for (var unit : units) total += width(unit) + GAP;
            double next = Double.NEGATIVE_INFINITY, loose = -total / 2;
            for (var unit : units) {
                double centre = wanted.get(unit);
                double x = Math.max(next, centre == Double.MAX_VALUE ? Math.max(next, loose) : centre - siblings(units, unit, wanted) / 2.0);
                for (int i = 0; i < unit.size(); i++) spots.put(unit.get(i).id(), new Spot((int) x + i * (CARD + COUPLE), row));
                next = x + width(unit) + GAP;
            }
        }
        int left = spots.values().stream().mapToInt(Spot::x).min().orElse(0), right = spots.values().stream().mapToInt(Spot::x).max().orElse(0) + CARD;
        spots.replaceAll((id, spot) -> new Spot(spot.x() - left, spot.y()));
        treeWidth = right - left;
        treeHeight = (most - least) * ROW + HIGH;
    }

    private static int width(List<Person> unit) {
        return unit.size() * CARD + (unit.size() - 1) * COUPLE;
    }

    /** How wide those with the same parents are, for the first of them to start half of it to the left. */
    private static int siblings(List<List<Person>> units, List<Person> unit, Map<List<Person>, Double> wanted) {
        int sum = -GAP;
        for (var other : units) if (wanted.get(other).equals(wanted.get(unit))) sum += width(other) + GAP;
        return sum;
    }

    /** The middle of the parents of a couple, or the largest number if they are not in the tree. */
    private double wanted(List<Person> unit) {
        for (var one : unit) {
            var middle = middle(one);
            if (middle != null) return middle.x();
        }
        return Double.MAX_VALUE;
    }

    /** Where the line to {@code child} starts. */
    @Nullable
    private Spot middle(Person child) {
        var a = child.parentA().map(spots::get).orElse(null);
        var b = child.parentB().map(spots::get).orElse(null);
        if (a == null && b == null) return null;
        if (a == null || b == null || a.y() != b.y()) {
            var one = a == null ? b : a;
            return new Spot(one.x() + CARD / 2, one.y() + HIGH);
        }
        return new Spot((a.x() + b.x() + CARD) / 2, a.y() + (Math.abs(a.x() - b.x()) == CARD + COUPLE ? HIGH / 2 : HIGH));
    }

    // ---- the window

    @Override
    protected void init() {
        layout(440, 246);
        if (!moved) {
            panX = (treeWide() - treeWidth) / 2.0;
            panY = Math.max(8, (treeHigh() - treeHeight) / 2.0);
        }
        int foot = top + panelHeight - 28;
        var child = button(Component.translatable(KEY + "have_child"), pressed -> act(KinPackets.CHILD), left + 12, foot, 82, 20);
        child.active = state.childProblem().isEmpty();
        child.setTooltip(Tooltip.create(why(state.childProblem(), "have_child.about")));
        var adopt = button(Component.translatable(KEY + "adopt"), pressed -> act(KinPackets.ADOPT), left + 98, foot, 62, 20);
        adopt.active = state.adoptProblem().isEmpty();
        adopt.setTooltip(Tooltip.create(why(state.adoptProblem(), "adopt.about")));
        button(Component.translatable("gui.done"), pressed -> onClose(), left + panelWidth - 12 - 70, foot, 70, 20);
        var person = person(chosen);
        if (person == null || person.identity().isEmpty() || person.state() == KinPackets.GONE || person.years() < 18) return;
        int x = side() + 4, wide = (SIDE - 12) / 2, y = top + panelHeight - 82;
        boolean along = person.state() == KinPackets.ALONG;
        var order = button(Component.translatable(KEY + (along ? "stay" : "follow")), pressed -> act(along ? KinPackets.STAY : KinPackets.FOLLOW), x, y, wide, 18);
        order.active = person.state() != KinPackets.WOUNDED;
        var trade = button(Kinfolk.trade(person.trade()), pressed -> act(KinPackets.TRADE), x + wide + 4, y, wide, 18);
        trade.setTooltip(Tooltip.create(Component.translatable(KEY + "trade.about")));
        button(Component.translatable(KEY + "undress"), pressed -> act(KinPackets.UNDRESS), x, y + 21, wide, 18).setTooltip(Tooltip.create(Component.translatable(KEY + "undress.about")));
        button(Component.translatable(KEY + (sure ? "farewell_sure" : "farewell_button")), pressed -> {
            if (sure) act(KinPackets.FAREWELL);
            sure = !sure;
            rebuildWidgets();
        }, x + wide + 4, y + 21, wide, 18).setTooltip(Tooltip.create(Component.translatable(KEY + "farewell.about")));
    }

    private Component why(String problem, String about) {
        if (problem.isEmpty()) return Component.translatable(KEY + about, Families.BREAD);
        return problem.equals("beds") ? Component.translatable(KEY + "problem.beds", state.needed() + 1, state.beds()) : Component.translatable(KEY + "problem." + problem, Families.BREAD);
    }

    private void act(int action) {
        PacketDistributor.sendToServer(new KinPackets.Act(action, chosen == null ? Util.NIL_UUID : chosen));
    }

    private int side() {
        return left + panelWidth - 12 - SIDE;
    }

    private int treeWide() {
        return panelWidth - 28 - SIDE;
    }

    private int treeHigh() {
        return panelHeight - 66;
    }

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        MedievalGui.inset(graphics, left + 12, top + 16, treeWide(), treeHigh());
        MedievalGui.inset(graphics, side(), top + 16, SIDE, panelHeight - 52);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        int x = left + 12, y = top + 16;
        graphics.enableScissor(x + 3, y + 3, x + treeWide() - 3, y + treeHigh() - 3);
        for (var person : state.people()) lines(graphics, person);
        Person under = null;
        for (var person : state.people()) {
            boolean over = person == at(mouseX, mouseY);
            if (over) under = person;
            card(graphics, person, over);
        }
        graphics.disableScissor();
        var home = !state.home() ? Component.translatable(KEY + "status.no_home") : Component.translatable(KEY + "status", state.beds(), state.needed());
        graphics.drawString(font, font.plainSubstrByWidth(home.getString(), treeWide()), x + 2, y + treeHigh() + 4, state.home() && state.beds() >= state.needed() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON, false);
        if (treeWidth > treeWide() - 8 || treeHeight > treeHigh() - 8) {
            var hint = Component.translatable(KEY + "drag");
            graphics.drawString(font, hint, x + treeWide() - 5 - font.width(hint), y + 5, MedievalGui.INK_SOFT, false);
        }
        if (state.expected() > 0) graphics.drawString(font, Component.translatable(KEY + "status.expected", state.expected()), left + 166, top + panelHeight - 22, MedievalGui.CRIMSON, false);
        detail(graphics, mouseX, mouseY);
        if (under != null && font.width(under.name()) > CARD - 18) graphics.renderTooltip(font, Component.literal(under.name()), mouseX, mouseY);
    }

    private int screenX(Spot spot) {
        return left + 12 + (int) panX + spot.x();
    }

    private int screenY(Spot spot) {
        return top + 16 + (int) panY + spot.y();
    }

    private void lines(GuiGraphics graphics, Person person) {
        var spot = spots.get(person.id());
        var partner = person.partner().map(spots::get).orElse(null);
        if (partner != null && partner.y() == spot.y() && partner.x() > spot.x()) graphics.hLine(screenX(spot) + CARD, screenX(partner), screenY(spot) + HIGH / 2, MedievalGui.CRIMSON);
        var from = middle(person);
        if (from == null) return;
        int x = screenX(from), y = screenY(from), to = screenX(spot) + CARD / 2, end = screenY(spot), bend = end - (ROW - HIGH) / 2;
        graphics.vLine(x, y, bend, LINE);
        graphics.hLine(Math.min(x, to), Math.max(x, to), bend, LINE);
        graphics.vLine(to, bend, end, LINE);
    }

    private void card(GuiGraphics graphics, Person person, boolean over) {
        var spot = spots.get(person.id());
        int x = screenX(spot), y = screenY(spot);
        boolean here = person.state() <= KinPackets.WOUNDED;
        graphics.fill(x, y, x + CARD, y + HIGH, person.id().equals(chosen) ? MedievalGui.CRIMSON : over ? MedievalGui.GOLD : LINE);
        graphics.fill(x + 1, y + 1, x + CARD - 1, y + HIGH - 1, person.state() == KinPackets.PLAYER ? 0xFFF3D58A : here ? 0xFFF3E3BE : 0xFFCDB996);
        graphics.fill(x + 1, y + 1, x + 4, y + HIGH - 1, colour(person.state()));
        String name = person.name().split(" ")[0];
        graphics.drawString(font, font.plainSubstrByWidth(name, CARD - 10), x + 7, y + 3, here ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
        var small = person.state() == KinPackets.PLAYER ? Component.translatable(KEY + "player") : person.state() == KinPackets.DEAD ? Component.literal("†") : Component.translatable(KEY + "years", person.years());
        graphics.drawString(font, font.plainSubstrByWidth(small.getString(), CARD - 10), x + 7, y + 13, MedievalGui.INK_SOFT, false);
    }

    private static int colour(int state) {
        return switch (state) {
            case KinPackets.PLAYER -> MedievalGui.GOLD;
            case KinPackets.HOME -> 0xFF4F8A3C;
            case KinPackets.ALONG -> 0xFF3C6FA0;
            case KinPackets.WOUNDED -> 0xFFB5332A;
            default -> 0xFF8D8272;
        };
    }

    /** The one on the right: their body, whose each part is, and their gifts. */
    private void detail(GuiGraphics graphics, int mouseX, int mouseY) {
        var person = person(chosen);
        int x = side(), middle = x + SIDE / 2, y = top + 22;
        if (person == null) {
            MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "choose"), middle, y + 40, SIDE - 16, MedievalGui.INK_SOFT);
            return;
        }
        MedievalGui.centered(graphics, font, Component.literal(font.plainSubstrByWidth(person.name(), SIDE - 10)), middle, y, MedievalGui.CRIMSON);
        y += 11;
        var identity = person.identity().orElse(null);
        if (identity == null) {
            MedievalGui.centered(graphics, font, Component.translatable("character.medievalrpg.races." + person.race().getPath()), middle, y, MedievalGui.INK);
            MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "state." + person.state()), middle, y + 14, SIDE - 16, MedievalGui.INK_SOFT);
            if (person.state() == KinPackets.PLAYER && person.partner().isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "single"), middle, y + 40, SIDE - 16, MedievalGui.INK_SOFT);
            return;
        }
        MedievalGui.centered(graphics, font, Component.translatable(KEY + "state." + person.state()), middle, y, MedievalGui.INK_SOFT);
        y += 12;
        var body = portrait(person);
        if (body != null) {
            int size = (int) (52 / Math.max(0.5F, body.getBbHeight() / body.getScale()) / body.getScale());
            InventoryScreen.renderEntityInInventoryFollowsMouse(graphics, x + 4, y, x + 56, y + 66, size, 0.0625F, mouseX, mouseY, body);
        }
        var genes = identity.genes().orElse(null);
        if (genes == null) return;
        for (int part = 0; part < Genes.PARTS; part++) {
            graphics.drawString(font, font.plainSubstrByWidth(Component.translatable(KEY + "part_label." + Genes.PART_NAMES.get(part)).getString(), SIDE - 62), x + 59, y + part * 17, MedievalGui.INK_SOFT, false);
            graphics.drawString(font, font.plainSubstrByWidth(Families.race(genes.part(part)).getString(), SIDE - 64), x + 61, y + part * 17 + 8, MedievalGui.INK, false);
        }
        y += 71;
        for (var gift : genes.gifts()) {
            boolean over = mouseX >= x + 4 && mouseX < x + SIDE - 4 && mouseY >= y && mouseY < y + 11;
            graphics.drawString(font, font.plainSubstrByWidth("★ " + gift.title().getString(), SIDE - 12), x + 7, y + 1, over ? MedievalGui.CRIMSON : MedievalGui.INK, false);
            if (over) graphics.renderTooltip(font, font.split(gift.about(), 180), mouseX, mouseY);
            y += 11;
        }
    }

    @Nullable
    private Villager portrait(Person person) {
        if (portrait == null && minecraft != null && minecraft.level != null) {
            portrait = EntityType.VILLAGER.create(minecraft.level);
            if (portrait == null) return null;
            portrait.setUUID(person.id());
            portrait.setData(ModAttachments.NPC_IDENTITY, person.identity());
            if (person.years() < 18) portrait.setAge(-1_000_000);
            // With what they carry, if they are near.
            for (var near : minecraft.level.entitiesForRendering()) if (near instanceof Villager real && near.getUUID().equals(person.id())) {
                for (var slot : net.minecraft.world.entity.EquipmentSlot.values()) portrait.setItemSlot(slot, real.getItemBySlot(slot));
            }
        }
        return portrait;
    }

    // ---- the mouse

    @Nullable
    private Person at(double mouseX, double mouseY) {
        if (!inTree(mouseX, mouseY)) return null;
        for (var person : state.people()) {
            var spot = spots.get(person.id());
            if (mouseX >= screenX(spot) && mouseX < screenX(spot) + CARD && mouseY >= screenY(spot) && mouseY < screenY(spot) + HIGH) return person;
        }
        return null;
    }

    private boolean inTree(double mouseX, double mouseY) {
        return mouseX >= left + 15 && mouseX < left + 9 + treeWide() && mouseY >= top + 19 && mouseY < top + 13 + treeHigh();
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        var person = at(mouseX, mouseY);
        if (person == null) return super.mouseClicked(mouseX, mouseY, button);
        choose(person.id());
        return true;
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double byX, double byY) {
        if (!inTree(mouseX, mouseY)) return super.mouseDragged(mouseX, mouseY, button, byX, byY);
        pan(byX, byY);
        return true;
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double byX, double byY) {
        pan(hasShiftDown() ? byY * 24 : byX * 24, hasShiftDown() ? 0 : byY * 24);
        return true;
    }

    private void pan(double byX, double byY) {
        moved = true;
        panX = Math.clamp(panX + byX, Math.min(20, treeWide() - 40.0 - treeWidth), Math.max(treeWide() - 20.0 - treeWidth, 40));
        panY = Math.clamp(panY + byY, Math.min(8, treeHigh() - 20.0 - treeHeight), Math.max(treeHigh() - 12.0 - treeHeight, 20));
    }
}
