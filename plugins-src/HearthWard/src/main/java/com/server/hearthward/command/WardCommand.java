package com.server.hearthward.command;

import com.server.hearthward.model.BlockPos;
import com.server.hearthward.model.Ward;
import com.server.hearthward.scanner.BukkitVoxelGrid;
import com.server.hearthward.scanner.EnclosureScanner;
import com.server.hearthward.scanner.EnclosureScanner.Limits;
import com.server.hearthward.scanner.EnclosureScanner.ScanResult;
import com.server.hearthward.storage.WardRegistry;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.OfflinePlayer;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitTask;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Handles {@code /ward} commands (cast, confirm, remove, info, list, show, trust, untrust).
 */
public final class WardCommand implements CommandExecutor, TabCompleter {

    private static final List<String> SUBCOMMANDS =
            List.of("cast", "confirm", "remove", "info", "list", "show", "trust", "untrust", "help");
    private static final int MAX_OUTLINE_POINTS = 150;

    private record PendingCast(Ward ward, long expiresAt) {
    }

    private final JavaPlugin plugin;
    private final WardRegistry registry;
    private final Limits limits;
    private final int maxWardsPerPlayer;
    private final long confirmTimeoutMs;
    private final String superadminName;

    private final Map<UUID, PendingCast> pending = new ConcurrentHashMap<>();
    private final Set<BukkitTask> activeVisualizers = ConcurrentHashMap.newKeySet();

    public WardCommand(JavaPlugin plugin, WardRegistry registry, Limits limits,
                       int maxWardsPerPlayer, int confirmTimeoutSeconds, String superadminName) {
        this.plugin = plugin;
        this.registry = registry;
        this.limits = limits;
        this.maxWardsPerPlayer = maxWardsPerPlayer;
        this.confirmTimeoutMs = Math.max(10, confirmTimeoutSeconds) * 1000L;
        this.superadminName = superadminName;
    }

    public void shutdown() {
        for (BukkitTask task : activeVisualizers) {
            task.cancel();
        }
        activeVisualizers.clear();
        pending.clear();
    }

    private boolean isSuperadmin(CommandSender sender) {
        return sender.hasPermission("hearthward.bypass")
                || (superadminName != null && superadminName.equalsIgnoreCase(sender.getName()));
    }

    private boolean canCast(CommandSender sender) {
        return sender.hasPermission("hearthward.cast") || isSuperadmin(sender);
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        String sub = args[0].toLowerCase(Locale.ROOT);
        switch (sub) {
            case "cast" -> handleCast(sender, args);
            case "confirm" -> handleConfirm(sender);
            case "remove" -> handleRemove(sender, args);
            case "info" -> handleInfo(sender);
            case "list" -> handleList(sender, args);
            case "show" -> handleShow(sender);
            case "trust" -> handleTrust(sender, args, true);
            case "untrust" -> handleTrust(sender, args, false);
            default -> sendHelp(sender);
        }
        return true;
    }

    private void handleCast(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игроку.");
            return;
        }
        if (!canCast(player)) {
            player.sendMessage(Component.text("Заклинание оберега доступно только операторам.", NamedTextColor.RED));
            return;
        }
        if (!isSuperadmin(player) && registry.byOwner(player.getUniqueId()).size() >= maxWardsPerPlayer) {
            player.sendMessage(Component.text(
                    "Достигнут лимит оберегов на игрока: " + maxWardsPerPlayer + ".", NamedTextColor.RED));
            return;
        }

        String rawName = args.length >= 2 ? String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length)).trim()
                : "Дом #" + (registry.byOwner(player.getUniqueId()).size() + 1);
        if (rawName.length() > 32) {
            rawName = rawName.substring(0, 32);
        }

        Location loc = player.getLocation();
        World world = player.getWorld();
        BukkitVoxelGrid grid = new BukkitVoxelGrid(world);
        ScanResult result = EnclosureScanner.scan(grid, loc.getBlockX(), loc.getBlockY(), loc.getBlockZ(), limits);

        if (!result.ok()) {
            player.sendMessage(Component.text("Не удалось наложить оберег: " + result.message(), NamedTextColor.RED));
            if (result.leakPos() != null) {
                showPoints(player, world, List.of(result.leakPos()), Particle.FLAME, 10);
            }
            return;
        }

        Ward candidate = new Ward(
                registry.nextId(player.getName()), rawName,
                player.getUniqueId(), player.getName(), world.getName(),
                result.minX(), result.minY(), result.minZ(),
                result.maxX(), result.maxY(), result.maxZ(),
                result.voxels(), result.blockCount(), result.roomCount(),
                System.currentTimeMillis(), new HashMap<>());

        Optional<Ward> overlap = registry.findOverlapping(candidate);
        if (overlap.isPresent()) {
            Ward o = overlap.get();
            player.sendMessage(Component.text(
                    "Строение пересекается с оберегом «" + o.name() + "» (владелец: " + o.ownerName() + ").",
                    NamedTextColor.RED));
            return;
        }

        pending.put(player.getUniqueId(), new PendingCast(candidate, System.currentTimeMillis() + confirmTimeoutMs));
        showPoints(player, world, candidate.outlineSample(MAX_OUTLINE_POINTS), Particle.END_ROD, 16);

        player.sendMessage(Component.text(
                "Обнаружено строение «" + candidate.name() + "»: "
                        + candidate.roomCount() + " комн., " + candidate.blockCount() + " блоков ("
                        + candidate.sizeX() + "×" + candidate.sizeY() + "×" + candidate.sizeZ() + "). "
                        + "Контур подсвечен частицами.", NamedTextColor.LIGHT_PURPLE));
        player.sendMessage(Component.text("[Наложить оберег]", NamedTextColor.GREEN)
                .clickEvent(ClickEvent.runCommand("/ward confirm"))
                .append(Component.text(" — или напиши /ward confirm (действует "
                        + (confirmTimeoutMs / 1000) + " с).", NamedTextColor.GRAY)));
    }

    private void handleConfirm(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игроку.");
            return;
        }
        PendingCast p = pending.remove(player.getUniqueId());
        if (p == null || System.currentTimeMillis() > p.expiresAt()) {
            player.sendMessage(Component.text("Нет активного сканирования. Сначала выполни /ward cast [название].",
                    NamedTextColor.RED));
            return;
        }
        Optional<Ward> overlap = registry.findOverlapping(p.ward());
        if (overlap.isPresent()) {
            player.sendMessage(Component.text("Строение уже пересекается с оберегом «" + overlap.get().name() + "».",
                    NamedTextColor.RED));
            return;
        }
        try {
            registry.add(p.ward());
        } catch (IOException e) {
            plugin.getLogger().warning("Failed to save ward " + p.ward().id() + ": " + e.getMessage());
            player.sendMessage(Component.text("Ошибка сохранения оберега: " + e.getMessage(), NamedTextColor.RED));
            return;
        }
        World world = Bukkit.getWorld(p.ward().worldName());
        if (world != null) {
            showPoints(player, world, p.ward().outlineSample(MAX_OUTLINE_POINTS), Particle.ENCHANT, 12);
        }
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_ACTIVATE, 0.8f, 1.2f);
        player.sendMessage(Component.text(
                "Оберег «" + p.ward().name() + "» наложен! Ломать и брать вещи внутри можете только вы"
                        + " (и " + superadminName + "). Добавить друга: /ward trust <ник>.", NamedTextColor.GREEN));
    }

    private void handleRemove(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            if (args.length < 2) {
                sender.sendMessage("Использование: /ward remove <название или id>");
                return;
            }
            String q = String.join(" ", java.util.Arrays.copyOfRange(args, 1, args.length));
            Optional<Ward> found = registry.byName(q);
            if (found.isEmpty()) {
                sender.sendMessage("Оберег не найден: " + q);
                return;
            }
            registry.remove(found.get().id());
            sender.sendMessage("Оберег снят: " + found.get().name() + " (" + found.get().ownerName() + ")");
            return;
        }

        Ward target = findTargetWard(player, args, 1);
        if (target == null) {
            player.sendMessage(Component.text("Оберег не найден. Встань внутри него или укажи название.",
                    NamedTextColor.RED));
            return;
        }
        if (!target.canManage(player.getUniqueId(), player.getName(),
                player.hasPermission("hearthward.bypass"), superadminName)) {
            player.sendMessage(Component.text("Снять этот оберег может только владелец (" + target.ownerName()
                    + ") или " + superadminName + ".", NamedTextColor.RED));
            return;
        }
        registry.remove(target.id());
        player.playSound(player.getLocation(), Sound.BLOCK_BEACON_DEACTIVATE, 0.8f, 1.0f);
        player.sendMessage(Component.text("Оберег «" + target.name() + "» снят.", NamedTextColor.YELLOW));
    }

    private void handleInfo(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игроку.");
            return;
        }
        Location loc = player.getLocation();
        Ward ward = registry.findAt(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (ward == null) {
            player.sendMessage(Component.text("Здесь нет оберега.", NamedTextColor.GRAY));
            return;
        }
        String trustedNames = ward.trustedView().isEmpty()
                ? "нет"
                : String.join(", ", ward.trustedView().values());
        player.sendMessage(Component.text("Оберег «" + ward.name() + "» (id: " + ward.id() + ")",
                NamedTextColor.LIGHT_PURPLE));
        player.sendMessage(Component.text("Владелец: " + ward.ownerName()
                + " | Комнат: " + ward.roomCount()
                + " | Блоков: " + ward.blockCount(), NamedTextColor.WHITE));
        player.sendMessage(Component.text("Доверенные: " + trustedNames, NamedTextColor.GRAY));
    }

    private void handleList(CommandSender sender, String[] args) {
        boolean showAll = args.length >= 2 && args[1].equalsIgnoreCase("all") && isSuperadmin(sender);
        Collection<Ward> wards;
        if (!(sender instanceof Player player) || showAll || isSuperadmin(sender)) {
            wards = registry.all();
        } else {
            wards = registry.byOwner(player.getUniqueId());
        }
        if (wards.isEmpty()) {
            sender.sendMessage(Component.text("Защищённых строений пока нет.", NamedTextColor.GRAY));
            return;
        }
        sender.sendMessage(Component.text("Защищённые строения (" + wards.size() + "):", NamedTextColor.LIGHT_PURPLE));
        for (Ward w : wards) {
            BlockPos c = w.center();
            sender.sendMessage(Component.text("• «" + w.name() + "» (" + w.ownerName() + ") — "
                    + w.worldName() + " [" + c.x() + ", " + c.y() + ", " + c.z() + "], "
                    + w.blockCount() + " бл.", NamedTextColor.WHITE));
        }
    }

    private void handleShow(CommandSender sender) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игроку.");
            return;
        }
        Location loc = player.getLocation();
        Ward ward = registry.findAt(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
        if (ward == null) {
            player.sendMessage(Component.text("Встань внутри защищённого строения.", NamedTextColor.RED));
            return;
        }
        showPoints(player, player.getWorld(), ward.outlineSample(MAX_OUTLINE_POINTS), Particle.END_ROD, 16);
        player.sendMessage(Component.text("Границы оберега «" + ward.name() + "» подсвечены.", NamedTextColor.LIGHT_PURPLE));
    }

    private void handleTrust(CommandSender sender, String[] args, boolean add) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Команда доступна только игроку.");
            return;
        }
        if (args.length < 2) {
            player.sendMessage(Component.text("Использование: /ward " + (add ? "trust" : "untrust") + " <ник>",
                    NamedTextColor.RED));
            return;
        }
        Ward ward = registry.findAt(player.getWorld().getName(),
                player.getLocation().getBlockX(), player.getLocation().getBlockY(), player.getLocation().getBlockZ());
        if (ward == null) {
            player.sendMessage(Component.text("Встань внутри своего защищённого строения.", NamedTextColor.RED));
            return;
        }
        if (!ward.canManage(player.getUniqueId(), player.getName(),
                player.hasPermission("hearthward.bypass"), superadminName)) {
            player.sendMessage(Component.text("Управлять доступом может только владелец или " + superadminName + ".",
                    NamedTextColor.RED));
            return;
        }
        String targetName = args[1];
        if (add) {
            Player online = Bukkit.getPlayerExact(targetName);
            UUID uuid;
            String actualName;
            if (online != null) {
                uuid = online.getUniqueId();
                actualName = online.getName();
            } else {
                OfflinePlayer offline = Bukkit.getOfflinePlayer(targetName);
                uuid = offline.getUniqueId();
                actualName = offline.getName() != null ? offline.getName() : targetName;
            }
            ward.addTrusted(uuid, actualName);
            try {
                registry.save(ward);
            } catch (IOException e) {
                player.sendMessage(Component.text("Ошибка сохранения: " + e.getMessage(), NamedTextColor.RED));
                return;
            }
            player.sendMessage(Component.text("Игрок " + actualName + " добавлен в оберег «" + ward.name() + "».",
                    NamedTextColor.GREEN));
        } else {
            if (!ward.removeTrustedByName(targetName)) {
                player.sendMessage(Component.text("Игрок " + targetName + " не найден в списке доверенных.",
                        NamedTextColor.YELLOW));
                return;
            }
            try {
                registry.save(ward);
            } catch (IOException e) {
                player.sendMessage(Component.text("Ошибка сохранения: " + e.getMessage(), NamedTextColor.RED));
                return;
            }
            player.sendMessage(Component.text("Игрок " + targetName + " удалён из оберега «" + ward.name() + "».",
                    NamedTextColor.YELLOW));
        }
    }

    private Ward findTargetWard(Player player, String[] args, int nameIdx) {
        if (args.length > nameIdx) {
            String query = String.join(" ", java.util.Arrays.copyOfRange(args, nameIdx, args.length));
            Optional<Ward> own = registry.byNameForOwner(player.getUniqueId(), query);
            if (own.isPresent()) {
                return own.get();
            }
            if (isSuperadmin(player)) {
                return registry.byName(query).orElse(null);
            }
            return null;
        }
        Location loc = player.getLocation();
        return registry.findAt(loc.getWorld().getName(), loc.getBlockX(), loc.getBlockY(), loc.getBlockZ());
    }

    private void showPoints(Player player, World world, List<BlockPos> points, Particle particle, int ticksCount) {
        if (points.isEmpty()) {
            return;
        }
        final int[] left = {ticksCount};
        final BukkitTask[] ref = new BukkitTask[1];
        ref[0] = Bukkit.getScheduler().runTaskTimer(plugin, () -> {
            if (left[0]-- <= 0 || !player.isOnline() || !player.getWorld().equals(world)) {
                if (ref[0] != null) {
                    ref[0].cancel();
                    activeVisualizers.remove(ref[0]);
                }
                return;
            }
            for (BlockPos p : points) {
                player.spawnParticle(particle, p.x() + 0.5, p.y() + 0.5, p.z() + 0.5, 1, 0, 0, 0, 0);
            }
        }, 0L, 10L);
        activeVisualizers.add(ref[0]);
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(Component.text("HearthWard — защита замкнутых строений:", NamedTextColor.LIGHT_PURPLE));
        sender.sendMessage(Component.text("/ward cast [название] — просканировать строение (нужно быть внутри под крышей)", NamedTextColor.WHITE));
        sender.sendMessage(Component.text("/ward confirm — наложить оберег", NamedTextColor.WHITE));
        sender.sendMessage(Component.text("/ward info — информация об обереге", NamedTextColor.WHITE));
        sender.sendMessage(Component.text("/ward show — подсветить границы оберега", NamedTextColor.WHITE));
        sender.sendMessage(Component.text("/ward list — список ваших оберегов", NamedTextColor.WHITE));
        sender.sendMessage(Component.text("/ward trust|untrust <ник> — добавить/убрать друга", NamedTextColor.WHITE));
        sender.sendMessage(Component.text("/ward remove [название] — снять оберег", NamedTextColor.WHITE));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (args.length == 1) {
            String prefix = args[0].toLowerCase(Locale.ROOT);
            return SUBCOMMANDS.stream().filter(s -> s.startsWith(prefix)).toList();
        }
        if (args.length == 2 && (args[0].equalsIgnoreCase("trust") || args[0].equalsIgnoreCase("untrust"))) {
            String prefix = args[1].toLowerCase(Locale.ROOT);
            List<String> names = new ArrayList<>();
            for (Player p : Bukkit.getOnlinePlayers()) {
                if (p.getName().toLowerCase(Locale.ROOT).startsWith(prefix)) {
                    names.add(p.getName());
                }
            }
            return names;
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("remove") && sender instanceof Player player) {
            Collection<Ward> wards = isSuperadmin(player) ? registry.all() : registry.byOwner(player.getUniqueId());
            String prefix = args[1].toLowerCase(Locale.ROOT);
            return wards.stream().map(Ward::name).filter(n -> n.toLowerCase(Locale.ROOT).startsWith(prefix)).toList();
        }
        return List.of();
    }
}

