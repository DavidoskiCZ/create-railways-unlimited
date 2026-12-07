package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;

import de.mrjulsen.crn.api.core.ref.StationRef;
import de.mrjulsen.crn.api.core.snapshot.SectionSnapshot;
import de.mrjulsen.crn.api.core.snapshot.StopSnapshot;
import de.mrjulsen.crn.core.schedule.JourneyDisplayNames;
import de.mrjulsen.crn.core.schedule.JourneySection;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.train.TrackedTrain;

/**
 * The section a train works, as its own displays show it (origin, stops via, destination, the stop list of the
 * passenger information): for trains with our terminus marks only the trip it is on, from the terminus it set
 * out from to the one it heads to, see {@link NavigatorTerminus#trip}. The trip ends there: it carries no one
 * on into a next section (a whole cyclic schedule is its own next section, whose first stop was shown after the
 * terminus).
 */
@Mixin(value = SectionSnapshot.class, remap = false)
public abstract class TerminusTripMixin {
	@Inject(method = "of", at = @At("RETURN"), cancellable = true)
	private static void railwaysUnlimited$trip(TrackedTrain train, JourneySection section, JourneyStop currentStop,
		CallbackInfoReturnable<SectionSnapshot> cir) {
		SectionSnapshot original = cir.getReturnValue();
		if (original == null || currentStop == null || currentStop.getSection() != section)
			return;
		List<JourneyStop> trip = NavigatorTerminus.trip(train);
		if (trip == null)
			return;
		List<StopSnapshot> stops = new ArrayList<>(trip.size());
		int currentIndex = -1;
		boolean passedCurrent = false;
		for (JourneyStop stop : trip) {
			if (stop.getOrderIndex() == currentStop.getOrderIndex())
				passedCurrent = true;
			if (!JourneyDisplayNames.isPublic(train, stop))
				continue;
			if (passedCurrent && currentIndex < 0)
				currentIndex = stops.size();
			stops.add(StopSnapshot.of(train, stop));
		}
		if (stops.isEmpty())
			return;
		cir.setReturnValue(new SectionSnapshot(original.index(), original.entryIndex(), original.line(),
			original.category(), StationRef.of(train.getDisplayStationName(trip.get(0))),
			StationRef.of(train.getDisplayStationName(trip.get(trip.size() - 1))), stops, currentIndex,
			original.usable(), original.defaultSection(), false));
	}
}
