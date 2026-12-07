package com.davzelenec.railwaysunlimited.compat;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.trigger.TerminusInstruction;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainInfo;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.schedule.Schedule;

import de.mrjulsen.crn.api.core.ref.StationRef;
import de.mrjulsen.crn.core.schedule.JourneyDisplayNames;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.schedule.TrainJourney;
import de.mrjulsen.crn.core.train.LiveTrainState;
import de.mrjulsen.crn.core.train.TrackedTrain;

/**
 * Create Railways Navigator's destination for trains whose schedule marks a terminus (our "Terminus"
 * instruction): the nearest terminus ahead instead of the schedule's last station or title. At the terminus
 * itself the train "terminates here", until the way back shows (see {@link TerminusInstruction.WayBack}).
 * Called from the Navigator mixins only, so its classes are there.
 */
public final class NavigatorTerminus {
	/**
	 * Stands for "terminates here" in a destination; clients show it in their own language (StationRef mixin).
	 * Readable as it is for anything that shows it untranslated.
	 */
	public static final String TERMINATES_HERE = "Terminates here";

	private NavigatorTerminus() {}

	@Nullable
	private static Schedule schedule(TrackedTrain tracked) {
		Train train = tracked == null ? null : tracked.getTrain();
		return train == null || train.runtime == null ? null : train.runtime.getSchedule();
	}

	public static boolean marks(Train train) {
		return train != null && train.runtime != null && TerminusInstruction.marks(train.runtime.getSchedule());
	}

	/** Where the train at {@code stop} goes: a terminus ahead, or ends at {@code stop} itself ({@code here}). */
	private record Target(@Nullable TerminusInstruction.Found terminus, boolean here) {}

	/** Null to leave it to Navigator: no terminus marks, or none ahead. */
	@Nullable
	private static Target target(TrackedTrain tracked, @Nullable JourneyStop stop) {
		Schedule schedule = schedule(tracked);
		if (stop == null || !TerminusInstruction.marks(schedule))
			return null;
		int from = stop.entryIndex();
		TerminusInstruction.Found found = TerminusInstruction.next(schedule, from, false);
		if (found == null)
			return null;
		if (found.stationEntry() != from)
			return new Target(found, false);
		if (found.mark().wayBack() != TerminusInstruction.WayBack.AFTER_ARRIVAL || !standsAt(tracked, stop))
			return new Target(null, true);
		found = TerminusInstruction.next(schedule, from, true);
		return found == null ? new Target(null, true) : new Target(found, false);
	}

	/** The destination to show for the train at {@code stop}; null to leave it to Navigator. */
	@Nullable
	public static String destination(TrackedTrain tracked, @Nullable JourneyStop stop) {
		Target target = target(tracked, stop);
		if (target == null)
			return null;
		if (target.here())
			return TERMINATES_HERE;
		TerminusInstruction.Found terminus = target.terminus();
		return tracked.getJourney().getStopAtEntry(terminus.stationEntry()).map(tracked::getDisplayStationName)
			.filter(name -> !name.isBlank()).orElseGet(() -> TrainInfo.filterName(terminus.station()));
	}

	/**
	 * The stops "via" on boards: those between {@code stop} and the terminus it heads to; none when it terminates
	 * at {@code stop}. Null to leave it to Navigator.
	 */
	@Nullable
	public static List<StationRef> stopovers(TrackedTrain tracked, JourneyStop stop) {
		Target target = target(tracked, stop);
		if (target == null)
			return null;
		List<StationRef> stopovers = new ArrayList<>();
		if (target.here())
			return stopovers;
		TrainJourney journey = tracked.getJourney();
		JourneyStop current = stop;
		for (int i = 0; i < journey.getStopCount(); i++) {
			current = journey.getNextStop(current).orElse(null);
			if (current == null || current == stop || current.entryIndex() == target.terminus().stationEntry())
				break;
			if (JourneyDisplayNames.isPublic(tracked, current))
				stopovers.add(StationRef.of(tracked.getDisplayStationName(current)));
		}
		return stopovers;
	}

	/**
	 * The stops of the trip the train is on: from the terminus it set out from (or the schedule's first stop) to
	 * the terminus it heads to, both included, in travel order. Null to leave it to Navigator.
	 */
	@Nullable
	public static List<JourneyStop> trip(TrackedTrain tracked) {
		JourneyStop current = tracked.getCurrentStop().orElse(null);
		Target target = target(tracked, current);
		if (target == null)
			return null;
		Schedule schedule = schedule(tracked);
		int end = target.here() ? current.entryIndex() : target.terminus().stationEntry();
		TrainJourney journey = tracked.getJourney();
		if (journey.getStops().isEmpty())
			return null;
		int start = -1;
		int last = -1;
		for (JourneyStop stop : journey.getStops()) {
			TerminusInstruction.Found found = TerminusInstruction.next(schedule, stop.entryIndex(), false);
			if (found == null || found.stationEntry() != stop.entryIndex())
				continue;
			if (stop.entryIndex() < end)
				start = stop.entryIndex();
			last = stop.entryIndex();
		}
		if (start < 0)
			start = schedule.cyclic && last >= 0 ? last : journey.getStops().get(0).entryIndex();
		JourneyStop first = journey.getStopAtEntry(start).orElse(null);
		if (first == null)
			return null;
		List<JourneyStop> trip = new ArrayList<>();
		trip.add(first);
		if (start == end && !schedule.cyclic)
			return trip;
		JourneyStop stop = first;
		for (int i = 0; i < journey.getStopCount(); i++) {
			stop = journey.getNextStop(stop).orElse(null);
			if (stop == null)
				return null;
			trip.add(stop);
			if (stop.entryIndex() == end)
				return trip;
		}
		return null;
	}

	/** The train's destination where it is now. */
	@Nullable
	public static String destination(TrackedTrain tracked) {
		return tracked.getCurrentStop().map(stop -> destination(tracked, stop)).orElse(null);
	}

	/** {@code stop} is a terminus the train goes on from to a depot: Navigator ends its run there. */
	public static boolean depot(TrackedTrain tracked, JourneyStop stop) {
		Schedule schedule = schedule(tracked);
		if (stop == null || !TerminusInstruction.marks(schedule))
			return false;
		TerminusInstruction.Found found = TerminusInstruction.next(schedule, stop.entryIndex(), false);
		return found != null && found.stationEntry() == stop.entryIndex()
			&& found.mark().wayBack() == TerminusInstruction.WayBack.DEPOT;
	}

	private static boolean standsAt(TrackedTrain tracked, JourneyStop stop) {
		return tracked.getLiveState() == LiveTrainState.AT_STATION
			&& tracked.getCurrentStop().map(current -> current.getOrderIndex() == stop.getOrderIndex()).orElse(false);
	}
}
