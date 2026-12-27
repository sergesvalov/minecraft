package com.server.greatbuildings.faith;

import com.server.greatbuildings.buildings.BuildingCatalog;
import com.server.greatbuildings.model.Building;
import com.server.greatbuildings.model.Plan;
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

    private static Plan temple() {
        Building b = new BuildingCatalog().byId("temple");
        assertArrayEquals(new int[]{TempleSite.PLAN_AX, TempleSite.PLAN_AZ}, b.anchor());
        Plan plan = new Plan(b.bounds());
        b.draw(plan, (x, z) -> 0);
        return plan;
    }

    @Test
    void recognisesEveryRotation() {
        for (StructureRotation rotation : StructureRotation.values()) {
            TempleSite real = new TempleSite(-2212, 101, -144, rotation);
            Set<List<Integer>> gold = new HashSet<>();
            TempleSite.GATE_BEAM.forEach(s -> gold.add(List.of(real.x(s), real.y(s), real.z(s))));
            assertEquals(real, TempleSite.detect(-2212, 102, -144, (x, y, z) -> gold.contains(List.of(x, y, z))));
        }
        assertNull(TempleSite.detect(0, 64, 0, (x, y, z) -> false));
    }

    @Test
    void gateBeamAndStandingPlacesMatchThePlan() {
        Plan plan = temple();
        for (TempleSite.Spot s : TempleSite.GATE_BEAM) {
            assertEquals("minecraft:gold_block", plan.get(s.x(), s.y(), s.z()));
        }
        for (TempleSite.Spot s : TempleSite.STALLS) {
            assertFree(plan, s.x(), s.y(), s.z());
        }
        List<TempleSite.Spot> route = TempleSite.PRIEST_ROUTE;
        for (int i = 1; i < route.size(); i++) {
            TempleSite.Spot a = route.get(i - 1), b = route.get(i);
            int steps = 4 * Math.max(Math.abs(a.x() - b.x()), Math.abs(a.z() - b.z()));
            for (int k = 0; k <= steps; k++) {
                double t = (double) k / steps;
                int x = (int) Math.floor(a.x() + 0.5 + (b.x() - a.x()) * t);
                int z = (int) Math.floor(a.z() + 0.5 + (b.z() - a.z()) * t);
                double y = a.y() + (b.y() - a.y()) * t;
                // The head must never be inside a block; feet may brush stairs on a slope.
                assertPassable(plan, x, (int) Math.floor(y + 1.6), z);
            }
            assertFree(plan, b.x(), b.y(), b.z());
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
        assertEquals("Храм на востоке, примерно в 1200 блоках отсюда.", Guidance.directions(1234, 0));
        assertTrue(Guidance.directions(10, 10).contains("рядом"));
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
