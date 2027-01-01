package com.server.worldatlas;

import com.server.worldatlas.markers.MarkerReader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.DataOutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.GZIPOutputStream;

import static org.junit.jupiter.api.Assertions.*;

class MarkerReaderTest {

    @TempDir
    Path pluginsDir;

    @Test
    void readsBuildingsTavernsAndWardsAndDeduplicatesRebuilds() throws Exception {
        // GreatBuildings: Paphos rebuilt twice within 25 blocks -> keep latest
        Path gb = pluginsDir.resolve("GreatBuildings");
        Files.createDirectories(gb);
        Files.writeString(gb.resolve("buildings.txt"), """
                # comment
                paphos,world,-2870,95,-321
                paphos,world,-2876,94,-314
                kourion,world,-2790,94,-296
                temple,world_nether,0,64,0
                """, StandardCharsets.UTF_8);

        // HalloumiTrader: only "inn" included, centered (+15, +12)
        Path ht = pluginsDir.resolve("HalloumiTrader");
        Files.createDirectories(ht);
        Files.writeString(ht.resolve("taverns.txt"), """
                # comment
                world,-592,64,4523,true,inn
                world,100,64,200,false,inn-pending
                world,300,64,400,false,none
                """, StandardCharsets.UTF_8);

        // HearthWard: synthetic HWRD v1 file
        Path wardsDir = pluginsDir.resolve("HearthWard").resolve("wards");
        Files.createDirectories(wardsDir);
        try (DataOutputStream out = new DataOutputStream(
                new GZIPOutputStream(Files.newOutputStream(wardsDir.resolve("papa_1.ward"))))) {
            out.writeUTF("HWRD");
            out.writeInt(1);
            out.writeUTF("papa_1");
            out.writeUTF("Дом у \"моря\"");
            out.writeLong(1L);
            out.writeLong(2L);
            out.writeUTF("papa");
            out.writeUTF("world");
            out.writeInt(10);
            out.writeInt(64);
            out.writeInt(20);
            out.writeInt(25);
            out.writeInt(72);
            out.writeInt(35);
        }

        MarkerReader.Snapshot snap = new MarkerReader(pluginsDir).read("world");
        assertEquals(2, snap.buildings().size());
        assertEquals("Пафосский замок", snap.buildings().get(0).name());
        assertEquals(-2876, snap.buildings().get(0).x());
        assertEquals("Амфитеатр Куриона", snap.buildings().get(1).name());

        assertEquals(1, snap.taverns().size());
        assertEquals(-577, snap.taverns().get(0).x());
        assertEquals(4535, snap.taverns().get(0).z());

        assertEquals(1, snap.wards().size());
        assertEquals(10, snap.wards().get(0).minX());
        assertEquals(35, snap.wards().get(0).maxZ());

        String json = snap.toJson();
        assertTrue(json.contains("\\\"моря\\\""));
        assertTrue(json.contains("\"buildings\":["));
        assertTrue(json.contains("\"taverns\":["));
        assertTrue(json.contains("\"wards\":["));
    }
}

