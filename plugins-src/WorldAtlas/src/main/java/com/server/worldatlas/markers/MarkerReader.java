package com.server.worldatlas.markers;

import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

/**
 * Read-only aggregator of markers from GreatBuildings, HalloumiTrader, and HearthWard.
 * Zero coupling to those plugin classes — reads their documented on-disk formats directly.
 */
public final class MarkerReader {

    private static final Map<String, String> BUILDING_TITLES = Map.ofEntries(
            Map.entry("svetitskhoveli", "Светицховели"),
            Map.entry("bagrati", "Храм Баграта"),
            Map.entry("paphos", "Пафосский замок"),
            Map.entry("kourion", "Амфитеатр Куриона"),
            Map.entry("apollo", "Аполлон Гилат"),
            Map.entry("temple", "Иерусалимский храм"),
            Map.entry("eustolios", "Дом Евстолия"),
            Map.entry("gladiators", "Дом гладиаторов"),
            Map.entry("judeanshop", "Иудейская лавка"),
            Map.entry("tombs", "Гробницы царей")
    );

    public record PointMarker(String id, String name, String world, int x, int y, int z) {
    }

    public record WardMarker(String id, String name, String owner, String world,
                             int minX, int minZ, int maxX, int maxZ) {
    }

    public record Snapshot(List<PointMarker> buildings, List<PointMarker> taverns, List<WardMarker> wards) {
        public String toJson() {
            StringBuilder sb = new StringBuilder(1024);
            sb.append("{\"buildings\":[");
            for (int i = 0; i < buildings.size(); i++) {
                if (i > 0) sb.append(',');
                PointMarker m = buildings.get(i);
                sb.append("{\"id\":\"").append(esc(m.id()))
                        .append("\",\"name\":\"").append(esc(m.name()))
                        .append("\",\"x\":").append(m.x())
                        .append(",\"y\":").append(m.y())
                        .append(",\"z\":").append(m.z()).append('}');
            }
            sb.append("],\"taverns\":[");
            for (int i = 0; i < taverns.size(); i++) {
                if (i > 0) sb.append(',');
                PointMarker m = taverns.get(i);
                sb.append("{\"name\":\"").append(esc(m.name()))
                        .append("\",\"x\":").append(m.x())
                        .append(",\"y\":").append(m.y())
                        .append(",\"z\":").append(m.z()).append('}');
            }
            sb.append("],\"wards\":[");
            for (int i = 0; i < wards.size(); i++) {
                if (i > 0) sb.append(',');
                WardMarker w = wards.get(i);
                sb.append("{\"id\":\"").append(esc(w.id()))
                        .append("\",\"name\":\"").append(esc(w.name()))
                        .append("\",\"owner\":\"").append(esc(w.owner()))
                        .append("\",\"minX\":").append(w.minX())
                        .append(",\"minZ\":").append(w.minZ())
                        .append(",\"maxX\":").append(w.maxX())
                        .append(",\"maxZ\":").append(w.maxZ()).append('}');
            }
            sb.append("]}");
            return sb.toString();
        }
    }

    private final Path pluginsDir;

    public MarkerReader(Path pluginsDir) {
        this.pluginsDir = pluginsDir;
    }

    public Snapshot read(String worldName) {
        return new Snapshot(
                readBuildings(worldName),
                readTaverns(worldName),
                readWards(worldName)
        );
    }

    private List<PointMarker> readBuildings(String worldName) {
        List<PointMarker> raw = new ArrayList<>();
        Path file = pluginsDir.resolve("GreatBuildings").resolve("buildings.txt");
        if (!Files.exists(file)) {
            return raw;
        }
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] p = t.split(",");
                if (p.length < 5) continue;
                String id = p[0].trim().toLowerCase(Locale.ROOT);
                String w = p[1].trim();
                if (!w.equals(worldName)) continue;
                int x = Integer.parseInt(p[2].trim());
                int y = Integer.parseInt(p[3].trim());
                int z = Integer.parseInt(p[4].trim());
                String title = BUILDING_TITLES.getOrDefault(id, id);
                raw.add(new PointMarker(id, title, w, x, y, z));
            }
        } catch (IOException | NumberFormatException ignored) {
        }
        // Deduplicate repeated rebuilds of the same building within 25 blocks (keep latest).
        List<PointMarker> dedup = new ArrayList<>();
        for (PointMarker m : raw) {
            dedup.removeIf(prev -> prev.id().equals(m.id())
                    && Math.abs(prev.x() - m.x()) <= 25 && Math.abs(prev.z() - m.z()) <= 25);
            dedup.add(m);
        }
        return dedup;
    }

    private List<PointMarker> readTaverns(String worldName) {
        List<PointMarker> result = new ArrayList<>();
        Path file = pluginsDir.resolve("HalloumiTrader").resolve("taverns.txt");
        if (!Files.exists(file)) {
            return result;
        }
        int num = 1;
        try {
            for (String line : Files.readAllLines(file, StandardCharsets.UTF_8)) {
                String t = line.trim();
                if (t.isEmpty() || t.startsWith("#")) continue;
                String[] p = t.split(",");
                if (p.length < 6) continue;
                String w = p[0].trim();
                String state = p[5].trim().toLowerCase(Locale.ROOT);
                if (!w.equals(worldName) || !state.equals("inn")) continue;
                int x = Integer.parseInt(p[1].trim()) + 15;
                int y = Integer.parseInt(p[2].trim());
                int z = Integer.parseInt(p[3].trim()) + 12;
                result.add(new PointMarker("tavern_" + num, "Таверна #" + num, w, x, y, z));
                num++;
            }
        } catch (IOException | NumberFormatException ignored) {
        }
        return result;
    }

    private List<WardMarker> readWards(String worldName) {
        List<WardMarker> result = new ArrayList<>();
        Path dir = pluginsDir.resolve("HearthWard").resolve("wards");
        if (!Files.isDirectory(dir)) {
            return result;
        }
        try (Stream<Path> stream = Files.list(dir)) {
            for (Path file : stream.filter(p -> p.toString().endsWith(".ward")).toList()) {
                WardMarker wm = readWardHeader(file);
                if (wm != null && wm.world().equals(worldName)) {
                    result.add(wm);
                }
            }
        } catch (IOException ignored) {
        }
        return result;
    }

    private static WardMarker readWardHeader(Path file) {
        try (DataInputStream in = new DataInputStream(new GZIPInputStream(Files.newInputStream(file)))) {
            if (!"HWRD".equals(in.readUTF())) return null;
            if (in.readInt() != 1) return null;
            String id = in.readUTF();
            String name = in.readUTF();
            in.readLong(); // ownerUuid msb
            in.readLong(); // ownerUuid lsb
            String owner = in.readUTF();
            String world = in.readUTF();
            int minX = in.readInt();
            in.readInt(); // minY
            int minZ = in.readInt();
            int maxX = in.readInt();
            in.readInt(); // maxY
            int maxZ = in.readInt();
            return new WardMarker(id, name, owner, world, minX, minZ, maxX, maxZ);
        } catch (IOException e) {
            return null;
        }
    }

    public static String esc(String s) {
        if (s == null) return "";
        StringBuilder sb = new StringBuilder(s.length() + 4);
        for (int i = 0; i < s.length(); i++) {
            char c = s.charAt(i);
            switch (c) {
                case '"' -> sb.append("\\\"");
                case '\\' -> sb.append("\\\\");
                case '\n' -> sb.append("\\n");
                case '\r' -> sb.append("\\r");
                case '\t' -> sb.append("\\t");
                default -> {
                    if (c < 0x20) {
                        sb.append(String.format("\\u%04x", (int) c));
                    } else {
                        sb.append(c);
                    }
                }
            }
        }
        return sb.toString();
    }
}

