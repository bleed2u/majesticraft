package com.example.majesticraft.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.entity.EntityPose;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.util.math.MathHelper;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Body animation layer for every player, GTA V style: three gaits (walk, jog, sprint) with an asymmetric stride,
 * shoulders turning against the hips, hip sway, a drop on every step, a jump with a leading leg, a landing that
 * absorbs the impact, plus fall, treading water, swimming and ladder climbing. Everything is blended with weights that change a
 * little every tick, so there are no sudden pose changes. Runs before the weapon poses, which may override the arms.
 */
public final class LocomotionAnimator {
    private static final float RAD = MathHelper.RADIANS_PER_DEGREE;

    private static final class S {
        float fall, prevFall;
        float rise, prevRise;
        float climb, prevClimb;
        float tread, prevTread;
        float swim, prevSwim;
        float land, prevLand;       // landing impact, 0..1, decays by itself
        float kick, prevKick;       // push-off impulse after a jump, 0..1, decays by itself
        float minVy;                // fastest fall speed of the current flight (negative)
        boolean wasAir;
        int lead = 1;               // which leg leads in the air: +1 right, -1 left (alternates every jump)
        double climbPhase, prevClimbPhase;
        double waterPhase, prevWaterPhase;
    }

    private static final double WRAP = Math.PI * 2.0 * 500.0;
    private static final Map<PlayerEntity, S> STATES = new WeakHashMap<>();

    private LocomotionAnimator() {
    }

    // ------------------------------------------------------------ state

    public static void tick(MinecraftClient client) {
        if (client.world == null) {
            STATES.clear();
            return;
        }
        if (client.isPaused()) {
            return;
        }
        for (PlayerEntity player : client.world.getPlayers()) {
            S s = STATES.computeIfAbsent(player, p -> new S());
            double vy = player.getY() - player.prevY;
            double dx = player.getX() - player.prevX;
            double dz = player.getZ() - player.prevZ;
            float horizontal = (float) Math.sqrt(dx * dx + dz * dz);

            boolean water = player.isTouchingWater();
            boolean swimming = player.isSwimming();
            boolean climbing = player.isClimbing() && (!player.isOnGround() || Math.abs(vy) > 0.02);
            boolean flying = player.getAbilities().flying || player.isFallFlying();
            boolean airborne = !player.isOnGround() && !water && !climbing && !flying && !player.hasVehicle();

            float fallTarget = airborne ? MathHelper.clamp((float) (-vy - 0.35) / 0.30F, 0.0F, 1.0F) : 0.0F;
            float riseTarget = airborne ? MathHelper.clamp((float) vy / 0.35F, 0.0F, 1.0F) : 0.0F;
            float climbTarget = climbing ? 1.0F : 0.0F;
            float treadTarget = water && !swimming && !player.isOnGround() && !climbing ? 1.0F : 0.0F;
            float swimTarget = swimming ? 1.0F : 0.0F;

            // landing impact from the fastest fall speed of the flight, push-off impulse on take-off
            boolean ground = player.isOnGround();
            float impact = 0.0F;
            if (airborne) {
                s.minVy = Math.min(s.minVy, (float) vy);
            }
            if (s.wasAir && ground && !water && !climbing) {
                impact = MathHelper.clamp((-s.minVy - 0.25F) / 0.55F, 0.0F, 1.0F);
            }
            if (airborne && !s.wasAir && vy > 0.05) {
                s.lead = -s.lead;
                s.kick = 1.0F;
            }
            if (ground) {
                s.minVy = 0.0F;
            }
            s.wasAir = airborne;
            s.prevLand = s.land;
            s.prevKick = s.kick;
            s.land = Math.max(s.land * 0.78F, impact);
            s.kick *= 0.72F;

            s.prevFall = s.fall;
            s.prevRise = s.rise;
            s.prevClimb = s.climb;
            s.prevTread = s.tread;
            s.prevSwim = s.swim;
            s.fall += (fallTarget - s.fall) * 0.30F;
            s.rise += (riseTarget - s.rise) * 0.35F;
            s.climb += (climbTarget - s.climb) * 0.35F;
            s.tread += (treadTarget - s.tread) * 0.25F;
            s.swim += (swimTarget - s.swim) * 0.25F;

            s.prevClimbPhase = s.climbPhase;
            s.prevWaterPhase = s.waterPhase;
            if (climbing) {
                s.climbPhase += vy * 5.0;          // one full stride every ~1.25 blocks, backwards when going down
            }
            s.waterPhase += 0.16 + horizontal * 2.2;
            if (Math.abs(s.climbPhase) > WRAP) {
                s.climbPhase %= WRAP;
                s.prevClimbPhase = s.climbPhase;
            }
            if (s.waterPhase > WRAP) {
                s.waterPhase -= WRAP;
                s.prevWaterPhase -= WRAP;
            }
        }
    }

    /** 0..1: how hard the player has just landed (decays in about 8 ticks). Used by the weapon poses. */
    public static float landShock(PlayerEntity player, float td) {
        S s = STATES.get(player);
        return s == null ? 0.0F : MathHelper.lerp(td, s.prevLand, s.land);
    }

    /** 0..1: push-off impulse right after a jump (decays in about 5 ticks). Used by the weapon poses. */
    public static float jumpKick(PlayerEntity player, float td) {
        S s = STATES.get(player);
        return s == null ? 0.0F : MathHelper.lerp(td, s.prevKick, s.kick);
    }

    /**
     * Smoothed state of this layer for {@link LimbBend}. Fills {@code out} with:
     * fall, rise, climb, tread, swim, land, lead leg (+1 right / -1 left), climb phase, water phase.
     */
    public static void blends(PlayerEntity player, float td, float[] out) {
        S s = STATES.get(player);
        if (s == null) {
            java.util.Arrays.fill(out, 0, 9, 0.0F);
            out[6] = 1.0F;
            return;
        }
        out[0] = MathHelper.lerp(td, s.prevFall, s.fall);
        out[1] = MathHelper.lerp(td, s.prevRise, s.rise);
        out[2] = MathHelper.lerp(td, s.prevClimb, s.climb);
        out[3] = MathHelper.lerp(td, s.prevTread, s.tread);
        out[4] = MathHelper.lerp(td, s.prevSwim, s.swim);
        out[5] = MathHelper.lerp(td, s.prevLand, s.land);
        out[6] = s.lead;
        out[7] = lerpPhase(s.prevClimbPhase, s.climbPhase, td);
        out[8] = lerpPhase(s.prevWaterPhase, s.waterPhase, td);
    }

    private static float smoothstep(float a, float b, float x) {
        float t = MathHelper.clamp((x - a) / (b - a), 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    // ------------------------------------------------------------ pose

    private static float lerpPhase(double prev, double cur, float td) {
        return (float) (prev + (cur - prev) * td);
    }

    private static void toward(ModelPart part, float pitch, float roll, float weight) {
        part.pitch = MathHelper.lerp(weight, part.pitch, pitch);
        part.roll = MathHelper.lerp(weight, part.roll, roll);
    }

    /**
     * @param rightArmFactor how much the walk swing may touch this arm: 1 empty hand, 0.5 holding an item, 0 for poses
     *                       that own the arm (bow, shield, crossbow, ...)
     */
    public static void apply(PlayerEntity player, ModelPart head, ModelPart body, ModelPart rightArm, ModelPart leftArm,
                             ModelPart rightLeg, ModelPart leftLeg, float rightArmFactor, float leftArmFactor,
                             float limbAngle, float limbDistance, float td, boolean sneaking) {
        S s = STATES.get(player);
        if (s == null || player.hasVehicle() || player.isFallFlying() || player.isSleeping()) {
            return;
        }
        float fall = MathHelper.lerp(td, s.prevFall, s.fall);
        float rise = MathHelper.lerp(td, s.prevRise, s.rise);
        float climb = MathHelper.lerp(td, s.prevClimb, s.climb);
        float tread = MathHelper.lerp(td, s.prevTread, s.tread);
        float swim = MathHelper.lerp(td, s.prevSwim, s.swim);
        boolean crawling = player.getPose() == EntityPose.SWIMMING;
        boolean rArm = rightArmFactor > 0.0F;
        boolean lArm = leftArmFactor > 0.0F;
        float time = player.age + td;

        float land = MathHelper.lerp(td, s.prevLand, s.land);
        float d = limbDistance;

        // gait classes from the real speed (works for every player, not only for the local one):
        // walk (relaxed), jog (limbDistance ~0.75), sprint (the flag, smoothed)
        float sprintW = WeaponAnimations.sprintBlend(player, td);
        float jogW = smoothstep(0.30F, 0.60F, d) * (1.0F - sprintW);
        float walkW = 1.0F - sprintW - jogW;
        float runW = MathHelper.clamp(sprintW + 0.6F * jogW, 0.0F, 1.0F);

        float lean = 0.0F;      // forward lean of the torso added by this layer (radians)
        float sink = 0.0F;      // how far the upper body drops (model pixels)
        float headKeep = 0.0F;  // how much of the lean the head cancels, so the eyes stay on the horizon

        // ---- walk / jog / sprint: own cycle, asymmetric like a real stride ----
        float other = Math.max(Math.max(fall, rise), Math.max(Math.max(climb, tread), swim));
        float gait = 1.0F - MathHelper.clamp(other * 1.5F, 0.0F, 1.0F);
        if (!sneaking && !crawling && d > 0.001F && gait > 0.01F) {
            float legA = walkW * 0.40F + jogW * 0.80F + sprintW * 1.15F;     // swing of the legs (radians)
            float armA = walkW * 0.28F + jogW * 0.62F + sprintW * 1.00F;     // swing of the arms
            float legK = walkW * 0.10F + jogW * 0.30F + sprintW * 0.45F;     // the leg goes back further than forward
            float armK = walkW * 0.00F + jogW * 0.25F + sprintW * 0.50F;     // the arm goes forward further than back
            float leanA = walkW * 0.03F + jogW * 0.12F + sprintW * 0.30F;
            float twistA = walkW * 0.06F + jogW * 0.10F + sprintW * 0.16F;   // shoulders turn against the hips
            float bobA = walkW * 0.25F + jogW * 0.55F + sprintW * 0.85F;     // body drops on every step (px)
            float rollA = walkW * 0.02F + jogW * 0.03F + sprintW * 0.05F;    // hips sway sideways
            float ramp0 = smoothstep(0.0F, 0.20F, d);                          // builds up smoothly from standing
            float ramp = ramp0 * gait;

            float phase = limbAngle * 0.6662F;
            float v = MathHelper.cos(phase);
            float asym = v * v - 0.5F;                                         // zero-mean even term: makes the stride asymmetric

            float vanillaRightLeg = v * 1.4F * d;
            float vanillaLeftLeg = -v * 1.4F * d;
            float vanillaRightArm = -v * d;
            float vanillaLeftArm = v * d;

            float rl = legA * (v + legK * asym);
            float ll = legA * (-v + legK * asym);
            float ra = -armA * (v + armK * asym);
            float la = -armA * (-v + armK * asym);

            rightLeg.pitch += gait * (rl * ramp0 - vanillaRightLeg);
            leftLeg.pitch += gait * (ll * ramp0 - vanillaLeftLeg);
            if (rArm) {
                rightArm.pitch += rightArmFactor * gait * (ra * ramp0 - vanillaRightArm);
            }
            if (lArm) {
                leftArm.pitch += leftArmFactor * gait * (la * ramp0 - vanillaLeftArm);
            }

            // shoulders counter-rotate against the hips (right shoulder forward while the right arm is forward)
            float twist = -twistA * ramp * v;
            body.yaw += twist;
            float c = MathHelper.cos(twist);
            float sn = MathHelper.sin(twist);
            rightArm.pivotZ += sn * 5.0F;
            rightArm.pivotX += (1.0F - c) * 5.0F;
            leftArm.pivotZ -= sn * 5.0F;
            leftArm.pivotX -= (1.0F - c) * 5.0F;
            if (rArm) {
                rightArm.yaw += twist * rightArmFactor;
            }
            if (lArm) {
                leftArm.yaw += twist * leftArmFactor;
            }

            // hips sway towards the standing leg, the head stays level
            float sway = rollA * ramp * MathHelper.sin(phase);
            body.roll += sway;
            head.roll -= sway * 0.8F;

            lean += leanA * ramp;
            headKeep += 0.7F * leanA * ramp;
            sink += bobA * ramp * 0.5F * (1.0F + MathHelper.cos(2.0F * phase));
        }

        // ---- standing: slow breathing and a tiny shift of weight ----
        if (!sneaking && !crawling && gait > 0.01F) {
            float idle = (1.0F - smoothstep(0.0F, 0.12F, d)) * gait;
            if (idle > 0.001F) {
                lean += 0.012F * idle * MathHelper.sin(time * 0.09F);
                body.roll += 0.015F * idle * MathHelper.sin(time * 0.05F);
                head.roll -= 0.012F * idle * MathHelper.sin(time * 0.05F);
            }
        }

        // ---- jump (rising): one leg drives forward, the other trails; the opposite arm swings forward ----
        if (rise > 0.01F && !crawling) {
            float legLead = -0.35F - 0.65F * runW;
            float legTrail = 0.15F + 0.55F * runW;
            float armFwd = -0.55F - 0.70F * runW;
            float armBack = 0.25F + 0.45F * runW;
            boolean rightLeads = s.lead > 0;
            if (rArm) {
                toward(rightArm, rightLeads ? armBack : armFwd, 0.12F + 0.25F * runW, rise);
            }
            if (lArm) {
                toward(leftArm, rightLeads ? armFwd : armBack, -0.12F - 0.25F * runW, rise);
            }
            toward(rightLeg, rightLeads ? legLead : legTrail, 0.05F, rise);
            toward(leftLeg, rightLeads ? legTrail : legLead, -0.05F, rise);
            lean += 0.10F * runW * rise;
        }

        // ---- landing: the whole body absorbs the impact (knees cannot bend, so the torso folds forward and drops) ----
        if (land > 0.01F && !crawling) {
            lean += 0.50F * land;
            headKeep += 0.45F * land;
            sink += 3.0F * land;
            toward(rightLeg, -0.60F, 0.10F, land);
            toward(leftLeg, -0.30F, -0.10F, land);
            if (rArm) {
                toward(rightArm, -0.55F, 0.45F, land);
            }
            if (lArm) {
                toward(leftArm, -0.55F, -0.45F, land);
            }
        }

        // ---- fall: arms out and up, legs apart and slightly bent forward/back ----
        if (fall > 0.01F && !crawling) {
            float flutter = 0.12F * MathHelper.sin(time * 0.9F);
            if (rArm) {
                toward(rightArm, -0.25F + flutter, 1.30F + flutter, fall);
            }
            if (lArm) {
                toward(leftArm, -0.25F - flutter, -1.30F - flutter, fall);
            }
            toward(rightLeg, 0.18F + 0.05F * flutter, 0.14F, fall);
            toward(leftLeg, -0.12F - 0.05F * flutter, -0.14F, fall);
        }

        // ---- ladder / vines / scaffolding: reach up with alternating hands, step with alternating feet ----
        if (climb > 0.01F && !crawling) {
            float p = lerpPhase(s.prevClimbPhase, s.climbPhase, td);
            if (rArm) {
                toward(rightArm, -2.55F + 0.55F * MathHelper.sin(p), 0.12F, climb);
            }
            if (lArm) {
                toward(leftArm, -2.55F + 0.55F * MathHelper.sin(p + MathHelper.PI), -0.12F, climb);
            }
            toward(rightLeg, -0.45F + 0.45F * MathHelper.sin(p + MathHelper.PI), 0.05F, climb);
            toward(leftLeg, -0.45F + 0.45F * MathHelper.sin(p), -0.05F, climb);
            body.pitch += 0.08F * climb;
        }

        // ---- treading water: scull with the arms, bicycle with the legs ----
        if (tread > 0.01F && !crawling) {
            float w = lerpPhase(s.prevWaterPhase, s.waterPhase, td);
            if (rArm) {
                toward(rightArm, -0.65F + 0.35F * MathHelper.sin(w), 0.85F + 0.25F * MathHelper.sin(w + 1.57F), tread);
            }
            if (lArm) {
                toward(leftArm, -0.65F + 0.35F * MathHelper.sin(w + MathHelper.PI),
                        -0.85F - 0.25F * MathHelper.sin(w + MathHelper.PI + 1.57F), tread);
            }
            toward(rightLeg, 0.60F * MathHelper.sin(w * 1.3F), 0.06F, tread);
            toward(leftLeg, 0.60F * MathHelper.sin(w * 1.3F + MathHelper.PI), -0.06F, tread);
        }

        // ---- swimming (crawl stroke): smooth flutter kick; the arm stroke is vanilla's ----
        if (swim > 0.01F) {
            float w = lerpPhase(s.prevWaterPhase, s.waterPhase, td);
            rightLeg.pitch = MathHelper.lerp(swim, rightLeg.pitch, 0.50F * MathHelper.sin(w * 2.0F));
            leftLeg.pitch = MathHelper.lerp(swim, leftLeg.pitch, 0.50F * MathHelper.sin(w * 2.0F + MathHelper.PI));
            rightLeg.roll = MathHelper.lerp(swim, rightLeg.roll, 0.04F);
            leftLeg.roll = MathHelper.lerp(swim, leftLeg.roll, -0.04F);
        }

        // ---- finish: lean the torso, keep the hips attached to it, drop the upper body, keep the eyes level ----
        lean = MathHelper.clamp(lean, -0.2F, 0.75F);
        if (Math.abs(lean) > 0.0001F || sink > 0.0001F) {
            body.pitch += lean;
            head.pitch -= headKeep;
            float hips = MathHelper.sin(lean) * 10.0F;
            rightLeg.pivotZ += hips;
            leftLeg.pivotZ += hips;
            sink += 12.0F * (1.0F - MathHelper.cos(lean));
            head.pivotY += sink;
            body.pivotY += sink;
            rightArm.pivotY += sink;
            leftArm.pivotY += sink;
        }
    }
}
