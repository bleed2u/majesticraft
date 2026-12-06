package com.example.majesticraft.mixin;

import com.example.majesticraft.client.CameraController;
import net.minecraft.client.input.Input;
import net.minecraft.client.input.KeyboardInput;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** W / A / S / D relative to the free camera (GTA style movement). */
@Mixin(KeyboardInput.class)
public abstract class KeyboardInputMixin {
    @Inject(method = "tick", at = @At("TAIL"), require = 0)
    private void majesticraft$relativeToCamera(boolean slowDown, float slowDownFactor, CallbackInfo ci) {
        CameraController.adjustInput((Input) (Object) this);
    }
}
