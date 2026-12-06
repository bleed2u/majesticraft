package com.example.majesticraft.mixin;

import com.example.majesticraft.client.WeaponAnimations;
import net.minecraft.client.render.VertexConsumerProvider;
import net.minecraft.client.render.entity.feature.HeldItemFeatureRenderer;
import net.minecraft.client.render.model.json.ModelTransformationMode;
import net.minecraft.client.util.math.MatrixStack;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.player.PlayerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.util.Arm;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(HeldItemFeatureRenderer.class)
public abstract class HeldItemFeatureRendererMixin {
    /** The gun only appears in the hand once the hand has reached for it (behind the back, chest, shoulder). */
    @Inject(method = "renderItem", at = @At("HEAD"), cancellable = true)
    private void majesticraft$hideWhileDrawing(LivingEntity entity, ItemStack stack, ModelTransformationMode mode,
                                                 Arm arm, MatrixStack matrices, VertexConsumerProvider vertexConsumers,
                                                 int light, CallbackInfo ci) {
        if (entity instanceof PlayerEntity player && arm == player.getMainArm()
                && WeaponAnimations.isHeldItemHidden(player, stack)) {
            ci.cancel();
        }
    }
}
