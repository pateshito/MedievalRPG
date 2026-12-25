package rpg.medievalrpg.client;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.network.PacketDistributor;
import org.jetbrains.annotations.Nullable;
import rpg.medievalrpg.client.gui.MedievalEditBox;
import rpg.medievalrpg.client.gui.MedievalGui;
import rpg.medievalrpg.client.gui.MedievalScreen;
import rpg.medievalrpg.hold.Kind;
import rpg.medievalrpg.hold.Rank;
import rpg.medievalrpg.networking.HoldPackets;
import rpg.medievalrpg.networking.HoldPackets.House;
import rpg.medievalrpg.networking.HoldPackets.Person;
import rpg.medievalrpg.networking.HoldPackets.View;
import rpg.medievalrpg.village.Culture;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** The table of a village: how it is, who lives there, what there is, what is being built and what its lord decides. */
final class HoldScreen extends MedievalScreen {
    private static final String KEY = "hold.medievalrpg.";
    private static final String[] TABS = {"village", "people", "houses", "works", "rule"};
    private static final UUID NONE = new UUID(0, 0);
    private static final int ROW = 20, LINE = 13;

    private View view;
    private static int tab;
    private int scroll;
    @Nullable private UUID chosen;
    private int plan;
    private Culture.Habitat style = Culture.Habitat.TOWNS;
    private String helper = "", name = "", farewell = "";
    private boolean sure;

    private HoldScreen(View view) {
        super(Component.literal(view.name()));
        this.view = view;
        name = view.name();
        for (var one : Culture.Habitat.values()) if (one.getSerializedName().equals(view.style())) style = one;
    }

    static void receive(View view) {
        var game = Minecraft.getInstance();
        if (game.screen instanceof HoldScreen open) {
            open.view = view;
            open.rebuildWidgets();
        } else if (view.opens() && game.player != null && game.screen == null) game.setScreen(new HoldScreen(view));
    }

    /** For the tours. */
    static void show(int which) {
        tab = which;
        if (Minecraft.getInstance().screen instanceof HoldScreen open) {
            open.scroll = 0;
            open.rebuildWidgets();
        }
    }

    private int number(int which) {
        return which < view.numbers().length ? view.numbers()[which] : 0;
    }

    private Rank rank() {
        return Rank.byId(number(HoldPackets.RANK));
    }

    private boolean lord() {
        return number(HoldPackets.LORD) == 1;
    }

    private void order(int action, UUID who, int value, String text) {
        PacketDistributor.sendToServer(new HoldPackets.Order(action, who, value, text));
    }

    @Override
    protected Component heading() {
        return Component.literal(view.name());
    }

    private static Component kind(int which) {
        return Component.translatable(KEY + "kind." + Kind.byId(which).getSerializedName());
    }

    private List<Person> people() {
        return view.people().stream().sorted(Comparator.comparingInt((Person one) -> one.role() < 0 ? 99 : one.role()).thenComparing(Person::name)).toList();
    }

    private List<House> houses() {
        return view.houses().stream().sorted(Comparator.comparing((House one) -> one.lacks().isEmpty()).thenComparingInt(House::kind)).toList();
    }

    @Nullable
    private Person person() {
        for (var one : view.people()) if (one.id().equals(chosen)) return one;
        return null;
    }

    // ---- measures

    private int body() {
        return top + 38;
    }

    private int foot() {
        return top + panelHeight - 30;
    }

    private int rows() {
        return (foot() - 6 - body() - 4) / ROW;
    }

    private int size() {
        return tab == 1 ? view.people().size() : tab == 2 ? view.houses().size() : 0;
    }

    /** Where the list of people ends and the one who is chosen begins. */
    private int split() {
        return left + 12 + (panelWidth - 24) * 56 / 100;
    }

    @Override
    protected void init() {
        layout(420, 246);
        scroll = Math.clamp(scroll, 0, Math.max(0, size() - rows()));
        int wide = (panelWidth - 24) / TABS.length;
        for (int k = 0; k < TABS.length; k++) {
            int which = k;
            button(Component.translatable(KEY + "tab." + TABS[k]), pressed -> {
                tab = which;
                scroll = 0;
                sure = false;
                rebuildWidgets();
            }, left + 12 + k * wide, top + 14, wide - 2, 18).tab(tab == k);
        }
        button(Component.translatable("gui.done"), pressed -> onClose(), left + panelWidth - 12 - 54, foot() + 2, 54, 20);
        switch (tab) {
            case 0 -> village();
            case 1 -> folk();
            case 3 -> works();
            case 4 -> rule();
            default -> {}
        }
    }

    private void village() {
        var collect = button(Component.translatable(KEY + "collect"), pressed -> order(HoldPackets.COLLECT, NONE, 0, ""), left + 12, foot() + 2, 92, 20);
        collect.active = view.copper() > 0 || number(HoldPackets.GOODS) > 0;
        collect.setTooltip(Tooltip.create(Component.translatable(KEY + "collect.about")));
        var feast = button(Component.translatable(KEY + "feast"), pressed -> order(HoldPackets.FEAST, NONE, 0, ""), left + 108, foot() + 2, 92, 20);
        String why = view.notes().get(1);
        feast.active = why.isEmpty();
        feast.setTooltip(Tooltip.create(why.isEmpty() ? Component.translatable(KEY + "feast.about", number(HoldPackets.FEAST_PRICE), number(HoldPackets.FOLK)) : Component.translatable(KEY + "no.feast." + why)));
    }

    private void folk() {
        var one = person();
        if (one == null) return;
        int x = split() + 6, wide = left + panelWidth - 12 - x - 5, y = body() + 74;
        if ((one.state() & 4) == 0) {
            // What there is room for, and what they do now.
            var jobs = new ArrayList<Integer>();
            jobs.add(-1);
            for (var house : view.houses()) if (house.lacks().isEmpty() && house.kind() != Kind.HOUSE.ordinal() && house.room() > 0 && (house.there() < house.room() || house.kind() == one.role()) && !jobs.contains(house.kind())) jobs.add(house.kind());
            int each = (wide - 2) / 2;
            for (int k = 0; k < jobs.size() && k < 10; k++) {
                int job = jobs.get(k);
                button(job < 0 ? Component.translatable(KEY + "rest") : kind(job), pressed -> order(HoldPackets.ASSIGN, one.id(), job, ""), x + k % 2 * (each + 2), y + k / 2 * 17, each, 16).selected(job == one.role()).active = job != one.role();
            }
        }
        if (one.role() == Kind.BARRACKS.ordinal() && (one.state() & 1) == 0) {
            button(Component.translatable(KEY + ((one.state() & 2) != 0 ? "talk.back" : "talk.escort")), pressed -> order(HoldPackets.ESCORT, one.id(), 0, ""), left + 12, foot() + 2, 110, 20);
        }
        button(Component.translatable(KEY + (sure ? "sure" : "dismiss")), pressed -> {
            if (sure) {
                order(HoldPackets.DISMISS, one.id(), 0, "");
                chosen = null;
            }
            sure = !sure;
            rebuildWidgets();
        }, left + 126, foot() + 2, 90, 20).setTooltip(Tooltip.create(Component.translatable(KEY + "dismiss.about")));
    }

    private static final Kind[] PLANS = {Kind.HOUSE, Kind.STORE, Kind.LUMBER, Kind.SMITHY, Kind.MINE, Kind.MARKET, Kind.INN, Kind.BARRACKS, Kind.HEALER, Kind.SCHOOL, Kind.BUILDER};

    private void works() {
        int each = (panelWidth - 34) / 4;
        for (int k = 0; k < PLANS.length; k++) {
            int which = k;
            button(kind(PLANS[k].ordinal()), pressed -> {
                plan = which;
                rebuildWidgets();
            }, left + 16 + k % 4 * each, body() + 16 + k / 4 * 19, each - 2, 18).selected(plan == k).active = plan != k;
        }
        var styles = Culture.Habitat.values();
        button(Component.translatable(KEY + "style." + style.getSerializedName()), pressed -> {
            style = styles[(style.ordinal() + 1) % styles.length];
            rebuildWidgets();
        }, left + 110, body() + 80, 150, 18).setTooltip(Tooltip.create(Component.translatable(KEY + "style.about")));
        var draw = button(Component.translatable(KEY + "works.draw"), pressed -> {
            order(HoldPackets.PLAN, NONE, PLANS[plan].ordinal(), style.getSerializedName());
            onClose();
        }, left + 12, foot() + 2, 110, 20);
        draw.active = number(HoldPackets.WORK) == -1;
        draw.setTooltip(Tooltip.create(Component.translatable(KEY + (number(HoldPackets.WORK) == -2 ? "no.works.nobody" : "works.draw.about"))));
    }

    private void rule() {
        int x = left + 16, half = (panelWidth - 24) / 2;
        if (!view.asks().isEmpty()) {
            button(Component.translatable(KEY + "deliver"), pressed -> order(HoldPackets.DELIVER, NONE, 0, ""), x, body() + 72, 90, 18).active = number(HoldPackets.READY) == 1;
        }
        button(Component.translatable(KEY + "banner"), pressed -> order(HoldPackets.BANNER, NONE, 0, ""), x + 96, body() + 72, 84, 18).setTooltip(Tooltip.create(Component.translatable(KEY + "banner.about")));
        if (!lord()) return;
        var called = addRenderableWidget((EditBox) new MedievalEditBox(font, x, body() + 110, half - 76, 18, Component.translatable(KEY + "name")));
        called.setMaxLength(28);
        called.setValue(name);
        called.setResponder(text -> name = text);
        button(Component.translatable(KEY + "rename"), pressed -> order(HoldPackets.RENAME, NONE, 0, name), x + half - 74, body() + 109, 62, 20);
        int right = left + 12 + half + 6;
        var friend = addRenderableWidget((EditBox) new MedievalEditBox(font, right, body() + 16, half - 72, 18, Component.translatable(KEY + "helper.name")));
        friend.setMaxLength(16);
        friend.setValue(helper);
        friend.setResponder(text -> helper = text);
        button(Component.translatable(KEY + "helper.add"), pressed -> {
            order(HoldPackets.HELPER, NONE, 0, helper);
            helper = "";
        }, right + half - 70, body() + 15, 56, 20);
        for (int k = 0; k < view.helpers().size(); k++) {
            var one = view.helpers().get(k);
            button(Component.literal("×"), pressed -> order(HoldPackets.UNHELP, one.id(), 0, ""), right + half - 32, body() + 39 + k * 14, 16, 13);
        }
        var leave = button(Component.translatable(KEY + "abandon"), pressed -> {
            if (!sure) {
                sure = true;
                rebuildWidgets();
            } else order(HoldPackets.ABANDON, NONE, 0, farewell);
        }, left + 12, foot() + 2, 110, 20);
        leave.setTooltip(Tooltip.create(Component.translatable(KEY + "abandon.about")));
        if (sure) {
            var last = addRenderableWidget((EditBox) new MedievalEditBox(font, left + 128, foot() + 3, 150, 18, Component.translatable(KEY + "abandon.type")));
            last.setMaxLength(28);
            last.setValue(farewell);
            last.setResponder(text -> farewell = text);
        }
    }

    // ---- what is seen

    @Override
    public void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.renderBackground(graphics, mouseX, mouseY, delta);
        int wide = panelWidth - 24, high = foot() - 4 - body();
        if (tab == 0 || tab == 4) {
            int half = wide / 2 - 2;
            MedievalGui.inset(graphics, left + 12, body(), half, high);
            MedievalGui.inset(graphics, left + 12 + half + 4, body(), wide - half - 4, high);
        } else if (tab == 1) {
            MedievalGui.inset(graphics, left + 12, body(), split() - left - 14, high);
            MedievalGui.inset(graphics, split(), body(), left + panelWidth - 12 - split(), high);
        } else MedievalGui.inset(graphics, left + 12, body(), wide, high);
    }

    private void line(GuiGraphics graphics, Component text, int x, int y, int wide, int colour) {
        graphics.drawString(font, font.width(text) <= wide ? text.getVisualOrderText() : net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(font.substrByWidth(text, wide - font.width("…")), Component.literal("…"))), x, y, colour, false);
    }

    @Override
    public void render(GuiGraphics graphics, int mouseX, int mouseY, float delta) {
        super.render(graphics, mouseX, mouseY, delta);
        switch (tab) {
            case 0 -> drawVillage(graphics);
            case 1 -> drawPeople(graphics, mouseX, mouseY);
            case 2 -> drawHouses(graphics);
            case 3 -> drawWorks(graphics);
            default -> drawRule(graphics);
        }
    }

    private void meter(GuiGraphics graphics, String what, int value, int x, int y, int wide) {
        MedievalGui.ink(graphics, font, Component.translatable(KEY + what), x, y);
        MedievalGui.bar(graphics, x + 62, y, wide - 88, 8, value / 100.0);
        MedievalGui.ink(graphics, font, Component.literal(Integer.toString(value)), x + wide - 20, y, MedievalGui.INK_SOFT);
    }

    private void drawVillage(GuiGraphics graphics) {
        int half = (panelWidth - 24) / 2 - 2, x = left + 18, wide = half - 14, y = body() + 6;
        var pose = graphics.pose();
        pose.pushPose();
        pose.translate(x + wide - 26, y - 1, 0);
        pose.scale(1.6F, 1.6F, 1);
        graphics.renderItem(view.banner().isEmpty() ? new ItemStack(Items.RED_BANNER) : view.banner(), 0, 0);
        pose.popPose();
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "rank." + rank().getSerializedName()), x, y, MedievalGui.CRIMSON);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "lord_of", view.owner()), x, y + 11, MedievalGui.INK_SOFT);
        y += 28;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "folk", number(HoldPackets.FOLK), rank().most, number(HoldPackets.BEDS)), x, y);
        y += LINE;
        int larder = number(HoldPackets.LARDER), folk = number(HoldPackets.FOLK);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "larder", larder, folk == 0 ? 0 : larder / folk), x, y, folk > 0 && larder < folk ? MedievalGui.CRIMSON : MedievalGui.INK);
        y += LINE;
        meter(graphics, "mood", number(HoldPackets.MOOD), x, y, wide);
        y += LINE;
        meter(graphics, "beauty", number(HoldPackets.BEAUTY), x, y, wide);
        y += LINE;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "fame", number(HoldPackets.FAME)), x, y);
        y += LINE;
        int across = font.width(Component.translatable(KEY + "coffers"));
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "coffers"), x, y);
        MedievalGui.coins(graphics, font, view.copper(), x + across + 6, y - 1, MedievalGui.INK);
        y += LINE + 3;
        String who = view.notes().get(3), waits = view.notes().getFirst();
        var note = !who.isEmpty() ? Component.translatable(KEY + "peril.note." + who, number(HoldPackets.MINUTES)) : number(HoldPackets.DAYS) > 0 ? Component.translatable(KEY + "weary", number(HoldPackets.DAYS))
                : waits.isEmpty() ? Component.translatable(KEY + "waits") : Component.translatable(KEY + "waits." + waits);
        for (var part : font.split(note, wide)) {
            graphics.drawString(font, part, x, y, !who.isEmpty() || number(HoldPackets.DAYS) > 0 ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT, false);
            y += 10;
        }
        // On the right, what there is to the next rank, and the news.
        x = left + 12 + half + 4 + 6;
        wide = panelWidth - 24 - half - 4 - 12;
        y = body() + 6;
        if (rank() == Rank.CITY) {
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "greatest"), x, y, MedievalGui.CRIMSON);
            y += LINE;
        } else {
            var next = rank().next();
            MedievalGui.ink(graphics, font, Component.translatable(KEY + "next", Component.translatable(KEY + "rank." + next.getSerializedName())), x, y, MedievalGui.CRIMSON);
            y += LINE;
            y = need(graphics, Component.translatable(KEY + "need.folk", Math.min(next.folk, folk + number(HoldPackets.KIN)), next.folk), folk + number(HoldPackets.KIN) >= next.folk, x, y, wide);
            y = need(graphics, Component.translatable(KEY + "need.kinds", Math.min(next.kinds, number(HoldPackets.KINDS)), next.kinds), number(HoldPackets.KINDS) >= next.kinds, x, y, wide);
            for (var must : next.musts) y = need(graphics, kind(must.ordinal()), view.houses().stream().anyMatch(one -> one.kind() == must.ordinal() && one.lacks().isEmpty()), x, y, wide);
            if (next == Rank.CITY) y = need(graphics, Component.translatable(KEY + "need.beauty", number(HoldPackets.BEAUTY), 60), number(HoldPackets.BEAUTY) >= 60, x, y, wide);
        }
        MedievalGui.divider(graphics, x, y + 1, wide);
        y += 10;
        for (var news : view.news()) {
            var parts = font.split(news, wide);
            if (y + parts.size() * 9 > foot() - 7) break;
            for (var part : parts) {
                graphics.drawString(font, part, x, y, MedievalGui.INK_SOFT, false);
                y += 9;
            }
            y += 3;
        }
    }

    private int need(GuiGraphics graphics, Component text, boolean done, int x, int y, int wide) {
        graphics.fill(x, y, x + 7, y + 7, 0xFF6B4A2C);
        graphics.fill(x + 1, y + 1, x + 6, y + 6, done ? 0xFF5E8C3A : 0xFFDCC79C);
        line(graphics, text, x + 11, y, wide - 11, done ? MedievalGui.INK_SOFT : MedievalGui.INK);
        return y + 11;
    }

    private void bar(GuiGraphics graphics, int size, int right) {
        if (size <= rows()) return;
        int high = rows() * ROW, tall = Math.max(12, high * rows() / size), at = body() + 4 + (high - tall) * scroll / (size - rows());
        graphics.fill(right - 4, body() + 4, right - 2, body() + 4 + high, 0x406B4A2C);
        graphics.fill(right - 4, at, right - 2, at + tall, 0xFF8A5F2C);
    }

    private static int feeling(int mood) {
        return mood >= 65 ? 0xFF4C7A2E : mood >= 40 ? 0xFF9A6B1C : MedievalGui.CRIMSON;
    }

    private static ItemStack icon(int kind) {
        if (kind < 0) return new ItemStack(Items.BREAD);
        var block = Kind.byId(kind).station();
        return new ItemStack(block == null ? Items.RED_BED : block.asItem());
    }

    private void drawPeople(GuiGraphics graphics, int mouseX, int mouseY) {
        var all = people();
        int right = split() - 2;
        if (all.isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "nobody"), (left + 12 + right) / 2, body() + 20, right - left - 40, MedievalGui.INK_SOFT);
        for (int k = 0; k < rows() && k + scroll < all.size(); k++) {
            var one = all.get(k + scroll);
            int x = left + 16, y = body() + 4 + k * ROW;
            if (one.id().equals(chosen)) graphics.fill(x - 1, y, right - 6, y + ROW - 1, 0x40B07A1E);
            else if (mouseX >= x && mouseX < right - 6 && mouseY >= y && mouseY < y + ROW - 1) graphics.fill(x - 1, y, right - 6, y + ROW - 1, 0x20B07A1E);
            graphics.renderItem(icon(one.role()), x, y + 1);
            line(graphics, Component.literal(one.name()), x + 20, y + 1, right - x - 32, (one.state() & 1) != 0 ? MedievalGui.CRIMSON : MedievalGui.INK);
            line(graphics, state(one), x + 20, y + 10, right - x - 32, MedievalGui.INK_SOFT);
        }
        bar(graphics, all.size(), right);
        var one = person();
        int x = split() + 6, wide = left + panelWidth - 12 - x - 5, y = body() + 6;
        if (one == null) {
            if (!all.isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "choose"), x + wide / 2, y + 14, wide - 8, MedievalGui.INK_SOFT);
            return;
        }
        line(graphics, Component.literal(one.name()), x, y, wide, MedievalGui.CRIMSON);
        line(graphics, Component.translatable("character.medievalrpg.races." + one.race()), x, y + 11, wide, MedievalGui.INK_SOFT);
        if (one.calling() >= 0) line(graphics, Component.translatable(KEY + "skill." + one.skill(), role(one.calling())), x, y + 24, wide, MedievalGui.INK);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "mood"), x, y + 37);
        MedievalGui.bar(graphics, x + 40, y + 37, wide - 62, 8, one.mood() / 100.0);
        graphics.drawString(font, Integer.toString(one.mood()), x + wide - 18, y + 37, feeling(one.mood()), false);
        if (!one.bed()) line(graphics, Component.translatable(KEY + "no_bed"), x, y + 50, wide, MedievalGui.CRIMSON);
        else if ((one.state() & 4) == 0) line(graphics, Component.translatable(KEY + "work"), x, y + 56, wide, MedievalGui.INK_SOFT);
    }

    private static Component role(int kind) {
        return Component.translatable("trade.medievalrpg.role." + Kind.byId(kind).role);
    }

    private static Component state(Person one) {
        if ((one.state() & 1) != 0) return Component.translatable(KEY + "state.wounded");
        if ((one.state() & 2) != 0) return Component.translatable(KEY + "state.escort");
        if ((one.state() & 4) != 0) return Component.translatable(KEY + "state.child");
        return one.role() < 0 ? Component.translatable(KEY + "state.free") : role(one.role());
    }

    private void drawHouses(GuiGraphics graphics) {
        var all = houses();
        int right = left + panelWidth - 12;
        if (all.isEmpty()) MedievalGui.paragraph(graphics, font, Component.translatable(KEY + "no_houses"), left + panelWidth / 2, body() + 20, panelWidth - 80, MedievalGui.INK_SOFT);
        for (int k = 0; k < rows() && k + scroll < all.size(); k++) {
            var one = all.get(k + scroll);
            int x = left + 16, y = body() + 4 + k * ROW;
            MedievalGui.stripe(graphics, x - 1, y, right - x - 5, ROW - 1, k + scroll);
            graphics.renderItem(icon(one.kind()), x, y + 1);
            var name = kind(one.kind());
            line(graphics, name, x + 20, y + 1, 150, one.lacks().isEmpty() ? MedievalGui.INK : MedievalGui.CRIMSON);
            var about = one.lacks().isEmpty() ? about(one) : one.wants() > 0 ? Component.translatable(KEY + "lacks." + one.lacks(), one.has(), one.wants()) : Component.translatable(KEY + "lacks." + one.lacks());
            line(graphics, about, x + 20, y + 10, right - x - 100, one.lacks().isEmpty() ? MedievalGui.INK_SOFT : MedievalGui.CRIMSON);
            var where = Component.literal(one.at().getX() + ", " + one.at().getZ());
            MedievalGui.ink(graphics, font, where, right - 12 - font.width(where), y + 5, MedievalGui.INK_SOFT);
        }
        bar(graphics, all.size(), right - 2);
        line(graphics, Component.translatable(KEY + "houses.about"), left + 14, foot() + 8, panelWidth - 90, MedievalGui.INK_SOFT);
    }

    private static Component about(House one) {
        var kind = Kind.byId(one.kind());
        if (kind == Kind.HOUSE) return Component.translatable(KEY + "about.house", one.there(), one.room(), one.comfort());
        return one.room() > 0 ? Component.translatable(KEY + "about.work", one.there(), one.room(), Component.translatable(KEY + "gives." + kind.getSerializedName())) : Component.translatable(KEY + "gives." + kind.getSerializedName());
    }

    private void drawWorks(GuiGraphics graphics) {
        int x = left + 18, y = body() + 5, wide = panelWidth - 40;
        int work = number(HoldPackets.WORK);
        if (work >= 0) {
            line(graphics, Component.translatable(KEY + "works.going", Component.translatable(KEY + "kind." + view.notes().get(2)), work), x, y, wide - 110, MedievalGui.INK);
            MedievalGui.bar(graphics, left + panelWidth - 126, y, 104, 8, work / 100.0);
        } else line(graphics, Component.translatable(KEY + (work == -2 ? "works.none" : "works.about")), x, y, wide, work == -2 ? MedievalGui.CRIMSON : MedievalGui.INK_SOFT);
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "style"), x, body() + 85);
        var cost = rpg.medievalrpg.hold.Masons.price(PLANS[plan]);
        y = body() + 106;
        need(graphics, Component.translatable(KEY + "works.cost.wood", cost[0], number(HoldPackets.WOOD)), number(HoldPackets.WOOD) >= cost[0], x, y, 190);
        need(graphics, Component.translatable(KEY + "works.cost.stone", cost[1], number(HoldPackets.STONE)), number(HoldPackets.STONE) >= cost[1], x, y + 12, 190);
        boolean paid = view.copper() + view.funds() >= cost[2];
        need(graphics, Component.translatable(KEY + "works.cost.pay"), paid, x, y + 24, 60);
        MedievalGui.coins(graphics, font, cost[2], x + 15 + font.width(Component.translatable(KEY + "works.cost.pay")), y + 23, MedievalGui.INK);
        int text = left + panelWidth / 2 + 14;
        for (var part : font.split(Component.translatable(KEY + "gives." + PLANS[plan].getSerializedName()), left + panelWidth - 20 - text)) {
            graphics.drawString(font, part, text, y, MedievalGui.INK_SOFT, false);
            y += 10;
        }
    }

    private void drawRule(GuiGraphics graphics) {
        int half = (panelWidth - 24) / 2 - 2, x = left + 18, wide = half - 14, y = body() + 6;
        line(graphics, Component.translatable(KEY + "title." + rank().getSerializedName(), view.name()), x, y, wide, MedievalGui.CRIMSON);
        y += 13;
        if (view.asks().isEmpty()) {
            for (var part : font.split(Component.translatable(KEY + "charge.none"), wide)) {
                graphics.drawString(font, part, x, y, MedievalGui.INK_SOFT, false);
                y += 10;
            }
        } else for (int k = 0; k < view.asks().size(); k++) for (var part : font.split(view.asks().get(k), wide)) {
            graphics.drawString(font, part, x, y, k == 1 ? MedievalGui.INK : MedievalGui.INK_SOFT, false);
            y += 10;
        }
        if (lord()) MedievalGui.ink(graphics, font, Component.translatable(KEY + "name"), x, body() + 99, MedievalGui.INK_SOFT);
        x = left + 12 + (panelWidth - 24) / 2 + 6;
        MedievalGui.ink(graphics, font, Component.translatable(KEY + "helpers", view.helpers().size()), x, body() + 5, MedievalGui.CRIMSON);
        for (int k = 0; k < view.helpers().size(); k++) MedievalGui.ink(graphics, font, Component.literal(view.helpers().get(k).name()), x + 2, body() + 42 + k * 14);
        if (view.helpers().isEmpty()) {
            y = body() + 42;
            for (var part : font.split(Component.translatable(KEY + "helpers.about"), wide)) {
                graphics.drawString(font, part, x, y, MedievalGui.INK_SOFT, false);
                y += 10;
            }
        }
    }

    // ---- the mouse

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double across, double down) {
        int most = Math.max(0, size() - rows());
        if (most == 0) return super.mouseScrolled(mouseX, mouseY, across, down);
        scroll = Math.clamp(scroll - (int) Math.signum(down), 0, most);
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tab == 1 && mouseX >= left + 16 && mouseX < split() - 6 && mouseY >= body() + 4) {
            int at = (int) ((mouseY - body() - 4) / ROW);
            if (at < rows() && at + scroll < view.people().size()) {
                chosen = people().get(at + scroll).id();
                sure = false;
                rebuildWidgets();
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
