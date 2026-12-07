package com.davzelenec.railwaysunlimited.compat.mixin.navigator;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.mrjulsen.crn.core.train.TrackedTrain;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * Server option "Navigator: keep delays": at a new schedule section Navigator re-anchors the timetable of a train
 * with "Dynamic Delay" waits every few sections ("auto_reset_timings"), so a late train suddenly runs on time.
 * With the option such a train keeps its delay until its waits have made it up; a train without them still
 * re-anchors at each section (Navigator checks that apart from the setting read here).
 */
@Mixin(value = TrackedTrain.class, remap = false)
public abstract class KeepDelaysMixin {
	@WrapOperation(method = "onSectionChange", at = @At(value = "INVOKE",
		target = "Lnet/neoforged/neoforge/common/ModConfigSpec$ConfigValue;get()Ljava/lang/Object;"))
	private Object railwaysUnlimited$noAutoReset(ModConfigSpec.ConfigValue<?> value, Operation<Object> original) {
		return RUServerConfig.keepDelays() ? Integer.valueOf(0) : original.call(value);
	}
}
