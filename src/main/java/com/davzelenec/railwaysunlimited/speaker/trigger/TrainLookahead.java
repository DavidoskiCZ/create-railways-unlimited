package com.davzelenec.railwaysunlimited.speaker.trigger;

import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.station.GlobalStation;

import net.createmod.catnip.data.Couple;

/**
 * Stations a moving train will pass without stopping. A train driving by schedule follows its planned path up to
 * its destination; a train driven by hand is followed only up to the first junction (the driver picks the way
 * there). Stations named like the destination do not count: the train stops at that station, maybe at another
 * platform. Looked up at most once per tick and train.
 */
public final class TrainLookahead {
	/** How far ahead to look, in blocks. */
	public static final double HORIZON = 1024;

	public record Passing(GlobalStation station, double distance) {}

	private record Cached(long time, List<Passing> passing) {}

	private static final Map<UUID, Cached> cache = new HashMap<>();
	@Nullable
	private static Field currentPath;
	private static boolean pathUnavailable;

	private TrainLookahead() {}

	public static void clear() {
		cache.clear();
	}

	public static List<Passing> passing(Train train, long time) {
		Cached cached = cache.get(train.id);
		if (cached != null && cached.time == time)
			return cached.passing;
		List<Passing> found = scan(train);
		cache.put(train.id, new Cached(time, found));
		if (cache.size() > 4096)
			cache.clear();
		return found;
	}

	/** True for trains driven by hand (no schedule, or the schedule is paused). */
	public static boolean manual(Train train) {
		return train.runtime.getSchedule() == null || train.runtime.paused;
	}

	private static List<Passing> scan(Train train) {
		if (train.invalid || train.derailed || Math.abs(train.speed) < 1e-3 || train.graph == null
			|| train.carriages.isEmpty())
			return List.of();
		boolean forward = train.speed > 0;
		Carriage front = forward ? train.carriages.getFirst() : train.carriages.getLast();
		TravellingPoint source = forward ? front.getLeadingPoint() : front.getTrailingPoint();
		if (source == null || source.edge == null)
			return List.of();
		TravellingPoint scout = new TravellingPoint(source.node1, source.node2, source.edge, source.position,
			source.upsideDown);

		GlobalStation destination = train.navigation.destination;
		boolean manual = manual(train) || destination == null;
		double limit = manual ? HORIZON : Math.min(HORIZON, train.navigation.distanceToDestination);
		Set<TrackNode> path = manual ? Set.of() : pathNodes(train.navigation);
		boolean[] stopped = { false };
		GlobalStation current = train.getCurrentStation();
		List<Passing> found = new ArrayList<>();

		TravellingPoint.ITrackSelector selector = (graph, options) -> {
			List<Map.Entry<TrackNode, TrackEdge>> choices = options.getSecond();
			if (choices.size() == 1)
				return choices.getFirst();
			if (!manual)
				for (Map.Entry<TrackNode, TrackEdge> choice : choices)
					if (path.contains(choice.getKey()))
						return choice;
			stopped[0] = true; // the way on is not known
			return choices.getFirst();
		};
		TravellingPoint.IEdgePointListener listener = (distance, point) -> {
			if (stopped[0])
				return true;
			double ahead = Math.abs(distance);
			if (ahead > limit)
				return true;
			if (point.getFirst() instanceof GlobalStation station && station != current && station != destination
				&& (destination == null || !destination.name.equals(station.name)))
				found.add(new Passing(station, ahead));
			return false;
		};
		try {
			scout.travel(train.graph, forward ? limit : -limit, selector, listener, scout.ignoreTurns(),
				scout.ignorePortals());
		} catch (RuntimeException e) {
			RailwaysUnlimited.LOGGER.debug("Could not look ahead of train {}: {}", train.name.getString(), e.toString());
		}
		return found;
	}

	/** Nodes of the path the train navigates on (Create keeps it private). */
	@SuppressWarnings("unchecked")
	private static Set<TrackNode> pathNodes(Navigation navigation) {
		if (pathUnavailable)
			return Set.of();
		try {
			if (currentPath == null) {
				currentPath = Navigation.class.getDeclaredField("currentPath");
				currentPath.setAccessible(true);
			}
			Set<TrackNode> nodes = new HashSet<>();
			for (Couple<TrackNode> step : (List<Couple<TrackNode>>) currentPath.get(navigation)) {
				nodes.add(step.getFirst());
				nodes.add(step.getSecond());
			}
			return nodes;
		} catch (ReflectiveOperationException | RuntimeException e) {
			pathUnavailable = true;
			RailwaysUnlimited.LOGGER.warn("Cannot read train paths, passing stations only up to junctions", e);
			return Set.of();
		}
	}

	/**
	 * Ticks until the train covers {@code distance}: by schedule speeding up to its top speed, by hand at its
	 * current speed (the driver may change it any moment).
	 */
	public static int ticksFor(Train train, double distance) {
		double speed = Math.abs(train.speed);
		if (manual(train))
			return speed < 1e-3 ? TrainInfo.UNKNOWN : (int) Math.ceil(distance / speed);
		double acceleration = Math.max(train.acceleration(), 1e-4);
		double top = Math.max(train.maxSpeed(), speed);
		int ticks = 0;
		while (distance > 0 && ticks < 20 * 600) {
			speed = Math.min(speed + acceleration, top);
			distance -= speed;
			ticks++;
		}
		return ticks;
	}
}
