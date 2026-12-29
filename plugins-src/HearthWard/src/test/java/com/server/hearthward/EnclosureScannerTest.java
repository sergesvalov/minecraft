package com.server.hearthward;

import com.server.hearthward.model.BlockPos;
import com.server.hearthward.model.VoxelGrid;
import com.server.hearthward.scanner.EnclosureScanner;
import com.server.hearthward.scanner.EnclosureScanner.ErrorCode;
import com.server.hearthward.scanner.EnclosureScanner.Limits;
import com.server.hearthward.scanner.EnclosureScanner.ScanResult;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class EnclosureScannerTest {

    private static final class MemoryVoxelGrid implements VoxelGrid {
        private final Map<BlockPos, CellKind> cells = new HashMap<>();
        private final Set<BlockPos> natural = new HashSet<>();

        void set(int x, int y, int z, CellKind kind) {
            set(x, y, z, kind, false);
        }

        void set(int x, int y, int z, CellKind kind, boolean isNatural) {
            BlockPos p = new BlockPos(x, y, z);
            cells.put(p, kind);
            if (isNatural) {
                natural.add(p);
            } else {
                natural.remove(p);
            }
        }

        void fillBox(int x1, int y1, int z1, int x2, int y2, int z2, CellKind kind, boolean isNatural) {
            for (int x = x1; x <= x2; x++) {
                for (int y = y1; y <= y2; y++) {
                    for (int z = z1; z <= z2; z++) {
                        set(x, y, z, kind, isNatural);
                    }
                }
            }
        }

        void buildRoom(int x1, int y1, int z1, int x2, int y2, int z2) {
            fillBox(x1, y1, z1, x2, y2, z2, CellKind.BOUNDARY, false);
            fillBox(x1 + 1, y1 + 1, z1 + 1, x2 - 1, y2 - 1, z2 - 1, CellKind.INTERIOR, false);
        }

        @Override
        public CellKind kindAt(int x, int y, int z) {
            return cells.getOrDefault(new BlockPos(x, y, z), CellKind.INTERIOR);
        }

        @Override
        public boolean isNaturalTerrain(int x, int y, int z) {
            return natural.contains(new BlockPos(x, y, z));
        }

        @Override
        public int minY() {
            return -64;
        }

        @Override
        public int maxY() {
            return 319;
        }
    }

    private static boolean contains(ScanResult r, int x, int y, int z) {
        if (x < r.minX() || x > r.maxX() || y < r.minY() || y > r.maxY() || z < r.minZ() || z > r.maxZ()) {
            return false;
        }
        int sx = r.maxX() - r.minX() + 1;
        int sz = r.maxZ() - r.minZ() + 1;
        return r.voxels().get(((y - r.minY()) * sz + (z - r.minZ())) * sx + (x - r.minX()));
    }

    @Test
    void scansSingleRoomHouseWithDoorAndWindows() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        g.buildRoom(0, 0, 0, 6, 4, 6);
        // Exterior door at (3, 1..2, 6)
        g.set(3, 1, 6, VoxelGrid.CellKind.PORTAL);
        g.set(3, 2, 6, VoxelGrid.CellKind.PORTAL);

        ScanResult r = EnclosureScanner.scan(g, 3, 1, 3, Limits.defaults());
        assertTrue(r.ok(), r.message());
        assertEquals(1, r.roomCount());
        assertTrue(contains(r, 3, 1, 3)); // interior
        assertTrue(contains(r, 0, 2, 3)); // west wall
        assertTrue(contains(r, 3, 4, 3)); // roof
        assertTrue(contains(r, 3, 0, 3)); // floor
        assertTrue(contains(r, 3, 1, 6)); // exterior door
        assertTrue(contains(r, 3, 2, 6)); // exterior door top
        assertFalse(contains(r, 3, 1, 7)); // outside in front of door
    }

    @Test
    void mergesConnectedInteriorRoomsAndStopsAtExteriorDoor() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        // West room x=0..6, east room x=6..12 sharing wall x=6
        g.buildRoom(0, 0, 0, 6, 4, 6);
        g.buildRoom(6, 0, 0, 12, 4, 6);
        // Interior door at x=6, y=1..2, z=3
        g.set(6, 1, 3, VoxelGrid.CellKind.PORTAL);
        g.set(6, 2, 3, VoxelGrid.CellKind.PORTAL);
        // Exterior door at x=12, y=1..2, z=3
        g.set(12, 1, 3, VoxelGrid.CellKind.PORTAL);
        g.set(12, 2, 3, VoxelGrid.CellKind.PORTAL);

        ScanResult r = EnclosureScanner.scan(g, 3, 1, 3, Limits.defaults());
        assertTrue(r.ok(), r.message());
        assertEquals(2, r.roomCount());
        assertTrue(contains(r, 9, 1, 3)); // east room interior
        assertTrue(contains(r, 12, 2, 3)); // east exterior door
        assertFalse(contains(r, 13, 1, 3)); // outside
    }

    @Test
    void capturesMultiStoryHouseWithTrapdoor() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        g.buildRoom(0, 0, 0, 6, 4, 6);
        g.buildRoom(0, 4, 0, 6, 8, 6);
        // Trapdoor connecting ground and upper floor at (2, 4, 2)
        g.set(2, 4, 2, VoxelGrid.CellKind.PORTAL);

        ScanResult r = EnclosureScanner.scan(g, 3, 1, 3, Limits.defaults());
        assertTrue(r.ok(), r.message());
        assertEquals(2, r.roomCount());
        assertTrue(contains(r, 3, 5, 3));
        assertTrue(contains(r, 3, 8, 3));
    }

    @Test
    void extendsProtectionUpIntoPitchedRoofLayers() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        g.buildRoom(0, 0, 0, 6, 4, 6);
        // Pitched roof ridges above y=4
        g.fillBox(1, 5, 1, 5, 5, 5, VoxelGrid.CellKind.BOUNDARY, false);
        g.fillBox(2, 6, 2, 4, 6, 4, VoxelGrid.CellKind.BOUNDARY, false);
        // Natural dirt hill touching west side should NOT be pulled in by roof extension
        g.fillBox(-1, 0, 0, -1, 6, 6, VoxelGrid.CellKind.BOUNDARY, true);

        ScanResult r = EnclosureScanner.scan(g, 3, 1, 3, Limits.defaults());
        assertTrue(r.ok(), r.message());
        assertTrue(contains(r, 3, 5, 3));
        assertTrue(contains(r, 3, 6, 3));
        assertFalse(contains(r, -1, 6, 3));
    }

    @Test
    void rejectsHoleInRoofWithLeakPosition() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        g.buildRoom(0, 0, 0, 6, 4, 6);
        g.set(4, 4, 2, VoxelGrid.CellKind.INTERIOR); // hole in roof

        ScanResult r = EnclosureScanner.scan(g, 2, 1, 2, Limits.defaults());
        assertFalse(r.ok());
        assertEquals(ErrorCode.SKY_LEAK, r.errorCode());
        assertNotNull(r.leakPos());
        assertEquals(4, r.leakPos().x());
        assertEquals(2, r.leakPos().z());
    }

    @Test
    void rejectsOpenField() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        ScanResult r = EnclosureScanner.scan(g, 0, 0, 0, Limits.defaults());
        assertFalse(r.ok());
        assertEquals(ErrorCode.SKY_LEAK, r.errorCode());
    }

    @Test
    void lShapedHouseDoesNotProtectExteriorCorner() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        g.buildRoom(0, 0, 0, 10, 4, 5);
        g.buildRoom(0, 0, 5, 5, 4, 10);
        // Open archway connecting the two wings
        g.fillBox(1, 1, 5, 4, 3, 5, VoxelGrid.CellKind.INTERIOR, false);

        ScanResult r = EnclosureScanner.scan(g, 2, 1, 2, Limits.defaults());
        assertTrue(r.ok(), r.message());
        assertTrue(contains(r, 8, 1, 2)); // east wing
        assertTrue(contains(r, 2, 1, 8)); // south wing
        assertFalse(contains(r, 8, 1, 8)); // exterior courtyard corner must NOT be protected
    }

    @Test
    void rejectsPurelyNaturalCave() {
        MemoryVoxelGrid g = new MemoryVoxelGrid();
        g.fillBox(0, 0, 0, 6, 4, 6, VoxelGrid.CellKind.BOUNDARY, true);
        g.fillBox(1, 1, 1, 5, 3, 5, VoxelGrid.CellKind.INTERIOR, false);

        ScanResult r = EnclosureScanner.scan(g, 3, 1, 3, Limits.defaults());
        assertFalse(r.ok());
        assertEquals(ErrorCode.NO_MANMADE_SHELL, r.errorCode());
    }
}

