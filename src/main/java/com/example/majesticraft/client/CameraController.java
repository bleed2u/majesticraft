package com.example.majesticraft.client;

import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.option.Perspective;
import net.minecraft.entity.Entity;
import net.minecraft.util.hit.HitResult;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import net.minecraft.world.RaycastContext;

/**
 * GTA V style third-person camera: the mouse orbits the camera freely around the character, the character walks
 * relative to the camera and turns to its direction of movement, and while aiming (right / left mouse button) the
 * character faces where the camera looks. Over the shoulder (the shoulder can be swapped), closer when aiming, with a
 * small smooth camera motion while running. Applied by CameraMixin after vanilla has placed the camera.
 */
public final class CameraController {
    /** Master switch for the over-the-shoulder camera (the running motion stays on). */
    public static boolean overShoulder = true;

    /** Master switch of the free (GTA style) camera and movement. */
    public static boolean freeLook = true;

    /** Camera distance behind the character while walking / while aiming (vanilla uses 4.0). */
    private static final double DISTANCE_WALK = 3.3;
    private static final double DISTANCE_AIM = 1.65;
    /** Sideways shift of the camera, blocks: walking (slight) / aiming (over the shoulder). */
    private static final double SIDE_WALK = 0.50;
    private static final double SIDE_AIM = 0.88;
    private static final double RAISE_WALK = 0.22;
    private static final double RAISE_AIM = 0.10;

    // the free camera angles, independent from the angles of the character
    private static float camYaw;
    private static float camPitch;
    private static boolean active;

    private static float shoulderTarget = 1.0F;   // +1 right shoulder, -1 left shoulder
    private static float shoulderCurrent = 1.0F;
    private static long lastNanos;

    // movement dynamics, all smoothed
    private static float phase;
    private static float prevPhase;
    private static float power;
    private static float prevPower;

    // set by the mixin at the start of Camera#update, read by the distance modifier
    static boolean third;
    public static boolean inverse;

    private static final double PHASE_WRAP = Math.PI * 2.0 * 500.0;

    private CameraController() {
    }

    public static void swapShoulder() {
        shoulderTarget = -shoulderTarget;
    }

    public static boolean isRightShoulder() {
        return shoulderTarget > 0.0F;
    }

    // ------------------------------------------------------------ free look

    private static boolean shouldBeActive(MinecraftClient client, ClientPlayerEntity player) {
        return freeLook && overShoulder && player != null && player.isAlive() && !player.isSpectator()
                && client.options.getPerspective() == Perspective.THIRD_PERSON_BACK
                && !player.hasVehicle() && !player.isFallFlying() && !player.isSwimming() && !player.isClimbing()
                && !player.isSleeping();
    }

    /** True while the camera orbits freely (third person, on foot). */
    public static boolean freeLookActive() {
        return active;
    }

    /** The character faces the camera while a mouse button is held (aiming, shooting, mining, using items). */
    public static boolean facingCamera(MinecraftClient client) {
        return client.currentScreen == null && (client.options.useKey.isPressed() || client.options.attackKey.isPressed());
    }

    /** Mouse movement: turns the camera, not the character (unless the character faces the camera anyway). */
    public static void look(double cursorDeltaX, double cursorDeltaY) {
        camYaw += (float) cursorDeltaX * 0.15F;
        camPitch = MathHelper.clamp(camPitch + (float) cursorDeltaY * 0.15F, -88.0F, 88.0F);
    }

    /** Recoil of a weapon: the camera climbs too. */
    public static void kick(float pitchUp, float yaw) {
        if (active) {
            camPitch = MathHelper.clamp(camPitch - pitchUp, -88.0F, 88.0F);
            camYaw += yaw;
        }
    }

    /** Where the camera looks (the direction of shots); null when the camera is the vanilla one. */
    public static Vec3d cameraLook() {
        return active ? Vec3d.fromPolar(camPitch, camYaw) : null;
    }

    public static float camYaw() {
        return camYaw;
    }

    public static float camPitch() {
        return camPitch;
    }

    /** Share of the remaining angle the character turns per tick while walking / while swinging round to the aim. */
    private static final float WALK_TURN = 0.30F;
    /** The same at full sprint: wider turns. */
    private static final float RUN_TURN = 0.15F;
    private static final float AIM_TURN = 0.45F;
    /** The fastest turn per tick, degrees: even a half turn is visible as a turn. */
    private static final float MAX_TURN = 34.0F;

    /**
     * One tick of a smooth turn: moves {@code yaw} a share of the way to {@code target} along the shortest way (never
     * further than {@link #MAX_TURN}), and lands exactly on it once closer than {@code snap} degrees. The result
     * continues {@code yaw} without a jump at +-180, so the render interpolation never spins the wrong way.
     */
    private static float turnTowards(float yaw, float target, float share, float snap) {
        float diff = MathHelper.wrapDegrees(target - yaw);
        if (Math.abs(diff) <= snap) {
            return yaw + diff;
        }
        float step = MathHelper.clamp(diff * share, -MAX_TURN, MAX_TURN);
        return yaw + step;
    }

    /** The yaw the minimap turns with: where the camera looks (the character's own yaw outside free look). */
    public static float mapYaw(float playerYaw) {
        return active ? camYaw : playerYaw;
    }

    /**
     * Called after the keyboard input of a tick. In free look W / A / S / D are relative to the camera: the character
     * turns (gradually) to the direction it walks in and always walks "forward"; when it faces the camera (aiming)
     * vanilla strafing is used. On foot the speed itself comes from {@link GtaMovement}: gaits and inertia.
     */
    public static void adjustInput(net.minecraft.client.input.Input input) {
        MinecraftClient client = MinecraftClient.getInstance();
        ClientPlayerEntity player = client.player;
        if (player == null) {
            GtaMovement.reset();
            return;
        }
        boolean gta = GtaMovement.applicable(player);
        if (!active && !gta) {
            GtaMovement.reset();
            return;
        }
        float forward = input.movementForward;
        float side = input.movementSideways;                       // positive = left
        float length = (float) Math.sqrt(forward * forward + side * side);
        float keys = Math.min(1.0F, length);                       // below 1 while sneaking / using an item
        // while the slide runs the character faces the camera, like when aiming
        boolean aiming = active && (facingCamera(client) || GtaMovement.sliding());
        // a gun in the hand and a mouse button held: aimed (slow) walking, in first person as well
        boolean gunAim = ShootInput.holdsGun(client) && client.currentScreen == null
                && (client.options.useKey.isPressed() || client.options.attackKey.isPressed());
        // by default the direction is given relative to the character (first person, aiming): vanilla strafing
        float dirF = length > 1.0E-4F ? forward / length : 0.0F;
        float dirS = length > 1.0E-4F ? side / length : 0.0F;
        float penalty = 1.0F;

        if (aiming) {
            // the character swings round to the camera instead of snapping to it; small differences are followed
            // exactly, so the aim stays precise while the mouse moves
            player.setYaw(turnTowards(player.getYaw(), camYaw, AIM_TURN, 14.0F));
            player.setPitch(camPitch);
            player.prevPitch = camPitch;
        } else if (active && length > 1.0E-4F) {
            double yaw = Math.toRadians(camYaw);
            double sin = Math.sin(yaw);
            double cos = Math.cos(yaw);
            double dx = side * cos - forward * sin;                // world direction, like vanilla does it
            double dz = forward * cos + side * sin;
            float target = (float) Math.toDegrees(Math.atan2(-dx, dz));
            float away = Math.abs(MathHelper.wrapDegrees(target - player.getYaw()));
            // the faster the character, the wider its turns (a heavy body); turning round also costs speed
            float fast = MathHelper.clamp(GtaMovement.speed() / 1.3F, 0.0F, 1.0F);
            player.setYaw(turnTowards(player.getYaw(), target, MathHelper.lerp(fast, WALK_TURN, RUN_TURN), 0.5F));
            player.setPitch(player.getPitch() * 0.8F);
            float x = MathHelper.clamp((away - 20.0F) / 100.0F, 0.0F, 1.0F);
            penalty = 1.0F - 0.65F * x * x * (3.0F - 2.0F * x);
            dirF = 1.0F;                                           // always walks forward, the yaw does the steering
            dirS = 0.0F;
        } else if (active) {
            dirF = 0.0F;                                           // no keys: slides on in the direction it faces
            dirS = 0.0F;
        }

        if (!gta) {
            GtaMovement.clearBoost(player);
        }
        if (gta) {
            GtaMovement.apply(client, player, input, dirF, dirS, keys, penalty, aiming, gunAim, forward, side,
                    ShootInput.holdsGun(client));
        } else if (active && !aiming) {
            input.movementForward = keys;                          // free look without the gaits (flying in creative)
            input.movementSideways = 0.0F;
        }
    }

    public static void tick(MinecraftClient client) {
        ClientPlayerEntity player = client.player;
        prevPhase = phase;
        prevPower = power;
        boolean now = shouldBeActive(client, player);
        if (now && !active) {
            camYaw = player.getYaw();
            camPitch = player.getPitch();
        } else if (!now && active && player != null) {
            player.setYaw(camYaw);                                 // leaving free look: the character looks where the camera did
            player.setPitch(camPitch);
        }
        active = now;
        if (player == null) {
            power = 0.0F;
            return;
        }
        double dx = player.getX() - player.prevX;
        double dz = player.getZ() - player.prevZ;
        float speed = (float) Math.sqrt(dx * dx + dz * dz);
        boolean grounded = player.isOnGround() && !player.isTouchingWater() && !player.hasVehicle()
                && !player.isClimbing() && !player.getAbilities().flying;
        float target = grounded ? MathHelper.clamp(speed / 0.28F, 0.0F, 1.0F) : 0.0F;
        if (!player.isSprinting()) {
            target *= 0.35F;                       // walking: barely noticeable
        }
        power += (target - power) * 0.10F;
        phase += speed * 2.05F;
        if (phase > PHASE_WRAP) {
            phase -= PHASE_WRAP;
            prevPhase -= PHASE_WRAP;
        }
    }

    public static void setView(boolean thirdPerson, boolean inverseView) {
        third = thirdPerson;
        inverse = inverseView;
    }

    static boolean overShoulderActive() {
        return overShoulder && third && !inverse;
    }

    /** Camera distance (vanilla asks for 4.0). */
    public static double distance(double vanilla) {
        if (!overShoulderActive()) {
            return vanilla;
        }
        double aim = aimEased(1.0F);
        return MathHelper.lerp(aim, DISTANCE_WALK, DISTANCE_AIM) + 0.12 * power;
    }

    private static double aimEased(float tickDelta) {
        float t = AimZoom.amount(tickDelta);
        return t * t * (3.0F - 2.0F * t);
    }

    /** Result: {dx, dy, dz, dYaw, dPitch} to add to the camera that vanilla placed, or null for "leave it". */
    public static double[] compute(BlockView area, Entity focus, float tickDelta, Vec3d pos, float yaw) {
        long now = System.nanoTime();
        float dt = lastNanos == 0L ? 0.016F : Math.min(0.1F, (now - lastNanos) / 1.0E9F);
        lastNanos = now;
        shoulderCurrent += (shoulderTarget - shoulderCurrent) * (1.0F - (float) Math.exp(-11.0F * dt));

        float pw = MathHelper.lerp(tickDelta, prevPower, power);
        float ph = (float) (prevPhase + (phase - prevPhase) * tickDelta);
        float scale = third ? 1.0F : 0.5F;     // vanilla view bobbing already moves the first-person camera
        float dPitch = MathHelper.sin(ph * 2.0F) * 0.30F * pw * scale;
        float dYaw = MathHelper.sin(ph) * 0.22F * pw * scale;
        double dy = -MathHelper.cos(ph * 2.0F) * 0.012 * pw * scale;

        double ox = 0.0;
        double oy = dy;
        double oz = 0.0;
        if (overShoulderActive() && focus != null) {
            double yawRad = Math.toRadians(yaw);
            double rx = -Math.cos(yawRad);          // camera right, horizontal
            double rz = -Math.sin(yawRad);
            double aim = aimEased(tickDelta);
            double side = shoulderCurrent * MathHelper.lerp(aim, SIDE_WALK, SIDE_AIM);
            double raise = MathHelper.lerp(aim, RAISE_WALK, RAISE_AIM);
            Vec3d end = pos.add(rx * side, raise, rz * side);
            HitResult hit = area.raycast(new RaycastContext(pos, end, RaycastContext.ShapeType.VISUAL,
                    RaycastContext.FluidHandling.NONE, focus));
            if (hit.getType() != HitResult.Type.MISS) {
                // a wall right next to the shoulder: slide the camera only as far as it is free
                double full = end.distanceTo(pos);
                double free = Math.max(0.0, hit.getPos().distanceTo(pos) - 0.2);
                end = pos.add(end.subtract(pos).multiply(full < 1.0E-6 ? 0.0 : free / full));
            }
            ox = end.x - pos.x;
            oy += end.y - pos.y;
            oz = end.z - pos.z;
        }
        return new double[]{ox, oy, oz, dYaw, dPitch};
    }

    public static boolean isThirdPersonBack(MinecraftClient client) {
        return client.options.getPerspective() == Perspective.THIRD_PERSON_BACK;
    }
}
