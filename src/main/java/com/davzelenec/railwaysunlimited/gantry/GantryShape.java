package com.davzelenec.railwaysunlimited.gantry;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A built signal gantry in the world, measured from the middle of its first column at the top of the deck: {@code u}
 * across the tracks to the second column ({@link #length} away), {@code v} along them. The deck with a railing on
 * both sides, a column at each end down to its own ground (so it stands on a slope too) and a ladder on the outer
 * side of each column. Its parts take the blocks it goes through, solid where it is (in eighth-block steps).
 */
public record GantryShape(double ax, double az, double deckY, double acrossX, double acrossZ, double length,
						  double groundA, double groundB) {
	/** The deck plate's thickness, how far the girder under it reaches down, the railing's height. */
	public static final double PLATE = 3 / 16d, GIRDER = 0.5, RAILING = 1;
	/** How far above the walkway the ladders can still be climbed (they are drawn up to the walkway). */
	static final double LADDER_ABOVE = 0.5;
	/** The railing stops players as high as a fence does, so it cannot be jumped onto. */
	private static final double RAILING_COLLISION = 1.5;
	public static final double HALF_WIDTH = GantryLayout.DECK_WIDTH / 2, COLUMN = 0.5;
	/** Collision is built of columns this fine (an eighth of a block), so walking along it at an angle is smooth. */
	private static final int STEPS = 8;
	/**
	 * How wide the railing stops a player, outside the walkway's edge (wide enough to leave no gaps at any angle). A
	 * player's box does not turn with the gantry, so at an angle it reaches further to the side; the railing stays out
	 * of the way.
	 */
	public static final double RAILING_BAND = 0.2;

	/** A box of the gantry: from u1 to u2 across, v1 to v2 along, y1 to y2 up; a ladder is climbed, not stood on. */
	record Element(double u1, double u2, double v1, double v2, double y1, double y2, boolean ladder) {
		boolean contains(double u, double v) {
			return u >= u1 && u <= u2 && v >= v1 && v <= v2;
		}
	}

	public static GantryShape of(Level level, GantryLayout layout) {
		var a = layout.columnA();
		var b = layout.columnB();
		return new GantryShape(a.x, a.z, layout.deckY(), layout.across().x, layout.across().z, layout.span(),
			GantryLayout.groundBelow(level, a), GantryLayout.groundBelow(level, b));
	}

	public double u(double x, double z) {
		return (x - ax) * acrossX + (z - az) * acrossZ;
	}

	double v(double x, double z) {
		return -(x - ax) * acrossZ + (z - az) * acrossX;
	}

	double worldX(double u, double v) {
		return ax + u * acrossX - v * acrossZ;
	}

	double worldZ(double u, double v) {
		return az + u * acrossZ + v * acrossX;
	}

	List<Element> elements() {
		double l = length, top = deckY, plate = deckY - PLATE;
		List<Element> list = new ArrayList<>();
		double inner = HALF_WIDTH, outer = HALF_WIDTH + RAILING_BAND;
		// the walkway and the girder under it
		list.add(new Element(-COLUMN, l + COLUMN, -inner, inner, top - GIRDER, top, false));
		// the railing, along both edges, just outside the walkway
		list.add(new Element(-COLUMN, l + COLUMN, inner, outer, top, top + RAILING_COLLISION, false));
		list.add(new Element(-COLUMN, l + COLUMN, -outer, -inner, top, top + RAILING_COLLISION, false));
		list.add(new Element(-COLUMN, COLUMN, -COLUMN, COLUMN, groundA, plate, false));
		list.add(new Element(l - COLUMN, l + COLUMN, -COLUMN, COLUMN, groundB, plate, false));
		// ladders on the outer sides, up past the deck; climbable where a player stands at them
		list.add(new Element(-COLUMN - 0.75, -COLUMN, -0.4, 0.4, groundA, top + LADDER_ABOVE, true));
		list.add(new Element(l + COLUMN, l + COLUMN + 0.75, -0.4, 0.4, groundB, top + LADDER_ABOVE, true));
		return list;
	}

	/** Every block the gantry takes. */
	public Set<BlockPos> parts() {
		Set<BlockPos> parts = new LinkedHashSet<>();
		for (Element e : elements()) {
			double minX = Double.MAX_VALUE, maxX = -Double.MAX_VALUE, minZ = Double.MAX_VALUE, maxZ = -Double.MAX_VALUE;
			for (double u : new double[] { e.u1, e.u2 })
				for (double v : new double[] { e.v1, e.v2 }) {
					minX = Math.min(minX, worldX(u, v));
					maxX = Math.max(maxX, worldX(u, v));
					minZ = Math.min(minZ, worldZ(u, v));
					maxZ = Math.max(maxZ, worldZ(u, v));
				}
			for (int x = Mth.floor(minX); x <= Mth.floor(maxX); x++)
				for (int z = Mth.floor(minZ); z <= Mth.floor(maxZ); z++)
					for (int y = Mth.floor(e.y1); y < Mth.ceil(e.y2); y++) {
						BlockPos pos = new BlockPos(x, y, z);
						if (!parts.contains(pos) && (!shapeAt(pos).isEmpty() || ladderAt(pos)))
							parts.add(pos);
					}
		}
		return parts;
	}

	/** The solid part of the gantry in the block at {@code pos}, in eighth-block columns. */
	public VoxelShape shapeAt(BlockPos pos) {
		List<Element> elements = elements();
		VoxelShape shape = Shapes.empty();
		for (int i = 0; i < STEPS; i++)
			for (int j = 0; j < STEPS; j++) {
				double x = pos.getX() + (i + 0.5) / STEPS, z = pos.getZ() + (j + 0.5) / STEPS;
				double u = u(x, z), v = v(x, z);
				for (Element e : elements) {
					if (e.ladder || !e.contains(u, v))
						continue;
					double y1 = Math.max(e.y1, pos.getY()) - pos.getY(), y2 = Math.min(e.y2, pos.getY() + 1) - pos.getY();
					if (y2 > y1 + 1e-6)
						shape = Shapes.joinUnoptimized(shape, Shapes.box(i / (double) STEPS, y1, j / (double) STEPS,
							(i + 1) / (double) STEPS, y2, (j + 1) / (double) STEPS),
							net.minecraft.world.phys.shapes.BooleanOp.OR);
				}
			}
		return shape.optimize();
	}

	/** Whether a player at {@code pos} climbs a ladder of the gantry. */
	public boolean ladderAt(BlockPos pos) {
		for (Element e : elements()) {
			if (!e.ladder || e.y2 <= pos.getY() || e.y1 >= pos.getY() + 1)
				continue;
			for (int i = 0; i < STEPS; i++)
				for (int j = 0; j < STEPS; j++) {
					double x = pos.getX() + (i + 0.5) / STEPS, z = pos.getZ() + (j + 0.5) / STEPS;
					if (e.contains(u(x, z), v(x, z)))
						return true;
				}
		}
		return false;
	}

	/** All of it, for drawing. */
	public AABB bounds() {
		double r = length + 2;
		return new AABB(ax - r, Math.min(groundA, groundB), az - r, ax + r, deckY + RAILING + 1, az + r);
	}

	/** How much it takes: a block of frame a block of the deck and of each column, of walkway a block of the deck. */
	public GantryLayout.Cost cost() {
		int length = (int) Math.ceil(this.length);
		return new GantryLayout.Cost(length + (int) Math.ceil(deckY - groundA) + (int) Math.ceil(deckY - groundB),
			length);
	}

	public CompoundTag save() {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("X", ax);
		tag.putDouble("Z", az);
		tag.putDouble("Deck", deckY);
		tag.putDouble("AcrossX", acrossX);
		tag.putDouble("AcrossZ", acrossZ);
		tag.putDouble("Length", length);
		tag.putDouble("GroundA", groundA);
		tag.putDouble("GroundB", groundB);
		return tag;
	}

	public static GantryShape load(CompoundTag tag) {
		return new GantryShape(tag.getDouble("X"), tag.getDouble("Z"), tag.getDouble("Deck"), tag.getDouble("AcrossX"),
			tag.getDouble("AcrossZ"), tag.getDouble("Length"), tag.getDouble("GroundA"), tag.getDouble("GroundB"));
	}
}
