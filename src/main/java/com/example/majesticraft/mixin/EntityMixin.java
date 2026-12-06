package com.example.majesticraft.mixin;

import com.example.majesticraft.client.CameraController;
import net.minecraft.client.MinecraftClient;
import net.minecraft.entity.Entity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** The mouse turns the free camera instead of the player (the player follows only while it faces the camera). */
@Mixin(Entity.class)
public abstract class EntityMixin {
    @Inject(method = "changeLookDirection", at = @At("HEAD"), cancellable = true, require = 0)
    private void majesticraft$freeCamera(double cursorDeltaX, double cursorDeltaY, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (CameraController.freeLookActive() && (Object) this == client.player) {
            CameraController.look(cursorDeltaX, cursorDeltaY);
            if (!CameraController.facingCamera(client)) {
                ci.cancel();                       // the character keeps its direction
            }
        }
    }
}
