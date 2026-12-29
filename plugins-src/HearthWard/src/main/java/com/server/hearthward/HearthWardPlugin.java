package com.server.hearthward;

import com.server.hearthward.command.WardCommand;
import com.server.hearthward.listener.ProtectionListener;
import com.server.hearthward.scanner.EnclosureScanner.Limits;
import com.server.hearthward.storage.WardRegistry;
import org.bukkit.plugin.java.JavaPlugin;

/**
 * HearthWard: protects closed roofed buildings cast by any OP; only owner, trusted players, and superadmin papa bypass.
 */
public final class HearthWardPlugin extends JavaPlugin {

    private WardCommand wardCommand;

    @Override
    public void onEnable() {
        saveDefaultConfig();

        int maxInterior = Math.max(16, getConfig().getInt("max-interior-blocks", 15_000));
        int maxSpanXZ = Math.max(8, getConfig().getInt("max-span-xz", 64));
        int maxSpanY = Math.max(8, getConfig().getInt("max-span-y", 48));
        int maxRoofScan = Math.max(4, getConfig().getInt("max-roof-scan-up", 32));
        int roofExt = Math.max(0, getConfig().getInt("roof-extension-layers", 2));
        int maxPerPlayer = Math.max(1, getConfig().getInt("max-wards-per-player", 5));
        int confirmSec = Math.max(10, getConfig().getInt("confirm-timeout-seconds", 60));
        String superadmin = getConfig().getString("superadmin-name", "papa");

        Limits limits = new Limits(maxInterior, maxSpanXZ, maxSpanY, maxRoofScan, roofExt);
        WardRegistry registry = new WardRegistry(getDataFolder().toPath(), getLogger());
        registry.loadAll();

        getServer().getPluginManager().registerEvents(new ProtectionListener(registry, superadmin), this);

        wardCommand = new WardCommand(this, registry, limits, maxPerPlayer, confirmSec, superadmin);
        var cmd = getCommand("ward");
        if (cmd != null) {
            cmd.setExecutor(wardCommand);
            cmd.setTabCompleter(wardCommand);
        }

        getLogger().info("Loaded " + registry.all().size() + " ward(s).");
    }

    @Override
    public void onDisable() {
        if (wardCommand != null) {
            wardCommand.shutdown();
        }
    }
}

