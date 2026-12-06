package com.example.majesticraft.client;

import com.example.majesticraft.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.render.item.HeldItemRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.RotationAxis;
import net.minecraft.util.math.Vec3d;
import org.joml.Quaternionf;
import org.joml.Vector3f;

/**
 * First-person view of the guns: the gun, both arms, draw / recoil / reload / sprint / whistle.
 *
 * Camera space: x = right, y = up, -z = forward. All "x" values below are written for a right-handed player
 * ("outward" = towards the side of the main arm) and are mirrored automatically for left-handed players.
 *
 * The numbers marked TUNING are the ones to change if something sits a little off in your game.
 * Gun scale must match "firstperson_righthand" in models/item/*.json (Revolver MK2 0.28, Carbine Rifle 0.32), and the muzzle
 * offsets in GunItem#muzzleOffset must match ORIGIN + muzzle point, so tracers leave the barrel.
 */
public final class FirstPersonWeaponRenderer {
    // ---- TUNING: where the middle of the gun model sits on screen ----
    private static final float[] REV_ORIGIN = {0.20F, -0.2975F, -0.89F};
    private static final float[] RIF_ORIGIN = {0.20F, -0.272F, -0.828F};

    // ---- TUNING: main hand centre relative to the gun origin, and the arm direction (shoulder -> hand) ----
    private static final float[] REV_MAIN = {0.13F, -0.0525F, 0.21F};
    private static final float[] RIF_MAIN = {0.13F, -0.108F, 0.148F};
    private static final float[] MAIN_DIR = {-0.15F, 0.45F, -0.70F};

    // ---- TUNING: support hand (path while reloading, direction of the arm) ----
    private static final float[] REV_OFF_DIR = {0.18F, 0.45F, -0.70F};
    private static final float[] RIF_OFF_DIR = {0.45F, 0.35F, -0.55F};

    private static final float[] REV_OFF_T = {0, 0.2F, 0.3F, 0.4F, 0.5F, 0.6F, 0.7F, 0.8F, 1.0F};
    private static final float[][] REV_OFF = {
            {-0.12F, -0.1075F, 0.20F},  // resting on the grip
            {-0.12F, -0.035F, 0.095F},  // at the cylinder
            {-0.12F, -0.105F, 0.125F},  // pushing a round in
            {-0.12F, -0.035F, 0.095F},
            {-0.12F, -0.105F, 0.125F},
            {-0.12F, -0.035F, 0.095F},
            {-0.12F, -0.105F, 0.125F},
            {-0.12F, -0.035F, 0.095F},
            {-0.12F, -0.1075F, 0.20F}};

    private static final float[] RIF_OFF_T = {0, 0.15F, 0.35F, 0.55F, 0.75F, 0.9F, 1.0F};
    private static final float[][] RIF_OFF = {
            {-0.10F, -0.10F, -0.24F},   // on the handguard
            {-0.10F, -0.13F, -0.02F},   // on the magazine
            {-0.12F, -0.40F, 0.08F},    // magazine pulled out, down
            {-0.20F, -0.80F, 0.16F},    // off screen, fetching a new one
            {-0.10F, -0.13F, -0.02F},   // back at the magazine well
            {-0.10F, -0.11F, -0.02F},   // pushing it in
            {-0.10F, -0.10F, -0.24F}};

    /** Y of the middle of the hand inside the arm model (arm is 0.75 long). */
    private static final float HAND_Y = 0.68F;

    private FirstPersonWeaponRenderer() {
    }

    // ------------------------------------------------------------ gun

    public static void renderGun(HeldItemRenderer held, AbstractClientPlayerEntity player, float tickDelta, GunItem gun,
                          ItemStack stack, MatrixStack matrices, VertexConsumerProvider vertexConsumers, int light) {
        boolean auto = gun.isAutomatic();
        Arm mainArm = player.getMainArm();
        float side = mainArm == Arm.RIGHT ? 1.0F : -1.0F;

        float draw = WeaponAnimations.drawProgress(player, tickDelta, auto);
        float sprint = WeaponAnimations.sprintBlend(player, tickDelta);
        float move = WeaponAnimations.moveBlend(player, tickDelta);
        float recoil = WeaponAnimations.kick(player, tickDelta);
        float reload = WeaponAnimations.reloadProgress(player, stack, gun, tickDelta);
        float whistle = WeaponAnimations.whistleAny(player, tickDelta);
        float time = player.age + tickDelta;

        // outward-positive translation, rotations in degrees:
        // rx = muzzle up, ry = muzzle inward, rz = top of the gun inward
        float px = 0, py = 0, pz = 0, rx = 0, ry = 0, rz = 0;

        // low ready while sprinting
        px -= 0.07F * sprint;
        py -= 0.16F * sprint;
        pz += 0.05F * sprint;
        rx -= 32.0F * sprint;
        ry += 14.0F * sprint;

        // walking sway and breathing
        float phase = WeaponAnimations.bobPhase(player, tickDelta);
        px += 0.007F * move * MathHelper.sin(phase);
        py -= 0.005F * move * MathHelper.cos(2.0F * phase);
        py += 0.003F * MathHelper.sin(time * 0.09F);

        // landing: the weapon drops and tips down, take-off: it lifts a little
        float land = LocomotionAnimator.landShock(player, tickDelta);
        float push = LocomotionAnimator.jumpKick(player, tickDelta);
        py += -0.09F * land + 0.02F * push;
        pz += 0.03F * land;
        rx += -7.0F * land + 3.0F * push;

        // recoil
        pz += 0.17F * recoil;
        py += 0.025F * recoil;
        rx += 9.0F * recoil;

        // reload
        if (reload > 0.0F) {
            float busy = WeaponAnimations.smooth(Math.min(reload, 1.0F - reload) * 6.0F);
            if (auto) {
                rz += 22.0F * busy;
                rx -= 14.0F * busy;
                py -= 0.10F * busy;
                float bump = MathHelper.sin(MathHelper.clamp((reload - 0.7F) / 0.1F, 0.0F, 1.0F) * (float) Math.PI);
                pz += 0.05F * bump;
            } else {
                rz += 50.0F * busy;     // cylinder turned towards the camera
                rx += 12.0F * busy;
                py -= 0.06F * busy;
                px -= 0.05F * busy;
            }
        }

        // the gun droops while the other hand whistles
        py -= 0.10F * whistle;
        rx -= 18.0F * whistle;

        // draw: the whole gun (with the hand) comes in from the chest / from behind the shoulder
        if (draw < 1.0F) {
            float k = 1.0F - WeaponAnimations.smooth(draw);
            if (auto) {
                px += (0.45F + 0.12F * MathHelper.sin(draw * (float) Math.PI)) * k;
                py += 0.55F * k;
                pz += 0.45F * k;
                rx += 65.0F * k;
                ry -= 40.0F * k;
                rz -= 20.0F * k;
            } else {
                px -= 0.28F * k;
                py -= 0.30F * k;
                pz += 0.28F * k;
                rx += 70.0F * k;
                rz += 25.0F * k;
            }
        }

        float[] origin = auto ? RIF_ORIGIN : REV_ORIGIN;
        matrices.push();
        matrices.translate(side * (origin[0] + px), origin[1] + py, origin[2] + pz);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(ry * side));
        matrices.multiply(RotationAxis.POSITIVE_X.rotationDegrees(rx));
        matrices.multiply(RotationAxis.POSITIVE_Z.rotationDegrees(rz * side));

        held.renderItem(player, stack,
                mainArm == Arm.RIGHT ? ModelTransformationMode.FIRST_PERSON_RIGHT_HAND
                        : ModelTransformationMode.FIRST_PERSON_LEFT_HAND,
                mainArm == Arm.LEFT, matrices, vertexConsumers, light);

        if (!player.isInvisible()) {
            // main hand on the grip
            float[] mf = auto ? RIF_MAIN : REV_MAIN;
            renderArm(player, matrices, vertexConsumers, light, mainArm,
                    new Vec3d(side * mf[0], mf[1], mf[2]),
                    new Vec3d(side * MAIN_DIR[0], MAIN_DIR[1], MAIN_DIR[2]), 0.0F);

            // support hand
            float[] of = auto
                    ? WeaponAnimations.sampleN(reload, RIF_OFF_T, RIF_OFF)
                    : WeaponAnimations.sampleN(reload, REV_OFF_T, REV_OFF);
            float away = 0.0F;                                  // 1 = hand is out of view
            if (draw < 1.0F) {
                away = Math.max(away, 1.0F - WeaponAnimations.smooth((draw - 0.5F) / 0.5F));
            }
            away = Math.max(away, WeaponAnimations.smooth(whistle * 2.0F));
            if (away < 0.99F) {
                float[] dir = auto ? RIF_OFF_DIR : REV_OFF_DIR;
                renderArm(player, matrices, vertexConsumers, light, mainArm.getOpposite(),
                        new Vec3d(side * (of[0] - 0.15F * away), of[1] - 0.60F * away, of[2] + 0.10F * away),
                        new Vec3d(side * dir[0], dir[1], dir[2]), 0.0F);
            }
        }
        matrices.pop();

        renderWhistleArm(player, tickDelta, matrices, vertexConsumers, light);
    }

    // ------------------------------------------------------------ whistle

    /**
     * The arm that holds no weapon: comes up from below to the mouth, holds there while the sound plays, then lifts
     * up as a signal, waves slightly and goes back down. Works with any item in the main hand.
     */
    public static void renderWhistleArm(AbstractClientPlayerEntity player, float tickDelta, MatrixStack matrices,
                                        VertexConsumerProvider vertexConsumers, int light) {
        float mouth = WeaponAnimations.whistleMouth(player, tickDelta);
        float raise = WeaponAnimations.whistleRaise(player, tickDelta);
        float total = mouth + raise;
        if (total <= 0.01F || player.isInvisible()) {
            return;
        }
        Arm arm = player.getMainArm().getOpposite();
        float s = arm == Arm.RIGHT ? 1.0F : -1.0F;
        float t = WeaponAnimations.whistleTime(player, tickDelta);
        float quiver = t > 9.0F && t < 27.0F ? MathHelper.sin(t * 1.7F) * 0.004F : 0.0F;
        float wave = MathHelper.sin(t * 0.45F);

        // three key poses: below the screen (rest), at the mouth, raised
        float restX = s * 0.32F, restY = -0.95F, restZ = -0.30F;
        float mouthX = s * 0.10F + quiver, mouthY = -0.30F + quiver, mouthZ = -0.50F;
        float raiseX = s * (0.30F + 0.03F * wave), raiseY = 0.02F + 0.02F * wave, raiseZ = -0.62F;

        float mixX = (mouth * mouthX + raise * raiseX) / total;
        float mixY = (mouth * mouthY + raise * raiseY) / total;
        float mixZ = (mouth * mouthZ + raise * raiseZ) / total;
        float dirX = (mouth * -s * 0.15F + raise * -s * 0.20F) / total;
        float dirY = (mouth * 0.80F + raise * 0.95F) / total;
        float dirZ = (mouth * -0.55F + raise * -0.25F) / total;

        float k = WeaponAnimations.smooth(Math.min(1.0F, total));
        float x = MathHelper.lerp(k, restX, mixX);
        float y = MathHelper.lerp(k, restY, mixY);
        float z = MathHelper.lerp(k, restZ, mixZ);
        renderArm(player, matrices, vertexConsumers, light, arm, new Vec3d(x, y, z),
                new Vec3d(dirX, dirY, dirZ), -s * 10.0F);
    }

    // ------------------------------------------------------------ arm helper

    /**
     * Draws a first-person arm so that the middle of its hand is at {@code hand} and the arm points along {@code dir}
     * (from the shoulder towards the hand), in the current matrix space.
     */
    private static void renderArm(AbstractClientPlayerEntity player, MatrixStack matrices,
                                  VertexConsumerProvider vertexConsumers, int light, Arm arm, Vec3d hand,
                                  Vec3d dir, float rollDegrees) {
        PlayerEntityRenderer renderer = (PlayerEntityRenderer) MinecraftClient.getInstance()
                .getEntityRenderDispatcher().getRenderer(player);
        Vector3f direction = new Vector3f((float) dir.x, (float) dir.y, (float) dir.z).normalize();
        Quaternionf align = new Quaternionf().rotationTo(new Vector3f(0.0F, 1.0F, 0.0F), direction);
        float handX = arm == Arm.RIGHT ? -0.375F : 0.375F;   // the arm model is not centred on its own axis

        matrices.push();
        matrices.translate(hand.x, hand.y, hand.z);
        matrices.multiply(align);
        matrices.multiply(RotationAxis.POSITIVE_Y.rotationDegrees(rollDegrees));
        matrices.translate(-handX, -HAND_Y, 0.0);
        WeaponAnimations.suppressPose = true;
        try {
            if (arm == Arm.RIGHT) {
                renderer.renderRightArm(matrices, vertexConsumers, light, player);
            } else {
                renderer.renderLeftArm(matrices, vertexConsumers, light, player);
            }
        } finally {
            WeaponAnimations.suppressPose = false;
        }
        matrices.pop();
    }
}
