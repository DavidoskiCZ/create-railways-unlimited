package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.mrjulsen.crn.core.train.TrackedTrain;
import net.minecraft.nbt.CompoundTag;

/**
 * Navigator does not save that a train has learned its timetable, so after loading the world it "learns" it again
 * and anchors the timetable to where the train is now: a late train suddenly runs on time. A train restored from
 * the save keeps its timetable (and its delay); one that has not learned all its legs yet still anchors once it has.
 */
@Mixin(value = TrackedTrain.class, remap = false)
public abstract class RestoredTimetableMixin {
	@Shadow
	private boolean hasArrivedOnce;

	@Unique
	private boolean railwaysUnlimited$restored;

	@Inject(method = "loadNbt", at = @At("TAIL"))
	private void railwaysUnlimited$restored(CompoundTag nbt, CallbackInfo ci) {
		railwaysUnlimited$restored = hasArrivedOnce;
	}

	@WrapOperation(method = "updateLifecycle", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/core/train/TrackedTrain;requestSoftReset()V"))
	private void railwaysUnlimited$keepTimetable(TrackedTrain train, Operation<Void> original) {
		if (!railwaysUnlimited$restored)
			original.call(train);
	}

	/** Only the first look after loading: later the train learns (and anchors) as always. */
	@Inject(method = "updateLifecycle", at = @At("TAIL"))
	private void railwaysUnlimited$settled(CallbackInfo ci) {
		railwaysUnlimited$restored = false;
	}
}
