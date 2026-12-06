package com.davzelenec.railwaysunlimited.compat.client;

import de.mrjulsen.crn.Constants;
import de.mrjulsen.crn.api.core.CallDirection;
import de.mrjulsen.crn.config.ModClientConfig;
import de.mrjulsen.crn.config.ModServerConfig;
import de.mrjulsen.crn.core.navigator.route.RouteCall;
import de.mrjulsen.mcdragonlib.client.util.DLGuiGraphics;
import de.mrjulsen.mcdragonlib.client.util.GuiUtils;
import de.mrjulsen.mcdragonlib.data.ETextAlignment;
import de.mrjulsen.mcdragonlib.util.DLColor;
import de.mrjulsen.mcdragonlib.util.TextUtils;
import de.mrjulsen.mcdragonlib.util.time.DLTime;
import de.mrjulsen.mcdragonlib.util.time.TimeContext;
import de.mrjulsen.mcdragonlib.util.time.VanillaTimeSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;

/** Our own drawing of times into Create Railways Navigator's screens; only called from its mixins. */
public final class NavigatorTimesDrawing {
	/** Times are drawn smaller where two lines must fit into one of Navigator's rows. */
	private static final float SMALL = 0.75f;
	private static final DLColor TEXT = DLColor.fromInt(0xFFDBDBDB);

	private NavigatorTimesDrawing() {}

	/** A time as Navigator's clock shows it. */
	public static String clock(long ticks) {
		return new DLTime(ticks, VanillaTimeSystem.INSTANCE).format(ModClientConfig.TIME_FORMAT.get().getFormat(),
			TimeContext.INGAME, DLTime.defaultTimeSystem());
	}

	/**
	 * Travel Companion row: arrival above departure, each scheduled with its real time beside it, small, where
	 * Navigator draws one time ({@code textTop}: where its single line would start).
	 */
	public static void stationRow(DLGuiGraphics graphics, Font font, int x, int textTop, RouteCall call,
		boolean missed) {
		int precision = Math.max(1, ModServerConfig.REALTIME_PRECISION_THRESHOLD.get());
		long arrival = call.scheduled().arrival(), departure = call.scheduled().departure();
		String schedArrival = clock(arrival), schedDeparture = clock(departure);
		float centre = textTop + font.lineHeight / 2f;
		int spacing = font.lineHeight;
		graphics.poseStack().pushPose();
		graphics.poseStack().translate(x, centre - spacing * SMALL, 0);
		graphics.poseStack().scale(SMALL, SMALL, 1);
		DLColor schedColor = missed ? Constants.COLOR_DELAYED : TEXT;
		ChatFormatting style = missed ? ChatFormatting.STRIKETHROUGH : ChatFormatting.RESET;
		GuiUtils.drawString(graphics, font, 0, 0, TextUtils.text(schedArrival).withStyle(style), schedColor,
			ETextAlignment.LEFT, false);
		GuiUtils.drawString(graphics, font, 0, spacing, TextUtils.text(schedDeparture).withStyle(style), schedColor,
			ETextAlignment.LEFT, false);
		if (call.hasTimes() && !missed) {
			int realX = Math.max(font.width(schedArrival), font.width(schedDeparture)) + 6;
			GuiUtils.drawString(graphics, font, realX, 0,
				TextUtils.text(clock(arrival + call.arrivalDeviation() / precision * precision)),
				color(call, CallDirection.ARRIVAL), ETextAlignment.LEFT, false);
			GuiUtils.drawString(graphics, font, realX, spacing,
				TextUtils.text(clock(departure + call.departureDeviation() / precision * precision)),
				color(call, CallDirection.DEPARTURE), ETextAlignment.LEFT, false);
		}
		graphics.poseStack().popPose();
	}

	/**
	 * Route Details: the time Navigator leaves out at the first (arrival) or last stop (departure) of a leg, drawn in
	 * its already scaled and moved space like its own times.
	 */
	public static void routePartTime(DLGuiGraphics graphics, RouteCall stop, boolean arrival, boolean withReal,
		boolean valid, int schedY, int realX, int realY) {
		Font font = graphics.defaultFont();
		long sched = arrival ? stop.scheduled().arrival() : stop.scheduled().departure();
		GuiUtils.drawString(graphics, font, 0, schedY,
			TextUtils.text(clock(sched)).withStyle(valid ? ChatFormatting.RESET : ChatFormatting.STRIKETHROUGH),
			valid ? DLColor.WHITE : Constants.COLOR_DELAYED, ETextAlignment.LEFT, false);
		if (withReal) {
			long real = arrival ? stop.realtime().arrival() : stop.realtime().departure();
			GuiUtils.drawString(graphics, font, realX, realY, TextUtils.text(clock(real)),
				color(stop, arrival ? CallDirection.ARRIVAL : CallDirection.DEPARTURE), ETextAlignment.LEFT, false);
		}
	}

	private static DLColor color(RouteCall call, CallDirection direction) {
		return call.isDelayed(direction) ? Constants.COLOR_DELAYED : Constants.COLOR_ON_TIME;
	}
}
