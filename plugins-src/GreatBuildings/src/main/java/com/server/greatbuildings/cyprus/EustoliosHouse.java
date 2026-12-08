package com.server.greatbuildings.cyprus;

import com.server.greatbuildings.buildings.Shapes;
import com.server.greatbuildings.model.Building;
import com.server.greatbuildings.model.Country;
import com.server.greatbuildings.model.Face;
import com.server.greatbuildings.model.Plan;
import com.server.greatbuildings.model.Terrain;

import java.util.List;

import static com.server.greatbuildings.model.States.b;
import static com.server.greatbuildings.model.States.candles;
import static com.server.greatbuildings.model.States.facing;
import static com.server.greatbuildings.model.States.lantern;
import static com.server.greatbuildings.model.States.leaves;
import static com.server.greatbuildings.model.States.logY;
import static com.server.greatbuildings.model.States.slab;
import static com.server.greatbuildings.model.States.stairs;

/**
 * House of Eustolios (Οικία Ευστολίου) in ancient Kourion, Cyprus (late 4th – early 5th century AD).
 * Scale 1:1 (1 block = 1 metre).
 *
 * <p>Rebuilt after the 365 AD earthquakes by the Christian patron Eustolios as a civic recreation
 * complex overlooking the sea: paved approach, welcome vestibule with mosaic inscription, central
 * peristyle garden with fish-pond and fountain, four polychrome mosaic porticoes (including Early
 * Christian cross medallions), West Triclinium, East Hall of Fish and Birds, and the raised north
 * Roman bath suite (Praefurnium, brick Hypocaust under Caldarium and Tepidarium, and Frigidarium
 * featuring the famous mosaic portrait of Ktisis).
 */
public final class EustoliosHouse implements Building {

    static final int EX = 52, EZ = 48;
    private static final int TOP = 16;

    // Main complex footprint: x = 4..48, z = 4..41
    private static final int X1 = 4, X2 = 48;
    private static final int Z1 = 4, Z2 = 41;

    private static final String AIR = Plan.AIR;
    private static final String WATER = b("water");

    // Masonry & Roman architectural materials
    private static final String LIMESTONE = b("smooth_sandstone");
    private static final String LIMESTONE2 = b("mud_bricks");
    private static final String CUT_STONE = b("cut_sandstone");
    private static final String PLASTER = b("calcite");
    private static final String PLASTER_WARM = b("white_terracotta");
    private static final String DADO_BAND = b("terracotta");
    private static final String CARVED = b("chiseled_sandstone");
    private static final String MARBLE_PILLAR = b("quartz_pillar") + "[axis=y]";
    private static final String MARBLE_BASE = b("chiseled_quartz_block");
    private static final String MARBLE_BLOCK = b("smooth_quartz");
    private static final String MARBLE_STAIRS = "quartz_stairs";
    private static final String BRICK = b("bricks");
    private static final String ROOF_STAIRS = "brick_stairs";
    private static final String ROOF_SLAB = "brick_slab";
    private static final String STEP_STAIRS = "smooth_sandstone_stairs";
    private static final String BARS = b("iron_bars");
    private static final String GLASS = b("glass");
    private static final String DOOR = "dark_oak_door";

    @Override
    public String id() {
        return "eustolios";
    }

    @Override
    public Country country() {
        return Country.CYPRUS;
    }

    @Override
    public String title() {
        return "Дом Евстолия";
    }

    @Override
    public String where() {
        return "Курион, Кипр (V в. н.э.)";
    }

    @Override
    public int[] bounds() {
        return new int[]{-2, -15, -2, EX + 2, TOP, EZ + 2};
    }

    @Override
    public int[] anchor() {
        return new int[]{26, EZ + 6};
    }

    @Override
    public void draw(Plan p, Terrain t) {
        siteAndApproach(p, t);
        shellAndRooms(p);
        peristyleAndMosaics(p);
        bathsAndHypocaust(p);
        furnishingsAndDoors(p);
        roofs(p);
        landscapingAndSigns(p);
    }

    // ------------------------------------------------------------------ materials

    private static String wallBlock(int x, int y, int z) {
        if (y == 1) {
            return Shapes.hash(x, y, z) % 3 == 0 ? LIMESTONE2 : LIMESTONE;
        }
        if (y == 2) {
            return DADO_BAND;
        }
        return Shapes.hash(x, y, z) % 5 == 0 ? PLASTER_WARM : PLASTER;
    }

    private static String paving(int x, int z) {
        int r = Shapes.hash(x, 0, z) % 100;
        return r < 55 ? CUT_STONE : r < 80 ? LIMESTONE : b("andesite");
    }

    /** Glazed terracotta 2x2 mosaic rosette anchored on (x0, z0). */
    private static void rosette2x2(Plan p, int x0, int y, int z0, String blockId) {
        p.set(x0, y, z0, facing(blockId, Face.SOUTH));
        p.set(x0 + 1, y, z0, facing(blockId, Face.WEST));
        p.set(x0, y, z0 + 1, facing(blockId, Face.EAST));
        p.set(x0 + 1, y, z0 + 1, facing(blockId, Face.NORTH));
    }

    private static void wallLineX(Plan p, int x1, int x2, int z, int y1, int y2) {
        for (int x = x1; x <= x2; x++) {
            for (int y = y1; y <= y2; y++) {
                p.set(x, y, z, wallBlock(x, y, z));
            }
        }
    }

    private static void wallLineZ(Plan p, int x, int z1, int z2, int y1, int y2) {
        for (int z = z1; z <= z2; z++) {
            for (int y = y1; y <= y2; y++) {
                p.set(x, y, z, wallBlock(x, y, z));
            }
        }
    }

    private static void clearBox(Plan p, int x1, int y1, int z1, int x2, int y2, int z2) {
        for (int x = x1; x <= x2; x++) {
            for (int z = z1; z <= z2; z++) {
                for (int y = y1; y <= y2; y++) {
                    p.set(x, y, z, AIR);
                }
            }
        }
    }

    // ------------------------------------------------------------------ site & approach

    private void siteAndApproach(Plan p, Terrain t) {
        Shapes.levelGround(p, t, -2, -2, EX + 2, EZ + 2, TOP, b("grass_block"), b("stone"));

        // Sub-floor stone foundation under the entire villa footprint
        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= Z2; z++) {
                p.set(x, 0, z, b("stone_bricks"));
                p.set(x, 1, z, paving(x, z));
            }
        }

        // Paved Roman southern forecourt & porch landing
        for (int x = 21; x <= 31; x++) {
            for (int z = 42; z <= 48; z++) {
                p.set(x, 0, z, paving(x, z));
            }
        }
        for (int x = 23; x <= 29; x++) {
            p.set(x, 1, 42, CUT_STONE);
        }
        // 5-wide monumental entrance steps
        for (int x = 24; x <= 28; x++) {
            p.set(x, 1, 43, stairs(STEP_STAIRS, Face.NORTH, false));
        }

        // West service step landing & 2-wide stair up to the Praefurnium door (x = 4, z = 10..11)
        for (int z = 9; z <= 12; z++) {
            p.set(3, 1, z, CUT_STONE);
        }
        for (int z = 10; z <= 11; z++) {
            p.set(2, 0, z, CUT_STONE);
            p.set(2, 1, z, stairs(STEP_STAIRS, Face.EAST, false));
        }
    }

    // ------------------------------------------------------------------ main shell & partitions

    private void shellAndRooms(Plan p) {
        // Outer perimeter walls (south & flanks y = 2..7; raised north bath block y = 2..8)
        wallLineX(p, X1, X2, Z2, 2, 7);
        wallLineX(p, X1, X2, Z1, 2, 8);
        wallLineZ(p, X1, 17, Z2, 2, 7);
        wallLineZ(p, X2, 17, Z2, 2, 7);
        wallLineZ(p, X1, Z1, 16, 2, 8);
        wallLineZ(p, X2, Z1, 16, 2, 8);

        // South wing partition walls (z = 35..41): Vestibule (21..31), SW Pantry (5..12),
        // SW Study (14..19), SE Guest Rooms (33..39, 41..47)
        wallLineX(p, X1, X2, 35, 2, 7);
        wallLineZ(p, 13, 35, Z2, 2, 7);
        wallLineZ(p, 20, 35, Z2, 2, 7);
        wallLineZ(p, 32, 35, Z2, 2, 7);
        wallLineZ(p, 40, 35, Z2, 2, 7);

        // Wide 5-block colonnaded archway from Welcome Vestibule into South Portico (x = 24..28, z = 35)
        clearBox(p, 24, 2, 35, 28, 6, 35);
        p.set(24, 2, 35, MARBLE_BASE);
        p.set(28, 2, 35, MARBLE_BASE);
        for (int y = 3; y <= 5; y++) {
            p.set(24, y, 35, MARBLE_PILLAR);
            p.set(28, y, 35, MARBLE_PILLAR);
        }
        p.set(24, 6, 35, MARBLE_BASE);
        p.set(28, 6, 35, MARBLE_BASE);

        // West Triclinium wall (x = 13) & East Hall of Fish and Birds wall (x = 39), pierced by twin 3-wide arches
        wallLineZ(p, 13, 17, 35, 2, 7);
        wallLineZ(p, 39, 17, 35, 2, 7);
        for (int wallX : new int[]{13, 39}) {
            clearBox(p, wallX, 2, 21, wallX, 5, 23);
            clearBox(p, wallX, 2, 29, wallX, 5, 31);
            p.set(wallX, 6, 21, stairs(STEP_STAIRS, Face.NORTH, true));
            p.set(wallX, 6, 23, stairs(STEP_STAIRS, Face.SOUTH, true));
            p.set(wallX, 6, 29, stairs(STEP_STAIRS, Face.NORTH, true));
            p.set(wallX, 6, 31, stairs(STEP_STAIRS, Face.SOUTH, true));
        }

        // Sea-view barred windows along the east facade of the Hall of Fish & Birds (x = 48)
        for (int z : new int[]{21, 22, 23, 29, 30, 31}) {
            for (int y = 3; y <= 5; y++) {
                p.set(X2, y, z, BARS);
            }
        }
        // Windows facing the garden along south facade & study/cubicula
        for (int x : new int[]{8, 9, 16, 17, 35, 36, 43, 44}) {
            p.set(x, 4, Z2, BARS);
            p.set(x, 5, Z2, BARS);
        }
    }

    // ------------------------------------------------------------------ peristyle, courtyard & mosaics

    private void peristyleAndMosaics(Plan p) {
        // 1. Central Open-Air Garden Courtyard (x = 19..33, z = 22..29)
        for (int x = 19; x <= 33; x++) {
            for (int z = 22; z <= 29; z++) {
                p.set(x, 1, z, b("grass_block"));
            }
        }
        // Paved stone cross-walks (>= 2 wide) & garden perimeter border
        for (int x = 19; x <= 33; x++) {
            p.set(x, 1, 22, CUT_STONE);
            p.set(x, 1, 29, CUT_STONE);
        }
        for (int z = 22; z <= 29; z++) {
            p.set(19, 1, z, CUT_STONE);
            p.set(33, 1, z, CUT_STONE);
        }
        // Mediterranean garden flowers
        int[][] flowers = {{20, 23}, {21, 24}, {20, 28}, {31, 23}, {32, 27}, {31, 28}};
        for (int i = 0; i < flowers.length; i++) {
            p.set(flowers[i][0], 2, flowers[i][1], b(i % 2 == 0 ? "poppy" : "oxeye_daisy"));
        }

        // Central marble fish-pond & fountain (x = 23..29, z = 24..27)
        for (int x = 23; x <= 29; x++) {
            for (int z = 24; z <= 27; z++) {
                boolean rim = (x == 23 || x == 29 || z == 24 || z == 27);
                if (rim) {
                    p.set(x, 1, z, MARBLE_BLOCK);
                } else {
                    p.set(x, 0, z, b((x + z) % 2 == 0 ? "lapis_block" : "prismarine"));
                    p.set(x, 1, z, WATER);
                }
            }
        }
        // Marble fountain pillar in pond center
        p.set(26, 1, 25, MARBLE_PILLAR);
        p.set(26, 2, 25, MARBLE_BASE);
        p.set(26, 1, 26, MARBLE_PILLAR);
        p.set(26, 2, 26, MARBLE_BASE);

        // 2. Peristyle Colonnade (x = 18, 34; z = 21, 30) around the open courtyard
        for (int x = 18; x <= 34; x++) {
            p.set(x, 1, 21, CUT_STONE);
            p.set(x, 1, 30, CUT_STONE);
        }
        for (int z = 21; z <= 30; z++) {
            p.set(18, 1, z, CUT_STONE);
            p.set(34, 1, z, CUT_STONE);
        }
        int[] colXs = {18, 22, 26, 30, 34};
        int[] colZs = {21, 24, 27, 30};
        for (int cx : colXs) {
            for (int cz : colZs) {
                boolean onPerimeter = (cx == 18 || cx == 34 || cz == 21 || cz == 30);
                boolean isSouthAxis = (cz == 30 && cx == 26); // leave center axis open
                boolean isNorthStairAxis = (cz == 21 && cx == 30);
                if (!onPerimeter || isSouthAxis || isNorthStairAxis) {
                    continue;
                }
                p.set(cx, 2, cz, MARBLE_BASE);
                p.set(cx, 3, cz, MARBLE_PILLAR);
                p.set(cx, 4, cz, MARBLE_PILLAR);
                p.set(cx, 5, cz, MARBLE_PILLAR);
                p.set(cx, 6, cz, MARBLE_BASE);
            }
        }
        // Portico architrave beam above colonnade (y = 7)
        for (int x = 18; x <= 34; x++) {
            p.set(x, 7, 21, CUT_STONE);
            p.set(x, 7, 30, CUT_STONE);
        }
        for (int z = 21; z <= 30; z++) {
            p.set(18, 7, z, CUT_STONE);
            p.set(34, 7, z, CUT_STONE);
        }

        // 3. Portico Mosaic Pavements (4 sides around the colonnade, x = 14..38, z = 17..34)
        for (int x = 14; x <= 38; x++) {
            for (int z = 17; z <= 34; z++) {
                boolean insideColonnade = (x >= 18 && x <= 34 && z >= 21 && z <= 30);
                if (!insideColonnade) {
                    boolean edge = (x == 14 || x == 38 || z == 17 || z == 34);
                    p.set(x, 1, z, edge ? b("black_terracotta") : b("white_terracotta"));
                }
            }
        }
        // Polychrome geometric rosettes in South, West & North porticoes
        for (int x = 15; x <= 35; x += 4) {
            rosette2x2(p, x, 1, 31, "blue_glazed_terracotta");
            rosette2x2(p, x, 1, 18, "orange_glazed_terracotta");
        }
        for (int z = 22; z <= 28; z += 4) {
            rosette2x2(p, 15, 1, z, "yellow_glazed_terracotta");
        }
        // Early Christian cross medallions in the East Portico (x = 35..37, z = 22..29)
        for (int zMid : new int[]{24, 28}) {
            for (int dx = -1; dx <= 1; dx++) {
                for (int dz = -1; dz <= 1; dz++) {
                    boolean cross = (dx == 0 || dz == 0);
                    p.set(36 + dx, 1, zMid + dz, b(cross ? "gold_block" : "blue_terracotta"));
                }
            }
        }

        // 4. Welcome Vestibule Mosaic (x = 21..31, z = 36..40)
        for (int x = 21; x <= 31; x++) {
            for (int z = 36; z <= 40; z++) {
                boolean border = (x == 21 || x == 31 || z == 36 || z == 40);
                p.set(x, 1, z, b(border ? "red_terracotta" : "white_terracotta"));
            }
        }
        rosette2x2(p, 25, 1, 37, "light_blue_glazed_terracotta");
        rosette2x2(p, 22, 1, 37, "yellow_glazed_terracotta");
        rosette2x2(p, 28, 1, 37, "yellow_glazed_terracotta");

        // 5. West Grand Triclinium Opus Sectile Mosaic (x = 5..12, z = 18..34)
        for (int x = 5; x <= 12; x++) {
            for (int z = 18; z <= 34; z++) {
                boolean border = (x == 5 || x == 12 || z == 18 || z == 34);
                p.set(x, 1, z, border ? b("red_terracotta") : b((x + z) % 2 == 0 ? "calcite" : "polished_andesite"));
            }
        }
        rosette2x2(p, 10, 1, 21, "red_glazed_terracotta");
        rosette2x2(p, 8, 1, 28, "yellow_glazed_terracotta");

        // 6. East Hall of Fish & Birds Mosaic (x = 40..47, z = 18..34)
        for (int x = 40; x <= 47; x++) {
            for (int z = 18; z <= 34; z++) {
                boolean border = (x == 40 || x == 47 || z == 18 || z == 34);
                p.set(x, 1, z, border ? b("blue_terracotta") : b("white_terracotta"));
            }
        }
        rosette2x2(p, 43, 1, 20, "cyan_glazed_terracotta");
        rosette2x2(p, 43, 1, 25, "light_blue_glazed_terracotta");
        rosette2x2(p, 43, 1, 30, "yellow_glazed_terracotta");

        // South Wing Side Rooms Mosaics
        for (int x = 14; x <= 19; x++) {
            for (int z = 36; z <= 40; z++) {
                p.set(x, 1, z, b((x + z) % 2 == 0 ? "orange_terracotta" : "white_terracotta"));
            }
        }
        for (int rx : new int[]{33, 41}) {
            for (int x = rx; x <= rx + 6; x++) {
                for (int z = 36; z <= 40; z++) {
                    p.set(x, 1, z, b((x == rx || x == rx + 6 || z == 36 || z == 40) ? "terracotta" : "white_terracotta"));
                }
            }
            rosette2x2(p, rx + 2, 1, 37, "green_glazed_terracotta");
        }
    }

    // ------------------------------------------------------------------ north raised baths & hypocaust

    private void bathsAndHypocaust(Plan p) {
        // North wall (z = 16) dividing Portico from raised Bath Complex (y = 2..8, floor y = 2 inside baths)
        wallLineX(p, X1, X2, 16, 2, 8);
        // Internal bath wing partitions: Praefurnium (5..9), Caldarium (11..19), Tepidarium (21..28), Frigidarium (30..47)
        wallLineZ(p, 10, Z1, 16, 2, 8);
        wallLineZ(p, 20, Z1, 16, 2, 8);
        wallLineZ(p, 29, Z1, 16, 2, 8);

        // Raise floor to y = 2 in Caldarium, Tepidarium, and Frigidarium (keeping Praefurnium at y = 1)
        for (int x = 11; x <= 47; x++) {
            if (x == 20 || x == 29) {
                continue;
            }
            for (int z = 5; z <= 15; z++) {
                p.set(x, 2, z, CUT_STONE);
            }
        }
        // Solid floor y = 2 under the bath arch/door thresholds z = 16 (x = 35..38) and x = 20, 29
        for (int x = 35; x <= 38; x++) {
            p.set(x, 1, 16, CUT_STONE);
            p.set(x, 2, 16, CUT_STONE);
        }
        clearBox(p, 35, 3, 16, 38, 6, 16);
        // 4-wide marble stair flight from North Portico (z = 17) up into Frigidarium (y = 2)
        for (int x = 35; x <= 38; x++) {
            p.set(x, 2, 17, stairs(MARBLE_STAIRS, Face.NORTH, false));
        }

        // Sub-floor brick Hypocaust beneath Caldarium (11..19) & Tepidarium (21..28) at y = 0..1
        buildHypocaust(p, 11, 19, 14, 12);
        buildHypocaust(p, 21, 28, 24, 9);
        // Glowing furnace flue opening under x = 10 connecting Praefurnium hearth to Caldarium hypocaust
        p.set(10, 0, 10, b("magma_block"));
        p.set(10, 1, 10, AIR);

        // Caldarium floor finish & steaming hot plunge basin (x = 12..18, z = 6..9)
        for (int x = 11; x <= 19; x++) {
            for (int z = 5; z <= 15; z++) {
                if (x >= 14 && x <= 15 && z >= 12 && z <= 13) {
                    p.set(x, 2, z, GLASS); // viewing window into Hypocaust below
                } else {
                    p.set(x, 2, z, b((x + z) % 2 == 0 ? "terracotta" : "smooth_sandstone"));
                }
            }
        }
        for (int x = 12; x <= 18; x++) {
            for (int z = 6; z <= 9; z++) {
                boolean rim = (x == 12 || x == 18 || z == 6 || z == 9);
                if (rim) {
                    p.set(x, 2, z, MARBLE_BLOCK);
                } else {
                    p.set(x, 1, z, b("magma_block"));
                    p.set(x, 2, z, WATER);
                }
            }
        }

        // Tepidarium floor finish & warm geometric mosaic
        for (int x = 21; x <= 28; x++) {
            for (int z = 5; z <= 15; z++) {
                if (x >= 24 && x <= 25 && z >= 9 && z <= 10) {
                    p.set(x, 2, z, GLASS);
                } else {
                    p.set(x, 2, z, b((x == 21 || x == 28 || z == 5 || z == 15) ? "orange_terracotta" : "white_terracotta"));
                }
            }
        }
        rosette2x2(p, 24, 2, 6, "orange_glazed_terracotta");
        rosette2x2(p, 24, 2, 12, "yellow_glazed_terracotta");

        // Frigidarium floor (x = 30..47, z = 5..15) with famous Ktisis portrait medallion (x = 33..39, z = 7..13)
        for (int x = 30; x <= 47; x++) {
            for (int z = 5; z <= 15; z++) {
                boolean border = (x == 30 || x == 47 || z == 5 || z == 15);
                p.set(x, 2, z, b(border ? "blue_terracotta" : "white_terracotta"));
            }
        }
        drawKtisisMedallion(p, 33, 2, 7);
        p.wallSign(36, 4, 5, "oak", Face.SOUTH, List.of("ΚΤΙΣΙΣ", "Созидание", "Дом Евстолия", "V в. н.э."));

        // Frigidarium cold plunge pool (x = 42..46, z = 6..10)
        for (int x = 42; x <= 46; x++) {
            for (int z = 6; z <= 10; z++) {
                boolean rim = (x == 42 || x == 46 || z == 6 || z == 10);
                if (rim) {
                    p.set(x, 2, z, MARBLE_BLOCK);
                } else {
                    p.set(x, 1, z, b((x + z) % 2 == 0 ? "lapis_block" : "prismarine"));
                    p.set(x, 2, z, WATER);
                }
            }
        }

        // Bath wing north arched windows overlooking the Mediterranean cliff
        for (int wx : new int[]{15, 24, 25, 33, 39, 44}) {
            p.set(wx, 4, Z1, BARS);
            p.set(wx, 5, Z1, BARS);
        }
    }

    private static void buildHypocaust(Plan p, int x1, int x2, int glassX, int glassZ) {
        for (int x = x1; x <= x2; x++) {
            for (int z = 5; z <= 15; z++) {
                p.set(x, -1, z, BRICK);
                boolean underGlass = (x >= glassX && x <= glassX + 1 && z >= glassZ && z <= glassZ + 1);
                if (underGlass) {
                    p.set(x, 0, z, b("magma_block"));
                    p.set(x, 1, z, AIR);
                } else if (x % 2 == 1 && z % 2 == 1) {
                    p.set(x, 0, z, BRICK);
                    p.set(x, 1, z, BRICK);
                } else {
                    p.set(x, 0, z, AIR);
                    p.set(x, 1, z, AIR);
                }
            }
        }
    }

    /** Stylized 7x7 mosaic medallion of Ktisis (Personification of Creation holding her measuring rod). */
    private static void drawKtisisMedallion(Plan p, int x0, int y, int z0) {
        String[] rows = {
                "BBBBBBB",
                "BGGGGGB",
                "BGYYWGB",
                "BGOORGB",
                "BGYYWGB",
                "BGGGGGB",
                "BBBBBBB"
        };
        for (int dz = 0; dz < 7; dz++) {
            for (int dx = 0; dx < 7; dx++) {
                String block = switch (rows[dz].charAt(dx)) {
                    case 'B' -> b("black_terracotta");
                    case 'G' -> b("gold_block");
                    case 'Y' -> b("yellow_terracotta");
                    case 'W' -> MARBLE_BLOCK;
                    case 'O' -> b("orange_terracotta");
                    case 'R' -> b("red_terracotta");
                    default -> b("white_terracotta");
                };
                p.set(x0 + dx, y, z0 + dz, block);
            }
        }
    }

    // ------------------------------------------------------------------ doors & furnishings

    private void furnishingsAndDoors(Plan p) {
        // 8 double doors (all floor cells and 2-block clearances inside & outside remain open AIR)
        p.doubleDoor(25, 2, Z2, DOOR, Face.NORTH); // Main entrance -> Welcome Vestibule
        p.doubleDoor(8, 2, 35, DOOR, Face.SOUTH);  // West Triclinium -> SW Pantry
        p.doubleDoor(16, 2, 35, DOOR, Face.SOUTH); // West Portico -> SW Study
        p.doubleDoor(35, 2, 35, DOOR, Face.SOUTH); // East Portico -> SE Guest Room 1
        p.doubleDoor(43, 2, 35, DOOR, Face.SOUTH); // East Hall -> SE Guest Room 2
        p.doubleDoor(X1, 2, 10, DOOR, Face.EAST);  // Exterior -> Praefurnium Furnace
        p.doubleDoor(20, 3, 10, DOOR, Face.EAST);  // Caldarium -> Tepidarium
        p.doubleDoor(29, 3, 10, DOOR, Face.EAST);  // Tepidarium -> Frigidarium

        // Welcome Vestibule inscription plaque & benches
        p.wallSign(21, 3, 38, "oak", Face.EAST, List.of("Είσαγε επ' αγαθώ", "Входи на благо", "в вере и радости", "Курион"));
        p.seat(30, 2, 38, "oak_stairs", Face.EAST, "red_carpet");
        p.seat(30, 2, 39, "oak_stairs", Face.EAST, "red_carpet");

        // SW Pantry (x = 5..12, z = 36..40)
        p.set(5, 2, 40, b("barrel"));
        p.set(6, 2, 40, b("barrel"));
        p.set(11, 2, 40, b("chest"));
        p.set(12, 2, 40, b("crafting_table"));
        p.set(5, 2, 37, b("decorated_pot"));

        // SW Steward's Study (x = 14..19, z = 36..40)
        p.set(14, 2, 40, b("bookshelf"));
        p.set(15, 2, 40, b("spruce_planks"));
        p.set(15, 3, 40, lantern(false));
        p.seat(16, 2, 40, "oak_stairs", Face.SOUTH, "red_carpet");
        p.set(19, 2, 40, b("chest"));

        // SE Guest Rooms 1 (33..39) & 2 (41..47)
        for (int rx : new int[]{33, 41}) {
            p.set(rx, 2, 40, b("red_wool"));
            p.set(rx, 3, 40, b("red_carpet"));
            p.set(rx + 1, 2, 40, slab("oak_slab"));
            p.set(rx + 5, 2, 40, b("chest"));
            p.set(rx + 6, 2, 40, b("bookshelf"));
        }

        // West Triclinium: U-shaped cushioned banquet couches around low marble table with candles
        for (int z = 20; z <= 23; z++) {
            p.seat(6, 2, z, "oak_stairs", Face.WEST, "red_carpet");
        }
        for (int x = 7; x <= 9; x++) {
            p.seat(x, 2, 19, "oak_stairs", Face.NORTH, "red_carpet");
            p.seat(x, 2, 24, "oak_stairs", Face.SOUTH, "red_carpet");
        }
        p.set(8, 2, 21, b("smooth_quartz"));
        p.set(8, 2, 22, b("smooth_quartz"));
        p.set(8, 3, 21, candles(3));

        // East Hall of Fish & Birds: marble museum benches & amphorae against outer wall
        p.seat(46, 2, 22, MARBLE_STAIRS, Face.EAST, "light_blue_carpet");
        p.seat(46, 2, 23, MARBLE_STAIRS, Face.EAST, "light_blue_carpet");
        p.seat(46, 2, 29, MARBLE_STAIRS, Face.EAST, "light_blue_carpet");
        p.seat(46, 2, 30, MARBLE_STAIRS, Face.EAST, "light_blue_carpet");
        p.set(46, 2, 19, b("decorated_pot"));
        p.set(46, 2, 33, b("decorated_pot"));

        // Praefurnium brick furnace hearth (x = 8..9, z = 9..11), woodpile & coal
        for (int z = 9; z <= 11; z++) {
            p.set(8, 2, z, BRICK);
            p.set(9, 2, z, BRICK);
            p.set(9, 3, z, BRICK);
        }
        p.set(9, 2, 10, b("campfire") + "[lit=true]");
        p.set(8, 2, 10, AIR);
        p.set(8, 3, 10, AIR);
        p.set(6, 2, 5, b("coal_block"));
        p.set(7, 2, 5, b("coal_block"));
        p.set(6, 2, 15, logY("oak_log"));
        p.set(7, 2, 15, b("barrel"));

        // Tepidarium marble benches & Frigidarium apodyterium bench/lockers
        p.seat(22, 3, 5, MARBLE_STAIRS, Face.NORTH, "orange_carpet");
        p.seat(27, 3, 5, MARBLE_STAIRS, Face.NORTH, "orange_carpet");
        p.seat(43, 3, 14, "oak_stairs", Face.SOUTH, "blue_carpet");
        p.seat(44, 3, 14, "oak_stairs", Face.SOUTH, "blue_carpet");
        p.set(46, 3, 14, b("chest"));

        // Hanging lanterns in main rooms, porticoes, and baths
        int[][] lanterns = {
                {26, 6, 38}, {8, 6, 38}, {16, 6, 38}, {36, 6, 38}, {44, 6, 38},
                {8, 6, 22}, {8, 6, 30}, {43, 6, 22}, {43, 6, 30},
                {16, 6, 25}, {36, 6, 25}, {26, 6, 19}, {26, 6, 32},
                {6, 6, 10}, {15, 7, 11}, {25, 7, 11}, {36, 7, 10}, {44, 7, 12}
        };
        for (int[] l : lanterns) {
            p.set(l[0], l[1], l[2], lantern(true));
        }
    }

    // ------------------------------------------------------------------ terracotta pitched roofs

    private void roofs(Plan p) {
        // Interior flat ceilings so hanging lanterns attach cleanly and rooms have no sky gaps
        for (int x = X1 + 1; x <= X2 - 1; x++) {
            for (int z = 17; z <= Z2 - 1; z++) {
                if (x >= 18 && x <= 34 && z >= 21 && z <= 30) {
                    continue;
                }
                String cur = p.get(x, 7, z);
                if (cur == null || cur.equals(Plan.AIR)) {
                    p.set(x, 7, z, b(x % 3 == 0 ? "spruce_planks" : "oak_planks"));
                }
            }
            for (int z = Z1 + 1; z <= 15; z++) {
                if (x <= 9) {
                    String cur = p.get(x, 7, z);
                    if (cur == null || cur.equals(Plan.AIR)) {
                        p.set(x, 7, z, BRICK);
                    }
                } else if (x >= 11) {
                    String cur = p.get(x, 8, z);
                    if (cur == null || cur.equals(Plan.AIR)) {
                        p.set(x, 8, z, b("smooth_sandstone"));
                    }
                }
            }
        }

        // South & flank villa pitched roofs (x = 4..48, z = 17..41) around open courtyard (x = 19..33, z = 22..29)
        for (int x = X1; x <= X2; x++) {
            for (int z = 17; z <= Z2; z++) {
                boolean openCourt = (x >= 19 && x <= 33 && z >= 22 && z <= 29);
                if (openCourt) {
                    continue;
                }
                if (x >= 18 && x <= 34 && z >= 21 && z <= 30) {
                    // Inner portico cornice ring
                    p.set(x, 8, z, slab(ROOF_SLAB));
                    continue;
                }
                int distSouth = Z2 - z;
                int distWest = x - X1;
                int distEast = X2 - x;
                int band = Math.min(distSouth, Math.min(distWest, distEast));
                if (z < 21) {
                    band = Math.min(band, 3);
                }
                int roofY = 8 + Math.min(3, band / 3);
                if (z < 21 && x >= 13 && x <= 39) {
                    roofY = (z <= 18) ? 9 : 8;
                }
                for (int y = 8; y < roofY; y++) {
                    boolean outerWall = (x == X1 || x == X2 || z == Z2);
                    p.set(x, y, z, outerWall ? wallBlock(x, y, z) : BRICK);
                }
                p.set(x, roofY, z, slab(ROOF_SLAB));
                if (band == 0) {
                    Face edgeFace = distSouth == 0 ? Face.NORTH : (distWest == 0 ? Face.EAST : Face.WEST);
                    p.set(x, 8, z, stairs(ROOF_STAIRS, edgeFace, false));
                }
            }
        }

        // Raised Bath Wing pitched terracotta roof (x = 4..48, z = 4..16, ridge along z = 10)
        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= 16; z++) {
                int distEdge = Math.min(z - Z1, 16 - z);
                int roofY = 9 + Math.min(3, distEdge / 2);
                for (int y = 9; y < roofY; y++) {
                    boolean perimeter = (x == X1 || x == X2 || z == Z1 || z == 16);
                    p.set(x, y, z, perimeter ? wallBlock(x, y, z) : BRICK);
                }
                if (distEdge == 0) {
                    p.set(x, roofY, z, stairs(ROOF_STAIRS, z == Z1 ? Face.SOUTH : Face.NORTH, false));
                } else {
                    p.set(x, roofY, z, slab(ROOF_SLAB));
                }
            }
        }
    }

    // ------------------------------------------------------------------ landscaping & signs

    private void landscapingAndSigns(Plan p) {
        Shapes.plaquePillar(p, 20, 45, CARVED, "oak", Face.SOUTH,
                List.of("Οικία Ευστολίου", "Κούριο, Κύπρος", "5ος αι. μ.Χ.", "κλίμακα 1:1"));
        Shapes.plaquePillar(p, 32, 45, CARVED, "oak", Face.SOUTH,
                List.of("Дом Евстолия", "Курион, Кипр", "V в. н.э.", "масштаб 1:1"));

        p.lectern(21, 1, 44, Face.EAST);

        int[][] cypresses = {{0, 17}, {1, 38}, {51, 10}, {51, 38}, {10, 45}, {42, 45}};
        for (int[] c : cypresses) {
            Shapes.cypress(p, c[0], c[1], leaves("spruce_leaves"));
        }
    }

    // ------------------------------------------------------------------ book

    @Override
    public Book book() {
        return new Book("Дом Евстолия", "Великие здания мира", List.of(
                "Дом Евстолия\n(Οικία Ευστολίου)\n\nКурион, Кипр, утес над Средиземным морем рядом с древним амфитеатром.\n\nПостроен в масштабе 1:1 (V в. н.э.).",
                "После разрушительных землетрясений около 365 г. н.э. знатный христианин Евстолий перестроил античную резиденцию в общественный банно-рекреационный комплекс для жителей Куриона.",
                "Главный вход с юга ведёт в вестибюль с приветственной греческой мозаикой («Входи на благо дому в вере и радости»), а далее — в открытый перистильный двор с садом и мраморным прудом-фонтаном.",
                "По сторонам перистиля расположены парадный Триклиний с мозаикой opus sectile и восточный Зал рыб и птиц, а в восточном портике — раннехристианские медальоны с крестами.",
                "Северное крыло занимают приподнятые римские термы:\n- Печь (Префурний) на западе;\n- Кальдарий (горячий зал) и Тепидарий (тёплый зал) с подпольным отоплением — кирпичным гипокаустом;\n- Фригидарий с холодным бассейном и знаменитой мозаикой Ктисис — олицетворением Созидания с мерной линейкой."));
    }
}

