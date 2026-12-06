package com.davzelenec.railwaysunlimited.compat;

import java.util.Optional;
import java.util.UUID;

import de.mrjulsen.crn.api.core.RailwayBackendApi;
import de.mrjulsen.crn.api.core.snapshot.DelayReport;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.timing.StopTimings;
import de.mrjulsen.crn.core.train.TrackedTrain;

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
}
