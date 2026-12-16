package com.davzelenec.railwaysunlimited.sign;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.entity.TravellingPoint.ITrackSelector;
import com.simibubi.create.content.trains.graph.TrackNode;

/**
 * What lit speed signs show: for each sign, what it says to the nearest train coming towards it along the track,
 * also one standing (in a station) before it. Found for all signs at once, at most once a tick, when a lit sign asks.
 */
public final class LitSpeedSigns {
	/** Shown when no train comes: the sign is dark. */
	public static final int DARK = 0;
	/** Shown when the sign cancels all limits or says nothing to the train. */
	public static final int DASHES = -1;
	/** A train this much faster than the limit (or more) makes the sign blink. */
	private static final double TOLERANCE = 1.02;
	/** A train slower than this (blocks per tick) stands. */
	private static final double STANDING = 1e-4;

	/** What a sign shows: {@link #DARK}, {@link #DASHES} or a speed in km/h; and whether it blinks. */
	public record Shown(int value, boolean blinking) {
		public static final Shown OFF = new Shown(DARK, false);
	}

	private record Key(UUID point, boolean front) {}

	private record Seen(double distance, Shown shown) {}

	private static final Map<Key, Seen> SEEN = new HashMap<>();
	private static int builtAt = Integer.MIN_VALUE;

	private LitSpeedSigns() {}

	/** What the sign for trains on its {@code front} side of the spot {@code point} shows now. */
	public static Shown shown(int tick, UUID point, boolean front) {
		if (tick != builtAt) {
			builtAt = tick;
			rebuild();
		}
		Seen seen = SEEN.get(new Key(point, front));
		return seen == null ? Shown.OFF : seen.shown;
	}

	/** What a sign shows for a train going {@code speed} (blocks per tick) that it tells {@code action}. */
	public static Shown shown(@Nullable SignRules.Action action, double speed) {
		if (action == null || !action.limit())
			return new Shown(DASHES, false);
		return new Shown(action.speed(), Math.abs(speed) > SignRules.blocksPerTick(action.speed()) * TOLERANCE);
	}

	private static void rebuild() {
		SEEN.clear();
		double range = RUServerConfig.litSignRange();
		for (Train train : Create.RAILWAYS.trains.values()) {
			if (train.graph == null || train.derailed || train.carriages.isEmpty() || train.invalid)
				continue;
			try {
				look(train, range);
			} catch (RuntimeException e) {
				// a train in a broken spot of the graph lights nothing
			}
		}
	}

	/**
	 * The signs facing the train within {@code range} ahead of it: the way it goes, or to its destination; a train
	 * standing without one may go either way, so both.
	 */
	private static void look(Train train, double range) {
		Navigation navigation = train.navigation;
		if (Math.abs(train.speed) > STANDING)
			look(train, range, train.speed < 0);
		else if (navigation != null && navigation.destination != null)
			look(train, range, navigation.destinationBehindTrain);
		else {
			look(train, range, false);
			look(train, range, true);
		}
	}

	private static void look(Train train, double range, boolean backwards) {
		Navigation navigation = train.navigation;
		Carriage end = backwards ? train.carriages.getLast() : train.carriages.getFirst();
		TravellingPoint leading = backwards ? end.getTrailingPoint() : end.getLeadingPoint();
		if (leading == null || leading.edge == null)
			return;

		record Passed(@Nullable SpeedSignPoint sign, @Nullable TrackNode to, double distance, boolean diverging) {}
		List<Passed> passed = new ArrayList<>();
		double[] travelled = {0};
		TravellingPoint scout = new TravellingPoint(leading.node1, leading.node2, leading.edge, leading.position,
			leading.upsideDown);
		boolean byRoute = navigation != null && navigation.destination != null
			&& navigation.destinationBehindTrain == backwards;
		ITrackSelector route = byRoute ? navigation.controlSignalScout() : (graph, options) -> {
			var straightest = SpeedSigns.straightest(scout.edge, options.getFirst(), options.getSecond());
			return straightest != null ? straightest : options.getSecond().getFirst();
		};
		ITrackSelector watching = (graph, options) -> {
			var chosen = route.apply(graph, options);
			passed.add(new Passed(null, null, travelled[0], SpeedSigns.isDiverging(scout.edge, options.getFirst(),
				options.getSecond(), chosen)));
			return chosen;
		};
		scout.travel(train.graph, (range + SpeedSigns.SWITCH_LOOKAHEAD) * (backwards ? -1 : 1), watching,
			(at, point) -> {
				travelled[0] = at;
				TrackNode to = point.getSecond().getSecond();
				if (point.getFirst() instanceof SpeedSignPoint sign && sign.hasSignFacing(to) && at <= range)
					passed.add(new Passed(sign, to, at, false));
				return false;
			});

		boolean passenger = SpeedSigns.isPassenger(train);
		for (int i = 0; i < passed.size(); i++) {
			Passed sign = passed.get(i);
			if (sign.sign == null)
				continue;
			// the way at the first switch past the sign, as for braking before it
			boolean diverging = false;
			for (int j = i + 1; j < passed.size(); j++) {
				Passed next = passed.get(j);
				if (next.sign == null) {
					diverging = next.diverging;
					break;
				}
			}
			Key key = new Key(sign.sign.getId(), sign.sign.isPrimary(sign.to));
			Seen before = SEEN.get(key);
			if (before != null && before.distance <= sign.distance)
				continue;
			SignRules.Action action = sign.sign.evaluate(sign.to, new SignRules.TrainContext(passenger, diverging));
			SEEN.put(key, new Seen(sign.distance, shown(action, train.speed)));
		}
	}

	/** For leaving a world. */
	public static void clear() {
		SEEN.clear();
		builtAt = Integer.MIN_VALUE;
	}
}
