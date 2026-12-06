package com.example.majesticraft.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.text.Text;
import org.lwjgl.glfw.GLFW;

/** The mod's settings (key bindings, crosshair ...) as a screen of its own, opened from the vanilla options. */
public final class ModSettingsScreen extends Screen {
    private final MinecraftClient mc = MinecraftClient.getInstance();
    private final Screen parent;
    private final SettingsPanel panel;
    private int left;
    private int top;

    public ModSettingsScreen(Screen parent, int category) {
        super(Text.literal("Majesticraft"));
        this.parent = parent;
        this.panel = new SettingsPanel(this, mc::setScreen);
        this.panel.selectCategory(category);
    }

    @Override
    protected void init() {
        left = Math.round(width * 0.12F);
        top = 64;
        panel.setBounds(left, top, width - 2 * left, height - top - 40);
    }

    @Override
    public void render(DrawContext context, int mouseX, int mouseY, float delta) {
        renderBackground(context);
        LoadingScreenArt.drawLogo(context, left, 24, 26, 1.0F);
        panel.render(context, textRenderer, mouseX, mouseY);
        context.drawTextWithShadow(textRenderer, Text.translatable("menu.majesticraft.esc_back"), left,
                height - 28, 0xFFB0B0B0);
        super.render(context, mouseX, mouseY, delta);
    }

    @Override
    public void removed() {
        CrosshairConfig.saveIfDirty();
        mc.options.write();
    }

    @Override
    public void close() {
        mc.setScreen(parent);
    }

    @Override
    public boolean keyPressed(int keyCode, int scanCode, int modifiers) {
        if (panel.keyPressed(keyCode, scanCode)) {
            return true;
        }
        if (keyCode == GLFW.GLFW_KEY_ESCAPE) {
            close();
            return true;
        }
        return super.keyPressed(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        return panel.mouseClicked(mouseX, mouseY, button) || super.mouseClicked(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseDragged(double mouseX, double mouseY, int button, double dx, double dy) {
        return panel.mouseDragged(mouseX) || super.mouseDragged(mouseX, mouseY, button, dx, dy);
    }

    @Override
    public boolean mouseReleased(double mouseX, double mouseY, int button) {
        return panel.mouseReleased() || super.mouseReleased(mouseX, mouseY, button);
    }

    @Override
    public boolean mouseScrolled(double mouseX, double mouseY, double amount) {
        return panel.mouseScrolled(mouseX, mouseY, amount) || super.mouseScrolled(mouseX, mouseY, amount);
    }
}
