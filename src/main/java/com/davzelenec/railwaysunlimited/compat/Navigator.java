package com.davzelenec.railwaysunlimited.compat;

import java.util.Map;
import java.util.UUID;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;

import net.neoforged.fml.ModList;

/** Optional Create Railways Navigator: its delays and timetable times when it is installed, nothing otherwise. */
public final class Navigator {
	public static final String MOD_ID = "createrailwaysnavigator";
	private static Boolean loaded;
	private static boolean failed;

	private Navigator() {}

	public static boolean loaded() {
		if (loaded == null)
			loaded = ModList.get().isLoaded(MOD_ID);
		return loaded && !failed;
	}

	/** The train's delay in ticks by Navigator, or -1 (not installed, not followed, or its API changed). */
	public static long delay(UUID train) {
		if (!loaded())
			return -1;
		try {
			return NavigatorDelays.train(train);
		} catch (LinkageError | RuntimeException e) {
			fail(e);
			return -1;
		}
	}

	/** Expected lateness at the train's next stop at {@code station}, in ticks, or -1. */
	public static long delayAt(UUID train, String station) {
		if (!loaded())
			return -1;
		try {
			return NavigatorDelays.at(train, station);
		} catch (LinkageError | RuntimeException e) {
			fail(e);
			return -1;
		}
	}

	/**
	 * [arrival h/min/s] and [departure h/min/s] from Navigator's timetable for the train's next stop at {@code station}
	 * (its current or next stop when null); left out when Navigator is not installed or does not know them.
	 */
	public static void putTimes(Map<Variable, String> values, UUID train, String station) {
		if (!loaded())
			return;
		int[] times;
		try {
			times = NavigatorDelays.times(train, station);
		} catch (LinkageError | RuntimeException e) {
			fail(e);
			return;
		}
		if (times == null)
			return;
		values.put(Variable.ARRIVAL_HOUR, String.valueOf(times[0]));
		values.put(Variable.ARRIVAL_MINUTE, String.valueOf(times[1]));
		values.put(Variable.ARRIVAL_SECOND, String.valueOf(times[2]));
		values.put(Variable.DEPARTURE_HOUR, String.valueOf(times[3]));
		values.put(Variable.DEPARTURE_MINUTE, String.valueOf(times[4]));
		values.put(Variable.DEPARTURE_SECOND, String.valueOf(times[5]));
	}

	/**
	 * [line] and [category] from Navigator: the train line and category of the schedule section the train's next
	 * stop at {@code station} (its current or next stop when null) belongs to; left out when it names none.
	 */
	public static void putLine(Map<Variable, String> values, UUID train, String station) {
		if (!loaded())
			return;
		String[] line;
		try {
			line = NavigatorDelays.line(train, station);
		} catch (LinkageError | RuntimeException e) {
			fail(e);
			return;
		}
		if (line == null)
			return;
		if (line[0] != null && !line[0].isBlank())
			values.put(Variable.LINE, line[0]);
		if (line[1] != null && !line[1].isBlank())
			values.put(Variable.CATEGORY, line[1]);
	}

	/** Tells Navigator about our speed signs, so its travel times count with them. */
	public static void registerSpeedLimits() {
		if (!loaded())
			return;
		try {
			NavigatorSpeedLimits.register();
		} catch (LinkageError | RuntimeException e) {
			RailwaysUnlimited.LOGGER.warn("Create Railways Navigator does not take speed limits (has it changed?)", e);
		}
	}

	private static void fail(Throwable e) {
		failed = true;
		RailwaysUnlimited.LOGGER.warn("Create Railways Navigator could not be read (has it changed?); using our own delays, no timetable times", e);
	}
}
