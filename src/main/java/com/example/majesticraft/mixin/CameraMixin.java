package com.example.majesticraft.mixin;

import com.example.majesticraft.client.CameraController;
import net.minecraft.client.render.Camera;
import net.minecraft.entity.Entity;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.BlockView;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.ModifyArgs;
import org.spongepowered.asm.mixin.injection.invoke.arg.Args;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Over-the-shoulder camera and running motion. If a target does not match, the game still starts (require = 0). */
@Mixin(Camera.class)
public abstract class CameraMixin {
    @Shadow
    protected abstract void setPos(double x, double y, double z);

    @Shadow
    protected abstract void setRotation(float yaw, float pitch);

    @Inject(method = "update", at = @At("HEAD"), require = 0)
    private void majesticraft$remember(BlockView area, Entity focusedEntity, boolean thirdPerson, boolean inverseView,
                                         float tickDelta, CallbackInfo ci) {
        CameraController.setView(thirdPerson, inverseView);
    }

    /** Free (GTA style) camera: the camera has its own angles, the mouse does not turn the character. */
    @ModifyArgs(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Camera;setRotation(FF)V", ordinal = 0), require = 0)
    private void majesticraft$orbit(Args args) {
        if (CameraController.freeLookActive() && !CameraController.inverse) {
            args.set(0, CameraController.camYaw());
            args.set(1, CameraController.camPitch());
        }
    }

    /** Closer camera: vanilla asks for a distance of 4 blocks behind the head. */
    @ModifyArg(method = "update", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/client/render/Camera;clipToSpace(D)D"), index = 0, require = 0)
    private double majesticraft$distance(double vanilla) {
        return CameraController.distance(vanilla);
    }

    @Inject(method = "update", at = @At("TAIL"), require = 0)
    private void majesticraft$shoulderAndMotion(BlockView area, Entity focusedEntity, boolean thirdPerson,
                                                  boolean inverseView, float tickDelta, CallbackInfo ci) {
        Camera self = (Camera) (Object) this;
        Vec3d pos = self.getPos();
        float yaw = self.getYaw();
        float pitch = self.getPitch();
        double[] d = CameraController.compute(area, focusedEntity, tickDelta, pos, yaw);
        if (d != null) {
            this.setPos(pos.x + d[0], pos.y + d[1], pos.z + d[2]);
            this.setRotation(yaw + (float) d[3], pitch + (float) d[4]);
        }
        float[] shake = com.example.majesticraft.client.ScreenShake.offsets();
        if (shake != null) {
            this.setRotation(self.getYaw() + shake[0], self.getPitch() + shake[1]);
        }
    }
}
