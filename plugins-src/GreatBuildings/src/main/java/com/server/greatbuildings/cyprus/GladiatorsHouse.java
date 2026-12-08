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
import static com.server.greatbuildings.model.States.slab;
import static com.server.greatbuildings.model.States.stairs;

/**
 * House of the Gladiators (Οικία των Μονομάχων) in Kourion, Cyprus (second half of 3rd century AD).
 * Scale 1:1 (1 block = 1 metre).
 *
 * <p>Late-Roman villa / palaestra complex featuring a secondary southern entry atrium with impluvium,
 * central colonnaded atrium/palaestra court, famous East Portico gladiator combat mosaics naming
 * Margarites, Hellenikos, Lytras, and referee Darios, a triple-arched north Triforium reception
 * hall, western residential &amp; armory rooms, and an eastern private Roman bath suite with
 * raised Caldarium over a brick Hypocaust.
 */
public final class GladiatorsHouse implements Building {

    static final int EX = 44, EZ = 42;
    private static final int TOP = 15;

    // Villa footprint: x = 4..40, z = 5..35
    private static final int X1 = 4, X2 = 40;
    private static final int Z1 = 5, Z2 = 35;

    private static final String AIR = Plan.AIR;
    private static final String WATER = b("water");

    private static final String LIMESTONE = b("smooth_sandstone");
    private static final String LIMESTONE2 = b("mud_bricks");
    private static final String CUT_STONE = b("cut_sandstone");
    private static final String PLASTER = b("calcite");
    private static final String PLASTER_WARM = b("white_terracotta");
    private static final String DADO_BAND = b("red_terracotta");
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
        return "gladiators";
    }

    @Override
    public Country country() {
        return Country.CYPRUS;
    }

    @Override
    public String title() {
        return "Дом гладиаторов";
    }

    @Override
    public String where() {
        return "Курион, Кипр (III в. н.э.)";
    }

    @Override
    public int[] bounds() {
        return new int[]{-2, -15, -2, EX + 2, TOP, EZ + 2};
    }

    @Override
    public int[] anchor() {
        return new int[]{22, EZ + 6};
    }

    @Override
    public void draw(Plan p, Terrain t) {
        siteAndApproach(p, t);
        shellAndLayout(p);
        atriumTriforiumAndMosaics(p);
        eastPrivateBaths(p);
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

        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= Z2; z++) {
                p.set(x, 0, z, b("stone_bricks"));
                p.set(x, 1, z, paving(x, z));
            }
        }

        // Roman south street & 4-wide entrance stairs
        for (int x = 16; x <= 27; x++) {
            for (int z = 36; z <= 42; z++) {
                p.set(x, 0, z, paving(x, z));
            }
        }
        for (int x = 19; x <= 24; x++) {
            p.set(x, 1, 36, CUT_STONE);
        }
        for (int x = 20; x <= 23; x++) {
            p.set(x, 1, 37, stairs(STEP_STAIRS, Face.NORTH, false));
        }
    }

    // ------------------------------------------------------------------ outer walls & room wings

    private void shellAndLayout(Plan p) {
        // Outer perimeter walls (y = 2..7)
        wallLineX(p, X1, X2, Z1, 2, 7);
        wallLineX(p, X1, X2, Z2, 2, 7);
        wallLineZ(p, X1, Z1, Z2, 2, 7);
        wallLineZ(p, X2, Z1, Z2, 2, 7);

        // West residential wing wall (x = 11) with internal partitions at z = 14 and z = 24
        wallLineZ(p, 11, Z1, Z2, 2, 7);
        wallLineX(p, X1, 11, 14, 2, 7);
        wallLineX(p, X1, 11, 24, 2, 7);

        // East private bath wing wall (x = 30)
        wallLineZ(p, 30, Z1, Z2, 2, 7);

        // South Entry Atrium partition (z = 29): 4-block open passage (x = 20..23) into Central Atrium
        wallLineX(p, 12, 29, 29, 2, 7);
        clearBox(p, 20, 2, 29, 23, 6, 29);

        // South Entry Atrium spans cleanly x = 12..29, z = 30..34 without narrow side slits

        // North Triforium wall (z = 14) with 3 wide 3-block colonnaded openings (x = 14..16, 19..21, 24..26)
        wallLineX(p, 12, 29, 14, 2, 7);
        for (int tx : new int[]{14, 19, 24}) {
            clearBox(p, tx, 2, 14, tx + 2, 6, 14);
        }
        for (int px : new int[]{13, 17, 22, 27}) {
            p.set(px, 2, 14, MARBLE_BASE);
            p.set(px, 3, 14, MARBLE_PILLAR);
            p.set(px, 4, 14, MARBLE_PILLAR);
            p.set(px, 5, 14, MARBLE_PILLAR);
            p.set(px, 6, 14, MARBLE_BASE);
        }

        // Barred windows along outer west and north walls
        for (int z : new int[]{9, 10, 19, 20, 29, 30}) {
            p.set(X1, 4, z, BARS);
            p.set(X1, 5, z, BARS);
        }
        for (int x : new int[]{7, 15, 20, 25, 35}) {
            p.set(x, 4, Z1, BARS);
            p.set(x, 5, Z1, BARS);
        }
    }

    // ------------------------------------------------------------------ atrium, triforium & gladiator mosaics

    private void atriumTriforiumAndMosaics(Plan p) {
        // 1. South Entry Atrium & marble impluvium (leaving z = 34 clear inside entrance double door)
        for (int x = 12; x <= 29; x++) {
            for (int z = 30; z <= 34; z++) {
                p.set(x, 1, z, b((x + z) % 2 == 0 ? "white_terracotta" : "smooth_sandstone"));
            }
        }
        p.set(21, 0, 31, b("prismarine"));
        p.set(22, 0, 31, b("prismarine"));
        p.set(21, 0, 32, b("prismarine"));
        p.set(22, 0, 32, b("prismarine"));
        p.set(21, 1, 31, WATER);
        p.set(22, 1, 31, WATER);
        p.set(21, 1, 32, WATER);
        p.set(22, 1, 32, WATER);

        // 2. Central Grand Atrium / Palaestra Open Court (x = 16..25, z = 18..24)
        for (int x = 16; x <= 25; x++) {
            for (int z = 18; z <= 24; z++) {
                boolean rim = (x == 16 || x == 25 || z == 18 || z == 24);
                p.set(x, 1, z, rim ? CUT_STONE : b((x + z) % 4 == 0 ? "smooth_sandstone" : "sand"));
            }
        }

        // Colonnade framing the central court (x = 15, 26; z = 17, 25)
        for (int x = 15; x <= 26; x++) {
            p.set(x, 1, 17, CUT_STONE);
            p.set(x, 1, 25, CUT_STONE);
            p.set(x, 7, 17, CUT_STONE);
            p.set(x, 7, 25, CUT_STONE);
        }
        for (int z = 17; z <= 25; z++) {
            p.set(15, 1, z, CUT_STONE);
            p.set(26, 1, z, CUT_STONE);
            p.set(15, 7, z, CUT_STONE);
            p.set(26, 7, z, CUT_STONE);
        }
        int[] colXs = {15, 18, 23, 26};
        int[] colZs = {17, 20, 22, 25};
        for (int cx : colXs) {
            for (int cz : colZs) {
                boolean perimeter = (cx == 15 || cx == 26 || cz == 17 || cz == 25);
                if (!perimeter) {
                    continue;
                }
                p.set(cx, 2, cz, MARBLE_BASE);
                p.set(cx, 3, cz, MARBLE_PILLAR);
                p.set(cx, 4, cz, MARBLE_PILLAR);
                p.set(cx, 5, cz, MARBLE_PILLAR);
                p.set(cx, 6, cz, MARBLE_BASE);
            }
        }

        // Portico geometric mosaics surrounding the court (x = 12..29, z = 15..28)
        for (int x = 12; x <= 29; x++) {
            for (int z = 15; z <= 28; z++) {
                boolean inCourt = (x >= 15 && x <= 26 && z >= 17 && z <= 25);
                if (!inCourt) {
                    boolean border = (x == 12 || x == 29 || z == 15 || z == 28);
                    p.set(x, 1, z, b(border ? "black_terracotta" : "white_terracotta"));
                }
            }
        }
        for (int x = 16; x <= 24; x += 4) {
            rosette2x2(p, x, 1, 15, "red_glazed_terracotta");
            rosette2x2(p, x, 1, 26, "blue_glazed_terracotta");
        }
        rosette2x2(p, 13, 1, 20, "yellow_glazed_terracotta");

        // Famous East Portico Gladiator Combat Mosaic Gallery (x = 27..29, z = 16..26)
        // Panel 1 (z = 16..20): Margarites vs Hellenikos; Panel 2 (z = 22..26): Lytras & referee Darios
        drawGladiatorPanel(p, 27, 1, 16, "red_glazed_terracotta", "orange_glazed_terracotta", "yellow_terracotta", false);
        drawGladiatorPanel(p, 27, 1, 22, "orange_glazed_terracotta", "blue_glazed_terracotta", "gold_block", true);

        // 3. North Triforium Grand Reception Hall (x = 12..29, z = 6..13)
        for (int x = 12; x <= 29; x++) {
            for (int z = 6; z <= 13; z++) {
                boolean border = (x == 12 || x == 29 || z == 6 || z == 13);
                p.set(x, 1, z, b(border ? "red_terracotta" : "white_terracotta"));
            }
        }
        rosette2x2(p, 15, 1, 8, "red_glazed_terracotta");
        rosette2x2(p, 20, 1, 8, "blue_glazed_terracotta");
        rosette2x2(p, 25, 1, 8, "red_glazed_terracotta");

        // West wing room floors (West Armory, NW Cubiculum, SW Dining Room)
        for (int x = 5; x <= 10; x++) {
            for (int z = 6; z <= 13; z++) {
                p.set(x, 1, z, b((x + z) % 2 == 0 ? "yellow_terracotta" : "white_terracotta"));
            }
            for (int z = 15; z <= 23; z++) {
                p.set(x, 1, z, paving(x, z));
            }
            for (int z = 25; z <= 34; z++) {
                p.set(x, 1, z, b((x + z) % 2 == 0 ? "orange_terracotta" : "white_terracotta"));
            }
        }
    }

    private static void drawGladiatorPanel(Plan p, int x0, int y, int z0,
                                           String fighterA, String fighterB, String arenaCenter, boolean fullGoldBand) {
        for (int dx = 0; dx < 3; dx++) {
            p.set(x0 + dx, y, z0, dx == 1 ? b("gold_block") : b("black_terracotta"));
            p.set(x0 + dx, y, z0 + 4, dx == 1 ? b("gold_block") : b("black_terracotta"));

            Face aFace = dx < 1 ? Face.SOUTH : (dx == 1 ? Face.EAST : Face.WEST);
            Face bFace = dx < 1 ? Face.NORTH : (dx == 1 ? Face.WEST : Face.EAST);
            p.set(x0 + dx, y, z0 + 1, fighterA + "[facing=" + aFace.id() + "]");
            p.set(x0 + dx, y, z0 + 3, fighterB + "[facing=" + bFace.id() + "]");
            p.set(x0 + dx, y, z0 + 2, (fullGoldBand || dx == 1) ? b("gold_block") : b(arenaCenter));
        }
    }

    // ------------------------------------------------------------------ eastern private Roman baths

    private void eastPrivateBaths(Plan p) {
        // Bath internal partitions: SE Apodyterium (z = 26..34, floor y = 1),
        // Frigidarium (z = 16..24, raised floor y = 2), Caldarium & Hypocaust (z = 6..14, floor y = 2)
        wallLineX(p, 30, X2, 25, 2, 7);
        wallLineX(p, 30, X2, 15, 2, 7);

        // 3-wide open arch at z = 25 (x = 34..36) + 3-wide marble steps climbing north from z = 26
        for (int x = 34; x <= 36; x++) {
            p.set(x, 1, 25, CUT_STONE);
            p.set(x, 2, 25, CUT_STONE);
            clearBox(p, x, 3, 25, x, 6, 25);
            p.set(x, 2, 26, stairs(MARBLE_STAIRS, Face.NORTH, false));
        }

        // Raised bath floor y = 2 in Frigidarium (z = 16..24) and Caldarium (z = 6..14)
        for (int x = 31; x <= 39; x++) {
            for (int z = 16; z <= 24; z++) {
                p.set(x, 2, z, b((x == 31 || x == 39 || z == 16 || z == 24) ? "cyan_terracotta" : "white_terracotta"));
            }
            for (int z = 6; z <= 14; z++) {
                p.set(x, 2, z, b((x + z) % 2 == 0 ? "terracotta" : "smooth_sandstone"));
            }
        }
        // Solid threshold under north bath doorway x = 34..35, z = 15
        p.set(34, 2, 15, CUT_STONE);
        p.set(35, 2, 15, CUT_STONE);

        // Brick Hypocaust subfloor (y = 0..1) beneath Caldarium (x = 31..39, z = 6..14) + glass viewing window
        for (int x = 31; x <= 39; x++) {
            for (int z = 6; z <= 14; z++) {
                p.set(x, -1, z, BRICK);
                boolean underGlass = (x >= 34 && x <= 35 && z >= 11 && z <= 12);
                if (underGlass) {
                    p.set(x, 0, z, b("magma_block"));
                    p.set(x, 1, z, AIR);
                    p.set(x, 2, z, GLASS);
                } else if (x % 2 == 1 && z % 2 == 0) {
                    p.set(x, 0, z, BRICK);
                    p.set(x, 1, z, BRICK);
                } else {
                    p.set(x, 0, z, AIR);
                    p.set(x, 1, z, AIR);
                }
            }
        }

        // Cold plunge pool in Frigidarium (x = 36..38, z = 18..21)
        for (int x = 35; x <= 39; x++) {
            for (int z = 17; z <= 22; z++) {
                boolean basin = (x >= 36 && x <= 38 && z >= 18 && z <= 21);
                boolean inner = (x >= 37 && x <= 38 && z >= 19 && z <= 20);
                if (inner) {
                    p.set(x, 1, z, b("prismarine"));
                    p.set(x, 2, z, WATER);
                } else if (basin) {
                    p.set(x, 2, z, MARBLE_BLOCK);
                }
            }
        }

        // Steaming hot plunge pool in Caldarium (x = 32..38, z = 6..9)
        for (int x = 32; x <= 38; x++) {
            for (int z = 6; z <= 9; z++) {
                boolean rim = (x == 32 || x == 38 || z == 6 || z == 9);
                if (rim) {
                    p.set(x, 2, z, MARBLE_BLOCK);
                } else {
                    p.set(x, 1, z, b("magma_block"));
                    p.set(x, 2, z, WATER);
                }
            }
        }

        // East bath windows
        for (int z : new int[]{9, 10, 19, 20, 29, 30}) {
            p.set(X2, 4, z, BARS);
            p.set(X2, 5, z, BARS);
        }
    }

    // ------------------------------------------------------------------ doors & furnishings

    private void furnishingsAndDoors(Plan p) {
        // 6 double doors (all clear inside & outside)
        p.doubleDoor(21, 2, Z2, DOOR, Face.NORTH); // Main entrance -> South Entry Atrium
        p.doubleDoor(11, 2, 9, DOOR, Face.WEST);   // North Portico/Triforium -> NW Master Bedroom
        p.doubleDoor(11, 2, 18, DOOR, Face.WEST);  // West Portico -> West Palaestra Locker/Armory
        p.doubleDoor(11, 2, 26, DOOR, Face.WEST);  // South Portico -> SW Dining Room
        p.doubleDoor(30, 2, 27, DOOR, Face.EAST);  // East Portico -> SE Bath Apodyterium
        p.doubleDoor(34, 3, 15, DOOR, Face.NORTH); // Frigidarium -> Caldarium

        // Gladiator mosaic captions on East Portico wall
        p.wallSign(29, 3, 18, "oak", Face.WEST, List.of("ΜΑΡΓΑΡΙΤΗΣ", "ΕΛΛΗΝΙΚΟΣ", "Поединок", "III в. н.э."));
        p.wallSign(29, 3, 23, "oak", Face.WEST, List.of("ΛΥΤΡΑΣ", "ΔΑΡΙΟΣ", "Судья с жезлом", "Курион"));

        // North Triforium reception hall furniture
        p.seat(14, 2, 6, "oak_stairs", Face.NORTH, "red_carpet");
        p.seat(15, 2, 6, "oak_stairs", Face.NORTH, "red_carpet");
        p.set(20, 2, 6, MARBLE_BLOCK);
        p.set(21, 2, 6, MARBLE_BLOCK);
        p.set(20, 3, 6, candles(3));
        p.set(25, 2, 6, b("bookshelf"));
        p.set(27, 2, 6, b("decorated_pot"));

        // NW Master Cubiculum
        p.set(5, 2, 6, b("red_wool"));
        p.set(5, 3, 6, b("red_carpet"));
        p.set(6, 2, 6, slab("oak_slab"));
        p.set(5, 2, 13, b("chest"));
        p.set(6, 2, 13, b("bookshelf"));

        // West Palaestra Locker Room & Armory
        p.set(5, 2, 16, b("anvil"));
        p.set(5, 2, 17, b("smithing_table"));
        p.set(5, 2, 22, b("chest"));
        p.set(6, 2, 22, b("barrel"));
        p.seat(6, 2, 15, "oak_stairs", Face.NORTH, "red_carpet");
        p.seat(7, 2, 15, "oak_stairs", Face.NORTH, "red_carpet");

        // SW Dining & Guest Room
        p.set(5, 2, 33, b("oak_planks"));
        p.set(6, 2, 33, b("oak_planks"));
        p.set(5, 3, 33, candles(2));
        p.seat(5, 2, 31, "oak_stairs", Face.NORTH, "orange_carpet");
        p.set(8, 2, 33, b("decorated_pot"));

        // Central courtyard garden benches
        p.seat(17, 2, 21, MARBLE_STAIRS, Face.WEST, "yellow_carpet");
        p.seat(24, 2, 21, MARBLE_STAIRS, Face.EAST, "yellow_carpet");

        // Apodyterium lockers & benches
        p.set(38, 2, 33, b("chest"));
        p.set(39, 2, 33, b("barrel"));
        p.seat(32, 2, 33, "oak_stairs", Face.SOUTH, "blue_carpet");
        p.seat(33, 2, 33, "oak_stairs", Face.SOUTH, "blue_carpet");

        // South Entry Atrium symmetric marble benches & amphorae
        for (int z = 31; z <= 33; z++) {
            p.seat(12, 2, z, MARBLE_STAIRS, Face.WEST, "red_carpet");
            p.seat(29, 2, z, MARBLE_STAIRS, Face.EAST, "red_carpet");
        }
        p.set(12, 2, 30, b("decorated_pot"));
        p.set(12, 2, 34, b("decorated_pot"));
        p.set(29, 2, 30, b("decorated_pot"));
        p.set(29, 2, 34, b("decorated_pot"));

        // Hanging lanterns
        int[][] lanterns = {
                {21, 6, 33}, {21, 6, 9}, {14, 6, 9}, {27, 6, 9},
                {13, 6, 21}, {28, 6, 21}, {20, 6, 16}, {20, 6, 27},
                {8, 6, 9}, {8, 6, 19}, {8, 6, 29},
                {35, 6, 30}, {34, 6, 21}, {35, 6, 12}
        };
        for (int[] l : lanterns) {
            p.set(l[0], l[1], l[2], lantern(true));
        }
    }

    // ------------------------------------------------------------------ terracotta pitched roofs

    private void roofs(Plan p) {
        // Interior flat ceilings at y = 7 so hanging lanterns attach cleanly and rooms have no sky gaps
        for (int x = X1 + 1; x <= X2 - 1; x++) {
            for (int z = Z1 + 1; z <= Z2 - 1; z++) {
                if ((x >= 15 && x <= 26 && z >= 17 && z <= 25) || (x >= 20 && x <= 23 && z >= 31 && z <= 32)) {
                    continue;
                }
                String cur = p.get(x, 7, z);
                if (cur == null || cur.equals(Plan.AIR)) {
                    boolean bathWing = (x >= 31 && z <= 24);
                    p.set(x, 7, z, b(bathWing ? "smooth_sandstone" : (x % 3 == 0 ? "spruce_planks" : "oak_planks")));
                }
            }
        }

        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= Z2; z++) {
                boolean openCourt = (x >= 16 && x <= 25 && z >= 18 && z <= 24);
                boolean openImpluvium = (x >= 20 && x <= 23 && z >= 31 && z <= 32);
                if (openCourt || openImpluvium) {
                    continue;
                }
                if (x >= 15 && x <= 26 && z >= 17 && z <= 25) {
                    p.set(x, 8, z, slab(ROOF_SLAB));
                    continue;
                }
                int distOuter = Math.min(Math.min(x - X1, X2 - x), Math.min(z - Z1, Z2 - z));
                int roofY = 8 + Math.min(3, distOuter / 3);
                for (int y = 8; y < roofY; y++) {
                    p.set(x, y, z, BRICK);
                }
                if (distOuter == 0) {
                    Face edgeFace = z == Z1 ? Face.SOUTH : (z == Z2 ? Face.NORTH : (x == X1 ? Face.EAST : Face.WEST));
                    p.set(x, 8, z, stairs(ROOF_STAIRS, edgeFace, false));
                } else {
                    p.set(x, roofY, z, slab(ROOF_SLAB));
                }
            }
        }
    }

    // ------------------------------------------------------------------ landscaping & signs

    private void landscapingAndSigns(Plan p) {
        Shapes.plaquePillar(p, 17, 39, CARVED, "oak", Face.SOUTH,
                List.of("Οικία Μονομάχων", "Κούριο, Κύπρος", "3ος αι. μ.Χ.", "κλίμακα 1:1"));
        Shapes.plaquePillar(p, 26, 39, CARVED, "oak", Face.SOUTH,
                List.of("Дом гладиаторов", "Курион, Кипр", "III в. н.э.", "масштаб 1:1"));

        p.lectern(18, 1, 38, Face.EAST);

        int[][] cypresses = {{1, 10}, {1, 30}, {43, 10}, {43, 30}, {11, 39}, {32, 39}};
        for (int[] c : cypresses) {
            Shapes.cypress(p, c[0], c[1], leaves("spruce_leaves"));
        }
    }

    // ------------------------------------------------------------------ book

    @Override
    public Book book() {
        return new Book("Дом гладиаторов", "Великие здания мира", List.of(
                "Дом гладиаторов\n(Οικία των Μονομάχων)\n\nКурион, Кипр.\nПозднеримская вилла и палестра (вторая половина III в. н.э.), масштаб 1:1.",
                "Название дано по редчайшим для Кипра мозаичным панно в восточном портике, где изображены схватки гладиаторов с их греческими именами: Маргарит против Элленика и Литрас под наблюдением судьи Дария.",
                "Южный вход ведёт в малый атриум с бассейном-имплювием, а оттуда — в центральный перистильный двор для упражнений и прогулок с четырьмя мозаичными портиками.",
                "На севере открывается парадный зал Трифориум с тремя широкими пролётами и многоцветными геометрическими мозаиками.",
                "В западном крыле размещены жилые комнаты и оружейная палестры, а в восточном — приватные римские бани с раздевалкой, холодным бассейном Фригидария и горячим Кальдарием над кирпичным гипокаустом."));
    }
}

