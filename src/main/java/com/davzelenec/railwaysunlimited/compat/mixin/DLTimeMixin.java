package com.davzelenec.railwaysunlimited.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.compat.RealClockTimeSystem;

import de.mrjulsen.mcdragonlib.DragonLib;
import de.mrjulsen.mcdragonlib.util.time.DLTime;
import de.mrjulsen.mcdragonlib.util.time.ITimeSystem;
import net.minecraft.world.level.Level;

/** With the real clock on, DragonLib (and so Navigator) tells time by it. Applied only with DragonLib installed. */
@Mixin(value = DLTime.class, remap = false)
public abstract class DLTimeMixin {
	/**
	 * Day numbers stay the world's (vanilla) days while the clock is real: the day of "now" is the day F3 shows, and
	 * other times are that many real midnights away from it.
	 */
	@Inject(method = "toGameDays(Lde/mrjulsen/mcdragonlib/util/time/ITimeSystem;)D", at = @At("RETURN"),
		cancellable = true)
	private void railwaysUnlimited$vanillaDays(ITimeSystem system, CallbackInfoReturnable<Double> cir) {
		if (system != RealClockTimeSystem.INSTANCE || !RealClock.active())
			return;
		Level level = DragonLib.getPhysicalLevel();
		if (level != null)
			cir.setReturnValue(RealClock.vanillaDays(level, cir.getReturnValueD()));
	}

	@Inject(method = "defaultTimeSystem", at = @At("HEAD"), cancellable = true)
	private static void railwaysUnlimited$realClock(CallbackInfoReturnable<ITimeSystem> cir) {
		if (RealClock.active())
			cir.setReturnValue(RealClockTimeSystem.INSTANCE);
	}
}
