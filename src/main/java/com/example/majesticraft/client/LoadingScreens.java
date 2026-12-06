package com.example.majesticraft.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.client.gui.screen.DownloadingTerrainScreen;
import net.minecraft.client.gui.screen.LevelLoadingScreen;
import net.minecraft.client.gui.screen.MessageScreen;
import net.minecraft.client.gui.screen.ProgressScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.text.Text;

/** Draws the mod's loading look over vanilla loading, saving and connecting screens. */
public final class LoadingScreens {
    private LoadingScreens() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (isLoadingScreen(screen)) {
                ScreenEvents.afterRender(screen).register((s, context, mouseX, mouseY, delta) ->
                        LoadingScreenArt.drawWorld(context, label(s), hint(s)));
            }
        });
    }

    private static boolean isLoadingScreen(Screen screen) {
        return screen instanceof DownloadingTerrainScreen
                || screen instanceof MessageScreen
                || screen instanceof ProgressScreen
                // real class checks: the class name is scrambled in the real game, so a name comparison never matched
                // and the vanilla chunk square of LevelLoadingScreen stayed visible
                || screen instanceof LevelLoadingScreen
                || screen instanceof ConnectScreen;
    }

    private static Text label(Screen screen) {
        if (screen instanceof ConnectScreen) {
            return Text.translatable("menu.majesticraft.connecting");
        }
        if (screen instanceof MessageScreen && !screen.getTitle().getString().isBlank()) {
            return screen.getTitle();
        }
        if (screen instanceof ProgressScreen) {
            return Text.translatable("menu.majesticraft.please_wait");
        }
        return Text.translatable("menu.majesticraft.loading_world");
    }

    private static Text hint(Screen screen) {
        return screen instanceof ConnectScreen
                ? Text.translatable("menu.majesticraft.esc_cancel") : null;
    }
}
