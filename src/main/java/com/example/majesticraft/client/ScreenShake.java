package com.example.majesticraft.client;

import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;

/**
 * Camera shake on every shot, as in GTA: a shot adds "trauma", the shake grows with its square and fades out
 * smoothly; the automatic rifle stacks its small shots into a continuous tremble. Smooth sine noise, no jumps.
 */
public final class ScreenShake {
    /** Overall strength (degrees at full trauma). Lower it if the shake is too much. */
    public static float strength = 1.0F;

    private static final float DECAY_PER_SECOND = 2.0F;
    private static float trauma;
    private static long last;

    private ScreenShake() {
    }

    private static void update() {
        long now = Util.getMeasuringTimeMs();
        float dt = Math.min(0.1F, Math.max(0.0F, (now - last) / 1000.0F));
        last = now;
        trauma = Math.max(0.0F, trauma - dt * DECAY_PER_SECOND);
    }

    public static void add(float amount) {
        update();
        trauma = MathHelper.clamp(trauma + amount, 0.0F, 1.0F);
    }

    /** {yaw, pitch} offsets in degrees for this frame, or null when the screen is still. */
    public static float[] offsets() {
        update();
        if (trauma < 0.002F) {
            return null;
        }
        float t = Util.getMeasuringTimeMs() / 1000.0F;
        float s = trauma * trauma * 2.2F * strength;
        float yaw = (MathHelper.sin(t * 23.0F) + 0.5F * MathHelper.sin(t * 51.0F + 1.7F)) / 1.5F;
        float pitch = (MathHelper.sin(t * 29.0F + 2.1F) + 0.5F * MathHelper.sin(t * 61.0F + 0.4F)) / 1.5F;
        return new float[]{yaw * s, pitch * s};
    }
}
