package com.example.majesticraft.mixin;

import com.example.majesticraft.MajesticraftMod;
import com.example.majesticraft.client.CrosshairConfig;
import com.example.majesticraft.client.HudRenderer;
import com.example.majesticraft.client.inv.GridInventoryScreen;
import com.example.majesticraft.item.GunItem;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.InGameHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(InGameHud.class)
public abstract class InGameHudMixin {
    /** With a weapon in the hand the normal crosshair is replaced by the mod's dot (drawn in HudRenderer). */
    @Inject(method = "renderCrosshair", at = @At("HEAD"), cancellable = true)
    private void majesticraft$noCrosshairWithGun(DrawContext context, CallbackInfo ci) {
        MinecraftClient client = MinecraftClient.getInstance();
        if (client.player != null && (client.player.getMainHandStack().getItem() instanceof GunItem
                || (CrosshairConfig.always && client.options.getPerspective().isFirstPerson()))) {
            ci.cancel();
        }
    }

    /** Hearts, armor, hunger and air are shown by the minimap HUD instead. */
    @Inject(method = "renderStatusBars", at = @At("HEAD"), cancellable = true, require = 0)
    private void majesticraft$hideVanillaStatus(DrawContext context, CallbackInfo ci) {
        if (HudRenderer.replacesStatus()) {
            ci.cancel();
        }
    }

    /** The vanilla hotbar is gone (three quick slots live in the inventory, see QuickSlots). */
    @Inject(method = "renderHotbar", at = @At("HEAD"), cancellable = true, require = 0)
    private void majesticraft$noHotbar(CallbackInfo ci) {
        if (GridInventoryScreen.enabled && MinecraftClient.getInstance().player != null) {
            ci.cancel();
        }
    }

    /** The held item name and the experience bar floated where the hotbar used to be. */
    @Inject(method = "renderHeldItemTooltip", at = @At("HEAD"), cancellable = true, require = 0)
    private void majesticraft$noHeldName(CallbackInfo ci) {
        if (GridInventoryScreen.enabled && MinecraftClient.getInstance().player != null) {
            ci.cancel();
        }
    }

    @Inject(method = "renderExperienceBar", at = @At("HEAD"), cancellable = true, require = 0)
    private void majesticraft$noExperienceBar(CallbackInfo ci) {
        if (GridInventoryScreen.enabled && MinecraftClient.getInstance().player != null) {
            ci.cancel();
        }
    }
}
