package com.server.worldatlas.command;

import com.server.worldatlas.markers.MarkerReader;
import com.server.worldatlas.render.RenderManager;
import com.server.worldatlas.render.TileStore;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;

import java.util.List;
import java.util.Locale;

/** Handles {@code /atlas status|render [radius|landmarks|missing|all]|stop|reload}. */
public final class AtlasCommand implements CommandExecutor, TabCompleter {

    private final String worldName;
    private final TileStore tileStore;
    private final RenderManager renderer;
    private final MarkerReader markerReader;
    private final Runnable reloadMarkers;

    public AtlasCommand(String worldName, TileStore tileStore, RenderManager renderer,
                        MarkerReader markerReader, Runnable reloadMarkers) {
        this.worldName = worldName;
        this.tileStore = tileStore;
        this.renderer = renderer;
        this.markerReader = markerReader;
        this.reloadMarkers = reloadMarkers;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("worldatlas.admin")) {
            sender.sendMessage("Недостаточно прав (worldatlas.admin).");
            return true;
        }
        String sub = args.length == 0 ? "status" : args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "status" -> {
                int tiles = tileStore.listTiles(worldName).size();
                String scan = renderer.mcaScanning()
                        ? renderer.mcaRegionsDone() + "/" + renderer.mcaRegionsTotal()
                        : "idle";
                sender.sendMessage("WorldAtlas (" + worldName + "): тайлов=" + tiles
                        + ", отрендерено чанков=" + renderer.totalRendered()
                        + ", live-очередь=" + renderer.dirtyQueueSize()
                        + ", scan=" + scan
                        + ", backfill=" + renderer.backfillDone() + "/" + renderer.backfillTotal()
                        + " (осталось " + renderer.backfillRemaining() + ")");
            }
            case "render" -> handleRender(sender, args);
            case "stop" -> {
                int dropped = renderer.cancelBackfill();
                tileStore.flushDirty();
                sender.sendMessage("Фоновый рендер остановлен (сброшено чанков: " + dropped + "), тайлы сохранены.");
            }
            case "reload" -> {
                reloadMarkers.run();
                sender.sendMessage("Маркеры и конфигурация карты обновлены.");
            }
            default -> sender.sendMessage("Использование: /atlas <status|render [radius|landmarks|missing|all]|stop|reload>");
        }
        return true;
    }

    private void handleRender(CommandSender sender, String[] args) {
        World world = Bukkit.getWorld(worldName);
        if (world == null) {
            sender.sendMessage("Мир не найден: " + worldName);
            return;
        }
        String mode = args.length >= 2 ? args[1].toLowerCase(Locale.ROOT) : "landmarks";
        if (mode.equals("all") || mode.equals("missing")) {
            boolean overwrite = mode.equals("all");
            Location spawn = world.getSpawnLocation();
            int spawnRx = TileStore.tileCoord(spawn.getBlockX() >> 4);
            int spawnRz = TileStore.tileCoord(spawn.getBlockZ() >> 4);
            int queued = renderer.startMcaScan(world, overwrite, spawnRx, spawnRz);
            if (queued == 0) {
                sender.sendMessage(overwrite
                        ? "Регионы .mca не найдены для мира '" + worldName + "'."
                        : "Все регионы .mca уже отрендерены.");
            } else {
                sender.sendMessage("Запущен фоновый .mca-рендер (" + (overwrite ? "все" : "недостающие")
                        + "): " + queued + " регионов от спавна (без нагрузки на TPS).");
            }
            return;
        }
        if (mode.equals("landmarks")) {
            int added = 0;
            Location spawn = world.getSpawnLocation();
            added += renderer.enqueueRadius(world, spawn.getBlockX() >> 4, spawn.getBlockZ() >> 4, 8);
            MarkerReader.Snapshot snap = markerReader.read(worldName);
            for (MarkerReader.PointMarker b : snap.buildings()) {
                added += renderer.enqueueRadius(world, b.x() >> 4, b.z() >> 4, 6);
            }
            for (MarkerReader.PointMarker t : snap.taverns()) {
                added += renderer.enqueueRadius(world, t.x() >> 4, t.z() >> 4, 4);
            }
            for (MarkerReader.WardMarker w : snap.wards()) {
                int cx = ((w.minX() + w.maxX()) / 2) >> 4;
                int cz = ((w.minZ() + w.maxZ()) / 2) >> 4;
                added += renderer.enqueueRadius(world, cx, cz, 4);
            }
            sender.sendMessage("Запущен рендер спавна, памятников, таверн и оберегов: +" + added + " чанков.");
            return;
        }
        int radiusChunks;
        try {
            radiusChunks = Math.max(1, Math.min(64, Integer.parseInt(mode)));
        } catch (NumberFormatException e) {
            sender.sendMessage("Укажи радиус в чанках (1..64), landmarks, missing или all.");
            return;
        }
        Location center = (sender instanceof Player p && p.getWorld().equals(world))
                ? p.getLocation() : world.getSpawnLocation();
        int added = renderer.enqueueRadius(world, center.getBlockX() >> 4, center.getBlockZ() >> 4, radiusChunks);
        sender.sendMessage("Запущен рендер радиусом " + radiusChunks + " чанков: +" + added + " чанков.");
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String p = args[0].toLowerCase(Locale.ROOT);
            return List.of("status", "render", "stop", "reload").stream().filter(s -> s.startsWith(p)).toList();
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("render")) {
            String p = args[1].toLowerCase(Locale.ROOT);
            return List.of("landmarks", "missing", "all", "8", "16", "32").stream().filter(s -> s.startsWith(p)).toList();
        }
        return List.of();
    }
}

