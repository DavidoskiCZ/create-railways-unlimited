package com.davzelenec.railwaysunlimited.gantry;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.track.TrackAlignment;
import com.davzelenec.railwaysunlimited.track.TrackAlignment.OnTrack;

import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Where a signal gantry goes over the tracks between two outer ones: straight across both, at right angles to them
 * (also on a curve, across it at that point), its deck {@link #height} blocks above the higher of the two and its
 * columns {@link #distance} blocks beyond them, down to the ground. Both sides work it out the same way: the client
 * for the preview, the server to build it.
 */
public record GantryLayout(Vec3 first, Vec3 second, Vec3 across, Vec3 way, int height, int distance) {
	/** Tracks run this close to the same way to take a gantry (cosine of 2.5 degrees). */
	public static final double PARALLEL = Math.cos(Math.toRadians(2.5));
	/** The most the columns may be apart, in blocks. */
	public static final double MAX_SPAN = 64;
	public static final int MIN_HEIGHT = 4, MAX_HEIGHT = 16, MIN_DISTANCE = 2, MAX_DISTANCE = 8;
	/** How wide the deck is, in blocks (one can walk on it). */
	public static final double DECK_WIDTH = 2;
	/** How far down a column looks for the ground below the deck, in blocks. */
	public static final int MAX_COLUMN = 48;

	/** Why a gantry cannot go there: a key of the lang file. */
	public enum Problem {
		NOT_TRACK("not_track"), SAME_TRACK("same_track"), NOT_PARALLEL("not_parallel"), TOO_WIDE("too_wide");

		public final String key;

		Problem(String key) {
			this.key = "railways_unlimited.signal_gantry." + key;
		}
	}

	public record Planned(@Nullable GantryLayout layout, @Nullable Problem problem) {
		static Planned of(Problem problem) {
			return new Planned(null, problem);
		}
	}

	/** The first outer track clicked: the point and the way it runs there, or null when it is no track. */
	@Nullable
	public static OnTrack firstPoint(Level level, GantryClick click) {
		return TrackAlignment.pointOn(level, click.pos(), click.curve(), click.aim());
	}

	public static Planned plan(Level level, GantryClick first, GantryClick second, int height, int distance) {
		OnTrack a = firstPoint(level, first);
		if (a == null)
			return Planned.of(Problem.NOT_TRACK);
		OnTrack b = TrackAlignment.crossing(level, second.pos(), second.curve(), second.aim(), a.at(), a.way());
		if (b == null)
			return Planned.of(TrackAlignment.pointOn(level, second.pos(), second.curve(), second.aim()) == null
				? Problem.NOT_TRACK : Problem.NOT_PARALLEL);
		if (Math.abs(a.way().dot(b.way())) < PARALLEL)
			return Planned.of(Problem.NOT_PARALLEL);
		Vec3 offset = new Vec3(b.at().x - a.at().x, 0, b.at().z - a.at().z);
		// a track alongside is at least a track's width away
		if (offset.length() < 2.5)
			return Planned.of(Problem.SAME_TRACK);
		if (offset.length() + 2 * distance > MAX_SPAN)
			return Planned.of(Problem.TOO_WIDE);
		return new Planned(new GantryLayout(a.at(), b.at(), offset.normalize(), a.way(),
			Mth.clamp(height, MIN_HEIGHT, MAX_HEIGHT), Mth.clamp(distance, MIN_DISTANCE, MAX_DISTANCE)), null);
	}

	/** The height of the top of the deck: on a whole block, so what stands on it stands on a block's bottom. */
	public double deckY() {
		return Math.ceil(Math.max(first.y, second.y) - 1e-4) + height;
	}

	/** The middle of the column beyond the first outer track (at the deck). */
	public Vec3 columnA() {
		return new Vec3(first.x - across.x * distance, deckY(), first.z - across.z * distance);
	}

	/** The middle of the column beyond the second outer track (at the deck). */
	public Vec3 columnB() {
		return new Vec3(second.x + across.x * distance, deckY(), second.z + across.z * distance);
	}

	/** How long the deck is, from column to column. */
	public double span() {
		return columnA().distanceTo(columnB());
	}

	/** Where a column at {@code top} stands: the top of the ground below it (as far down as it may look). */
	public static double groundBelow(Level level, Vec3 top) {
		BlockPos.MutableBlockPos pos = BlockPos.containing(top.x, top.y - 1, top.z).mutable();
		for (int i = 0; i < MAX_COLUMN; i++, pos.move(0, -1, 0)) {
			BlockState state = level.getBlockState(pos);
			// a speed sign or light signal is no ground: it makes way for the column, onto the gantry
			if (!state.isAir() && state.blocksMotion() && !GantryBuilder.isSign(state))
				return pos.getY() + 1;
		}
		return pos.getY() + 1;
	}

	/** How much it takes: frame for the deck and both columns, walkway along the deck. */
	public Cost cost(Level level) {
		return GantryShape.of(level, this).cost();
	}

	/** How much a gantry takes: blocks of frame (girder, columns), blocks of walkway. */
	public record Cost(int frame, int walkway) {}
}
