package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.math.MathHelper;

/** Hold the right mouse button with a weapon in the hand: the view smoothly zooms in a little (no sights). */
public final class AimZoom {
    /** Field of view is multiplied by this at full zoom (0.80 = 20% closer). */
    public static final float FOV_FACTOR = 0.80F;

    private static float amount;
    private static float prevAmount;

    private AimZoom() {
    }

    public static void tick(MinecraftClient client) {
        prevAmount = amount;
        ClientPlayerEntity player = client.player;
        boolean aiming = false;
        if (player != null && client.currentScreen == null && client.mouse.isCursorLocked() && !player.isSpectator()) {
            ItemStack stack = player.getMainHandStack();
            boolean weapon = stack.getItem() instanceof GunItem;
            aiming = weapon && client.options.useKey.isPressed();
        }
        amount += ((aiming ? 1.0F : 0.0F) - amount) * 0.30F;
    }

    /** 0 = not aiming, 1 = fully aiming (smoothed). */
    public static float amount(float tickDelta) {
        return MathHelper.lerp(tickDelta, prevAmount, amount);
    }

    /** Multiplier for the field of view. */
    public static float fovMultiplier(float tickDelta) {
        float t = MathHelper.lerp(tickDelta, prevAmount, amount);
        float eased = t * t * (3.0F - 2.0F * t);
        return MathHelper.lerp(eased, 1.0F, FOV_FACTOR);
    }
}
