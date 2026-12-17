package com.davzelenec.railwaysunlimited.compat.mixin.trackmap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.TrackMapSigns;

/**
 * Create Track Map streams its signal data only when it differs from the last sent (it compares them with this
 * equals). The speed signs ride along with it, so a change of the signs counts as a difference: the signs reach the
 * browser at once, the same way the signals do. See {@link TrackMapSigns}.
 */
@Mixin(targets = "littlechasiu.ctm.model.SignalStatus", remap = false)
public abstract class TrackMapSignalStatusMixin {
	@Inject(method = "equals", at = @At("HEAD"), cancellable = true)
	private void railwaysUnlimited$signsChanged(Object other, CallbackInfoReturnable<Boolean> cir) {
		if (other != (Object) this && TrackMapSigns.newSignsToSend())
			cir.setReturnValue(false);
	}
}
