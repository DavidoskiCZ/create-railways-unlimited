package com.davzelenec.railwaysunlimited.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.mcdragonlib.util.time.DLTime;
import net.minecraft.world.level.Level;

/** "The time now" made from a level (e.g. Navigator's phone): game time with the real clock on. */
@Mixin(value = DLTime.class, remap = false)
public abstract class DLTimeWorldTimeMixin {
	@Redirect(method = "<init>(Lnet/minecraft/world/level/Level;Lde/mrjulsen/mcdragonlib/util/time/ITimeSystem;)V",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getDayTime()J", remap = true))
	private static long railwaysUnlimited$continuousTime(Level level) {
		return RealClock.worldTime(level);
	}
}
