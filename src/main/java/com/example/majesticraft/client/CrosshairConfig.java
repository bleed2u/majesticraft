package com.example.majesticraft.client;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/** Settings of the crosshair, kept in {@code config/majesticraft/crosshair.json}. */
public final class CrosshairConfig {
    public enum Style { DOT, CROSS, GAP_CROSS, T_SHAPE, CIRCLE, CIRCLE_DOT }

    public static Style style = Style.DOT;
    public static int size = 6;
    public static int thickness = 1;
    public static int gap = 3;
    public static boolean outline = true;
    public static int red = 255;
    public static int green = 255;
    public static int blue = 255;
    /** 10..100 percent. */
    public static int opacity = 100;
    /** Draw the custom crosshair without a weapon too (it then replaces the vanilla one). */
    public static boolean always = false;

    private static boolean dirty;

    private CrosshairConfig() {
    }

    private static Path file() {
        return CustomImages.folder().resolve("crosshair.json");
    }

    public static void markDirty() {
        dirty = true;
    }

    public static void reset() {
        style = Style.DOT;
        size = 6;
        thickness = 1;
        gap = 3;
        outline = true;
        red = green = blue = 255;
        opacity = 100;
        always = false;
        dirty = true;
    }

    public static void load() {
        try {
            Path file = file();
            if (!Files.isRegularFile(file)) {
                return;
            }
            JsonObject o = JsonParser.parseString(Files.readString(file, StandardCharsets.UTF_8)).getAsJsonObject();
            try {
                style = Style.valueOf(o.get("style").getAsString());
            } catch (RuntimeException ignored) {
                style = Style.DOT;
            }
            size = clamp(o, "size", size, 1, 20);
            thickness = clamp(o, "thickness", thickness, 1, 5);
            gap = clamp(o, "gap", gap, 0, 12);
            red = clamp(o, "red", red, 0, 255);
            green = clamp(o, "green", green, 0, 255);
            blue = clamp(o, "blue", blue, 0, 255);
            opacity = clamp(o, "opacity", opacity, 10, 100);
            outline = !o.has("outline") || o.get("outline").getAsBoolean();
            always = o.has("always") && o.get("always").getAsBoolean();
        } catch (IOException | RuntimeException e) {
            // a broken file simply keeps the defaults
        }
    }

    private static int clamp(JsonObject o, String key, int fallback, int min, int max) {
        if (!o.has(key)) {
            return fallback;
        }
        return Math.max(min, Math.min(max, o.get(key).getAsInt()));
    }

    public static void saveIfDirty() {
        if (!dirty) {
            return;
        }
        dirty = false;
        JsonObject o = new JsonObject();
        o.addProperty("style", style.name());
        o.addProperty("size", size);
        o.addProperty("thickness", thickness);
        o.addProperty("gap", gap);
        o.addProperty("outline", outline);
        o.addProperty("red", red);
        o.addProperty("green", green);
        o.addProperty("blue", blue);
        o.addProperty("opacity", opacity);
        o.addProperty("always", always);
        try {
            Files.createDirectories(CustomImages.folder());
            Files.writeString(file(), o.toString(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            // not fatal: the settings just are not remembered
        }
    }
}
