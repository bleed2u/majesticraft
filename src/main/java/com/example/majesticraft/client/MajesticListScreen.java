package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import net.minecraft.SharedConstants;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.sound.SoundEvent;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.function.Supplier;

/**
 * Base of the world and server screens, built in the style of the mod's settings: the menu picture behind, a big
 * title, one dark panel with rows, a search field and a row of flat buttons at the bottom. Subclasses only say how
 * many rows there are, how a row looks and what a double click does.
 */
abstract class MajesticListScreen extends Screen {
    protected static final int ROW_H = 40;
    private static final int BUTTON_H = 22;

    protected final MinecraftClient mc = MinecraftClient.getInstance();
    protected final Screen parent;

    protected int left;
    protected int right;
    protected int headerY;
    protected int panelTop;
    protected int panelBottom;
    protected int buttonsY;
    protected int selected = -1;
    protected String search = "";

    private double scroll;
    private long lastClickTime;
    private int lastClickRow = -1;

    private record Btn(Supplier<Text> label, BooleanSupplier enabled, Runnable action) {
    }

    private final List<Btn> buttons = new ArrayList<>();
    private int[] buttonX0 = new int[0];
    private int[] buttonX1 = new int[0];

    protected MajesticListScreen(Text title, Screen parent) {
        super(title);
        this.parent = parent;
    }

    // ------------------------------------------------------------ what subclasses provide

    protected abstract int rowCount();

    /** Draws the content of one row; the background of the row is already drawn. */
    protected abstract void drawRow(DrawContext c, int index, int x, int y, int w, int h);

    /** Double click or Enter on a row. */
    protected abstract void activate(int index);

    /** Shown in the middle of the panel when there are no rows. */
    protected abstract Text emptyText();

    protected boolean isLoading() {
        return false;
    }

    /** The search text changed: rebuild the shown rows. */
    protected void onSearchChanged() {
    }

    protected final void addButton(Supplier<Text> label, BooleanSupplier enabled, Runnable action) {
        buttons.add(new Btn(label, enabled, action));
    }

    protected static Text t(String key) {
        return Text.translatable("menu.majesticraft." + key);
    }

    protected final void play(SoundEvent sound) {
        mc.getSoundManager().play(PositionedSoundInstance.master(sound, 1.0F));
    }

    protected final boolean hasSelection() {
        return selected >= 0 && selected < rowCount();
    }

    // ------------------------------------------------------------ layout

    @Override
    protected void init() {
        left = Math.round(width * 0.12F);
        right = width - left;
        headerY = Math.round(height * 0.09F);
        panelTop = headerY + 34;
        panelBottom = Math.max(panelTop + ROW_H * 2, height - 50);
        buttonsY = panelBottom + 14;
    }

    private int listHeight() {
        return panelBottom - panelTop;
    }

    private int maxScroll() {
        return Math.max(0, rowCount() * ROW_H - listHeight());
    }

    private void layoutButtons() {
        int n = buttons.size();
        buttonX0 = new int[n];
        buttonX1 = new int[n];
        if (n == 0) {
            return;
        }
        int gap = 6;
        int avail = right - left;
        int[] w = new int[n];
        int sum = gap * (n - 1);
        for (int i = 0; i < n; i++) {
            w[i] = textRenderer.getWidth(buttons.get(i).label().get()) + 24;
            sum += w[i];
        }
        if (sum > avail) {                                       // too narrow: equal buttons, the text is trimmed
            int each = (avail - gap * (n - 1)) / n;
            for (int i = 0; i < n; i++) {
                w[i] = each;
            }
        } else {                                                 // spread over the whole width of the panel
            int extra = (avail - sum) / n;
            for (int i = 0; i < n; i++) {
                w[i] += extra;
            }
        }
        int x = left;
        for (int i = 0; i < n; i++) {
            buttonX0[i] = x;
            x += w[i];
            buttonX1[i] = i == n - 1 ? Math.max(x, right) : x;
            x += gap;
        }
    }

    // ------------------------------------------------------------ drawing

    @Override
    public void renderBackground(DrawContext context) {
        // drawn in render()
    }

    @Override
    public void render(DrawContext c, int mouseX, int mouseY, float delta) {
        MajesticUi.backdrop(c, width, height, panelBottom);

        MatrixStack m = c.getMatrices();
        m.push();
        m.translate(left, headerY, 0.0F);
        m.scale(3.0F, 3.0F, 1.0F);
        c.drawTextWithShadow(textRenderer, title.copy().formatted(Formatting.BOLD), 0, 0, 0xFFFFFF);
        m.pop();
        drawSearch(c);

        drawList(c, mouseX, mouseY);

        layoutButtons();
        for (int i = 0; i < buttons.size(); i++) {
            Btn b = buttons.get(i);
            boolean hover = mouseX >= buttonX0[i] && mouseX < buttonX1[i]
                    && mouseY >= buttonsY && mouseY < buttonsY + BUTTON_H;
            MajesticUi.button(c, textRenderer, buttonX0[i], buttonsY, buttonX1[i], buttonsY + BUTTON_H,
                    b.label().get(), b.enabled().getAsBoolean(), hover, i == 0);
        }
        super.render(c, mouseX, mouseY, delta);
    }

    private void drawSearch(DrawContext c) {
        int titleW = Math.round(textRenderer.getWidth(title) * 3.0F * 1.1F);
        int boxW = Math.min(170, right - left - titleW - 16);
        if (boxW < 70) {
            return;
        }
        int bx = right - boxW;
        int by = headerY + 3;
        c.fill(bx, by, bx + boxW, by + 20, MajesticUi.PANEL);
        c.fill(bx, by + 19, bx + boxW, by + 20, MajesticUi.PINK);
        int ty = by + 6;
        if (search.isEmpty()) {
            c.drawText(textRenderer, t("search"), bx + 8, ty, MajesticUi.TEXT_OFF, false);
        } else {
            String s = textRenderer.trimToWidth(search, boxW - 20, true);
            c.drawText(textRenderer, s, bx + 8, ty, MajesticUi.TEXT, false);
        }
        if ((Util.getMeasuringTimeMs() / 500L) % 2L == 0L) {
            int cx = bx + 8 + (search.isEmpty() ? 0 : textRenderer.getWidth(
                    textRenderer.trimToWidth(search, boxW - 20, true)) + 1);
            c.fill(cx, ty - 1, cx + 1, ty + 9, MajesticUi.PINK);
        }
    }

    private void drawList(DrawContext c, int mouseX, int mouseY) {
        int w = right - left;
        c.fill(left, panelTop, right, panelBottom, MajesticUi.PANEL);
        int rows = rowCount();
        scroll = MathHelper.clamp(scroll, 0.0, maxScroll());
        if (rows == 0) {
            Text text = isLoading() ? t("loading") : emptyText();
            c.drawCenteredTextWithShadow(textRenderer, text, (left + right) / 2,
                    (panelTop + panelBottom) / 2 - 4, MajesticUi.TEXT_DIM);
            return;
        }
        c.enableScissor(left, panelTop, right, panelBottom);
        int first = Math.max(0, (int) scroll / ROW_H);
        for (int i = first; i < rows; i++) {
            int y = panelTop + i * ROW_H - (int) scroll;
            if (y >= panelBottom) {
                break;
            }
            boolean hover = mouseX >= left && mouseX < right && mouseY >= Math.max(y, panelTop)
                    && mouseY < Math.min(y + ROW_H, panelBottom);
            boolean sel = i == selected;
            if (sel || hover) {
                c.fill(left, y, right, y + ROW_H, sel ? MajesticUi.SELECTED : MajesticUi.HOVER);
            }
            if (sel) {
                c.fill(left, y, left + 3, y + ROW_H, MajesticUi.PINK);
            }
            c.fill(left + 8, y + ROW_H - 1, right - 8, y + ROW_H, 0x18FFFFFF);
            drawRow(c, i, left, y, w, ROW_H);
        }
        c.disableScissor();

        int max = maxScroll();
        if (max > 0) {                                           // scroll bar, like in the settings
            int trackH = listHeight();
            int barH = Math.max(12, trackH * trackH / (rows * ROW_H));
            int barY = panelTop + (int) ((trackH - barH) * (scroll / max));
            c.fill(right - 4, panelTop, right - 1, panelBottom, 0x55000000);
            c.fill(right - 4, barY, right - 1, barY + barH, MajesticUi.LIGHT);
        }
    }

    // ------------------------------------------------------------ input

    private void select(int row) {
        selected = row;
        int top = row * ROW_H;
        if (top < scroll) {
            scroll = top;
        } else if (top + ROW_H > scroll + listHeight()) {
            scroll = top + ROW_H - listHeight();
        }
    }

    /** Call after the rows were rebuilt: keeps the selection inside the list. */
    protected final void resetSelection(boolean selectFirst) {
        int rows = rowCount();
        if (selected >= rows) {
            selected = rows - 1;
        }
        if (selected < 0 && selectFirst && rows > 0) {
            selected = 0;
        }
        scroll = MathHelper.clamp(scroll, 0.0, maxScroll());
    }

    private void searchChanged() {
        onSearchChanged();
        selected = -1;
        scroll = 0.0;
        resetSelection(true);
    }

    @Override
    public void close() {
        play(MajesticraftMod.UI_BACK);
        mc.setScreen(parent);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        switch (keyCode) {
            case GLFW.GLFW_KEY_ENTER, GLFW.GLFW_KEY_KP_ENTER -> {
                if (hasSelection()) {
                    activate(selected);
                }
                return true;
            }
            case GLFW.GLFW_KEY_DOWN -> {
                if (rowCount() > 0) {
                    select(Math.min(rowCount() - 1, selected + 1));
                }
                return true;
            }
            case GLFW.GLFW_KEY_UP -> {
                if (rowCount() > 0) {
                    select(Math.max(0, selected - 1));
                }
                return true;
            }
            case GLFW.GLFW_KEY_BACKSPACE -> {
                if (!search.isEmpty()) {
                    search = search.substring(0, search.length() - 1);
                    searchChanged();
                }
                return true;
            }
            default -> {
                return super.keyPressed(keyCode, scanCode, modifiers);
            }
        }
    }

    @Override
    public boolean charTyped(char chr, int modifiers) {
        if (SharedConstants.isValidChar(chr) && search.length() < 64) {
            search += chr;
            searchChanged();
            return true;
        }
        return super.charTyped(chr, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (button == 0) {
            layoutButtons();
            if (mouseY >= buttonsY && mouseY < buttonsY + BUTTON_H) {
                for (int i = 0; i < buttons.size(); i++) {
                    if (mouseX >= buttonX0[i] && mouseX < buttonX1[i]) {
                        Btn b = buttons.get(i);
                        if (b.enabled().getAsBoolean()) {
                            play(MajesticraftMod.UI_CONFIRM);
                            b.action().run();
                        }
                        return true;
                    }
                }
            }
            if (mouseX >= left && mouseX < right && mouseY >= panelTop && mouseY < panelBottom) {
                int row = (int) ((mouseY - panelTop + scroll) / ROW_H);
                if (row >= 0 && row < rowCount()) {
                    long now = Util.getMeasuringTimeMs();
                    boolean twice = row == lastClickRow && now - lastClickTime < 400L;
                    lastClickRow = row;
                    lastClickTime = now;
                    if (row != selected) {
                        play(MajesticraftMod.UI_TAB);
                    }
                    select(row);
                    if (twice) {
                        activate(row);
                    }
                    return true;
                }
            }
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        scroll = MathHelper.clamp(scroll - amount * ROW_H * 0.75, 0.0, maxScroll());
        return true;
    }
}
