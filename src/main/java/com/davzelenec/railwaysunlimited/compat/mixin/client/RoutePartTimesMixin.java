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
import net.minecraft.client.Minecraft;

/**
 * Route Details. Each stop's scheduled and real time stand side by side, made for hh:mm.
 * <ul>
 * <li>With seconds the times are drawn smaller and the real time moves right, past the longer scheduled one, so
 * both still fit before the station's frame.</li>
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
	/** Times with seconds are drawn this much smaller again (0.75 × 0.75 ≈ 0.56 of normal). */
	private static final float SECONDS_SCALE = 0.75f;
	/** First and last stop with both times: the two lines around where Navigator draws its single one. */
	private static final int HALF_LINE = 6;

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

	/** With seconds: smaller times, right after Navigator moved to where the times go. */
	@Inject(method = "renderData", at = @At(value = "INVOKE",
		target = "Lcom/mojang/blaze3d/vertex/PoseStack;translate(FFF)V", shift = At.Shift.AFTER))
	private void railwaysUnlimited$smaller(DLGuiGraphics graphics, int y, CallbackInfo ci) {
		if (seconds())
			graphics.poseStack().scale(SECONDS_SCALE, SECONDS_SCALE, 1);
	}

	// the real times: beside the scheduled ones, past their longer text with seconds
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 2), index = 2)
	private int railwaysUnlimited$realArrivalX(int x) {
		return realX();
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 3), index = 2)
	private int railwaysUnlimited$realDepartureX(int x) {
		return realX();
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 5), index = 2)
	private int railwaysUnlimited$realSingleX(int x) {
		return realX();
	}

	// first and last stops: Navigator's one time (departure at the first, arrival at the last) on its line
	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 4), index = 3)
	private int railwaysUnlimited$singleY(int y) {
		return y + line(shownTime());
	}

	@ModifyArg(method = "renderData", at = @At(value = "INVOKE", target = DRAW, ordinal = 5), index = 3)
	private int railwaysUnlimited$realSingleY(int y) {
		return y + line(shownTime());
	}

	/** First and last stops with both times: the one Navigator leaves out, before the space is scaled back. */
	@Inject(method = "renderData", at = @At(value = "INVOKE", target = "Lcom/mojang/blaze3d/vertex/PoseStack;popPose()V"))
	private void railwaysUnlimited$otherTime(DLGuiGraphics graphics, int y, CallbackInfo ci) {
		if (type == RoutePartEntryWidget.TrainStopType.TRANSIT || !NavigatorDisplay.bothTimes())
			return;
		int other = 1 - shownTime();
		NavigatorTimesDrawing.routePartTime(graphics, stop, other == 0, stop.hasTimes() && !part.cancelled() && valid,
			valid, line(other), realX(), line(other));
	}

	/** Which of arrival (0) and departure (1) Navigator draws at a first or last stop. */
	private int shownTime() {
		return type == RoutePartEntryWidget.TrainStopType.START ? 1 : 0;
	}

	/** Offset of a time's line from where Navigator draws its single one (0 unless both times are shown). */
	private int line(int time) {
		return NavigatorDisplay.bothTimes() ? (time == 0 ? -HALF_LINE : HALF_LINE) : 0;
	}

	private static int realX() {
		return seconds() ? Minecraft.getInstance().font.width("00:00:00") + 4 : BESIDE;
	}

	private static boolean seconds() {
		return RealClock.showSeconds();
	}
}
