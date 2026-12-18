package com.davzelenec.railwaysunlimited.gantry;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Light signals and speed signs on a signal gantry: they stand on its walkway over their own track, in the block
 * just above the walkway (a railing part there makes way for them, and comes back when they go).
 */
public final class GantryMounts {
	/** How far along the track a signal or sign may be from where the gantry crosses it. */
	private static final double MAX_WALK = 512;

	/** Set while something is being put on a gantry: a player standing there does not keep it from being placed. */
	public static boolean placing;

	private GantryMounts() {}

	/** Places with the item's own placing, a player on the walkway not in the way. */
	public static <T> T placeOnWalkway(java.util.function.Supplier<T> place) {
		placing = true;
		try {
			return place.get();
		} finally {
			placing = false;
		}
	}

	/** Where a track crosses the gantry's middle line: how far along the gantry, and the point. */
	public record Crossing(double u, Vec3 at, TrackGraph graph, TrackNode a, TrackNode b, double t) {}

	/** Every track crossing under the gantry, between its columns. */
	public static List<Crossing> crossings(Level level, GantryShape shape) {
		List<Crossing> list = new ArrayList<>();
		Vec3 middle = new Vec3(shape.worldX(shape.length() / 2, 0), shape.deckY(), shape.worldZ(shape.length() / 2, 0));
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values())
			for (TrackNodeLocation location : graph.getNodes()) {
				if (location.dimension != level.dimension())
					continue;
				TrackNode node = graph.locateNode(location);
				if (node == null)
					continue;
				for (Map.Entry<TrackNode, TrackEdge> entry : graph.getConnectionsFrom(node).entrySet()) {
					TrackNode other = entry.getKey();
					TrackEdge edge = entry.getValue();
					// each edge once
					if (node.getNetId() > other.getNetId())
						continue;
					double reach = shape.length() / 2 + edge.getLength() + 2;
					if (node.getLocation().getLocation().distanceToSqr(middle) > reach * reach + 4096)
						continue;
					int samples = Math.max(2, Mth.ceil(edge.getLength() * 2));
					Vec3 previous = edge.getPosition(graph, 0);
					double pv = shape.v(previous.x, previous.z);
					for (int i = 1; i <= samples; i++) {
						double t = (double) i / samples;
						Vec3 point = edge.getPosition(graph, t);
						double v = shape.v(point.x, point.z);
						if (pv == 0 || (pv < 0) != (v < 0)) {
							double f = pv == v ? 0 : pv / (pv - v);
							Vec3 at = previous.lerp(point, f);
							double u = shape.u(at.x, at.z);
							if (u > 0.5 && u < shape.length() - 0.5 && at.y < shape.deckY())
								list.add(new Crossing(u, at, graph, node, other, (i - 1 + f) / samples));
						}
						previous = point;
						pv = v;
					}
				}
			}
		return list;
	}

	/**
	 * The crossing of the track that {@code from} is on: found by following the tracks from the edge nearest to it,
	 * the crossing reached first; null when none is reached.
	 */
	@Nullable
	public static Crossing ofTrackAt(Level level, GantryShape shape, Vec3 from) {
		List<Crossing> crossings = crossings(level, shape);
		if (crossings.isEmpty())
			return null;
		// the edge the point is on
		TrackGraph bestGraph = null;
		TrackNode bestA = null, bestB = null;
		double bestT = 0, best = 9;
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values())
			for (TrackNodeLocation location : graph.getNodes()) {
				if (location.dimension != level.dimension()
					|| location.getLocation().distanceToSqr(from) > MAX_WALK * MAX_WALK)
					continue;
				TrackNode node = graph.locateNode(location);
				if (node == null)
					continue;
				for (Map.Entry<TrackNode, TrackEdge> entry : graph.getConnectionsFrom(node).entrySet()) {
					TrackEdge edge = entry.getValue();
					int samples = Math.max(2, Mth.ceil(edge.getLength() * 2));
					for (int i = 0; i <= samples; i++) {
						double t = (double) i / samples;
						double d = edge.getPosition(graph, t).distanceToSqr(from);
						if (d < best) {
							best = d;
							bestGraph = graph;
							bestA = node;
							bestB = entry.getKey();
							bestT = t;
						}
					}
				}
			}
		if (bestGraph == null)
			return null;
		TrackEdge start = bestGraph.getConnectionsFrom(bestA).get(bestB);
		// how far along the tracks each node is from the point
		Map<TrackNode, Double> distance = new HashMap<>();
		PriorityQueue<Map.Entry<TrackNode, Double>> queue = new PriorityQueue<>(Map.Entry.comparingByValue());
		distance.put(bestA, bestT * start.getLength());
		distance.put(bestB, (1 - bestT) * start.getLength());
		queue.add(Map.entry(bestA, distance.get(bestA)));
		queue.add(Map.entry(bestB, distance.get(bestB)));
		while (!queue.isEmpty()) {
			Map.Entry<TrackNode, Double> next = queue.poll();
			if (next.getValue() > distance.getOrDefault(next.getKey(), Double.MAX_VALUE) || next.getValue() > MAX_WALK)
				continue;
			for (Map.Entry<TrackNode, TrackEdge> entry : bestGraph.getConnectionsFrom(next.getKey()).entrySet()) {
				double d = next.getValue() + entry.getValue().getLength();
				if (d < distance.getOrDefault(entry.getKey(), Double.MAX_VALUE)) {
					distance.put(entry.getKey(), d);
					queue.add(Map.entry(entry.getKey(), d));
				}
			}
		}
		Crossing found = null;
		double nearest = Double.MAX_VALUE;
		for (Crossing crossing : crossings) {
			if (crossing.graph() != bestGraph)
				continue;
			TrackEdge edge = bestGraph.getConnectionsFrom(crossing.a()).get(crossing.b());
			double d;
			if (same(crossing, bestA, bestB))
				d = Math.abs((crossing.a() == bestA ? crossing.t() : 1 - crossing.t()) - bestT) * start.getLength();
			else
				d = Math.min(distance.getOrDefault(crossing.a(), Double.MAX_VALUE) + crossing.t() * edge.getLength(),
					distance.getOrDefault(crossing.b(), Double.MAX_VALUE) + (1 - crossing.t()) * edge.getLength());
			if (d < nearest) {
				nearest = d;
				found = crossing;
			}
		}
		return nearest <= MAX_WALK ? found : null;
	}

	private static boolean same(Crossing crossing, TrackNode a, TrackNode b) {
		return crossing.a() == a && crossing.b() == b || crossing.a() == b && crossing.b() == a;
	}

	/** The crossing nearest to {@code u} along the gantry, or null when no track crosses it. */
	@Nullable
	public static Crossing nearest(Level level, GantryShape shape, double u) {
		Crossing found = null;
		for (Crossing crossing : crossings(level, shape))
			if (found == null || Math.abs(crossing.u() - u) < Math.abs(found.u() - u))
				found = crossing;
		return found;
	}

	/** The block on the walkway over a crossing: just above the walkway. */
	public static BlockPos base(GantryShape shape, Crossing crossing) {
		return BlockPos.containing(crossing.at().x, shape.deckY() + 0.01, crossing.at().z);
	}

	/** A click to place something standing on the walkway at {@code base}. */
	public static BlockHitResult onWalkway(GantryShape shape, BlockPos base, Crossing crossing) {
		return new BlockHitResult(new Vec3(crossing.at().x, shape.deckY(), crossing.at().z), Direction.UP, base.below(),
			false);
	}

	/** Whether something mounted (or something to be mounted) may take the block at {@code pos}. */
	public static boolean free(Level level, BlockPos pos) {
		BlockState state = level.getBlockState(pos);
		return state.canBeReplaced() || state.is(RUBlocks.SIGNAL_GANTRY.get());
	}

	/** Makes way for a mounted thing: takes a railing part there out without taking the gantry down. */
	public static void clear(Level level, BlockPos pos) {
		if (level.getBlockState(pos).is(RUBlocks.SIGNAL_GANTRY.get()))
			GantryBuilder.quietly(() -> level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(),
				Block.UPDATE_ALL));
	}

	/** Puts a railing part back where a mounted thing was (when it was one before). */
	public static void restore(Level level, BlockPos pos, GantryBlockEntity controller) {
		if (!controller.shape().shapeAt(pos).isEmpty() && level.getBlockState(pos).canBeReplaced()) {
			level.setBlock(pos, RUBlocks.SIGNAL_GANTRY.get().defaultBlockState(), Block.UPDATE_ALL);
			if (level.getBlockEntity(pos) instanceof GantryBlockEntity part)
				part.setController(controller.getBlockPos());
		}
	}

	/** The gantry under a block on its walkway, or null. */
	@Nullable
	public static GantryBlockEntity gantryUnder(Level level, BlockPos pos) {
		return level.getBlockEntity(pos.below()) instanceof GantryBlockEntity part ? part.controller() : null;
	}

	/** A light signal or speed sign standing on a gantry's walkway was taken away: the walkway forgets it. */
	public static void removed(Level level, BlockPos pos, BlockState newState) {
		if (level.isClientSide || GantryBuilder.busy() || SpeedSignBlock.isMast(newState))
			return;
		GantryBlockEntity controller = gantryUnder(level, pos);
		if (controller == null || !controller.mounted().contains(pos))
			return;
		controller.unmount(pos);
		BlockPos at = pos.immutable();
		if (level instanceof ServerLevel server)
			server.getServer().execute(() -> {
				GantryBlockEntity still = gantryUnder(level, at);
				if (still != null && still.shape() != null)
					restore(level, at, still);
			});
	}

	static boolean isMounted(BlockState state) {
		return state.getBlock() instanceof SpeedSignBlock || state.getBlock() instanceof LightSignalBlock;
	}
}
