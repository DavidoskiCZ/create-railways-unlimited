package com.davzelenec.railwaysunlimited.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.mcdragonlib.DragonLib;
import net.minecraft.world.level.Level;

/**
 * With the real clock on, DragonLib's world time (what Navigator plans with) is the world's game time instead of its
 * day time: it never jumps when players sleep or /time set is used, so timetables stay intact while day and night
 * go on as always. The other places DragonLib reads the day time: {@link DLTimeWorldTimeMixin},
 * {@link GameTimeWorldTimeMixin}.
 */
@Mixin(value = DragonLib.class, remap = false)
public abstract class DragonLibWorldTimeMixin {
	@Redirect(method = "getCurrentWorldTime", at = @At(value = "INVOKE",
		target = "Lnet/minecraft/world/level/Level;getDayTime()J", remap = true))
	private static long railwaysUnlimited$continuousTime(Level level) {
		return RealClock.worldTime(level);
	}
}
