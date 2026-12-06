package com.example.majesticraft.mixin;

import com.example.majesticraft.client.LoadingScreenArt;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.SplashOverlay;
import net.minecraft.util.Util;
import net.minecraft.util.math.MathHelper;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Replaces the red Mojang loading screen: ours is drawn over the vanilla one and fades out together with it. */
@Mixin(SplashOverlay.class)
public abstract class SplashOverlayMixin {
    @Shadow
    private long reloadCompleteTime;
    @Shadow
    private float progress;

    @Inject(method = "render", at = @At("TAIL"), require = 0)
    private void majesticraft$render(DrawContext context, int mouseX, int mouseY, float delta, CallbackInfo ci) {
        float fade = 1.0F;
        if (reloadCompleteTime > -1L) {
            float f = (Util.getMeasuringTimeMs() - reloadCompleteTime) / 1000.0F;
            if (f >= 1.0F) {
                fade = 1.0F - MathHelper.clamp(f - 1.0F, 0.0F, 1.0F);
            }
        }
        LoadingScreenArt.draw(context, progress, fade);
    }

    /** The background of the vanilla overlay is dark too, so the fade-out does not show any red. */
    @Inject(method = "withAlpha", at = @At("HEAD"), cancellable = true, require = 0)
    private static void majesticraft$darkBrand(int color, int alpha, CallbackInfoReturnable<Integer> cir) {
        cir.setReturnValue(0x121212 | (alpha << 24));
    }
}
