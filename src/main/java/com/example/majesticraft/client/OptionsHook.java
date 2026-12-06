package com.example.majesticraft.client;

import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.fabric.api.client.screen.v1.Screens;
import net.minecraft.client.gui.screen.option.OptionsScreen;
import net.minecraft.client.gui.widget.ButtonWidget;
import net.minecraft.text.Text;

/** Adds a "Majesticraft" button to the vanilla options screen. */
public final class OptionsHook {
    private OptionsHook() {
    }

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof OptionsScreen) {
                Screens.getButtons(screen).add(ButtonWidget.builder(Text.literal("Majesticraft"),
                                button -> client.setScreen(new ModSettingsScreen(screen, SettingsPanel.CAT_CROSSHAIR)))
                        .dimensions(8, 8, 110, 20).build());
            }
        });
    }
}
