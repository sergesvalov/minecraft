package com.server.hearthward.model;

/**
 * Abstract voxel view of a world used by {@link com.server.hearthward.scanner.EnclosureScanner}
 * so the scanner stays pure and testable without a running Paper server.
 */
public interface VoxelGrid {

    enum CellKind {
        /** Passable room space (air, carpets, chests, beds, torches, furnishings). */
        INTERIOR,
        /** Enclosing structural block (walls, floor, roof, glass, panes, stairs, slabs, fences). */
        BOUNDARY,
        /** Door, trapdoor, or fence gate separating rooms or leading outside. */
        PORTAL
    }

    CellKind kindAt(int x, int y, int z);

    /** True for natural ground/terrain blocks that roof-extension should not crawl into. */
    boolean isNaturalTerrain(int x, int y, int z);

    int minY();

    int maxY();
}

