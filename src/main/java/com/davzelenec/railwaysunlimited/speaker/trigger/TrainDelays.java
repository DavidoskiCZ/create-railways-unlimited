package com.davzelenec.railwaysunlimited.speaker.trigger;

import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.compat.Navigator;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.content.trains.schedule.condition.TimeOfDayCondition;
import com.simibubi.create.content.trains.station.GlobalStation;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * How late trains driving by schedule are, in real time (ticks). Each trip between two stops is compared with the
 * cleanest time it has ever taken (curves and all; the first trip with the time the train's physics allows), and
 * the delay adds up over the stops. It goes back to zero where the train waits for a time of day (it leaves on time
 * again) and when it leaves a terminus (a new trip). Kept in the world, so it survives restarts.
 */
public class TrainDelays extends SavedData {
	private static final String NAME = "railways_unlimited_train_delays";
	private static final Factory<TrainDelays> FACTORY = new Factory<>(TrainDelays::new, TrainDelays::load, null);

	/** One train's journey so far. */
	private static final class Journey {
		/** Delay collected on earlier trips, in ticks. */
		long carried;
		/** The trip under way: where from and since when; null while standing or not by schedule. */
		@Nullable
		UUID from;
		/** Where the leg leads (a stop or a waypoint), once known. */
		@Nullable
		UUID to;
		long since;
		/** Plan of the trip under way, fixed when it was first known (ticks). */
		long plan = -1;
		/** Stop the train stands in, and whether leaving it starts afresh (terminus, time-of-day wait). */
		@Nullable
		UUID standing;
		boolean resetOnLeaving;
		/**
		 * The biggest delay (in seconds, in whole steps) each delay announcement has told on this part of the
		 * journey; only a bigger one is told again. Station ones are forgotten when the train arrives there, all
		 * when the journey starts afresh.
		 */
		final Map<String, Long> told = new HashMap<>();
		/** Schedule entry seen last, to notice the train going past a terminus (stopping there or not). */
		int lastEntry = -1;
		/** The plan of each trip of the schedule run so far (by entry), for when a train comes: see {@link Leg}. */
		final Map<Integer, Leg> legs = new HashMap<>();
	}

	/**
	 * A trip of the schedule: to which station block it led (a platform: of several with the name of the entry the
	 * train takes one only when it sets off, most likely the same again), and its plan (ticks).
	 */
	private record Leg(UUID id, String station, int ticks) {}

	private final Map<UUID, Journey> journeys = new HashMap<>();
	/** Game time of the last look, for the trip under way. */
	private long lastNow = -1;

	public static TrainDelays get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	/** Follows all trains; call every few ticks. */
	public void tick(MinecraftServer server) {
		long now = server.overworld().getGameTime();
		lastNow = now;
		Set<UUID> seen = new HashSet<>();
		for (Train train : Create.RAILWAYS.trains.values()) {
			if (train.invalid)
				continue;
			seen.add(train.id);
			follow(train, journeys.computeIfAbsent(train.id, id -> new Journey()), now);
		}
		if (journeys.keySet().retainAll(seen))
			setDirty();
	}

	private void follow(Train train, Journey j, long now) {
		ScheduleRuntime runtime = train.runtime;
		Schedule schedule = runtime.getSchedule();
		if (schedule == null || runtime.paused) {
			j.from = null; // driven by hand: no trip to measure
			j.standing = null;
			return;
		}
		int entry = runtime.currentEntry;
		if (j.lastEntry >= 0 && entry != j.lastEntry && !j.told.isEmpty()
			&& crosses(schedule.entries.size(), schedule.cyclic, j.lastEntry, entry,
				i -> schedule.entries.get(i).instruction instanceof TerminusInstruction)) {
			// past a terminus: a new part of the journey, every station tells its delay afresh
			j.told.clear();
			setDirty();
		}
		j.lastEntry = entry;
		GlobalStation current = train.getCurrentStation();
		if (current != null) {
			if (j.from != null) {
				finishLeg(train, j, now, current.id);
				j.from = null;
			}
			if (runtime.state == ScheduleRuntime.State.POST_TRANSIT && !current.id.equals(j.standing)) {
				j.standing = current.id;
				j.resetOnLeaving = resetsHere(schedule, runtime.currentEntry);
				if (forgetStation(j.told, current.name))
					setDirty();
			}
			return;
		}
		if (j.standing != null) {
			// just left a stop
			if (j.resetOnLeaving) {
				j.carried = 0;
				j.told.clear();
			}
			startLeg(j, j.standing, now);
			j.standing = null;
			setDirty();
		}
		GlobalStation destination = train.navigation.destination;
		if (j.from == null || destination == null)
			return;
		if (j.to != null && !j.to.equals(destination.id)) {
			// ran through a waypoint: one leg over, the next begins there
			UUID waypoint = j.to;
			finishLeg(train, j, now, waypoint);
			startLeg(j, waypoint, now);
		}
		if (j.to == null) {
			j.to = destination.id;
			// the plan: a free run along the route as it is now, with the signs as they read in any weather
			double behind = Math.abs(train.navigation.distanceStartedAt) - train.navigation.distanceToDestination;
			j.plan = TrainInfo.idealTicks(train, Math.max(0, behind));
			// kept per schedule entry: the next time, the trip is known before the train sets off
			j.legs.put(runtime.currentEntry, new Leg(destination.id, destination.name, (int) j.plan));
			setDirty();
		}
	}

	private static void startLeg(Journey j, UUID from, long now) {
		j.from = from;
		j.to = null;
		j.since = now;
		j.plan = -1;
	}

	/** The leg is over: its lateness carries on. */
	private void finishLeg(Train train, Journey j, long now, UUID at) {
		long took = now - j.since;
		if (j.plan >= 0)
			j.carried += Math.max(0, took - j.plan);
		setDirty();
	}

	/** Leaving this stop starts afresh: it waits for a time of day, or it is a terminus. */
	private static boolean resetsHere(Schedule schedule, int entry) {
		List<ScheduleEntry> entries = schedule.entries;
		if (entry < 0 || entry >= entries.size())
			return false;
		for (List<ScheduleWaitCondition> group : entries.get(entry).conditions)
			for (ScheduleWaitCondition condition : group)
				if (condition instanceof TimeOfDayCondition)
					return true;
		int next = entry + 1 < entries.size() ? entry + 1 : schedule.cyclic ? 0 : -1;
		return next >= 0 && entries.get(next).instruction instanceof TerminusInstruction;
	}

	/**
	 * The train's delay now in whole seconds: Create Railways Navigator's when it is installed and follows the
	 * train (so announcements and its boards agree), otherwise our own (0 without a server).
	 */
	public static long seconds(Train train) {
		long navigator = Navigator.delay(train.id);
		if (navigator >= 0)
			return navigator / 20;
		MinecraftServer server = net.neoforged.neoforge.server.ServerLifecycleHooks.getCurrentServer();
		return server == null ? 0 : get(server).delayTicks(train) / 20;
	}

	/**
	 * How late the train will be at {@code station}, in whole seconds. With Navigator its forecast for that stop
	 * (time made up at the stops before it included); otherwise the delay now, carried on.
	 */
	public static long secondsAt(Train train, GlobalStation station) {
		long navigator = Navigator.delayAt(train.id, station.name);
		return navigator >= 0 ? navigator / 20 : seconds(train);
	}

	/** [delay min] and [delay s] as "5 min 30 s": whole minutes and the seconds left over. */
	public static void putValues(Map<com.davzelenec.railwaysunlimited.speaker.rules.Variable, String> values,
		long seconds) {
		long late = Math.max(0, seconds);
		// "5 min 30 s": whole minutes, and the seconds left over
		values.put(com.davzelenec.railwaysunlimited.speaker.rules.Variable.DELAY_MINUTES, String.valueOf(late / 60));
		values.put(com.davzelenec.railwaysunlimited.speaker.rules.Variable.DELAY_SECONDS, String.valueOf(late % 60));
	}

	/**
	 * Whether a delay announcement tells this delay ({@code stepped}: in whole steps, in seconds): only when it is
	 * bigger than any it told on this part of the train's journey, which is then remembered. A delay that shrinks
	 * (time made up) and grows back, or wavers at a step's edge, is not told again.
	 */
	public static boolean tell(MinecraftServer server, Train train, String key, long stepped) {
		TrainDelays delays = get(server);
		Journey j = delays.journeys.computeIfAbsent(train.id, id -> new Journey());
		if (!tell(j.told, key, stepped))
			return false;
		delays.setDirty();
		return true;
	}

	/** {@link #tell(MinecraftServer, Train, String, long)} on the remembered delays alone. */
	public static boolean tell(Map<String, Long> told, String key, long stepped) {
		if (stepped <= 0 || stepped <= told.getOrDefault(key, 0L))
			return false;
		told.put(key, stepped);
		return true;
	}

	/**
	 * Whether going from schedule entry {@code from} on to {@code to} (forwards, round the end when cyclic) passes
	 * an entry for which {@code terminus} holds, {@code to} included.
	 */
	public static boolean crosses(int size, boolean cyclic, int from, int to, java.util.function.IntPredicate terminus) {
		if (size <= 0 || from < 0 || to < 0 || from >= size || to >= size || from == to)
			return false;
		if (to < from && !cyclic)
			return false; // started over, not driven on
		for (int i = (from + 1) % size; ; i = (i + 1) % size) {
			if (terminus.test(i))
				return true;
			if (i == to)
				return false;
		}
	}

	/** Key of a station delay announcement: forgotten when the train arrives at a station of that name. */
	public static String stationKey(String station, String group, long rule) {
		return "s|" + station + "|" + group + "|" + rule;
	}

	/** Key of a delay announcement on the train itself: forgotten when its journey starts afresh. */
	public static String trainKey(long rule) {
		return "t|" + rule;
	}

	/** The train arrived at {@code station}: what was told for it there is done. Returns whether any was. */
	public static boolean forgetStation(Map<String, Long> told, String station) {
		String prefix = "s|" + station + "|";
		return told.keySet().removeIf(key -> key.startsWith(prefix));
	}

	/** Delay counted in whole steps of {@code step} seconds (what a delay announcement says), in seconds. */
	public static long stepped(long seconds, int step) {
		return step <= 0 ? seconds : seconds / step * step;
	}

	/**
	 * The plan of a trip of the train's schedule (entry {@code entry}), as it was the last time it ran it from a
	 * stop, or {@link TrainInfo#UNKNOWN}: never run so, or the schedule changed since (the station it went to no
	 * longer fits). {@code station}: it must have led to this very station block (platform).
	 */
	public int legTicks(Train train, int entry, com.simibubi.create.content.trains.schedule.destination.DestinationInstruction
		destination, @Nullable GlobalStation station) {
		Journey j = journeys.get(train.id);
		Leg leg = j == null ? null : j.legs.get(entry);
		if (leg == null || !TrainInfo.matches(destination, leg.station)
			|| station != null && !station.id.equals(leg.id))
			return TrainInfo.UNKNOWN;
		return leg.ticks;
	}

	/** The train's delay now, in ticks (0 when on time or unknown). */
	public long delayTicks(Train train) {
		Journey j = journeys.get(train.id);
		if (j == null)
			return 0;
		return j.carried + tripDelay(train, j);
	}

	/** Lateness of the trip under way: time so far plus what is still needed at best, against the plan. */
	private long tripDelay(Train train, Journey j) {
		if (j.from == null || j.to == null || j.plan < 0 || train.navigation.destination == null || lastNow < 0)
			return 0;
		long elapsed = lastNow - j.since;
		int remaining = TrainInfo.ticksUntilArrival(train, train.navigation.destination);
		if (remaining == TrainInfo.UNKNOWN) // waiting at a signal: from a standstill
			remaining = TrainInfo.ticksFromStandstill(train);
		return Math.max(0, elapsed + remaining - j.plan);
	}

	private static TrainDelays load(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.read(tag, "train delays");
		TrainDelays d = new TrainDelays();
		CompoundTag trains = tag.getCompound("Trains");
		for (String key : trains.getAllKeys()) {
			CompoundTag t = trains.getCompound(key);
			Journey j = new Journey();
			j.carried = t.getLong("Carried");
			if (t.hasUUID("From"))
				j.from = t.getUUID("From");
			if (t.hasUUID("To"))
				j.to = t.getUUID("To");
			j.since = t.getLong("Since");
			j.plan = t.contains("Plan") ? t.getLong("Plan") : -1;
			if (t.hasUUID("Standing"))
				j.standing = t.getUUID("Standing");
			j.resetOnLeaving = t.getBoolean("Reset");
			j.lastEntry = t.contains("Entry") ? t.getInt("Entry") : -1;
			CompoundTag told = t.getCompound("Told");
			for (String k : told.getAllKeys())
				j.told.put(k, told.getLong(k));
			CompoundTag legs = t.getCompound("Legs");
			for (String k : legs.getAllKeys()) {
				CompoundTag leg = legs.getCompound(k);
				try {
					if (leg.hasUUID("Id"))
						j.legs.put(Integer.parseInt(k),
							new Leg(leg.getUUID("Id"), leg.getString("Station"), leg.getInt("Ticks")));
				} catch (NumberFormatException ignored) {
					// not an entry
				}
			}
			try {
				d.journeys.put(UUID.fromString(key), j);
			} catch (IllegalArgumentException ignored) {
				// not a train id
			}
		}
		return d;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.write(tag);
		CompoundTag trains = new CompoundTag();
		journeys.forEach((id, j) -> {
			CompoundTag t = new CompoundTag();
			t.putLong("Carried", j.carried);
			if (j.from != null)
				t.putUUID("From", j.from);
			if (j.to != null)
				t.putUUID("To", j.to);
			t.putLong("Since", j.since);
			t.putLong("Plan", j.plan);
			if (j.standing != null)
				t.putUUID("Standing", j.standing);
			t.putBoolean("Reset", j.resetOnLeaving);
			t.putInt("Entry", j.lastEntry);
			if (!j.told.isEmpty()) {
				CompoundTag told = new CompoundTag();
				j.told.forEach(told::putLong);
				t.put("Told", told);
			}
			if (!j.legs.isEmpty()) {
				CompoundTag legs = new CompoundTag();
				j.legs.forEach((entry, leg) -> {
					CompoundTag l = new CompoundTag();
					l.putUUID("Id", leg.id);
					l.putString("Station", leg.station);
					l.putInt("Ticks", leg.ticks);
					legs.put(Integer.toString(entry), l);
				});
				t.put("Legs", legs);
			}
			trains.put(id.toString(), t);
		});
		tag.put("Trains", trains);
		return tag;
	}
}
