package com.server.greatbuildings.israel;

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
import static com.server.greatbuildings.model.States.leaves;
import static com.server.greatbuildings.model.States.logY;
import static com.server.greatbuildings.model.States.stairs;

/**
 * A shop-house of 1st-century Jerusalem, a typical one rather than a particular excavated building. Small shops
 * opened onto the paved street along the Temple Mount; houses had limestone walls, a courtyard with a rain cistern,
 * stairs outside and flat roofs of beams, reeds and clay.
 *
 * <p>Plan: street z = 17..21, shop (x = 1..7) and storeroom (x = 9..13) at z = 10..15, courtyard at z = 1..8,
 * living room above the shop, reached by the courtyard stairs, and a ladder from it to the roof.
 */
public final class JudeanShop implements Building {

    private static final int EX = 14, BACK = 0, MID = 9, FRONT = 16;
    private static final int FLOOR2 = 5, ROOF = 9, TOP = 13;

    private static final String AIR = Plan.AIR;
    private static final String PLASTER = b("calcite");
    private static final String CLAY = b("packed_mud");
    private static final String BEAM = b("stripped_oak_log") + "[axis=z]";
    /** The lintel over the counter; also tells the shop's rotation to the merchant's code. */
    private static final String LINTEL = b("stripped_dark_oak_wood") + "[axis=x]";
    private static final String STAIR = "sandstone_stairs";
    private static final String BARREL = b("barrel") + "[facing=up]";
    private static final String JAR = b("decorated_pot");
    private static final String CUP = b("flower_pot");

    @Override
    public String id() {
        return "shop";
    }

    @Override
    public Country country() {
        return Country.ISRAEL;
    }

    @Override
    public String title() {
        return "Иудейская лавка";
    }

    @Override
    public String where() {
        return "Иерусалим, торговая улица, I век";
    }

    @Override
    public int[] bounds() {
        return new int[]{-1, -10, -1, EX + 1, TOP, 21};
    }

    @Override
    public int[] anchor() {
        return new int[]{7, 24};
    }

    @Override
    public void draw(Plan p, Terrain t) {
        Shapes.levelGround(p, t, -1, -1, EX + 1, 21, TOP, JudeanShop::paving, b("stone"));
        walls(p);
        floorsAndRoof(p);
        shop(p);
        storeroom(p);
        courtyard(p);
        livingRoom(p);
        street(p);
    }

    private static String limestone(int x, int y, int z) {
        int r = Shapes.hash(x, y, z) % 100;
        return b(r < 60 ? "smooth_sandstone" : r < 85 ? "cut_sandstone" : "sandstone");
    }

    private static String paving(int x, int z) {
        int r = Shapes.hash(x, 0, z) % 100;
        if (z > FRONT) {
            return b(r < 70 ? "smooth_sandstone" : r < 90 ? "polished_andesite" : "calcite");
        }
        return b(r < 60 ? "packed_mud" : "smooth_sandstone");
    }

    private void walls(Plan p) {
        for (int x = 0; x <= EX; x++) {
            for (int z = BACK; z <= FRONT; z++) {
                boolean house = z >= MID;
                boolean edge = x == 0 || x == EX || z == BACK || z == FRONT || z == MID;
                if (!edge) {
                    continue;
                }
                // The courtyard wall is one storey high, the house has two and a parapet
                for (int y = 1; y <= (house ? ROOF + 1 : 4); y++) {
                    p.set(x, y, z, limestone(x, y, z));
                }
            }
        }
        for (int z = MID + 1; z < FRONT; z++) {
            for (int y = 1; y < FLOOR2; y++) {
                p.set(8, y, z, PLASTER);
            }
        }
    }

    private void floorsAndRoof(Plan p) {
        for (int x = 1; x < EX; x++) {
            for (int z = MID + 1; z < FRONT; z++) {
                String state = x % 3 == 1 ? BEAM : CLAY;
                p.set(x, FLOOR2, z, state);
                p.set(x, ROOF, z, state);
            }
        }
    }

    private void shop(Plan p) {
        // Two-block entrance and a wide opening with a stone counter
        p.fill(1, 1, FRONT, 2, 3, FRONT, AIR);
        p.fill(3, 1, FRONT, 6, 1, FRONT, b("smooth_quartz"));
        p.fill(3, 2, FRONT, 6, 3, FRONT, AIR);
        p.fill(1, 4, FRONT, 6, 4, FRONT, LINTEL);
        // Chalk cups and an oil lamp on the counter; the middle is free for trading
        p.set(3, 2, FRONT, CUP);
        p.set(6, 2, FRONT, candles(2));
        // Goods along the walls
        p.fill(1, 1, 10, 1, 1, 13, BARREL);
        for (int z = 10; z <= 13; z++) {
            p.set(1, 2, z, z % 2 == 0 ? JAR : CUP);
        }
        p.fill(3, 1, 10, 6, 1, 10, b("spruce_planks"));
        p.set(3, 2, 10, CUP);
        p.set(4, 2, 10, JAR);
        p.set(5, 2, 10, b("blue_wool"));
        p.set(6, 2, 10, b("white_wool"));
        p.set(4, 4, 13, lantern(true));
        // Way to the storeroom
        p.fill(8, 1, 12, 8, 3, 13, AIR);
    }

    private void storeroom(Plan p) {
        p.fill(13, 1, 10, 13, 2, 11, BARREL);
        p.set(13, 1, 12, JAR);
        p.set(13, 1, 13, JAR);
        p.fill(12, 1, 15, 13, 1, 15, b("hay_block") + "[axis=y]");
        p.set(9, 1, 15, b("stonecutter") + "[facing=north]");
        p.set(10, 1, 15, b("loom") + "[facing=north]");
        p.set(11, 4, 12, lantern(true));
        p.doubleDoor(10, 1, MID, "spruce_door", Face.NORTH);
        p.fill(10, 3, MID, 11, 3, MID, b("stripped_dark_oak_wood") + "[axis=x]");
    }

    private void courtyard(Plan p) {
        // Outside stairs to the living room, two blocks wide, along the west wall
        for (int x = 1; x <= 2; x++) {
            for (int i = 0; i < 5; i++) {
                int z = 3 + i, y = 1 + i;
                for (int yy = 1; yy < y; yy++) {
                    p.set(x, yy, z, limestone(x, yy, z));
                }
                p.set(x, y, z, stairs(STAIR, Face.SOUTH, false));
            }
            for (int y = 1; y <= FLOOR2; y++) {
                p.set(x, y, 8, limestone(x, y, 8));
            }
        }
        p.doubleDoor(1, FLOOR2 + 1, MID, "spruce_door", Face.SOUTH);

        // Plastered rain cistern with a parapet and a ladder down
        p.fill(9, -7, 2, 12, 0, 5, PLASTER);
        p.fill(10, -6, 3, 11, -3, 4, b("water"));
        p.fill(10, -2, 3, 11, 0, 4, AIR);
        for (int y = -2; y <= 1; y++) {
            p.set(10, y, 3, b("ladder") + "[facing=east]");
        }
        for (int x = 9; x <= 12; x++) {
            for (int z = 2; z <= 5; z++) {
                if (x == 9 || x == 12 || z == 2 || z == 5) {
                    // A full block behind the ladder, so that whoever falls in can climb out
                    p.set(x, 1, z, b(x == 9 && z == 3 ? "smooth_sandstone" : "sandstone_wall"));
                }
            }
        }
        p.set(12, 2, 5, lantern(false));

        // Bread oven, hand mill, jars and an olive tree
        p.set(13, 1, 7, b("furnace") + "[facing=west]");
        p.set(13, 1, 8, b("grindstone") + "[face=floor,facing=west]");
        p.set(4, 1, 8, JAR);
        p.set(5, 1, 8, BARREL);
        p.fill(5, 4, 2, 7, 4, 4, leaves("azalea_leaves"));
        p.fill(5, 5, 3, 7, 5, 3, leaves("azalea_leaves"));
        p.set(6, 5, 2, leaves("azalea_leaves"));
        p.set(6, 5, 4, leaves("azalea_leaves"));
        p.fill(6, 1, 3, 6, 4, 3, logY("oak_log"));
        p.set(6, 0, 3, b("rooted_dirt"));
    }

    private void livingRoom(Plan p) {
        int y = FLOOR2 + 1;
        // Small high windows with wooden lattice
        for (int x : new int[]{4, 7, 10}) {
            p.set(x, y + 1, FRONT, b("spruce_fence") + "[east=true,west=true]");
        }
        p.set(6, y, 12, b("stripped_spruce_log") + "[axis=y]");
        p.set(6, y + 1, 12, candles(1));
        p.seat(5, y, 12, "spruce_stairs", Face.WEST, "red_carpet");
        p.seat(7, y, 12, "spruce_stairs", Face.EAST, "red_carpet");
        p.set(11, y, 14, b("brown_bed") + "[facing=east,part=foot]");
        p.set(12, y, 14, b("brown_bed") + "[facing=east,part=head]");
        p.fill(9, y, 12, 10, y, 13, b("blue_carpet"));
        p.set(4, y, 15, JAR);
        p.set(3, y, 15, BARREL);
        p.set(8, y + 2, 13, lantern(true));
        // Ladder to the flat roof
        for (int yy = y; yy <= ROOF; yy++) {
            p.set(13, yy, 11, b("ladder") + "[facing=west]");
        }
        // Drying dates and flax on the roof
        p.set(3, ROOF + 1, 11, b("hay_block") + "[axis=x]");
        p.set(4, ROOF + 1, 11, JAR);
        p.set(7, ROOF + 1, 15, lantern(false));
    }

    private void street(Plan p) {
        // Striped awning over the counter
        for (int x = 1; x <= 7; x++) {
            for (int z = FRONT + 1; z <= FRONT + 2; z++) {
                p.set(x, 4, z, b(x % 2 == 0 ? "white_wool" : "blue_wool"));
            }
        }
        for (int x : new int[]{1, 7}) {
            p.fill(x, 1, FRONT + 2, x, 3, FRONT + 2, b("spruce_fence"));
        }
        p.set(8, 1, FRONT + 1, BARREL);
        p.set(8, 2, FRONT + 1, JAR);
        p.set(9, 1, FRONT + 1, JAR);

        p.lectern(13, 1, FRONT + 2, Face.SOUTH);
        Shapes.plaquePillar(p, 11, FRONT + 2, b("chiseled_sandstone"), "dark_oak", Face.SOUTH,
                List.of("Иудейская лавка", "Иерусалим", "I век", "масштаб 1:1"));
        Shapes.plaquePillar(p, 15, FRONT + 2, b("chiseled_sandstone"), "dark_oak", Face.SOUTH,
                List.of("חנות", "ירושלים", "המאה הראשונה", "קנה מידה 1:1"));
    }

    @Override
    public Book book() {
        return new Book("Иудейская лавка", "Великие здания мира", List.of(
                "Иудейская лавка\nИерусалим, I век\n\nТиповой дом с лавкой. Это собирательный образ, а не копия одного раскопанного здания.",
                "Вдоль мощёной улицы у западной стены Храмовой горы археологи нашли ряд небольших лавок "
                        + "и много каменных гирь разного размера.",
                "Дома строили из местного известняка вокруг двора. Дождевую воду с крыш и двора собирали "
                        + "в оштукатуренную цистерну: летом дождей нет.",
                "Крыши были плоскими: деревянные балки, тростник и глина. На второй этаж и крышу поднимались по лестнице.",
                "Чаши и кувшины вырезали из мягкого мела. Мастерские работали под Иерусалимом, "
                        + "например на горе Скопус и в Хизме, а товар везли в город."));
    }
}
