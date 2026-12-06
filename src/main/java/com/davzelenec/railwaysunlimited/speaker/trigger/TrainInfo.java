package com.davzelenec.railwaysunlimited.speaker.trigger;

import java.util.Collection;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.content.trains.display.GlobalTrainDisplayData;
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

	/** The train's title as set by the schedule's "Change title" instruction (what departure boards show). */
	public static String destination(Train train) {
		String title = train.runtime.currentTitle;
		return title == null ? "" : title.trim();
	}

	/**
	 * The stop after the current schedule entry: while travelling to a station or standing in it, the one after it.
	 * Wildcards of the station filter are dropped.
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
			if (schedule.entries.get(index).instruction instanceof DestinationInstruction destination)
				return destination.getFilter().replace("*", "").trim();
		}
		return "";
	}

	/** Ticks until the train reaches the station it is travelling to, or {@link #UNKNOWN}. */
	public static int ticksUntilArrival(Train train, GlobalStation station) {
		Collection<GlobalTrainDisplayData.TrainDeparturePrediction> predictions =
			GlobalTrainDisplayData.statusByDestination.get(station.name);
		int soonest = Integer.MAX_VALUE;
		// the same train may be listed again for a later visit: the nearest one is this trip
		if (predictions != null)
			for (GlobalTrainDisplayData.TrainDeparturePrediction prediction : predictions)
				if (prediction.train == train && prediction.ticks >= 0)
					soonest = Math.min(soonest, prediction.ticks);
		if (soonest != Integer.MAX_VALUE)
			return soonest;
		double speed = Math.abs(train.speed);
		if (speed < 0.01)
			return UNKNOWN;
		return (int) Math.ceil(train.navigation.distanceToDestination / speed);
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
