package com.example.majesticraft.mixin;

import com.example.majesticraft.client.HudRenderer;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.hud.ChatHud;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** Lifts the chat above the minimap (not while typing, so clicking chat links keeps working). */
@Mixin(ChatHud.class)
public abstract class ChatHudMixin {
    @Inject(method = "render", at = @At("HEAD"), require = 0)
    private void majesticraft$lift(DrawContext context, int currentTick, int mouseX, int mouseY, CallbackInfo ci) {
        context.getMatrices().push();
        context.getMatrices().translate(0.0F, -HudRenderer.chatLift(), 0.0F);
    }

    @Inject(method = "render", at = @At("RETURN"), require = 0)
    private void majesticraft$lower(DrawContext context, int currentTick, int mouseX, int mouseY, CallbackInfo ci) {
        context.getMatrices().pop();
    }
}
