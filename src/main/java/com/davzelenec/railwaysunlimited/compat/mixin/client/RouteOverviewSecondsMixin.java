package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.Constant;
import org.spongepowered.asm.mixin.injection.ModifyConstant;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.crn.client.gui.overlay.pages.RouteOverviewPage;
import net.minecraft.client.Minecraft;

/**
 * The Travel Companion's stop rows place the scheduled time, the real-time one (x 39), the route icon (74) and the
 * station (88) at fixed spots made for hh:mm. With seconds shown each time is wider: move the columns after it.
 */
@Mixin(value = RouteOverviewPage.class, remap = false)
public abstract class RouteOverviewSecondsMixin {
	@ModifyConstant(method = "renderStation", constant = @Constant(intValue = 39))
	private static int railwaysUnlimited$realtimeColumn(int x) {
		return x + extra();
	}

	@ModifyConstant(method = { "renderStation", "renderTransfer" }, constant = @Constant(intValue = 74))
	private static int railwaysUnlimited$iconColumn(int x) {
		return x + 2 * extra();
	}

	@ModifyConstant(method = { "renderStation", "renderTransfer" }, constant = @Constant(intValue = 88))
	private static int railwaysUnlimited$stationColumn(int x) {
		return x + 2 * extra();
	}

	/** How much wider a time is with seconds. */
	private static int extra() {
		return RealClock.showSeconds() ? Minecraft.getInstance().font.width(":00") : 0;
	}
}
