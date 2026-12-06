package com.example.majesticraft.client;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/** The latest GitHub release (name, date, description), loaded once in the background for the main menu. */
public final class ReleaseNotes {
    /** "owner/repository" of the mod on GitHub. CHANGE THIS to your repository. */
    public static final String REPO = "bleed2u/craftrp";

    public enum State { IDLE, LOADING, OK, NO_REPO, ERROR }

    public static volatile State state = State.IDLE;
    public static volatile String name = "";
    public static volatile String tag = "";
    public static volatile String date = "";
    public static volatile String body = "";

    private ReleaseNotes() {
    }

    public static void fetchOnce() {
        if (state != State.IDLE) {
            return;
        }
        if (REPO.isBlank() || REPO.startsWith("OWNER/")) {
            state = State.NO_REPO;
            return;
        }
        state = State.LOADING;
        Thread thread = new Thread(ReleaseNotes::load, "majesticraft-release-notes");
        thread.setDaemon(true);
        thread.start();
    }

    private static void load() {
        try {
            String base = "https://api.github.com/repos/" + REPO;
            JsonObject release;
            String json = get(base + "/releases/latest");
            if (json != null) {
                release = JsonParser.parseString(json).getAsJsonObject();
            } else {
                String list = get(base + "/releases?per_page=1");      // only pre-releases / drafts exist
                JsonArray array = list == null ? new JsonArray() : JsonParser.parseString(list).getAsJsonArray();
                if (array.isEmpty()) {
                    throw new IOException("no releases");
                }
                release = array.get(0).getAsJsonObject();
            }
            tag = str(release, "tag_name");
            String title = str(release, "name");
            name = title.isBlank() ? tag : title;
            body = str(release, "body");
            String published = str(release, "published_at");
            date = published.isBlank() ? "" : DateTimeFormatter.ofPattern("d MMMM yyyy", new Locale("ru"))
                    .format(Instant.parse(published).atZone(ZoneId.systemDefault()));
            state = State.OK;
        } catch (Exception e) {
            state = State.ERROR;
        }
    }

    private static String str(JsonObject o, String key) {
        JsonElement e = o.get(key);
        return e == null || e.isJsonNull() ? "" : e.getAsString();
    }

    /** Returns the response body, or null on HTTP 404. */
    private static String get(String url) throws IOException {
        HttpURLConnection c = (HttpURLConnection) new URL(url).openConnection();
        c.setConnectTimeout(5000);
        c.setReadTimeout(8000);
        c.setRequestProperty("Accept", "application/vnd.github+json");
        c.setRequestProperty("User-Agent", "Majesticraft-Mod");
        try {
            int code = c.getResponseCode();
            if (code == 404) {
                return null;
            }
            if (code != 200) {
                throw new IOException("HTTP " + code);
            }
            return new String(c.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        } finally {
            c.disconnect();
        }
    }
}
