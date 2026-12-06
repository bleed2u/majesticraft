package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.model.ModelPart;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.sound.SoundCategory;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Client-side animation state and third-person arm poses for the guns and the whistle.
 * The first-person side lives in {@link FirstPersonWeaponRenderer} and reads the timings from here.
 * All times are in ticks.
 */
public final class WeaponAnimations {
    private static final int NEVER = -100000;

    static final int REVOLVER_DRAW_TICKS = 14;
    static final int RIFLE_DRAW_TICKS = 18;
    static final int HOLSTER_TICKS = 12;
    public static final int WHISTLE_TICKS = 64;

    /** Set while PlayerEntityRenderer draws a first-person arm: the third-person pose must not touch the model then. */
    static boolean suppressPose;

    private static final class State {
        boolean gun;
        boolean gunAuto;
        boolean swinging;
        int swingTicks;
        int drawStart = NEVER;
        int sheatheStart = NEVER;
        int sheatheKind;          // 1 revolver, 2 rifle: what was just put away
        int shotAt = NEVER;
        float shotStrength;
        int whistleStart = NEVER;
        float sprint, prevSprint; // 0..1, smoothed
        float move, prevMove;     // 0..1, smoothed
        double bob, prevBob;      // walking phase in radians, grows with the distance walked (never jumps)
    }

    private static final double BOB_WRAP = Math.PI * 2.0 * 500.0;

    private static final Map<PlayerEntity, State> STATES = new WeakHashMap<>();
    private static float pendingPitch;
    private static float pendingYaw;

    // ---- gun draw: where the hand goes first (radians) ----
    // revolver: hand reaches across the chest, into the jacket
    private static final float REV_HIDE_PITCH = -60.0F * MathHelper.RADIANS_PER_DEGREE;
    private static final float REV_HIDE_YAW = -55.0F * MathHelper.RADIANS_PER_DEGREE;   // times mirror
    private static final float REV_HIDE_ROLL = 0.0F;
    // rifle: hand reaches up and back over the shoulder
    private static final float RIF_HIDE_PITCH = 145.0F * MathHelper.RADIANS_PER_DEGREE;
    private static final float RIF_HIDE_YAW = 0.0F;
    private static final float RIF_HIDE_ROLL = -10.0F * MathHelper.RADIANS_PER_DEGREE;  // times mirror

    // ---- gun reload (third person). Columns: main arm lower, main arm inward, off arm lower, off arm inward (radians) ----
    private static final float[] RELOAD_TIMES = {0, 0.15F, 0.35F, 0.55F, 0.75F, 0.9F, 1};
    private static final float[][] RIFLE_RELOAD = {
            {0, 0, 0, 0},
            {0.45F, 0.10F, 0.55F, 0.25F},
            {0.50F, 0.12F, 0.95F, 0.35F},
            {0.50F, 0.12F, 0.95F, 0.10F},
            {0.40F, 0.10F, 0.55F, 0.25F},
            {0.10F, 0.02F, 0.20F, 0.05F},
            {0, 0, 0, 0}};
    private static final float[][] REVOLVER_RELOAD = {
            {0, 0, 0, 0},
            {0.30F, 0.20F, 0.50F, 0.30F},
            {0.45F, 0.35F, 0.70F, 0.40F},
            {0.45F, 0.35F, 0.70F, 0.40F},
            {0.35F, 0.25F, 0.50F, 0.30F},
            {0.10F, 0.05F, 0.15F, 0.05F},
            {0, 0, 0, 0}};

    private WeaponAnimations() {
    }

    // ------------------------------------------------------------ state

    public static void tick(MinecraftClient client) {
        if (client.world == null || client.player == null) {
            STATES.clear();
            pendingPitch = 0;
            pendingYaw = 0;
            return;
        }
        if (client.isPaused()) {
            return;
        }
        for (PlayerEntity player : client.world.getPlayers()) {
            State state = STATES.computeIfAbsent(player, p -> new State());
            ItemStack main = player.getMainHandStack();
            boolean gun = main.getItem() instanceof GunItem;
            boolean auto = gun && ((GunItem) main.getItem()).isAutomatic();

            if (gun && (!state.gun || auto != state.gunAuto)) {
                state.drawStart = player.age;
                state.sheatheStart = NEVER;
                play(client, player, MajesticraftMod.GUN_DRAW, 0.45F, auto ? 0.6F : 0.8F);
            } else if (!gun && state.gun) {
                state.sheatheStart = player.age;
                state.sheatheKind = state.gunAuto ? 2 : 1;
            }
            state.gun = gun;
            state.gunAuto = auto;

            state.swinging = player.handSwinging;
            state.swingTicks = player.handSwingTicks;

            // Smoothed movement, for the low-ready pose and the weapon sway.
            // The sway phase is accumulated from the distance walked. (It used to be "age * frequency", and because
            // the frequency changes when sprinting starts, the phase jumped by tens of radians per tick: the arms
            // shook like in convulsions.)
            double dx = player.getX() - player.prevX;
            double dz = player.getZ() - player.prevZ;
            float speed = (float) Math.sqrt(dx * dx + dz * dz);
            boolean ground = player.isOnGround();
            float moving = MathHelper.clamp(speed / 0.10F, 0.0F, 1.0F) * (ground ? 1.0F : 0.25F);
            float sprintTarget = player.isSprinting() && moving > 0.4F ? 1.0F : 0.0F;
            state.prevSprint = state.sprint;
            state.prevMove = state.move;
            state.sprint += (sprintTarget - state.sprint) * 0.18F;
            state.move += (moving - state.move) * 0.18F;
            state.prevBob = state.bob;
            if (ground) {
                state.bob += speed * (player.isSprinting() ? 2.3F : 2.1F);
            }
            if (state.bob > BOB_WRAP) {
                state.bob -= BOB_WRAP;
                state.prevBob -= BOB_WRAP;
            }
        }

        // Recoil: kick the camera up over a few ticks instead of all at once.
        float pitch = pendingPitch * 0.5F;
        float yaw = pendingYaw * 0.5F;
        pendingPitch -= pitch;
        pendingYaw -= yaw;
        if (Math.abs(pitch) > 0.001F || Math.abs(yaw) > 0.001F) {
            client.player.setPitch(MathHelper.clamp(client.player.getPitch() - pitch, -90.0F, 90.0F));
            client.player.setYaw(client.player.getYaw() + yaw);
            CameraController.kick(pitch, yaw);
        }
    }

    private static void play(MinecraftClient client, PlayerEntity player, net.minecraft.sound.SoundEvent sound,
                             float volume, float pitch) {
        client.world.playSound(player.getX(), player.getY() + 1.2, player.getZ(), sound,
                SoundCategory.PLAYERS, volume, pitch, false);
    }

    public static void onShot(LivingEntity user, GunItem gun) {
        if (!(user instanceof PlayerEntity player)) {
            return;
        }
        State state = STATES.computeIfAbsent(player, p -> new State());
        state.shotAt = player.age;
        state.shotStrength = gun.isAutomatic() ? 0.55F : 1.0F;
        if (player == MinecraftClient.getInstance().player) {
            ScreenShake.add(gun.isAutomatic() ? 0.22F : 0.8F);
            pendingPitch += gun.getRecoil();
            pendingYaw += (player.getRandom().nextFloat() - 0.5F) * gun.getRecoil() * 0.7F;
        }
    }

    /** Called when the server says a player whistled (any player in range, including the local one). */
    public static void onWhistle(int entityId) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.world != null && client.world.getEntityById(entityId) instanceof PlayerEntity player) {
            STATES.computeIfAbsent(player, p -> new State()).whistleStart = player.age;
        }
    }

    // ------------------------------------------------------------ helpers

    static float smooth(float t) {
        t = MathHelper.clamp(t, 0.0F, 1.0F);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Smooth keyframe interpolation of any number of channels. */
    static float[] sampleN(float time, float[] times, float[][] keys) {
        int dims = keys[0].length;
        for (int i = 1; i < times.length; i++) {
            if (time <= times[i]) {
                float k = smooth((time - times[i - 1]) / (times[i] - times[i - 1]));
                float[] out = new float[dims];
                for (int j = 0; j < dims; j++) {
                    out[j] = MathHelper.lerp(k, keys[i - 1][j], keys[i][j]);
                }
                return out;
            }
        }
        return keys[keys.length - 1].clone();
    }

    // ---- timings shared with the first-person renderer ----

    /** 0 at the start of the draw, 1 when the gun is up. */
    static float drawProgress(PlayerEntity player, float tickDelta, boolean auto) {
        State state = STATES.get(player);
        return state == null ? 1.0F : drawProgress(state, player, tickDelta, auto);
    }

    private static float drawProgress(State state, PlayerEntity player, float tickDelta, boolean auto) {
        float ticks = auto ? RIFLE_DRAW_TICKS : REVOLVER_DRAW_TICKS;
        return MathHelper.clamp((player.age - state.drawStart + tickDelta) / ticks, 0.0F, 1.0F);
    }

    /** 1 right after a shot, then a quick snap back that settles smoothly. */
    static float kick(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        return state == null ? 0.0F : kick(player, state, tickDelta);
    }

    private static float kick(PlayerEntity player, State state, float tickDelta) {
        float since = player.age - state.shotAt + tickDelta;
        if (since < 0 || since > 10) {
            return 0;
        }
        float curve = since < 0.9F ? smooth(since / 0.9F) : (float) Math.exp(-(since - 0.9F) * 0.55F);
        return curve * state.shotStrength;
    }

    static float reloadProgress(PlayerEntity player, ItemStack stack, GunItem gun, float tickDelta) {
        if (!GunItem.isReloading(stack)) {
            return 0;
        }
        float left = GunItem.getReloadEnd(stack) - player.getWorld().getTime() - tickDelta;
        return MathHelper.clamp(1.0F - left / gun.getReloadTicks(), 0.0F, 1.0F);
    }

    static float sprintBlend(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        return state == null ? 0.0F : sprintBlend(state, tickDelta);
    }

    private static float sprintBlend(State state, float tickDelta) {
        return MathHelper.lerp(tickDelta, state.prevSprint, state.sprint);
    }

    static float moveBlend(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        return state == null ? 0.0F : MathHelper.lerp(tickDelta, state.prevMove, state.move);
    }

    /** Walking phase (radians), smooth and proportional to the distance walked. */
    static float bobPhase(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        return state == null ? 0.0F : (float) (state.prevBob + (state.bob - state.prevBob) * tickDelta);
    }

    static float drawElapsed(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        return state == null ? 100.0F : player.age - state.drawStart + tickDelta;
    }


    /** True while a first-person arm is being drawn: pose code must not touch the model then. */
    public static void setPoseSuppressed(boolean value) {
        suppressPose = value;
    }

    public static boolean isPoseSuppressed() {
        return suppressPose;
    }

    /** 0 = not whistling, 1 = hand fully at the mouth (ticks 0..9 up, hold while the whistle sounds, ~27..36 leaves). */
    static float whistleMouth(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        if (state == null) {
            return 0.0F;
        }
        float t = player.age - state.whistleStart + tickDelta;
        if (t < 0 || t >= WHISTLE_TICKS) {
            return 0.0F;
        }
        return smooth(t / 9.0F) * (1.0F - smooth((t - 27.0F) / 9.0F));
    }

    /** 0..1: after the whistle the hand goes up above the head (a signal), holds, then comes down. */
    static float whistleRaise(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        if (state == null) {
            return 0.0F;
        }
        float t = player.age - state.whistleStart + tickDelta;
        if (t < 0 || t >= WHISTLE_TICKS) {
            return 0.0F;
        }
        return smooth((t - 27.0F) / 10.0F) * (1.0F - smooth((t - 50.0F) / 12.0F));
    }

    static float whistleAny(PlayerEntity player, float tickDelta) {
        return Math.max(whistleMouth(player, tickDelta), whistleRaise(player, tickDelta));
    }

    /** Ticks since the whistle began (for small hand movements), or 0. */
    static float whistleTime(PlayerEntity player, float tickDelta) {
        State state = STATES.get(player);
        return state == null ? 0.0F : Math.max(0.0F, player.age - state.whistleStart + tickDelta);
    }

    public static boolean isWhistling(PlayerEntity player) {
        State state = STATES.get(player);
        return state != null && player.age - state.whistleStart < WHISTLE_TICKS;
    }

    /** Third person: the item is not drawn while the hand is still reaching for it. */
    public static boolean isHeldItemHidden(PlayerEntity player, ItemStack stack) {
        State state = STATES.get(player);
        if (state == null) {
            return false;
        }
        int since = player.age - state.drawStart;
        if (stack.getItem() instanceof GunItem gun) {
            return since < (gun.isAutomatic() ? 7 : 5);
        }
        return false;
    }

    // ------------------------------------------------------------ third person

    public static void poseArms(PlayerEntity player, ModelPart head, ModelPart body, ModelPart rightArm,
                                ModelPart leftArm, float limbAngle, float limbDistance, float tickDelta) {
        if (suppressPose) {
            return;
        }
        State state = STATES.get(player);
        if (state == null) {
            return;
        }
        boolean leftHanded = player.getMainArm() == Arm.LEFT;
        ModelPart main = leftHanded ? leftArm : rightArm;
        ModelPart off = leftHanded ? rightArm : leftArm;
        float mirror = leftHanded ? -1.0F : 1.0F;
        ItemStack stack = player.getMainHandStack();

        if (stack.getItem() instanceof GunItem gun) {
            poseGun(player, state, stack, gun, head, body, main, off, mirror, limbAngle, limbDistance, tickDelta);
        } else {
            poseSheathe(player, state, head, main, off, mirror, tickDelta);
        }
        poseWhistle(player, state, head, off, mirror, tickDelta);
    }

    /** Gun just put away: the arm goes back to where it came from, then relaxes. */
    private static void poseSheathe(PlayerEntity player, State state, ModelPart head, ModelPart main, ModelPart off,
                                    float mirror, float tickDelta) {
        float since = player.age - state.sheatheStart + tickDelta;
        float t = since / HOLSTER_TICKS;
        if (t < 0.0F || t >= 1.0F) {
            return;
        }
        boolean auto = state.sheatheKind == 2;
        float hideP = auto ? RIF_HIDE_PITCH : REV_HIDE_PITCH;
        float hideY = (auto ? RIF_HIDE_YAW : REV_HIDE_YAW) * mirror;
        float hideR = (auto ? RIF_HIDE_ROLL : REV_HIDE_ROLL) * mirror;
        float aimP = -MathHelper.HALF_PI + head.pitch;
        float aimY = head.yaw + (auto ? -0.12F : -0.34F) * mirror;
        if (t < 0.55F) {
            float k = smooth(t / 0.55F);
            main.pitch = MathHelper.lerp(k, aimP, hideP);
            main.yaw = MathHelper.lerp(k, aimY, hideY);
            main.roll = MathHelper.lerp(k, 0.0F, hideR);
        } else {
            float k = smooth((t - 0.55F) / 0.45F);
            main.pitch = MathHelper.lerp(k, hideP, 0.0F);
            main.yaw = MathHelper.lerp(k, hideY, 0.0F);
            main.roll = MathHelper.lerp(k, hideR, 5.0F * MathHelper.RADIANS_PER_DEGREE * mirror);
        }
        float k = smooth(t / 0.4F);   // the other hand lets go first
        off.pitch = MathHelper.lerp(k, aimP + (auto ? 0.10F : 0.0F), off.pitch);
        off.yaw = MathHelper.lerp(k, head.yaw + (auto ? 0.62F : 0.42F) * mirror, off.yaw);
        off.roll = MathHelper.lerp(k, 0.0F, off.roll);
    }

    private static void poseGun(PlayerEntity player, State state, ItemStack stack, GunItem gun, ModelPart head,
                                ModelPart body, ModelPart main, ModelPart off, float mirror, float limbAngle,
                                float limbDistance, float tickDelta) {
        boolean auto = gun.isAutomatic();
        float recoil = kick(player, state, tickDelta);
        float reload = reloadProgress(player, stack, gun, tickDelta);
        float sprint = sprintBlend(state, tickDelta);
        float whistle = whistleAny(player, tickDelta);
        float draw = drawProgress(state, player, tickDelta, auto);

        // Keep the torso still: the vanilla swing animation twists it on every shot.
        body.yaw = 0.0F;
        main.pivotX = -5.0F * mirror;
        off.pivotX = 5.0F * mirror;
        main.pivotZ = 0.0F;
        off.pivotZ = 0.0F;

        // Both hands on the weapon. Smaller pitch = arm higher; yaw: -mirror for the main arm is "inward".
        float aimPitch = -MathHelper.HALF_PI + head.pitch;
        float mainP = aimPitch - 0.30F * recoil;
        float mainY = head.yaw + (auto ? -0.12F : -0.34F) * mirror;
        float offP = aimPitch + (auto ? 0.10F : 0.0F) - 0.15F * recoil;
        float offY = head.yaw + (auto ? 0.62F : 0.42F) * mirror;

        // low ready while sprinting
        mainP += 0.85F * sprint;
        offP += 0.95F * sprint;

        // landing: both arms sink with the body, take-off: they lift a little
        float land = LocomotionAnimator.landShock(player, tickDelta);
        float push = LocomotionAnimator.jumpKick(player, tickDelta);
        float dip = 0.55F * land - 0.12F * push;
        mainP += dip;
        offP += dip;

        // walking sway and breathing
        float sway = MathHelper.cos(limbAngle * 0.6662F) * limbDistance;
        float swayAmp = 0.012F + 0.018F * sprint;
        float breath = MathHelper.sin((player.age + tickDelta) * 0.09F) * 0.008F;
        mainP += swayAmp * sway + breath;
        offP += swayAmp * sway + breath;

        if (reload > 0.0F) {
            float[] r = sampleN(reload, RELOAD_TIMES, auto ? RIFLE_RELOAD : REVOLVER_RELOAD);
            mainP += r[0];
            mainY -= r[1] * mirror;
            offP += r[2];
            offY += r[3] * mirror;
            if (!auto) {
                // thumb pushing rounds in
                offP += 0.08F * MathHelper.sin(reload * 28.0F) * MathHelper.sin(reload * (float) Math.PI);
            }
        }

        // the off hand leaves the weapon for a whistle, so the muzzle drops a little
        mainP += 0.30F * whistle;

        if (draw < 1.0F) {
            float hideP = auto ? RIF_HIDE_PITCH : REV_HIDE_PITCH;
            float hideY = (auto ? RIF_HIDE_YAW : REV_HIDE_YAW) * mirror;
            float hideR = (auto ? RIF_HIDE_ROLL : REV_HIDE_ROLL) * mirror;
            float split = auto ? 0.40F : 0.35F;      // the item appears when the hand has reached it
            if (draw < split) {
                float k = smooth(draw / split);
                main.pitch = MathHelper.lerp(k, 0.0F, hideP);
                main.yaw = MathHelper.lerp(k, 0.0F, hideY);
                main.roll = MathHelper.lerp(k, 5.0F * MathHelper.RADIANS_PER_DEGREE * mirror, hideR);
            } else {
                float k = smooth((draw - split) / (1.0F - split));
                main.pitch = MathHelper.lerp(k, hideP, mainP);
                main.yaw = MathHelper.lerp(k, hideY, mainY);
                main.roll = MathHelper.lerp(k, hideR, 0.0F);
            }
            float w = smooth((draw - 0.55F) / 0.45F);   // the other hand joins late
            off.pitch = MathHelper.lerp(w, off.pitch, offP);
            off.yaw = MathHelper.lerp(w, off.yaw, offY);
            off.roll = MathHelper.lerp(w, off.roll, 0.0F);
            return;
        }
        // the shot pushes the shoulder back a little
        body.pitch -= 0.05F * recoil;
        main.pitch = mainP;
        main.yaw = mainY;
        main.roll = 0.05F * recoil * mirror;
        off.pitch = offP;
        off.yaw = offY;
        off.roll = 0.0F;
    }

    /**
     * Whistle with the arm that holds no weapon: the hand goes to the mouth (two fingers), holds while the sound plays,
     * then the arm lifts straight up as a signal, waves a little and comes down. All transitions are eased.
     */
    private static void poseWhistle(PlayerEntity player, State state, ModelPart head, ModelPart off, float mirror,
                                    float tickDelta) {
        float mouth = whistleMouth(player, tickDelta);
        float raise = whistleRaise(player, tickDelta);
        float total = mouth + raise;
        if (total <= 0.001F) {
            return;
        }
        float t = whistleTime(player, tickDelta);
        float quiver = t > 9.0F && t < 27.0F ? 0.03F * MathHelper.sin(t * 1.7F) : 0.0F;

        float mouthPitch = MathHelper.clamp(head.pitch, -1.2F, 1.2F) - 1.4835F + quiver;
        float mouthYaw = head.yaw + 0.52F * mirror;
        float mouthRoll = 0.0F;

        float wave = MathHelper.sin(t * 0.45F);
        float raisePitch = -2.95F + 0.10F * wave;
        float raiseYaw = head.yaw;
        float raiseRoll = -(0.40F + 0.12F * wave) * mirror;   // outward (the off arm is on the other side of the main one)

        float mixPitch = (mouth * mouthPitch + raise * raisePitch) / total;
        float mixYaw = (mouth * mouthYaw + raise * raiseYaw) / total;
        float mixRoll = (mouth * mouthRoll + raise * raiseRoll) / total;
        float w = Math.min(1.0F, total);
        off.pitch = MathHelper.lerp(w, off.pitch, mixPitch);
        off.yaw = MathHelper.lerp(w, off.yaw, mixYaw);
        off.roll = MathHelper.lerp(w, off.roll, mixRoll);
    }
}
