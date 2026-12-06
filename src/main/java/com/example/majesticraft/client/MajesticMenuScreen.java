package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.economy.ShopCatalog;
import com.example.majesticraft.item.GunItem;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.networking.v1.PacketByteBufs;
import net.minecraft.block.Block;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.BlockItem;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.network.PacketByteBuf;
import net.minecraft.registry.Registries;
import net.minecraft.registry.tag.BlockTags;
import net.minecraft.sound.SoundEvent;
import net.minecraft.stat.Stat;
import net.minecraft.stat.StatHandler;
import net.minecraft.stat.Stats;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.text.OrderedText;
import net.minecraft.text.StringVisitable;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.time.LocalDate;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The main menu on F2, in the style of an RP server menu: a dark sidebar with collapsible sections and a player
 * header, a top bar with the page title and the cash / bank balance, and a page area. Pages use real data of the
 * game (statistics, inventory, advancements, settings, the economy and a small shop); where a section only has a
 * place in the layout for now, its page says so.
 */
public final class MajesticMenuScreen extends Screen {
    /** The key (F2) is registered in MajesticraftClient. */
    public static boolean enabled = true;

    // ------------------------------------------------------------ colours
    private static final int BG = 0xFF0C0C0E;
    private static final int SIDE = 0xFF09090B;
    private static final int PANEL = 0xFF151518;
    private static final int PANEL2 = 0xFF1C1C20;
    private static final int LINE = 0xFF26262B;
    private static final int TEXT = 0xFFFFFFFF;
    private static final int DIM = 0xFF8D8D96;
    private static final int PINK = MajesticUi.PINK;
    private static final int GREEN = 0xFF4CC38A;
    private static final int GOLD = 0xFFFFD54F;

    // ------------------------------------------------------------ structure
    private record Item2(String id, String ru, String en) {
    }

    private record Section(String ru, String en, int color, Item2[] items) {
    }

    private static Item2 it(String id, String ru, String en) {
        return new Item2(id, ru, en);
    }

    private static final Section[] SECTIONS = {
            new Section("Персонаж", "Character", 0xFFFF8A3D, new Item2[]{
                    it("char.main", "Основное", "Main"), it("char.stats", "Статистика", "Statistics"),
                    it("char.transport", "Транспорт", "Transport"), it("char.property", "Имущество", "Property"),
                    it("char.skills", "Навыки", "Skills"), it("char.jobs", "Работы", "Jobs")}),
            new Section("Анимации", "Animations", 0xFF4DA3FF, new Item2[]{
                    it("anim.actions", "Действия", "Actions"), it("anim.poses", "Позы", "Poses"),
                    it("anim.dances", "Танцы", "Dances"), it("anim.wheel", "Круговое меню", "Wheel menu")}),
            new Section("Задания", "Quests", PINK, new Item2[]{
                    it("quest.active", "Активные", "Active"), it("quest.achievements", "Достижения", "Achievements"),
                    it("quest.available", "Доступные", "Available"), it("quest.factions", "Фракции", "Factions"),
                    it("quest.calendar", "Календарь", "Calendar")}),
            new Section("События", "Events", 0xFFFFC83D, new Item2[]{it("events", "События", "Events")}),
            new Section("Обращения", "Support", 0xFF9B7BFF, new Item2[]{it("support", "Обращения", "Support")}),
            new Section("Магазин", "Shop", 0xFFEFEFEF, new Item2[]{
                    it("shop.main", "Главная", "Main"), it("shop.weapons", "Оружие", "Weapons"),
                    it("shop.ammo", "Патроны", "Ammo"), it("shop.currency", "Валюта", "Currency")}),
            new Section("Мини-игры", "Mini-games", 0xFF4CC38A, new Item2[]{it("minigames", "Мини-игры", "Mini-games")}),
            new Section("Игровая статистика", "Game statistics", 0xFF6FD3FF,
                    new Item2[]{it("gamestats", "Игровая статистика", "Game statistics")}),
            new Section("Правила сервера", "Server rules", 0xFFB0B0B0, new Item2[]{
                    it("rules.general", "Общие положения", "General"), it("rules.weapons", "Оружие и стрельба", "Weapons")}),
            new Section("Настройки", "Settings", PINK, new Item2[]{
                    it("set.0", "Управление", "Controls"), it("set.1", "Клавиши", "Keys"), it("set.2", "Звук", "Sound"),
                    it("set.3", "Графика", "Graphics"), it("set.4", "Видео", "Video"), it("set.5", "Прицел", "Crosshair"),
                    it("set.6", "Прочее", "Other")})
    };

    // ------------------------------------------------------------ state
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final SettingsPanel settings;
    private AdvancementsScreen advScreen;
    private int sec;
    private int item;
    private final boolean[] open = new boolean[SECTIONS.length];
    private int sideScroll;
    private int scroll;
    private int contentH;
    private int mouseX;
    private int mouseY;
    private int calendarShift;
    private int eventTab;
    private final Map<String, Long> metrics = new HashMap<>();
    private List<String[]> statRows = new ArrayList<>();
    private int age;

    // layout
    private int sideW;
    private int mainX;
    private int bodyX;
    private int bodyY;
    private int bodyW;
    private int bodyH;

    private record Hit(int x0, int y0, int x1, int y1, boolean inBody, Runnable run) {
    }

    private final List<Hit> hits = new ArrayList<>();

    public MajesticMenuScreen() {
        super(Text.literal("Majesticraft"));
        settings = new SettingsPanel(this, this::openSub);
        settings.setShowCategories(false);
        open[0] = true;
    }

    // ------------------------------------------------------------ helpers: text and shapes

    private static boolean ru() {
        String lang = MinecraftClient.getInstance().options.language;
        return lang != null && lang.startsWith("ru");
    }

    private static String tr(String ru, String en) {
        return ru() ? ru : en;
    }

    private void play(SoundEvent sound) {
        mc.getSoundManager().play(PositionedSoundInstance.master(sound, 1.0F));
    }

    private static String grouped(long value) {
        String digits = Long.toString(Math.abs(value));
        StringBuilder out = new StringBuilder();
        for (int i = 0; i < digits.length(); i++) {
            if (i > 0 && (digits.length() - i) % 3 == 0) {
                out.append(' ');
            }
            out.append(digits.charAt(i));
        }
        return (value < 0 ? "-" : "") + out;
    }

    private static String fmtDist(long cm) {
        if (cm >= 100_000) {
            return String.format(Locale.ROOT, "%.1f %s", cm / 100_000.0, tr("км", "km"));
        }
        return (cm / 100) + " " + tr("м", "m");
    }

    private static String fmtTime(long ticks) {
        long hours = ticks / 72_000;
        long minutes = (ticks / 1_200) % 60;
        return hours + tr(" ч ", "h ") + minutes + tr(" мин", "m");
    }

    private void text(DrawContext c, String s, int x, int y, int color) {
        c.drawText(textRenderer, s, x, y, color, false);
    }

    private void textScaled(DrawContext c, String s, int x, int y, int color, float scale) {
        MatrixStack m = c.getMatrices();
        m.push();
        m.translate(x, y, 0);
        m.scale(scale, scale, 1.0F);
        c.drawText(textRenderer, s, 0, 0, color, false);
        m.pop();
    }

    private void textBold(DrawContext c, String s, int x, int y, int color) {
        c.drawText(textRenderer, Text.literal(s).formatted(Formatting.BOLD), x, y, color, false);
    }

    private void textRight(DrawContext c, String s, int right, int y, int color) {
        text(c, s, right - textRenderer.getWidth(s), y, color);
    }

    private void textCenter(DrawContext c, String s, int cx, int y, int color) {
        text(c, s, cx - textRenderer.getWidth(s) / 2, y, color);
    }

    private void panel(DrawContext c, int x, int y, int w, int h) {
        c.fill(x, y, x + w, y + h, LINE);
        c.fill(x + 1, y + 1, x + w - 1, y + h - 1, PANEL);
    }

    private boolean over(int x, int y, int w, int h) {
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h
                && mouseY >= bodyY && mouseY < bodyY + bodyH;
    }

    private void addHit(int x, int y, int w, int h, boolean inBody, Runnable run) {
        hits.add(new Hit(x, y, x + w, y + h, inBody, run));
    }

    /** A flat button; pink when primary. The click is registered in the hit list. */
    private void button(DrawContext c, int x, int y, int w, int h, String label, boolean primary, Runnable run) {
        boolean hover = over(x, y, w, h);
        int bg = primary ? (hover ? 0xFFFF5A8E : PINK) : (hover ? 0xFF2E2E34 : PANEL2);
        c.fill(x, y, x + w, y + h, bg);
        String shown = textRenderer.trimToWidth(label, w - 8);
        text(c, shown, x + (w - textRenderer.getWidth(shown)) / 2, y + (h - 8) / 2, TEXT);
        addHit(x, y, w, h, true, run);
    }

    private void bar(DrawContext c, int x, int y, int w, int h, float fraction, int color) {
        c.fill(x, y, x + w, y + h, 0xFF2A2A30);
        int filled = Math.round(w * MathHelper.clamp(fraction, 0.0F, 1.0F));
        if (filled > 0) {
            c.fill(x, y, x + filled, y + h, color);
        }
    }

    private void empty(DrawContext c, int x, int y, int w, String title, String note) {
        int h = 90;
        panel(c, x, y, w, h);
        textScaled(c, title, x + w / 2 - Math.round(textRenderer.getWidth(title) * 1.3F / 2), y + 26, TEXT, 1.3F);
        textCenter(c, note, x + w / 2, y + 48, DIM);
    }

    /** One information tile: small title, big value, optional note and bar. */
    private record Tile(String title, String value, String note, float bar, int barColor) {
        static Tile of(String title, String value) {
            return new Tile(title, value, null, -1.0F, 0);
        }

        static Tile of(String title, String value, String note) {
            return new Tile(title, value, note, -1.0F, 0);
        }

        static Tile withBar(String title, String value, String note, float fraction, int color) {
            return new Tile(title, value, note, fraction, color);
        }
    }

    /** Tiles in a grid; returns the y under the last row. */
    private int grid(DrawContext c, int x, int y, int w, int minW, int h, List<Tile> tiles) {
        int gap = 8;
        int cols = Math.max(1, (w + gap) / (minW + gap));
        int tw = (w - gap * (cols - 1)) / cols;
        for (int i = 0; i < tiles.size(); i++) {
            Tile t = tiles.get(i);
            int tx = x + (i % cols) * (tw + gap);
            int ty = y + (i / cols) * (h + gap);
            panel(c, tx, ty, tw, h);
            text(c, textRenderer.trimToWidth(t.title(), tw - 16), tx + 8, ty + 8, DIM);
            textScaled(c, textRenderer.trimToWidth(t.value(), (int) ((tw - 16) / 1.4F)), tx + 8, ty + 21, TEXT, 1.4F);
            if (t.note() != null) {
                text(c, textRenderer.trimToWidth(t.note(), tw - 16), tx + 8, ty + h - 14, DIM);
            }
            if (t.bar() >= 0.0F) {
                bar(c, tx + 8, ty + h - 22, tw - 16, 3, t.bar(), t.barColor());
            }
        }
        int rows = (tiles.size() + cols - 1) / cols;
        return y + rows * (h + gap);
    }

    // ------------------------------------------------------------ data

    private long stat(String id) {
        try {
            StatHandler handler = mc.player.getStatHandler();
            Stat<Identifier> stat = Stats.CUSTOM.getOrCreateStat(new Identifier(id));
            return handler.getStat(stat);
        } catch (RuntimeException e) {
            return 0;
        }
    }

    private long metric(String key) {
        return metrics.getOrDefault(key, 0L);
    }

    /** All numbers the pages need; recomputed twice a second. */
    private void computeMetrics() {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return;
        }
        StatHandler handler = p.getStatHandler();
        metrics.put("play", stat("play_time"));
        metrics.put("walk", stat("walk_one_cm"));
        metrics.put("sprint", stat("sprint_one_cm"));
        metrics.put("swim", stat("swim_one_cm") + stat("walk_under_water_one_cm"));
        metrics.put("crouch", stat("crouch_one_cm"));
        metrics.put("fly", stat("aviate_one_cm"));
        metrics.put("boat", stat("boat_one_cm"));
        metrics.put("minecart", stat("minecart_one_cm"));
        metrics.put("horse", stat("horse_one_cm"));
        metrics.put("pig", stat("pig_one_cm"));
        metrics.put("strider", stat("strider_one_cm"));
        metrics.put("deaths", stat("deaths"));
        metrics.put("mobs", stat("mob_kills"));
        metrics.put("players", stat("player_kills"));
        metrics.put("damage", stat("damage_dealt"));
        metrics.put("taken", stat("damage_taken"));
        metrics.put("jump", stat("jump"));
        metrics.put("fish", stat("fish_caught"));
        metrics.put("bred", stat("animals_bred"));
        long mined = 0;
        long logs = 0;
        long crops = 0;
        for (Block block : Registries.BLOCK) {
            int n = handler.getStat(Stats.MINED, block);
            if (n <= 0) {
                continue;
            }
            mined += n;
            if (block.getDefaultState().isIn(BlockTags.LOGS)) {
                logs += n;
            }
            if (block.getDefaultState().isIn(BlockTags.CROPS)) {
                crops += n;
            }
        }
        long placed = 0;
        for (Item i : Registries.ITEM) {
            if (i instanceof BlockItem) {
                placed += handler.getStat(Stats.USED, i);
            }
        }
        metrics.put("mined", mined);
        metrics.put("logs", logs);
        metrics.put("crops", crops);
        metrics.put("placed", placed);
        metrics.put("level", (long) p.experienceLevel);
        metrics.put("cash", HudRenderer.cash);
        metrics.put("bank", HudRenderer.bank);

        List<String[]> rows = new ArrayList<>();
        for (Identifier id : Registries.CUSTOM_STAT) {
            Stat<Identifier> stat = Stats.CUSTOM.getOrCreateStat(id);
            int value = handler.getStat(stat);
            if (value > 0) {
                rows.add(new String[]{
                        Text.translatable("stat." + id.toString().replace(':', '.')).getString(), stat.format(value)});
            }
        }
        rows.sort(Comparator.comparing(r -> r[0]));
        statRows = rows;
    }

    // ------------------------------------------------------------ lifecycle

    @Override
    protected void init() {
        sideW = Math.max(120, Math.min(170, width / 5));
        mainX = sideW;
        bodyX = mainX + 14;
        bodyY = 36;
        bodyW = width - bodyX - 14;
        bodyH = height - bodyY - 10;
        requestStats();
        computeMetrics();
        enterPage();
    }

    private void requestStats() {
        if (mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new ClientStatusC2SPacket(ClientStatusC2SPacket.Mode.REQUEST_STATS));
        }
    }

    @Override
    public void tick() {
        age++;
        if (age % 10 == 0) {
            computeMetrics();
        }
        if (age % 100 == 0) {
            requestStats();
        }
    }

    @Override
    public void removed() {
        leavePage();
        mc.options.write();
    }

    private void openSub(Screen screen) {
        mc.setScreen(screen);
    }

    private String pageId() {
        return SECTIONS[sec].items()[item].id();
    }

    private void enterPage() {
        scroll = 0;
        String id = pageId();
        if (id.startsWith("set.")) {
            settings.selectCategory(Integer.parseInt(id.substring(4)));
        }
        if (id.equals("quest.achievements") && advScreen == null && mc.player != null) {
            advScreen = new AdvancementsScreen(mc.player.networkHandler.getAdvancementHandler()) {
                @Override
                public void renderBackground(DrawContext context) {
                    // the page has its own background
                }
            };
            advScreen.init(mc, bodyX * 2 + bodyW, bodyY * 2 + bodyH);   // vanilla centres its window in this size
        }
    }

    private void leavePage() {
        if (advScreen != null) {
            advScreen.removed();
            advScreen = null;
        }
    }

    private void selectSection(int s) {
        if (sec == s && SECTIONS[s].items().length > 1) {
            open[s] = !open[s];
            play(MajesticraftMod.UI_TAB);
            return;
        }
        leavePage();
        sec = s;
        item = 0;
        for (int i = 0; i < open.length; i++) {
            open[i] = i == s && SECTIONS[s].items().length > 1;
        }
        play(MajesticraftMod.UI_TAB);
        enterPage();
    }

    private void selectItem(int s, int k) {
        if (sec == s && item == k) {
            return;
        }
        leavePage();
        sec = s;
        item = k;
        play(MajesticraftMod.UI_TAB);
        enterPage();
    }

    // ------------------------------------------------------------ drawing: frame

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        mouseX = mx;
        mouseY = my;
        hits.clear();
        c.fill(0, 0, width, height, BG);

        // page first, so the sidebar and the top bar stay on top of anything that scrolls
        c.enableScissor(bodyX - 2, bodyY, bodyX + bodyW + 2, bodyY + bodyH);
        int contentTop = bodyY - scroll;
        int end = drawPage(c, bodyX, contentTop, bodyW, delta);
        contentH = end - contentTop;
        c.disableScissor();
        scroll = MathHelper.clamp(scroll, 0, Math.max(0, contentH - bodyH));
        if (contentH > bodyH && !pageId().startsWith("set.")) {          // scroll bar
            int trackH = bodyH;
            int barH = Math.max(14, trackH * bodyH / contentH);
            int barY = bodyY + (trackH - barH) * scroll / Math.max(1, contentH - bodyH);
            c.fill(width - 8, bodyY, width - 5, bodyY + trackH, 0xFF18181C);
            c.fill(width - 8, barY, width - 5, barY + barH, 0xFF55555E);
        }

        drawTopBar(c);
        drawSidebar(c);
    }

    @Override
    public void renderBackground(DrawContext context) {
        // everything is drawn in render()
    }

    private void drawTopBar(DrawContext c) {
        c.fill(mainX, 0, width, bodyY - 4, BG);
        String title = tr(SECTIONS[sec].items()[item].ru(), SECTIONS[sec].items()[item].en()).toUpperCase(
                ru() ? new Locale("ru") : Locale.ENGLISH);
        textBold(c, title, bodyX, 10, TEXT);

        // balance: cash and bank
        int x = width - 14;
        x = balance(c, x, 4, "$" + grouped(HudRenderer.bank), 0xFFB8B8B8);
        balance(c, x - 6, 4, "$" + grouped(HudRenderer.cash), PINK);
    }

    /** A small pill with a coloured dot and an amount; returns its left edge. */
    private int balance(DrawContext c, int right, int y, String amount, int dot) {
        int w = textRenderer.getWidth(amount) + 24;
        int x = right - w;
        c.fill(x, y, right, y + 20, LINE);
        c.fill(x + 1, y + 1, right - 1, y + 19, PANEL);
        c.fill(x + 7, y + 6, x + 15, y + 14, dot);
        text(c, amount, x + 20, y + 6, TEXT);
        return x;
    }

    private int sidebarHeight() {
        int h = 40;
        for (int s = 0; s < SECTIONS.length; s++) {
            h += 18;
            if (open[s] && SECTIONS[s].items().length > 1) {
                h += SECTIONS[s].items().length * 14 + 4;
            }
        }
        return h;
    }

    private void drawSidebar(DrawContext c) {
        c.fill(0, 0, sideW, height, SIDE);
        c.fill(sideW - 1, 0, sideW, height, 0xFF17171B);

        int footer = 26;
        int viewH = height - footer;
        sideScroll = MathHelper.clamp(sideScroll, 0, Math.max(0, sidebarHeight() - viewH));
        c.enableScissor(0, 0, sideW - 1, viewH);

        int y = 8 - sideScroll;
        // player header
        ClientPlayerEntity p = mc.player;
        if (p != null) {
            Identifier skin = p.getSkinTexture();
            c.fill(9, y - 1, 29, y + 19, PINK);
            c.drawTexture(skin, 10, y, 18, 18, 8.0F, 8.0F, 8, 8, 64, 64);
            c.drawTexture(skin, 10, y, 18, 18, 40.0F, 8.0F, 8, 8, 64, 64);
            text(c, textRenderer.trimToWidth(p.getName().getString(), sideW - 44), 35, y + 1, TEXT);
            text(c, tr("Игрок", "Player"), 35, y + 10, DIM);
        }
        y += 32;

        for (int s = 0; s < SECTIONS.length; s++) {
            Section section = SECTIONS[s];
            boolean selected = s == sec;
            boolean hover = mouseX < sideW && mouseY >= y && mouseY < y + 17 && mouseY < viewH;
            if (selected) {
                c.fillGradient(4, y, sideW - 6, y + 17, 0x66FF2D6E, 0x22FF2D6E);
                c.fill(4, y, 6, y + 17, PINK);
            } else if (hover) {
                c.fill(4, y, sideW - 6, y + 17, 0xFF141417);
            }
            c.fill(11, y + 6, 17, y + 12, section.color());
            text(c, textRenderer.trimToWidth(tr(section.ru(), section.en()), sideW - 44), 23, y + 5,
                    selected ? TEXT : 0xFFD0D0D6);
            if (section.items().length > 1) {
                textRight(c, open[s] ? "v" : ">", sideW - 12, y + 5, DIM);
            }
            final int sectionIndex = s;
            addHit(0, y, sideW - 1, 17, false, () -> selectSection(sectionIndex));
            y += 18;

            if (open[s] && section.items().length > 1) {
                for (int k = 0; k < section.items().length; k++) {
                    Item2 entry = section.items()[k];
                    boolean cur = selected && k == item;
                    boolean over = mouseX < sideW && mouseY >= y && mouseY < y + 14 && mouseY < viewH;
                    if (cur) {
                        c.fill(10, y, sideW - 8, y + 14, 0xFF1E1E22);
                        c.fill(10, y, 12, y + 14, PINK);
                    } else if (over) {
                        c.fill(10, y, sideW - 8, y + 14, 0xFF141417);
                    }
                    text(c, textRenderer.trimToWidth(tr(entry.ru(), entry.en()), sideW - 40), 20, y + 3,
                            cur ? TEXT : DIM);
                    final int si = s;
                    final int ki = k;
                    addHit(0, y, sideW - 1, 14, false, () -> selectItem(si, ki));
                    y += 14;
                }
                y += 4;
            }
        }
        c.disableScissor();

        // the mod's logo at the bottom
        c.fill(0, viewH, sideW - 1, height, SIDE);
        LoadingScreenArt.drawPixelLogo(c, 10, viewH + 6, 14);
    }

    // ------------------------------------------------------------ pages

    private int drawPage(DrawContext c, int x, int y, int w, float delta) {
        String id = pageId();
        switch (id) {
            case "char.main":
                return pageCharMain(c, x, y, w);
            case "char.stats":
                return pageCharStats(c, x, y, w);
            case "char.transport":
                return pageTransport(c, x, y, w);
            case "char.property":
                return pageProperty(c, x, y, w);
            case "char.skills":
                return pageSkills(c, x, y, w);
            case "char.jobs":
                return pageJobs(c, x, y, w);
            case "anim.actions":
                return pageActions(c, x, y, w);
            case "anim.poses":
            case "anim.dances":
                empty(c, x, y, w, tr("Скоро", "Coming soon"),
                        tr("Эти анимации появятся в следующих версиях мода.", "These animations will come in a later version."));
                return y + 100;
            case "anim.wheel":
                empty(c, x, y, w, tr("Круговое меню", "Wheel menu"),
                        tr("Здесь будут любимые анимации для быстрого выбора.", "Your favourite animations for quick use will be here."));
                return y + 100;
            case "quest.active":
                return pageQuests(c, x, y, w, true);
            case "quest.available":
                return pageQuests(c, x, y, w, false);
            case "quest.achievements":
                return pageAchievements(c, x, y, w, delta);
            case "quest.factions":
                empty(c, x, y, w, tr("Фракции", "Factions"),
                        tr("На этом сервере фракций нет.", "There are no factions on this server."));
                return y + 100;
            case "quest.calendar":
                return pageCalendar(c, x, y, w);
            case "events":
                return pageEvents(c, x, y, w);
            case "support":
                empty(c, x, y, w, tr("Обращения", "Support"),
                        tr("У вас нет открытых обращений.", "You have no open requests."));
                return y + 100;
            case "shop.main":
                return pageShopMain(c, x, y, w);
            case "shop.weapons":
                return pageShop(c, x, y, w, true);
            case "shop.ammo":
                return pageShop(c, x, y, w, false);
            case "shop.currency":
                return pageCurrency(c, x, y, w);
            case "minigames":
                empty(c, x, y, w, tr("Мини-игры", "Mini-games"),
                        tr("Мини-игры появятся позже.", "Mini-games will come later."));
                return y + 100;
            case "gamestats":
                return pageGameStats(c, x, y, w);
            case "rules.general":
                return pageRules(c, x, y, w, false);
            case "rules.weapons":
                return pageRules(c, x, y, w, true);
            default:
                if (id.startsWith("set.")) {
                    settings.setBounds(bodyX, bodyY, bodyW, bodyH);
                    settings.render(c, textRenderer, mouseX, mouseY);
                    return bodyY + bodyH;
                }
                return y;
        }
    }

    // ---- character

    private int pageCharMain(DrawContext c, int x, int y, int w) {
        ClientPlayerEntity p = mc.player;
        if (p == null) {
            return y;
        }
        int pw = Math.min(150, w / 3);
        int ph = 130;
        panel(c, x, y, pw, ph);
        int face = 56;
        int fx = x + (pw - face) / 2;
        int fy = y + 14;
        c.fill(fx - 2, fy - 2, fx + face + 2, fy + face + 2, PINK);
        Identifier skin = p.getSkinTexture();
        c.drawTexture(skin, fx, fy, face, face, 8.0F, 8.0F, 8, 8, 64, 64);
        c.drawTexture(skin, fx, fy, face, face, 40.0F, 8.0F, 8, 8, 64, 64);
        textCenter(c, textRenderer.trimToWidth(p.getName().getString(), pw - 12), x + pw / 2, fy + face + 10, TEXT);
        textCenter(c, tr("Уровень ", "Level ") + p.experienceLevel, x + pw / 2, fy + face + 22, DIM);

        float maxHealth = Math.max(1.0F, p.getMaxHealth());
        List<Tile> tiles = new ArrayList<>();
        tiles.add(Tile.withBar(tr("Здоровье", "Health"), Math.round(p.getHealth()) + " / " + Math.round(maxHealth), null,
                p.getHealth() / maxHealth, GREEN));
        tiles.add(Tile.withBar(tr("Броня", "Armor"), String.valueOf(p.getArmor()), null, p.getArmor() / 20.0F, 0xFF4A86C8));
        tiles.add(Tile.withBar(tr("Сытость", "Food"), String.valueOf(p.getHungerManager().getFoodLevel()), null,
                p.getHungerManager().getFoodLevel() / 20.0F, 0xFFD9962B));
        tiles.add(Tile.of(tr("Наличные", "Cash"), "$" + grouped(HudRenderer.cash)));
        tiles.add(Tile.of(tr("Банк", "Bank"), "$" + grouped(HudRenderer.bank)));
        tiles.add(Tile.of(tr("Время в игре", "Play time"), fmtTime(metric("play"))));
        tiles.add(Tile.of(tr("Координаты", "Position"),
                p.getBlockX() + ", " + p.getBlockY() + ", " + p.getBlockZ()));
        tiles.add(Tile.of(tr("Измерение", "Dimension"), mc.world.getRegistryKey().getValue().getPath()));
        int end = grid(c, x + pw + 8, y, w - pw - 8, 130, 46, tiles);
        return Math.max(y + ph, end) + 6;
    }

    private int pageCharStats(DrawContext c, int x, int y, int w) {
        List<Tile> t = new ArrayList<>();
        t.add(Tile.of(tr("Время в игре", "Play time"), fmtTime(metric("play"))));
        t.add(Tile.of(tr("Уровень", "Level"), String.valueOf(metric("level"))));
        t.add(Tile.of(tr("Смертей", "Deaths"), String.valueOf(metric("deaths"))));
        t.add(Tile.of(tr("Убито мобов", "Mobs killed"), String.valueOf(metric("mobs"))));
        t.add(Tile.of(tr("Убито игроков", "Players killed"), String.valueOf(metric("players"))));
        t.add(Tile.of(tr("Нанесено урона", "Damage dealt"), String.valueOf(metric("damage") / 10)));
        t.add(Tile.of(tr("Получено урона", "Damage taken"), String.valueOf(metric("taken") / 10)));
        t.add(Tile.of(tr("Пройдено", "Walked"), fmtDist(metric("walk") + metric("sprint"))));
        t.add(Tile.of(tr("Прыжков", "Jumps"), String.valueOf(metric("jump"))));
        t.add(Tile.of(tr("Добыто блоков", "Blocks mined"), String.valueOf(metric("mined"))));
        t.add(Tile.of(tr("Поймано рыбы", "Fish caught"), String.valueOf(metric("fish"))));
        t.add(Tile.of(tr("Выведено животных", "Animals bred"), String.valueOf(metric("bred"))));
        t.add(Tile.of(tr("Наличные", "Cash"), "$" + grouped(HudRenderer.cash)));
        t.add(Tile.of(tr("На карте", "On the card"), "$" + grouped(HudRenderer.bank)));
        return grid(c, x, y, w, 150, 46, t);
    }

    private int pageTransport(DrawContext c, int x, int y, int w) {
        List<Tile> t = new ArrayList<>();
        t.add(Tile.of(tr("Лодка", "Boat"), fmtDist(metric("boat"))));
        t.add(Tile.of(tr("Вагонетка", "Minecart"), fmtDist(metric("minecart"))));
        t.add(Tile.of(tr("Лошадь", "Horse"), fmtDist(metric("horse"))));
        t.add(Tile.of(tr("Свинья", "Pig"), fmtDist(metric("pig"))));
        t.add(Tile.of(tr("Страйдер", "Strider"), fmtDist(metric("strider"))));
        t.add(Tile.of(tr("Полёт", "Flying"), fmtDist(metric("fly"))));
        t.add(Tile.of(tr("Плавание", "Swimming"), fmtDist(metric("swim"))));
        return grid(c, x, y, w, 150, 46, t);
    }

    private int pageProperty(DrawContext c, int x, int y, int w) {
        ClientPlayerEntity p = mc.player;
        int cy = y;
        boolean any = false;
        List<ItemStack> stacks = new ArrayList<>(p.getInventory().main);
        stacks.addAll(p.getInventory().offHand);
        for (ItemStack stack : stacks) {
            if (!(stack.getItem() instanceof GunItem gun)) {
                continue;
            }
            any = true;
            panel(c, x, cy, w, 44);
            MatrixStack m = c.getMatrices();
            m.push();
            m.translate(x + 10, cy + 6, 0);
            m.scale(2.0F, 2.0F, 1.0F);
            c.drawItem(stack, 0, 0);
            m.pop();
            text(c, stack.getName().getString(), x + 52, cy + 10, TEXT);
            int reserve = p.getAbilities().creativeMode ? 999 : p.getInventory().count(gun.getAmmoItem());
            text(c, tr("Патроны в магазине: ", "Loaded: ") + gun.getAmmo(stack) + " / " + gun.getMagazine()
                    + tr("   Запас: ", "   Reserve: ") + reserve, x + 52, cy + 24, DIM);
            cy += 50;
        }
        if (!any) {
            empty(c, x, y, w, tr("Нет имущества", "No property"),
                    tr("Оружие из инвентаря будет показано здесь.", "Weapons from your inventory are shown here."));
            return y + 100;
        }
        return cy;
    }

    private int pageSkills(DrawContext c, int x, int y, int w) {
        List<Tile> t = new ArrayList<>();
        t.add(skill(tr("Выносливость", "Stamina"), metric("sprint"), 5_000_000L, 0xFFFF8A3D));
        t.add(skill(tr("Дыхание", "Lungs"), metric("swim"), 1_000_000L, 0xFF4DA3FF));
        t.add(skill(tr("Сила", "Strength"), metric("damage"), 50_000L, 0xFFE05252));
        t.add(skill(tr("Скрытность", "Stealth"), metric("crouch"), 500_000L, 0xFF9B7BFF));
        t.add(skill(tr("Полёт", "Flying"), metric("fly"), 2_000_000L, 0xFF6FD3FF));
        t.add(skill(tr("Вождение", "Driving"), metric("boat") + metric("minecart") + metric("horse")
                + metric("pig") + metric("strider"), 5_000_000L, 0xFFFFC83D));
        t.add(skill(tr("Стрельба", "Shooting"), metric("mobs") + metric("players"), 500L, PINK));
        return grid(c, x, y, w, 170, 56, t);
    }

    private Tile skill(String name, long value, long goal, int color) {
        long progress = Math.min(100, value * 100 / goal);
        return Tile.withBar(name, progress + " / 100", tr("Растёт с практикой", "Grows with practice"),
                progress / 100.0F, color);
    }

    private int pageJobs(DrawContext c, int x, int y, int w) {
        List<Tile> t = new ArrayList<>();
        t.add(job(tr("Шахтёр", "Miner"), metric("mined"), 40, 0xFFB0B0B0));
        t.add(job(tr("Лесоруб", "Lumberjack"), metric("logs"), 20, 0xFFB5651D));
        t.add(job(tr("Фермер", "Farmer"), metric("crops"), 20, GREEN));
        t.add(job(tr("Рыбак", "Fisherman"), metric("fish"), 3, 0xFF4DA3FF));
        t.add(job(tr("Охотник", "Hunter"), metric("mobs"), 5, 0xFFE05252));
        t.add(job(tr("Строитель", "Builder"), metric("placed"), 60, 0xFFFFC83D));
        return grid(c, x, y, w, 170, 56, t);
    }

    /** Level n needs step * n^2 actions. */
    private Tile job(String name, long value, int step, int color) {
        long level = (long) Math.floor(Math.sqrt(value / (double) step));
        long from = step * level * level;
        long to = step * (level + 1) * (level + 1);
        float frac = to == from ? 0.0F : (value - from) / (float) (to - from);
        return Tile.withBar(name, tr("Уровень ", "Level ") + level, value + " / " + to, frac, color);
    }

    // ---- animations

    private int pageActions(DrawContext c, int x, int y, int w) {
        int tw = Math.min(170, w);
        panel(c, x, y, tw, 70);
        text(c, tr("Свист", "Whistle"), x + 10, y + 10, TEXT);
        text(c, tr("Привлечь внимание", "Get attention"), x + 10, y + 22, DIM);
        button(c, x + 10, y + 40, tw - 20, 20, tr("Свистнуть", "Whistle"), true, () -> {
            close();
            ClientPlayNetworking.send(MajesticraftMod.WHISTLE_PACKET, PacketByteBufs.empty());
        });
        text(c, tr("Остальные действия появятся позже.", "More actions will come later."), x, y + 82, DIM);
        return y + 100;
    }

    // ---- quests

    private record Quest(String ru, String en, String ruNote, String enNote, String metric, long goal) {
    }

    private static final Quest[] QUESTS = {
            new Quest("Первые шаги", "First steps", "Пройдите 1 км", "Walk 1 km", "walk", 100_000),
            new Quest("Дальний путь", "Long road", "Пройдите 10 км", "Walk 10 km", "walk", 1_000_000),
            new Quest("Охота начинается", "The hunt begins", "Убейте 10 мобов", "Kill 10 mobs", "mobs", 10),
            new Quest("Добытчик", "Digger", "Добудьте 200 блоков", "Mine 200 blocks", "mined", 200),
            new Quest("Дровосек", "Woodcutter", "Срубите 50 брёвен", "Chop 50 logs", "logs", 50),
            new Quest("Рыбалка", "Fishing", "Поймайте 5 рыб", "Catch 5 fish", "fish", 5),
            new Quest("Фермер", "Farmer", "Соберите 50 урожая", "Harvest 50 crops", "crops", 50),
            new Quest("Спринтер", "Sprinter", "Пробегите 500 м", "Sprint 500 m", "sprint", 50_000),
            new Quest("Богач", "Rich", "Накопите $5 000 наличными", "Hold $5,000 cash", "cash", 5_000),
            new Quest("Строитель", "Builder", "Поставьте 300 блоков", "Place 300 blocks", "placed", 300)
    };

    private int pageQuests(DrawContext c, int x, int y, int w, boolean active) {
        List<Quest> shown = new ArrayList<>();
        List<Quest> finished = new ArrayList<>();
        for (Quest q : QUESTS) {
            float p = Math.min(1.0F, metric(q.metric()) / (float) q.goal());
            if (p >= 1.0F) {
                finished.add(q);
            } else if (active ? p > 0.0F : p == 0.0F) {
                shown.add(q);
            }
        }
        if (active) {
            shown.addAll(finished);                    // finished quests stay at the bottom of the active list
        }
        if (shown.isEmpty()) {
            empty(c, x, y, w, tr("Нет заданий", "No quests"),
                    active ? tr("Начните выполнять любое доступное задание.", "Start any available quest.")
                            : tr("Все задания уже начаты.", "All quests are already started."));
            return y + 100;
        }
        int cy = y;
        for (Quest q : shown) {
            long value = metric(q.metric());
            float p = Math.min(1.0F, value / (float) q.goal());
            boolean done = p >= 1.0F;
            panel(c, x, cy, w, 48);
            text(c, tr(q.ru(), q.en()), x + 10, cy + 8, done ? GREEN : TEXT);
            text(c, tr(q.ruNote(), q.enNote()), x + 10, cy + 20, DIM);
            bar(c, x + 10, cy + 36, w - 100, 4, p, done ? GREEN : PINK);
            textRight(c, done ? tr("Выполнено", "Done") : Math.min(value, q.goal()) + " / " + q.goal(),
                    x + w - 10, cy + 34, DIM);
            cy += 54;
        }
        return cy;
    }

    private int pageAchievements(DrawContext c, int x, int y, int w, float delta) {
        c.fill(bodyX, bodyY, bodyX + bodyW, bodyY + bodyH, PANEL);
        if (advScreen != null) {
            advScreen.render(c, mouseX, mouseY, delta);
        }
        return bodyY + bodyH;
    }

    private int pageCalendar(DrawContext c, int x, int y, int w) {
        LocalDate first = LocalDate.now().withDayOfMonth(1).plusMonths(calendarShift);
        Locale loc = ru() ? new Locale("ru") : Locale.ENGLISH;
        String title = first.getMonth().getDisplayName(TextStyle.FULL_STANDALONE, loc) + " " + first.getYear();
        title = title.substring(0, 1).toUpperCase(loc) + title.substring(1);
        button(c, x, y, 22, 18, "<", false, () -> calendarShift--);
        button(c, x + 26, y, 22, 18, ">", false, () -> calendarShift++);
        textBold(c, title, x + 58, y + 5, TEXT);
        int top = y + 26;
        int cell = Math.min(70, (w - 6 * 4) / 7);
        for (int d = 0; d < 7; d++) {
            String name = java.time.DayOfWeek.of(d + 1).getDisplayName(TextStyle.SHORT_STANDALONE, loc);
            text(c, name, x + d * (cell + 4) + 6, top, DIM);
        }
        top += 14;
        int offset = first.getDayOfWeek().getValue() - 1;
        int days = first.lengthOfMonth();
        LocalDate today = LocalDate.now();
        for (int day = 1; day <= days; day++) {
            int idx = offset + day - 1;
            int cx = x + (idx % 7) * (cell + 4);
            int cy = top + (idx / 7) * (cell / 2 + 4);
            boolean isToday = first.withDayOfMonth(day).equals(today);
            c.fill(cx, cy, cx + cell, cy + cell / 2, isToday ? PINK : PANEL);
            text(c, String.valueOf(day), cx + 6, cy + 6, TEXT);
        }
        int rows = (offset + days + 6) / 7;
        return top + rows * (cell / 2 + 4) + 6;
    }

    // ---- events

    private int pageEvents(DrawContext c, int x, int y, int w) {
        panel(c, x, y, w, 40);
        c.fill(x + 8, y + 8, x + 32, y + 32, GOLD);
        text(c, tr("Ежедневные события", "Daily events"), x + 42, y + 10, TEXT);
        text(c, tr("Сегодня событий нет.", "No events today."), x + 42, y + 22, DIM);
        String[] ruTabs = {"Главные", "Семейные", "Криминальные", "Государственные", "Нейтральные"};
        String[] enTabs = {"Main", "Family", "Criminal", "State", "Neutral"};
        int tx = x;
        for (int i = 0; i < ruTabs.length; i++) {
            String label = tr(ruTabs[i], enTabs[i]);
            int tw = textRenderer.getWidth(label) + 20;
            final int index = i;
            boolean sel = i == eventTab;
            c.fill(tx, y + 50, tx + tw, y + 70, sel ? PINK : PANEL);
            text(c, label, tx + 10, y + 56, TEXT);
            addHit(tx, y + 50, tw, 20, true, () -> eventTab = index);
            tx += tw + 4;
        }
        empty(c, x, y + 80, w, tr("Недоступно", "Unavailable"),
                tr("События появятся, когда на сервере будут запущены активности.",
                        "Events appear when the server starts activities."));
        return y + 180;
    }

    // ---- shop and money

    private void buy(String id, int times) {
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(id);
        buf.writeVarInt(times);
        ClientPlayNetworking.send(MajesticraftMod.BUY_PACKET, buf);
        play(MajesticraftMod.UI_CONFIRM);
    }

    private int pageShop(DrawContext c, int x, int y, int w, boolean weapons) {
        int cy = y;
        for (ShopCatalog.Entry e : ShopCatalog.ENTRIES) {
            if (e.weapon() != weapons) {
                continue;
            }
            panel(c, x, cy, w, 52);
            Item item = Registries.ITEM.get(new Identifier(e.id()));
            MatrixStack m = c.getMatrices();
            m.push();
            m.translate(x + 10, cy + 10, 0);
            m.scale(2.0F, 2.0F, 1.0F);
            c.drawItem(new ItemStack(item), 0, 0);
            m.pop();
            text(c, tr(e.ru(), e.en()), x + 54, cy + 12, TEXT);
            text(c, "$" + grouped(e.price()), x + 54, cy + 26, HudRenderer.cash >= e.price() ? GOLD : 0xFFE05252);
            int bx = x + w - 90;
            button(c, bx, cy + 15, 80, 22, tr("Купить", "Buy"), true, () -> buy(e.id(), 1));
            if (!weapons) {
                button(c, bx - 54, cy + 15, 48, 22, "x5", false, () -> buy(e.id(), 5));
            }
            cy += 58;
        }
        text(c, tr("Оплата наличными: $", "Paid in cash: $") + grouped(HudRenderer.cash), x, cy + 2, DIM);
        return cy + 16;
    }

    private int pageShopMain(DrawContext c, int x, int y, int w) {
        panel(c, x, y, w, 70);
        c.fill(x + 1, y + 1, x + 5, y + 69, PINK);
        textScaled(c, tr("Оружейная", "Gun shop"), x + 16, y + 12, TEXT, 1.4F);
        text(c, tr("Револьвер, карабин и патроны за наличные.", "Revolver, carbine and ammo for cash."), x + 16, y + 34, DIM);
        button(c, x + 16, y + 46, 110, 18, tr("К оружию", "Weapons"), true, () -> selectItem(5, 1));
        int cy = y + 82;
        text(c, tr("Ваши наличные: $", "Your cash: $") + grouped(HudRenderer.cash), x, cy, GOLD);
        text(c, tr("Пополнить счёт можно командами /cash и /bank (операторы).", "Operators add money with /cash and /bank."),
                x, cy + 14, DIM);
        return cy + 34;
    }

    private void bankCommand(String name, long amount) {
        if (amount <= 0 || mc.getNetworkHandler() == null) {
            return;
        }
        mc.getNetworkHandler().sendChatCommand(name + " " + amount);
        play(MajesticraftMod.UI_CONFIRM);
    }

    private int pageCurrency(DrawContext c, int x, int y, int w) {
        List<Tile> t = new ArrayList<>();
        t.add(Tile.of(tr("Наличные", "Cash"), "$" + grouped(HudRenderer.cash)));
        t.add(Tile.of(tr("Банковская карта", "Bank card"), "$" + grouped(HudRenderer.bank)));
        int cy = grid(c, x, y, w, 200, 46, t);
        int bw = Math.min(120, (w - 16) / 3);
        text(c, tr("Положить на карту", "Deposit"), x, cy + 2, DIM);
        button(c, x, cy + 14, bw, 20, "$100", false, () -> bankCommand("deposit", 100));
        button(c, x + bw + 8, cy + 14, bw, 20, "$1 000", false, () -> bankCommand("deposit", 1000));
        button(c, x + (bw + 8) * 2, cy + 14, bw, 20, tr("Всё", "All"), true,
                () -> bankCommand("deposit", HudRenderer.cash));
        text(c, tr("Снять с карты", "Withdraw"), x, cy + 44, DIM);
        button(c, x, cy + 56, bw, 20, "$100", false, () -> bankCommand("withdraw", 100));
        button(c, x + bw + 8, cy + 56, bw, 20, "$1 000", false, () -> bankCommand("withdraw", 1000));
        button(c, x + (bw + 8) * 2, cy + 56, bw, 20, tr("Всё", "All"), true,
                () -> bankCommand("withdraw", HudRenderer.bank));
        return cy + 90;
    }

    // ---- statistics and rules

    private int pageGameStats(DrawContext c, int x, int y, int w) {
        if (statRows.isEmpty()) {
            empty(c, x, y, w, tr("Загрузка...", "Loading..."), tr("Данные приходят с сервера.", "The data comes from the server."));
            return y + 100;
        }
        int cy = y;
        for (int i = 0; i < statRows.size(); i++) {
            String[] row = statRows.get(i);
            c.fill(x, cy, x + w, cy + 16, i % 2 == 0 ? PANEL : PANEL2);
            text(c, row[0], x + 8, cy + 4, TEXT);
            textRight(c, row[1], x + w - 8, cy + 4, 0xFFD0D0D6);
            cy += 16;
        }
        return cy + 4;
    }

    private static final String[] RULES_GENERAL_RU = {
            "1. Уважайте других игроков: оскорбления и травля запрещены.",
            "2. Запрещено использовать читы, баги и сторонние программы, дающие преимущество.",
            "3. Не разрушайте и не грабьте чужие постройки без причины в игре.",
            "4. Деньги и предметы нельзя получать нечестным путём: дюп и обман наказываются.",
            "5. Решения администрации обсуждаются в обращениях, а не в общем чате.",
            "6. Реклама других серверов запрещена."};
    private static final String[] RULES_GENERAL_EN = {
            "1. Respect other players: insults and harassment are forbidden.",
            "2. Cheats, exploits and third-party programs that give an advantage are forbidden.",
            "3. Do not destroy or rob other people's builds without a reason in the game.",
            "4. Money and items must be earned fairly: duping and fraud are punished.",
            "5. Discuss decisions of the staff in a support request, not in the public chat.",
            "6. Advertising other servers is forbidden."};
    private static final String[] RULES_WEAPONS_RU = {
            "1. Оружие используется только в рамках сюжета: стрельба без причины запрещена.",
            "2. Убийство игрока без игровой причины считается нарушением.",
            "3. Нельзя стрелять в игроков в зонах, объявленных безопасными.",
            "4. Патроны покупаются в магазине за наличные; передача оружия допускается.",
            "5. Не используйте оружие, чтобы забирать вещи у новичков."};
    private static final String[] RULES_WEAPONS_EN = {
            "1. Weapons are used within the story only: shooting for no reason is forbidden.",
            "2. Killing a player without an in-game reason is a violation.",
            "3. Do not shoot players in zones declared safe.",
            "4. Ammo is bought in the shop for cash; handing weapons over is allowed.",
            "5. Do not use weapons to take things from new players."};

    private int pageRules(DrawContext c, int x, int y, int w, boolean weapons) {
        String[] lines = ru() ? (weapons ? RULES_WEAPONS_RU : RULES_GENERAL_RU)
                : (weapons ? RULES_WEAPONS_EN : RULES_GENERAL_EN);
        List<List<OrderedText>> wrapped = new ArrayList<>();
        int total = 20;
        for (String line : lines) {
            List<OrderedText> parts = textRenderer.wrapLines(StringVisitable.plain(line), w - 24);
            wrapped.add(parts);
            total += parts.size() * 11 + 6;
        }
        panel(c, x, y, w, total);
        int cy = y + 10;
        for (List<OrderedText> parts : wrapped) {
            for (OrderedText part : parts) {
                c.drawText(textRenderer, part, x + 12, cy, 0xFFD0D0D6, false);
                cy += 11;
            }
            cy += 6;
        }
        return cy + 10;
    }

    // ------------------------------------------------------------ input

    @Override
    public void close() {
        play(MajesticraftMod.UI_CLOSE);
        super.close();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (settings.listening()) {
            return settings.mouseClicked(mx, my, button);          // the next mouse button becomes the key
        }
        if (button == 0) {
            for (int i = hits.size() - 1; i >= 0; i--) {
                Hit h = hits.get(i);
                if (mx >= h.x0() && mx < h.x1() && my >= h.y0() && my < h.y1()
                        && (!h.inBody() || (my >= bodyY && my < bodyY + bodyH))) {
                    h.run().run();
                    return true;
                }
            }
        }
        String id = pageId();
        if (id.startsWith("set.") && settings.mouseClicked(mx, my, button)) {
            return true;
        }
        if (id.equals("quest.achievements") && advScreen != null && mx >= mainX) {
            return advScreen.mouseClicked(mx, my, button);
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        settings.mouseReleased();
        if (advScreen != null && pageId().equals("quest.achievements")) {
            return advScreen.mouseReleased(mx, my, button);
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (pageId().startsWith("set.") && settings.mouseDragged(mx)) {
            return true;
        }
        if (advScreen != null && pageId().equals("quest.achievements")) {
            return advScreen.mouseDragged(mx, my, button, dx, dy);
        }
        return super.mouseDragged(mx, my, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double amount) {
        if (mx < sideW) {
            sideScroll -= (int) Math.signum(amount) * 14;
            return true;
        }
        if (pageId().startsWith("set.")) {
            return settings.mouseScrolled(mx, my, amount);
        }
        scroll -= (int) Math.signum(amount) * 18;
        return true;
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (pageId().startsWith("set.") && settings.keyPressed(keyCode, scanCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE
                || (MajesticraftClient.menuKey != null && MajesticraftClient.menuKey.matchesKey(keyCode, scanCode))) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }
}
