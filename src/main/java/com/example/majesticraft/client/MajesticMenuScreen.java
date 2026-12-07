package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.economy.CaseCatalog;
import com.example.majesticraft.economy.CaseSystem;
import com.example.majesticraft.economy.CurrencyCatalog;
import com.example.majesticraft.economy.ShopCatalog;
import com.example.majesticraft.item.GunItem;
import com.mojang.blaze3d.systems.RenderSystem;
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
import net.minecraft.util.Util;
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
import java.util.Random;

/**
 * The main menu on F2, in the style of an RP server menu: a dark sidebar with collapsible sections and a player
 * header (the menu opens with the sidebar only, the page area appears when a page is chosen), a top bar with the page
 * title and the CraftCoin balance, and a page area. Pages use real data of the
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

    private record Section(String ru, String en, int color, String icon, Item2[] items) {
    }

    private static Item2 it(String id, String ru, String en) {
        return new Item2(id, ru, en);
    }

    private static final Section[] SECTIONS = {
            new Section("Персонаж", "Character", 0xFFFF8A3D, "char", new Item2[]{
                    it("char.main", "Основное", "Main"), it("char.stats", "Статистика", "Statistics"),
                    it("char.transport", "Транспорт", "Transport"), it("char.property", "Имущество", "Property"),
                    it("char.skills", "Навыки", "Skills"), it("char.jobs", "Работы", "Jobs")}),
            new Section("Анимации", "Animations", 0xFF4DA3FF, "anim", new Item2[]{
                    it("anim.actions", "Действия", "Actions"), it("anim.poses", "Позы", "Poses"),
                    it("anim.dances", "Танцы", "Dances"), it("anim.wheel", "Круговое меню", "Wheel menu")}),
            new Section("Задания", "Quests", PINK, "quests", new Item2[]{
                    it("quest.active", "Активные", "Active"), it("quest.achievements", "Достижения", "Achievements"),
                    it("quest.available", "Доступные", "Available"), it("quest.factions", "Фракции", "Factions"),
                    it("quest.calendar", "Календарь", "Calendar")}),
            new Section("События", "Events", 0xFFFFC83D, "events", new Item2[]{it("events", "События", "Events")}),
            new Section("Обращения", "Support", 0xFF9B7BFF, "support", new Item2[]{it("support", "Обращения", "Support")}),
            new Section("Магазин", "Shop", 0xFFEFEFEF, "shop", new Item2[]{
                    it("shop.main", "Главная", "Main"), it("shop.topup", "Пополнить", "Top up"),
                    it("shop.cases", "Кейсы", "Cases"), it("shop.weapons", "Оружие", "Weapons"),
                    it("shop.ammo", "Патроны", "Ammo"), it("shop.currency", "Валюта", "Currency")}),
            new Section("Мини-игры", "Mini-games", 0xFF4CC38A, "minigames", new Item2[]{it("minigames", "Мини-игры", "Mini-games")}),
            new Section("Игровая статистика", "Game statistics", 0xFF6FD3FF, "gamestats",
                    new Item2[]{it("gamestats", "Игровая статистика", "Game statistics")}),
            new Section("Правила сервера", "Server rules", 0xFFB0B0B0, "rules", new Item2[]{
                    it("rules.general", "Общие положения", "General"), it("rules.weapons", "Оружие и стрельба", "Weapons")}),
            new Section("Настройки", "Settings", PINK, "settings", new Item2[]{
                    it("set.0", "Управление", "Controls"), it("set.1", "Клавиши", "Keys"), it("set.2", "Звук", "Sound"),
                    it("set.3", "Графика", "Graphics"), it("set.4", "Видео", "Video"), it("set.5", "Прицел", "Crosshair"),
                    it("set.6", "Прочее", "Other")})
    };

    // ------------------------------------------------------------ state
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final SettingsPanel settings;
    private AdvancementsScreen advScreen;
    /** The chosen page; -1 until the player picks one (then only the sidebar is shown). */
    private int sec = -1;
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

    // cases
    /** Id of the opened case page; null shows the list of cases. */
    private String caseView;
    private int buyCount = 1;
    private int openCount = 1;
    private boolean fastOpen;
    private boolean draggingBuy;
    private int sliderX;
    private int sliderW;
    private double clickX;
    /** The open request is sent; waiting for the prizes. */
    private boolean awaiting;
    private int awaitAge;
    private Roll roll;
    /** Buttons of the roulette window; while it is open, only they react. */
    private final List<Hit> overlayHits = new ArrayList<>();
    private boolean collectOverlay;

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
        if (roll != null && !collectOverlay) {
            return false;                       // the roulette window is modal
        }
        return mouseX >= x && mouseX < x + w && mouseY >= y && mouseY < y + h
                && mouseY >= bodyY && mouseY < bodyY + bodyH;
    }

    private void addHit(int x, int y, int w, int h, boolean inBody, Runnable run) {
        (collectOverlay ? overlayHits : hits).add(new Hit(x, y, x + w, y + h, inBody, run));
    }

    /** A flat button; pink when primary. The click is registered in the hit list. */
    private void button(DrawContext c, int x, int y, int w, int h, String label, boolean primary, Runnable run) {
        button(c, x, y, w, h, label, primary, true, run);
    }

    /** A disabled button is dimmed and only plays the error sound. */
    private void button(DrawContext c, int x, int y, int w, int h, String label, boolean primary, boolean enabled,
                        Runnable run) {
        boolean hover = enabled && over(x, y, w, h);
        int bg = !enabled ? 0xFF1A1A1E : primary ? (hover ? 0xFFFF5A8E : PINK) : (hover ? 0xFF2E2E34 : PANEL2);
        c.fill(x, y, x + w, y + h, bg);
        String shown = textRenderer.trimToWidth(label, w - 8);
        text(c, shown, x + (w - textRenderer.getWidth(shown)) / 2, y + (h - 8) / 2, enabled ? TEXT : 0xFF5E5E66);
        addHit(x, y, w, h, true, enabled ? run : () -> play(MajesticraftMod.INV_ERROR));
    }

    // ------------------------------------------------------------ pictures

    private static final Map<String, Identifier> TEXTURES = new HashMap<>();

    private static Identifier texture(String path) {
        return TEXTURES.computeIfAbsent(path, p -> new Identifier("majesticraft", "textures/gui/menu/" + p));
    }

    /** A picture of tw x th pixels, optionally tinted (argb, white = as it is). */
    private void tex(DrawContext c, String path, int x, int y, int w, int h, int tw, int th, int tint) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(((tint >> 16) & 255) / 255.0F, ((tint >> 8) & 255) / 255.0F,
                (tint & 255) / 255.0F, ((tint >>> 24) & 255) / 255.0F);
        c.drawTexture(texture(path), x, y, w, h, 0.0F, 0.0F, tw, th, tw, th);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
    }

    /** One of the white line icons (textures/gui/menu/icons), painted in the given colour. */
    private void icon(DrawContext c, String name, int x, int y, int size, int tint) {
        tex(c, "icons/" + name + ".png", x, y, size, size, 64, 64, tint);
    }

    private void coin(DrawContext c, int x, int y, int size) {
        icon(c, "craftcoin", x, y, size, 0xFFFFFFFF);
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
        if (awaiting && ++awaitAge > 200) {
            awaiting = false;                       // the answer never came: allow another try
        }
        if (roll != null) {
            if (roll.age < ROLL_TICKS) {
                roll.age++;
            }
            if (roll.age >= ROLL_TICKS && !roll.sounded) {
                roll.sounded = true;
                play(MajesticraftMod.UI_CONFIRM);
            }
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
        return sec < 0 ? "" : SECTIONS[sec].items()[item].id();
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
        caseView = null;
        roll = null;
        awaiting = false;
        draggingBuy = false;
    }

    private void selectSection(int s) {
        if (SECTIONS[s].items().length > 1) {
            // a section with several pages only unfolds (one at a time); the page is chosen inside it
            boolean wasOpen = open[s];
            java.util.Arrays.fill(open, false);
            open[s] = !wasOpen;
            play(MajesticraftMod.UI_TAB);
            return;
        }
        selectItem(s, 0);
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

    /** Opens the page with this id and unfolds its section in the sidebar. */
    private void selectById(String id) {
        for (int s = 0; s < SECTIONS.length; s++) {
            for (int k = 0; k < SECTIONS[s].items().length; k++) {
                if (id.equals(SECTIONS[s].items()[k].id())) {
                    java.util.Arrays.fill(open, false);
                    open[s] = SECTIONS[s].items().length > 1;
                    selectItem(s, k);
                    return;
                }
            }
        }
    }

    // ------------------------------------------------------------ drawing: frame

    @Override
    public void render(DrawContext c, int mx, int my, float delta) {
        mouseX = mx;
        mouseY = my;
        hits.clear();
        overlayHits.clear();

        // The menu opens with the sidebar only; the game stays visible until a page is chosen.
        if (sec >= 0) {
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
            if (roll != null) {
                // item pictures are drawn high in front (z), so the window is lifted above the ones of the page
                c.getMatrices().push();
                c.getMatrices().translate(0.0F, 0.0F, 400.0F);
                c.enableScissor(bodyX - 2, bodyY, bodyX + bodyW + 2, bodyY + bodyH);
                drawRollOverlay(c, delta);
                c.disableScissor();
                c.getMatrices().pop();
            }

            drawTopBar(c);
        }
        drawSidebar(c);
    }

    @Override
    public void renderBackground(DrawContext context) {
        // everything is drawn in render()
    }

    private void drawTopBar(DrawContext c) {
        c.fill(mainX, 0, width, bodyY - 4, BG);
        boolean inCase = pageId().equals("shop.cases") && caseView != null && CaseCatalog.find(caseView) != null;
        int titleX = bodyX;
        String title;
        if (inCase) {
            CaseCatalog.Case opened = CaseCatalog.find(caseView);
            title = tr(opened.ru(), opened.en());
            boolean hover = roll == null && mouseX >= bodyX && mouseX < bodyX + 22 && mouseY >= 4 && mouseY < 24;
            c.fill(bodyX, 4, bodyX + 22, 24, hover ? 0xFF2E2E34 : PANEL2);
            icon(c, "back", bodyX + 6, 9, 10, TEXT);
            addHit(bodyX, 4, 22, 20, false, () -> {
                caseView = null;
                scroll = 0;
                play(MajesticraftMod.UI_BACK);
            });
            titleX = bodyX + 30;
        } else {
            title = tr(SECTIONS[sec].items()[item].ru(), SECTIONS[sec].items()[item].en());
        }
        title = title.toUpperCase(ru() ? new Locale("ru") : Locale.ENGLISH);
        textBold(c, title, titleX, 10, TEXT);

        // the donate currency and the way to top it up (instead of cash and bank)
        String topup = tr("Пополнить", "Top up");
        int bw = textRenderer.getWidth(topup) + 30;
        int bx = width - 14 - bw;
        boolean hover = roll == null && mouseX >= bx && mouseX < bx + bw && mouseY >= 4 && mouseY < 24;
        c.fill(bx, 4, bx + bw, 24, hover ? 0xFF2E2E34 : PANEL2);
        icon(c, "plus", bx + 8, 9, 10, TEXT);
        text(c, topup, bx + 22, 10, TEXT);
        addHit(bx, 4, bw, 20, false, () -> selectById("shop.topup"));

        String amount = grouped(CraftWallet.coins);
        int pw = textRenderer.getWidth(amount) + 32;
        int px = bx - 6 - pw;
        c.fill(px, 4, px + pw, 24, LINE);
        c.fill(px + 1, 5, px + pw - 1, 23, PANEL);
        coin(c, px + 7, 7, 14);
        text(c, amount, px + 25, 10, TEXT);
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
            boolean hover = roll == null && mouseX < sideW && mouseY >= y && mouseY < y + 17 && mouseY < viewH;
            if (selected) {
                c.fillGradient(4, y, sideW - 6, y + 17, 0x66FF2D6E, 0x22FF2D6E);
                c.fill(4, y, 6, y + 17, PINK);
            } else if (hover) {
                c.fill(4, y, sideW - 6, y + 17, 0xFF141417);
            }
            icon(c, section.icon(), 10, y + 3, 11, selected || hover ? section.color() : 0xFFA6A6B0);
            text(c, textRenderer.trimToWidth(tr(section.ru(), section.en()), sideW - 50), 26, y + 5,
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
                    boolean over = roll == null && mouseX < sideW && mouseY >= y && mouseY < y + 14 && mouseY < viewH;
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
            case "shop.topup":
                return pageTopup(c, x, y, w);
            case "shop.cases":
                return pageCases(c, x, y, w);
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
        tiles.add(Tile.of(tr("Здоровье", "Health"), Math.round(p.getHealth()) + " / " + Math.round(maxHealth)));
        tiles.add(Tile.of(tr("Броня", "Armor"), String.valueOf(p.getArmor())));
        tiles.add(Tile.of(tr("Сытость", "Food"), String.valueOf(p.getHungerManager().getFoodLevel())));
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
        String[][] links = {
                {"shop.cases", "Кейсы", "Cases", "Откройте кейс за CraftCoin и получите случайный приз.",
                        "Open a case for CraftCoin and get a random prize."},
                {"shop.topup", "Пополнить", "Top up", "Пополните баланс CraftCoin.", "Top up your CraftCoin balance."},
                {"shop.currency", "Валюта", "Currency", "Обменяйте CraftCoin на игровые доллары.",
                        "Exchange CraftCoin for game dollars."},
                {"shop.weapons", "Оружие", "Weapons", "Револьвер и карабины за наличные.", "Revolver and carbines for cash."},
                {"shop.ammo", "Патроны", "Ammo", "Патроны к оружию за наличные.", "Ammo for your weapons, paid in cash."}};
        int cy = y;
        for (int i = 0; i < links.length; i++) {
            String[] link = links[i];
            panel(c, x, cy, w, 50);
            c.fill(x + 1, cy + 1, x + 5, cy + 49, i < 3 ? PINK : 0xFF55555E);
            textScaled(c, tr(link[1], link[2]), x + 16, cy + 9, TEXT, 1.2F);
            text(c, textRenderer.trimToWidth(tr(link[3], link[4]), w - 150), x + 16, cy + 28, DIM);
            final String target = link[0];
            button(c, x + w - 110, cy + 14, 98, 22, tr("Открыть", "Open"), i < 3, () -> selectById(target));
            cy += 56;
        }
        coin(c, x, cy + 2, 12);
        text(c, tr("Ваши CraftCoin: ", "Your CraftCoin: ") + grouped(CraftWallet.coins), x + 16, cy + 4, TEXT);
        text(c, tr("Наличные: $", "Cash: $") + grouped(HudRenderer.cash), x, cy + 20, GOLD);
        return cy + 40;
    }

    /** A note in a panel; returns the y under it. */
    private int note(DrawContext c, int x, int y, int w, String s, int color) {
        List<OrderedText> lines = textRenderer.wrapLines(StringVisitable.plain(s), w - 24);
        int h = lines.size() * 11 + 14;
        panel(c, x, y, w, h);
        int ly = y + 7;
        for (OrderedText line : lines) {
            c.drawText(textRenderer, line, x + 12, ly, color, false);
            ly += 11;
        }
        return y + h;
    }

    // ---- CraftCoin: top up

    private static final long[] TOPUP_AMOUNTS = {100, 500, 1_000, 2_500, 5_000, 10_000};

    private int pageTopup(DrawContext c, int x, int y, int w) {
        panel(c, x, y, w, 64);
        c.fill(x + 1, y + 1, x + 5, y + 63, PINK);
        coin(c, x + 16, y + 14, 36);
        text(c, tr("Ваш баланс", "Your balance"), x + 64, y + 14, DIM);
        textScaled(c, grouped(CraftWallet.coins) + " CraftCoin", x + 64, y + 28, TEXT, 1.6F);

        int cy = note(c, x, y + 72, w, tr(
                "CraftCoin - донатная валюта. За неё покупаются кейсы и игровые доллары в магазине.",
                "CraftCoin is the donate currency. It buys cases and game dollars in the shop."), DIM) + 8;

        int gap = 8;
        int cols = Math.max(1, (w + gap) / (150 + gap));
        int tw = (w - gap * (cols - 1)) / cols;
        int th = 78;
        for (int i = 0; i < TOPUP_AMOUNTS.length; i++) {
            int tx = x + (i % cols) * (tw + gap);
            int ty = cy + (i / cols) * (th + gap);
            panel(c, tx, ty, tw, th);
            coin(c, tx + 10, ty + 10, 24);
            textScaled(c, grouped(TOPUP_AMOUNTS[i]), tx + 42, ty + 11, TEXT, 1.4F);
            text(c, "CraftCoin", tx + 42, ty + 26, DIM);
            button(c, tx + 10, ty + th - 28, tw - 20, 20, tr("Пополнить", "Top up"), true, this::topup);
        }
        int rows = (TOPUP_AMOUNTS.length + cols - 1) / cols;
        cy += rows * (th + gap);
        if (CraftWallet.donateUrl == null || CraftWallet.donateUrl.isBlank()) {
            cy = note(c, x, cy, w, tr(
                    "Приём платежей пока не подключён. Администратор может выдать CraftCoin командой "
                            + "/craftcoin give <игрок> <количество>.",
                    "Payments are not connected yet. An operator can give CraftCoin with "
                            + "/craftcoin give <player> <amount>."), GOLD);
        } else {
            cy = note(c, x, cy, w, tr("Оплата откроется в браузере.", "The payment page opens in your browser."), DIM);
        }
        return cy + 6;
    }

    private void topup() {
        String url = CraftWallet.donateUrl;
        if (url == null || url.isBlank()) {
            play(MajesticraftMod.INV_ERROR);
            return;
        }
        try {
            Util.getOperatingSystem().open(new java.net.URI(url));
            play(MajesticraftMod.UI_CONFIRM);
        } catch (java.net.URISyntaxException | RuntimeException e) {
            play(MajesticraftMod.INV_ERROR);
        }
    }

    // ---- CraftCoin: currency (payment cards)

    private void bankCommand(String name, long amount) {
        if (amount <= 0 || mc.getNetworkHandler() == null) {
            return;
        }
        mc.getNetworkHandler().sendChatCommand(name + " " + amount);
        play(MajesticraftMod.UI_CONFIRM);
    }

    private void buyCurrency(CurrencyCatalog.Pack pack) {
        if (CraftWallet.coins < pack.coins()) {
            play(MajesticraftMod.INV_ERROR);
            return;
        }
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(pack.id(), 32);
        ClientPlayNetworking.send(CaseSystem.BUY_CURRENCY_PACKET, buf);
        play(MajesticraftMod.UI_CONFIRM);
    }

    private int pageCurrency(DrawContext c, int x, int y, int w) {
        int gap = 8;
        int cols = Math.max(1, Math.min(3, (w + gap) / (200 + gap)));
        int tw = (w - gap * (cols - 1)) / cols;
        int cardW = Math.min(tw - 40, 120);
        int cardH = cardW * 160 / 256;
        int th = 116 + cardH;
        for (int i = 0; i < CurrencyCatalog.PACKS.size(); i++) {
            CurrencyCatalog.Pack pack = CurrencyCatalog.PACKS.get(i);
            int tx = x + (i % cols) * (tw + gap);
            int ty = y + (i / cols) * (th + gap);
            panel(c, tx, ty, tw, th);

            long base = pack.cash() * 100 / (100 + pack.bonusPercent());
            long bonus = pack.cash() - base;
            text(c, textRenderer.trimToWidth(tr("Платёжная карта", "Payment card"), tw - 20), tx + 10, ty + 10, DIM);
            textScaled(c, "$" + grouped(base), tx + 10, ty + 22, TEXT, 1.4F);
            if (bonus > 0) {
                String tag = "+" + pack.bonusPercent() + "% ($" + grouped(bonus) + ")";
                int tagW = textRenderer.getWidth(tag) + 8;
                c.fill(tx + tw - 10 - tagW, ty + 9, tx + tw - 10, ty + 21, 0xFF1F6B45);
                text(c, tag, tx + tw - 6 - tagW, ty + 11, 0xFFB8F2D2);
            }
            tex(c, "cards/" + pack.art() + ".png", tx + (tw - cardW) / 2, ty + 42, cardW, cardH, 256, 160, 0xFFFFFFFF);

            String desc = tr(pack.ru(), pack.en()) + ": " + tr("получите $", "get $") + grouped(pack.cash())
                    + tr(" игровых долларов.", " game dollars.");
            int dy = ty + 42 + cardH + 6;
            int lines = 0;
            for (OrderedText line : textRenderer.wrapLines(StringVisitable.plain(desc), tw - 20)) {
                if (lines++ >= 2) {
                    break;
                }
                c.drawText(textRenderer, line, tx + 10, dy + (lines - 1) * 11, DIM, false);
            }
            boolean can = CraftWallet.coins >= pack.coins();
            coin(c, tx + 10, dy + 25, 12);
            text(c, grouped(pack.coins()), tx + 26, dy + 27, can ? TEXT : 0xFFE05252);
            button(c, tx + 10, ty + th - 28, tw - 20, 20, tr("Приобрести", "Buy"), true, can,
                    () -> buyCurrency(pack));
        }
        int rows = (CurrencyCatalog.PACKS.size() + cols - 1) / cols;
        int cy = y + rows * (th + gap) + 4;

        // the bank stays here: cash <-> card
        textBold(c, tr("БАНК", "BANK"), x, cy, TEXT);
        cy += 14;
        List<Tile> t = new ArrayList<>();
        t.add(Tile.of(tr("Наличные", "Cash"), "$" + grouped(HudRenderer.cash)));
        t.add(Tile.of(tr("Банковская карта", "Bank card"), "$" + grouped(HudRenderer.bank)));
        cy = grid(c, x, cy, w, 200, 46, t);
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

    // ---- CraftCoin: cases

    private static final int MAX_BUY_UI = 20;
    private static final int ROLL_TICKS = 90;
    private static final int CELL = 40;
    private static final int CELLS = 46;
    private static final int WIN_CELL = 38;

    private static final Map<CaseCatalog.Reward, ItemStack> STACKS = new HashMap<>();
    private static final Map<String, List<CaseCatalog.Reward>> SORTED = new HashMap<>();

    /** The roulette of the opened cases, then their prizes. */
    private static final class Roll {
        final String caseId;
        final int[] won;
        final int[][] cells;
        final int[] jitter;
        int age;
        boolean sounded;

        Roll(String caseId, int[] won, CaseCatalog.Case cs, boolean instant) {
            this.caseId = caseId;
            this.won = won;
            this.cells = new int[won.length][CELLS];
            this.jitter = new int[won.length];
            Random random = new Random();
            int range = CELL - 8;
            for (int i = 0; i < won.length; i++) {
                for (int k = 0; k < CELLS; k++) {
                    cells[i][k] = cs.roll(random);
                }
                cells[i][WIN_CELL] = won[i];
                jitter[i] = random.nextInt(range + 1) - range / 2;
            }
            this.age = instant ? ROLL_TICKS : 0;
        }
    }

    private static ItemStack stackOf(CaseCatalog.Reward r) {
        return STACKS.computeIfAbsent(r, k -> new ItemStack(Registries.ITEM.get(new Identifier(k.item()))));
    }

    private static String rewardName(CaseCatalog.Reward r) {
        return r.isCash() ? tr(r.ru(), r.en()) : stackOf(r).getName().getString();
    }

    private static String rewardLabel(CaseCatalog.Reward r) {
        return r.isCash() || r.count() <= 1 ? rewardName(r) : rewardName(r) + " x" + r.count();
    }

    /** The prize as a picture: the item (scaled) or a banknote for cash. */
    private void rewardIcon(DrawContext c, CaseCatalog.Reward r, int x, int y, float scale) {
        int size = Math.round(16 * scale);
        if (r.isCash()) {
            tex(c, "icons/cash.png", x, y, size, size, 64, 64, 0xFFFFFFFF);
            return;
        }
        MatrixStack m = c.getMatrices();
        m.push();
        m.translate(x, y, 0);
        m.scale(scale, scale, 1.0F);
        c.drawItem(stackOf(r), 0, 0);
        m.pop();
    }

    private static List<CaseCatalog.Reward> sortedLoot(CaseCatalog.Case cs) {
        return SORTED.computeIfAbsent(cs.id(), k -> {
            List<CaseCatalog.Reward> list = new ArrayList<>(cs.loot());
            list.sort(Comparator.comparingInt((CaseCatalog.Reward r) -> -r.rarity().ordinal())
                    .thenComparingInt(CaseCatalog.Reward::weight));
            return list;
        });
    }

    /** The strip with the latest prizes of everybody on the server; returns the y under it. */
    private int drawDrops(DrawContext c, int x, int y, int w) {
        int h = 44;
        panel(c, x, y, w, h);
        String label = tr("ВЫПАЛО", "DROPS");
        text(c, label, x + 8, y + 18, DIM);
        int tx = x + 8 + textRenderer.getWidth(label) + 10;
        if (CraftWallet.drops.isEmpty()) {
            text(c, textRenderer.trimToWidth(tr("Здесь появятся призы, выпавшие игрокам.",
                    "Prizes that drop for players appear here."), x + w - tx - 8), tx, y + 18, DIM);
            return y + h;
        }
        int tile = 54;
        for (CraftWallet.Drop d : CraftWallet.drops) {
            if (tx + tile > x + w - 4) {
                break;
            }
            CaseCatalog.Case cs = CaseCatalog.find(d.caseId());
            if (cs == null || d.index() < 0 || d.index() >= cs.loot().size()) {
                continue;
            }
            CaseCatalog.Reward r = cs.loot().get(d.index());
            c.fill(tx, y + 5, tx + tile - 4, y + h - 5, PANEL2);
            c.fill(tx, y + 5, tx + tile - 4, y + 7, r.rarity().color);
            rewardIcon(c, r, tx + (tile - 4 - 16) / 2, y + 10, 1.0F);
            String name = textRenderer.trimToWidth(rewardName(r), (int) ((tile - 8) / 0.7F));
            textScaled(c, name, tx + (tile - 4 - Math.round(textRenderer.getWidth(name) * 0.7F)) / 2, y + 29,
                    DIM, 0.7F);
            tx += tile;
        }
        return y + h;
    }

    private int pageCases(DrawContext c, int x, int y, int w) {
        CaseCatalog.Case opened = caseView == null ? null : CaseCatalog.find(caseView);
        if (opened != null) {
            return pageCaseView(c, x, y, w, opened);
        }
        caseView = null;
        int cy = drawDrops(c, x, y, w) + 10;
        int gap = 8;
        int cols = Math.max(1, (w + gap) / (120 + gap));
        int tw = (w - gap * (cols - 1)) / cols;
        int th = 142;
        for (int i = 0; i < CaseCatalog.CASES.size(); i++) {
            CaseCatalog.Case cs = CaseCatalog.CASES.get(i);
            int tx = x + (i % cols) * (tw + gap);
            int ty = cy + (i / cols) * (th + gap);
            boolean hover = over(tx, ty, tw, th);
            c.fill(tx, ty, tx + tw, ty + th, hover ? PINK : LINE);
            c.fill(tx + 1, ty + 1, tx + tw - 1, ty + th - 1, hover ? PANEL2 : PANEL);

            int own = CraftWallet.owned(cs.id());
            String badge = tr("У вас: ", "You have: ") + own;
            int bw = textRenderer.getWidth(badge) + 22;
            c.fill(tx + 6, ty + 6, tx + 6 + bw, ty + 20, PANEL2);
            icon(c, "check", tx + 10, ty + 9, 8, own > 0 ? GREEN : DIM);
            text(c, badge, tx + 22, ty + 9, own > 0 ? TEXT : DIM);

            int art = Math.min(80, tw - 20);
            tex(c, "cases/" + cs.id() + ".png", tx + (tw - art) / 2, ty + 20, art, art, 128, 128, 0xFFFFFFFF);
            textCenter(c, textRenderer.trimToWidth(tr(cs.ru(), cs.en()), tw - 12), tx + tw / 2, ty + th - 34, TEXT);
            String price = grouped(cs.price());
            int pw = textRenderer.getWidth(price) + 18;
            coin(c, tx + (tw - pw) / 2, ty + th - 20, 12);
            text(c, price, tx + (tw - pw) / 2 + 18, ty + th - 18, TEXT);
            addHit(tx, ty, tw, th, true, () -> {
                caseView = cs.id();
                scroll = 0;
                play(MajesticraftMod.UI_TAB);
            });
        }
        int rows = (CaseCatalog.CASES.size() + cols - 1) / cols;
        return cy + rows * (th + gap);
    }

    private void slideTo(double mx) {
        float frac = MathHelper.clamp((float) ((mx - sliderX) / Math.max(1, sliderW)), 0.0F, 1.0F);
        buyCount = 1 + Math.round(frac * (MAX_BUY_UI - 1));
    }

    private int pageCaseView(DrawContext c, int x, int y, int w, CaseCatalog.Case cs) {
        int cy = drawDrops(c, x, y, w) + 10;
        int rowH = 128;
        int wl = Math.max(110, w * 30 / 100);
        int wr = Math.max(150, w * 32 / 100);
        int mid = w - wl - wr - 16;
        int own = CraftWallet.owned(cs.id());

        // description
        panel(c, x, cy, wl, rowH);
        textBold(c, textRenderer.trimToWidth(tr(cs.ru(), cs.en()), wl - 20), x + 10, cy + 10, TEXT);
        int ly = cy + 26;
        int lines = 0;
        for (OrderedText line : textRenderer.wrapLines(StringVisitable.plain(tr(cs.ruInfo(), cs.enInfo())), wl - 20)) {
            if (lines++ >= 8) {
                break;
            }
            c.drawText(textRenderer, line, x + 10, ly, DIM, false);
            ly += 11;
        }

        // picture
        if (mid >= 60) {
            int art = Math.min(mid, 104);
            tex(c, "cases/" + cs.id() + ".png", x + wl + 8 + (mid - art) / 2, cy + 2, art, art, 128, 128, 0xFFFFFFFF);
            String have = tr("У вас кейсов: ", "You have: ") + own;
            textCenter(c, textRenderer.trimToWidth(have, mid), x + wl + 8 + mid / 2, cy + rowH - 16,
                    own > 0 ? GREEN : DIM);
        }

        // buying
        int bx = x + w - wr;
        panel(c, bx, cy, wr, rowH);
        textBold(c, tr("КУПИТЬ КЕЙСЫ", "BUY CASES"), bx + 10, cy + 10, TEXT);
        text(c, textRenderer.trimToWidth(tr("Количество кейсов к покупке", "Cases to buy"), wr - 20), bx + 10, cy + 26, DIM);
        long cost = cs.price() * buyCount;
        text(c, String.valueOf(buyCount), bx + 10, cy + 42, TEXT);
        String costText = grouped(cost);
        coin(c, bx + wr - 22, cy + 40, 12);
        textRight(c, costText, bx + wr - 26, cy + 42, TEXT);
        sliderX = bx + 10;
        sliderW = wr - 20;
        int sy = cy + 62;
        float frac = (buyCount - 1) / (float) (MAX_BUY_UI - 1);
        int knob = sliderX + Math.round(sliderW * frac);
        c.fill(sliderX, sy, sliderX + sliderW, sy + 3, 0xFF2A2A30);
        c.fill(sliderX, sy, knob, sy + 3, PINK);
        c.fill(knob - 3, sy - 4, knob + 3, sy + 7, TEXT);
        addHit(sliderX - 4, sy - 8, sliderW + 8, 20, true, () -> {
            draggingBuy = true;
            slideTo(clickX);
        });
        boolean canBuy = CraftWallet.coins >= cost;
        button(c, bx + 10, cy + rowH - 34, wr - 20, 24, tr("Купить за ", "Buy for ") + costText, true, canBuy,
                () -> buyCases(cs.id(), buyCount));
        cy += rowH + 12;

        // how many to open, fast mode
        String openLabel = tr("ОТКРЫТЬ КЕЙСОВ", "CASES TO OPEN");
        text(c, openLabel, x, cy + 7, DIM);
        int sx = x + textRenderer.getWidth(openLabel) + 10;
        for (int n = 1; n <= CaseSystem.MAX_OPEN; n++) {
            final int count = n;
            button(c, sx + (n - 1) * 26, cy, 22, 22, String.valueOf(n), n == openCount, () -> openCount = count);
        }
        String fastLabel = tr("БЫСТРОЕ ОТКРЫТИЕ", "FAST OPEN");
        int fastW = textRenderer.getWidth(fastLabel) + 42;
        int fx = x + w - fastW;
        int fy = cy;
        if (fx < sx + CaseSystem.MAX_OPEN * 26 + 8) {            // does not fit in the row: one row lower
            fx = x;
            fy = cy + 28;
            cy += 28;
        }
        text(c, fastLabel, fx, fy + 7, DIM);
        int swx = fx + textRenderer.getWidth(fastLabel) + 8;
        c.fill(swx, fy + 4, swx + 28, fy + 18, fastOpen ? PINK : 0xFF3A3A42);
        c.fill(fastOpen ? swx + 16 : swx + 2, fy + 6, fastOpen ? swx + 26 : swx + 12, fy + 16, TEXT);
        addHit(fx, fy, fastW, 22, true, () -> fastOpen = !fastOpen);
        cy += 32;

        int obw = Math.min(w, 280);
        boolean ready = own >= openCount && !awaiting && roll == null;
        button(c, x + (w - obw) / 2, cy, obw, 28, tr("ОТКРЫТЬ КЕЙС", "OPEN CASE"), true, ready,
                () -> openCase(cs.id()));
        cy += 28 + 16;

        // contents
        textBold(c, tr("СОДЕРЖИМОЕ КЕЙСА", "CASE CONTENTS"), x, cy, TEXT);
        cy += 14;
        List<CaseCatalog.Reward> loot = sortedLoot(cs);
        int gap = 8;
        int cols = Math.max(1, (w + gap) / (120 + gap));
        int tw = (w - gap * (cols - 1)) / cols;
        int th = 80;
        int total = cs.totalWeight();
        for (int i = 0; i < loot.size(); i++) {
            CaseCatalog.Reward r = loot.get(i);
            int tx = x + (i % cols) * (tw + gap);
            int ty = cy + (i / cols) * (th + gap);
            panel(c, tx, ty, tw, th);
            c.fill(tx + 1, ty + 1, tx + tw - 1, ty + 4, r.rarity().color);
            rewardIcon(c, r, tx + (tw - 24) / 2, ty + 10, 1.5F);
            textCenter(c, textRenderer.trimToWidth(rewardName(r), tw - 10), tx + tw / 2, ty + 42, TEXT);
            String chance = String.format(Locale.ROOT, "%.1f%%", 100.0 * r.weight() / total);
            String sub = r.isCash() || r.count() <= 1 ? chance : "x" + r.count() + "  " + chance;
            textCenter(c, textRenderer.trimToWidth(sub, tw - 10), tx + tw / 2, ty + 56, DIM);
            textCenter(c, textRenderer.trimToWidth(tr(r.rarity().ru, r.rarity().en), tw - 10), tx + tw / 2, ty + 67,
                    r.rarity().color);
        }
        int rows = (loot.size() + cols - 1) / cols;
        return cy + rows * (th + gap);
    }

    private void buyCases(String caseId, int amount) {
        CaseCatalog.Case cs = CaseCatalog.find(caseId);
        if (cs == null) {
            return;
        }
        if (CraftWallet.coins < cs.price() * amount) {
            play(MajesticraftMod.INV_ERROR);
            return;
        }
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(caseId, 32);
        buf.writeVarInt(amount);
        ClientPlayNetworking.send(CaseSystem.BUY_CASE_PACKET, buf);
        play(MajesticraftMod.UI_CONFIRM);
    }

    private void openCase(String caseId) {
        if (awaiting || roll != null) {
            return;
        }
        if (CraftWallet.owned(caseId) < openCount) {
            play(MajesticraftMod.INV_ERROR);
            return;
        }
        PacketByteBuf buf = PacketByteBufs.create();
        buf.writeString(caseId, 32);
        buf.writeVarInt(openCount);
        ClientPlayNetworking.send(CaseSystem.OPEN_CASE_PACKET, buf);
        awaiting = true;
        awaitAge = 0;
        play(MajesticraftMod.UI_OPEN);
    }

    /** The server opened the cases: the roulette starts (or, with the menu closed, the prizes are shown in the chat bar). */
    public static void onCaseResult(String caseId, int[] won) {
        MinecraftClient client = MinecraftClient.getInstance();
        CaseCatalog.Case cs = CaseCatalog.find(caseId);
        if (cs == null) {
            return;
        }
        for (int index : won) {
            if (index < 0 || index >= cs.loot().size()) {
                return;
            }
        }
        if (client.currentScreen instanceof MajesticMenuScreen menu) {
            menu.startRoll(cs, won);
            return;
        }
        StringBuilder text = new StringBuilder(tr("Получено: ", "You got: "));
        for (int i = 0; i < won.length; i++) {
            text.append(i > 0 ? ", " : "").append(rewardLabel(cs.loot().get(won[i])));
        }
        client.inGameHud.setOverlayMessage(Text.literal(text.toString()), false);
    }

    private void startRoll(CaseCatalog.Case cs, int[] won) {
        awaiting = false;
        roll = new Roll(cs.id(), won, cs, fastOpen);
    }

    private void drawRollOverlay(DrawContext c, float delta) {
        CaseCatalog.Case cs = CaseCatalog.find(roll.caseId);
        if (cs == null) {
            roll = null;
            return;
        }
        c.fill(bodyX - 2, bodyY, bodyX + bodyW + 2, bodyY + bodyH, 0xCC000000);
        int n = roll.won.length;
        boolean done = roll.age >= ROLL_TICKS;
        int ow = Math.min(bodyW, 470);
        int stripH = CELL + 8;
        int tileW = 66;
        int cols = Math.max(1, (ow - 24 + 6) / (tileW + 6));
        int rows = (n + cols - 1) / cols;
        int oh = done ? 36 + rows * 84 + 40 : 36 + n * (stripH + 6) + 40;
        oh = Math.min(oh, bodyH);
        int ox = bodyX + (bodyW - ow) / 2;
        int oy = bodyY + (bodyH - oh) / 2;
        panel(c, ox, oy, ow, oh);
        textBold(c, done ? tr("ВАШ ПРИЗ", "YOUR PRIZE") : tr("ОТКРЫВАЕМ КЕЙС...", "OPENING..."), ox + 12, oy + 12, TEXT);

        collectOverlay = true;
        if (!done) {
            float t = Math.min(ROLL_TICKS, roll.age + delta);
            float p = t / ROLL_TICKS;
            float eased = 1.0F - (float) Math.pow(1.0F - p, 4);
            int vx = ox + 12;
            int vw = ow - 24;
            for (int i = 0; i < n; i++) {
                int sy = oy + 30 + i * (stripH + 6);
                c.fill(vx, sy, vx + vw, sy + stripH, 0xFF0E0E11);
                c.enableScissor(vx, sy, vx + vw, sy + stripH);
                float off = eased * (WIN_CELL * CELL + CELL / 2.0F + roll.jitter[i] - vw / 2.0F);
                for (int k = 0; k < CELLS; k++) {
                    int cx = vx + Math.round(k * CELL - off);
                    if (cx + CELL < vx || cx > vx + vw) {
                        continue;
                    }
                    CaseCatalog.Reward r = cs.loot().get(roll.cells[i][k]);
                    c.fill(cx + 1, sy + 1, cx + CELL - 1, sy + stripH - 1, 0xFF17171B);
                    c.fill(cx + 1, sy + stripH - 4, cx + CELL - 1, sy + stripH - 1, r.rarity().color);
                    rewardIcon(c, r, cx + (CELL - 24) / 2, sy + 6, 1.5F);
                }
                c.disableScissor();
                c.getMatrices().push();
                c.getMatrices().translate(0.0F, 0.0F, 300.0F);          // the marker stays in front of the items
                c.fill(vx + vw / 2 - 1, sy - 3, vx + vw / 2 + 1, sy + stripH + 3, PINK);
                c.getMatrices().pop();
            }
            button(c, ox + ow - 112, oy + oh - 32, 100, 22, tr("Пропустить", "Skip"), false, () -> {
                if (roll != null) {
                    roll.age = ROLL_TICKS;
                }
            });
        } else {
            int rowW = Math.min(n, cols) * (tileW + 6) - 6;
            int sx = ox + (ow - rowW) / 2;
            for (int i = 0; i < n; i++) {
                CaseCatalog.Reward r = cs.loot().get(roll.won[i]);
                int tx = sx + (i % cols) * (tileW + 6);
                int ty = oy + 30 + (i / cols) * 84;
                c.fill(tx, ty, tx + tileW, ty + 78, PANEL2);
                c.fill(tx, ty, tx + tileW, ty + 3, r.rarity().color);
                rewardIcon(c, r, tx + (tileW - 32) / 2, ty + 10, 2.0F);
                String name = textRenderer.trimToWidth(rewardLabel(r), (int) ((tileW - 6) / 0.8F));
                textScaled(c, name, tx + (tileW - Math.round(textRenderer.getWidth(name) * 0.8F)) / 2, ty + 48,
                        TEXT, 0.8F);
                String rarity = textRenderer.trimToWidth(tr(r.rarity().ru, r.rarity().en), (int) ((tileW - 6) / 0.8F));
                textScaled(c, rarity, tx + (tileW - Math.round(textRenderer.getWidth(rarity) * 0.8F)) / 2, ty + 62,
                        r.rarity().color, 0.8F);
            }
            button(c, ox + (ow - 120) / 2, oy + oh - 32, 120, 22, tr("Забрать", "Take"), true, () -> roll = null);
        }
        collectOverlay = false;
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
        clickX = mx;
        if (roll != null) {                       // the roulette window is modal
            if (button == 0) {
                for (int i = overlayHits.size() - 1; i >= 0; i--) {
                    Hit h = overlayHits.get(i);
                    if (mx >= h.x0() && mx < h.x1() && my >= h.y0() && my < h.y1()) {
                        h.run().run();
                        break;
                    }
                }
            }
            return true;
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
        draggingBuy = false;
        settings.mouseReleased();
        if (advScreen != null && pageId().equals("quest.achievements")) {
            return advScreen.mouseReleased(mx, my, button);
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseDragged(double mx, double my, int button, double dx, double dy) {
        if (draggingBuy) {
            slideTo(mx);
            return true;
        }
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
        if (sec < 0 || roll != null) {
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
