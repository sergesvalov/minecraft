package com.server.greatbuildings.faith;

import com.server.greatbuildings.engine.Placement;
import org.bukkit.block.structure.StructureRotation;

import java.util.List;
import java.util.function.Predicate;

/**
 * A temple standing in the world: converts plan coordinates of
 * {@link com.server.greatbuildings.israel.JerusalemTemple} to world ones. The registry keeps only the anchor,
 * so the rotation is recognised by the golden beam over the outer gate.
 */
public record TempleSite(int anchorX, int floorY, int anchorZ, StructureRotation rotation) {

    /** Plan anchor of the temple (in front of the outer gate). */
    static final int PLAN_AX = 36, PLAN_AZ = 153;

    /** Plan position; y is where the feet are. */
    public record Spot(int x, int y, int z) {
    }

    /** Ends and middle of the golden beam over the outer gate. */
    static final List<Spot> GATE_BEAM = List.of(new Spot(33, 8, 147), new Spot(36, 8, 147), new Spot(39, 8, 147));

    /** Merchants stand along both sides of the outer court and look at its middle. */
    static final List<Spot> STALLS = List.of(new Spot(15, 1, 108), new Spot(58, 1, 112), new Spot(15, 1, 122));

    /** The priest's walk: outer court, steps, bronze gate, around the altar, up to the porch. He walks it back too. */
    static final List<Spot> PRIEST_ROUTE = List.of(
            new Spot(36, 1, 116), new Spot(36, 1, 90), new Spot(36, 4, 86), new Spot(36, 4, 79),
            new Spot(36, 5, 77), new Spot(26, 5, 77), new Spot(26, 5, 54), new Spot(36, 5, 54),
            new Spot(36, 5, 52), new Spot(36, 7, 49), new Spot(36, 7, 44));

    /** Route stops where the priest speaks: the court, in front of the altar, the porch. */
    static final List<Integer> PRIEST_STOPS = List.of(0, 4, 10);

    static final Spot COURT_CENTER = new Spot(36, 1, 116);
    static final Spot ALTAR = new Spot(36, 9, 65);

    public int x(Spot s) {
        return Placement.toWorldX(s.x(), s.z(), PLAN_AX, PLAN_AZ, anchorX, rotation);
    }

    public int y(Spot s) {
        return floorY + s.y();
    }

    public int z(Spot s) {
        return Placement.toWorldZ(s.x(), s.z(), PLAN_AX, PLAN_AZ, anchorZ, rotation);
    }

    @FunctionalInterface
    public interface GoldAt {
        boolean test(int x, int y, int z);
    }

    /** Finds which way the temple at the registry position is turned, or null if there is no gate beam. */
    public static TempleSite detect(int entryX, int entryY, int entryZ, GoldAt gold) {
        for (StructureRotation rotation : StructureRotation.values()) {
            TempleSite site = new TempleSite(entryX, entryY - 1, entryZ, rotation);
            Predicate<Spot> isGold = s -> gold.test(site.x(s), site.y(s), site.z(s));
            if (GATE_BEAM.stream().allMatch(isGold)) {
                return site;
            }
        }
        return null;
    }
}
