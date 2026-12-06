package com.davzelenec.railwaysunlimited.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.compat.RealClockTimeSystem;

import de.mrjulsen.mcdragonlib.util.time.DLTime;
import de.mrjulsen.mcdragonlib.util.time.ITimeSystem;
import de.mrjulsen.mcdragonlib.util.time.TimeContext;
import de.mrjulsen.mcdragonlib.util.time.format.TimeFormat12Hours;
import de.mrjulsen.mcdragonlib.util.time.format.TimeFormat24Hours;

/**
 * Clock times with seconds (hh:mm:ss) when the real clock is on and the player chose so. Every time Create Railways
 * Navigator shows goes through these two formatters of DragonLib.
 */
@Mixin(value = { TimeFormat24Hours.class, TimeFormat12Hours.class }, remap = false)
public abstract class TimeFormatSecondsMixin {
	@Inject(method = "format", at = @At("HEAD"), cancellable = true)
	private void railwaysUnlimited$seconds(DLTime time, TimeContext context, ITimeSystem system,
		CallbackInfoReturnable<String> cir) {
		if (context != TimeContext.INGAME || system != RealClockTimeSystem.INSTANCE || !RealClock.showSeconds())
			return;
		long second = RealClock.secondOfDay(time.toTicks(system) + system.getDaytimeOffset());
		long h = second / 3600, m = second / 60 % 60, s = second % 60;
		if ((Object) this instanceof TimeFormat12Hours)
			cir.setReturnValue(String.format("%02d:%02d:%02d %s", h % 12 == 0 ? 12 : h % 12, m, s, h < 12 ? "AM" : "PM"));
		else
			cir.setReturnValue(String.format("%02d:%02d:%02d", h, m, s));
	}
}
