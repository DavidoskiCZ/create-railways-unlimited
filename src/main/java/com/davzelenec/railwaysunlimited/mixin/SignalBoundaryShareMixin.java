package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.signal.SignalBoundary;

/**
 * A speed sign can share a Create signal's spot on the track: a sign with a light signal is for the same point as
 * the signal it shows (see SharedTrackPoint).
 */
@Mixin(value = SignalBoundary.class, remap = false)
public abstract class SignalBoundaryShareMixin {
	@Inject(method = "canCoexistWith", at = @At("HEAD"), cancellable = true)
	private void railwaysUnlimited$withSpeedSigns(EdgePointType<?> otherType, boolean front,
												  CallbackInfoReturnable<Boolean> cir) {
		if (otherType == SpeedSignPoint.TYPE)
			cir.setReturnValue(true);
	}
}
