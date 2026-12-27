package com.server.greatbuildings.faith;

import com.server.greatbuildings.engine.Placement;
import org.bukkit.Material;
import org.bukkit.block.BlockFace;
import org.bukkit.block.structure.StructureRotation;

import java.util.List;

/**
 * What lives at a sacred building or the shop: places in its plan coordinates and the looks of its people. Words are in
 * config.yml under {@code faith.<id>}.
 *
 * @param id         building id in the catalog
 * @param planAx     plan anchor x (see {@link com.server.greatbuildings.model.Building#anchor()})
 * @param planAz     plan anchor z
 * @param marker     material of the blocks below
 * @param gold       blocks (gold at the sacred buildings) that tell the building and its rotation; must not look the same when turned
 * @param stalls     where merchants stand
 * @param center     what merchants look at
 * @param route      the priest's walk, there and back
 * @param stops      route indexes where he speaks
 * @param altarStops those of them where he serves at the altar
 * @param altar      where sparks rise
 * @param chest      treasure chest
 * @param chestFace  its front in the plan
 * @param blessing   effect ids given by the priest
 */
public record Cult(String id, int planAx, int planAz, Material marker, List<Spot> gold, List<Spot> stalls, Spot center,
                   List<Spot> route, List<Integer> stops, List<Integer> altarStops, Spot altar,
                   Spot chest, BlockFace chestFace, Material preacherHolds, List<String> blessing) {

    /** Plan position; y is where the feet are. */
    public record Spot(int x, int y, int z) {
    }

    /** The temple: a priest from the outer court to the porch, merchants, treasure on the top floor of the west rooms. */
    public static final Cult TEMPLE = new Cult("temple", 36, 153, Material.GOLD_BLOCK,
            List.of(new Spot(33, 8, 147), new Spot(36, 8, 147), new Spot(39, 8, 147)),
            List.of(new Spot(15, 1, 108), new Spot(58, 1, 112), new Spot(15, 1, 122)), new Spot(36, 1, 116),
            List.of(new Spot(36, 1, 116), new Spot(36, 1, 90), new Spot(36, 4, 86), new Spot(36, 4, 79),
                    new Spot(36, 5, 77), new Spot(26, 5, 77), new Spot(26, 5, 54), new Spot(36, 5, 54),
                    new Spot(36, 5, 52), new Spot(36, 7, 49), new Spot(36, 7, 44)),
            List.of(0, 4, 10), List.of(4), new Spot(36, 11, 65),
            new Spot(29, 20, 11), BlockFace.SOUTH, Material.BOOK,
            List.of("regeneration", "luck"));

    /** The statue of the archer god: a keeper walks around it; treasure behind the statue. */
    public static final Cult APOLLO = new Cult("apollo", 15, 34, Material.GOLD_BLOCK,
            List.of(new Spot(15, 4, 17), new Spot(15, 21, 15), new Spot(12, 15, 18), new Spot(18, 15, 17)),
            List.of(), new Spot(15, 1, 15),
            List.of(new Spot(15, 1, 21), new Spot(10, 1, 21), new Spot(10, 1, 9), new Spot(15, 1, 9),
                    new Spot(20, 1, 9), new Spot(20, 1, 21), new Spot(15, 1, 21)),
            List.of(0, 3, 6), List.of(0, 6), new Spot(15, 4, 23),
            new Spot(15, 1, 7), BlockFace.SOUTH, Material.BOW,
            List.of("speed", "jump_boost"));

    /** The shop has only a merchant: no priest, preachers, treasure or repair. */
    public static final Cult SHOP = new Cult("shop", 7, 24, Material.STRIPPED_DARK_OAK_WOOD,
            List.of(new Spot(1, 4, 16), new Spot(3, 4, 16), new Spot(6, 4, 16)),
            List.of(new Spot(4, 1, 15)), new Spot(4, 1, 20), List.of(), List.of(), List.of(), null, null, null, null,
            List.of());

    /** The faiths. */
    public static final List<Cult> ALL = List.of(TEMPLE, APOLLO);

    /** A faith's building or the shop, or null. */
    static Cult inhabited(String id) {
        return SHOP.id.equalsIgnoreCase(id) ? SHOP : byId(id);
    }

    boolean sacred() {
        return this != SHOP;
    }

    public static Cult byId(String id) {
        return ALL.stream().filter(c -> c.id.equalsIgnoreCase(id)).findFirst().orElse(null);
    }

    /** Config path of this cult's words. */
    String path(String key) {
        return "faith." + id + "." + key;
    }

    /** A sacred building standing in the world: turns plan positions into world ones. */
    public record Site(Cult cult, int anchorX, int floorY, int anchorZ, StructureRotation rotation) {

        public int x(Spot s) {
            return Placement.toWorldX(s.x(), s.z(), cult.planAx, cult.planAz, anchorX, rotation);
        }

        public int y(Spot s) {
            return floorY + s.y();
        }

        public int z(Spot s) {
            return Placement.toWorldZ(s.x(), s.z(), cult.planAx, cult.planAz, anchorZ, rotation);
        }

        /** World position to plan position. */
        public Spot plan(int x, int y, int z) {
            int dx = x - anchorX, dz = z - anchorZ;
            int lx = switch (rotation) {
                case NONE -> dx;
                case CLOCKWISE_90 -> dz;
                case CLOCKWISE_180 -> -dx;
                case COUNTERCLOCKWISE_90 -> -dz;
            };
            int lz = switch (rotation) {
                case NONE -> dz;
                case CLOCKWISE_90 -> -dx;
                case CLOCKWISE_180 -> -dz;
                case COUNTERCLOCKWISE_90 -> dx;
            };
            return new Spot(lx + cult.planAx, y - floorY, lz + cult.planAz);
        }

        /** A plan direction as it is in the world. */
        public BlockFace face(BlockFace plan) {
            int x = Placement.toWorldX(plan.getModX(), plan.getModZ(), 0, 0, 0, rotation);
            int z = Placement.toWorldZ(plan.getModX(), plan.getModZ(), 0, 0, 0, rotation);
            for (BlockFace f : List.of(BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST)) {
                if (f.getModX() == x && f.getModZ() == z) {
                    return f;
                }
            }
            return plan;
        }
    }

    @FunctionalInterface
    public interface GoldAt {
        boolean test(int x, int y, int z);
    }

    /**
     * Finds how the building at the registry position is turned, or null if it is not there. The registry keeps only
     * the anchor, so the rotation is recognised by the building's gold.
     */
    public Site detect(int entryX, int entryY, int entryZ, GoldAt goldAt) {
        for (StructureRotation rotation : StructureRotation.values()) {
            Site site = new Site(this, entryX, entryY - 1, entryZ, rotation);
            if (gold.stream().allMatch(s -> goldAt.test(site.x(s), site.y(s), site.z(s)))) {
                return site;
            }
        }
        return null;
    }
}
