package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.crn.client.ber.variants.BERPassengerInfoInformative;
import de.mrjulsen.crn.client.ber.variants.BERPassengerInfoSimple;
import de.mrjulsen.mcdragonlib.util.time.ITimeSystem;

/**
 * Navigator's passenger information displays work out the day as day time / ticks per day. With the real clock the
 * day is a real one (far longer), so they would always show day 0: count vanilla days instead.
 */
@Mixin(value = { BERPassengerInfoSimple.class, BERPassengerInfoInformative.class }, remap = false)
public abstract class PassengerInfoDayMixin {
	@Redirect(method = { "update", "updateContent" }, at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/mcdragonlib/util/time/ITimeSystem;getTicksPerDay()J"))
	private long railwaysUnlimited$vanillaDay(ITimeSystem system) {
		return RealClock.active() ? 24000 : system.getTicksPerDay();
	}
}
