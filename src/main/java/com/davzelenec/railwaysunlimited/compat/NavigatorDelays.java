package com.davzelenec.railwaysunlimited.compat;

import java.util.Optional;
import java.util.UUID;

import de.mrjulsen.crn.api.core.RailwayBackendApi;
import de.mrjulsen.crn.api.core.snapshot.DelayReport;
import de.mrjulsen.crn.core.schedule.JourneySection;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.timing.StopTimings;
import de.mrjulsen.crn.core.timing.StopTimes;
import de.mrjulsen.crn.core.train.TrackedTrain;
import de.mrjulsen.crn.data.settings.TrainCategory;
import de.mrjulsen.crn.data.settings.TrainLine;
import de.mrjulsen.mcdragonlib.util.time.DLTime;
import de.mrjulsen.mcdragonlib.util.time.TimeContext;
import de.mrjulsen.mcdragonlib.util.time.VanillaTimeSystem;
import de.mrjulsen.mcdragonlib.util.time.format.TimeFormat24Hours;

/**
 * Delays as Create Railways Navigator sees them (against its timetable, with the time trains make up at stops
 * already counted in). Touches Navigator's classes: use only through {@link Navigator}, when it is installed.
 */
final class NavigatorDelays {
	private NavigatorDelays() {}

	/** The train's delay in ticks, or -1 when Navigator does not follow it. */
	static long train(UUID train) {
		if (!RailwayBackendApi.isActive())
			return -1;
		Optional<DelayReport> report = RailwayBackendApi.getDelayReport(train);
		return report.map(DelayReport::currentDelay).orElse(-1L);
	}

	/** How late the train is expected at its next stop at {@code station}, in ticks; -1 when unknown. */
	static long at(UUID train, String station) {
		if (!RailwayBackendApi.isActive())
			return -1;
		Optional<TrackedTrain> tracked = RailwayBackendApi.getTrackedTrain(train);
		if (tracked.isEmpty())
			return -1;
		TrackedTrain t = tracked.get();
		for (JourneyStop stop : t.getUpcomingStops()) {
			if (!station.equals(stop.getStationName()))
				continue;
			StopTimings timings = t.getTimings(stop);
			if (timings == null || !timings.getScheduled().isKnown())
				return -1;
			return Math.max(0, timings.getArrivalDeviation() - t.getDelayOffset());
		}
		return -1;
	}

	/**
	 * Timetable arrival and departure at the train's next stop at {@code station} (its current or next stop when
	 * null) as Navigator's clock shows them: {arrival hour, minute, second, departure hour, minute, second}; null
	 * when unknown.
	 */
	static int[] times(UUID train, String station) {
		if (!RailwayBackendApi.isActive())
			return null;
		Optional<TrackedTrain> tracked = RailwayBackendApi.getTrackedTrain(train);
		if (tracked.isEmpty())
			return null;
		TrackedTrain t = tracked.get();
		for (JourneyStop stop : t.getUpcomingStops()) {
			if (station != null && !station.equals(stop.getStationName()))
				continue;
			StopTimings timings = t.getTimings(stop);
			if (timings == null)
				return null;
			StopTimes times = timings.getPublishedScheduled(); // what Navigator's displays show as scheduled
			if (!times.isKnown())
				return null;
			int[] arrival = clock(times.arrival());
			int[] departure = clock(times.departure());
			return new int[] { arrival[0], arrival[1], arrival[2], departure[0], departure[1], departure[2] };
		}
		return null;
	}

	/**
	 * Train line and category of the schedule section of the train's next stop at {@code station} (its current or
	 * next stop when null): {line, category}, each null when the section names none; null when unknown.
	 */
	static String[] line(UUID train, String station) {
		if (!RailwayBackendApi.isActive())
			return null;
		Optional<TrackedTrain> tracked = RailwayBackendApi.getTrackedTrain(train);
		if (tracked.isEmpty())
			return null;
		for (JourneyStop stop : tracked.get().getUpcomingStops()) {
			if (station != null && !station.equals(stop.getStationName()))
				continue;
			JourneySection section = stop.getSection();
			if (section == null)
				return null;
			return new String[] { section.getTrainLine().map(TrainLine::getLineName).orElse(null),
				section.getTrainCategory().map(TrainCategory::getCategoryName).orElse(null) };
		}
		return null;
	}

	/**
	 * Hour, minute and second of a timetable time. On the real clock counted like its seconds are shown; otherwise
	 * read off Navigator's own clock text (an in-game minute has no seconds worth telling).
	 */
	private static int[] clock(long ticks) {
		if (RealClock.active()) {
			var system = DLTime.defaultTimeSystem();
			long second = RealClock.secondOfDay(
				new DLTime(ticks, VanillaTimeSystem.INSTANCE).toTicks(system) + system.getDaytimeOffset());
			return new int[] { (int) (second / 3600), (int) (second / 60 % 60), (int) (second % 60) };
		}
		String text = TimeFormat24Hours.INSTANCE.format(new DLTime(ticks, VanillaTimeSystem.INSTANCE),
			TimeContext.INGAME, DLTime.defaultTimeSystem());
		String[] parts = text.trim().split(":");
		return new int[] { Integer.parseInt(parts[0].trim()), Integer.parseInt(parts[1].trim()), 0 };
	}
}
