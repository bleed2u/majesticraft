package com.example.majesticraft.client;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.item.GunItem;
import dev.kosmx.playerAnim.api.TransformType;
import dev.kosmx.playerAnim.api.layered.IAnimation;
import dev.kosmx.playerAnim.core.util.Vec3f;
import dev.kosmx.playerAnim.minecraftApi.PlayerAnimationFactory;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.entity.EntityPose;
import net.minecraft.util.Arm;
import net.minecraft.util.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The only place that talks to PlayerAnimator. It adds one animation layer to every player that supplies the BEND of
 * the knees and elbows (computed by {@link LimbBend}); every other channel passes through untouched, so the poses of
 * {@link LocomotionAnimator} and {@link WeaponAnimations} stay exactly as they are.
 *
 * <p>The player model keeps the vanilla texture layout: PlayerAnimator + Bendy-lib bend the vanilla cuboids in the
 * middle (the outer skin layer too), so any skin, classic or slim, is wrapped around the bendable model as usual.
 * Without Bendy-lib in the mods folder nothing is bent and nothing else changes.
 */
public final class PlayerAnimBridge {
    private static final Logger LOGGER = LoggerFactory.getLogger("majesticraft");
    private static final Identifier LAYER_ID = new Identifier(MajesticraftMod.MOD_ID, "joint_bend");

    /**
     * If the knees fold backwards-to-forwards (the wrong way) in the game, flip KNEE_SIGN. Same for the elbows.
     * Both are a single place to change; the sizes of the bends are in {@link LimbBend}.
     */
    static final float KNEE_SIGN = 1.0F;
    static final float ELBOW_SIGN = -1.0F;
    /** Direction in which the limb folds (Bendy-lib axis, radians). 0 = forward / backward. */
    static final float BEND_AXIS = 0.0F;

    /** false: no bending at all (the rest of the animations does not depend on it). */
    public static boolean enabled = true;

    private PlayerAnimBridge() {
    }

    public static void init() {
        try {
            PlayerAnimationFactory.ANIMATION_DATA_FACTORY.registerFactory(LAYER_ID, 100, JointLayer::new);
        } catch (Throwable t) {
            LOGGER.warn("PlayerAnimator layer could not be registered, knees and elbows stay straight", t);
        }
    }

    private static final class JointLayer implements IAnimation {
        private final AbstractClientPlayerEntity player;
        private final float[] blends = new float[9];
        private final float[] bends = new float[4];
        private float stamp = Float.NaN;

        JointLayer(AbstractClientPlayerEntity player) {
            this.player = player;
        }

        @Override
        public boolean isActive() {
            return enabled;
        }

        @Override
        public void setupAnim(float tickDelta) {
            // This layer computes its pose lazily in get3DTransform for the current render tick.
        }

        @Override
        public Vec3f get3DTransform(String modelName, TransformType type, float tickDelta, Vec3f value0) {
            if (type != TransformType.BEND) {
                return value0;
            }
            int index;
            switch (modelName) {
                case "rightLeg" -> index = LimbBend.R_KNEE;
                case "leftLeg" -> index = LimbBend.L_KNEE;
                case "rightArm" -> index = LimbBend.R_ELBOW;
                case "leftArm" -> index = LimbBend.L_ELBOW;
                default -> {
                    return value0;
                }
            }
            update(tickDelta);
            float amount = bends[index];
            if (index == LimbBend.R_ELBOW || index == LimbBend.L_ELBOW) {
                // an item is attached to the end of the unbent arm, so an arm that holds something stays straight
                if (!armIsFree(index == LimbBend.R_ELBOW)) {
                    return value0;
                }
                amount *= ELBOW_SIGN;
            } else {
                amount *= KNEE_SIGN;
            }
            return new Vec3f(BEND_AXIS, amount, 0.0F);
        }

        private boolean armIsFree(boolean right) {
            if (player.getMainHandStack().getItem() instanceof GunItem) {
                return false;                       // a gun is held with both hands
            }
            boolean main = (player.getMainArm() == Arm.RIGHT) == right;
            return main ? player.getMainHandStack().isEmpty() : player.getOffHandStack().isEmpty();
        }

        private void update(float td) {
            float now = player.age + td;
            if (now == stamp) {
                return;
            }
            stamp = now;
            LocomotionAnimator.blends(player, td, blends);
            float angle = player.limbAnimator.getPos(td);
            float speed = Math.min(player.limbAnimator.getSpeed(td), 1.0F);
            LimbBend.solve(angle, speed, player.isSneaking(), player.getPose() == EntityPose.SWIMMING,
                    player.hasVehicle(), WeaponAnimations.sprintBlend(player, td), blends, now, bends);
        }
    }
}
