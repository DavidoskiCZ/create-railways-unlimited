package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.crn.util.ModUtils;

/**
 * On the real clock, durations in Navigator (departure in, transfer time, journey length) read in real hours,
 * minutes and seconds: "12m 30s", "02h 24m 12s". Navigator counts them in in-game minutes, which on the real
 * clock are real minutes, so anything under a minute showed as 0.
 */
@Mixin(value = ModUtils.class, remap = false)
public abstract class DurationSecondsMixin {
	@Inject(method = "formatDuration", at = @At("HEAD"), cancellable = true)
	private static void railwaysUnlimited$realDuration(long ticks, CallbackInfoReturnable<String> cir) {
		if (!RealClock.active())
			return;
		long seconds = Math.max(0, ticks) / 20;
		long h = seconds / 3600, m = seconds / 60 % 60, s = seconds % 60;
		cir.setReturnValue(h > 0 ? String.format("%02dh %02dm %02ds", h, m, s) : String.format("%dm %02ds", m, s));
	}
}
