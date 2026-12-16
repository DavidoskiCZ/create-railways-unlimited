package com.davzelenec.railwaysunlimited.sign;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.mixin.CarriageAccessor;
import com.davzelenec.railwaysunlimited.network.SpeedLimitHudPayload;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint;
import com.simibubi.create.content.trains.entity.TravellingPoint.ITrackSelector;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;

import net.createmod.catnip.data.Couple;
import net.createmod.catnip.data.Pair;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** How speed signs act on trains: passing them, and braking before them. */
public final class SpeedSigns {
	/** How far past a sign its switch is looked for, in blocks. */
	static final double SWITCH_LOOKAHEAD = 64;

	/**
	 * What each sign ahead says to a train, found by looking along its route each tick: the front passing the sign
	 * takes it from here, so it knows which way the train goes at the switch past it.
	 */
	private static final Map<UUID, Map<UUID, Decision>> AHEAD = new HashMap<>();
	/** Whether trains have seats, for trains whose carriages are not loaded. */
	private static final Map<UUID, Boolean> PASSENGER = new HashMap<>();

	/** What a sign said to a train; {@code action} null when none of its rules applied. */
	private record Decision(double distance, @Nullable SignRules.Action action) {}

	private SpeedSigns() {}

	/** km/h the action sets as the limit, {@link TrainSpeedLimits#NONE} for "cancel", SILENT for nothing. */
	public static int speedOf(@Nullable SignRules.Action action) {
		if (action == null)
			return TrainSpeedLimits.SILENT;
		return action.limit() ? action.speed() : TrainSpeedLimits.NONE;
	}

	/**
	 * Called for each edge point the front of a train passes. @return true when it was a speed sign (handled here,
	 * Create has nothing to do with it)
	 */
	public static boolean frontPassed(Train train, Pair<TrackEdgePoint, Couple<TrackNode>> passed) {
		if (!(passed.getFirst() instanceof SpeedSignPoint sign))
			return false;
		TrainSpeedLimits limits = TrainSpeedLimits.get();
		TrackNode to = passed.getSecond().getSecond();
		if (limits != null && sign.hasSignFacing(to))
			limits.frontPassed(train.id, sign.getId(), speedOf(decide(train, sign, to)));
		return true;
	}

	/** The same for the rear of the train. */
	public static boolean rearPassed(Train train, Pair<TrackEdgePoint, Couple<TrackNode>> passed) {
		if (!(passed.getFirst() instanceof SpeedSignPoint sign))
			return false;
		TrainSpeedLimits limits = TrainSpeedLimits.get();
		TrackNode to = passed.getSecond().getSecond();
		if (limits != null && sign.hasSignFacing(to))
			limits.rearPassed(train.id, sign.getId(), speedOf(sign.evaluate(to, new SignRules.TrainContext(
				isPassenger(train), false))));
		return true;
	}

	/** What the sign says to the train as its front reaches it. */
	@Nullable
	private static SignRules.Action decide(Train train, SpeedSignPoint sign, TrackNode to) {
		Map<UUID, Decision> ahead = AHEAD.get(train.id);
		Decision decision = ahead == null ? null : ahead.get(sign.getId());
		if (decision != null)
			return decision.action;
		// not looked at before (a train not driven by its schedule): its way at the switch is not known
		return sign.evaluate(to, new SignRules.TrainContext(isPassenger(train), false));
	}

	/**
	 * The top speed (blocks per tick) a train driven by its schedule may go now: the limit it is under, and for each
	 * sign ahead with a lower limit the speed from which it can still brake down to that limit by the sign.
	 */
	public static float topSpeed(Navigation navigation, Train train, float topSpeed) {
		if (train.graph == null || train.carriages.isEmpty())
			return topSpeed;
		TrainSpeedLimits limits = TrainSpeedLimits.get();
		if (limits == null)
			return topSpeed;
		double cap = topSpeed;
		int now = limits.limit(train.id);
		if (now != TrainSpeedLimits.NONE)
			cap = Math.min(cap, SignRules.blocksPerTick(now));

		double speed = Math.abs(train.speed);
		double acceleration = train.acceleration();
		double fastest = Math.max(speed, topSpeed);
		// far enough to see every sign the train could still need to brake for
		double scan = acceleration <= 0 ? 0 : fastest * fastest / (2 * acceleration) + 2 * speed + 4;
		Map<UUID, Decision> ahead = lookAhead(navigation, train, scan);
		AHEAD.put(train.id, ahead);
		if (acceleration <= 0)
			return (float) cap;

		double margin = 1 + speed;
		for (Decision decision : ahead.values()) {
			if (decision.action == null || !decision.action.limit())
				continue;
			double limit = SignRules.blocksPerTick(decision.action.speed());
			double room = Math.max(0, decision.distance - margin);
			cap = Math.min(cap, Math.sqrt(limit * limit + 2 * acceleration * room));
		}
		return (float) cap;
	}

	/** Signs within {@code distance} along the train's route, and what each says to it. */
	private static Map<UUID, Decision> lookAhead(Navigation navigation, Train train, double distance) {
		Map<UUID, Decision> found = new HashMap<>();
		boolean backwards = navigation.destinationBehindTrain;
		Carriage end = backwards ? train.carriages.getLast() : train.carriages.getFirst();
		TravellingPoint leading = backwards ? end.getTrailingPoint() : end.getLeadingPoint();
		if (leading == null || leading.edge == null)
			return found;

		// signs and switches in the order the train meets them
		record Seen(@Nullable SpeedSignPoint sign, @Nullable TrackNode to, double distance, boolean diverging) {}
		List<Seen> seen = new ArrayList<>();
		double[] travelled = {0};
		TravellingPoint scout = new TravellingPoint(leading.node1, leading.node2, leading.edge, leading.position,
			leading.upsideDown);
		ITrackSelector route = navigation.controlSignalScout();
		ITrackSelector watching = (graph, options) -> {
			var chosen = route.apply(graph, options);
			seen.add(new Seen(null, null, travelled[0], isDiverging(scout.edge, options.getFirst(), options.getSecond(),
				chosen)));
			return chosen;
		};
		scout.travel(train.graph, (distance + SWITCH_LOOKAHEAD) * (backwards ? -1 : 1), watching,
			(at, passed) -> {
				travelled[0] = at;
				TrackNode to = passed.getSecond().getSecond();
				if (passed.getFirst() instanceof SpeedSignPoint sign && sign.hasSignFacing(to) && at <= distance)
					seen.add(new Seen(sign, to, at, false));
				return false;
			});

		boolean passenger = isPassenger(train);
		for (int i = 0; i < seen.size(); i++) {
			Seen sign = seen.get(i);
			if (sign.sign == null)
				continue;
			boolean diverging = false;
			for (int j = i + 1; j < seen.size(); j++) {
				Seen next = seen.get(j);
				if (next.sign == null) {
					diverging = next.diverging;
					break;
				}
			}
			found.putIfAbsent(sign.sign.getId(), new Decision(sign.distance,
				sign.sign.evaluate(sign.to, new SignRules.TrainContext(passenger, diverging))));
		}
		return found;
	}

	/** What the player driving each train by hand was last told: train, limit and when. */
	private record Told(UUID train, int limit, int tick) {}

	private static final Map<UUID, Told> TOLD = new HashMap<>();
	/** The driver's speed gauge is told the limit again after this many ticks, else it is hidden. */
	public static final int HUD_REFRESH = 20;

	/** How much harder than it speeds up a train driven by hand brakes down to a limit (Create's brake). */
	public static final float HAND_BRAKING = 2;

	/**
	 * A player drives the train by hand this tick: it keeps to the limit it is under, and the player's speed gauge
	 * shows the limit. @return whether the train is faster than the limit and has to brake down to it
	 */
	public static boolean driveByHand(Train train, Player player) {
		TrainSpeedLimits limits = TrainSpeedLimits.get();
		if (limits == null || !(player instanceof ServerPlayer driver))
			return false;
		int limit = limits.limit(train.id);
		boolean braking = false;
		if (limit != TrainSpeedLimits.NONE) {
			double cap = SignRules.blocksPerTick(limit);
			if (Math.abs(train.targetSpeed) > cap)
				train.targetSpeed = Math.signum(train.targetSpeed) * cap;
			braking = Math.abs(train.speed) > cap;
		}
		int tick = driver.server.getTickCount();
		Told told = TOLD.get(driver.getUUID());
		if (told == null || !told.train.equals(train.id) || told.limit != limit || tick - told.tick >= HUD_REFRESH / 2) {
			TOLD.put(driver.getUUID(), new Told(train.id, limit, tick));
			PacketDistributor.sendToPlayer(driver, new SpeedLimitHudPayload(train.id, limit));
		}
		return braking;
	}

	/** Whether the chosen way at a switch is not the straightest one. */
	static boolean isDiverging(TrackEdge from, boolean forward, List<Map.Entry<TrackNode, TrackEdge>> options,
							   Map.Entry<TrackNode, TrackEdge> chosen) {
		if (from == null || options.size() < 2)
			return false;
		Map.Entry<TrackNode, TrackEdge> straightest = straightest(from, forward, options);
		return straightest != null && chosen.getValue() != straightest.getValue();
	}

	/** The way at a switch that turns the least, or null when the way in is not known. */
	@Nullable
	static Map.Entry<TrackNode, TrackEdge> straightest(@Nullable TrackEdge from, boolean forward,
													   List<Map.Entry<TrackNode, TrackEdge>> options) {
		if (from == null || options.isEmpty())
			return null;
		Vec3 heading = forward ? from.getDirection(false) : from.getDirection(true).reverse();
		Map.Entry<TrackNode, TrackEdge> straightest = null;
		double best = -2;
		for (Map.Entry<TrackNode, TrackEdge> option : options) {
			Vec3 way = forward ? option.getValue().getDirection(true) : option.getValue().getDirection(false).reverse();
			double dot = heading.dot(way);
			if (dot > best) {
				best = dot;
				straightest = option;
			}
		}
		return straightest;
	}

	/** A train with a seat in any carriage. */
	static boolean isPassenger(Train train) {
		boolean anyLoaded = false;
		for (Carriage carriage : train.carriages) {
			CarriageContraptionEntity entity = carriage.anyAvailableEntity();
			if (entity == null || entity.getContraption() == null)
				continue;
			anyLoaded = true;
			if (!entity.getContraption().getSeats().isEmpty()) {
				PASSENGER.put(train.id, true);
				return true;
			}
		}
		if (anyLoaded && train.carriages.stream().allMatch(c -> c.anyAvailableEntity() != null)) {
			PASSENGER.put(train.id, false);
			return false;
		}
		Boolean known = PASSENGER.get(train.id);
		if (known != null)
			return known;
		boolean seats = false;
		for (Carriage carriage : train.carriages) {
			CompoundTag saved = ((CarriageAccessor) carriage).railwaysUnlimited$serialisedEntity();
			if (saved != null && hasSeats(saved, 0)) {
				seats = true;
				break;
			}
		}
		PASSENGER.put(train.id, seats);
		return seats;
	}

	/** A saved contraption lists its seats in "Seats", somewhere inside the entity's data. */
	private static boolean hasSeats(CompoundTag tag, int depth) {
		if (tag.contains("Seats", Tag.TAG_LIST) && !tag.getList("Seats", Tag.TAG_COMPOUND).isEmpty())
			return true;
		if (depth > 3)
			return false;
		for (String key : tag.getAllKeys())
			if (tag.get(key) instanceof CompoundTag inner && hasSeats(inner, depth + 1))
				return true;
		return false;
	}

	/** Forgets trains that no longer exist. */
	public static void cleanUp() {
		AHEAD.keySet().removeIf(id -> !Create.RAILWAYS.trains.containsKey(id));
		PASSENGER.keySet().removeIf(id -> !Create.RAILWAYS.trains.containsKey(id));
		RouteSimulation.cleanUp(Create.RAILWAYS.trains.keySet());
	}

	/** For leaving a world: nothing carries over to the next one. */
	public static void clear() {
		AHEAD.clear();
		PASSENGER.clear();
		TOLD.clear();
		RouteSimulation.clear();
		LitSpeedSigns.clear();
	}
}
