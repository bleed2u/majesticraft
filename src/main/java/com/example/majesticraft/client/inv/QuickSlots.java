package com.example.majesticraft.client.inv;

import com.example.majesticraft.client.CustomImages;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * The vanilla hotbar is gone: only the first three hotbar slots are used as quick slots (keys 1, 2, 3), the other
 * six are ordinary storage. The selection is kept inside the quick slots, and a small strip with the three slots
 * is shown for a moment after the selection changes.
 */
public final class QuickSlots {
    private static final int SHOW_TICKS = 60;

    private static int previous;
    private static int showTicks;

    private QuickSlots() {
    }

    public static boolean active() {
        return GridInventoryScreen.enabled;
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        if (player == null || !active()) {
            return;
        }
        PlayerInventory inventory = player.getInventory();
        if (inventory.selectedSlot >= Slots.QUICK_COUNT) {
            // scroll wheel or keys 4..9: wrap around the quick slots / ignore
            if (previous == Slots.QUICK_COUNT - 1) {
                inventory.selectedSlot = 0;
            } else if (previous == 0) {
                inventory.selectedSlot = Slots.QUICK_COUNT - 1;
            } else {
                inventory.selectedSlot = previous;
            }
        }
        if (inventory.selectedSlot != previous) {
            previous = inventory.selectedSlot;
            showTicks = SHOW_TICKS;
        }
        if (showTicks > 0) {
            showTicks--;
        }
        // vanilla opens its own inventory screen in some paths: always use the grid one
        if (client.currentScreen != null
                && client.currentScreen.getClass() == net.minecraft.client.gui.screen.ingame.InventoryScreen.class) {
            client.setScreen(new GridInventoryScreen(player));
        }
    }

    /** A strip with the three quick slots, drawn above the bottom edge for a moment after switching. */
    public static void render(DrawContext context, float tickDelta) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null || !active() || showTicks <= 0 || client.options.hudHidden || client.currentScreen != null) {
            return;
        }
        int cell = 26;
        int gap = 3;
        int total = Slots.QUICK_COUNT * cell + (Slots.QUICK_COUNT - 1) * gap;
        int x0 = (context.getScaledWindowWidth() - total) / 2;
        int y0 = context.getScaledWindowHeight() - cell - 18;
        float fade = MathHelper.clamp(showTicks / 10.0F, 0.0F, 1.0F);
        int alpha = (int) (fade * 255) << 24;
        PlayerInventory inventory = player.getInventory();
        for (int i = 0; i < Slots.QUICK_COUNT; i++) {
            int x = x0 + i * (cell + gap);
            boolean selected = i == inventory.selectedSlot;
            context.fill(x, y0, x + cell, y0 + cell, ((int) (fade * (selected ? 210 : 150)) << 24) | 0x1E1E1E);
            if (selected) {
                context.drawBorder(x, y0, cell, cell, alpha | 0xE8E8E8);
            }
            context.drawText(client.textRenderer, String.valueOf(i + 1), x + 3, y0 + 3, alpha | 0x9A9A9A, false);
            ItemStack stack = inventory.getStack(i);
            if (!stack.isEmpty() && fade > 0.3F) {
                context.drawItem(stack, x + (cell - 16) / 2, y0 + (cell - 16) / 2);
            }
        }
        ItemStack held = inventory.getStack(inventory.selectedSlot);
        if (!held.isEmpty()) {
            String name = held.getName().getString();
            context.drawCenteredTextWithShadow(client.textRenderer, name, context.getScaledWindowWidth() / 2,
                    y0 - 12, alpha | 0xFFFFFF);
        }
    }

    // ------------------------------------------------------------ the inventory key: I instead of E

    /** Once, on the first start: the inventory key goes to I, but only if it still has the vanilla key (E). */
    public static void migrateInventoryKey(MinecraftClient client) {
        try {
            Path marker = CustomImages.folder().resolve("controls_inventory.flag");
            if (Files.exists(marker)) {
                return;
            }
            if (client.options.inventoryKey.isDefault()) {
                client.options.inventoryKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_I));
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "1");
        } catch (IOException | RuntimeException e) {
            // not fatal: the key can be changed in the controls screen
        }
    }
}
