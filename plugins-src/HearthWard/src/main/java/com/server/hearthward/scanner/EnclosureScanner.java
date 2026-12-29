package com.server.hearthward.scanner;

import com.server.hearthward.model.BlockPos;
import com.server.hearthward.model.VoxelGrid;
import com.server.hearthward.model.VoxelGrid.CellKind;

import java.util.ArrayDeque;
import java.util.BitSet;
import java.util.HashSet;
import java.util.Queue;
import java.util.Set;

/**
 * Finds a closed roofed building starting from a point inside it using multi-room 3D BFS.
 *
 * <p>Internal doors/trapdoors/gates that lead to another enclosed roofed room are traversed and merged;
 * doors that lead to open sky or outside the scan limits are treated as exterior doors and stop expansion.
 */
public final class EnclosureScanner {

    private static final int[][] DIRS_6 = {
            {1, 0, 0}, {-1, 0, 0},
            {0, 1, 0}, {0, -1, 0},
            {0, 0, 1}, {0, 0, -1}
    };

    public record Limits(
            int maxInteriorBlocks,
            int maxSpanXZ,
            int maxSpanY,
            int maxRoofScanUp,
            int roofExtensionLayers
    ) {
        public static Limits defaults() {
            return new Limits(15_000, 64, 48, 32, 2);
        }
    }

    public enum ErrorCode {
        NONE,
        NOT_INSIDE,
        SKY_LEAK,
        TOO_LARGE,
        TOO_SMALL,
        NO_MANMADE_SHELL
    }

    public record ScanResult(
            boolean ok,
            ErrorCode errorCode,
            String message,
            BlockPos leakPos,
            int minX, int minY, int minZ,
            int maxX, int maxY, int maxZ,
            BitSet voxels,
            int blockCount,
            int roomCount
    ) {
        static ScanResult fail(ErrorCode code, String message, BlockPos leakPos) {
            return new ScanResult(false, code, message, leakPos, 0, 0, 0, 0, 0, 0, null, 0, 0);
        }
    }

    private EnclosureScanner() {
    }

    public static ScanResult scan(VoxelGrid grid, int startX, int startY, int startZ, Limits limits) {
        BlockPos start = new BlockPos(startX, startY, startZ);
        if (grid.kindAt(start.x(), start.y(), start.z()) != CellKind.INTERIOR) {
            BlockPos up = new BlockPos(startX, startY + 1, startZ);
            if (up.y() <= grid.maxY() && grid.kindAt(up.x(), up.y(), up.z()) == CellKind.INTERIOR) {
                start = up;
            } else {
                return ScanResult.fail(ErrorCode.NOT_INSIDE,
                        "Встань внутри помещения (в свободном пространстве под крышей).", start);
            }
        }

        Set<BlockPos> allInterior = new HashSet<>();
        Set<BlockPos> allPortals = new HashSet<>();
        int[] bounds = {start.x(), start.y(), start.z(), start.x(), start.y(), start.z()};

        // 1. Flood the starting room — must be fully enclosed with a roof above every interior cell.
        RoomFlood first = floodRoom(grid, start, allInterior, bounds, limits);
        if (!first.ok) {
            return ScanResult.fail(first.errorCode, first.message, first.leakPos);
        }
        allInterior.addAll(first.cells);
        bounds = first.bounds;
        allPortals.addAll(first.portals);
        int roomCount = 1;

        // 2. Multi-room expansion across doors/trapdoors/gates.
        Queue<BlockPos> portalQueue = new ArrayDeque<>(first.portals);
        Set<BlockPos> processedPortals = new HashSet<>(first.portals);

        while (!portalQueue.isEmpty()) {
            BlockPos portal = portalQueue.poll();
            for (int[] d : DIRS_6) {
                int nx = portal.x() + d[0];
                int ny = portal.y() + d[1];
                int nz = portal.z() + d[2];
                if (ny < grid.minY() || ny > grid.maxY()) {
                    continue;
                }
                if (grid.kindAt(nx, ny, nz) != CellKind.INTERIOR) {
                    continue;
                }
                BlockPos neighbor = new BlockPos(nx, ny, nz);
                if (allInterior.contains(neighbor)) {
                    continue;
                }
                RoomFlood next = floodRoom(grid, neighbor, allInterior, bounds, limits);
                if (next.ok) {
                    allInterior.addAll(next.cells);
                    bounds = next.bounds;
                    roomCount++;
                    for (BlockPos p : next.portals) {
                        allPortals.add(p);
                        if (processedPortals.add(p)) {
                            portalQueue.add(p);
                        }
                    }
                }
                // If !next.ok, that side of the portal opens to the sky or exceeds limits — exterior door.
            }
        }

        if (allInterior.size() < 4) {
            return ScanResult.fail(ErrorCode.TOO_SMALL,
                    "Слишком маленькое помещение (нужно минимум 4 блока воздуха внутри).", start);
        }

        // 3. Capture full shell: interior + all 26-neighbor boundaries/portals + door halves + roof layers.
        Set<BlockPos> protectedSet = new HashSet<>(allInterior);
        Set<BlockPos> shellBoundaries = new HashSet<>();
        boolean hasManmade = false;

        for (BlockPos cell : allInterior) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dy = -1; dy <= 1; dy++) {
                    for (int dz = -1; dz <= 1; dz++) {
                        if (dx == 0 && dy == 0 && dz == 0) {
                            continue;
                        }
                        int nx = cell.x() + dx;
                        int ny = cell.y() + dy;
                        int nz = cell.z() + dz;
                        if (ny < grid.minY() || ny > grid.maxY()) {
                            continue;
                        }
                        CellKind kind = grid.kindAt(nx, ny, nz);
                        if (kind == CellKind.BOUNDARY || kind == CellKind.PORTAL) {
                            BlockPos bp = new BlockPos(nx, ny, nz);
                            protectedSet.add(bp);
                            if (!grid.isNaturalTerrain(nx, ny, nz)) {
                                hasManmade = true;
                            }
                            if (kind == CellKind.BOUNDARY) {
                                shellBoundaries.add(bp);
                            } else {
                                allPortals.add(bp);
                            }
                        }
                    }
                }
            }
        }

        // Include full vertical door halves and solid threshold beneath every portal.
        for (BlockPos portal : allPortals) {
            protectedSet.add(portal);
            if (!grid.isNaturalTerrain(portal.x(), portal.y(), portal.z())) {
                hasManmade = true;
            }
            for (int dy : new int[]{-1, 1}) {
                int ny = portal.y() + dy;
                if (ny >= grid.minY() && ny <= grid.maxY() && grid.kindAt(portal.x(), ny, portal.z()) == CellKind.PORTAL) {
                    protectedSet.add(new BlockPos(portal.x(), ny, portal.z()));
                }
            }
            int by = portal.y() - 1;
            if (by >= grid.minY() && grid.kindAt(portal.x(), by, portal.z()) == CellKind.BOUNDARY) {
                protectedSet.add(new BlockPos(portal.x(), by, portal.z()));
            }
        }

        if (!hasManmade) {
            return ScanResult.fail(ErrorCode.NO_MANMADE_SHELL,
                    "Не найдены рукотворные стены, крыша или двери — нельзя наложить оберег на природную пещеру.", start);
        }

        // Roof extension pass: capture pitched roof layers/ridges directly above non-natural shell blocks.
        if (limits.roofExtensionLayers > 0) {
            Set<BlockPos> extras = new HashSet<>();
            for (BlockPos bp : shellBoundaries) {
                if (grid.isNaturalTerrain(bp.x(), bp.y(), bp.z())) {
                    continue;
                }
                for (int step = 1; step <= limits.roofExtensionLayers; step++) {
                    int ny = bp.y() + step;
                    if (ny > grid.maxY()) {
                        break;
                    }
                    if (grid.kindAt(bp.x(), ny, bp.z()) == CellKind.BOUNDARY
                            && !grid.isNaturalTerrain(bp.x(), ny, bp.z())) {
                        extras.add(new BlockPos(bp.x(), ny, bp.z()));
                    } else {
                        break;
                    }
                }
            }
            protectedSet.addAll(extras);
        }

        // 4. Pack into tight AABB + BitSet.
        int minX = Integer.MAX_VALUE, minY = Integer.MAX_VALUE, minZ = Integer.MAX_VALUE;
        int maxX = Integer.MIN_VALUE, maxY = Integer.MIN_VALUE, maxZ = Integer.MIN_VALUE;
        for (BlockPos p : protectedSet) {
            if (p.x() < minX) minX = p.x();
            if (p.y() < minY) minY = p.y();
            if (p.z() < minZ) minZ = p.z();
            if (p.x() > maxX) maxX = p.x();
            if (p.y() > maxY) maxY = p.y();
            if (p.z() > maxZ) maxZ = p.z();
        }
        int sx = maxX - minX + 1;
        int sz = maxZ - minZ + 1;
        BitSet bits = new BitSet();
        for (BlockPos p : protectedSet) {
            int idx = ((p.y() - minY) * sz + (p.z() - minZ)) * sx + (p.x() - minX);
            bits.set(idx);
        }

        return new ScanResult(true, ErrorCode.NONE, null, null,
                minX, minY, minZ, maxX, maxY, maxZ, bits, protectedSet.size(), roomCount);
    }

    private record RoomFlood(boolean ok, ErrorCode errorCode, String message, BlockPos leakPos,
                             Set<BlockPos> cells, Set<BlockPos> portals, int[] bounds) {
        static RoomFlood fail(ErrorCode code, String msg, BlockPos leak) {
            return new RoomFlood(false, code, msg, leak, Set.of(), Set.of(), null);
        }
    }

    private static RoomFlood floodRoom(VoxelGrid grid, BlockPos seed, Set<BlockPos> alreadyInterior,
                                       int[] existingBounds, Limits limits) {
        Set<BlockPos> room = new HashSet<>();
        Set<BlockPos> portals = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();

        int minX = existingBounds[0], minY = existingBounds[1], minZ = existingBounds[2];
        int maxX = existingBounds[3], maxY = existingBounds[4], maxZ = existingBounds[5];

        room.add(seed);
        queue.add(seed);

        while (!queue.isEmpty()) {
            BlockPos cur = queue.poll();
            if (cur.x() < minX) minX = cur.x();
            if (cur.y() < minY) minY = cur.y();
            if (cur.z() < minZ) minZ = cur.z();
            if (cur.x() > maxX) maxX = cur.x();
            if (cur.y() > maxY) maxY = cur.y();
            if (cur.z() > maxZ) maxZ = cur.z();

            if (alreadyInterior.size() + room.size() > limits.maxInteriorBlocks) {
                return RoomFlood.fail(ErrorCode.TOO_LARGE,
                        "Помещение слишком велико или не замкнуто (превышен лимит " + limits.maxInteriorBlocks + " блоков).",
                        cur);
            }
            if ((maxX - minX + 1) > limits.maxSpanXZ || (maxZ - minZ + 1) > limits.maxSpanXZ
                    || (maxY - minY + 1) > limits.maxSpanY) {
                return RoomFlood.fail(ErrorCode.TOO_LARGE,
                        "Строение выходит за максимальные габариты (" + limits.maxSpanXZ + "×"
                                + limits.maxSpanY + "×" + limits.maxSpanXZ + ") — проверь, закрыты ли стены.",
                        cur);
            }
            if (!hasRoofAbove(grid, cur.x(), cur.y(), cur.z(), limits.maxRoofScanUp)) {
                return RoomFlood.fail(ErrorCode.SKY_LEAK,
                        "Нет крыши над точкой (" + cur.x() + ", " + cur.y() + ", " + cur.z() + ").",
                        cur);
            }

            for (int[] d : DIRS_6) {
                int nx = cur.x() + d[0];
                int ny = cur.y() + d[1];
                int nz = cur.z() + d[2];
                if (ny < grid.minY() || ny > grid.maxY()) {
                    return RoomFlood.fail(ErrorCode.SKY_LEAK,
                            "Граница мира достигнута у (" + nx + ", " + ny + ", " + nz + ").", cur);
                }
                CellKind kind = grid.kindAt(nx, ny, nz);
                if (kind == CellKind.PORTAL) {
                    portals.add(new BlockPos(nx, ny, nz));
                } else if (kind == CellKind.INTERIOR) {
                    BlockPos nb = new BlockPos(nx, ny, nz);
                    if (!alreadyInterior.contains(nb) && room.add(nb)) {
                        queue.add(nb);
                    }
                }
            }
        }

        return new RoomFlood(true, ErrorCode.NONE, null, null, room, portals,
                new int[]{minX, minY, minZ, maxX, maxY, maxZ});
    }

    private static boolean hasRoofAbove(VoxelGrid grid, int x, int y, int z, int maxScanUp) {
        int limitY = Math.min(grid.maxY(), y + maxScanUp);
        for (int yy = y + 1; yy <= limitY; yy++) {
            CellKind k = grid.kindAt(x, yy, z);
            if (k == CellKind.BOUNDARY || k == CellKind.PORTAL) {
                return true;
            }
        }
        return false;
    }
}

