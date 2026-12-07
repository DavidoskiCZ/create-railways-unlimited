package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.mrjulsen.crn.api.core.snapshot.TrainSnapshot;
import de.mrjulsen.crn.core.schedule.JourneyStop;
import de.mrjulsen.crn.core.train.TrackedTrain;

/**
 * The train's own destination (seen from on board, not from a platform): heading to the terminus it ends at,
 * that terminus by name rather than "terminates here".
 */
@Mixin(value = TrainSnapshot.class, remap = false)
public abstract class TerminusTrainMixin {
	@WrapOperation(method = "resolveDestination", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/core/train/TrackedTrain;getSectionDestination(Lde/mrjulsen/crn/core/schedule/JourneyStop;)Ljava/lang/String;"))
	private static String railwaysUnlimited$byName(TrackedTrain train, JourneyStop stop, Operation<String> original) {
		String destination = original.call(train, stop);
		return NavigatorTerminus.TERMINATES_HERE.equals(destination) ? train.getDisplayStationName(stop) : destination;
	}
}
