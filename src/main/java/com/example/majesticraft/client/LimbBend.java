package com.example.majesticraft.client;

import net.minecraft.util.math.MathHelper;

/**
 * Knee and elbow bending for the player (the model is bent in the middle of the limb by Bendy-lib, through
 * PlayerAnimator, so the skin stays on the model exactly as in vanilla). This class only computes how much each joint
 * is bent, in radians, always positive: 0 = straight, about 1.57 = a right angle. It has no game dependencies except
 * {@link MathHelper}, and it shares the gait classes (walk / jog / sprint) with {@link LocomotionAnimator}.
 *
 * <p>Real gait: during the swing phase of a step the knee folds (the heel comes up under the body), at heel strike
 * the leg is almost straight, in the stance a little flexed; the faster the gait the deeper the fold. The elbows are
 * slightly bent at rest, about a right angle when running, and fold a bit more while the arm swings forward.
 */
public final class LimbBend {
    public static final int R_KNEE = 0;
    public static final int L_KNEE = 1;
    public static final int R_ELBOW = 2;
    public static final int L_ELBOW = 3;

    private static final float MAX = 1.95F;

    private LimbBend() {
    }

    private static float smoothstep(float a, float b, float x) {
        float t = MathHelper.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Smooth positive part: 0 below zero, rises like x^1.5 (no kink at zero). */
    private static float pos(float x) {
        float q = Math.max(0.0F, x);
        return q * (float) Math.sqrt(q);
    }

    /**
     * @param b  output of {@link LocomotionAnimator#blends}: fall, rise, climb, tread, swim, land, lead, climbPhase, waterPhase
     * @param out receives right knee, left knee, right elbow, left elbow
     */
    public static void solve(float limbAngle, float limbDistance, boolean sneaking, boolean crawling, boolean sitting,
                             float sprintW, float[] b, float time, float[] out) {
        float fall = b[0];
        float rise = b[1];
        float climb = b[2];
        float tread = b[3];
        float swim = b[4];
        float land = b[5];
        boolean rightLeads = b[6] > 0.0F;
        float d = limbDistance;

        float jogW = smoothstep(0.30F, 0.60F, d) * (1.0F - sprintW);
        float walkW = 1.0F - sprintW - jogW;
        float runW = MathHelper.clamp(sprintW + 0.6F * jogW, 0.0F, 1.0F);

        float kneeR;
        float kneeL;
        float elbR;
        float elbL;

        // ---- standing, then walking / jogging / sprinting on top of it ----
        float standKnee = 0.04F + 0.015F * MathHelper.sin(time * 0.05F);
        float standElbow = 0.14F;
        float ramp = smoothstep(0.0F, 0.20F, d);

        float phase = limbAngle * 0.6662F;
        float s = MathHelper.sin(phase);              // > 0: the right leg swings forward, < 0: the left one
        float kBase = walkW * 0.06F + jogW * 0.18F + sprintW * 0.28F;
        float kSwing = walkW * 0.55F + jogW * 1.10F + sprintW * 1.65F;
        float eBase = walkW * 0.14F + jogW * 1.10F + sprintW * 1.35F;
        float eSwing = jogW * 0.15F + sprintW * 0.30F;
        float fwdR = 0.5F + 0.5F * MathHelper.cos(phase);   // the right arm is forward when the right leg is back

        kneeR = MathHelper.lerp(ramp, standKnee, kBase + kSwing * pos(s));
        kneeL = MathHelper.lerp(ramp, standKnee, kBase + kSwing * pos(-s));
        elbR = MathHelper.lerp(ramp, standElbow, eBase + eSwing * fwdR);
        elbL = MathHelper.lerp(ramp, standElbow, eBase + eSwing * (1.0F - fwdR));

        if (sneaking) {
            kneeR = 0.50F;
            kneeL = 0.50F;
            elbR = 0.18F;
            elbL = 0.18F;
        }

        float other = Math.max(Math.max(fall, rise), Math.max(Math.max(climb, tread), swim));
        float gait = 1.0F - MathHelper.clamp(other * 1.5F, 0.0F, 1.0F);
        // the other states take over from the gait with their own weights (same rule as the pose layer)
        if (gait < 1.0F) {
            kneeR = MathHelper.lerp(1.0F - gait, kneeR, 0.10F);
            kneeL = MathHelper.lerp(1.0F - gait, kneeL, 0.10F);
        }

        // ---- jump: the leading knee is pulled up, the trailing heel goes back ----
        if (rise > 0.01F && !crawling) {
            float lead = 0.80F + 0.30F * runW;
            float trail = 0.45F + 0.55F * runW;
            kneeR = MathHelper.lerp(rise, kneeR, rightLeads ? lead : trail);
            kneeL = MathHelper.lerp(rise, kneeL, rightLeads ? trail : lead);
            float arm = 0.35F + 0.75F * runW;
            elbR = MathHelper.lerp(rise, elbR, arm);
            elbL = MathHelper.lerp(rise, elbL, arm);
        }

        // ---- fall: legs prepare for the landing, arms spread ----
        if (fall > 0.01F && !crawling) {
            kneeR = MathHelper.lerp(fall, kneeR, 0.32F + 0.06F * MathHelper.sin(time * 0.7F));
            kneeL = MathHelper.lerp(fall, kneeL, 0.32F - 0.06F * MathHelper.sin(time * 0.7F));
            elbR = MathHelper.lerp(fall, elbR, 0.30F);
            elbL = MathHelper.lerp(fall, elbL, 0.30F);
        }

        // ---- ladder: the knees come up alternately, the elbows pull the body ----
        if (climb > 0.01F) {
            float cp = b[7];
            kneeR = MathHelper.lerp(climb, kneeR, 0.35F + 0.65F * pos(MathHelper.sin(cp + MathHelper.PI)));
            kneeL = MathHelper.lerp(climb, kneeL, 0.35F + 0.65F * pos(MathHelper.sin(cp)));
            elbR = MathHelper.lerp(climb, elbR, 0.55F + 0.30F * MathHelper.sin(cp));
            elbL = MathHelper.lerp(climb, elbL, 0.55F + 0.30F * MathHelper.sin(cp + MathHelper.PI));
        }

        // ---- treading water: the legs pedal ----
        if (tread > 0.01F) {
            float w = b[8];
            kneeR = MathHelper.lerp(tread, kneeR, 0.65F + 0.45F * MathHelper.sin(w * 1.3F));
            kneeL = MathHelper.lerp(tread, kneeL, 0.65F + 0.45F * MathHelper.sin(w * 1.3F + MathHelper.PI));
            elbR = MathHelper.lerp(tread, elbR, 0.60F);
            elbL = MathHelper.lerp(tread, elbL, 0.60F);
        }

        // ---- crawl stroke ----
        if (swim > 0.01F) {
            float w = b[8];
            kneeR = MathHelper.lerp(swim, kneeR, 0.18F + 0.12F * MathHelper.sin(w * 2.0F));
            kneeL = MathHelper.lerp(swim, kneeL, 0.18F + 0.12F * MathHelper.sin(w * 2.0F + MathHelper.PI));
            elbR = MathHelper.lerp(swim, elbR, 0.35F);
            elbL = MathHelper.lerp(swim, elbL, 0.35F);
        }

        // ---- landing: the knees absorb the impact ----
        if (land > 0.01F && !crawling) {
            kneeR = MathHelper.lerp(land, kneeR, 1.10F);
            kneeL = MathHelper.lerp(land, kneeL, 1.10F);
            elbR = MathHelper.lerp(land, elbR, 0.45F);
            elbL = MathHelper.lerp(land, elbL, 0.45F);
        }

        // ---- sitting (boat, minecart, horse) ----
        if (sitting) {
            kneeR = 1.20F;
            kneeL = 1.20F;
        }

        out[R_KNEE] = MathHelper.clamp(kneeR, 0.0F, MAX);
        out[L_KNEE] = MathHelper.clamp(kneeL, 0.0F, MAX);
        out[R_ELBOW] = MathHelper.clamp(elbR, 0.0F, MAX);
        out[L_ELBOW] = MathHelper.clamp(elbL, 0.0F, MAX);
    }
}
