package com.davzelenec.railwaysunlimited.speaker.trigger;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.condition.ScheduleWaitCondition;
import com.simibubi.create.content.trains.schedule.condition.ScheduledDelay;
import com.simibubi.create.content.trains.schedule.condition.TimeOfDayCondition;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.station.GlobalStation;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.Level;

/** What announcements need to know about a Create train, read from its navigation and schedule. */
public final class TrainInfo {
	public static final int UNKNOWN = -1;

	private TrainInfo() {}

	public static String name(Train train) {
		return train.name == null ? "" : train.name.getString();
	}

	/**
	 * Where the train goes: the next station marked "Terminus" in its schedule. While it stands in a terminus, the
	 * one after (its way back). Without any terminus the schedule's title ("Update schedule title"), else the last
	 * station of the schedule.
	 */
	public static String destination(Train train) {
		ScheduleRuntime runtime = train.runtime;
		Schedule schedule = runtime.getSchedule();
		String terminus = schedule == null ? null : nextTerminus(runtime, schedule);
		if (terminus != null)
			return terminus;
		String title = runtime.currentTitle == null ? "" : runtime.currentTitle.trim();
		if (!title.isEmpty() || schedule == null)
			return title;
		for (int i = schedule.entries.size() - 1; i >= 0; i--)
			if (schedule.entries.get(i).instruction instanceof DestinationInstruction destination
				&& isStop(destination))
				return filterName(destination);
		return "";
	}

	/**
	 * A "travel to station" the train stops at. Instructions that cannot have wait conditions (Steam 'n' Rails'
	 * "Waypoint through Station") only pass through.
	 */
	public static boolean isStop(DestinationInstruction instruction) {
		return instruction.supportsConditions();
	}

	/**
	 * The train will stop at {@code station} before (or at) its next terminus: it travels there now, or a later stop
	 * of its schedule names it. Without a terminus ahead: within one round of the schedule.
	 */
	public static boolean stopsAhead(Train train, GlobalStation station) {
		ScheduleRuntime runtime = train.runtime;
		Schedule schedule = runtime.getSchedule();
		if (schedule == null || runtime.paused || schedule.entries.isEmpty())
			return false;
		boolean standing = runtime.state == ScheduleRuntime.State.POST_TRANSIT;
		if (!standing && train.navigation.destination == station)
			return waypoint(train) == null;
		List<ScheduleEntry> entries = schedule.entries;
		int size = entries.size();
		int current = Math.clamp(runtime.currentEntry, 0, size - 1);
		// in transit, the current entry is where it heads (checked above); standing, it is where it stands
		for (int offset = 1; offset < size; offset++) {
			int index = current + offset;
			if (index >= size) {
				if (!schedule.cyclic)
					return false;
				index %= size;
			}
			ScheduleEntry entry = entries.get(index);
			if (entry.instruction instanceof TerminusInstruction)
				return false; // the stop before it was the terminus, already looked at
			if (entry.instruction instanceof DestinationInstruction destination && isStop(destination)
				&& matches(destination, station))
				return true;
		}
		return false;
	}

	private static boolean matches(DestinationInstruction destination, GlobalStation station) {
		try {
			return station.name.matches(destination.getFilterForRegex());
		} catch (java.util.regex.PatternSyntaxException e) {
			return false;
		}
	}

	/** The station the train is passing through now (its current schedule entry is a waypoint), or null. */
	@Nullable
	public static GlobalStation waypoint(Train train) {
		ScheduleRuntime runtime = train.runtime;
		Schedule schedule = runtime.getSchedule();
		if (schedule == null || runtime.paused || runtime.state != ScheduleRuntime.State.IN_TRANSIT
			|| runtime.currentEntry < 0 || runtime.currentEntry >= schedule.entries.size()
			|| !(schedule.entries.get(runtime.currentEntry).instruction instanceof DestinationInstruction destination)
			|| isStop(destination))
			return null;
		return train.navigation.destination;
	}

	/**
	 * Ticks until the train runs through the waypoint it travels to, or {@link #UNKNOWN}: like an arrival, but it
	 * does not brake there.
	 */
	public static int ticksUntilPassing(Train train, GlobalStation station) {
		if (train.navigation.destination != station)
			return UNKNOWN;
		double distance = train.navigation.distanceToDestination;
		if (train.navigation.waitingForSignal != null && train.navigation.distanceToSignal < distance)
			return UNKNOWN;
		double speed = Math.abs(train.speed);
		double acceleration = Math.max(train.acceleration(), 1e-4);
		double top = Math.max(train.maxSpeed(), speed);
		int ticks = 0;
		while (distance > 0 && ticks < MAX_ESTIMATE_TICKS) {
			speed = Math.min(speed + acceleration, top);
			distance -= speed;
			ticks++;
		}
		return ticks;
	}

	/**
	 * Ticks a train needs at best for {@code distance} blocks from a standstill to a stop: speeding up to its top
	 * speed and braking in time, with nothing in the way.
	 */
	public static int idealTicks(Train train, double distance) {
		double acceleration = Math.max(train.acceleration(), 1e-4);
		double top = Math.max(train.maxSpeed(), acceleration);
		double speed = 0;
		int ticks = 0;
		while (distance > 0 && ticks < MAX_ESTIMATE_TICKS) {
			double braking = speed * speed / (2 * acceleration);
			if (distance <= braking + speed)
				speed = Math.max(speed - acceleration, acceleration);
			else
				speed = Math.min(speed + acceleration, top);
			distance -= speed;
			ticks++;
		}
		return ticks;
	}

	/** Null when the schedule marks no terminus ahead. */
	@Nullable
	private static String nextTerminus(ScheduleRuntime runtime, Schedule schedule) {
		List<ScheduleEntry> entries = schedule.entries;
		int size = entries.size();
		int current = Math.clamp(runtime.currentEntry, 0, Math.max(0, size - 1));
		boolean standing = runtime.state == ScheduleRuntime.State.POST_TRANSIT;
		for (int offset = 0; offset < size; offset++) {
			int index = current + offset;
			if (index >= size) {
				if (!schedule.cyclic)
					return null;
				index %= size;
			}
			if (!(entries.get(index).instruction instanceof TerminusInstruction))
				continue;
			// the station it marks: the nearest "travel to" before it
			for (int back = 1; back < size; back++) {
				int stationIndex = Math.floorMod(index - back, size);
				if (!(entries.get(stationIndex).instruction instanceof DestinationInstruction destination)
					|| !isStop(destination))
					continue;
				int stationOffset = offset - back;
				// behind the train (already left), or the terminus it stands in: look further
				if (stationOffset < 0 || standing && stationIndex == current)
					break;
				return filterName(destination);
			}
		}
		return null;
	}

	private static String filterName(DestinationInstruction destination) {
		return destination.getFilter().replace("*", "").trim();
	}

	/**
	 * The stop after the current schedule entry: while travelling to a station or standing in it, the one after it.
	 * Waypoints are skipped; wildcards of the station filter are dropped.
	 */
	public static String nextStation(Train train) {
		ScheduleRuntime runtime = train.runtime;
		Schedule schedule = runtime.getSchedule();
		if (schedule == null || schedule.entries.isEmpty())
			return "";
		int size = schedule.entries.size();
		for (int step = 1; step <= size; step++) {
			int index = runtime.currentEntry + step;
			if (index >= size) {
				if (!schedule.cyclic)
					return "";
				index %= size;
			}
			if (schedule.entries.get(index).instruction instanceof DestinationInstruction destination
				&& isStop(destination))
				return filterName(destination);
		}
		return "";
	}

	/** Longest look ahead when estimating an arrival (10 minutes). */
	private static final int MAX_ESTIMATE_TICKS = 20 * 600;

	/**
	 * Ticks until the train reaches the station it is travelling to, or {@link #UNKNOWN}. Worked out from where it is
	 * now, the way Create drives it: speed up to its top speed, then brake over speed² / (2 · acceleration) to stop
	 * at the station. (Create's departure-board estimate averages past trips and is updated only now and then, too
	 * coarse for "5 seconds before".) Unknown while the train will first stop at a signal.
	 */
	public static int ticksUntilArrival(Train train, GlobalStation station) {
		if (train.navigation.destination != station)
			return UNKNOWN;
		double distance = train.navigation.distanceToDestination;
		if (train.navigation.waitingForSignal != null && train.navigation.distanceToSignal < distance)
			return UNKNOWN;
		double speed = Math.abs(train.speed);
		double acceleration = Math.max(train.acceleration(), 1e-4);
		double topSpeed = Math.max(train.maxSpeed(), speed);
		int ticks = 0;
		while (distance > 0 && ticks < MAX_ESTIMATE_TICKS) {
			double braking = speed * speed / (2 * acceleration);
			if (distance <= braking + speed)
				speed = Math.max(speed - acceleration, acceleration); // keep creeping in, as the train does
			else
				speed = Math.min(speed + acceleration, topSpeed);
			distance -= speed;
			ticks++;
		}
		return ticks;
	}

	/**
	 * Ticks until a train standing in a station leaves, known only when the schedule waits for time ("wait N
	 * seconds", "at time of day"); {@link #UNKNOWN} otherwise (cargo, redstone, manual driving ...).
	 */
	public static int ticksUntilDeparture(Train train, Level level) {
		ScheduleRuntime runtime = train.runtime;
		Schedule schedule = runtime.getSchedule();
		if (schedule == null || runtime.paused || runtime.state != ScheduleRuntime.State.POST_TRANSIT
			|| runtime.currentEntry < 0 || runtime.currentEntry >= schedule.entries.size())
			return UNKNOWN;
		ScheduleEntry entry = schedule.entries.get(runtime.currentEntry);
		if (entry.conditions.isEmpty())
			return UNKNOWN;
		int soonest = Integer.MAX_VALUE;
		// the train leaves when any group is done; a group's conditions are checked one after another
		for (int group = 0; group < entry.conditions.size(); group++) {
			List<ScheduleWaitCondition> conditions = entry.conditions.get(group);
			int progress = group < runtime.conditionProgress.size() ? runtime.conditionProgress.get(group) : 0;
			CompoundTag context = group < runtime.conditionContext.size() ? runtime.conditionContext.get(group)
				: new CompoundTag();
			int ticks = 0;
			for (int i = progress; i < conditions.size(); i++) {
				int left = ticksLeft(conditions.get(i), i == progress ? context : new CompoundTag(), level, ticks);
				if (left == UNKNOWN)
					return UNKNOWN; // a group that may end any moment: the departure is not known
				ticks += left;
			}
			soonest = Math.min(soonest, ticks);
		}
		return soonest == Integer.MAX_VALUE ? UNKNOWN : soonest;
	}

	private static int ticksLeft(ScheduleWaitCondition condition, CompoundTag context, Level level, int later) {
		if (condition instanceof ScheduledDelay delay)
			return Math.max(0, delay.totalWaitTicks() - context.getInt("Time"));
		if (condition instanceof TimeOfDayCondition time)
			return ticksUntilTimeOfDay(time, level, later);
		return UNKNOWN;
	}

	/** Same arithmetic as Create's own check, {@code later} ticks from now. */
	private static int ticksUntilTimeOfDay(TimeOfDayCondition condition, Level level, int later) {
		int rotation = condition.getRotation();
		if (rotation <= 0)
			return UNKNOWN;
		CompoundTag data = condition.getData();
		int hour = data.getInt("Hour");
		int minute = data.getInt("Minute");
		int now = (int) ((level.getDayTime() + later) % rotation);
		int target = (int) (((hour + 18) % 24 * 1000 + Math.ceil(minute / 60f * 1000)) % rotation);
		return Math.floorMod(target - now, rotation);
	}

	@Nullable
	public static GlobalStation stationOf(Train train) {
		return train.navigation.destination;
	}
}
