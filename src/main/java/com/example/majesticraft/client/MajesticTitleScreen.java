package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.MultiplayerWarningScreen;
import net.minecraft.client.realms.gui.screen.RealmsMainScreen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;

import java.util.ArrayList;
import java.util.List;

/**
 * The main menu in the style of the pause menu: panorama, a big title, one dark panel and a bottom bar with a
 * creeper face and all the buttons of the vanilla menu. "Home" shows the latest GitHub release, "Settings" shows the
 * settings inline.
 */
public final class MajesticTitleScreen extends Screen {
    /** Set to false to get the vanilla main menu back. */
    public static boolean enabled = true;

    private static final String[] NAV = {"home", "singleplayer", "multiplayer", "realms", "settings", "quit_game"};
    private static final int HOME = 0;
    private static final int SETTINGS = 4;

    private final MinecraftClient mc = MinecraftClient.getInstance();
    /** Built into the mod: players cannot replace these pictures. */
    private static final Identifier BACKGROUND = new Identifier("majesticraft", "textures/gui/menu/background.png");
    private static final int BACKGROUND_W = 1672;
    private static final int BACKGROUND_H = 941;
    private static final Identifier SIDE = new Identifier("majesticraft", "textures/gui/menu/side.png");
    private static final int SIDE_W = 1024;
    private static final int SIDE_H = 1536;
    private final SettingsPanel settings;
    private int mode = HOME;

    // layout
    private int left;
    private int right;
    private int headerY;
    private int panelTop;
    private int panelBottom;
    private int navY;
    private final int[] navX0 = new int[NAV.length];
    private final int[] navX1 = new int[NAV.length];
    private int faceX;
    private final int faceSize = 22;

    // release text
    private List<OrderedText> lines = new ArrayList<>();
    private String linesFor = "";
    private int linesWidth = -1;
    private int bodyScroll;

    public MajesticTitleScreen() {
        super(Text.literal("Minecraft"));
        settings = new SettingsPanel(this, mc::setScreen);
        ReleaseNotes.fetchOnce();
    }

    private void play(SoundEvent sound) {
        mc.getSoundManager().play(PositionedSoundInstance.master(sound, 1.0F));
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public void removed() {
        mc.options.write();
    }

    @Override
    protected void init() {
        left = Math.round(width * 0.12F);
        right = width - left;
        headerY = Math.round(height * 0.09F);
        panelTop = headerY + 34;
        panelBottom = Math.round(height * 0.80F);
        navY = panelBottom + (height - panelBottom) / 2 - 4;
        settings.setBounds(left, panelTop, right - left, panelBottom - panelTop);
        linesWidth = -1;
    }

    private Text navLabel(int i) {
        return Text.translatable("menu.majesticraft." + NAV[i]).copy().formatted(Formatting.BOLD);
    }

    private void layoutNav() {
        int gap = 26;
        int total = faceSize + gap;
        for (int i = 0; i < NAV.length; i++) {
            total += textRenderer.getWidth(navLabel(i)) + (i < NAV.length - 1 ? gap : 0);
        }
        int x = (width - total) / 2;
        faceX = x;
        x += faceSize + gap;
        for (int i = 0; i < NAV.length; i++) {
            navX0[i] = x;
            x += textRenderer.getWidth(navLabel(i));
            navX1[i] = x;
            x += gap;
        }
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        drawCover(context, BACKGROUND, BACKGROUND_W, BACKGROUND_H, 0, 0, width, height);
        context.fill(0, 0, width, height, 0x50000000);
        context.fillGradient(0, panelBottom, width, height, 0x00000000, 0xB0000000);

        drawHeader(context);
        if (mode == SETTINGS) {
            settings.render(context, textRenderer, mouseX, mouseY);
        } else {
            drawHome(context);
        }
        drawNav(context, mouseX, mouseY);
        super.render(context, mouseX, mouseY, delta);
    }

    /** Fills the rectangle with the picture (aspect kept, the overflow is cropped). */
    private static void drawCover(DrawContext c, Identifier id, int tw, int th, int x0, int y0, int x1, int y1) {
        int w = x1 - x0;
        int h = y1 - y0;
        float panel = w / (float) h;
        float source = tw / (float) th;
        float rw = tw;
        float rh = th;
        if (source > panel) {
            rw = th * panel;
        } else {
            rh = tw / panel;
        }
        c.drawTexture(id, x0, y0, w, h, (tw - rw) / 2.0F, (th - rh) / 2.0F, Math.round(rw), Math.round(rh), tw, th);
    }

    @Override
    public void renderBackground(DrawContext context) {
        // drawn in render()
    }

    private void drawHeader(DrawContext context) {
        if (mode != SETTINGS) {
            LoadingScreenArt.drawPixelLogo(context, left, headerY - 2, 28);
            return;
        }
        MatrixStack m = context.getMatrices();
        m.push();
        m.translate(left, headerY, 0.0F);
        m.scale(3.0F, 3.0F, 1.0F);
        context.drawTextWithShadow(textRenderer,
                Text.translatable("menu.majesticraft.settings").formatted(Formatting.BOLD), 0, 0, 0xFFFFFF);
        m.pop();
    }

    private void drawNav(DrawContext context, int mouseX, int mouseY) {
        layoutNav();
        CreeperArt.drawWhite(context, faceX, navY - faceSize / 2 + 4, faceSize);
        int active = mode == SETTINGS ? SETTINGS : HOME;
        for (int i = 0; i < NAV.length; i++) {
            boolean hover = mouseX >= navX0[i] - 6 && mouseX < navX1[i] + 6 && mouseY >= navY - 8 && mouseY < navY + 16;
            int color = i == active ? 0xFFFFFFFF : hover ? 0xFFE0E0E0 : 0xFF9A9A9A;
            context.drawTextWithShadow(textRenderer, navLabel(i), navX0[i], navY, color);
            if (i == active) {
                context.fill(navX0[i], navY + 11, navX1[i], navY + 13, 0xFFFF2D6E);
            }
        }
    }

    private void drawHome(DrawContext context) {
        int split = right - (right - left) / 3;
        context.fill(left, panelTop, split, panelBottom, 0xE6000000);

        // right part: the built-in side picture
        drawCover(context, SIDE, SIDE_W, SIDE_H, split, panelTop, right, panelBottom);

        int x = left + 16;
        int maxW = split - x - 16;
        ReleaseNotes.State state = ReleaseNotes.state;
        if (state == ReleaseNotes.State.OK) {
            drawRelease(context, x, maxW);
        } else {
            String key = switch (state) {
                case NO_REPO -> "menu.majesticraft.no_repo";
                case ERROR -> "menu.majesticraft.release_error";
                default -> "menu.majesticraft.loading";
            };
            int y = panelTop + 16;
            for (OrderedText line : textRenderer.wrapLines(Text.translatable(key), maxW)) {
                context.drawTextWithShadow(textRenderer, line, x, y, 0xFFB0B0B0);
                y += 11;
            }
        }
    }

    private void drawRelease(DrawContext context, int x, int maxW) {
        MatrixStack m = context.getMatrices();
        Text name = Text.literal(ReleaseNotes.name).formatted(Formatting.BOLD);
        float scale = MathHelper.clamp(maxW / (float) Math.max(1, textRenderer.getWidth(name)), 1.0F, 3.0F);
        m.push();
        m.translate(x, panelTop + 12, 0.0F);
        m.scale(scale, scale, 1.0F);
        context.drawTextWithShadow(textRenderer, name, 0, 0, 0xFFFFFF);
        m.pop();
        int y = panelTop + 12 + (int) (9 * scale) + 6;
        if (!ReleaseNotes.date.isEmpty()) {
            m.push();
            m.translate(x, y, 0.0F);
            m.scale(1.5F, 1.5F, 1.0F);
            context.drawTextWithShadow(textRenderer, ReleaseNotes.date, 0, 0, 0xFFD0D0D0);
            m.pop();
            y += 14 + 8;
        }
        y += 6;

        if (linesWidth != maxW || !linesFor.equals(ReleaseNotes.body)) {
            rewrap(maxW);
        }
        int lineH = 11;
        int visible = Math.max(1, (panelBottom - 10 - y) / lineH);
        bodyScroll = MathHelper.clamp(bodyScroll, 0, Math.max(0, lines.size() - visible));
        for (int i = 0; i < visible && bodyScroll + i < lines.size(); i++) {
            context.drawTextWithShadow(textRenderer, lines.get(bodyScroll + i), x, y + i * lineH, 0xFFFFFF);
        }
        if (lines.size() > visible) {                                // scroll bar
            int trackH = visible * lineH;
            int barH = Math.max(12, trackH * visible / lines.size());
            int barY = y + (trackH - barH) * bodyScroll / (lines.size() - visible);
            int sx = x + maxW + 8;
            context.fill(sx, y, sx + 3, y + trackH, 0x55FFFFFF);
            context.fill(sx, barY, sx + 3, barY + barH, 0xFFEFEFEF);
        }
    }

    /** Light markdown clean-up and word wrap of the release description. */
    private void rewrap(int maxW) {
        linesFor = ReleaseNotes.body;
        linesWidth = maxW;
        bodyScroll = 0;
        List<OrderedText> out = new ArrayList<>();
        for (String raw : linesFor.replace("\r", "").split("\n", -1)) {
            String s = raw.stripTrailing();
            boolean heading = s.startsWith("#");
            if (heading) {
                s = s.replaceFirst("^#+\\s*", "");
            }
            s = s.replaceAll("!?\\[([^\\]]*)]\\([^)]*\\)", "$1").replace("**", "").replace("__", "").replace("`", "");
            if (s.startsWith("- ") || s.startsWith("* ")) {
                s = "\u2022 " + s.substring(2);
            }
            if (s.isBlank()) {
                out.add(OrderedText.EMPTY);
                continue;
            }
            Text text = heading ? Text.literal(s).formatted(Formatting.BOLD) : Text.literal(s);
            out.addAll(textRenderer.wrapLines(text, maxW));
        }
        lines = out;
    }

    // ------------------------------------------------------------ input

    private void openNav(int i) {
        play(MajesticraftMod.UI_TAB);
        switch (i) {
            case 0 -> mode = HOME;
            case 1 -> mc.setScreen(new MajesticWorldsScreen(this));
            // the vanilla warning opens the vanilla server list; MinecraftClientMixin swaps that one for ours
            case 2 -> mc.setScreen(mc.options.skipMultiplayerWarning
                    ? new MajesticServersScreen(this) : new MultiplayerWarningScreen(this));
            case 3 -> mc.setScreen(new RealmsMainScreen(this));
            case 4 -> mode = SETTINGS;
            default -> mc.scheduleStop();
        }
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (mode == SETTINGS && settings.keyPressed(keyCode, scanCode)) {
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (mode == SETTINGS && settings.listening()) {
            return settings.mouseClicked(mouseX, mouseY, button);
        }
        if (button == 0 && mouseY >= navY - 8 && mouseY < navY + 16) {
            layoutNav();
            for (int i = 0; i < NAV.length; i++) {
                if (mouseX >= navX0[i] - 6 && mouseX < navX1[i] + 6) {
                    openNav(i);
                    return true;
                }
            }
        }
        if (mode == SETTINGS && settings.mouseClicked(mouseX, mouseY, button)) {
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        if (mode == SETTINGS && settings.mouseDragged(mouseX)) {
            return true;
        }
        return super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        if (mode == SETTINGS && settings.mouseReleased()) {
            return true;
        }
        return super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        if (mode == SETTINGS) {
            return settings.mouseScrolled(mouseX, mouseY, amount);
        }
        bodyScroll = Math.max(0, bodyScroll - (int) Math.signum(amount) * 3);
        return true;
    }
}
