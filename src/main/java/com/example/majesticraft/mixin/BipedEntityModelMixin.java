package com.example.majesticraft.mixin;

import com.example.majesticraft.client.LocomotionAnimator;
import com.example.majesticraft.client.WeaponAnimations;
import net.minecraft.client.model.ModelPart;
import net.minecraft.client.render.entity.model.BipedEntityModel;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(BipedEntityModel.class)
public abstract class BipedEntityModelMixin<T extends LivingEntity> {
    @Shadow @Final public ModelPart head;
    @Shadow @Final public ModelPart body;
    @Shadow @Final public ModelPart rightArm;
    @Shadow @Final public ModelPart leftArm;
    @Shadow @Final public ModelPart rightLeg;
    @Shadow @Final public ModelPart leftLeg;
    @Shadow public BipedEntityModel.ArmPose leftArmPose;
    @Shadow public BipedEntityModel.ArmPose rightArmPose;
    @Shadow public boolean sneaking;

    @Inject(method = "setAngles(Lnet/minecraft/entity/LivingEntity;FFFFF)V", at = @At("TAIL"))
    private void majesticraft$weaponPose(T entity, float limbAngle, float limbDistance, float animationProgress,
                                           float headYaw, float headPitch, CallbackInfo ci) {
        if (entity instanceof PlayerEntity player && !WeaponAnimations.isPoseSuppressed()) {
            float tickDelta = animationProgress - player.age;
            // 1) walk / run / jump / fall / swim / climb layer
            LocomotionAnimator.apply(player, this.head, this.body, this.rightArm, this.leftArm, this.rightLeg, this.leftLeg,
                    armFactor(this.rightArmPose), armFactor(this.leftArmPose), limbAngle, limbDistance, tickDelta,
                    this.sneaking);
            // 2) gun / whistle poses on top of it
            WeaponAnimations.poseArms(player, this.head, this.body, this.rightArm, this.leftArm,
                    limbAngle, limbDistance, tickDelta);
        }
    }

    /** How much of the walking swing an arm may take: empty hand fully, item in hand half, special poses none. */
    private static float armFactor(BipedEntityModel.ArmPose pose) {
        if (pose == BipedEntityModel.ArmPose.EMPTY) {
            return 1.0F;
        }
        if (pose == BipedEntityModel.ArmPose.ITEM) {
            return 0.5F;
        }
        return 0.0F;
    }
}
