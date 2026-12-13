package com.davzelenec.railwaysunlimited.placement;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.block.AngledTrackBlock;
import com.davzelenec.railwaysunlimited.snap.SnapSettings;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlock;
import com.simibubi.create.content.trains.track.TrackMaterial;
import com.simibubi.create.content.trains.track.TrackShape;

import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * A track laid parallel next to an existing piece: one curve (a turn, or an angled straight between anchors), or one
 * straight run of Create's track blocks. The new piece keeps the distance the player set between the two tracks'
 * edges, runs on the side of the aimed point, and keeps the grade. Where its ends meet track laid the same way
 * before, it joins it, so parallel pieces laid one after another form one continuous track.
 * <p>
 * The distance between the middles is rounded to whole blocks, so it is the same on anchors and on Create's track
 * blocks (which move by whole blocks). Only Create's diagonal blocks get the nearest the block grid allows.
 */
public final class ParallelTrack {
	private ParallelTrack() {}

	/** What was aimed at: the block holding the track, and for a curve its other end. */
	public record Source(BlockPos pos, @Nullable BlockPos curveKey) {}

	/** Sleeper width of each track type in blocks, measured from the track models. */
	public static double trackWidth(@Nullable TrackMaterial material) {
		if (material == null)
			return 2.744;
		return switch (material.trackType.id.toString()) {
			case "railways:wide_gauge" -> 3.744;
			case "railways:narrow_gauge", "railways:universal" -> 1.869;
			case "railways:monorail" -> 1.0;
			default -> 2.744;
		};
	}

	/**
	 * Distance between the middles of the aimed track and the new one, in whole blocks: Create's track blocks can
	 * only move by whole blocks, so this way the distance is the same along straights and through turns.
	 */
	public static double axisDistance(@Nullable TrackMaterial existing, TrackMaterial placed, double gap) {
		return Math.max(1, Math.round((trackWidth(existing) + trackWidth(placed)) / 2 + gap));
	}

	public static PlacementPlan plan(Level level, Player player, Source source, Vec3 aim, ItemStack stack) {
		PlacementPlan plan = new PlacementPlan();
		TrackMaterial material = TrackMaterial.fromItem(stack.getItem());
		plan.material = material;
		BlockState state = level.getBlockState(source.pos());
		if (!(state.getBlock() instanceof ITrackBlock))
			return plan.fail(text("no_track"));

		BezierConnection curve = null;
		Map<BlockPos, BezierConnection> connections = AngledTrackBlock.connections(level, source.pos());
		if (source.curveKey() != null) {
			curve = connections.get(source.curveKey());
			if (curve == null)
				return plan.fail(text("no_track"));
		} else if (AngledTrackBlock.isAnchor(state)) {
			// an anchor has no straight of its own: take its curve nearest to the aim
			double best = Double.MAX_VALUE;
			for (BezierConnection bc : connections.values()) {
				double d = Math.min(bc.starts.getSecond().distanceToSqr(aim), bc.getPosition(0.5).distanceToSqr(aim));
				if (d < best) {
					best = d;
					curve = bc;
				}
			}
			if (curve == null)
				return plan.fail(text("no_track"));
		}

		TrackMaterial existing = curve != null ? curve.getMaterial()
			: state.getBlock() instanceof TrackBlock track ? track.getMaterial() : null;
		double distance = axisDistance(existing, material, SnapSettings.getParallelGap(player));
		if (curve != null)
			planCurve(level, curve, aim, material, distance, plan);
		else
			planBlocks(level, player, source.pos(), state, aim, material, distance, plan);
		if (!plan.valid)
			return plan;

		if (plan.requiredTracks == 0 && plan.curves.isEmpty())
			return plan.failNeutral(text("already_there"));
		if (!player.isCreative() && AngledTrackPlacement.countTracks(player, stack.getItem()) < plan.requiredTracks)
			return plan.fail(Component.translatable("create.track.not_enough_tracks"));
		plan.message = Component.translatable("railways_unlimited.track.parallel.preview",
			format(SnapSettings.getParallelGap(player)), format(distance));
		return plan;
	}

	// ---------------------------------------------------------------- a curve

	private static void planCurve(Level level, BezierConnection bc, Vec3 aim, TrackMaterial material,
								  double distance, PlacementPlan plan) {
		Vec3 start = bc.starts.getFirst();
		Vec3 end = bc.starts.getSecond();
		// the heading the track runs at at each end, both in the direction from start to end
		Vec3 dirStart = TrackGeometry.horizontalDir(bc.axes.getFirst());
		Vec3 dirEnd = TrackGeometry.horizontalDir(bc.axes.getSecond()).scale(-1);
		if (dirStart == Vec3.ZERO || dirEnd == Vec3.ZERO) {
			plan.fail(text("unsupported"));
			return;
		}

		double side = side(bc, aim);
		Vec3 offsetStart = right(dirStart).scale(side * distance);
		Vec3 offsetEnd = right(dirEnd).scale(side * distance);

		Set<BlockPos> used = new HashSet<>();
		End first = end(level, bc.bePositions.getFirst(), start, dirStart, offsetStart, material, plan, used);
		if (first == null)
			return;
		End second = end(level, bc.bePositions.getSecond(), end, dirEnd, offsetEnd, material, plan, used);
		if (second == null)
			return;
		if (first.pos.equals(second.pos)) {
			plan.fail(text("too_tight"));
			return;
		}

		// the same limits as for turns placed by hand: the parallel turn inside a tight one gets too tight
		double cross = dirStart.x * dirEnd.z - dirStart.z * dirEnd.x;
		if (Math.abs(cross) > 1e-6) {
			Vec3 r = TrackGeometry.horizontal(second.point.subtract(first.point));
			// start + a * dirStart = end - b * dirEnd
			double a = (r.x * dirEnd.z - r.z * dirEnd.x) / cross;
			double b = (dirStart.x * r.z - dirStart.z * r.x) / cross;
			double theta = Math.acos(Math.max(-1, Math.min(1, dirStart.dot(dirEnd))));
			double minTangent = Math.max(7 * Math.tan(theta / 2), 3.25);
			plan.debug = String.format("parallel turn a=%.2f b=%.2f turn=%.1f minTangent=%.2f", a, b,
				Math.toDegrees(theta), minTangent);
			if (a < minTangent - 1e-6 || b < minTangent - 1e-6) {
				plan.fail(text("too_tight"));
				return;
			}
		} else if (dirStart.dot(dirEnd) > 0) {
			// a straight or an S-bend: the copy must still run forwards
			Vec3 r = TrackGeometry.horizontal(second.point.subtract(first.point));
			if (r.dot(dirStart) < 1e-3) {
				plan.fail(text("too_tight"));
				return;
			}
		}

		BezierConnection copy = new BezierConnection(Couple.create(first.pos, second.pos),
			Couple.create(first.point, second.point), Couple.create(bc.axes.getFirst(), bc.axes.getSecond()),
			Couple.create(bc.normals.getFirst(), bc.normals.getSecond()), true, false, material);
		plan.curves.add(copy);
		plan.requiredTracks += copy.getTrackItemCost();
		plan.startPos = first.pos;
		plan.endPos = second.pos;
		plan.endDirection = dirEnd;
		plan.grade = TrackGeometry.grade(bc.axes.getFirst());
		plan.valid = true;
	}

	private record End(BlockPos pos, Vec3 point) {}

	/**
	 * Where one end of the parallel curve goes. An end on an anchor moves exactly by the offset (onto an anchor
	 * already there, or a new one); an end on a Create track block moves by whole blocks onto a Create track block.
	 */
	@Nullable
	private static End end(Level level, BlockPos sourcePos, Vec3 sourcePoint, Vec3 dir, Vec3 offset,
						   TrackMaterial material, PlacementPlan plan, Set<BlockPos> used) {
		BlockState sourceState = level.getBlockState(sourcePos);
		if (AngledTrackBlock.isAnchor(sourceState)) {
			Vec3 point = sourcePoint.add(offset);
			Vec3 horizontal = TrackGeometry.horizontal(point);
			BlockPos existing = AngledTrackPlacement.existingAnchorAt(level, horizontal, point.y);
			if (existing != null) {
				if (!used.add(existing)) {
					plan.fail(text("too_tight"));
					return null;
				}
				return new End(existing, AngledTrackBlock.getAnchorPoint(level, existing));
			}
			BlockPos pos = AngledTrackPlacement.jointBlock(horizontal, point.y);
			BlockState there = level.getBlockState(pos);
			if (!used.add(pos) || !there.canBeReplaced() && !com.simibubi.create.AllBlocks.FAKE_TRACK.has(there)
				|| AngledTrackPlacement.nodeTaken(level, point)) {
				plan.debug += " | parallel anchor at " + pos + " blocked by " + there;
				plan.fail(AngledTrackPlacement.ownText("anchor_blocked"));
				return null;
			}
			plan.newBlocks.add(new PlacementPlan.NewBlock(pos, RUBlocks.ANGLED_TRACK.get().defaultBlockState()));
			plan.anchorPoints.add(point);
			return new End(pos, point);
		}

		// a Create track block: only at 0 or 45 degrees, and the copy moves by whole blocks
		Vec3 grid = new Vec3(Math.round(dir.x), 0, Math.round(dir.z));
		if (grid.lengthSqr() < 0.5 || grid.normalize().dot(dir) < 0.9999 || isSlopeBlock(sourceState)) {
			plan.fail(text("unsupported"));
			return null;
		}
		BlockPos shift = wholeBlocks(offset);
		BlockPos pos = sourcePos.offset(shift);
		BlockState state = AngledTrackPlacement.createTrackState(material, grid);
		if (!AngledTrackPlacement.addCreateTrack(level, pos, state, plan, used)) {
			plan.fail(AngledTrackPlacement.ownText("blocked"));
			return null;
		}
		return new End(pos, sourcePoint.add(shift.getX(), 0, shift.getZ()));
	}

	// ---------------------------------------------------------------- a straight run of Create track blocks

	private static void planBlocks(Level level, Player player, BlockPos pos, BlockState state, Vec3 aim,
								   TrackMaterial material, double distance, PlacementPlan plan) {
		if (!state.hasProperty(TrackBlock.SHAPE)) {
			plan.fail(text("unsupported"));
			return;
		}
		TrackShape shape = state.getValue(TrackBlock.SHAPE);
		Vec3 grid = switch (shape) {
			case XO -> new Vec3(1, 0, 0);
			case ZO -> new Vec3(0, 0, 1);
			case PD -> new Vec3(1, 0, 1);
			case ND -> new Vec3(1, 0, -1);
			default -> null;
		};
		if (grid == null) {
			plan.fail(text("unsupported"));
			return;
		}
		Vec3 dir = grid.normalize();
		BlockPos step = BlockPos.containing(grid.x, 0, grid.z);

		// the run of the same straight blocks, up to a block where other track branches off, at most the player's
		// longest placement
		int limit = SnapSettings.getMaxLength(player);
		List<BlockPos> run = new ArrayList<>();
		run.add(pos);
		for (int sign : new int[] {1, -1}) {
			BlockPos current = pos;
			while (run.size() < limit && !branches(level, current)) {
				BlockPos next = current.offset(step.getX() * sign, 0, step.getZ() * sign);
				BlockState there = level.getBlockState(next);
				if (there.getBlock() != state.getBlock() || there.getValue(TrackBlock.SHAPE) != shape)
					break;
				run.add(next);
				current = next;
			}
		}

		Vec3 center = Vec3.atBottomCenterOf(pos);
		double side = Math.signum(aim.subtract(center).dot(right(dir)));
		if (side == 0)
			side = 1;
		BlockPos shift = wholeBlocks(right(dir).scale(side * distance));
		if (shift.equals(BlockPos.ZERO)) {
			plan.fail(text("too_tight"));
			return;
		}

		Set<BlockPos> used = new HashSet<>();
		BlockState newState = AngledTrackPlacement.createTrackState(material, grid);
		BlockPos first = run.getFirst();
		BlockPos last = run.getFirst();
		double along = Double.MAX_VALUE;
		double alongMax = -Double.MAX_VALUE;
		for (BlockPos block : run) {
			if (!AngledTrackPlacement.addCreateTrack(level, block.offset(shift), newState, plan, used)) {
				plan.fail(AngledTrackPlacement.ownText("blocked"));
				return;
			}
			double t = Vec3.atBottomCenterOf(block).dot(dir);
			if (t < along) {
				along = t;
				first = block;
			}
			if (t > alongMax) {
				alongMax = t;
				last = block;
			}
		}

		// for the preview: the rails along the whole run
		Vec3 from = Vec3.atBottomCenterOf(first.offset(shift)).subtract(grid.scale(0.5));
		Vec3 to = Vec3.atBottomCenterOf(last.offset(shift)).add(grid.scale(0.5));
		plan.previewCurves.add(new BezierConnection(Couple.create(first, last), Couple.create(from, to),
			Couple.create(dir, dir.scale(-1)), Couple.create(AngledTrackPlacement.UP, AngledTrackPlacement.UP), true,
			false, material));
		plan.startPos = first.offset(shift);
		plan.endPos = last.offset(shift);
		plan.endDirection = dir;
		plan.valid = true;
	}

	/** A block where curves start: a piece ends there. */
	private static boolean branches(Level level, BlockPos pos) {
		return !AngledTrackBlock.connections(level, pos).isEmpty();
	}

	private static boolean isSlopeBlock(BlockState state) {
		if (!state.hasProperty(TrackBlock.SHAPE))
			return false;
		TrackShape shape = state.getValue(TrackBlock.SHAPE);
		return shape == TrackShape.AN || shape == TrackShape.AS || shape == TrackShape.AE || shape == TrackShape.AW;
	}

	// ---------------------------------------------------------------- geometry

	/** The horizontal direction to the right of a heading. */
	static Vec3 right(Vec3 dir) {
		return new Vec3(-dir.z, 0, dir.x);
	}

	/** +1 when the aimed point lies right of the curve where it is nearest, else -1. */
	static double side(BezierConnection bc, Vec3 aim) {
		int samples = Math.max(16, bc.getSegmentCount() * 2);
		double best = Double.MAX_VALUE;
		double bestT = 0;
		for (int i = 0; i <= samples; i++) {
			double t = i / (double) samples;
			double d = TrackGeometry.horizontal(bc.getPosition(t).subtract(aim)).lengthSqr();
			if (d < best) {
				best = d;
				bestT = t;
			}
		}
		Vec3 ahead = bc.getPosition(Math.min(1, bestT + 0.01));
		Vec3 behind = bc.getPosition(Math.max(0, bestT - 0.01));
		Vec3 dir = TrackGeometry.horizontalDir(ahead.subtract(behind));
		double dot = aim.subtract(bc.getPosition(bestT)).dot(right(dir));
		return dot < 0 ? -1 : 1;
	}

	/** The nearest whole-block shift, rounded the same way in both directions. */
	private static BlockPos wholeBlocks(Vec3 offset) {
		return new BlockPos((int) (Math.signum(offset.x) * Math.round(Math.abs(offset.x))), 0,
			(int) (Math.signum(offset.z) * Math.round(Math.abs(offset.z))));
	}

	/** 1.25, 4, 3.5: at most two decimals, no trailing zeros. */
	public static String format(double blocks) {
		String text = String.format(java.util.Locale.ROOT, "%.2f", blocks).replaceAll("0+$", "");
		return text.endsWith(".") ? text.substring(0, text.length() - 1) : text;
	}

	private static Component text(String key) {
		return AngledTrackPlacement.ownText("parallel." + key);
	}
}
