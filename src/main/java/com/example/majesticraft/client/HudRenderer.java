package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ChatScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.text.Text;
import net.minecraft.util.math.MathHelper;

import java.time.LocalDateTime;
import java.time.format.TextStyle;
import java.util.Locale;

/**
 * HUD in the style of an RP server: the minimap in the bottom-left corner with one strip under it (health on the
 * left half, armor on the right half), the time, date, cash and card balance to the right of the map, and in the top
 * right corner the logo, the online / server line and, with a gun, the ammo. The vanilla hearts, armor, hunger and air
 * are hidden (InGameHudMixin); hunger is not shown at all.
 */
public final class HudRenderer {
    /** The vanilla hearts / armor / hunger / air are hidden (InGameHudMixin) and replaced by the strip below. */
    public static boolean replaceVanillaStatus = true;

    private static final int MARGIN = 8;
    private static final int MAP_W = 112;
    private static final int MAP_H = 74;
    private static final int BAR_H = 5;
    private static final int LOGO_H = 14;
    private static final int LABEL = 0xFFB8B8B8;
    /** Height of everything that is drawn in the corner (used to lift the chat above it). */
    private static final int TOTAL_H = MAP_H + 4 + BAR_H;

    private static Locale locale = Locale.ENGLISH;
    private static String localeFor = "";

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
        drawTopRight(context, client, player, stack);
        drawCrosshair(context, client, player, stack);
        if (client.currentScreen instanceof ChatScreen) {
            return;     // the chat input sits where the minimap is
        }

        int height = context.getScaledWindowHeight();
        int x = MARGIN + 2;
        int y = height - MARGIN - TOTAL_H;

        MiniMap.render(context, client, x, y, MAP_W, MAP_H, tickDelta);
        drawInfo(context, client, x + MAP_W + 12, y + MAP_H);

        // one strip directly under the map frame, as wide as the frame: health on the left, armor on the right
        int by = y + MAP_H + 2;
        int bx = x - 2;
        int bw = MAP_W + 4;
        boolean bars = client.interactionManager != null && client.interactionManager.hasStatusBars();
        if (!bars) {
            return;
        }
        int half = (bw - 2) / 2;
        float maxHealth = Math.max(1.0F, player.getMaxHealth());
        float healthFrac = player.getHealth() / maxHealth;
        int healthColor = 0xFF4E9B58;
        if (healthFrac < 0.3F) {
            float pulse = 0.5F + 0.5F * MathHelper.sin((player.age + tickDelta) * 0.5F);
            healthColor = blend(0xFFB83030, 0xFFFF7A70, pulse);
        }
        bar(context, bx, by, half, BAR_H, healthFrac, healthColor, 0xFF1C2B1E);
        float absorption = player.getAbsorptionAmount();
        if (absorption > 0.0F) {
            int gold = Math.round(half * MathHelper.clamp(absorption / maxHealth, 0.0F, 1.0F));
            context.fill(bx, by + BAR_H - 2, bx + gold, by + BAR_H, 0xFFFFD54F);
        }
        bar(context, bx + half + 2, by, bw - half - 2, BAR_H, player.getArmor() / 20.0F, 0xFF4A86C8, 0xFF1A2432);

        if (player.getAir() < player.getMaxAir()) {
            bar(context, bx, y - 8, bw, 3,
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

    // ------------------------------------------------------------ right of the minimap: time, date, money

    /** 2984 -> "2 984". */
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

    private static Locale gameLocale(MinecraftClient client) {
        String code = client.options.language;
        if (code != null && !code.equals(localeFor)) {
            localeFor = code;
            String[] parts = code.split("_");
            locale = parts.length > 1 ? new Locale(parts[0], parts[1].toUpperCase(Locale.ROOT)) : new Locale(parts[0]);
        }
        return locale;
    }

    /** Time and date, the day of the week, cash and card; the last line sits on {@code bottom}. */
    private static void drawInfo(DrawContext context, MinecraftClient client, int x, int bottom) {
        LocalDateTime now = LocalDateTime.now();
        String time = String.format("%02d:%02d", now.getHour(), now.getMinute());
        String date = String.format("%02d.%02d.%d", now.getDayOfMonth(), now.getMonthValue(), now.getYear());
        String day = now.getDayOfWeek().getDisplayName(TextStyle.FULL_STANDALONE, gameLocale(client));
        if (!day.isEmpty()) {
            day = day.substring(0, 1).toUpperCase(gameLocale(client)) + day.substring(1);
        }

        // compact block: everything about 15-30% smaller than before, rows closer together
        final float small = 0.82F;
        int cardY = bottom - 8;
        int cashY = cardY - 11;
        int dayY = cashY - 13;
        int timeY = dayY - 14;

        float timeScale = 1.35F;
        drawLeft(context, client, time, x, timeY, 0xFFFFFFFF, timeScale);
        int dateX = x + Math.round(client.textRenderer.getWidth(time) * timeScale) + 5;
        drawLeft(context, client, date, dateX, timeY + 4, LABEL, small);
        drawLeft(context, client, day, x, dayY, 0xFFFFFFFF, small);

        // cash: a small banknote, card: a small bank card
        context.fill(x, cashY + 1, x + 8, cashY + 7, 0xFF3F8F4B);
        context.fill(x + 1, cashY + 2, x + 7, cashY + 6, 0xFF6FD66F);
        context.fill(x + 3, cashY + 3, x + 5, cashY + 5, 0xFF3F8F4B);
        drawLeft(context, client, "$" + grouped(cash), x + 12, cashY, 0xFFFFFFFF, small);

        context.fill(x, cardY + 1, x + 8, cardY + 7, 0xFFB8B8B8);
        context.fill(x, cardY + 2, x + 8, cardY + 4, 0xFF3A3F45);
        context.fill(x + 1, cardY + 6, x + 3, cardY + 7, 0xFF3A3F45);
        drawLeft(context, client, "$" + grouped(bank), x + 12, cardY, 0xFFFFFFFF, small);
    }

    // ------------------------------------------------------------ top right: logo, online, ammo

    private static void drawTopRight(DrawContext context, MinecraftClient client, ClientPlayerEntity player,
                                     ItemStack stack) {
        int right = context.getScaledWindowWidth() - 8;
        int y = 6;
        int logoW = LoadingScreenArt.pixelLogoWidth(LOGO_H);
        LoadingScreenArt.drawPixelLogo(context, right - logoW, y, LOGO_H);
        y += LOGO_H + 3;

        // "Online: N" and the server, in one small line
        final float small = 0.8F;
        int online = client.getNetworkHandler() == null ? 1 : client.getNetworkHandler().getPlayerList().size();
        String server;
        if (client.getCurrentServerEntry() != null) {
            server = client.getCurrentServerEntry().name;
        } else {
            server = Text.translatable("menu.majesticraft.hud_single").getString();
        }
        server = client.textRenderer.trimToWidth(server, 80);
        int serverW = Math.round(client.textRenderer.getWidth(server) * small);
        drawRight(context, client, server, right, y, LABEL, small);
        drawRight(context, client, Text.translatable("menu.majesticraft.hud_online", online).getString(),
                right - serverW - 6, y, 0xFFFFFFFF, small);
        y += 11;

        if (stack.getItem() instanceof GunItem gun) {
            drawAmmo(context, client, player, stack, gun, right, y);
        }
    }

    /** The magazine as a big number and little bullets (a bar for big magazines), the reserve under them. */
    private static void drawAmmo(DrawContext context, MinecraftClient client, ClientPlayerEntity player,
                                 ItemStack stack, GunItem gun, int right, int y) {
        boolean reloading = GunItem.isReloading(stack);
        int ammo = gun.getAmmo(stack);
        int mag = gun.getMagazine();
        int reserve = player.getAbilities().creativeMode ? 999 : player.getInventory().count(gun.getAmmoItem());

        int pipsW;
        int pipsH = 9;
        if (mag <= 12) {
            pipsW = mag * 5 - 2;
            int px = right - pipsW;
            for (int i = 0; i < mag; i++) {
                boolean full = !reloading && i < ammo;
                context.fill(px + i * 5, y + 3, px + i * 5 + 3, y + 3 + pipsH, full ? 0xFFFFD54F : 0xFF3A3F45);
            }
        } else {
            pipsW = 40;
            int px = right - pipsW;
            context.fill(px, y + 8, px + pipsW, y + 12, 0xFF3A3F45);
            int filled = reloading ? 0 : Math.round(pipsW * MathHelper.clamp(ammo / (float) mag, 0.0F, 1.0F));
            context.fill(px, y + 8, px + filled, y + 12, 0xFFFFD54F);
        }
        String number = reloading ? "..." : String.valueOf(ammo);
        int color = !reloading && ammo == 0 ? 0xFFFF5555 : 0xFFFFFFFF;
        drawRight(context, client, number, right - pipsW - 6, y, color, 2.0F);
        drawRight(context, client, String.valueOf(reserve), right, y + 19, LABEL, 1.0F);
    }

    /** Text with a shadow whose left edge is at {@code x}, optionally enlarged. */
    private static void drawLeft(DrawContext context, MinecraftClient client, String text, int x, int y, int color,
                                 float scale) {
        net.minecraft.client.util.math.MatrixStack m = context.getMatrices();
        m.push();
        m.translate(x, y, 0);
        m.scale(scale, scale, 1.0F);
        context.drawTextWithShadow(client.textRenderer, text, 0, 0, color);
        m.pop();
    }

    /** Text with a shadow whose right edge is at {@code right}, optionally enlarged. */
    private static void drawRight(DrawContext context, MinecraftClient client, String text, int right, int y,
                                  int color, float scale) {
        int w = client.textRenderer.getWidth(text);
        drawLeft(context, client, text, Math.round(right - w * scale), y, color, scale);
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
