package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.sign.SpeedSigns;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.entity.TravellingPoint.IEdgePointListener;

/** The front and the rear of a train passing speed signs. */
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
}
