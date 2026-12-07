package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;

import de.mrjulsen.crn.api.core.ref.StationRef;
import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.core.schedule.JourneySection;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.train.TrackedTrain;

/**
 * The stops "via" on boards: for trains with our terminus marks, the stops up to the terminus they head to, and
 * none at all where they terminate.
 */
@Mixin(value = BoardEntry.class, remap = false)
public abstract class TerminusStopoversMixin {
	@Inject(method = "collectStopovers", at = @At("HEAD"), cancellable = true)
	private static void railwaysUnlimited$terminus(TrackedTrain train, JourneyStop stop, JourneySection section,
		CallbackInfoReturnable<List<StationRef>> cir) {
		List<StationRef> stopovers = NavigatorTerminus.stopovers(train, stop);
		if (stopovers != null)
			cir.setReturnValue(stopovers);
	}
}
