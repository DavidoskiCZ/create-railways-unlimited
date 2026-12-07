package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;

import de.mrjulsen.crn.core.schedule.JourneyDisplayNames;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.schedule.TrainJourney;
import de.mrjulsen.crn.core.train.TrackedTrain;

/**
 * Navigator's destination of a stop (boards, the train's own displays, Travel Companion): for trains with our
 * terminus marks the nearest terminus ahead, see {@link NavigatorTerminus}. A terminus a train leaves for a depot
 * ends its run for Navigator, so boards show only its arrival there.
 */
@Mixin(value = JourneyDisplayNames.class, remap = false)
public abstract class TerminusDestinationMixin {
	@Inject(method = "sectionDestination", at = @At("HEAD"), cancellable = true)
	private static void railwaysUnlimited$terminus(TrainJourney journey, JourneyStop stop, TrackedTrain train,
		CallbackInfoReturnable<String> cir) {
		String destination = NavigatorTerminus.destination(train, stop);
		if (destination != null)
			cir.setReturnValue(destination);
	}

	@Inject(method = "isPublicTerminus", at = @At("HEAD"), cancellable = true)
	private static void railwaysUnlimited$depot(TrackedTrain train, TrainJourney journey, JourneyStop stop,
		CallbackInfoReturnable<Boolean> cir) {
		if (NavigatorTerminus.depot(train, stop))
			cir.setReturnValue(true);
	}
}
