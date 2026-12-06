package com.example.majesticraft.mixin;

import com.example.majesticraft.client.MajesticTitleScreen;
import com.example.majesticraft.client.inv.GridInventoryScreen;
import com.example.majesticraft.client.PauseMenuScreen;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.gui.screen.GameMenuScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.TitleScreen;
import net.minecraft.client.gui.screen.ingame.InventoryScreen;
import net.minecraft.client.network.ClientPlayerEntity;
import net.minecraft.client.world.ClientWorld;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

/** Esc opens the mod's pause menu, the vanilla main menu and inventory are replaced by the mod's ones. */
@Mixin(MinecraftClient.class)
public abstract class MinecraftClientMixin {
    @Shadow
    public ClientWorld world;

    @Shadow
    public ClientPlayerEntity player;

    @ModifyVariable(method = "setScreen", at = @At("HEAD"), argsOnly = true, require = 0)
    private Screen majesticraft$replaceScreen(Screen screen) {
        if (PauseMenuScreen.enabled && screen instanceof GameMenuScreen) {
            return new PauseMenuScreen();
        }
        // the key (I) opens the grid inventory instead of the vanilla one
        if (GridInventoryScreen.enabled && this.player != null && screen != null
                && screen.getClass() == InventoryScreen.class) {
            return new GridInventoryScreen(this.player);
        }
        if (MajesticTitleScreen.enabled) {
            if (screen != null && screen.getClass() == TitleScreen.class) {
                return new MajesticTitleScreen();
            }
            if (screen == null && this.world == null) {          // vanilla would open its own title screen here
                return new MajesticTitleScreen();
            }
        }
        return screen;
    }
}
