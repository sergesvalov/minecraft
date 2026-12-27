package com.server.greatbuildings;

import com.server.greatbuildings.buildings.BuildingCatalog;
import com.server.greatbuildings.command.GbCommand;
import com.server.greatbuildings.engine.BuildManager;
import com.server.greatbuildings.engine.SeatManager;
import com.server.greatbuildings.faith.FaithManager;
import com.server.greatbuildings.storage.BuildingRegistry;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * Великие здания мира: famous buildings at 1:1 scale, built in front of the superadmin on command.
 * Building and teleporting are limited to {@code greatbuildings.build}.
 */
public final class GreatBuildingsPlugin extends JavaPlugin {

    private BuildManager buildManager;
    private SeatManager seatManager;
    private FaithManager faithManager;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        BuildingCatalog catalog = new BuildingCatalog();
        BuildingRegistry registry = new BuildingRegistry(getDataFolder(), getLogger());
        seatManager = new SeatManager(this);
        getServer().getPluginManager().registerEvents(seatManager, this);
        buildManager = new BuildManager(this, catalog, registry, seatManager);
        faithManager = new FaithManager(this, registry, catalog);
        getServer().getPluginManager().registerEvents(faithManager, this);
        faithManager.start();

        var command = getCommand("greatbuildings");
        if (command != null) {
            GbCommand handler = new GbCommand(catalog, registry, buildManager, faithManager);
            command.setExecutor(handler);
            command.setTabCompleter(handler);
        }
    }

    @Override
    public void onDisable() {
        if (faithManager != null) {
            faithManager.stop();
        }
        if (seatManager != null) {
            seatManager.removeSeats();
        }
        if (buildManager != null) {
            buildManager.shutdown();
        }
    }
}
