package com.davzelenec.railwaysunlimited.signal;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackEdgeIntersection;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.signal.SignalBoundary;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;

/**
 * Follows the track ahead of a Create signal over joins and over crossings of curves (which Create keeps apart), to
 * see whether it comes round to the signal from behind: then the signal is invalid, as when track blocks cross.
 */
public final class CrossingLoops {
	/** How many stretches of track are followed at most. */
	private static final int MAX_STEPS = 4096;

	private CrossingLoops() {}

	/** A stretch to follow: along the edge {@code from} to {@code to}, from {@code start} on (blocks from {@code from}). */
	private record Step(TrackGraph graph, TrackNode from, TrackNode to, double start) {}

	/**
	 * Whether the track ahead of the signal leads, over joins and crossings and past no other signal, round to the
	 * signal from behind.
	 */
	public static boolean loops(SignalBoundary self, TrackGraph graph) {
		TrackNode first = graph.locateNode(self.edgeLocation.getFirst());
		TrackNode second = graph.locateNode(self.edgeLocation.getSecond());
		if (first == null || second == null)
			return false;
		Map<TrackNode, TrackEdge> fromFirst = graph.getConnectionsFrom(first);
		TrackEdge own = fromFirst == null ? null : fromFirst.get(second);
		if (own == null)
			return false;
		ArrayDeque<Step> queue = new ArrayDeque<>();
		Set<Step> seen = new HashSet<>();
		Step start = new Step(graph, first, second, self.getLocationOn(own));
		queue.add(start);
		boolean crossed = false;
		int steps = 0;
		while (!queue.isEmpty() && steps++ < MAX_STEPS) {
			Step step = queue.poll();
			Map<TrackNode, TrackEdge> from = step.graph.getConnectionsFrom(step.from);
			TrackEdge edge = from == null ? null : from.get(step.to);
			if (edge == null)
				continue;
			double end = edge.getLength();
			SignalBoundary next = null;
			for (TrackEdgePoint point : edge.getEdgeData().getPoints()) {
				if (!(point instanceof SignalBoundary boundary))
					continue;
				double at = point.getLocationOn(edge);
				if (at > step.start + 1e-3 && at < end) {
					end = at;
					next = boundary;
				}
			}
			if (next == self) {
				// round to the signal: from behind (as it was left) is a loop, from the front is just its other side
				if (step.from == first && step.to == second)
					return crossed;
				continue;
			}
			for (TrackEdgeIntersection crossing : edge.getEdgeData().getIntersections()) {
				if (crossing.location < step.start - 1e-3 || crossing.location > end)
					continue;
				Step[] over = over(crossing);
				for (Step onto : over)
					if (onto != null && seen.add(onto)) {
						crossed = true;
						queue.add(onto);
					}
			}
			if (next != null)
				continue;
			Map<TrackNode, TrackEdge> onward = step.graph.getConnectionsFrom(step.to);
			if (onward == null)
				continue;
			for (TrackNode further : onward.keySet()) {
				if (further == step.from)
					continue;
				Step onto = new Step(step.graph, step.to, further, 0);
				if (seen.add(onto))
					queue.add(onto);
			}
		}
		return false;
	}

	/** Both ways along the track crossed at {@code crossing}, from the crossing on. */
	private static Step[] over(TrackEdgeIntersection crossing) {
		TrackNodeLocation a = crossing.target.getFirst(), b = crossing.target.getSecond();
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
			TrackNode nodeA = graph.locateNode(a), nodeB = graph.locateNode(b);
			if (nodeA == null || nodeB == null)
				continue;
			Map<TrackNode, TrackEdge> fromA = graph.getConnectionsFrom(nodeA);
			TrackEdge edge = fromA == null ? null : fromA.get(nodeB);
			if (edge == null)
				continue;
			double at = crossing.targetLocation;
			return new Step[] { new Step(graph, nodeA, nodeB, at), new Step(graph, nodeB, nodeA, edge.getLength() - at) };
		}
		return new Step[0];
	}
}
