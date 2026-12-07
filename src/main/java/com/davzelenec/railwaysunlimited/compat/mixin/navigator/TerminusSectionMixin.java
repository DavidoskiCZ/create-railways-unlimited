package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import java.util.Optional;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;

import de.mrjulsen.crn.core.schedule.JourneySection;
import de.mrjulsen.crn.core.train.TrackedTrain;

/**
 * The destination of the section a train works (what its own destination displays show): for trains with our
 * terminus marks, where it goes from where it is now, like the stops' destinations.
 */
@Mixin(value = TrackedTrain.class, remap = false)
public abstract class TerminusSectionMixin {
	@Inject(method = "getSectionTerminus", at = @At("HEAD"), cancellable = true)
	private void railwaysUnlimited$terminus(JourneySection section, CallbackInfoReturnable<Optional<String>> cir) {
		TrackedTrain self = (TrackedTrain) (Object) this;
		String destination = NavigatorTerminus.destination(self);
		if (destination != null)
			cir.setReturnValue(Optional.of(destination));
	}
}
