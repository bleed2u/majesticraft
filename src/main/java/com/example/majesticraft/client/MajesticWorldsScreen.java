package com.example.majesticraft.client;

import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.world.CreateWorldScreen;
import net.minecraft.client.gui.screen.world.EditWorldScreen;
import net.minecraft.client.texture.NativeImage;
import net.minecraft.client.texture.NativeImageBackedTexture;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;
import net.minecraft.world.level.storage.LevelStorage;
import net.minecraft.world.level.storage.LevelSummary;

import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;

/**
 * "Singleplayer": the list of saved worlds in the style of the mod's settings instead of the vanilla screen.
 * Play, create, edit and delete work through the same vanilla code as before.
 */
public final class MajesticWorldsScreen extends MajesticListScreen {
    /** Set to false to get the vanilla world list back. */
    public static boolean enabled = true;

    private static final AtomicInteger ICON_IDS = new AtomicInteger();
    private static final SimpleDateFormat DATE = new SimpleDateFormat("dd.MM.yyyy HH:mm");

    private static final class Entry {
        final LevelSummary summary;
        final String lower;
        Identifier icon;
        boolean triedIcon;

        Entry(LevelSummary summary) {
            this.summary = summary;
            this.lower = (summary.getDisplayName() + " " + summary.getName()).toLowerCase(Locale.ROOT);
        }
    }

    private final List<Entry> all = new ArrayList<>();
    private final List<Entry> shown = new ArrayList<>();
    private CompletableFuture<List<LevelSummary>> future;
    private boolean failed;

    public MajesticWorldsScreen(Screen parent) {
        super(t("worlds_title"), parent);
        addButton(() -> t("world_play"), () -> selectedEntry() != null && !selectedEntry().summary.isLocked(),
                this::playSelected);
        addButton(() -> t("world_create"), () -> true, () -> CreateWorldScreen.create(mc, this));
        addButton(() -> t("edit"), () -> selectedEntry() != null, this::editSelected);
        addButton(() -> t("delete"), () -> selectedEntry() != null, this::deleteSelected);
        addButton(() -> t("back"), () -> true, this::close);
        load();
    }

    private Entry selectedEntry() {
        return selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
    }

    // ------------------------------------------------------------ loading the list

    private void load() {
        releaseIcons();
        all.clear();
        shown.clear();
        selected = -1;
        failed = false;
        try {
            LevelStorage storage = mc.getLevelStorage();
            future = storage.loadSummaries(storage.getLevelList());
        } catch (Exception e) {
            future = null;
            failed = true;
        }
    }

    @Override
    public void tick() {
        if (future != null && future.isDone()) {
            CompletableFuture<List<LevelSummary>> done = future;
            future = null;
            try {
                for (LevelSummary summary : done.join()) {
                    all.add(new Entry(summary));
                }
                all.sort(Comparator.comparingLong((Entry e) -> e.summary.getLastPlayed()).reversed());
            } catch (Exception e) {
                failed = true;
            }
            onSearchChanged();
            resetSelection(true);
        }
    }

    @Override
    protected void onSearchChanged() {
        String q = search.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (Entry e : all) {
            if (q.isEmpty() || e.lower.contains(q)) {
                shown.add(e);
            }
        }
    }

    @Override
    protected boolean isLoading() {
        return future != null;
    }

    @Override
    protected int rowCount() {
        return shown.size();
    }

    @Override
    protected Text emptyText() {
        if (failed) {
            return t("worlds_error");
        }
        return all.isEmpty() ? t("worlds_none") : t("nothing_found");
    }

    // ------------------------------------------------------------ icons

    private void loadIcon(Entry e) {
        if (e.triedIcon) {
            return;
        }
        e.triedIcon = true;
        try {
            Path path = e.summary.getIconPath();
            if (path == null || !Files.isRegularFile(path)) {
                return;
            }
            try (InputStream in = Files.newInputStream(path)) {
                NativeImage image = NativeImage.read(in);
                if (image.getWidth() != 64 || image.getHeight() != 64) {
                    image.close();
                    return;
                }
                Identifier id = new Identifier("majesticraft", "world_icon/" + ICON_IDS.incrementAndGet());
                mc.getTextureManager().registerTexture(id, new NativeImageBackedTexture(image));
                e.icon = id;
            }
        } catch (Exception ignored) {
            // no icon: the badge is drawn instead
        }
    }

    private void releaseIcons() {
        for (Entry e : all) {
            if (e.icon != null) {
                mc.getTextureManager().destroyTexture(e.icon);
                e.icon = null;
            }
            e.triedIcon = false;
        }
    }

    @Override
    public void removed() {
        releaseIcons();
    }

    // ------------------------------------------------------------ drawing a row

    private OrderedText firstLine(Text text, int maxW) {
        List<OrderedText> lines = textRenderer.wrapLines(text, maxW);
        return lines.isEmpty() ? OrderedText.EMPTY : lines.get(0);
    }

    @Override
    protected void drawRow(DrawContext c, int index, int x, int y, int w, int h) {
        Entry e = shown.get(index);
        LevelSummary s = e.summary;
        int size = 32;
        int ix = x + 10;
        int iy = y + (h - size) / 2;
        loadIcon(e);
        if (e.icon != null) {
            c.drawTexture(e.icon, ix, iy, size, size, 0.0F, 0.0F, 64, 64, 64, 64);
        } else {
            MajesticUi.badge(c, textRenderer, ix, iy, size, s.getDisplayName());
        }

        int tx = ix + size + 10;
        int maxW = x + w - tx - 14;
        String name = s.getDisplayName().isBlank() ? s.getName() : s.getDisplayName();
        c.drawText(textRenderer, textRenderer.trimToWidth(name, maxW), tx, y + 5, MajesticUi.TEXT, false);

        String second = s.getName();
        if (s.getLastPlayed() != -1L) {
            second += "  (" + DATE.format(new Date(s.getLastPlayed())) + ")";
        }
        c.drawText(textRenderer, textRenderer.trimToWidth(second, maxW), tx, y + 17, MajesticUi.TEXT_DIM, false);

        if (s.isLocked()) {
            c.drawText(textRenderer, firstLine(t("world_locked").copy().formatted(Formatting.RED), maxW),
                    tx, y + 28, 0xFFFF5555, false);
        } else {
            c.drawText(textRenderer, firstLine(s.getDetails(), maxW), tx, y + 28, MajesticUi.TEXT_DIM, false);
        }
    }

    // ------------------------------------------------------------ actions

    @Override
    protected void activate(int index) {
        playSelected();
    }

    private void playSelected() {
        Entry e = selectedEntry();
        if (e == null || e.summary.isLocked()) {
            return;
        }
        mc.createIntegratedServerLoader().start(this, e.summary.getName());
    }

    private void editSelected() {
        Entry e = selectedEntry();
        if (e == null) {
            return;
        }
        try {
            LevelStorage.Session session = mc.getLevelStorage().createSession(e.summary.getName());
            mc.setScreen(EditWorldScreen.create(mc, session, edited -> {
                try {
                    session.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
                if (edited) {
                    load();
                }
                mc.setScreen(this);
            }));
        } catch (Exception ex) {
            load();
        }
    }

    private void deleteSelected() {
        Entry e = selectedEntry();
        if (e == null) {
            return;
        }
        String folder = e.summary.getName();
        String shownName = e.summary.getDisplayName();
        mc.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                try (LevelStorage.Session session = mc.getLevelStorage().createSession(folder)) {
                    session.deleteSessionLock();
                } catch (Exception ignored) {
                    // the list is reloaded below, so a world that could not be deleted is simply still there
                }
                load();
            }
            mc.setScreen(this);
        }, t("delete_world_q"), Text.translatable("menu.majesticraft.delete_world_warn", shownName),
                t("delete"), t("cancel")));
    }
}
