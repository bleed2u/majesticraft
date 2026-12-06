package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/**
 * HUD: minimap in the bottom-left corner with the health bar and the armor bar under it, a thin hunger bar and an
 * air bar (only under water), a crosshair for the weapons and the ammo counter.
 */
public final class HudRenderer {
    /** The vanilla hearts / armor / hunger / air are hidden (InGameHudMixin) and replaced by the bars below. */
    public static boolean replaceVanillaStatus = true;

    private static final int MARGIN = 8;
    private static final int MAP_W = 112;
    private static final int MAP_H = 74;
    private static final int BAR_H = 5;
    private static final int THIN_H = 3;
    /** Height of everything that is drawn in the corner (used to lift the chat above it). */
    private static final int TOTAL_H = MAP_H + 4 + BAR_H + 1 + BAR_H + 1 + THIN_H;

    private HudRenderer() {
    }

    public static boolean replacesStatus() {
        MinecraftClient client = MinecraftClient.getInstance();
        return replaceVanillaStatus && client.player != null;
    }

    /** How far the chat is moved up so recent messages are not drawn over the minimap. */
    public static int chatLift() {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player == null || client.options.hudHidden || client.currentScreen instanceof ChatScreen) {
            return 0;
        }
        return TOTAL_H - 24;
    }

    public static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || client.world == null || client.options.hudHidden
                || client.currentScreen instanceof PauseMenuScreen) {
            return;
        }
        ItemStack stack = player.getMainHandStack();
        drawMoney(context, client);
        if (stack.getItem() instanceof GunItem gun) {
            drawAmmo(context, client, player, stack, gun);
        }
        drawCrosshair(context, client, player, stack);
        if (client.currentScreen instanceof ChatScreen) {
            return;     // the chat input sits where the minimap is
        }

        int height = context.getScaledWindowHeight();
        int x = MARGIN + 2;
        int y = height - MARGIN - TOTAL_H;

        MiniMap.render(context, client, x, y, MAP_W, MAP_H, tickDelta);

        // the bars sit directly under the map frame, as wide as the frame (health first, then armor)
        int by = y + MAP_H + 2;
        int bx = x - 2;
        int bw = MAP_W + 4;
        boolean bars = client.interactionManager != null && client.interactionManager.hasStatusBars();
        if (!bars) {
            return;
        }
        float maxHealth = Math.max(1.0F, player.getMaxHealth());
        float healthFrac = player.getHealth() / maxHealth;
        int healthColor = 0xFF4E9B58;
        if (healthFrac < 0.3F) {
            float pulse = 0.5F + 0.5F * MathHelper.sin((player.age + tickDelta) * 0.5F);
            healthColor = blend(0xFFB83030, 0xFFFF7A70, pulse);
        }
        bar(context, bx, by, bw, BAR_H, healthFrac, healthColor, 0xFF1C2B1E);
        float absorption = player.getAbsorptionAmount();
        if (absorption > 0.0F) {
            int gold = Math.round(bw * MathHelper.clamp(absorption / maxHealth, 0.0F, 1.0F));
            context.fill(bx, by + BAR_H - 2, bx + gold, by + BAR_H, 0xFFFFD54F);
        }

        by += BAR_H + 1;
        bar(context, bx, by, bw, BAR_H, player.getArmor() / 20.0F, 0xFF4A86C8, 0xFF1A2432);

        by += BAR_H + 1;
        bar(context, bx, by, bw, THIN_H, player.getHungerManager().getFoodLevel() / 20.0F, 0xFFD9962B, 0xFF2A2214);
        if (player.getAir() < player.getMaxAir()) {
            bar(context, bx, y - 8, bw, THIN_H,
                    Math.max(0, player.getAir()) / (float) player.getMaxAir(), 0xFF7FD6FF, 0xFF16303A);
        }
    }

    /** A flat bar without its own outline (the bars touch each other and the map frame). */
    private static void bar(DrawContext context, int x, int y, int w, int h, float fraction, int fill, int background) {
        context.fill(x, y, x + w, y + h, background);
        int filled = Math.round(w * MathHelper.clamp(fraction, 0.0F, 1.0F));
        if (filled > 0) {
            context.fill(x, y, x + filled, y + h, fill);
            if (h >= 4) {
                context.fill(x, y, x + filled, y + 1, blend(fill, 0xFFFFFFFF, 0.30F));
            }
        }
    }

    private static int blend(int a, int b, float t) {
        int r = (int) MathHelper.lerp(t, (a >> 16) & 255, (b >> 16) & 255);
        int g = (int) MathHelper.lerp(t, (a >> 8) & 255, (b >> 8) & 255);
        int bl = (int) MathHelper.lerp(t, a & 255, b & 255);
        return 0xFF000000 | (r << 16) | (g << 8) | bl;
    }

    /** Cash and bank account, filled by the server (see Economy). */
    public static long bank = 0;
    public static long cash = 0;

    /** Top right corner: cash (green), the bank account (lighter) and, with a gun, the ammo. */
    private static void drawMoney(DrawContext context, MinecraftClient client) {
        int right = context.getScaledWindowWidth() - 8;
        drawRight(context, client, "$" + cash, right, 8, 0xFF6FD66F, 1.5F);
        drawRight(context, client, "$" + bank, right, 8 + 14, 0xFFB8F0B8, 1.5F);
    }

    private static void drawAmmo(DrawContext context, MinecraftClient client, ClientPlayerEntity player,
                                 ItemStack stack, GunItem gun) {
        int right = context.getScaledWindowWidth() - 8;
        int reserve = player.getAbilities().creativeMode ? 999 : player.getInventory().count(gun.getAmmoItem());
        String mag = GunItem.isReloading(stack) ? "..." : String.valueOf(gun.getAmmo(stack));
        int magW = client.textRenderer.getWidth(mag);
        drawRight(context, client, mag, right, 8 + 28 + 3, 0xFFFFD54F, 1.0F);
        drawRight(context, client, String.valueOf(reserve), right - magW - 4, 8 + 28, 0xFFFFFFFF, 1.5F);
    }

    /** Text with a shadow whose right edge is at {@code right}, optionally enlarged. */
    private static void drawRight(DrawContext context, MinecraftClient client, String text, int right, int y,
                                  int color, float scale) {
        int w = client.textRenderer.getWidth(text);
        net.minecraft.client.util.math.MatrixStack m = context.getMatrices();
        m.push();
        m.translate(right - w * scale, y, 0);
        m.scale(scale, scale, 1.0F);
        context.drawTextWithShadow(client.textRenderer, text, 0, 0, color);
        m.pop();
    }

    /** Gun and revolver, in first and in third person: a plain dot (vanilla hides its crosshair in 3rd person). */
    private static void drawCrosshair(DrawContext context, MinecraftClient client, ClientPlayerEntity player,
                                      ItemStack stack) {
        if (player.isSpectator() || client.currentScreen != null) {
            return;
        }
        boolean weapon = stack.getItem() instanceof GunItem;
        if (!weapon && !(CrosshairConfig.always && client.options.getPerspective().isFirstPerson())) {
            return;
        }
        CrosshairRenderer.draw(context, context.getScaledWindowWidth() / 2, context.getScaledWindowHeight() / 2);
    }

    private static void tick(DrawContext context, int x1, int y1, int x2, int y2, int color, int shadow) {
        context.fill(x1 - 1, y1 - 1, x2 + 1, y2 + 1, shadow);
        context.fill(x1, y1, x2, y2, color);
    }
}
