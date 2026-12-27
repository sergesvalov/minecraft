package com.server.greatbuildings;

import com.server.greatbuildings.buildings.BuildingCatalog;
import com.server.greatbuildings.model.Building;
import com.server.greatbuildings.model.Country;
import com.server.greatbuildings.model.Face;
import com.server.greatbuildings.model.Plan;
import com.server.greatbuildings.model.Terrain;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class BuildingSnapshotTest {

    private static final Terrain FLAT_TERRAIN = (x, z) -> -1;

    private record ExpectedSnapshot(int nonNull, int palette, int signs, int lecterns, int seats, String sha256) {
    }

    private static final Map<String, ExpectedSnapshot> EXPECTED = Map.of(
            "svetitskhoveli", new ExpectedSnapshot(
                    707268, 62, 7, 1, 17,
                    "2503fadf9c5842a482b5fb3bc2a738315cb30f7d12acf70738741550eb212732"),
            "bagrati", new ExpectedSnapshot(
                    173061, 52, 4, 1, 25,
                    "5b9030b413ce626db233aa2fac681f8e7b9a3224534d43f953420fa1e6b961e2"),
            "paphos", new ExpectedSnapshot(
                    96320, 78, 2, 1, 11,
                    "b4aae0221419ae188566b67168558840638b4d09d112e4c3fcf28493b61f1408"),
            "kourion", new ExpectedSnapshot(
                    88987, 26, 2, 1, 0,
                    "b1b911d61a703ab9def3f5e0833c828f781b97a0a844383b0c0f6697b1e68b69"),
            "apollo", new ExpectedSnapshot(
                    24025, 33, 2, 1, 4,
                    "58ec6862813a0c209c90f382da94074615948812231c10a6ada9ca547475b35a"),
            "temple", new ExpectedSnapshot(
                    650536, 38, 2, 1, 0,
                    "99c72e8d12186c71626f0b3809ba1b386597af126682b9244dcc929c2f90825b"),
            "eustolios", new ExpectedSnapshot(
                    51544, 105, 4, 1, 21,
                    "8e4e9e2ad1f0bda0e58b2523a678ff48c54128985c3132d3a0a9d39f3cf7e6ab"),
            "gladiators", new ExpectedSnapshot(
                    36929, 90, 4, 1, 15,
                    "556eb6b63a855e62e5e827ad20f53a3ee1dcdb3f1f8a227e3c89639c2a829284"),
            "shop", new ExpectedSnapshot(
                    5586, 53, 2, 1, 2,
                    "3103f9bf5820aa1cc886266a06619c0949fb192013c37ebfdca5353e03c4c41f"),
            "tombs", new ExpectedSnapshot(
                    30546, 34, 5, 1, 8,
                    "f076b58619bbd9d8ab29a3812198d665be90063976e9bf82fbf6a553a65181a3")
    );

    @Test
    void catalogAndMetadataAreValid() {
        BuildingCatalog catalog = new BuildingCatalog();
        assertEquals(10, catalog.all().size());
        assertEquals(2, catalog.byCountry(Country.GEORGIA).size());
        assertEquals(6, catalog.byCountry(Country.CYPRUS).size());
        assertEquals(2, catalog.byCountry(Country.ISRAEL).size());
        assertNotNull(catalog.byId("BAGRATI"));
        assertNotNull(catalog.byId("KOURION"));
        assertNotNull(catalog.byId("APOLLO"));
        assertNotNull(catalog.byId("EUSTOLIOS"));
        assertNotNull(catalog.byId("GLADIATORS"));
        assertNotNull(catalog.byId("TEMPLE"));
        assertNull(catalog.byId("unknown"));

        for (Building b : catalog.all()) {
            int[] bounds = b.bounds();
            assertEquals(6, bounds.length, b.id());
            assertTrue(bounds[0] <= bounds[3] && bounds[1] <= bounds[4] && bounds[2] <= bounds[5], b.id());

            int[] anchor = b.anchor();
            assertEquals(2, anchor.length, b.id());
            boolean insideFootprint = anchor[0] >= bounds[0] && anchor[0] <= bounds[3]
                    && anchor[1] >= bounds[2] && anchor[1] <= bounds[5];
            assertFalse(insideFootprint, b.id() + " anchor must be outside bounds");
            int gap = anchor[1] - bounds[5];
            assertTrue(gap >= 2 && gap <= 6, b.id() + " anchor gap before player face should be 2..6 blocks, got " + gap);

            Building.Book book = b.book();
            assertNotNull(book, b.id());
            assertFalse(book.title().isBlank(), b.id());
            assertFalse(book.author().isBlank(), b.id());
            assertFalse(book.pages().isEmpty(), b.id());
        }
    }

    @Test
    void paphosHasSymmetricDoubleDoorPortalAndScale() {
        Building paphos = new BuildingCatalog().byId("paphos");
        Plan plan = new Plan(paphos.bounds());
        paphos.draw(plan, FLAT_TERRAIN);

        // Double door leaves at x = 27..28, z = 26, y = 2..3
        assertTrue(plan.get(27, 2, 26).contains("dark_oak_door"));
        assertTrue(plan.get(28, 2, 26).contains("dark_oak_door"));
        assertTrue(plan.get(27, 3, 26).contains("dark_oak_door"));
        assertTrue(plan.get(28, 3, 26).contains("dark_oak_door"));

        // Solid jambs flanking the double door across the full 3-block wall thickness (no side holes!)
        for (int z = 25; z <= 27; z++) {
            for (int y = 2; y <= 3; y++) {
                assertNotEquals(Plan.AIR, plan.get(26, y, z), "Left jamb hole at z=" + z + " y=" + y);
                assertNotEquals(Plan.AIR, plan.get(29, y, z), "Right jamb hole at z=" + z + " y=" + y);
            }
        }
        // Solid lintel above the door leaves
        assertNotEquals(Plan.AIR, plan.get(27, 4, 26));
        assertNotEquals(Plan.AIR, plan.get(28, 4, 26));

        // Main footprint 40 x 20 m (x = 8..47, z = 8..27) surrounded by sea/moat
        assertNotEquals("minecraft:water", plan.get(8, 1, 8));
        assertNotEquals("minecraft:water", plan.get(47, 1, 27));
        // Sea level is y = -1: west moat channel, east sea, and the moat under the bridge arches
        assertEquals("minecraft:water", plan.get(7, -1, 20));
        assertEquals("minecraft:water", plan.get(48, -1, 27));
        assertEquals(Plan.AIR, plan.get(7, 0, 20));
        assertEquals(Plan.AIR, plan.get(27, 0, 30));
        assertEquals("minecraft:water", plan.get(27, -1, 30));

        // Rectangular outer doorway: dressed frame + flat lintel, drawbridge slots, marble slab above
        assertEquals("minecraft:smooth_sandstone", plan.get(27, 4, 27));
        assertEquals("minecraft:smooth_sandstone", plan.get(28, 4, 27));
        for (int y = 2; y <= 10; y++) {
            assertEquals(Plan.AIR, plan.get(25, y, 27));
            assertEquals(Plan.AIR, plan.get(30, y, 27));
        }
        assertEquals("minecraft:calcite", plan.get(27, 6, 27));

        // Intact parapet (no ruined breaches) and the cornice moulding at roof level
        assertNotEquals(Plan.AIR, plan.get(25, 13, 27));
        assertTrue(plan.get(25, 11, 28).contains("mud_brick_stairs"));
        // West talus slopes up against the wall
        assertTrue(plan.get(7, 5, 12).contains("stairs"));
        assertTrue(plan.get(5, 3, 12).contains("stairs"));
    }

    @Test
    void kourionHasOrchestraCaveaAndStage() {
        Building kourion = new BuildingCatalog().byId("kourion");
        Plan plan = new Plan(kourion.bounds());
        kourion.draw(plan, FLAT_TERRAIN);

        // Semicircular orchestra center at (36, 0, 36)
        assertEquals("minecraft:calcite", plan.get(36, 0, 36));
        // Outer cavea perimeter wall at radius 30..31 north of orchestra (36, 16, 6)
        assertNotEquals(Plan.AIR, plan.get(36, 16, 6));
        // Raised stage platform south of orchestra (36, 2, 40)
        assertEquals("minecraft:cut_sandstone", plan.get(36, 2, 40));
    }

    @Test
    void apolloHasPedestalBronzeStatueAndGoldenAttributes() {
        Building apollo = new BuildingCatalog().byId("apollo");
        Plan plan = new Plan(apollo.bounds());
        apollo.draw(plan, FLAT_TERRAIN);

        // Marble pedestal at center (15, 3, 15)
        assertEquals("minecraft:quartz_block", plan.get(15, 3, 15));
        // Bronze torso at (15, 14, 15)
        assertEquals("minecraft:waxed_copper_block", plan.get(15, 14, 15));
        // Golden laurel crown at (15, 21, 15), bow at (12, 15, 18), lyre at (18, 15, 17)
        assertEquals("minecraft:gold_block", plan.get(15, 21, 15));
        assertEquals("minecraft:gold_block", plan.get(12, 15, 18));
        assertEquals("minecraft:gold_block", plan.get(18, 15, 17));
    }

    @Test
    void allStairsAreAtLeastTwoBlocksWideAndWalkable() {
        BuildingCatalog catalog = new BuildingCatalog();

        // Paphos: 2-wide eastbound north staircase (x = 28..37, z = 11..12), 2-wide bridge ramp,
        // longitudinal vaulted gallery, open skylight + cistern, under-stair vault, and 3-room flat-roof upper tower
        Plan paphos = new Plan(catalog.byId("paphos").bounds());
        catalog.byId("paphos").draw(paphos, FLAT_TERRAIN);
        for (int z = 11; z <= 12; z++) {
            for (int i = 0; i <= 9; i++) {
                int x = 28 + i;
                int y = 2 + i;
                String step = paphos.get(x, y, z);
                assertTrue(step.contains("stairs") && step.contains("facing=east"),
                        "Missing north stair at " + x + "," + y + "," + z + ": " + step);
                assertEquals(Plan.AIR, paphos.get(x, y + 1, z));
                assertEquals(Plan.AIR, paphos.get(x, y + 2, z));
            }
            assertSolidFloor(paphos, 38, 11, z, "paphos roof landing");
            assertEquals(Plan.AIR, paphos.get(38, 12, z));
            assertEquals(Plan.AIR, paphos.get(38, 13, z));
            for (int az = 11; az <= 15; az++) {
                assertSolidFloor(paphos, 26, 1, az, "paphos stair approach");
                assertSolidFloor(paphos, 27, 1, az, "paphos stair approach");
                for (int y = 2; y <= 4; y++) {
                    assertEquals(Plan.AIR, paphos.get(26, y, az));
                    assertEquals(Plan.AIR, paphos.get(27, y, az));
                }
            }
        }
        // Bridge: 2-wide walkway between wrought railings, ramping up from a half-block landing on the quay
        for (int z = 28; z <= 36; z++) {
            for (int x = 27; x <= 28; x++) {
                assertSolidFloor(paphos, x, 1, z, "paphos bridge deck");
                assertEquals(Plan.AIR, paphos.get(x, 2, z), "Bridge blocked at " + x + ",2," + z);
                assertEquals(Plan.AIR, paphos.get(x, 3, z), "Bridge blocked at " + x + ",3," + z);
            }
            assertTrue(paphos.get(26, 2, z).contains("dark_oak_fence"));
            assertTrue(paphos.get(29, 2, z).contains("dark_oak_fence"));
        }
        for (int x = 27; x <= 28; x++) {
            assertTrue(paphos.get(x, 1, 36).contains("slab"), "Missing bridge ramp at x=" + x);
            assertEquals(Plan.AIR, paphos.get(x, 1, 37));
        }
        for (int x = 12; x <= 43; x++) {
            for (int z = 17; z <= 18; z++) {
                for (int y = 2; y <= 4; y++) {
                    assertEquals(Plan.AIR, paphos.get(x, y, z),
                            "Longitudinal gallery blocked at " + x + "," + y + "," + z);
                }
            }
        }
        assertEquals("minecraft:water", paphos.get(34, 1, 17));
        for (int x = 33; x <= 35; x++) {
            for (int z = 17; z <= 18; z++) {
                assertEquals(Plan.AIR, paphos.get(x, 11, z), "Skylight blocked at " + x + "," + z);
            }
        }
        for (int x = 33; x <= 38; x++) {
            for (int z = 13; z <= 14; z++) {
                for (int y = 2; y <= 4; y++) {
                    assertEquals(Plan.AIR, paphos.get(x, y, z),
                            "NE under-stair vault entry blocked at " + x + "," + y + "," + z);
                }
            }
        }
        for (int x = 35; x <= 36; x++) {
            for (int z = 11; z <= 12; z++) {
                for (int y = 2; y <= 5; y++) {
                    assertEquals(Plan.AIR, paphos.get(x, y, z),
                            "NE under-stair vault aisle blocked at " + x + "," + y + "," + z);
                }
            }
        }
        // Upper tower: x = 16..32, z = 8..17 (back wall flush with the north face)
        for (int rx : new int[]{19, 29}) {
            for (int z = 12; z <= 13; z++) {
                for (int y = 12; y <= 15; y++) {
                    assertEquals(Plan.AIR, paphos.get(rx, y, z),
                            "Upper tower room blocked at " + rx + "," + y + "," + z);
                }
            }
        }
        for (int z = 12; z <= 13; z++) {
            assertEquals("minecraft:red_carpet", paphos.get(24, 12, z));
            for (int y = 13; y <= 15; y++) {
                assertEquals(Plan.AIR, paphos.get(24, y, z), "Upper tower mosque blocked at 24," + y + "," + z);
            }
        }
        for (int x = 16; x <= 32; x++) {
            for (int z = 8; z <= 17; z++) {
                assertEquals(Plan.AIR, paphos.get(x, 19, z));
                assertEquals(Plan.AIR, paphos.get(x, 20, z));
            }
        }
        assertTrue(paphos.palette().contains("minecraft:mud_bricks"));

        // Svetitskhoveli: 2-block enclosure stairs (z = 106..107) and 2x2 top landings
        Plan svet = new Plan(catalog.byId("svetitskhoveli").bounds());
        catalog.byId("svetitskhoveli").draw(svet, FLAT_TERRAIN);
        assertTrue(svet.get(69, 3, 106).contains("stairs"));
        assertTrue(svet.get(69, 3, 107).contains("stairs"));
        for (int lx : new int[]{49, 50, 72, 73}) {
            for (int lz : new int[]{106, 107}) {
                assertSolidFloor(svet, lx, 5, lz, "svet walkway landing");
                assertEquals(Plan.AIR, svet.get(lx, 6, lz));
                assertEquals(Plan.AIR, svet.get(lx, 7, lz));
            }
        }

        // Bagrati: 2-block choir gallery stairs ascending west (u = 8..4 -> x = 26..22, v = 6..7 -> z = 36..37)
        // and sanctuary steps facing east (u = 27 -> x = 45)
        Plan bagrati = new Plan(catalog.byId("bagrati").bounds());
        catalog.byId("bagrati").draw(bagrati, FLAT_TERRAIN);
        for (int i = 0; i < 5; i++) {
            int sx = 26 - i;
            int sy = 2 + i;
            for (int sz : new int[]{36, 37}) {
                String stair = bagrati.get(sx, sy, sz);
                assertTrue(stair.contains("stairs") && stair.contains("facing=west"),
                        "Missing choir stair at " + sx + "," + sy + "," + sz + ": " + stair);
                assertEquals(Plan.AIR, bagrati.get(sx, sy + 1, sz));
                assertEquals(Plan.AIR, bagrati.get(sx, sy + 2, sz));
            }
        }
        for (int z = 28; z <= 32; z++) {
            String sancStep = bagrati.get(45, 2, z);
            assertTrue(sancStep.contains("stairs") && sancStep.contains("facing=east"),
                    "Sanctuary stair at z=" + z + " must face east: " + sancStep);
        }

        // Kourion: radial stairways >= 2 wide facing outward, open diazoma, smooth r=22->23 rise, 2-step stage stairs
        Plan kourion = new Plan(catalog.byId("kourion").bounds());
        catalog.byId("kourion").draw(kourion, FLAT_TERRAIN);
        int northStairY = 4; // r = 14 -> seatHeight = 4
        String northStair = kourion.get(36, northStairY, 22);
        assertTrue(northStair.contains("stone_brick_stairs") && northStair.contains("facing=north")
                && (kourion.get(35, northStairY, 22).contains("stone_brick_stairs")
                || kourion.get(37, northStairY, 22).contains("stone_brick_stairs")),
                "Kourion north stair must face away from center and be >=2 wide: " + northStair);
        int diazomaY = topSolidY(kourion, 36, 16);
        int firstUpperY = topSolidY(kourion, 36, 13);
        assertEquals(Plan.AIR, kourion.get(36, diazomaY + 1, 16), "Diazoma radial stair crossing must stay open");
        assertEquals(1, firstUpperY - diazomaY, "Smooth 1-block rise from diazoma r=20..22 to upper tier r=23");
        assertTrue(kourion.get(36, firstUpperY, 13).contains("facing=north"));
        for (int x = 34; x <= 38; x++) {
            assertTrue(kourion.get(x, 1, 37).contains("stairs") && kourion.get(x, 1, 37).contains("facing=south"));
            assertTrue(kourion.get(x, 2, 38).contains("stairs") && kourion.get(x, 2, 38).contains("facing=south"));
            assertEquals(Plan.AIR, kourion.get(x, 3, 38));
            assertTrue(kourion.get(x, 1, 44).contains("stairs") && kourion.get(x, 1, 44).contains("facing=north"));
            assertEquals(Plan.AIR, kourion.get(x, 2, 44));
            assertTrue(kourion.get(x, 2, 43).contains("stairs") && kourion.get(x, 2, 43).contains("facing=north"));
            assertEquals(Plan.AIR, kourion.get(x, 3, 43));
        }
    }

    @Test
    void jerusalemTempleHasUlamAltarMenorahAndHolyOfHolies() {
        Building temple = new BuildingCatalog().byId("temple");
        Plan plan = new Plan(temple.bounds());
        temple.draw(plan, FLAT_TERRAIN);

        // Monumental Ulam facade at y = 54 with gold cornice
        assertEquals("minecraft:gold_block", plan.get(36, 54, 46));
        // Altar of Burnt Offering (unhewn stone + perpetual fire at y = 9)
        assertEquals("minecraft:fire", plan.get(35, 9, 64));
        // Golden Menorah inside Hekhal
        assertEquals("minecraft:gold_block", plan.get(34, 10, 29));
        // Double Veil passage 2 blocks wide (x = 36..37)
        assertEquals(Plan.AIR, plan.get(36, 8, 19));
        assertEquals(Plan.AIR, plan.get(37, 8, 19));
        // Foundation Stone in Holy of Holies
        assertEquals("minecraft:andesite", plan.get(36, 8, 13));
        assertTrue(plan.palette().contains("minecraft:mud_bricks"));
    }

    @Test
    void allDoorsAndPassagesAreWalkable() {
        BuildingCatalog catalog = new BuildingCatalog();

        // Svetitskhoveli: 3 main double doors, walkway passages through gate towers, and 3-wide royal doors
        Plan svet = new Plan(catalog.byId("svetitskhoveli").bounds());
        catalog.byId("svetitskhoveli").draw(svet, FLAT_TERRAIN);
        assertWalkableDoubleDoor(svet, 39, 2, 55, Face.EAST);
        assertWalkableDoubleDoor(svet, 72, 2, 67, Face.NORTH);
        assertWalkableDoubleDoor(svet, 72, 2, 43, Face.SOUTH);
        for (int x = 57; x <= 65; x++) {
            for (int z = 108; z <= 109; z++) {
                assertSolidFloor(svet, x, 5, z, "south gate tower walkway");
                assertEquals(Plan.AIR, svet.get(x, 6, z));
                assertEquals(Plan.AIR, svet.get(x, 7, z));
                assertEquals(Plan.AIR, svet.get(x, 8, z));
            }
        }
        for (int z = 51; z <= 59; z++) {
            for (int x = 1; x <= 2; x++) {
                assertSolidFloor(svet, x, 5, z, "west gate tower walkway");
                assertEquals(Plan.AIR, svet.get(x, 6, z));
                assertEquals(Plan.AIR, svet.get(x, 7, z));
                assertEquals(Plan.AIR, svet.get(x, 8, z));
            }
        }
        for (int z = 54; z <= 56; z++) {
            for (int y = 2; y <= 4; y++) {
                assertEquals(Plan.AIR, svet.get(78, y, z), "Royal doors opening blocked at z=" + z + " y=" + y);
            }
        }

        // Bagrati: 3 west doors, south portal door with full jambs/lintel, and clear portico plaques
        Plan bagrati = new Plan(catalog.byId("bagrati").bounds());
        catalog.byId("bagrati").draw(bagrati, FLAT_TERRAIN);
        assertWalkableDoubleDoor(bagrati, 18, 2, 26, Face.EAST);
        assertWalkableDoubleDoor(bagrati, 18, 2, 30, Face.EAST);
        assertWalkableDoubleDoor(bagrati, 18, 2, 33, Face.EAST);
        assertWalkableDoubleDoor(bagrati, 42, 2, 44, Face.NORTH);
        assertTrue(bagrati.signs.stream().noneMatch(s -> s.x() == 13 && s.y() == 3));
        assertTrue(bagrati.signs.stream().anyMatch(s -> s.x() == 12 && s.y() == 3 && s.z() == 25));
        assertTrue(bagrati.signs.stream().anyMatch(s -> s.x() == 12 && s.y() == 3 && s.z() == 35));
        for (int y = 2; y <= 6; y++) {
            assertNotEquals(Plan.AIR, bagrati.get(41, y, 44), "Left jamb missing at y=" + y);
            assertNotEquals(Plan.AIR, bagrati.get(44, y, 44), "Right jamb missing at y=" + y);
        }
        assertNotEquals(Plan.AIR, bagrati.get(42, 4, 44));
        assertNotEquals(Plan.AIR, bagrati.get(43, 4, 44));
        assertTrue(bagrati.get(42, 1, 50).contains("facing=north"));
        assertTrue(bagrati.get(12, 1, 30).contains("facing=east"));

        // Paphos: all 10 double doors (main gate, 6 ground chambers, 3 upper-tower rooms) + full north-wall staircase
        Plan paphos = new Plan(catalog.byId("paphos").bounds());
        catalog.byId("paphos").draw(paphos, FLAT_TERRAIN);
        assertWalkableDoubleDoor(paphos, 27, 2, 26, Face.NORTH);
        assertWalkableDoubleDoor(paphos, 12, 2, 14, Face.NORTH);
        assertWalkableDoubleDoor(paphos, 22, 2, 20, Face.SOUTH);
        assertWalkableDoubleDoor(paphos, 22, 2, 15, Face.NORTH);
        assertWalkableDoubleDoor(paphos, 32, 2, 20, Face.SOUTH);
        assertWalkableDoubleDoor(paphos, 35, 2, 15, Face.NORTH);
        assertWalkableDoubleDoor(paphos, 41, 2, 20, Face.SOUTH);
        assertWalkableDoubleDoor(paphos, 23, 12, 17, Face.NORTH);
        assertWalkableDoubleDoor(paphos, 21, 12, 12, Face.WEST);
        assertWalkableDoubleDoor(paphos, 27, 12, 12, Face.EAST);
        for (int z = 11; z <= 12; z++) {
            for (int i = 0; i <= 9; i++) {
                int x = 28 + i;
                int y = 2 + i;
                assertTrue(paphos.get(x, y, z).contains("stairs"), "Missing stair at " + x + "," + y + "," + z);
                assertEquals(Plan.AIR, paphos.get(x, y + 1, z), "Blocked headroom+1 at " + x + "," + y + "," + z);
                assertEquals(Plan.AIR, paphos.get(x, y + 2, z), "Blocked headroom+2 at " + x + "," + y + "," + z);
            }
            assertNotEquals(Plan.AIR, paphos.get(38, 11, z));
            assertEquals(Plan.AIR, paphos.get(38, 12, z));
            assertEquals(Plan.AIR, paphos.get(38, 13, z));
        }

        // Jerusalem Temple: side chamber double doors, flush steps at z=50, and 2-block multi-floor stairs
        Plan temple = new Plan(catalog.byId("temple").bounds());
        catalog.byId("temple").draw(temple, FLAT_TERRAIN);
        assertWalkableDoubleDoor(temple, 28, 7, 40, Face.NORTH);
        assertWalkableDoubleDoor(temple, 44, 7, 40, Face.NORTH);
        assertEquals(Plan.AIR, temple.get(36, 7, 50));
        for (int doorX : new int[]{28, 44}) {
            for (int x = doorX; x <= doorX + 1; x++) {
                for (int i = 0; i <= 6; i++) {
                    int z = 32 - i;
                    int y = 7 + i;
                    assertTrue(temple.get(x, y, z).contains("stairs"));
                    assertEquals(Plan.AIR, temple.get(x, y + 1, z));
                    assertEquals(Plan.AIR, temple.get(x, y + 2, z));
                }
                for (int i = 0; i <= 5; i++) {
                    int z = 22 - i;
                    int y = 14 + i;
                    assertTrue(temple.get(x, y, z).contains("stairs"));
                    assertEquals(Plan.AIR, temple.get(x, y + 1, z));
                    assertEquals(Plan.AIR, temple.get(x, y + 2, z));
                }
            }
        }
    }

    private static void assertWalkableDoubleDoor(Plan plan, int x, int y, int z, Face intoRoom) {
        boolean alongX = intoRoom == Face.NORTH || intoRoom == Face.SOUTH;
        int x2 = alongX ? x + 1 : x;
        int z2 = alongX ? z : z + 1;

        String leftLower = plan.get(x, y, z);
        String rightLower = plan.get(x2, y, z2);
        String leftUpper = plan.get(x, y + 1, z);
        String rightUpper = plan.get(x2, y + 1, z2);
        assertNotNull(leftLower);
        assertNotNull(rightLower);
        assertTrue(leftLower.contains("_door") && leftUpper.contains("_door"),
                "Missing first door leaf at " + x + "," + y + "," + z);
        assertTrue(rightLower.contains("_door") && rightUpper.contains("_door"),
                "Missing second door leaf at " + x2 + "," + y + "," + z2);
        assertTrue((leftLower.contains("hinge=left") && rightLower.contains("hinge=right"))
                        || (leftLower.contains("hinge=right") && rightLower.contains("hinge=left")),
                "Door hinges must be opposite at " + x + "," + y + "," + z);

        int[][] leafCoords = {{x, z}, {x2, z2}};
        for (int[] lc : leafCoords) {
            int lx = lc[0], lz = lc[1];
            int outX = lx - intoRoom.dx, outZ = lz - intoRoom.dz;
            int inX = lx + intoRoom.dx, inZ = lz + intoRoom.dz;

            assertSolidFloor(plan, lx, y - 1, lz, "under door leaf");
            assertSolidFloor(plan, outX, y - 1, outZ, "outside door");
            assertSolidFloor(plan, inX, y - 1, inZ, "inside door");

            assertEquals(Plan.AIR, plan.get(outX, y, outZ), "Blocked outside lower at " + outX + "," + y + "," + outZ);
            assertEquals(Plan.AIR, plan.get(outX, y + 1, outZ), "Blocked outside upper at " + outX + "," + (y + 1) + "," + outZ);
            assertEquals(Plan.AIR, plan.get(inX, y, inZ), "Blocked inside lower at " + inX + "," + y + "," + inZ);
            assertEquals(Plan.AIR, plan.get(inX, y + 1, inZ), "Blocked inside upper at " + inX + "," + (y + 1) + "," + inZ);
        }
    }

    private static void assertSolidFloor(Plan plan, int x, int y, int z, String where) {
        String s = plan.get(x, y, z);
        assertNotNull(s, "Null floor " + where + " at " + x + "," + y + "," + z);
        assertNotEquals(Plan.AIR, s, "Air floor " + where + " at " + x + "," + y + "," + z);
        assertNotEquals("minecraft:water", s, "Water floor " + where + " at " + x + "," + y + "," + z);
    }

    private static int topSolidY(Plan plan, int x, int z) {
        for (int y = plan.maxY; y >= plan.minY; y--) {
            String s = plan.get(x, y, z);
            if (s != null && !s.equals(Plan.AIR)) {
                return y;
            }
        }
        return plan.minY - 1;
    }

    @Test
    void everyDoorInEveryBuildingIsWalkableDoubleDoor() {
        BuildingCatalog catalog = new BuildingCatalog();
        for (Building b : catalog.all()) {
            Plan plan = new Plan(b.bounds());
            b.draw(plan, FLAT_TERRAIN);
            Set<String> paired = new HashSet<>();

            for (int x = plan.minX; x <= plan.maxX; x++) {
                for (int z = plan.minZ; z <= plan.maxZ; z++) {
                    for (int y = plan.minY; y <= plan.maxY; y++) {
                        String s = plan.get(x, y, z);
                        if (s == null || !s.contains("_door[")) {
                            continue;
                        }
                        if (s.contains("half=upper")) {
                            String below = plan.get(x, y - 1, z);
                            assertTrue(below != null && below.contains("_door[") && below.contains("half=lower"),
                                    b.id() + " upper door without lower half at " + x + "," + y + "," + z);
                            continue;
                        }
                        if (!paired.add(x + "," + y + "," + z)) {
                            continue;
                        }
                        Face facing = parseDoorFacing(s, b.id(), x, y, z);
                        assertWalkableDoubleDoor(plan, x, y, z, facing);
                        boolean alongX = facing == Face.NORTH || facing == Face.SOUTH;
                        int x2 = alongX ? x + 1 : x;
                        int z2 = alongX ? z : z + 1;
                        paired.add(x2 + "," + y + "," + z2);
                    }
                }
            }
        }
    }

    private static Face parseDoorFacing(String state, String buildingId, int x, int y, int z) {
        for (Face f : Face.values()) {
            if (state.contains("facing=" + f.id())) {
                return f;
            }
        }
        fail(buildingId + " door missing facing at " + x + "," + y + "," + z + ": " + state);
        return Face.NORTH;
    }

    @Test
    void eustoliosHouseHasPeristyleMosaicsHypocaustAndWalkableAccess() {
        Building eustolios = new BuildingCatalog().byId("eustolios");
        Plan plan = new Plan(eustolios.bounds());
        eustolios.draw(plan, FLAT_TERRAIN);

        // Entrance 5-wide steps (x = 24..28, z = 43) and 2-wide Praefurnium steps (x = 2, z = 10..11)
        for (int x = 24; x <= 28; x++) {
            assertTrue(plan.get(x, 1, 43).contains("stairs") && plan.get(x, 1, 43).contains("facing=north"));
            assertEquals(Plan.AIR, plan.get(x, 2, 43));
        }
        for (int z = 10; z <= 11; z++) {
            assertTrue(plan.get(2, 1, z).contains("stairs") && plan.get(2, 1, z).contains("facing=east"));
            assertEquals(Plan.AIR, plan.get(2, 2, z));
        }
        // 4-wide marble steps into raised Frigidarium (x = 35..38, z = 17)
        for (int x = 35; x <= 38; x++) {
            assertTrue(plan.get(x, 2, 17).contains("stairs") && plan.get(x, 2, 17).contains("facing=north"));
            assertEquals(Plan.AIR, plan.get(x, 3, 17));
            assertEquals(Plan.AIR, plan.get(x, 3, 16));
        }

        // All 8 double doors walkable
        assertWalkableDoubleDoor(plan, 25, 2, 41, Face.NORTH);
        assertWalkableDoubleDoor(plan, 8, 2, 35, Face.SOUTH);
        assertWalkableDoubleDoor(plan, 16, 2, 35, Face.SOUTH);
        assertWalkableDoubleDoor(plan, 35, 2, 35, Face.SOUTH);
        assertWalkableDoubleDoor(plan, 43, 2, 35, Face.SOUTH);
        assertWalkableDoubleDoor(plan, 4, 2, 10, Face.EAST);
        assertWalkableDoubleDoor(plan, 20, 3, 10, Face.EAST);
        assertWalkableDoubleDoor(plan, 29, 3, 10, Face.EAST);

        // Peristyle fish pond & fountain, Ktisis mosaic center, plunge pools, glazed terracotta mosaics
        assertEquals("minecraft:water", plan.get(25, 1, 25));
        assertEquals("minecraft:chiseled_quartz_block", plan.get(26, 2, 25));
        assertEquals("minecraft:orange_terracotta", plan.get(36, 2, 10));
        assertEquals("minecraft:water", plan.get(15, 2, 7));
        assertEquals("minecraft:water", plan.get(44, 2, 8));
        assertTrue(plan.palette().stream().anyMatch(s -> s.startsWith("minecraft:blue_glazed_terracotta")));
        assertTrue(plan.palette().stream().anyMatch(s -> s.startsWith("minecraft:orange_glazed_terracotta")));

        // Sub-floor Hypocaust under Caldarium & Tepidarium with glass viewing windows
        assertEquals("minecraft:glass", plan.get(14, 2, 12));
        assertEquals(Plan.AIR, plan.get(14, 1, 12));
        assertEquals("minecraft:magma_block", plan.get(14, 0, 12));
        assertEquals("minecraft:glass", plan.get(24, 2, 9));
        assertEquals("minecraft:magma_block", plan.get(24, 0, 9));
    }

    @Test
    void gladiatorsHouseHasAtriumTriforiumMosaicsAndBaths() {
        Building gladiators = new BuildingCatalog().byId("gladiators");
        Plan plan = new Plan(gladiators.bounds());
        gladiators.draw(plan, FLAT_TERRAIN);

        // 4-wide entrance stairs (x = 20..23, z = 37) and 3-wide bath stairs (x = 34..36, z = 26)
        for (int x = 20; x <= 23; x++) {
            assertTrue(plan.get(x, 1, 37).contains("stairs") && plan.get(x, 1, 37).contains("facing=north"));
            assertEquals(Plan.AIR, plan.get(x, 2, 37));
        }
        for (int x = 34; x <= 36; x++) {
            assertTrue(plan.get(x, 2, 26).contains("stairs") && plan.get(x, 2, 26).contains("facing=north"));
            assertEquals(Plan.AIR, plan.get(x, 3, 26));
            assertEquals(Plan.AIR, plan.get(x, 3, 25));
        }

        // All 6 double doors walkable
        assertWalkableDoubleDoor(plan, 21, 2, 35, Face.NORTH);
        assertWalkableDoubleDoor(plan, 11, 2, 9, Face.WEST);
        assertWalkableDoubleDoor(plan, 11, 2, 18, Face.WEST);
        assertWalkableDoubleDoor(plan, 11, 2, 26, Face.WEST);
        assertWalkableDoubleDoor(plan, 30, 2, 27, Face.EAST);
        assertWalkableDoubleDoor(plan, 34, 3, 15, Face.NORTH);

        // Triforium triple colonnaded openings into North Reception Hall (z = 14)
        for (int tx : new int[]{14, 19, 24}) {
            for (int x = tx; x <= tx + 2; x++) {
                for (int y = 2; y <= 5; y++) {
                    assertEquals(Plan.AIR, plan.get(x, y, 14));
                }
            }
        }

        // Impluvium, East Portico gladiator combat mosaic panels + inscriptions, eastern bath pools & hypocaust
        assertEquals("minecraft:water", plan.get(21, 1, 31));
        assertEquals("minecraft:yellow_terracotta", plan.get(27, 1, 18));
        assertEquals("minecraft:gold_block", plan.get(27, 1, 24));
        assertTrue(plan.signs.stream().anyMatch(s -> s.lines().get(0).contains("ΜΑΡΓΑΡΙΤΗΣ")));
        assertEquals("minecraft:water", plan.get(37, 2, 19));
        assertEquals("minecraft:water", plan.get(35, 2, 7));
        assertEquals("minecraft:glass", plan.get(34, 2, 11));
        assertEquals("minecraft:magma_block", plan.get(34, 0, 11));
    }

    @Test
    void allLanternsSignsAndFloorDecorHaveValidSupport() {
        BuildingCatalog catalog = new BuildingCatalog();
        for (Building b : catalog.all()) {
            Plan plan = new Plan(b.bounds());
            b.draw(plan, FLAT_TERRAIN);

            for (int x = plan.minX; x <= plan.maxX; x++) {
                for (int z = plan.minZ; z <= plan.maxZ; z++) {
                    for (int y = plan.minY; y <= plan.maxY; y++) {
                        String s = plan.get(x, y, z);
                        if (s == null || s.equals(Plan.AIR)) {
                            continue;
                        }
                        if (s.contains("lantern[") && s.contains("hanging=true")) {
                            String above = y + 1 <= plan.maxY ? plan.get(x, y + 1, z) : null;
                            assertFalse(isAirOrWater(above)
                                            || above.contains("slab[type=bottom]")
                                            || (above.contains("_stairs[") && above.contains("half=bottom")),
                                    b.id() + " floating hanging lantern at " + x + "," + y + "," + z + " (above=" + above + ")");
                        }
                        if ((s.contains("lantern[") && s.contains("hanging=false"))
                                || s.contains("candle") || s.contains("flower_pot") || s.contains("lectern")
                                || s.contains("_carpet") || s.contains("campfire")
                                || (s.contains("torch") && !s.contains("wall_torch"))) {
                            String below = y - 1 >= plan.minY ? plan.get(x, y - 1, z) : null;
                            assertFalse(isAirOrWater(below)
                                            || below.contains("slab[type=bottom]")
                                            || below.contains("_carpet"),
                                    b.id() + " floating floor decor " + s + " at " + x + "," + y + "," + z + " (below=" + below + ")");
                        }
                        if (s.contains("wall_sign") || s.contains("wall_torch")) {
                            Face f = parseDoorFacing(s, b.id(), x, y, z);
                            int bx = x - f.dx;
                            int bz = z - f.dz;
                            String back = (bx >= plan.minX && bx <= plan.maxX && bz >= plan.minZ && bz <= plan.maxZ)
                                    ? plan.get(bx, y, bz) : null;
                            assertFalse(isNonSolidWallBacking(back),
                                    b.id() + " unsupported wall attachment " + s + " at " + x + "," + y + "," + z + " (back=" + back + ")");
                        }
                    }
                }
            }
        }
    }

    @Test
    void everyDoorAndLecternIsReachableFromOutside() {
        BuildingCatalog catalog = new BuildingCatalog();
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        for (Building b : catalog.all()) {
            Plan plan = new Plan(b.bounds());
            b.draw(plan, FLAT_TERRAIN);

            Set<Long> visited = reachableFromOutside(plan);
            for (int x = plan.minX; x <= plan.maxX; x++) {
                for (int z = plan.minZ; z <= plan.maxZ; z++) {
                    for (int y = plan.minY; y <= plan.maxY; y++) {
                        String s = plan.get(x, y, z);
                        if (s == null || !s.contains("_door[") || !s.contains("half=lower")) {
                            continue;
                        }
                        Face f = parseDoorFacing(s, b.id(), x, y, z);
                        assertTrue(visited.contains(packCoord(x + f.dx, y - 1, z + f.dz)),
                                b.id() + " door inside unreachable at " + x + "," + y + "," + z);
                        assertTrue(visited.contains(packCoord(x - f.dx, y - 1, z - f.dz)),
                                b.id() + " door outside unreachable at " + x + "," + y + "," + z);
                    }
                }
            }

            for (int[] lec : plan.lecterns) {
                boolean reachable = false;
                for (int[] d : dirs) {
                    for (int dy = -1; dy <= 0; dy++) {
                        if (visited.contains(packCoord(lec[0] + d[0], lec[1] - 1 + dy, lec[2] + d[1]))) {
                            reachable = true;
                        }
                    }
                }
                assertTrue(reachable, b.id() + " lectern unreachable at " + lec[0] + "," + lec[1] + "," + lec[2]);
            }
        }
    }

    @Test
    void tombsHaveTwelveColumnsAndEveryRoomCanBeEntered() {
        Building tombs = new BuildingCatalog().byId("tombs");
        Plan plan = new Plan(tombs.bounds());
        tombs.draw(plan, FLAT_TERRAIN);
        int columns = 0;
        for (int x = 14; x <= 23; x++) {
            for (int z = 12; z <= 21; z++) {
                if (!Plan.AIR.equals(plan.get(x, -4, z))) {
                    columns++;
                }
            }
        }
        assertEquals(12, columns);
        Set<Long> visited = reachableFromOutside(plan);
        assertTrue(visited.contains(packCoord(18, -6, 16)), "court");
        assertTrue(visited.contains(packCoord(31, -6, 16)), "burial chamber");
        assertTrue(visited.contains(packCoord(7, -6, 17)), "ceremonial hall");
        assertTrue(visited.contains(packCoord(12, -6, 29)), "robbed tomb");
        assertTrue(visited.contains(packCoord(7, -2, 0)), "tomb 1");
    }

    /** Every place a walking player can get to from the south edge of the plan. */
    private static Set<Long> reachableFromOutside(Plan plan) {
        int[][] dirs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        Queue<int[]> queue = new ArrayDeque<>();
        Set<Long> visited = new HashSet<>();
        for (int x = plan.minX; x <= plan.maxX; x++) {
            for (int y = -1; y <= 10; y++) {
                if (canStand(plan, x, y, plan.maxZ)) {
                    long k = packCoord(x, y, plan.maxZ);
                    if (visited.add(k)) {
                        queue.add(new int[]{x, y, plan.maxZ});
                    }
                }
            }
        }

        while (!queue.isEmpty()) {
            int[] cur = queue.poll();
            int x = cur[0], y = cur[1], z = cur[2];
            for (int[] d : dirs) {
                int nx = x + d[0];
                int nz = z + d[1];
                for (int dy : new int[]{0, 1, -1}) {
                    int ny = y + dy;
                    if (!canStand(plan, nx, ny, nz)) {
                        continue;
                    }
                    if (dy == 1 && !isWalkPassable(worldAt(plan, x, y + 3, z))) {
                        continue;
                    }
                    if (dy == -1 && !isWalkPassable(worldAt(plan, nx, y + 2, nz))) {
                        continue;
                    }
                    long nk = packCoord(nx, ny, nz);
                    if (visited.add(nk)) {
                        queue.add(new int[]{nx, ny, nz});
                    }
                }
            }
        }
        return visited;
    }

    private static boolean isAirOrWater(String s) {
        return s == null || s.equals(Plan.AIR) || s.startsWith("minecraft:water");
    }

    private static boolean isNonSolidWallBacking(String s) {
        if (isAirOrWater(s)) {
            return true;
        }
        return s.contains("iron_bars") || s.contains("glass_pane") || s.contains("fence")
                || s.contains("_door") || s.contains("slab[type=bottom]");
    }

    private static String worldAt(Plan plan, int x, int y, int z) {
        String s = plan.get(x, y, z);
        if (s != null) {
            return s;
        }
        return y <= -1 ? "minecraft:grass_block" : Plan.AIR;
    }

    private static boolean isWalkPassable(String s) {
        if (s == null || s.equals(Plan.AIR)) {
            return true;
        }
        return s.contains("_door[") || s.contains("_carpet") || s.contains("wall_sign")
                || s.contains("wall_torch") || s.contains("banner");
    }

    private static boolean isWalkFloor(String s) {
        if (s == null || s.equals(Plan.AIR)) {
            return false;
        }
        if (s.startsWith("minecraft:water") || s.startsWith("minecraft:lava") || s.startsWith("minecraft:fire")) {
            return false;
        }
        if (s.contains("fence") || s.contains("_wall") || s.contains("iron_bars") || s.contains("glass_pane")) {
            return false;
        }
        return !isWalkPassable(s);
    }

    private static boolean canStand(Plan plan, int x, int y, int z) {
        if (x < plan.minX || x > plan.maxX || z < plan.minZ || z > plan.maxZ || y < plan.minY || y + 2 > plan.maxY) {
            return false;
        }
        return isWalkFloor(worldAt(plan, x, y, z))
                && isWalkPassable(worldAt(plan, x, y + 1, z))
                && isWalkPassable(worldAt(plan, x, y + 2, z));
    }

    private static long packCoord(int x, int y, int z) {
        return (((long) (x + 1000)) << 40) | (((long) (y + 1000)) << 20) | (long) (z + 1000);
    }

    @Test
    void everyRegisteredSeatIsBottomStairWithOpenHeadroom() {
        BuildingCatalog catalog = new BuildingCatalog();
        Map<String, Integer> counts = new java.util.HashMap<>();
        for (Building b : catalog.all()) {
            Plan plan = new Plan(b.bounds());
            b.draw(plan, FLAT_TERRAIN);
            counts.put(b.id(), plan.seats.size());

            for (Plan.Seat seat : plan.seats) {
                String block = plan.get(seat.x(), seat.y(), seat.z());
                assertNotNull(block, b.id() + " missing seat block at " + seat.x() + "," + seat.y() + "," + seat.z());
                assertTrue(block.contains("_stairs[") && block.contains("half=bottom"),
                        b.id() + " seat must be bottom stair at " + seat.x() + "," + seat.y() + "," + seat.z() + ": " + block);
                assertEquals(Plan.AIR, plan.get(seat.x(), seat.y() + 1, seat.z()),
                        b.id() + " seat headroom+1 blocked at " + seat.x() + "," + seat.y() + "," + seat.z());
                assertEquals(Plan.AIR, plan.get(seat.x(), seat.y() + 2, seat.z()),
                        b.id() + " seat headroom+2 blocked at " + seat.x() + "," + seat.y() + "," + seat.z());
                assertTrue(seat.carpet().endsWith("_carpet"), b.id() + " invalid cushion material: " + seat.carpet());
            }
        }
        assertTrue(counts.get("eustolios") >= 21);
        assertTrue(counts.get("gladiators") >= 15);
        assertTrue(counts.get("paphos") >= 11);
        assertTrue(counts.get("bagrati") >= 15);
        assertTrue(counts.get("svetitskhoveli") >= 15);
        assertEquals(4, counts.get("apollo"));
    }

    @Test
    void refactoredBuildingsMatchExactBaselineSnapshots() throws Exception {
        BuildingCatalog catalog = new BuildingCatalog();
        for (Building b : catalog.all()) {
            Plan plan = new Plan(b.bounds());
            b.draw(plan, FLAT_TERRAIN);

            int nonNull = 0;
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            List<String> palette = plan.palette();
            for (int i = 0; i < plan.volume(); i++) {
                int raw = plan.rawAt(i);
                if (raw != 0) {
                    nonNull++;
                    md.update((i + ":" + palette.get(raw - 1) + "\n").getBytes(StandardCharsets.UTF_8));
                }
            }
            for (Plan.SignText sign : plan.signs) {
                md.update(("SIGN:" + sign.x() + "," + sign.y() + "," + sign.z() + ":" + String.join("|", sign.lines()) + "\n")
                        .getBytes(StandardCharsets.UTF_8));
            }
            for (int[] lec : plan.lecterns) {
                md.update(("LECTERN:" + lec[0] + "," + lec[1] + "," + lec[2] + "\n").getBytes(StandardCharsets.UTF_8));
            }
            for (Plan.Seat seat : plan.seats) {
                md.update(("SEAT:" + seat.x() + "," + seat.y() + "," + seat.z() + ":" + seat.carpet() + "\n")
                        .getBytes(StandardCharsets.UTF_8));
            }
            String hash = HexFormat.of().formatHex(md.digest());

            ExpectedSnapshot exp = EXPECTED.get(b.id());
            if (exp == null) {
                System.out.printf("NEW SNAPSHOT %s nonNull=%d palette=%d signs=%d lecterns=%d seats=%d sha256=%s%n",
                        b.id(), nonNull, palette.size(), plan.signs.size(), plan.lecterns.size(), plan.seats.size(), hash);
                continue;
            }
            assertEquals(exp.nonNull(), nonNull, b.id() + " nonNull");
            assertEquals(exp.palette(), palette.size(), b.id() + " palette");
            assertEquals(exp.signs(), plan.signs.size(), b.id() + " signs");
            assertEquals(exp.lecterns(), plan.lecterns.size(), b.id() + " lecterns");
            assertEquals(exp.seats(), plan.seats.size(), b.id() + " seats");
            assertEquals(exp.sha256(), hash, b.id() + " sha256");
        }
    }
}
