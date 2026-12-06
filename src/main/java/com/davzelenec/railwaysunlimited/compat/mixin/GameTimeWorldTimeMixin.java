package com.davzelenec.railwaysunlimited.compat.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.mcdragonlib.time.v1.GameTime;
import net.minecraft.world.level.Level;

/** DragonLib's newer time API: game time with the real clock on. */
@Mixin(value = GameTime.class, remap = false)
public abstract class GameTimeWorldTimeMixin {
	@Redirect(method = "of(Lnet/minecraft/world/level/Level;)Lde/mrjulsen/mcdragonlib/time/v1/GameTime;",
		at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/Level;getDayTime()J", remap = true))
	private static long railwaysUnlimited$continuousTime(Level level) {
		return RealClock.worldTime(level);
	}
}
