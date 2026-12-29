package com.server.hearthward;

import com.server.hearthward.model.Ward;
import com.server.hearthward.storage.WardRegistry;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Path;
import java.util.BitSet;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

class WardRegistryTest {

    @TempDir
    Path tempDir;

    private static Ward makeWard(String id, String name, UUID owner, String ownerName,
                                 int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        int sx = maxX - minX + 1;
        int sz = maxZ - minZ + 1;
        BitSet bits = new BitSet();
        int count = 0;
        for (int y = minY; y <= maxY; y++) {
            for (int z = minZ; z <= maxZ; z++) {
                for (int x = minX; x <= maxX; x++) {
                    bits.set(((y - minY) * sz + (z - minZ)) * sx + (x - minX));
                    count++;
                }
            }
        }
        return new Ward(id, name, owner, ownerName, "world",
                minX, minY, minZ, maxX, maxY, maxZ, bits, count, 1, 123456L, Map.of());
    }

    @Test
    void persistsReloadsAndIndexesWards() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();

        WardRegistry reg = new WardRegistry(tempDir, null);
        Ward w = makeWard("alice_1", "Башня Алисы", owner, "Alice", 10, 60, 10, 20, 66, 20);
        w.addTrusted(friend, "Bob");
        reg.add(w);

        WardRegistry reloaded = new WardRegistry(tempDir, null);
        reloaded.loadAll();

        assertEquals(1, reloaded.all().size());
        Ward found = reloaded.findAt("world", 15, 63, 15);
        assertNotNull(found);
        assertEquals("Башня Алисы", found.name());
        assertEquals("Bob", found.trustedView().get(friend));
        assertNull(reloaded.findAt("world", 25, 63, 25));

        assertTrue(reloaded.remove("alice_1").isPresent());
        assertNull(reloaded.findAt("world", 15, 63, 15));
    }

    @Test
    void detectsOverlapAndEnforcesVariantAAccess() throws Exception {
        UUID owner = UUID.randomUUID();
        UUID friend = UUID.randomUUID();
        UUID strangerOp = UUID.randomUUID();
        UUID papa = UUID.randomUUID();

        WardRegistry reg = new WardRegistry(tempDir, null);
        Ward w1 = makeWard("alice_1", "Дом", owner, "Alice", 0, 64, 0, 6, 68, 6);
        w1.addTrusted(friend, "Bob");
        reg.add(w1);

        Ward overlapping = makeWard("bob_1", "Сосед", friend, "Bob", 6, 64, 0, 12, 68, 6);
        Ward disjoint = makeWard("bob_2", "Отдельный", friend, "Bob", 7, 64, 0, 12, 68, 6);
        assertTrue(reg.findOverlapping(overlapping).isPresent());
        assertTrue(reg.findOverlapping(disjoint).isEmpty());

        // Access matrix: owner, trusted, and papa allowed; stranger OP denied.
        assertTrue(w1.canAccess(owner, "Alice", false, "papa"));
        assertTrue(w1.canManage(owner, "Alice", false, "papa"));

        assertTrue(w1.canAccess(friend, "Bob", false, "papa"));
        assertFalse(w1.canManage(friend, "Bob", false, "papa"));

        assertFalse(w1.canAccess(strangerOp, "EvilOp", false, "papa"));
        assertFalse(w1.canManage(strangerOp, "EvilOp", false, "papa"));

        assertTrue(w1.canAccess(papa, "papa", false, "papa"));
        assertTrue(w1.canManage(papa, "papa", false, "papa"));
        assertTrue(w1.canAccess(strangerOp, "AdminWithPerm", true, "papa"));
    }
}

