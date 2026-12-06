package com.example.majesticraft.mixin;

import com.example.majesticraft.client.WeaponAnimations;
import net.minecraft.client.network.AbstractClientPlayerEntity;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.util.math.MatrixStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * The first person arm is the player model with all angles set to zero. The mod's walk / fall / swim poses must not
 * be applied to it, otherwise a bare hand flies around while falling (the roll of the arm is not reset by vanilla).
 */
@Mixin(PlayerEntityRenderer.class)
public abstract class PlayerEntityRendererMixin {
    private static boolean majesticraft$previous;

    @Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("HEAD"), require = 0)
    private void majesticraft$firstPersonStart(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                                 int light, AbstractClientPlayerEntity player, CallbackInfo ci) {
        majesticraft$previous = WeaponAnimations.isPoseSuppressed();
        WeaponAnimations.setPoseSuppressed(true);
    }

    @Inject(method = {"renderRightArm", "renderLeftArm"}, at = @At("RETURN"), require = 0)
    private void majesticraft$firstPersonEnd(MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                               int light, AbstractClientPlayerEntity player, CallbackInfo ci) {
        WeaponAnimations.setPoseSuppressed(majesticraft$previous);
    }
}
