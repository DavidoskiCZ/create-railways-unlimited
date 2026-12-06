package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.crn.client.gui.widgets.routedetails.RoutePartEntryWidget;

/**
 * Route Details: the scheduled and the real time of a stop stand side by side, made for hh:mm; with seconds the real
 * one would run into the station's frame. Put them under each other instead (scaled units of the widget, 0.75).
 * The six time texts in drawing order: two-line stops (arrival and departure) scheduled arrival, scheduled
 * departure, real arrival, real departure; one-line stops (first and last) scheduled, real.
 */
@Mixin(value = RoutePartEntryWidget.class, remap = false)
public abstract class RoutePartSecondsMixin {
	private static final String DRAW = "Lde/mrjulsen/mcdragonlib/client/util/GuiUtils;drawString("
		+ "Lde/mrjulsen/mcdragonlib/client/util/DLGuiGraphics;Lnet/minecraft/client/gui/Font;II"
		+ "Lnet/minecraft/network/chat/FormattedText;Lde/mrjulsen/mcdragonlib/util/DLColor;"
		+ "Lde/mrjulsen/mcdragonlib/data/ETextAlignment;Z)V";
	/** Line spacing of the four lines of a two-line stop, fitted into its row. */
	private static final int TIGHT = 7;
	/** One-line stops: the two lines around the middle where the single one was. */
	private static final int HALF = 5;

	// x: the real times move under the scheduled ones
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 2), index = 2)
	private int railwaysUnlimited$realArrivalX(int x) {
		return on() ? 0 : x;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 3), index = 2)
	private int railwaysUnlimited$realDepartureX(int x) {
		return on() ? 0 : x;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 5), index = 2)
	private int railwaysUnlimited$realSingleX(int x) {
		return on() ? 0 : x;
	}

	// y: two-line stops get four lines: arrival, its real time, departure, its real time
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 1), index = 3)
	private int railwaysUnlimited$departureY(int y) {
		return on() ? 2 * TIGHT : y;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 2), index = 3)
	private int railwaysUnlimited$realArrivalY(int y) {
		return on() ? TIGHT : y;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 3), index = 3)
	private int railwaysUnlimited$realDepartureY(int y) {
		return on() ? 3 * TIGHT : y;
	}

	// one-line stops: scheduled above the middle, real below
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 4), index = 3)
	private int railwaysUnlimited$singleY(int y) {
		return on() ? y - HALF : y;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 5), index = 3)
	private int railwaysUnlimited$realSingleY(int y) {
		return on() ? y + HALF : y;
	}

	private static boolean on() {
		return RealClock.showSeconds();
	}
}
