package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.OpenToLanScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.advancement.AdvancementsScreen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerScreen;
import net.minecraft.client.gui.screen.option.ControlsOptionsScreen;
import net.minecraft.client.gui.screen.option.LanguageOptionsScreen;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.screen.option.SoundOptionsScreen;
import net.minecraft.client.gui.screen.option.VideoOptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.network.PlayerListEntry;
import net.minecraft.client.option.GameOptions;
import net.minecraft.client.option.SimpleOption;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.client.util.ScreenshotRecorder;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.network.packet.c2s.play.ClientStatusC2SPacket;
import net.minecraft.registry.Registries;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.stat.Stat;
import net.minecraft.stat.Stats;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * The pause menu (Esc): blurred, slightly darkened game view, a title, the player's name / money / face and six tabs.
 * Choosing a tab shows its content at once as a preview; a second click on the tab (or Enter) opens it, and only then
 * the content reacts to the mouse. Esc closes the menu.
 * Map: double left click sets a marker and a route.
 */
public final class PauseMenuScreen extends Screen {
    /** Set to false to get the vanilla pause menu back. */
    public static boolean enabled = true;
    /** Placeholder for a future economy. */
    public static int money = 0;

    private static final String TITLE = "Майнкрафт";
    private static final String[] TAB_KEYS = {"map", "achievements", "stats", "settings", "online", "quit"};
    private static final int TABS = TAB_KEYS.length;
    private static final Identifier BLUR_ID = new Identifier("majesticraft", "pause_blur");

    private final MinecraftClient mc = MinecraftClient.getInstance();
    private NativeImageBackedTexture blurTexture;
    private int blurW;
    private int blurH;
    private int tab;
    private boolean entered;
    private boolean keepBlur;
    private boolean opened;

    // layout
    private int left;
    private int right;
    private int headerY;
    private int tabsY;
    private final int tabsH = 20;
    private int contentTop;
    private int contentBottom;

    // map view
    private double viewX;
    private double viewZ;
    private double scale = 1.5;
    private boolean dragging;
    private long lastClickTime;
    private double lastClickX;
    private double lastClickY;

    // tab content
    private final SettingsPanel settings;
    private AdvancementsScreen advScreen;
    private List<String[]> statRows = new ArrayList<>();
    private int statsScroll;
    private int statsAge;

    public PauseMenuScreen() {
        super(Text.literal(TITLE));
        settings = new SettingsPanel(this, this::openSub);
        captureBackground();
        ClientPlayerEntity player = mc.player;
        if (player != null) {
            viewX = player.getX();
            viewZ = player.getZ();
        }
    }

    private void play(SoundEvent sound) {
        mc.getSoundManager().play(PositionedSoundInstance.master(sound, 1.0F));
    }

    // ------------------------------------------------------------ blurred background

    /**
     * Takes the last rendered game frame, shrinks it about 12 times, blurs it and stretches it back with linear
     * filtering: a cheap, safe blur that does not need any shaders.
     */
    private void captureBackground() {
        try (NativeImage shot = ScreenshotRecorder.takeScreenshot(mc.getFramebuffer())) {
            int sw = shot.getWidth();
            int sh = shot.getHeight();
            blurW = Math.max(16, sw / 12);
            blurH = Math.max(9, sh / 12);
            float[][] ch = new float[3][blurW * blurH];
            for (int by = 0; by < blurH; by++) {
                int y0 = by * sh / blurH;
                int y1 = Math.max(y0 + 1, (by + 1) * sh / blurH);
                for (int bx = 0; bx < blurW; bx++) {
                    int x0 = bx * sw / blurW;
                    int x1 = Math.max(x0 + 1, (bx + 1) * sw / blurW);
                    float r = 0, g = 0, b = 0;
                    int n = 0;
                    for (int y = y0; y < y1; y += 2) {
                        for (int x = x0; x < x1; x += 2) {
                            int c = shot.getColor(x, y);          // ABGR
                            r += c & 255;
                            g += (c >> 8) & 255;
                            b += (c >> 16) & 255;
                            n++;
                        }
                    }
                    int i = by * blurW + bx;
                    ch[0][i] = r / n;
                    ch[1][i] = g / n;
                    ch[2][i] = b / n;
                }
            }
            for (int c = 0; c < 3; c++) {
                for (int pass = 0; pass < 3; pass++) {
                    boxBlur(ch[c], blurW, blurH, 2);
                }
            }
            NativeImage small = new NativeImage(blurW, blurH, false);
            for (int y = 0; y < blurH; y++) {
                for (int x = 0; x < blurW; x++) {
                    int i = y * blurW + x;
                    small.setColor(x, y, 0xFF000000 | ((int) ch[2][i] << 16) | ((int) ch[1][i] << 8) | (int) ch[0][i]);
                }
            }
            blurTexture = new NativeImageBackedTexture(small);
            blurTexture.setFilter(true, false);
            mc.getTextureManager().registerTexture(BLUR_ID, blurTexture);
        } catch (Exception e) {
            blurTexture = null;       // falls back to a plain dark background
        }
    }

    private static void boxBlur(float[] data, int w, int h, int radius) {
        float[] tmp = new float[data.length];
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float sum = 0;
                int n = 0;
                for (int k = -radius; k <= radius; k++) {
                    int xx = MathHelper.clamp(x + k, 0, w - 1);
                    sum += data[y * w + xx];
                    n++;
                }
                tmp[y * w + x] = sum / n;
            }
        }
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                float sum = 0;
                int n = 0;
                for (int k = -radius; k <= radius; k++) {
                    int yy = MathHelper.clamp(y + k, 0, h - 1);
                    sum += tmp[yy * w + x];
                    n++;
                }
                data[y * w + x] = sum / n;
            }
        }
    }

    @Override
    public void removed() {
        leaveTab();
        mc.options.write();
        if (blurTexture != null && !keepBlur) {
            mc.getTextureManager().destroyTexture(BLUR_ID);
            blurTexture = null;
        }
    }

    @Override
    public void close() {
        play(MajesticraftMod.UI_CLOSE);
        super.close();
    }

    /** Opens a vanilla screen on top; it returns here when it is closed. */
    private void openSub(Screen screen) {
        keepBlur = true;
        mc.setScreen(screen);
    }

    // ------------------------------------------------------------ layout / tabs

    @Override
    protected void init() {
        keepBlur = false;
        left = Math.round(width * 0.05F);
        right = width - left;
        headerY = Math.round(height * 0.07F);
        tabsY = headerY + 38;
        contentTop = tabsY + tabsH + 2;
        contentBottom = height - 30;
        settings.setBounds(left, contentTop, right - left, contentBottom - contentTop);
        if (!opened) {
            opened = true;
            play(MajesticraftMod.UI_OPEN);
        }
        boolean hadAdvancements = advScreen != null;
        enterPreview();
        if (hadAdvancements) {
            initAdvancements();          // window resized: centre the window again
        }
        buildTab();
    }

    private void select(int index) {
        int next = Math.floorMod(index, TABS);
        leaveTab();
        tab = next;
        entered = false;
        enterPreview();
        buildTab();
        play(MajesticraftMod.UI_TAB);
    }

    private void enter() {
        if (!entered) {
            entered = true;
            play(MajesticraftMod.UI_CONFIRM);
        }
    }

    private void leaveTab() {
        if (advScreen != null) {
            advScreen.removed();
            advScreen = null;
        }
    }

    /** What a tab needs as soon as it is shown. */
    private void enterPreview() {
        statsScroll = 0;
        if (tab == 1 && advScreen == null && mc.player != null) {
            advScreen = new AdvancementsScreen(mc.player.networkHandler.getAdvancementHandler()) {
                @Override
                public void renderBackground(DrawContext context) {
                    // the dimmed background is ours
                }
            };
            initAdvancements();
        }
        if (tab == 2 && mc.getNetworkHandler() != null) {
            mc.getNetworkHandler().sendPacket(new ClientStatusC2SPacket(ClientStatusC2SPacket.Mode.REQUEST_STATS));
            rebuildStats();
        }
    }

    private Text label(int i) {
        return Text.translatable("menu.majesticraft." + TAB_KEYS[i]);
    }

    /** Widgets of the current tab: none, everything is drawn in the common row style. */
    private void buildTab() {
        clearChildren();
    }

    private boolean lanAvailable() {
        return mc.isInSingleplayer() && mc.getServer() != null && !mc.getServer().isRemote();
    }

    /** Label of the big row button of the current tab (quit / open to LAN), or null. */
    private Text actionLabel() {
        if (tab == 5) {
            return Text.translatable("menu.majesticraft.quit_now");
        }
        if (tab == 4 && lanAvailable()) {
            return Text.translatable("menu.majesticraft.open_lan");
        }
        return null;
    }

    private int actionW() {
        return tab == 5 ? 240 : 200;
    }

    private int actionX() {
        return width / 2 - actionW() / 2;
    }

    private int actionY() {
        return tab == 5 ? (contentTop + contentBottom) / 2 : contentBottom - 30;
    }

    private boolean inAction(double mx, double my) {
        return actionLabel() != null && mx >= actionX() && mx < actionX() + actionW()
                && my >= actionY() && my < actionY() + 22;
    }

    private void drawAction(DrawContext context, int mouseX, int mouseY) {
        Text label = actionLabel();
        if (label == null) {
            return;
        }
        boolean hover = inAction(mouseX, mouseY);
        context.fill(actionX(), actionY(), actionX() + actionW(), actionY() + 22, hover ? 0xFFEFEFEF : 0xE0000000);
        context.drawText(textRenderer, label, width / 2 - textRenderer.getWidth(label) / 2, actionY() + 7,
                hover ? 0xFF111111 : 0xFFFFFFFF, false);
    }

    private void runAction() {
        play(MajesticraftMod.UI_CONFIRM);
        if (tab == 5) {
            saveAndQuit();
        } else {
            openSub(new OpenToLanScreen(this));
        }
    }

    /** Same as the vanilla "Save and Quit to Title" button. */
    private void saveAndQuit() {
        boolean local = mc.isInSingleplayer();
        mc.world.disconnect();
        if (local) {
            mc.disconnect(new MessageScreen(Text.translatable("menu.savingLevel")));
        } else {
            mc.disconnect();
        }
        TitleScreen title = new TitleScreen();
        mc.setScreen(local ? title : new MultiplayerScreen(title));
    }

    private int tabLeft(int i) {
        return left + (right - left) * i / TABS;
    }

    @Override
    public void tick() {
        if (tab == 2 && ++statsAge % 10 == 0) {
            rebuildStats();
        }
    }

    /** All non-zero "custom" statistics (play time, distance, deaths, ...) with the vanilla names and formatting. */
    private void rebuildStats() {
        if (mc.player == null) {
            return;
        }
        var handler = mc.player.getStatHandler();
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

    // ------------------------------------------------------------ drawing

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        drawBackground(context);
        drawHeader(context);
        drawTabs(context, mouseX, mouseY);
        switch (tab) {
            case 0 -> drawMap(context, mouseX, mouseY);
            case 1 -> drawAchievements(context, mouseX, mouseY, delta);
            case 2 -> drawStats(context, entered ? mouseX : -1, entered ? mouseY : -1);
            case 3 -> settings.render(context, textRenderer, entered ? mouseX : -1, entered ? mouseY : -1);
            case 4 -> drawOnline(context, entered ? mouseX : -1, entered ? mouseY : -1);
            default -> drawQuit(context);
        }
        // widgets of the tab; they do not react (no hover) until the tab is opened
        super.render(context, entered ? mouseX : -1, entered ? mouseY : -1, delta);
        drawAction(context, entered ? mouseX : -1, entered ? mouseY : -1);
        if (!entered) {
            context.fill(left, contentTop, right, contentBottom, 0x66000000);
            drawEnterHint(context);
        }
        drawFooter(context);
    }

    @Override
    public void renderBackground(DrawContext context) {
        // drawn in render()
    }

    private void drawBackground(DrawContext context) {
        if (blurTexture != null) {
            context.drawTexture(BLUR_ID, 0, 0, width, height, 0.0F, 0.0F, blurW, blurH, blurW, blurH);
            context.fill(0, 0, width, height, 0x80000000);        // slight darkening
        } else {
            context.fill(0, 0, width, height, 0xE0101214);
        }
    }

    private void drawHeader(DrawContext context) {
        LoadingScreenArt.drawLogo(context, left, headerY - 2, 26, 1.0F);

        ClientPlayerEntity player = mc.player;
        if (player == null) {
            return;
        }
        int face = 30;
        int fx = right - face;
        int fy = headerY - 2;
        context.fill(fx - 1, fy - 1, fx + face + 1, fy + face + 1, 0xFF000000);
        Identifier skin = player.getSkinTexture();
        context.drawTexture(skin, fx, fy, face, face, 8.0F, 8.0F, 8, 8, 64, 64);
        context.drawTexture(skin, fx, fy, face, face, 40.0F, 8.0F, 8, 8, 64, 64);     // hat layer
        String name = mc.getSession().getUsername().toUpperCase();
        String cash = "$" + money;
        context.drawTextWithShadow(textRenderer, name, fx - 8 - textRenderer.getWidth(name), fy + 6, 0xFFFFFF);
        context.drawTextWithShadow(textRenderer, cash, fx - 8 - textRenderer.getWidth(cash), fy + 18, 0xFFFFFF);
    }

    private void drawTabs(DrawContext context, int mouseX, int mouseY) {
        for (int i = 0; i < TABS; i++) {
            int x0 = tabLeft(i);
            int x1 = tabLeft(i + 1);
            boolean active = i == tab;
            boolean hover = mouseX >= x0 && mouseX < x1 && mouseY >= tabsY && mouseY < tabsY + tabsH;
            int bg = active ? (entered ? 0xFFEFEFEF : 0xFFB4B7BC) : hover ? 0xAA2A2D31 : 0x99000000;
            context.fill(x0, tabsY, x1, tabsY + tabsH, bg);
            if (i > 0) {
                context.fill(x0, tabsY, x0 + 1, tabsY + tabsH, 0x55FFFFFF);
            }
            if (active) {
                context.fill(x0, tabsY - 2, x1, tabsY, 0xFF8BC34A);
            }
            Text text = label(i);
            int tx = (x0 + x1) / 2 - textRenderer.getWidth(text) / 2;
            context.drawText(textRenderer, text, tx, tabsY + 6, active ? 0xFF111111 : 0xFFFFFFFF, false);
        }
        // little arrows at both ends, like in the reference
        int ay = tabsY + tabsH / 2;
        for (int i = 0; i < 4; i++) {
            context.fill(left - 8 + i, ay - 4 + i, left - 7 + i, ay + 5 - i, 0xFFFFFFFF);
            context.fill(right + 8 - i, ay - 4 + i, right + 9 - i, ay + 5 - i, 0xFFFFFFFF);
        }
    }

    private String[][] footerHints() {
        if (!entered) {
            return new String[][]{{"Q E", "Вкладки"}, {"Enter", "Открыть"}, {"Esc", "Закрыть"}};
        } else if (tab == 0) {
            return new String[][]{{"2×ЛКМ", "Метка"}, {"ПКМ", "Убрать"}, {"Пробел", "К игроку"}, {"Esc", "Закрыть"}};
        }
        return new String[][]{{"Esc", "Закрыть"}};
    }

    private int footerWidth(String[][] hints) {
        int total = 0;
        for (String[] h : hints) {
            total += textRenderer.getWidth(h[0]) + 8 + 4 + textRenderer.getWidth(h[1]) + 14;
        }
        return total;
    }

    private void drawFooter(DrawContext context) {
        String[][] hints = footerHints();
        int total = footerWidth(hints);
        int x = right - total + 14;
        int y = height - 20;
        context.fill(x - 8, y - 4, right + 2, y + 14, 0x99000000);
        for (String[] h : hints) {
            int kw = textRenderer.getWidth(h[0]) + 8;
            context.fill(x, y - 1, x + kw, y + 11, 0xFFEFEFEF);
            context.drawText(textRenderer, h[0], x + 4, y + 1, 0xFF111111, false);
            x += kw + 4;
            context.drawTextWithShadow(textRenderer, h[1], x, y + 1, 0xFFFFFF);
            x += textRenderer.getWidth(h[1]) + 14;
        }
    }

    /**
     * "Click the tab again or press Enter": drawn in the bottom bar on the left, next to the key hints, so it never
     * covers (or is covered by) the content of a tab (the LAN button, the settings, the player list...).
     */
    private void drawEnterHint(DrawContext context) {
        int footerStart = right - footerWidth(footerHints()) + 14 - 8;
        int avail = footerStart - 10 - left - 12;
        if (avail < 40) {
            return;
        }
        String text = Text.translatable("menu.majesticraft.press_again").getString();
        if (textRenderer.getWidth(text) > avail) {
            text = textRenderer.trimToWidth(text, avail - textRenderer.getWidth("...")) + "...";
        }
        int y = height - 20;
        int w = textRenderer.getWidth(text) + 12;
        context.fill(left, y - 4, left + w, y + 14, 0x99000000);
        context.drawTextWithShadow(textRenderer, text, left + 6, y + 1, 0xFFFFFF);
    }

    /** Top of the 140 px high vanilla window: centred in the content area but never above it. */
    private int advTop() {
        int cy = (contentTop + contentBottom) / 2;
        return Math.max(contentTop, cy - 70);
    }

    /**
     * (Re)creates the vanilla advancements screen. 1.20.1 scissors ignore the matrix stack, so the window cannot be
     * scaled or translated (the tree and its tooltips got clipped away). Instead the screen is given a size that makes
     * vanilla centre the window exactly where we want it, and it is rendered at raw GUI coordinates.
     */
    private void initAdvancements() {
        if (advScreen != null) {
            advScreen.init(mc, width, advTop() * 2 + 140);
        }
    }

    /** The real vanilla advancements window, centred in the content area. */
    private void drawAchievements(DrawContext context, int mouseX, int mouseY, float delta) {
        context.fill(left, contentTop, right, contentBottom, 0x99000000);
        if (advScreen == null) {
            return;
        }
        advScreen.render(context, entered ? mouseX : -1, entered ? mouseY : -1, delta);
    }

    private void drawStats(DrawContext context, int mouseX, int mouseY) {
        context.fill(left, contentTop, right, contentBottom, 0x99000000);
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(width / 2.0F, contentTop + 8, 0.0F);
        m.scale(2.0F, 2.0F, 1.0F);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.stats"), 0, 0, 0xFFFFFF);
        m.pop();
        int listTop = contentTop + 32;
        int rowH = 16;
        int visible = Math.max(1, (contentBottom - listTop - 4) / rowH);
        if (statRows.isEmpty()) {
            context.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.loading"),
                    width / 2, listTop + 10, 0xFFB0B0B0);
            return;
        }
        int maxScroll = Math.max(0, statRows.size() - visible);
        statsScroll = MathHelper.clamp(statsScroll, 0, maxScroll);
        int lx = left + 16;
        int rx = right - 22;
        for (int i = 0; i < visible && statsScroll + i < statRows.size(); i++) {
            String[] row = statRows.get(statsScroll + i);
            int y = listTop + i * rowH;
            boolean hover = mouseX >= left && mouseX < right && mouseY >= y && mouseY < y + rowH;
            context.fill(left, y, right, y + rowH, hover ? 0xFFEFEFEF : 0xCC000000);
            int color = hover ? 0xFF111111 : 0xFFFFFFFF;
            context.drawText(textRenderer, row[0], lx, y + 4, color, false);
            context.drawText(textRenderer, row[1], rx - textRenderer.getWidth(row[1]), y + 4, color, false);
        }
        if (maxScroll > 0) {                                       // scroll bar
            int trackH = visible * rowH;
            int barH = Math.max(12, trackH * visible / statRows.size());
            int barY = listTop + (trackH - barH) * statsScroll / maxScroll;
            context.fill(right - 10, listTop, right - 6, listTop + trackH, 0x55000000);
            context.fill(right - 10, barY, right - 6, barY + barH, 0xFFEFEFEF);
        }
    }

    private void drawQuit(DrawContext context) {
        context.fill(left, contentTop, right, contentBottom, 0x99000000);
        int cy = (contentTop + contentBottom) / 2;
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(width / 2.0F, cy - 44, 0.0F);
        m.scale(2.0F, 2.0F, 1.0F);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.quit"), 0, 0, 0xFFFFFF);
        m.pop();
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.quit_hint"),
                width / 2, cy - 22, 0xFFB0B0B0);
    }

    private void drawOnline(DrawContext context, int mouseX, int mouseY) {
        context.fill(left, contentTop, right, contentBottom, 0x99000000);
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(width / 2.0F, contentTop + 14, 0.0F);
        m.scale(2.0F, 2.0F, 1.0F);
        context.drawCenteredTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.online"), 0, 0, 0xFFFFFF);
        m.pop();
        var handler = mc.getNetworkHandler();
        if (handler == null) {
            return;
        }
        int y = contentTop + 50;
        List<PlayerListEntry> players = new ArrayList<>(handler.getPlayerList());
        context.drawTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.players", players.size()),
                left + 16, y, 0xFFB0B0B0);
        y += 14;
        for (PlayerListEntry entry : players) {
            if (y > contentBottom - 50) {
                break;
            }
            String name = entry.getProfile().getName();
            boolean hover = mouseX >= left && mouseX < right && mouseY >= y - 4 && mouseY < y + 14;
            context.fill(left, y - 4, right, y + 14, hover ? 0xFFEFEFEF : 0xCC000000);
            int color = hover ? 0xFF111111 : 0xFFFFFFFF;
            context.drawText(textRenderer, name, left + 16, y, color, false);
            String ping = entry.getLatency() + " ms";
            context.drawText(textRenderer, ping, right - 16 - textRenderer.getWidth(ping), y, color, false);
            y += 18;
        }
    }

    // ------------------------------------------------------------ the map

    private int mapCenterX() {
        return (left + right) / 2;
    }

    private int mapCenterY() {
        return (contentTop + contentBottom) / 2;
    }

    private boolean inMap(double mx, double my) {
        return tab == 0 && entered && mx >= left && mx < right && my >= contentTop && my < contentBottom;
    }

    private double worldX(double mx) {
        return viewX + (mx - mapCenterX()) / scale;
    }

    private double worldZ(double my) {
        return viewZ + (my - mapCenterY()) / scale;
    }

    private float screenX(double wx) {
        return (float) (mapCenterX() + (wx - viewX) * scale);
    }

    private float screenY(double wz) {
        return (float) (mapCenterY() + (wz - viewZ) * scale);
    }

    private void drawMap(DrawContext context, int mouseX, int mouseY) {
        context.fill(left - 1, contentTop - 1, right + 1, contentBottom + 1, 0xFF000000);
        context.fill(left, contentTop, right, contentBottom, 0xFF1B1C1E);
        context.enableScissor(left, contentTop, right, contentBottom);

        if (BigMap.ready()) {
            BigMap.upload();
            MatrixStack m = context.getMatrices();
            m.push();
            m.translate(mapCenterX(), mapCenterY(), 0.0F);
            m.scale((float) scale, (float) scale, 1.0F);
            m.translate((float) -(viewX - BigMap.regionX), (float) -(viewZ - BigMap.regionZ), 0.0F);
            context.drawTexture(BigMap.TEXTURE_ID, 0, 0, 0.0F, 0.0F, BigMap.N, BigMap.N, BigMap.N, BigMap.N);
            m.pop();
        }

        // route
        if (Waypoints.active && Waypoints.route.size() > 1) {
            for (int pass = 0; pass < 2; pass++) {
                int color = pass == 0 ? 0xFF000000 : 0xFFB066FF;
                int thick = pass == 0 ? 4 : 2;
                for (int i = 1; i < Waypoints.route.size(); i++) {
                    double[] a = Waypoints.route.get(i - 1);
                    double[] b = Waypoints.route.get(i);
                    MiniMap.line(context, screenX(a[0]), screenY(a[1]), screenX(b[0]), screenY(b[1]), color, thick);
                }
            }
        }

        ClientPlayerEntity player = mc.player;
        if (Waypoints.active) {
            int wx = Math.round(screenX(Waypoints.x));
            int wy = Math.round(screenY(Waypoints.z));
            for (int i = -7; i <= 7; i++) {            // diamond pin with a dark outline
                int span = 7 - Math.abs(i);
                context.fill(wx - span - 1, wy + i, wx + span + 2, wy + i + 1, 0xFF000000);
            }
            for (int i = -6; i <= 6; i++) {
                int span = 6 - Math.abs(i);
                context.fill(wx - span, wy + i, wx + span + 1, wy + i + 1, 0xFFB066FF);
            }
            if (player != null) {
                String dist = Math.round(Waypoints.distanceTo(player)) + " m";
                context.drawTextWithShadow(textRenderer, dist, wx + 10, wy - 4, 0xFFFFFF);
            }
        }

        if (player != null) {
            drawPlayerArrow(context, screenX(player.getX()),
                    screenY(player.getZ()), player.getYaw());
        }
        context.disableScissor();

        // cursor coordinates
        if (inMap(mouseX, mouseY)) {
            String coords = "X: " + (int) Math.floor(worldX(mouseX)) + "   Z: " + (int) Math.floor(worldZ(mouseY));
            context.fill(left, contentBottom - 14, left + textRenderer.getWidth(coords) + 10, contentBottom, 0xAA000000);
            context.drawTextWithShadow(textRenderer, coords, left + 5, contentBottom - 11, 0xFFFFFF);
        }
    }

    private static void drawPlayerArrow(DrawContext context, float x, float y, float yaw) {
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(x, y, 0.0F);
        m.multiply(net.minecraft.util.math.RotationAxis.POSITIVE_Z.rotationDegrees(yaw + 180.0F));
        for (int i = 0; i < 9; i++) {
            int half = i / 2 + 1;
            context.fill(-half - 1, -7 + i, half + 2, -6 + i, 0xFF000000);
        }
        for (int i = 0; i < 9; i++) {
            int half = i / 2;
            context.fill(-half, -7 + i, half + 1, -6 + i, 0xFFFFFFFF);
        }
        m.pop();
    }

    // ------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (tab == 3 && entered && settings.listening()) {
            return settings.mouseClicked(mouseX, mouseY, button);
        }
        // tab bar: the first click shows the tab, the second one on the same tab opens it
        if (button == 0 && mouseY >= tabsY && mouseY < tabsY + tabsH && mouseX >= left && mouseX < right) {
            for (int i = 0; i < TABS; i++) {
                if (mouseX >= tabLeft(i) && mouseX < tabLeft(i + 1)) {
                    if (i == tab) {
                        enter();
                    } else {
                        select(i);
                    }
                    return true;
                }
            }
        }
        if (button == 0 && mouseY >= tabsY - 2 && mouseY < tabsY + tabsH + 2) {
            if (mouseX < left) {
                select(tab - 1);
                return true;
            }
            if (mouseX >= right) {
                select(tab + 1);
                return true;
            }
        }
        if (!entered) {
            // a click anywhere on the previewed content opens the tab (same as Enter)
            if (button == 0 && mouseX >= left && mouseX < right && mouseY >= contentTop && mouseY < contentBottom) {
                enter();
                return true;
            }
            return false;
        }
        if (tab == 1 && advScreen != null) {
            return advScreen.mouseClicked(mouseX, mouseY, button);
        }
        if (tab == 3) {
            return settings.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0 && inAction(mouseX, mouseY)) {
            runAction();
            return true;
        }
        if (inMap(mouseX, mouseY)) {
            if (button == 1) {
                if (Waypoints.active) {
                    play(MajesticraftMod.UI_BACK);
                }
                Waypoints.clear();
                return true;
            }
            if (button == 0) {
                long now = Util.getMeasuringTimeMs();
                if (now - lastClickTime < 400 && Math.abs(mouseX - lastClickX) < 6 && Math.abs(mouseY - lastClickY) < 6) {
                    Waypoints.set(worldX(mouseX), worldZ(mouseY));       // double click: marker + route
                    play(MajesticraftMod.UI_MARKER);
                    lastClickTime = 0;
                    dragging = false;
                } else {
                    lastClickTime = now;
                    lastClickX = mouseX;
                    lastClickY = mouseY;
                    dragging = true;
                }
                return true;
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        dragging = false;
        if (entered && tab == 3) {
            settings.mouseReleased();
            return true;
        }
        if (entered && tab == 1 && advScreen != null) {
            return advScreen.mouseReleased(mouseX, mouseY, button);
        }
        return entered && super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (!entered) {
            return false;
        }
        if (tab == 1 && advScreen != null) {
            return advScreen.mouseDragged(mouseX, mouseY, button, dx, dy);
        }
        if (tab == 3) {
            return settings.mouseDragged(mouseX);
        }
        if (dragging && button == 0 && tab == 0) {
            viewX -= dx / scale;
            viewZ -= dy / scale;
            clampView();
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (!entered) {
            return false;
        }
        if (tab == 3) {
            return settings.mouseScrolled(mouseX, mouseY, amount);
        }
        if (tab == 2) {
            statsScroll -= (int) Math.signum(amount) * 3;
            return true;
        }
        if (inMap(mouseX, mouseY)) {
            double beforeX = worldX(mouseX);
            double beforeZ = worldZ(mouseY);
            scale = MathHelper.clamp(scale * Math.pow(1.2, amount), 0.35, 6.0);
            viewX += beforeX - worldX(mouseX);        // keep the point under the cursor in place
            viewZ += beforeZ - worldZ(mouseY);
            clampView();
            return true;
        }
        return super.mouseScrolled(mouseX, mouseY, amount);
    }

    private void clampView() {
        viewX = MathHelper.clamp(viewX, BigMap.regionX, BigMap.regionX + BigMap.N);
        viewZ = MathHelper.clamp(viewZ, BigMap.regionZ, BigMap.regionZ + BigMap.N);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (tab == 3 && entered && settings.keyPressed(keyCode, scanCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();                                  // Esc closes the menu from anywhere
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_Q) {
            select(tab - 1);
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_E) {
            select(tab + 1);
            return true;
        }
        if ((keyCode == GLFW.GLFW_KEY_ENTER || keyCode == GLFW.GLFW_KEY_KP_ENTER) && !entered) {
            enter();
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_SPACE && tab == 0 && entered && mc.player != null) {
            viewX = mc.player.getX();                 // back to the player
            viewZ = mc.player.getZ();
            return true;
        }
        return entered && super.keyPressed(keyCode, scanCode, modifiers);
    }
}
