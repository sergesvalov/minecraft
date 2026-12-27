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
import static com.server.greatbuildings.model.States.lantern;
import static com.server.greatbuildings.model.States.slab;
import static com.server.greatbuildings.model.States.stairs;

/**
 * Tombs of the Kings, Nea Paphos: Tomb 3, cut into the rock around a sunken Doric atrium, and the small Tomb 1.
 *
 * <p>The layout follows the site's published descriptions; no measured plan was available, so sizes are chosen.
 * Twelve steps are six stair blocks. Tomb 3 is entered from the north, so the plan is turned by 180 degrees to have
 * its entrance on the south like every building here: plan south is the real north, plan east the real west.
 * Tomb 1 stands closer than on the site.
 *
 * <p>Tomb 3: ground y = 0, floor y = -6, columns x = 14..23, z = 12..21, porticoes two blocks wide around them.
 */
public final class TombsOfTheKings implements Building {

    private static final int FLOOR = -6;
    private static final int X1 = 0, X2 = 38, Z1 = -9, Z2 = 36, TOP = 8;
    /** Outer edge of the colonnade. */
    private static final int CX1 = 14, CX2 = 23, CZ1 = 12, CZ2 = 21;

    private static final String AIR = Plan.AIR;
    private static final String SMOOTH = b("smooth_sandstone");
    private static final String CUT = b("cut_sandstone");
    private static final String CARVED = b("chiseled_sandstone");
    private static final String PLASTER = b("calcite");
    private static final String POT = b("decorated_pot");
    private static final String BONES = b("bone_block") + "[axis=x]";
    private static final String STAIR = "smooth_sandstone_stairs";

    @Override
    public String id() {
        return "tombs";
    }

    @Override
    public Country country() {
        return Country.CYPRUS;
    }

    @Override
    public String title() {
        return "Гробницы королей";
    }

    @Override
    public String where() {
        return "Пафос, Кипр";
    }

    @Override
    public int[] bounds() {
        return new int[]{X1, -12, Z1, X2, TOP, Z2};
    }

    @Override
    public int[] anchor() {
        return new int[]{24, 39};
    }

    @Override
    public void draw(Plan p, Terrain t) {
        Shapes.levelGround(p, t, X1, Z1, X2, Z2, TOP, TombsOfTheKings::ground, b("stone"));
        // Solid rock first, so that no cave opens into the tomb
        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= Z2; z++) {
                for (int y = FLOOR - 2; y < 0; y++) {
                    p.set(x, y, z, rock(x, y, z));
                }
            }
        }
        atrium(p);
        dromos(p);
        well(p);
        burialChamber(p);
        ceremonialHall(p);
        robbersTunnel(p);
        tombOne(p);
        surface(p);
    }

    private static String rock(int x, int y, int z) {
        int r = Shapes.hash(x, y, z) % 100;
        return r < 55 ? b("sandstone") : r < 85 ? SMOOTH : CUT;
    }

    private static String ground(int x, int z) {
        int r = Shapes.hash(x, 0, z) % 100;
        return r < 45 ? b("sandstone") : r < 65 ? SMOOTH : r < 85 ? b("coarse_dirt") : b("grass_block");
    }

    private void atrium(Plan p) {
        // Porticoes: three blocks high under the rock; the court is open to the sky
        p.fill(CX1 - 2, FLOOR + 1, CZ1 - 2, CX2 + 2, FLOOR + 3, CZ2 + 2, AIR);
        p.fill(CX1 + 1, FLOOR + 1, CZ1 + 1, CX2 - 1, 0, CZ2 - 1, AIR);
        p.fill(CX1 - 2, FLOOR, CZ1 - 2, CX2 + 2, FLOOR, CZ2 + 2, SMOOTH);
        p.fill(CX1 + 1, FLOOR, CZ1 + 1, CX2 - 1, FLOOR, CZ2 - 1, CUT);
        for (int x = CX1; x <= CX2; x++) {
            for (int z = CZ1; z <= CZ2; z++) {
                if (x != CX1 && x != CX2 && z != CZ1 && z != CZ2) {
                    continue;
                }
                int along = z == CZ1 || z == CZ2 ? x - CX1 : z - CZ1;
                if (along % 3 == 0) {
                    // Doric columns without bases, four on a side, twelve in all
                    p.fill(x, FLOOR + 1, z, x, FLOOR + 2, z, CUT);
                    p.set(x, FLOOR + 3, z, SMOOTH);
                }
                p.set(x, FLOOR + 4, z, SMOOTH);                          // architrave
                p.set(x, FLOOR + 5, z, along % 2 == 0 ? CARVED : SMOOTH); // triglyphs and metopes
                p.set(x, 0, z, CUT);
                p.set(x, 1, z, slab("smooth_sandstone_slab"));           // cornice
            }
        }
        for (int[] l : new int[][]{{18, 11}, {19, 22}, {13, 14}, {24, 19}}) {
            p.set(l[0], FLOOR + 3, l[1], lantern(true));
        }
        // Pit graves under two porticoes, filled in
        for (int[] g : new int[][]{{15, 10}, {18, 10}, {21, 10}, {12, 11}, {12, 20}}) {
            boolean north = g[1] == 10;
            p.fill(g[0], FLOOR, g[1], g[0] + (north ? 1 : 0), FLOOR, g[1] + (north ? 0 : 1), b("packed_mud"));
        }
        // Small ossuary in the wall by the well
        p.set(17, FLOOR + 2, 24, AIR);
        p.set(17, FLOOR + 2, 25, BONES);
    }

    /** Twelve covered steps down into the corner of the atrium. */
    private void dromos(Plan p) {
        p.fill(24, FLOOR, 24, 25, FLOOR, 25, SMOOTH);
        p.fill(24, FLOOR + 1, 24, 25, FLOOR + 3, 25, AIR);
        for (int i = 0; i < 6; i++) {
            int y = FLOOR + 1 + i, z = 26 + i;
            for (int x = 24; x <= 25; x++) {
                p.set(x, y, z, stairs(STAIR, Face.SOUTH, false));
                p.fill(x, y + 1, z, x, y + 3, z, AIR);
            }
        }
        // Cover slabs over the deep part, and low sides along the open steps
        p.fill(23, 1, 28, 26, 1, 28, CUT);
        for (int z = 29; z <= 31; z++) {
            p.set(23, 1, z, slab("cut_sandstone_slab"));
            p.set(26, 1, z, slab("cut_sandstone_slab"));
        }
        p.set(23, 2, 28, lantern(false));
        p.set(26, 2, 28, lantern(false));
        // Burial niche on the right of the steps
        p.fill(26, FLOOR + 3, 26, 27, FLOOR + 3, 26, AIR);
        p.set(27, FLOOR + 3, 26, POT);
    }

    private void well(Plan p) {
        p.fill(19, -11, 24, 22, FLOOR - 1, 27, CUT);
        p.fill(20, FLOOR + 1, 24, 21, FLOOR + 3, 26, AIR);
        p.fill(20, FLOOR + 1, 24, 21, FLOOR + 1, 24, SMOOTH);
        p.fill(20, FLOOR, 25, 21, FLOOR, 26, AIR);
        p.fill(20, -10, 25, 21, FLOOR - 1, 26, b("water"));
        // Whoever falls in can climb out
        for (int y = -10; y <= FLOOR + 1; y++) {
            p.set(20, y, 25, b("ladder") + "[facing=east,waterlogged=" + (y < FLOOR) + "]");
        }
    }

    /** A plastered vaulted chamber x1..x2, z = 13..20, three blocks high at the sides and four in the middle. */
    private static void vault(Plan p, int x1, int x2) {
        p.fill(x1 - 1, FLOOR + 1, 12, x2 + 1, FLOOR + 5, 21, PLASTER);
        p.fill(x1, FLOOR + 1, 13, x2, FLOOR + 4, 20, AIR);
        p.fill(x1, FLOOR, 13, x2, FLOOR, 20, SMOOTH);
        for (int x = x1; x <= x2; x++) {
            p.set(x, FLOOR + 4, 13, stairs(STAIR, Face.NORTH, true));
            p.set(x, FLOOR + 4, 20, stairs(STAIR, Face.SOUTH, true));
        }
    }

    /** Opening two or four blocks wide in the wall x, with a carved frame. */
    private static void portal(Plan p, int x, int z1, int z2) {
        p.fill(x, FLOOR + 1, z1 - 1, x, FLOOR + 4, z2 + 1, CUT);
        p.fill(x, FLOOR + 4, z1 - 1, x, FLOOR + 4, z2 + 1, CARVED);
        p.fill(x, FLOOR + 1, z1, x, FLOOR + 3, z2, AIR);
        p.fill(x, FLOOR, z1, x, FLOOR, z2, SMOOTH);
    }

    private void burialChamber(Plan p) {
        vault(p, 27, 34);
        portal(p, 26, 16, 17);
        // Loculi in two tiers, two blocks deep; some still closed with a slab
        for (int tier : new int[]{FLOOR + 1, FLOOR + 3}) {
            for (int x : new int[]{28, 30, 32}) {
                loculus(p, x, tier, 12, 0, -1);
                loculus(p, x, tier, 21, 0, 1);
            }
            for (int z : new int[]{14, 16, 18}) {
                loculus(p, 35, tier, z, 1, 0);
            }
        }
        p.set(30, FLOOR + 4, 16, lantern(true));
        p.wallSign(25, FLOOR + 2, 14, "oak", Face.WEST,
                List.of("Погребальная", "камера", "Ниши-локулы", "и штукатурка"));
    }

    private static void loculus(Plan p, int x, int y, int z, int dx, int dz) {
        int r = Shapes.hash(x, y, z) % 4;
        if (r == 0) {
            p.set(x, y, z, b("smooth_quartz")); // still sealed
            return;
        }
        p.set(x, y, z, AIR);
        p.set(x + dx, y, z + dz, r == 1 ? POT : r == 2 ? BONES : AIR);
    }

    private void ceremonialHall(Plan p) {
        vault(p, 4, 10);
        portal(p, 11, 15, 18);
        // Rock-cut couches where the dead were prepared
        for (int x = 5; x <= 8; x++) {
            p.seat(x, FLOOR + 1, 13, STAIR, Face.NORTH, "red_carpet");
            p.seat(x, FLOOR + 1, 20, STAIR, Face.SOUTH, "red_carpet");
        }
        p.fill(4, FLOOR + 1, 16, 4, FLOOR + 1, 17, CARVED);
        p.set(4, FLOOR + 2, 16, candles(3));
        p.set(4, FLOOR + 2, 17, POT);
        p.set(7, FLOOR + 4, 16, lantern(true));
        p.wallSign(12, FLOOR + 2, 13, "oak", Face.EAST,
                List.of("Зал для обрядов", "Здесь готовили", "умерших", "к погребению"));
    }

    /** A rough opening cut by robbers in the corner, into a neighbouring tomb. */
    private void robbersTunnel(Plan p) {
        p.fill(12, FLOOR + 1, 24, 13, FLOOR + 2, 26, AIR);
        p.set(13, FLOOR + 3, 24, AIR);
        p.set(12, FLOOR + 3, 25, AIR);
        p.fill(12, FLOOR, 24, 13, FLOOR, 26, b("packed_mud"));
        p.fill(10, FLOOR + 1, 27, 15, FLOOR + 3, 31, AIR);
        for (int z : new int[]{28, 30}) {
            loculus(p, 9, FLOOR + 1, z, -1, 0);
            loculus(p, 16, FLOOR + 1, z, 1, 0);
        }
        for (int x : new int[]{11, 14}) {
            loculus(p, x, FLOOR + 1, 32, 0, 1);
        }
        p.set(12, FLOOR + 3, 29, lantern(true));
        p.set(15, FLOOR + 1, 27, b("gravel"));
        p.set(10, FLOOR + 1, 31, POT);
    }

    /** Tomb 1: half above the ground, half below; five niches for adults and two for children. */
    private void tombOne(Plan p) {
        for (int x = 1; x <= 14; x++) {
            for (int z = -8; z <= 5; z++) {
                double dx = (x - 7.5) / 7.2, dz = (z + 1.5) / 7.2;
                double h = 5.6 * Math.sqrt(Math.max(0, 1 - Math.pow(dx, 4) - Math.pow(dz, 4)))
                        - Shapes.hash(x, 3, z) % 2;
                for (int y = 1; y <= h; y++) {
                    p.set(x, y, z, rock(x, y, z));
                }
            }
        }
        // Smoothed front
        p.fill(4, 1, 4, 11, 3, 4, SMOOTH);
        p.fill(4, 1, 5, 11, 5, 5, AIR);
        // Chamber with remains of coloured plaster
        for (int x = 4; x <= 11; x++) {
            for (int z = -4; z <= 3; z++) {
                boolean wall = x == 4 || x == 11 || z == -4;
                for (int y = -1; y <= 1; y++) {
                    p.set(x, y, z, wall ? paintedPlaster(x, y, z) : AIR);
                }
                p.set(x, -2, z, SMOOTH);
                p.fill(x, 2, z, x, 3, z, SMOOTH);
            }
        }
        for (int z : new int[]{-2, 1}) {
            niche(p, 4, z, -1, 0, 2);
            niche(p, 11, z, 1, 0, 2);
        }
        niche(p, 7, -4, 0, -1, 2);
        niche(p, 5, -4, 0, -1, 1);
        niche(p, 9, -4, 0, -1, 1);
        // Rectangular entrance, two steps down
        for (int x = 7; x <= 8; x++) {
            p.fill(x, 0, 4, x, 2, 4, AIR);
            p.set(x, -1, 4, stairs(STAIR, Face.SOUTH, false));
            p.set(x, 0, 5, stairs(STAIR, Face.SOUTH, false));
        }
        p.set(9, 1, 0, lantern(true));
        p.wallSign(5, 2, 5, "oak", Face.SOUTH, List.of("Гробница 1", "5 ниш для", "взрослых и 2", "для детей"));
    }

    private static void niche(Plan p, int x, int z, int dx, int dz, int depth) {
        for (int i = 0; i < depth; i++) {
            p.set(x + dx * i, -1, z + dz * i, AIR);
        }
    }

    private static String paintedPlaster(int x, int y, int z) {
        int r = Shapes.hash(x, y, z) % 100;
        return r < 60 ? PLASTER : b(r < 75 ? "yellow_terracotta" : r < 90 ? "red_terracotta" : "light_blue_terracotta");
    }

    private void surface(Plan p) {
        p.lectern(28, 1, 33, Face.SOUTH);
        Shapes.plaquePillar(p, 21, 33, CARVED, "oak", Face.SOUTH,
                List.of("Гробницы королей", "Гробница 3", "Пафос, Кипр", "III в. до н.э."));
        Shapes.plaquePillar(p, 19, 33, CARVED, "oak", Face.SOUTH,
                List.of("Τάφοι των", "Βασιλέων", "Τάφος 3", "Πάφος"));
        // Dry shrubs on the bare soil, lamps so that the ground stays lit
        for (int x = X1; x <= X2; x++) {
            for (int z = Z1; z <= Z2; z++) {
                if (Shapes.hash(x, 7, z) % 5 != 0 || !AIR.equals(p.get(x, 1, z))) {
                    continue;
                }
                String soil = p.get(x, 0, z);
                if (b("coarse_dirt").equals(soil)) {
                    p.set(x, 1, z, b("dead_bush"));
                } else if (b("grass_block").equals(soil)) {
                    p.set(x, 1, z, b("short_grass"));
                }
            }
        }
        for (int[] l : new int[][]{{3, 12}, {3, 24}, {11, 34}, {34, 32}, {35, 18}, {34, 4}, {24, 2}}) {
            p.set(l[0], 1, l[1], CUT);
            p.set(l[0], 2, l[1], lantern(false));
        }
    }

    @Override
    public Book book() {
        return new Book("Гробницы королей", "Великие здания мира", List.of(
                "Гробницы королей\n(Τάφοι των Βασιλέων)\n\nНекрополь Неа-Пафоса, Кипр. Памятник ЮНЕСКО. Здесь построены гробницы 3 и 1.",
                "Гробницы вырубали в скале с эллинистической эпохи и использовали до III века н.э. "
                        + "Королей здесь не хоронили: имя дано за величие, а покоились тут знатные жители города.",
                "Гробница 3 повторяет дом живых. Двенадцать крытых ступеней ведут в угол двора, к колодцу. "
                        + "Вокруг двора четыре портика с дорическими колоннами без баз, выше фриз из триглифов и метоп.",
                "Напротив друг друга лежат два сводчатых зала. В одном умерших готовили к погребению, "
                        + "в другом их клали в ниши-локулы. На штукатурке видны кресты ранних христиан.",
                "Дыру в углу двора пробили грабители: она ведёт в соседнюю гробницу.",
                "Гробница 1 наполовину стоит над землёй. Стены внутри покрывала цветная штукатурка, похожая на дорогой мрамор.",
                "Расположение залов взято из описаний памятника. Обмеров под рукой не было, поэтому размеры "
                        + "подобраны, а гробница 1 стоит ближе, чем на самом деле."));
    }
}
