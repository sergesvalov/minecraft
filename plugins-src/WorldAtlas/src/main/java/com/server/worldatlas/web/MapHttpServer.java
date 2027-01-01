package com.server.worldatlas.web;

import com.server.worldatlas.render.RenderManager;
import com.server.worldatlas.render.TileStore;
import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Logger;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Embedded HTTP server using JDK {@link HttpServer} (zero external dependencies).
 * Serves the static HTML5 Canvas viewer, live JSON APIs, and 512×512 PNG tiles.
 */
public final class MapHttpServer {

    private static final Pattern TILE_PATH = Pattern.compile("^/tiles/([A-Za-z0-9_-]+)/(-?\\d+)/(-?\\d+)\\.png$");

    private final String host;
    private final int port;
    private final String mapTitle;
    private final String worldName;
    private final TileStore tileStore;
    private final RenderManager renderManager;
    private final Logger logger;
    private final byte[] indexHtml;

    private volatile int spawnX;
    private volatile int spawnZ;
    private volatile String playersJson = "[]";
    private volatile String markersJson = "{\"buildings\":[],\"taverns\":[],\"wards\":[]}";

    private HttpServer server;
    private ExecutorService executor;

    public MapHttpServer(String host, int port, String mapTitle, String worldName,
                         TileStore tileStore, RenderManager renderManager, Logger logger) {
        this.host = host;
        this.port = port;
        this.mapTitle = mapTitle;
        this.worldName = worldName;
        this.tileStore = tileStore;
        this.renderManager = renderManager;
        this.logger = logger;
        this.indexHtml = loadResourceBytes("/web/index.html");
    }

    public void setSpawn(int x, int z) {
        this.spawnX = x;
        this.spawnZ = z;
    }

    public void setPlayersJson(String json) {
        this.playersJson = json;
    }

    public void setMarkersJson(String json) {
        this.markersJson = json;
    }

    public void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress(host, port), 32);
        executor = Executors.newFixedThreadPool(2, r -> {
            Thread t = new Thread(r, "WorldAtlas-HTTP");
            t.setDaemon(true);
            return t;
        });
        server.setExecutor(executor);
        server.createContext("/", this::handleRoot);
        server.createContext("/api/config.json", this::handleConfig);
        server.createContext("/api/players.json", ex -> sendJson(ex, playersJson));
        server.createContext("/api/markers.json", ex -> sendJson(ex, markersJson));
        server.createContext("/tiles/", this::handleTile);
        server.start();
        if (logger != null) {
            logger.info("HTTP server listening on " + host + ":" + port);
        }
    }

    public void stop() {
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private void handleRoot(HttpExchange ex) throws IOException {
        String path = ex.getRequestURI().getPath();
        if (!"/".equals(path) && !"/index.html".equals(path)) {
            sendText(ex, 404, "text/plain; charset=utf-8", "Not Found");
            return;
        }
        ex.getResponseHeaders().set("Content-Type", "text/html; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-cache");
        ex.sendResponseHeaders(200, indexHtml.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(indexHtml);
        }
    }

    private void handleConfig(HttpExchange ex) throws IOException {
        List<long[]> tiles = tileStore.listTilesWithRevision(worldName);
        boolean scanning = renderManager != null && renderManager.mcaScanning();
        int scanDone = renderManager != null ? renderManager.mcaRegionsDone() : 0;
        int scanTotal = renderManager != null ? renderManager.mcaRegionsTotal() : 0;
        StringBuilder sb = new StringBuilder(256 + tiles.size() * 20);
        sb.append("{\"title\":\"").append(com.server.worldatlas.markers.MarkerReader.esc(mapTitle))
                .append("\",\"world\":\"").append(com.server.worldatlas.markers.MarkerReader.esc(worldName))
                .append("\",\"spawnX\":").append(spawnX)
                .append(",\"spawnZ\":").append(spawnZ)
                .append(",\"updatedAt\":").append(System.currentTimeMillis())
                .append(",\"scanning\":").append(scanning)
                .append(",\"scanDone\":").append(scanDone)
                .append(",\"scanTotal\":").append(scanTotal)
                .append(",\"tiles\":[");
        for (int i = 0; i < tiles.size(); i++) {
            if (i > 0) sb.append(',');
            long[] t = tiles.get(i);
            sb.append('[').append(t[0]).append(',').append(t[1]).append(',').append(t[2]).append(']');
        }
        sb.append("]}");
        sendJson(ex, sb.toString());
    }

    private void handleTile(HttpExchange ex) throws IOException {
        Matcher m = TILE_PATH.matcher(ex.getRequestURI().getPath());
        if (!m.matches()) {
            sendText(ex, 400, "text/plain; charset=utf-8", "Bad tile path");
            return;
        }
        String w = m.group(1);
        int rx = Integer.parseInt(m.group(2));
        int rz = Integer.parseInt(m.group(3));
        byte[] bytes = tileStore.readTileBytes(w, rx, rz);
        if (bytes == null) {
            sendText(ex, 404, "text/plain; charset=utf-8", "Tile not found");
            return;
        }
        ex.getResponseHeaders().set("Content-Type", "image/png");
        ex.getResponseHeaders().set("Cache-Control", "public, max-age=15");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendJson(HttpExchange ex, String json) throws IOException {
        byte[] bytes = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.getResponseHeaders().set("Cache-Control", "no-store");
        ex.sendResponseHeaders(200, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static void sendText(HttpExchange ex, int status, String type, String body) throws IOException {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", type);
        ex.sendResponseHeaders(status, bytes.length);
        try (OutputStream os = ex.getResponseBody()) {
            os.write(bytes);
        }
    }

    private static byte[] loadResourceBytes(String path) {
        try (InputStream is = MapHttpServer.class.getResourceAsStream(path)) {
            if (is == null) {
                return "<html><body>WorldAtlas web UI missing</body></html>".getBytes(StandardCharsets.UTF_8);
            }
            return is.readAllBytes();
        } catch (IOException e) {
            return "<html><body>Error loading UI</body></html>".getBytes(StandardCharsets.UTF_8);
        }
    }
}

