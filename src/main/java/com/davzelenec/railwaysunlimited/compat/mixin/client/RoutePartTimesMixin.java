package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyArg;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.compat.client.NavigatorTimesDrawing;

import de.mrjulsen.crn.client.gui.widgets.routedetails.RoutePartEntryWidget;
import de.mrjulsen.crn.core.navigator.route.RouteCall;
import de.mrjulsen.crn.core.navigator.route.RouteLeg;
import de.mrjulsen.mcdragonlib.client.util.DLGuiGraphics;

/**
 * Route Details. Each stop's scheduled and real time stand side by side, made for hh:mm.
 * <ul>
 * <li>With seconds they would run into the station's frame: the real time goes under the scheduled one.</li>
 * <li>With "arrival and departure" the first stop of a leg gets its arrival too and the last its departure, laid
 * out like a stop in between (arrival above departure).</li>
 * </ul>
 * Units are the widget's scaled ones (0.75). The six time texts in drawing order: stops in between scheduled
 * arrival, scheduled departure, real arrival, real departure; first and last stops scheduled, real.
 */
@Mixin(value = RoutePartEntryWidget.class, remap = false)
public abstract class RoutePartTimesMixin {
	private static final String DRAW = "Lde/mrjulsen/mcdragonlib/client/util/GuiUtils;drawString("
		+ "Lde/mrjulsen/mcdragonlib/client/util/DLGuiGraphics;Lnet/minecraft/client/gui/Font;II"
		+ "Lnet/minecraft/network/chat/FormattedText;Lde/mrjulsen/mcdragonlib/util/DLColor;"
		+ "Lde/mrjulsen/mcdragonlib/data/ETextAlignment;Z)V";
	/** Where Navigator puts a real time beside the scheduled one. */
	private static final int BESIDE = 30;
	/** Line spacing of four lines fitted into a row. */
	private static final int TIGHT = 7;

	@Shadow
	@Final
	private RouteLeg part;
	@Shadow
	@Final
	private RouteCall stop;
	@Shadow
	@Final
	private RoutePartEntryWidget.TrainStopType type;
	@Shadow
	private boolean valid;

	// stops in between: with seconds four lines, arrival, its real time, departure, its real time
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 1), index = 3)
	private int railwaysUnlimited$departureY(int y) {
		return seconds() ? 2 * TIGHT : y;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 2), index = 2)
	private int railwaysUnlimited$realArrivalX(int x) {
		return seconds() ? 0 : x;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 2), index = 3)
	private int railwaysUnlimited$realArrivalY(int y) {
		return seconds() ? TIGHT : y;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 3), index = 2)
	private int railwaysUnlimited$realDepartureX(int x) {
		return seconds() ? 0 : x;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 3), index = 3)
	private int railwaysUnlimited$realDepartureY(int y) {
		return seconds() ? 3 * TIGHT : y;
	}

	// first and last stops: Navigator's one time (departure at the first, arrival at the last)
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 4), index = 3)
	private int railwaysUnlimited$singleY(int y) {
		return y + line(scheduledLine(shownTime()));
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 5), index = 2)
	private int railwaysUnlimited$realSingleX(int x) {
		return seconds() ? 0 : x;
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 5), index = 3)
	private int railwaysUnlimited$realSingleY(int y) {
		return y + line(realLine(shownTime()));
	}

	/** First and last stops with both times: the one Navigator leaves out, before the space is scaled back. */
	@Inject(method = "renderData", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void railwaysUnlimited$otherTime(DLGuiGraphics graphics, int y, CallbackInfo ci) {
		if (type == RoutePartEntryWidget.TrainStopType.TRANSIT || !NavigatorDisplay.bothTimes())
			return;
		int other = 1 - shownTime();
		NavigatorTimesDrawing.routePartTime(graphics, stop, other == 0, stop.hasTimes() && !part.cancelled() && valid,
			valid, line(scheduledLine(other)), seconds() ? 0 : BESIDE, line(realLine(other)));
	}

	/** Lines of a first or last stop: times (1 or 2) × lines per time (scheduled and real under each other with seconds). */
	private int lines() {
		return (NavigatorDisplay.bothTimes() ? 2 : 1) * (seconds() ? 2 : 1);
	}

	/** Which of arrival (0) and departure (1) Navigator draws: its line when both are shown. */
	private int shownTime() {
		return NavigatorDisplay.bothTimes() && type == RoutePartEntryWidget.TrainStopType.START ? 1 : 0;
	}

	private int scheduledLine(int time) {
		return NavigatorDisplay.bothTimes() ? time * (seconds() ? 2 : 1) : 0;
	}

	private int realLine(int time) {
		return scheduledLine(time) + (seconds() ? 1 : 0);
	}

	/** Offset of a line from where Navigator draws its single one. */
	private int line(int index) {
		return switch (lines()) {
			case 1 -> 0;
			case 2 -> (index == 0 ? -1 : 1) * (seconds() ? 5 : 6);
			default -> -10 + index * TIGHT;
		};
	}

	private static boolean seconds() {
		return RealClock.showSeconds();
	}
}
