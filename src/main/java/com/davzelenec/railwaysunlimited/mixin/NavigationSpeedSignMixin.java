package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.sign.SpeedSigns;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.entity.Train;

/** Trains driven by their schedule keep to speed limits and brake before lower ones. */
@Mixin(value = Navigation.class, remap = false)
public abstract class NavigationSpeedSignMixin {
	@WrapOperation(method = "tick", at = @At(value = "INVOKE",
		target = "Lcom/simibubi/create/content/trains/entity/Train;maxSpeed()F"))
	private float railwaysUnlimited$speedLimit(Train train, Operation<Float> original) {
		return SpeedSigns.topSpeed((Navigation) (Object) this, train, original.call(train));
	}
}
