package com.davzelenec.railwaysunlimited.sign;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.entity.TravellingPoint.ITrackSelector;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.track.BezierConnection;

/**
 * How long a train driven by its schedule needs to its destination, driving it the way Create does: up to its top
 * speed, slower through turns, keeping to the speed signs on its route (a lower limit from the sign on, a higher one
 * once its rear has passed) and braking before each, and to a stop at a station.
 */
public final class RouteSimulation {
	/** Longest run worked out (10 minutes). */
	public static final int MAX_TICKS = 20 * 600;
	/** The route is looked at again after this many ticks; in between its distances move with the train. */
	private static final int RESCAN_TICKS = 40;

	/** A sign the train meets ({@code speed} as {@link TrainSpeedLimits} takes it) or a turn of {@code length}. */
	private record Event(double at, @Nullable UUID sign, int speed, double length) {
		boolean isTurn() {
			return sign == null;
		}
	}

	/** What was found on a train's route, and how far it then was from its destination. */
	private record Scan(Object destination, double distanceThen, long tick, List<Event> events) {}

	private static final Map<UUID, Scan> SCANS = new HashMap<>();
	private static final Map<UUID, Scan> BASELINE_SCANS = new HashMap<>();

	private RouteSimulation() {}

	/**
	 * Ticks until the train is at its destination from where it is now, at its speed now.
	 *
	 * @param stop     brake to a stop there (a station), else run through (a waypoint)
	 * @param baseline signs as they read whatever the weather, time or train (for the plan of a trip); else as they
	 *                 read for this train now
	 */
	public static int ticksToDestination(Train train, boolean stop, boolean baseline) {
		return run(train, 0, Math.abs(train.speed), stop, baseline);
	}

	/** Ticks to stop at the destination starting from a standstill where the train is now (held at a signal). */
	public static int ticksFromStandstill(Train train) {
		return run(train, 0, 0, true, false);
	}

	/**
	 * Ticks for the whole trip from a standstill {@code behind} blocks before where the train is now: what the trip
	 * takes at best, with the signs read whatever the weather, time or train.
	 */
	public static int idealTicks(Train train, double behind) {
		return run(train, Math.max(0, behind), 0, true, true);
	}

	private static int run(Train train, double behind, double speed, boolean stop, boolean baseline) {
		Navigation navigation = train.navigation;
		double distance = navigation.distanceToDestination;
		if (navigation.destination == null || train.graph == null || train.carriages.isEmpty())
			return plain(distance + behind, speed, train, stop);
		var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
		List<Event> events = events(train, server == null ? 0 : server.getTickCount(), baseline);
		TrainSpeedLimits current = TrainSpeedLimits.get();
		TrainSpeedLimits limits = current == null ? TrainSpeedLimits.fresh() : current.copyOf(train.id);

		double acceleration = Math.max(train.acceleration(), 1e-4);
		double top = Math.max(train.maxSpeed() * train.throttle, acceleration);
		double turnTop = Math.min(top, train.maxTurnSpeed());
		double length = length(train);
		double brakeReach = top * top / (2 * acceleration) + top;
		int front = 0; // next event the front reaches
		int rear = 0; // next event the rear reaches
		double turnEnd = Double.NEGATIVE_INFINITY; // the front is in a turn until here

		double s = -behind;
		double v = speed;
		int ticks = 0;
		while (s < distance && ticks < MAX_TICKS) {
			for (; front < events.size() && events.get(front).at <= s; front++) {
				Event e = events.get(front);
				if (e.isTurn())
					turnEnd = Math.max(turnEnd, e.at + e.length);
				else
					limits.frontPassed(train.id, e.sign, e.speed);
			}
			for (; rear < front && events.get(rear).at <= s - length; rear++) {
				Event e = events.get(rear);
				if (!e.isTurn())
					limits.rearPassed(train.id, e.sign, e.speed);
			}
			double cap = top;
			int limit = limits.limit(train.id);
			if (limit != TrainSpeedLimits.NONE)
				cap = Math.min(cap, SignRules.blocksPerTick(limit));
			if (s < turnEnd)
				cap = Math.min(cap, turnTop);
			// brake in time for what comes
			for (int i = front; i < events.size(); i++) {
				Event e = events.get(i);
				if (e.at - s > brakeReach)
					break;
				double target;
				if (e.isTurn())
					target = turnTop;
				else if (e.speed > TrainSpeedLimits.NONE)
					target = SignRules.blocksPerTick(e.speed);
				else
					continue;
				// like the train: braking from a little before the sign
				cap = Math.min(cap, Math.sqrt(target * target + 2 * acceleration * Math.max(0, e.at - s - (1 + v))));
			}
			if (stop) {
				// Create's approach: the last 10 blocks at a speed that shrinks with the distance left
				double left = distance - s + 0.25;
				if (left - v < 1 / 32f) {
					ticks++;
					break;
				}
				double approach = Math.min(top, cap / Math.max(train.throttle, 1e-3)) * left / 10;
				if (left < 10 && v > approach) {
					v += (approach - v) * .5;
					s += v;
					ticks++;
					continue;
				}
				cap = Math.min(cap, Math.sqrt(2 * acceleration * Math.max(0, distance - s)));
			}
			v = v > cap ? Math.max(v - acceleration, cap) : Math.min(v + acceleration, cap);
			if (stop)
				v = Math.max(v, acceleration); // creeping in, as the train does
			s += v;
			ticks++;
		}
		return ticks;
	}

	/** From {@code from} blocks ahead of the train's front on, the train is under {@code limit} km/h (or NONE). */
	public record LimitChange(double from, int limit) {}

	/**
	 * The speed limits along the train's route ahead, as the signs read for this train now: where each starts and
	 * ends (a lower one at its sign, a higher one once the rear passed it), the first one where the train is.
	 */
	public static List<LimitChange> limitProfile(Train train, double horizon) {
		List<LimitChange> profile = new ArrayList<>();
		TrainSpeedLimits current = TrainSpeedLimits.get();
		TrainSpeedLimits limits = current == null ? TrainSpeedLimits.fresh() : current.copyOf(train.id);
		int now = limits.limit(train.id);
		profile.add(new LimitChange(0, now));
		if (train.navigation.destination == null || train.graph == null || train.carriages.isEmpty())
			return profile;
		var server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
		List<Event> events = events(train, server == null ? 0 : server.getTickCount(), false);
		double length = length(train);
		int front = 0, rear = 0;
		while (true) {
			Event f = next(events, front);
			Event r = next(events, rear);
			double fAt = f == null ? Double.MAX_VALUE : f.at;
			double rAt = r == null ? Double.MAX_VALUE : r.at + length;
			double at = Math.min(fAt, rAt);
			if (at > horizon)
				break;
			if (fAt <= rAt) {
				limits.frontPassed(train.id, f.sign, f.speed);
				front = events.indexOf(f) + 1;
			} else {
				limits.rearPassed(train.id, r.sign, r.speed);
				rear = events.indexOf(r) + 1;
			}
			int limit = limits.limit(train.id);
			if (limit != now) {
				profile.add(new LimitChange(Math.max(0, at), limit));
				now = limit;
			}
		}
		return profile;
	}

	/** The first sign at or after {@code index}. */
	@Nullable
	private static Event next(List<Event> events, int index) {
		for (int i = index; i < events.size(); i++)
			if (!events.get(i).isTurn())
				return events.get(i);
		return null;
	}

		/** Without a route: straight there at top speed. */
	private static int plain(double distance, double speed, Train train, boolean stop) {
		double acceleration = Math.max(train.acceleration(), 1e-4);
		double top = Math.max(train.maxSpeed() * train.throttle, acceleration);
		double v = speed;
		int ticks = 0;
		while (distance > 0 && ticks < MAX_TICKS) {
			double cap = stop ? Math.min(top, Math.sqrt(2 * acceleration * distance)) : top;
			v = v > cap ? Math.max(v - acceleration, cap) : Math.min(v + acceleration, cap);
			if (stop)
				v = Math.max(v, acceleration);
			distance -= v;
			ticks++;
		}
		return ticks;
	}

	/** From the first bogey to the last: what passes a sign between the front and the rear. */
	private static double length(Train train) {
		double length = 0;
		for (Carriage carriage : train.carriages)
			length += carriage.bogeySpacing;
		if (train.carriageSpacing != null)
			for (int spacing : train.carriageSpacing)
				length += spacing;
		return length;
	}

	/** The signs and turns on the train's route, with distances from where the train is now. */
	private static List<Event> events(Train train, long now, boolean baseline) {
		Map<UUID, Scan> cache = baseline ? BASELINE_SCANS : SCANS;
		Navigation navigation = train.navigation;
		Scan scan = cache.get(train.id);
		if (scan == null || scan.destination != navigation.destination || now - scan.tick >= RESCAN_TICKS
			|| now < scan.tick || navigation.distanceToDestination > scan.distanceThen) {
			scan = new Scan(navigation.destination, navigation.distanceToDestination, now,
				scan(train, baseline));
			cache.put(train.id, scan);
		}
		double moved = scan.distanceThen - navigation.distanceToDestination;
		if (moved == 0)
			return scan.events;
		List<Event> shifted = new ArrayList<>(scan.events.size());
		for (Event e : scan.events)
			shifted.add(new Event(e.at - moved, e.sign, e.speed, e.length));
		return shifted;
	}

	private static List<Event> scan(Train train, boolean baseline) {
		List<Event> events = new ArrayList<>();
		Navigation navigation = train.navigation;
		boolean backwards = navigation.destinationBehindTrain;
		Carriage end = backwards ? train.carriages.getLast() : train.carriages.getFirst();
		TravellingPoint leading = backwards ? end.getTrailingPoint() : end.getLeadingPoint();
		if (leading == null || leading.edge == null)
			return events;

		// signs and switches in the order the train meets them, to know its way past each sign
		record Seen(@Nullable SpeedSignPoint sign, @Nullable TrackNode to, double at, boolean diverging) {}
		List<Seen> seen = new ArrayList<>();
		double[] travelled = {0};
		TravellingPoint scout = new TravellingPoint(leading.node1, leading.node2, leading.edge, leading.position,
			leading.upsideDown);
		TrackEdge startEdge = leading.edge;
		double startPosition = leading.position;
		ITrackSelector route = navigation.controlSignalScout();
		ITrackSelector watching = (graph, options) -> {
			var chosen = route.apply(graph, options);
			seen.add(new Seen(null, null, travelled[0], SpeedSigns.isDiverging(scout.edge, options.getFirst(),
				options.getSecond(), chosen)));
			return chosen;
		};
		double distance = navigation.distanceToDestination;
		scout.travel(train.graph, (distance + 64) * (backwards ? -1 : 1), watching, (at, passed) -> {
			travelled[0] = at;
			TrackNode to = passed.getSecond().getSecond();
			if (passed.getFirst() instanceof SpeedSignPoint sign && sign.hasSignFacing(to) && at <= distance)
				seen.add(new Seen(sign, to, at, false));
			return false;
		}, (at, edge) -> {
			if (at > distance || !countsAsTurn(edge))
				return;
			double length = edge.getLength();
			if (edge == startEdge && at <= 0)
				length = backwards ? startPosition : length - startPosition;
			events.add(new Event(Math.max(0, at), null, 0, Math.max(0, length)));
		});

		boolean passenger = SpeedSigns.isPassenger(train);
		for (int i = 0; i < seen.size(); i++) {
			Seen sign = seen.get(i);
			if (sign.sign == null)
				continue;
			boolean diverging = false;
			for (int j = i + 1; j < seen.size(); j++)
				if (seen.get(j).sign == null) {
					diverging = seen.get(j).diverging;
					break;
				}
			SignRules.TrainContext context = new SignRules.TrainContext(passenger, diverging);
			SignRules.Action action = baseline ? sign.sign.baseline(sign.to, context)
				: sign.sign.evaluate(sign.to, context);
			events.add(new Event(sign.at, sign.sign.getId(), SpeedSigns.speedOf(action), 0));
		}
		events.sort((a, b) -> Double.compare(a.at, b.at));
		return events;
	}

	/** Create slows down for turns, but not for a straight track that only climbs gently. */
	private static boolean countsAsTurn(TrackEdge edge) {
		BezierConnection turn = edge.getTurn();
		if (turn == null)
			return true;
		double climb = Math.abs(turn.starts.getFirst().y - turn.starts.getSecond().y);
		return !(climb > 1 / 16f
			&& turn.axes.getFirst().multiply(1, 0, 1).distanceTo(turn.axes.getSecond().multiply(1, 0, 1).scale(-1))
				< 1 / 64f
			&& climb / turn.getLength() < .225f);
	}

	/** Forgets trains that no longer exist. */
	public static void cleanUp(java.util.Set<UUID> trains) {
		SCANS.keySet().retainAll(trains);
		BASELINE_SCANS.keySet().retainAll(trains);
	}

	public static void clear() {
		SCANS.clear();
		BASELINE_SCANS.clear();
	}
}
