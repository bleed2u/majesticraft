package com.example.majesticraft.client;

import net.minecraft.SharedConstants;
import net.minecraft.client.gui.DrawContext;
import net.minecraft.client.gui.screen.ConfirmScreen;
import net.minecraft.client.gui.screen.Screen;
import net.minecraft.client.gui.screen.multiplayer.AddServerScreen;
import net.minecraft.client.gui.screen.multiplayer.ConnectScreen;
import net.minecraft.client.gui.screen.multiplayer.DirectConnectScreen;
import net.minecraft.client.network.MultiplayerServerListPinger;
import net.minecraft.client.network.ServerAddress;
import net.minecraft.client.network.ServerInfo;
import net.minecraft.client.option.ServerList;
import net.minecraft.text.OrderedText;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;

import java.net.UnknownHostException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * "Multiplayer": the saved servers in the style of the mod's settings instead of the vanilla screen. Join, direct
 * connection, add, edit and delete use the vanilla dialogs. Servers found in the local network are not listed here;
 * use "Direct connection" for them.
 */
public final class MajesticServersScreen extends MajesticListScreen {
    /** Set to false to get the vanilla server list back. */
    public static boolean enabled = true;

    private static final ExecutorService PING_POOL = Executors.newFixedThreadPool(4, r -> {
        Thread thread = new Thread(r, "Majesticraft server pinger");
        thread.setDaemon(true);
        return thread;
    });

    private final ServerList serverList;
    private final List<ServerInfo> all = new ArrayList<>();
    private final List<ServerInfo> shown = new ArrayList<>();
    private final Set<ServerInfo> pinged = Collections.newSetFromMap(new IdentityHashMap<>());
    private MultiplayerServerListPinger pinger = new MultiplayerServerListPinger();

    public MajesticServersScreen(Screen parent) {
        super(t("servers_title"), parent);
        serverList = new ServerList(mc);
        serverList.loadFile();
        addButton(() -> t("server_join"), () -> selectedServer() != null, this::joinSelected);
        addButton(() -> t("server_direct"), () -> true, this::direct);
        addButton(() -> t("server_add"), () -> true, this::addServer);
        addButton(() -> t("edit"), () -> selectedServer() != null, this::editSelected);
        addButton(() -> t("delete"), () -> selectedServer() != null, this::deleteSelected);
        addButton(() -> t("server_refresh"), () -> true, this::refresh);
        addButton(() -> t("back"), () -> true, this::close);
        rebuild();
        resetSelection(true);
    }

    private ServerInfo selectedServer() {
        return selected >= 0 && selected < shown.size() ? shown.get(selected) : null;
    }

    private void rebuild() {
        all.clear();
        for (int i = 0; i < serverList.size(); i++) {
            all.add(serverList.get(i));
        }
        onSearchChanged();
    }

    @Override
    protected void onSearchChanged() {
        String q = search.trim().toLowerCase(Locale.ROOT);
        shown.clear();
        for (ServerInfo s : all) {
            if (q.isEmpty() || (s.name + " " + s.address).toLowerCase(Locale.ROOT).contains(q)) {
                shown.add(s);
            }
        }
    }

    @Override
    protected int rowCount() {
        return shown.size();
    }

    @Override
    protected Text emptyText() {
        return all.isEmpty() ? t("servers_none") : t("nothing_found");
    }

    // ------------------------------------------------------------ pinging

    @Override
    public void tick() {
        if (pinger == null) {                                    // the screen was left and is shown again
            pinger = new MultiplayerServerListPinger();
        }
        pinger.tick();
        for (ServerInfo s : all) {
            if (pinged.add(s)) {
                ping(s);
            }
        }
    }

    private void ping(ServerInfo server) {
        server.ping = -2L;
        server.label = Text.empty();
        server.playerCountLabel = Text.empty();
        MultiplayerServerListPinger p = pinger;
        ServerList list = serverList;
        PING_POOL.submit(() -> {
            try {
                p.add(server, () -> mc.execute(list::saveFile));
            } catch (Exception e) {
                server.ping = -1L;
                server.label = Text.translatable(e instanceof UnknownHostException
                        ? "menu.majesticraft.cannot_resolve" : "menu.majesticraft.cannot_connect")
                        .formatted(Formatting.RED);
            }
        });
    }

    private void refresh() {
        if (pinger != null) {
            pinger.cancel();
        }
        pinger = new MultiplayerServerListPinger();
        pinged.clear();
    }

    @Override
    public void removed() {
        if (pinger != null) {
            pinger.cancel();
            pinger = null;
        }
        pinged.clear();
    }

    // ------------------------------------------------------------ drawing a row

    private OrderedText firstLine(Text text, int maxW) {
        List<OrderedText> lines = textRenderer.wrapLines(text, maxW);
        return lines.isEmpty() ? OrderedText.EMPTY : lines.get(0);
    }

    /** Five bars like the vanilla signal indicator; the more are lit, the faster the server answers. */
    private static void drawBars(DrawContext c, int x, int y, int lit, boolean dead) {
        for (int i = 0; i < 5; i++) {
            int h = 3 + i * 2;
            int color = dead ? 0xFFB03A3A : i < lit ? 0xFFB7E4B7 : 0xFF4A4D52;
            c.fill(x + i * 3, y + 11 - h, x + i * 3 + 2, y + 11, color);
        }
    }

    @Override
    protected void drawRow(DrawContext c, int index, int x, int y, int w, int h) {
        ServerInfo s = shown.get(index);
        int size = 32;
        int ix = x + 10;
        MajesticUi.badge(c, textRenderer, ix, y + (h - size) / 2, size, s.name);

        // right side: players and the signal
        boolean pinging = s.ping == -2L;
        boolean dead = s.ping < 0L && !pinging;
        int barsX = x + w - 14 - 14;
        int rightEdge = barsX - 8;
        if (!pinging && !dead) {
            int lit = s.ping < 150L ? 5 : s.ping < 300L ? 4 : s.ping < 600L ? 3 : s.ping < 1000L ? 2 : 1;
            drawBars(c, barsX, y + 5, lit, false);
            String ms = s.ping + " ms";
            c.drawText(textRenderer, ms, barsX - 6 - textRenderer.getWidth(ms), y + 17, MajesticUi.TEXT_DIM, false);
            rightEdge = barsX - 8;
        } else if (dead) {
            drawBars(c, barsX, y + 5, 0, true);
        }
        int countW = 0;
        if (!pinging && s.playerCountLabel != null) {
            countW = textRenderer.getWidth(s.playerCountLabel);
            c.drawText(textRenderer, s.playerCountLabel, rightEdge - countW, y + 5, MajesticUi.TEXT_DIM, false);
        }

        int tx = ix + size + 10;
        c.drawText(textRenderer, textRenderer.trimToWidth(s.name, Math.max(20, rightEdge - countW - tx - 8)),
                tx, y + 5, MajesticUi.TEXT, false);

        int maxW = x + w - tx - 14;
        if (pinging) {
            c.drawText(textRenderer, t("pinging"), tx, y + 17, MajesticUi.TEXT_DIM, false);
        } else if (s.label != null) {
            c.drawText(textRenderer, firstLine(s.label, maxW), tx, y + 17, MajesticUi.TEXT_DIM, false);
        }

        boolean wrongVersion = !pinging && !dead && s.version != null
                && s.protocolVersion != SharedConstants.getGameVersion().getProtocolVersion();
        if (wrongVersion) {
            c.drawText(textRenderer, firstLine(s.version.copy().formatted(Formatting.RED), maxW),
                    tx, y + 28, 0xFFFF5555, false);
        } else {
            c.drawText(textRenderer, textRenderer.trimToWidth(s.address, maxW), tx, y + 28, MajesticUi.TEXT_OFF, false);
        }
    }

    // ------------------------------------------------------------ actions

    @Override
    protected void activate(int index) {
        joinSelected();
    }

    private void connect(ServerInfo info) {
        ConnectScreen.connect(this, mc, ServerAddress.parse(info.address), info, false);
    }

    private void joinSelected() {
        ServerInfo s = selectedServer();
        if (s != null) {
            serverList.saveFile();
            connect(s);
        }
    }

    private void direct() {
        ServerInfo temp = new ServerInfo(Text.translatable("selectServer.defaultName").getString(), "", false);
        mc.setScreen(new DirectConnectScreen(this, confirmed -> {
            if (confirmed) {
                connect(temp);
            } else {
                mc.setScreen(this);
            }
        }, temp));
    }

    private void addServer() {
        ServerInfo fresh = new ServerInfo(Text.translatable("selectServer.defaultName").getString(), "", false);
        mc.setScreen(new AddServerScreen(this, confirmed -> {
            if (confirmed) {
                serverList.add(fresh, false);
                serverList.saveFile();
                rebuild();
                resetSelection(true);
            }
            mc.setScreen(this);
        }, fresh));
    }

    private void editSelected() {
        ServerInfo s = selectedServer();
        if (s == null) {
            return;
        }
        mc.setScreen(new AddServerScreen(this, confirmed -> {
            if (confirmed) {
                serverList.saveFile();
                pinged.remove(s);                                // the address may have changed: ask the server again
            }
            mc.setScreen(this);
        }, s));
    }

    private void deleteSelected() {
        ServerInfo s = selectedServer();
        if (s == null) {
            return;
        }
        mc.setScreen(new ConfirmScreen(confirmed -> {
            if (confirmed) {
                serverList.remove(s);
                serverList.saveFile();
                rebuild();
                resetSelection(false);
            }
            mc.setScreen(this);
        }, t("delete_server_q"), Text.translatable("menu.majesticraft.delete_server_warn", s.name),
                t("delete"), t("cancel")));
    }
}
