package com.server.greatbuildings.faith;

import com.server.greatbuildings.buildings.BuildingCatalog;
import com.server.greatbuildings.model.Building;
import com.server.greatbuildings.model.Plan;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.structure.StructureRotation;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class FaithTest {

    private static Plan plan(Cult cult) {
        Building b = new BuildingCatalog().byId(cult.id());
        assertArrayEquals(new int[]{cult.planAx(), cult.planAz()}, b.anchor());
        Plan plan = new Plan(b.bounds());
        b.draw(plan, (x, z) -> 0);
        return plan;
    }

    @Test
    void recognisesEveryRotation() {
        for (Cult cult : List.of(Cult.TEMPLE, Cult.APOLLO, Cult.SHOP)) {
            for (StructureRotation rotation : StructureRotation.values()) {
                Cult.Site real = new Cult.Site(cult, -2212, 101, -144, rotation);
                Set<List<Integer>> gold = new HashSet<>();
                cult.gold().forEach(s -> gold.add(List.of(real.x(s), real.y(s), real.z(s))));
                assertEquals(real, cult.detect(-2212, 102, -144, (x, y, z) -> gold.contains(List.of(x, y, z))));
            }
            assertNull(cult.detect(0, 64, 0, (x, y, z) -> false));
        }
    }

    @Test
    void shopHasRoomForItsMerchantBehindTheCounter() {
        Plan plan = plan(Cult.SHOP);
        for (Cult.Spot s : Cult.SHOP.gold()) {
            assertTrue(plan.get(s.x(), s.y(), s.z()).startsWith("minecraft:stripped_dark_oak_wood"));
        }
        Cult.Spot m = Cult.SHOP.stalls().getFirst();
        assertFree(plan, m.x(), m.y(), m.z());
        // Customers reach him over the counter
        assertPassable(plan, m.x(), m.y() + 1, m.z() + 1);
        assertFree(plan, m.x(), m.y(), m.z() + 2);
    }

    @Test
    void planPositionIsTheInverseOfWorldPosition() {
        for (StructureRotation rotation : StructureRotation.values()) {
            Cult.Site site = new Cult.Site(Cult.TEMPLE, -2212, 101, -144, rotation);
            for (Cult.Spot s : Cult.TEMPLE.route()) {
                assertEquals(s, site.plan(site.x(s), site.y(s), site.z(s)));
            }
        }
    }

    @Test
    void repairsAtTheNextRepairHour() {
        var zone = java.time.ZoneId.of("Europe/Athens");
        var evening = java.time.ZonedDateTime.of(2026, 12, 27, 16, 0, 0, 0, zone);
        assertEquals(evening.plusHours(13).toInstant().toEpochMilli(), Guardian.nextRepair(evening, 5));
        var five = java.time.ZonedDateTime.of(2026, 12, 27, 5, 0, 0, 0, zone);
        assertEquals(five.plusDays(1).toInstant().toEpochMilli(), Guardian.nextRepair(five, 5));
    }

    @Test
    void onlyTheBuildingsOwnBlocksCount() {
        Plan plan = plan(Cult.APOLLO);
        Cult.Site site = new Cult.Site(Cult.APOLLO, 15, 0, 34, StructureRotation.NONE);
        assertTrue(Guardian.belongs(plan, site, 15, 4, 17, Material.GOLD_BLOCK));
        assertFalse(Guardian.belongs(plan, site, 15, 4, 17, Material.DIRT));
        assertFalse(Guardian.belongs(plan, site, 15, 1, 7, Material.CHEST));
        assertFalse(Guardian.belongs(plan, site, 500, 4, 17, Material.GOLD_BLOCK));
    }

    @Test
    void chestFrontTurnsWithTheBuilding() {
        assertEquals(BlockFace.SOUTH, new Cult.Site(Cult.APOLLO, 0, 0, 0, StructureRotation.NONE).face(BlockFace.SOUTH));
        assertEquals(BlockFace.NORTH, new Cult.Site(Cult.APOLLO, 0, 0, 0, StructureRotation.CLOCKWISE_180).face(BlockFace.SOUTH));
        assertEquals(BlockFace.WEST, new Cult.Site(Cult.APOLLO, 0, 0, 0, StructureRotation.CLOCKWISE_90).face(BlockFace.SOUTH));
    }

    @Test
    void placesMatchThePlans() {
        for (Cult cult : Cult.ALL) {
            Plan plan = plan(cult);
            for (Cult.Spot s : cult.gold()) {
                assertEquals("minecraft:gold_block", plan.get(s.x(), s.y(), s.z()));
            }
            for (Cult.Spot s : cult.stalls()) {
                assertFree(plan, s.x(), s.y(), s.z());
            }
            assertFree(plan, cult.chest().x(), cult.chest().y(), cult.chest().z());
            List<Cult.Spot> route = cult.route();
            for (int i = 1; i < route.size(); i++) {
                Cult.Spot a = route.get(i - 1), b = route.get(i);
                int steps = 4 * Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z()));
                for (int k = 0; k <= steps; k++) {
                    double t = (double) k / steps;
                    int x = (int) Math.floor(a.x() + 0.5 + (b.x() - a.x()) * t);
                    int z = (int) Math.floor(a.z() + 0.5 + (b.z() - a.z()) * t);
                    double y = a.y() + (b.y() - a.y()) * t;
                    // The head must never be inside a block; feet may brush stairs on a slope.
                    assertPassable(plan, x, (int) Math.floor(y + 1.6), z);
                    if (a.y() == b.y()) {
                        assertPassable(plan, x, a.y(), z);
                    }
                    assertFalse(new Cult.Spot(x, a.y(), z).equals(cult.chest()), "walks through the chest");
                }
                assertFree(plan, b.x(), b.y(), b.z());
            }
        }
    }

    private static void assertFree(Plan plan, int x, int y, int z) {
        assertPassable(plan, x, y, z);
        assertPassable(plan, x, y + 1, z);
        String floor = plan.get(x, y - 1, z);
        assertTrue(floor != null && !floor.equals(Plan.AIR), "no floor under " + x + " " + y + " " + z);
    }

    private static void assertPassable(Plan plan, int x, int y, int z) {
        String block = plan.get(x, y, z);
        assertTrue(block == null || block.equals(Plan.AIR), block + " at " + x + " " + y + " " + z);
    }

    @Test
    void leadsInShortLegsAndNamesTheDirection() {
        assertArrayEquals(new double[]{12, 0}, Guidance.next(0, 0, 100, 0, 12, 0), 1e-9);
        assertArrayEquals(new double[]{5, 5}, Guidance.next(0, 0, 5, 5, 12, 1), 1e-9);
        assertEquals("Храм на востоке, примерно в 1200 блоках отсюда.", Guidance.directions("Храм", 1234, 0));
        assertTrue(Guidance.directions("Храм", 10, 10).contains("рядом"));
        assertEquals(0f, Guidance.yaw(0, 1), 1e-4);
        assertEquals(-90f, Guidance.yaw(1, 0), 1e-4);
    }

    /** The faith is made up for the Minecraft world: no real religious terms in what the characters say or sell. */
    @Test
    void textsHaveNoRealReligiousTerms() throws Exception {
        String config = Files.readString(Path.of("src/main/resources/config.yml"));
        StringBuilder text = new StringBuilder(config.substring(config.indexOf("\nfaith:")));
        try (var files = Files.list(Path.of("src/main/java/com/server/greatbuildings/faith"))) {
            for (Path f : files.toList()) {
                text.append(Files.readString(f));
            }
        }
        String all = text.toString().toLowerCase(Locale.ROOT);
        for (String term : List.of("тора", "талмуд", "иуде", "еврей", "израил", "иерусалим", "синагог", "раввин",
                "суббот", "шаббат", "кошер", "менор", "ханук", "песах", "пасх", "моисе", "авраам", "египет", "мессия",
                "машиах", "скрижал", "завет", "заповед", "яхве", "господ", "левит", "коэн", "миква", "маца", "сион",
                "библи", "пророк", "ковчег", "аминь", "амен")) {
            assertFalse(java.util.regex.Pattern.compile("(?<![а-яё])" + term).matcher(all).find(), "real term: " + term);
        }
    }
}
