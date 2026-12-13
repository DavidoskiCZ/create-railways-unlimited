package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.sign.SpeedSigns;
import com.davzelenec.railwaysunlimited.sign.TrainSpeedLimits;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainInfo;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint.IEdgePointListener;

/** The front and the rear of a train passing speed signs, and a stop at a station ending their limits. */
@Mixin(value = Train.class, remap = false)
public abstract class TrainSpeedSignMixin {
	@Inject(method = "frontSignalListener", at = @At("RETURN"), cancellable = true)
	private void railwaysUnlimited$frontSigns(CallbackInfoReturnable<IEdgePointListener> cir) {
		IEdgePointListener create = cir.getReturnValue();
		Train train = (Train) (Object) this;
		cir.setReturnValue((distance, passed) -> SpeedSigns.frontPassed(train, passed) ? false
			: create.test(distance, passed));
	}

	@Inject(method = "backSignalListener", at = @At("RETURN"), cancellable = true)
	private void railwaysUnlimited$rearSigns(CallbackInfoReturnable<IEdgePointListener> cir) {
		IEdgePointListener create = cir.getReturnValue();
		Train train = (Train) (Object) this;
		cir.setReturnValue((distance, passed) -> SpeedSigns.rearPassed(train, passed) ? false
			: create.test(distance, passed));
	}

	@Inject(method = "arriveAt", at = @At("HEAD"))
	private void railwaysUnlimited$stationEndsLimits(GlobalStation station, CallbackInfo ci) {
		Train train = (Train) (Object) this;
		Schedule schedule = train.runtime.getSchedule();
		int entry = train.runtime.currentEntry;
		// a waypoint the train only runs through keeps the limits
		if (schedule != null && entry >= 0 && entry < schedule.entries.size()
			&& schedule.entries.get(entry).instruction instanceof DestinationInstruction destination
			&& !TrainInfo.isStop(destination))
			return;
		TrainSpeedLimits limits = TrainSpeedLimits.get();
		if (limits != null)
			limits.stationReached(train.id);
	}
}
