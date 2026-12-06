package com.example.majesticraft.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.input.Input;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributeModifier;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.util.math.MathHelper;
import org.lwjgl.glfw.GLFW;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

/**
 * GTA V style on-foot movement: three gaits and a heavy, inertial character.
 * <ul>
 *   <li>no key: the character <b>walks</b>;</li>
 *   <li>a tap on the sprint key (Shift) switches a slow <b>jog</b> on / off;</li>
 *   <li>holding the sprint key (longer than {@link #TAP_TICKS} ticks) makes the character <b>sprint</b>;</li>
 *   <li>the speed never jumps: it builds up slowly, eases off when the gait gets slower and takes a moment to stop
 *       when the keys are released (the character keeps sliding forward);</li>
 *   <li>sharp turns at speed cost speed (the turning itself is done by {@link CameraController});</li>
 *   <li>aiming with a gun: a slow walk in every direction (strafing left / right included), a little faster while the
 *       sprint key (Shift) is held, no sprint and no jog;</li>
 *   <li>the <b>slide</b> of GTA RP gunfights: with a gun, Shift held, A / D (also W+A / W+D) pressed and the mouse
 *       swung the other way, the character keeps running at sprint speed sideways while facing the camera; the
 *       direction turns only gradually and every change of side gives a short burst, so the weaving looks like
 *       the slides and "taps" from the videos.</li>
 * </ul>
 * The speed is kept in "walk units" (1.0 = vanilla walking, 1.3 = vanilla sprinting). The game itself only knows
 * input values up to 1.0 and the sprint flag (x1.3), so {@link #apply} turns the wanted speed into those two.
 */
public final class GtaMovement {
    /** Master switch: false gives the vanilla movement back (sprint stays on the sprint key). */
    public static boolean enabled = true;

    public enum Mode { WALK, JOG, SPRINT }

    /** Speeds of the gaits, walk units (vanilla: walk 1.0, sprint 1.3). */
    private static final float WALK = 0.42F;
    private static final float JOG = 0.78F;
    private static final float SPRINT = 1.30F;

    /**
     * Extra speed on top of the gaits (fraction): the jog and the sprint are a little faster than before. The game
     * cannot go past input 1.0 x sprint 1.3, so this is a client-side movement speed modifier that grows with the
     * current speed: nothing at a walk, {@link #JOG_BONUS} at the jog, {@link #SPRINT_BONUS} at a sprint.
     */
    private static final float JOG_BONUS = 0.12F;
    private static final float SPRINT_BONUS = 0.10F;
    private static final UUID BOOST_ID = UUID.fromString("5b6f3d0e-7f0a-4c55-9a3e-0d6f7a1c2b84");

    /** Walking speed while aiming with a gun: slow, and a little faster while the sprint key (Shift) is held. */
    private static final float AIM_WALK = 0.30F;
    private static final float AIM_FAST = 0.52F;
    /** Walking backwards while aiming is a bit slower. */
    private static final float AIM_BACK = 0.80F;
    /** Slowing down when the aim starts (sprinting into the aim must not take a second to settle). */
    private static final float AIM_BRAKE = 0.12F;

    // ---- slide (the technique from the GTA RP guides)
    /** Pace of the slide in walk units: sprint speed, although the gun is up. */
    private static final float SLIDE_SPEED = 1.40F;
    /** Extra burst when the strafe side changes (A <-> D), fading by this factor per tick: the visible "tap". */
    private static final float SLIDE_SURGE = 0.45F;
    private static final float SLIDE_SURGE_FADE = 0.62F;
    private static final float SLIDE_ACCEL = 0.14F;
    private static final float SLIDE_BRAKE = 0.20F;
    /** How far the direction of the slide may turn per tick, degrees: sideways runs bend, they do not jerk. */
    private static final float SLIDE_TURN = 24.0F;
    /** The camera must turn at least this much per tick, against the strafe direction, to count as a swing. */
    private static final float SLIDE_SWING = 3.0F;
    /** The slide holds this many ticks after the last swing, so short pauses of the mouse do not end it. */
    private static final int SLIDE_GRACE = 10;

    /** Change of the speed per tick: speeding up, easing off to a slower gait, stopping. (1.3 = 20 ticks at 0.065.) */
    private static final float ACCEL = 0.065F;
    private static final float EASE_DOWN = 0.050F;
    private static final float STOP = 0.085F;

    /** A press shorter than this is a tap (jog on / off), a longer one is a sprint. */
    private static final int TAP_TICKS = 4;
    /** Standing still for this long ends the jog. */
    private static final int IDLE_RESET_TICKS = 30;

    private static float curF;                 // wanted speed, local frame: forward
    private static float curS;                 // and sideways (positive = left, like Input)
    private static boolean jog;
    private static boolean wasDown;
    private static int held;
    private static int idle;
    private static Mode mode = Mode.WALK;
    private static boolean aimFast;

    private static boolean sliding;
    private static boolean haveDir;
    private static boolean haveYaw;
    private static int slideGrace;
    private static int lastSide;               // +1 = A (left), -1 = D (right)
    private static float lastCamYaw;
    private static float slideV;               // walk units
    private static float surge;
    private static double slideX;              // unit vector of the slide in the world
    private static double slideZ;

    private GtaMovement() {
    }

    public static Mode mode() {
        return mode;
    }

    /** True while the character slides. */
    public static boolean sliding() {
        return sliding;
    }

    /** Current speed in walk units. */
    public static float speed() {
        return (float) Math.sqrt(curF * curF + curS * curS);
    }

    /** Speed bonus for a speed given in walk units: 0 up to the walk, rising to the jog bonus, then the sprint bonus. */
    private static float boostFor(float v) {
        if (v <= WALK) {
            return 0.0F;
        }
        if (v <= JOG) {
            return JOG_BONUS * (v - WALK) / (JOG - WALK);
        }
        float t = MathHelper.clamp((v - JOG) / (SPRINT - JOG), 0.0F, 1.0F);
        return MathHelper.lerp(t, JOG_BONUS, SPRINT_BONUS);
    }

    private static void setBoost(ClientPlayerEntity player, float bonus) {
        EntityAttributeInstance attribute = player.getAttributeInstance(EntityAttributes.GENERIC_MOVEMENT_SPEED);
        if (attribute == null) {
            return;
        }
        EntityAttributeModifier current = attribute.getModifier(BOOST_ID);
        if (bonus < 0.002F) {
            if (current != null) {
                attribute.removeModifier(BOOST_ID);
            }
            return;
        }
        if (current != null && Math.abs(current.getValue() - bonus) < 0.002) {
            return;
        }
        if (current != null) {
            attribute.removeModifier(BOOST_ID);
        }
        attribute.addTemporaryModifier(new EntityAttributeModifier(BOOST_ID, "majesticraft.run_boost", bonus,
                EntityAttributeModifier.Operation.MULTIPLY_TOTAL));
    }

    /** Removes the speed bonus (used wherever the gaits do not apply: flying, swimming, ...). */
    public static void clearBoost(ClientPlayerEntity player) {
        if (player != null) {
            setBoost(player, 0.0F);
        }
    }

    public static void reset() {
        ClientPlayerEntity player = MinecraftClient.getInstance().player;
        if (player != null) {
            setBoost(player, 0.0F);
        }
        curF = 0.0F;
        curS = 0.0F;
        jog = false;
        wasDown = false;
        held = 0;
        idle = 0;
        mode = Mode.WALK;
        aimFast = false;
        sliding = false;
        haveDir = false;
        haveYaw = false;
        slideGrace = 0;
        lastSide = 0;
        surge = 0.0F;
    }

    /** True where this movement system is used: on foot (not flying, swimming, climbing, riding, gliding). */
    public static boolean applicable(ClientPlayerEntity p) {
        return enabled && p != null && p.isAlive() && !p.isSpectator() && !p.hasVehicle() && !p.isFallFlying()
                && !p.isSwimming() && !p.isClimbing() && !p.isTouchingWater() && !p.isSleeping()
                && !p.getAbilities().flying;
    }

    private static boolean mayStartSprinting(ClientPlayerEntity p) {
        return p.getHungerManager().getFoodLevel() > 6 || p.getAbilities().allowFlying;
    }

    // ------------------------------------------------------------ gait from the sprint key

    private static void updateMode(MinecraftClient client, ClientPlayerEntity player, boolean moving, boolean aiming,
                                   boolean gunAim) {
        KeyBinding key = client.options.sprintKey;
        boolean down = key.isPressed();
        int presses = 0;
        while (key.wasPressed()) {
            presses++;
        }
        boolean sprintHeld;
        if (client.options.getSprintToggled().getValue()) {
            sprintHeld = down;                                       // "toggle sprint" in the options: the key is a switch
        } else {
            if (down) {
                held++;
            }
            if (!down && wasDown) {
                if (held > 0 && held <= TAP_TICKS && !gunAim) {
                    jog = !jog;
                }
            } else if (!down && presses > 0 && !gunAim) {
                jog = !jog;                                          // a click shorter than one tick
            }
            if (!down) {
                held = 0;
            }
            sprintHeld = down && held > TAP_TICKS;
        }
        wasDown = down;
        aimFast = gunAim && down;                                    // Shift while aiming: a little faster
        if (moving) {
            idle = 0;
        } else if (speed() < 0.05F && ++idle > IDLE_RESET_TICKS) {
            jog = false;
        }
        if (sprintHeld && !aiming && !gunAim && mayStartSprinting(player) && !player.isSneaking()) {
            mode = Mode.SPRINT;
        } else {
            mode = jog ? Mode.JOG : Mode.WALK;
        }
    }

    private static float modeSpeed() {
        return switch (mode) {
            case WALK -> WALK;
            case JOG -> JOG;
            case SPRINT -> SPRINT;
        };
    }

    // ------------------------------------------------------------ the heavy part

    /**
     * Sets the movement input of this tick.
     *
     * @param dirF    forward part of the wanted direction (unit vector, local frame; 0 / 0 = no keys)
     * @param dirS    sideways part
     * @param keys    how far the keys ask for (0..1; below 1 when sneaking or using an item)
     * @param penalty 1 normally, lower while the character still has to turn round (sharp turn = slower)
     * @param aiming  the character faces the camera (a mouse button is held)
     * @param gunAim  a gun is in the hand and a mouse button is held: slow aimed walking
     * @param rawF    the keys as the game gave them (forward, positive = W), before the camera adjusted them
     * @param rawS    the same sideways (positive = A)
     * @param armed   a gun is in the hand
     */
    public static void apply(MinecraftClient client, ClientPlayerEntity player, Input input, float dirF, float dirS,
                             float keys, float penalty, boolean aiming, boolean gunAim, float rawF, float rawS,
                             boolean armed) {
        boolean moving = keys > 0.0F;
        updateMode(client, player, moving, aiming, gunAim);
        if (updateSlide(client, player, input, rawF, rawS, armed)) {
            return;                                                 // the slide has taken over this tick
        }
        float base = gunAim ? (aimFast ? AIM_FAST : AIM_WALK) : modeSpeed();
        if (gunAim && dirF < -0.3F) {
            base *= AIM_BACK;
        }
        float target = moving ? Math.min(base, keys) * penalty : 0.0F;
        float tF = dirF * target;
        float tS = dirS * target;
        float dx = tF - curF;
        float dy = tS - curS;
        float dist = (float) Math.sqrt(dx * dx + dy * dy);
        float rate = !moving ? STOP : target < speed() ? (gunAim ? AIM_BRAKE : EASE_DOWN) : ACCEL;
        if (dist <= rate) {
            curF = tF;
            curS = tS;
        } else {
            curF += dx / dist * rate;
            curS += dy / dist * rate;
        }
        if (player.horizontalCollision) {                           // running into a wall: the speed is gone
            curF *= 0.8F;
            curS *= 0.8F;
        }
        float v = speed();
        setBoost(player, boostFor(v));
        // The game takes input up to 1.0 and a x1.3 sprint flag, so above the jog the flag is set and the input is
        // divided by 1.3 (speed stays the same at the switch). Staying below 0.8 as input also keeps the vanilla
        // "start sprinting" rule (input >= 0.8) from kicking in by itself.
        boolean wantFlag = v > JOG + 0.01F && curF > 1.0E-5F && !player.isSneaking() && !player.isUsingItem();
        float scale = wantFlag ? 1.0F / 1.3F : 1.0F;        // 1.3 = the game's own sprint multiplier
        input.movementForward = MathHelper.clamp(curF * scale, -1.0F, 1.0F);
        input.movementSideways = MathHelper.clamp(curS * scale, -1.0F, 1.0F);
        if (wantFlag) {
            if (!player.isSprinting() && !player.horizontalCollision) {
                player.setSprinting(true);
            }
        } else if (player.isSprinting()) {
            player.setSprinting(false);
        }
    }

    // ------------------------------------------------------------ slide

    /** The local (forward, left) parts of a world direction, relative to the character's yaw. */
    private static float localForward(double x, double z, double yawRad) {
        return (float) (-x * Math.sin(yawRad) + z * Math.cos(yawRad));
    }

    private static float localSide(double x, double z, double yawRad) {
        return (float) (x * Math.cos(yawRad) + z * Math.sin(yawRad));
    }

    /**
     * The slide technique: Shift held, a gun in the hand, A or D pressed (W may join), and the mouse swung against
     * the strafe direction. From then on the character runs sideways at sprint speed while it faces the camera. The
     * direction of the run bends gradually towards the keys, and every change of side (A <-> D) gives a short burst,
     * which together make the weaving of the videos. It ends a moment after the last swing, or when Shift, the keys or
     * the gun are gone; the speed then runs out like any other movement.
     *
     * @return true while the slide has set the input of this tick
     */
    private static boolean updateSlide(MinecraftClient client, ClientPlayerEntity player, Input input, float rawF,
                                       float rawS, boolean armed) {
        float camYaw = CameraController.freeLookActive() ? CameraController.camYaw() : player.getYaw();
        float swing = haveYaw ? MathHelper.wrapDegrees(camYaw - lastCamYaw) : 0.0F;
        lastCamYaw = camYaw;
        haveYaw = true;

        int side = rawS > 0.3F ? 1 : rawS < -0.3F ? -1 : 0;
        boolean keys = side != 0 || Math.abs(rawF) > 0.3F;
        boolean can = armed && client.options.sprintKey.isPressed() && player.isOnGround() && !player.isSneaking()
                && !player.isUsingItem();
        // turning the camera right (positive) while strafing left (+1), or the other way round: "against" it
        boolean swung = side != 0 && swing * side >= SLIDE_SWING;
        if (can && swung) {
            slideGrace = SLIDE_GRACE;
        } else if (slideGrace > 0) {
            slideGrace--;
        }
        if (!(can && keys && slideGrace > 0)) {
            sliding = false;
            haveDir = false;
            surge = 0.0F;
            if (side != 0) {
                lastSide = side;
            }
            return false;
        }

        double camRad = Math.toRadians(camYaw);
        double tx = rawS * Math.cos(camRad) - rawF * Math.sin(camRad);
        double tz = rawF * Math.cos(camRad) + rawS * Math.sin(camRad);
        double len = Math.sqrt(tx * tx + tz * tz);
        if (len < 1.0E-4) {
            return false;
        }
        tx /= len;
        tz /= len;
        double pyaw = Math.toRadians(player.getYaw());
        if (!haveDir) {                                              // start from the way the character already moves
            if (speed() >= 0.1F) {
                slideX = curS * Math.cos(pyaw) - curF * Math.sin(pyaw);
                slideZ = curF * Math.cos(pyaw) + curS * Math.sin(pyaw);
                double l = Math.sqrt(slideX * slideX + slideZ * slideZ);
                slideX /= l;
                slideZ /= l;
            } else {
                slideX = tx;
                slideZ = tz;
            }
            slideV = speed();
            haveDir = true;
        }
        sliding = true;

        if (side != 0) {
            if (lastSide != 0 && side != lastSide) {
                surge = SLIDE_SURGE;                                 // the side changed: a quick step
            }
            lastSide = side;
        }
        float diff = MathHelper.wrapDegrees((float) Math.toDegrees(Math.atan2(tz, tx) - Math.atan2(slideZ, slideX)));
        double a = Math.atan2(slideZ, slideX) + Math.toRadians(MathHelper.clamp(diff, -SLIDE_TURN, SLIDE_TURN));
        slideX = Math.cos(a);
        slideZ = Math.sin(a);

        float target = SLIDE_SPEED + surge;
        surge *= SLIDE_SURGE_FADE;
        slideV = slideV < target ? Math.min(target, slideV + SLIDE_ACCEL) : Math.max(target, slideV - SLIDE_BRAKE);

        float lf = localForward(slideX, slideZ, pyaw);
        float ls = localSide(slideX, slideZ, pyaw);
        curF = lf * slideV;
        curS = ls * slideV;
        float m = Math.min(1.0F, slideV);                           // the game takes input up to 1.0; the rest is a bonus
        input.movementForward = lf * m;
        input.movementSideways = ls * m;
        setBoost(player, Math.max(0.0F, slideV - 1.0F));
        if (player.isSprinting()) {
            player.setSprinting(false);
        }
        return true;
    }

    // ------------------------------------------------------------ keys: sprint on Shift, sneak on Ctrl

    /**
     * Once, on the first start: the sprint key goes to Shift and sneak to Ctrl (vanilla has them the other way
     * round) - but only if both still have their vanilla keys, so custom bindings are left alone.
     */
    public static void migrateKeys(MinecraftClient client) {
        try {
            Path marker = CustomImages.folder().resolve("controls_gta.flag");
            if (Files.exists(marker)) {
                return;
            }
            if (client.options.sprintKey.isDefault() && client.options.sneakKey.isDefault()) {
                client.options.sprintKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_LEFT_SHIFT));
                client.options.sneakKey.setBoundKey(InputUtil.Type.KEYSYM.createFromCode(GLFW.GLFW_KEY_LEFT_CONTROL));
                KeyBinding.updateKeysByCode();
                client.options.write();
            }
            Files.createDirectories(marker.getParent());
            Files.writeString(marker, "1");
        } catch (IOException | RuntimeException e) {
            // not fatal: the keys can be changed in the controls screen
        }
    }
}
