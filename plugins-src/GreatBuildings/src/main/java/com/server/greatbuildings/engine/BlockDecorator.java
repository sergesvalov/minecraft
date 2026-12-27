package com.server.greatbuildings.engine;

import com.server.greatbuildings.faith.Cult;
import com.server.greatbuildings.model.Building;
import com.server.greatbuildings.model.Plan;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.format.NamedTextColor;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Lectern;
import org.bukkit.block.Sign;
import org.bukkit.block.sign.Side;
import org.bukkit.block.sign.SignSide;
import org.bukkit.block.structure.StructureRotation;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.LecternInventory;
import org.bukkit.inventory.meta.BookMeta;
import org.bukkit.util.BoundingBox;

import java.util.List;
import java.util.function.Function;
import java.util.function.Predicate;

/**
 * Populates block entities (waxed sign texts and lectern history books) once all blocks are in the world.
 */
public final class BlockDecorator {

    private BlockDecorator() {
    }

    public static void decorate(Plan plan, World world, Building building,
                                int anchorLocalX, int anchorLocalZ,
                                int anchorWorldX, int oy, int anchorWorldZ,
                                StructureRotation rotation, SeatManager seatManager) {
        for (Plan.SignText text : plan.signs) {
            int wx = Placement.toWorldX(text.x(), text.z(), anchorLocalX, anchorLocalZ, anchorWorldX, rotation);
            int wz = Placement.toWorldZ(text.x(), text.z(), anchorLocalX, anchorLocalZ, anchorWorldZ, rotation);
            if (world.getBlockAt(wx, oy + text.y(), wz).getState() instanceof Sign sign) {
                write(sign, text.lines());
            }
        }
        ItemStack book = book(building.book());
        for (int[] pos : plan.lecterns) {
            int wx = Placement.toWorldX(pos[0], pos[2], anchorLocalX, anchorLocalZ, anchorWorldX, rotation);
            int wz = Placement.toWorldZ(pos[0], pos[2], anchorLocalX, anchorLocalZ, anchorWorldZ, rotation);
            if (world.getBlockAt(wx, oy + pos[1], wz).getState() instanceof Lectern lectern
                    && lectern.getInventory() instanceof LecternInventory inventory) {
                inventory.setBook(book.clone());
            }
        }
        if (seatManager != null) {
            int[] wb = Placement.worldBounds(building, anchorWorldX, anchorWorldZ, rotation);
            int[] b = building.bounds();
            BoundingBox box = new BoundingBox(wb[0], oy + b[1], wb[1], wb[2] + 1, oy + b[4] + 1, wb[3] + 1);
            seatManager.removeCushions(world, box);
            for (Plan.Seat seat : plan.seats) {
                int wx = Placement.toWorldX(seat.x(), seat.z(), anchorLocalX, anchorLocalZ, anchorWorldX, rotation);
                int wz = Placement.toWorldZ(seat.x(), seat.z(), anchorLocalX, anchorLocalZ, anchorWorldZ, rotation);
                Material mat = Material.matchMaterial(seat.carpet());
                seatManager.placeCushion(world, wx, oy + seat.y(), wz, mat != null ? mat : Material.RED_CARPET);
            }
        }
    }

    /** Gives restored signs and lecterns (those whose world position passes {@code restored}) their contents back. */
    public static void restoreTexts(Plan plan, World world, Building building, Function<Cult.Spot, int[]> toWorld,
                                    Predicate<int[]> restored) {
        for (Plan.SignText text : plan.signs) {
            int[] p = toWorld.apply(new Cult.Spot(text.x(), text.y(), text.z()));
            if (restored.test(p) && world.getBlockAt(p[0], p[1], p[2]).getState() instanceof Sign sign) {
                write(sign, text.lines());
            }
        }
        for (int[] pos : plan.lecterns) {
            int[] p = toWorld.apply(new Cult.Spot(pos[0], pos[1], pos[2]));
            if (restored.test(p) && world.getBlockAt(p[0], p[1], p[2]).getState() instanceof Lectern lectern
                    && lectern.getInventory() instanceof LecternInventory inventory) {
                inventory.setBook(book(building.book()));
            }
        }
    }

    private static void write(Sign sign, List<String> lines) {
        SignSide front = sign.getSide(Side.FRONT);
        for (int i = 0; i < Math.min(4, lines.size()); i++) {
            front.line(i, Component.text(lines.get(i), NamedTextColor.DARK_BLUE));
        }
        sign.setWaxed(true);
        sign.update(true, false);
    }

    static ItemStack book(Building.Book content) {
        ItemStack book = new ItemStack(Material.WRITTEN_BOOK);
        book.editMeta(BookMeta.class, meta -> {
            meta.setTitle(content.title());
            meta.setAuthor(content.author());
            meta.addPages(content.pages().stream().map(page -> (Component) Component.text(page)).toArray(Component[]::new));
        });
        return book;
    }
}

