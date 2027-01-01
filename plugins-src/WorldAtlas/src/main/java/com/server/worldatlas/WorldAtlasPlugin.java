package com.server.worldatlas;

import com.server.worldatlas.command.AtlasCommand;
import com.server.worldatlas.listener.MapChunkListener;
import com.server.worldatlas.markers.MarkerReader;
import com.server.worldatlas.render.RenderManager;
import com.server.worldatlas.render.TileStore;
import com.server.worldatlas.web.MapHttpServer;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.nio.file.Path;

/**
 * WorldAtlas: lightweight zero-NMS 2D web map with embedded JDK HTTP server
 * and automatic markers for players, GreatBuildings, HalloumiTrader taverns, and HearthWard houses.
 */
public final class WorldAtlasPlugin extends JavaPlugin {

    private TileStore tileStore;
    private RenderManager renderManager;
    private MapHttpServer httpServer;
    private MarkerReader markerReader;
    private BukkitTask playerTask;
    private BukkitTask markerTask;
    private String worldName;

    @Override
    public void onEnable() {
        System.setProperty("java.awt.headless", "true");
        saveDefaultConfig();

        String host = getConfig().getString("http-host", "0.0.0.0");
        int port = getConfig().getInt("http-port", 8080);
        String title = getConfig().getString("map-title", "Карта сервера");
        worldName = getConfig().getString("world", "world");
        int chunksPerBatch = getConfig().getInt("chunks-per-batch", 2);
        int batchIntervalTicks = getConfig().getInt("batch-interval-ticks", 5);
        int flushSeconds = getConfig().getInt("tile-flush-seconds", 5);
        int maxCachedTiles = getConfig().getInt("max-cached-tiles", 8);
        boolean autoRenderOnLoad = getConfig().getBoolean("auto-render-on-load", true);
        boolean autoBackfill = getConfig().getBoolean("auto-backfill-on-startup", true);
        int playerPollSec = Math.max(1, getConfig().getInt("player-poll-seconds", 2));
        int markerPollSec = Math.max(5, getConfig().getInt("marker-poll-seconds", 15));

        Path dataDir = getDataFolder().toPath();
        Path pluginsDir = dataDir.getParent();

        tileStore = new TileStore(dataDir, maxCachedTiles, getLogger());
        renderManager = new RenderManager(this, tileStore, chunksPerBatch, batchIntervalTicks, flushSeconds);
        markerReader = new MarkerReader(pluginsDir != null ? pluginsDir : dataDir);
        httpServer = new MapHttpServer(host, port, title, worldName, tileStore, renderManager, getLogger());

        World world = Bukkit.getWorld(worldName);
        if (world != null) {
            Location spawn = world.getSpawnLocation();
            httpServer.setSpawn(spawn.getBlockX(), spawn.getBlockZ());
        }
        refreshMarkers();
        refreshPlayers();

        renderManager.start();
        getServer().getPluginManager().registerEvents(
                new MapChunkListener(worldName, renderManager, autoRenderOnLoad), this);

        try {
            httpServer.start();
        } catch (IOException e) {
            getLogger().severe("Failed to start HTTP server on " + host + ":" + port + ": " + e.getMessage());
        }

        playerTask = Bukkit.getScheduler().runTaskTimer(this, this::refreshPlayers, 20L, playerPollSec * 20L);
        markerTask = Bukkit.getScheduler().runTaskTimerAsynchronously(this, this::refreshMarkers, 40L, markerPollSec * 20L);

        var cmd = getCommand("atlas");
        if (cmd != null) {
            AtlasCommand handler = new AtlasCommand(worldName, tileStore, renderManager, markerReader, this::refreshMarkersAsync);
            cmd.setExecutor(handler);
            cmd.setTabCompleter(handler);
        }

        getLogger().info("WorldAtlas ready for world '" + worldName + "', existing tiles: " + tileStore.listTiles(worldName).size());

        if (autoBackfill) {
            Bukkit.getScheduler().runTaskLater(this, () -> {
                World w = Bukkit.getWorld(worldName);
                if (w == null) {
                    return;
                }
                Location spawn = w.getSpawnLocation();
                int spawnRx = TileStore.tileCoord(spawn.getBlockX() >> 4);
                int spawnRz = TileStore.tileCoord(spawn.getBlockZ() >> 4);
                int queued = renderManager.startMcaScan(w, false, spawnRx, spawnRz);
                if (queued > 0) {
                    getLogger().info("Auto-backfill started for " + queued + " missing .mca regions in '" + worldName + "'");
                }
            }, 40L);
        }
    }

    private void refreshPlayers() {
        World world = Bukkit.getWorld(worldName);
        if (world != null) {
            Location spawn = world.getSpawnLocation();
            httpServer.setSpawn(spawn.getBlockX(), spawn.getBlockZ());
        }
        StringBuilder sb = new StringBuilder(128);
        sb.append('[');
        boolean first = true;
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().getName().equals(worldName)) {
                continue;
            }
            if (!first) sb.append(',');
            first = false;
            Location l = p.getLocation();
            sb.append("{\"name\":\"").append(MarkerReader.esc(p.getName()))
                    .append("\",\"x\":").append(Math.round(l.getX() * 10.0) / 10.0)
                    .append(",\"y\":").append(Math.round(l.getY() * 10.0) / 10.0)
                    .append(",\"z\":").append(Math.round(l.getZ() * 10.0) / 10.0)
                    .append(",\"yaw\":").append(Math.round(l.getYaw())).append('}');
        }
        sb.append(']');
        httpServer.setPlayersJson(sb.toString());
    }

    private void refreshMarkers() {
        httpServer.setMarkersJson(markerReader.read(worldName).toJson());
    }

    private void refreshMarkersAsync() {
        Bukkit.getScheduler().runTaskAsynchronously(this, this::refreshMarkers);
    }

    @Override
    public void onDisable() {
        if (playerTask != null) {
            playerTask.cancel();
            playerTask = null;
        }
        if (markerTask != null) {
            markerTask.cancel();
            markerTask = null;
        }
        if (httpServer != null) {
            httpServer.stop();
        }
        if (renderManager != null) {
            renderManager.shutdown();
        }
    }
}

