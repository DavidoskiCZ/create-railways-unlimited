package com.davzelenec.railwaysunlimited.track;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackGraphHelper;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;

import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Lining up speed signs and signals across tracks side by side: a sign or signal placed with the align key held
 * sits on its track where a line across the tracks through the nearest sign or signal of a neighbouring track meets
 * it, so their points are level with each other. That point is anywhere on the track, not only at the middle of a
 * block or a step of a curve (angled track rarely has those level with its neighbour's).
 * <p>
 * Create keeps a track-targeting block's point at a block or curve step ("the base"); the exact point is kept with
 * it ({@link Aligned#point}) and the point on the graph is moved there (see TrackTargetingBehaviourMixin). Works on
 * both sides: the client shows where it will go, the server decides.
 */
public final class TrackAlignment {
	/** How far across the tracks the neighbour's sign or signal may be, in blocks. */
	public static final double REACH = 24;
	/** How far along the track from the click it may be, in blocks. */
	public static final double ALONG = 32;
	/** Tracks this close to parallel line up (cosine of 15 degrees). */
	private static final double PARALLEL = Math.cos(Math.toRadians(15));
	/** The exact point is kept only while the base's track still runs this close to it. */
	public static final double KEEP = 1.0;

	private TrackAlignment() {}

	/** A sign or signal on a neighbouring track: its point on the track and the way the track runs there. */
	public record Reference(TrackEdgePoint point, Vec3 at, Vec3 way) {}

	/**
	 * Where to put the new point: the exact point on the track, its base (a track block, or a curve and its step)
	 * and the side ({@code front} as Create's track-targeting items mean it), and the reference.
	 */
	public record Aligned(Reference reference, Vec3 point, BlockPos base, @Nullable BezierTrackPointLocation bezier,
						  boolean front, TrackGraph graph, TrackEdge edge, double position) {}

	/** One edge of the graph, its ends as nodes. */
	private record Edge(TrackGraph graph, TrackNode first, TrackNode second, TrackEdge edge) {}

	/**
	 * The point level with the nearest sign or signal of a neighbouring track, on the track clicked at {@code pos}
	 * (a block, or with {@code curveKey} the curve of the track block entity there) or the edges next to it, aimed at
	 * {@code aim}; with {@code look} the way the player looks along the track, which picks the side. Null when there
	 * is none.
	 */
	@Nullable
	public static Aligned find(Level level, BlockPos pos, @Nullable BlockPos curveKey, Vec3 aim, Vec3 look) {
		Edge clicked = clickedEdge(level, pos, curveKey);
		if (clicked == null)
			return null;
		List<Edge> track = new ArrayList<>();
		track.add(clicked);
		for (TrackNode node : new TrackNode[] { clicked.first, clicked.second })
			clicked.graph.getConnectionsFrom(node).forEach((other, edge) -> {
				if (!sameEdge(edge, clicked.edge) && track.stream().noneMatch(e -> sameEdge(e.edge, edge)))
					track.add(new Edge(clicked.graph, node, other, edge));
			});
		Vec3 clickedWay = clicked.edge.getDirectionAt(clicked.edge.getLength() * projectT(clicked, aim));

		Reference reference = nearestReference(level, aim, horizontal(clickedWay), track);
		if (reference == null)
			return null;

		// where the line across through the reference meets the clicked track, nearest to the click
		Vec3 across = horizontal(reference.way);
		Edge best = null;
		double bestT = 0, bestDistance = Double.MAX_VALUE;
		for (Edge edge : track) {
			for (double t : crossings(edge, reference.at, across)) {
				Vec3 at = position(edge, t);
				double distance = at.distanceToSqr(aim);
				if (distance < bestDistance) {
					bestDistance = distance;
					best = edge;
					bestT = t;
				}
			}
		}
		if (best == null)
			return null;
		Vec3 point = position(best, bestT);
		return base(level, best, bestT, point, look, reference);
	}

	/** A point on a track and the way the track runs there (level, unit length). */
	public record OnTrack(Vec3 at, Vec3 way) {}

	/** The point of the track clicked at {@code pos} (a block, or a curve with {@code curveKey}) nearest to {@code aim}. */
	@Nullable
	public static OnTrack pointOn(Level level, BlockPos pos, @Nullable BlockPos curveKey, Vec3 aim) {
		Edge clicked = clickedEdge(level, pos, curveKey);
		if (clicked == null || clicked.edge.getLength() <= 0)
			return null;
		double t = projectT(clicked, aim);
		return new OnTrack(position(clicked, t), horizontal(clicked.edge.getDirectionAt(clicked.edge.getLength() * t)));
	}

	/**
	 * Where the plane through {@code at} across {@code way} meets the track clicked at {@code pos} or the edges next to
	 * it, nearest to {@code aim}; null when it does not.
	 */
	@Nullable
	public static OnTrack crossing(Level level, BlockPos pos, @Nullable BlockPos curveKey, Vec3 aim, Vec3 at, Vec3 way) {
		Edge clicked = clickedEdge(level, pos, curveKey);
		if (clicked == null)
			return null;
		List<Edge> track = new ArrayList<>();
		track.add(clicked);
		for (TrackNode node : new TrackNode[] { clicked.first, clicked.second })
			clicked.graph.getConnectionsFrom(node).forEach((other, edge) -> {
				if (!sameEdge(edge, clicked.edge) && track.stream().noneMatch(e -> sameEdge(e.edge, edge)))
					track.add(new Edge(clicked.graph, node, other, edge));
			});
		Edge best = null;
		double bestT = 0, bestDistance = Double.MAX_VALUE;
		for (Edge edge : track) {
			if (edge.edge.getLength() <= 0 || edge.edge.isInterDimensional())
				continue;
			for (double t : crossings(edge, at, horizontal(way))) {
				double distance = position(edge, t).distanceToSqr(aim);
				if (distance < bestDistance) {
					bestDistance = distance;
					best = edge;
					bestT = t;
				}
			}
		}
		if (best == null)
			return null;
		return new OnTrack(position(best, bestT),
			horizontal(best.edge.getDirectionAt(best.edge.getLength() * bestT)));
	}

	/** The edge of the graph the clicked track (block or curve) is on. */
	@Nullable
	private static Edge clickedEdge(Level level, BlockPos pos, @Nullable BlockPos curveKey) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof ITrackBlock track))
			return null;
		TrackGraphLocation loc;
		if (curveKey != null) {
			loc = TrackGraphHelper.getBezierGraphLocationAt(level, pos, AxisDirection.POSITIVE,
				new BezierTrackPointLocation(curveKey, 0));
		} else {
			List<Vec3> axes = track.getTrackAxes(level, pos, state);
			if (axes.size() != 1)
				return null;
			loc = TrackGraphHelper.getGraphLocationAt(level, pos, AxisDirection.POSITIVE, axes.get(0));
		}
		return loc == null ? null : edgeOf(loc);
	}

	@Nullable
	private static Edge edgeOf(TrackGraphLocation loc) {
		TrackNode first = loc.graph.locateNode(loc.edge.getFirst());
		TrackNode second = loc.graph.locateNode(loc.edge.getSecond());
		if (first == null || second == null)
			return null;
		TrackEdge edge = loc.graph.getConnectionsFrom(first).get(second);
		return edge == null ? null : new Edge(loc.graph, first, second, edge);
	}

	private static boolean sameEdge(TrackEdge a, TrackEdge b) {
		return a == b || a.node1 == b.node2 && a.node2 == b.node1 || a.node1 == b.node1 && a.node2 == b.node2;
	}

	/**
	 * The nearest speed sign or signal on another track running the same way, measured along the track first (the
	 * one level with the click), across it second.
	 */
	@Nullable
	private static Reference nearestReference(Level level, Vec3 aim, Vec3 way, List<Edge> ownTrack) {
		Reference best = null;
		double bestScore = Double.MAX_VALUE;
		for (TrackGraph graph : Create.RAILWAYS.sided(level).trackNetworks.values()) {
			List<TrackEdgePoint> points = new ArrayList<>();
			points.addAll(graph.getPoints(SpeedSignPoint.TYPE));
			points.addAll(graph.getPoints(EdgePointType.SIGNAL));
			for (TrackEdgePoint point : points) {
				Reference reference = locate(graph, point);
				if (reference == null)
					continue;
				TrackEdge edge = edgeOfPoint(graph, point);
				if (edge == null || ownTrack.stream().anyMatch(e -> sameEdge(e.edge, edge)))
					continue;
				if (!sameDimension(edge, ownTrack.get(0).edge))
					continue;
				Vec3 refWay = horizontal(reference.way);
				if (Math.abs(refWay.dot(way)) < PARALLEL)
					continue;
				Vec3 offset = reference.at.subtract(aim);
				double along = Math.abs(offset.x * way.x + offset.z * way.z);
				double across = Math.abs(offset.x * way.z - offset.z * way.x);
				if (along > ALONG || across > REACH || across < 0.5)
					continue;
				double score = along + across * 0.1;
				if (score < bestScore) {
					bestScore = score;
					best = reference;
				}
			}
		}
		return best;
	}

	private static boolean sameDimension(TrackEdge a, TrackEdge b) {
		return a.node1.getLocation().getDimension().equals(b.node1.getLocation().getDimension());
	}

	@Nullable
	private static TrackEdge edgeOfPoint(TrackGraph graph, TrackEdgePoint point) {
		if (point.edgeLocation == null)
			return null;
		TrackNode first = graph.locateNode(point.edgeLocation.getFirst());
		TrackNode second = graph.locateNode(point.edgeLocation.getSecond());
		if (first == null || second == null)
			return null;
		return graph.getConnection(Couple.create(first, second));
	}

	/** Where a point of the graph is in the world and which way its track runs there. */
	@Nullable
	public static Reference locate(TrackGraph graph, TrackEdgePoint point) {
		TrackEdge edge = edgeOfPoint(graph, point);
		if (edge == null || edge.getLength() <= 0 || edge.isInterDimensional())
			return null;
		double distance = Mth.clamp(point.getLocationOn(edge), 0, edge.getLength());
		return new Reference(point, edge.getPosition(graph, distance / edge.getLength()),
			edge.getDirectionAt(distance));
	}

	static Vec3 horizontal(Vec3 v) {
		double length = Math.sqrt(v.x * v.x + v.z * v.z);
		return length < 1e-9 ? new Vec3(1, 0, 0) : new Vec3(v.x / length, 0, v.z / length);
	}

	private static Vec3 position(Edge edge, double t) {
		return edge.edge.getPosition(edge.graph, Mth.clamp(t, 0, 1));
	}

	/** Steps along an edge for searching it: about four a block. */
	private static int steps(TrackEdge edge) {
		return Mth.clamp(Mth.ceil(edge.getLength() * 4), 8, 4096);
	}

	/** Where on the edge (0 to 1) the plane through {@code at} across {@code across} meets it. */
	private static List<Double> crossings(Edge edge, Vec3 at, Vec3 across) {
		List<Double> found = new ArrayList<>();
		int steps = steps(edge.edge);
		double previous = side(edge, 0, at, across);
		if (Math.abs(previous) < 1e-6)
			found.add(0.0);
		for (int i = 1; i <= steps; i++) {
			double t = (double) i / steps;
			double now = side(edge, t, at, across);
			if (Math.abs(now) < 1e-6) {
				found.add(t);
			} else if (previous * now < 0 && Math.abs(previous) >= 1e-6) {
				double low = (double) (i - 1) / steps, high = t, lowValue = previous;
				for (int k = 0; k < 40; k++) {
					double middle = (low + high) / 2;
					double value = side(edge, middle, at, across);
					if (lowValue * value <= 0) {
						high = middle;
					} else {
						low = middle;
						lowValue = value;
					}
				}
				found.add((low + high) / 2);
			}
			previous = now;
		}
		return found;
	}

	private static double side(Edge edge, double t, Vec3 at, Vec3 across) {
		Vec3 p = position(edge, t);
		return (p.x - at.x) * across.x + (p.z - at.z) * across.z;
	}

	/** The nearest point of the edge to {@code target}: where on it (0 to 1). */
	private static double projectT(Edge edge, Vec3 target) {
		return projectT(edge.graph, edge.edge, target);
	}

	public static double projectT(TrackGraph graph, TrackEdge edge, Vec3 target) {
		int steps = steps(edge);
		double bestT = 0, best = Double.MAX_VALUE;
		for (int i = 0; i <= steps; i++) {
			double t = (double) i / steps;
			double d = edge.getPosition(graph, t).distanceToSqr(target);
			if (d < best) {
				best = d;
				bestT = t;
			}
		}
		double low = Math.max(0, bestT - 1.0 / steps), high = Math.min(1, bestT + 1.0 / steps);
		for (int k = 0; k < 40; k++) {
			double a = low + (high - low) / 3, b = high - (high - low) / 3;
			if (edge.getPosition(graph, a).distanceToSqr(target) < edge.getPosition(graph, b).distanceToSqr(target))
				high = b;
			else
				low = a;
		}
		return (low + high) / 2;
	}

	/**
	 * Create's place for the point nearest the exact one: on a curve its step, on straight track the block it is in;
	 * and the side that faces the way the player looks.
	 */
	@Nullable
	private static Aligned base(Level level, Edge edge, double t, Vec3 point, Vec3 look, Reference reference) {
		double length = edge.edge.getLength();
		if (edge.edge.isTurn()) {
			BezierConnection curve = edge.edge.getTurn();
			if (!curve.isPrimary())
				curve = curve.secondary();
			BlockPos owner = curve.bePositions.getFirst();
			BlockPos key = curve.bePositions.getSecond();
			if (!(level.getBlockEntity(owner) instanceof TrackBlockEntity tbe) || tbe.getConnections().get(key) == null)
				return null;
			// distance from the owner's end: Create counts its steps from there, half a block each
			boolean fromOwner = edge.first.getLocation().getLocation().distanceToSqr(curve.starts.getFirst()) < 0.01;
			double distance = (fromOwner ? t : 1 - t) * length;
			int last = Math.max(0, Mth.floor(length * 2) - 2);
			int segment = Mth.clamp((int) Math.round(distance * 2) - 1, 0, last);
			double curveT = fromOwner ? t : 1 - t;
			Vec3 derivative = curve.getPosition(Math.min(1, curveT + 0.01))
				.subtract(curve.getPosition(Math.max(0, curveT - 0.01)));
			boolean front = look.dot(derivative) < 0;
			return new Aligned(reference, point, owner, new BezierTrackPointLocation(key, segment), front,
				edge.graph, edge.edge, t * length);
		}
		BlockPos best = null;
		double bestDistance = Double.MAX_VALUE;
		BlockPos around = BlockPos.containing(point.x, point.y + 0.01, point.z);
		for (int dy = -1; dy <= 1; dy++)
			for (int dx = -1; dx <= 1; dx++)
				for (int dz = -1; dz <= 1; dz++) {
					BlockPos pos = around.offset(dx, dy, dz);
					if (!isOnEdge(level, pos, edge.edge))
						continue;
					double distance = Vec3.atBottomCenterOf(pos).distanceToSqr(point);
					if (distance < bestDistance) {
						bestDistance = distance;
						best = pos;
					}
				}
		if (best == null)
			return null;
		BlockState state = level.getBlockState(best);
		List<Vec3> axes = ((ITrackBlock) state.getBlock()).getTrackAxes(level, best, state);
		boolean front = axes.get(0).dot(look) > 0;
		return new Aligned(reference, point, best, null, front, edge.graph, edge.edge, t * length);
	}

	/** Whether the straight track block at {@code pos} is on this edge. */
	private static boolean isOnEdge(Level level, BlockPos pos, TrackEdge edge) {
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof ITrackBlock track))
			return false;
		List<Vec3> axes = track.getTrackAxes(level, pos, state);
		if (axes.size() != 1)
			return false;
		TrackGraphLocation loc = TrackGraphHelper.getGraphLocationAt(level, pos, AxisDirection.POSITIVE, axes.get(0));
		if (loc == null)
			return false;
		TrackNodeLocation a = loc.edge.getFirst(), b = loc.edge.getSecond();
		TrackNodeLocation n1 = edge.node1.getLocation(), n2 = edge.node2.getLocation();
		return a.equals(n1) && b.equals(n2) || a.equals(n2) && b.equals(n1);
	}

	/**
	 * The graph location Create worked out for a block, moved to the exact point kept with it, when its track still
	 * runs there (else unchanged).
	 */
	public static TrackGraphLocation moved(TrackGraphLocation loc, Vec3 exact) {
		Edge edge = edgeOf(loc);
		if (edge == null)
			return loc;
		double t = projectT(edge, exact);
		if (position(edge, t).distanceTo(exact) > KEEP)
			return loc;
		TrackGraphLocation moved = new TrackGraphLocation();
		moved.graph = loc.graph;
		moved.edge = loc.edge;
		moved.position = t * edge.edge.getLength();
		return moved;
	}
}
