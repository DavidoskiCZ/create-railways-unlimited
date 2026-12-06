package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.client.BothTimesText;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

import de.mrjulsen.crn.api.core.CallDirection;
import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.core.timing.StopTimes;

/**
 * Navigator's displays that print a stop's time as text (station boards, passenger information, the station's
 * departures in the navigator, the Travel Companion's welcome page and journey notifications): "arrival –
 * departure" instead of one time, when the player chose so. See {@link BothTimesText}. Times shown as "in N min"
 * stay single.
 */
@Mixin(targets = {
	"de.mrjulsen.crn.client.ber.variants.BERPlatformSimple",
	"de.mrjulsen.crn.client.ber.variants.BERPlatformDetailed",
	"de.mrjulsen.crn.client.ber.variants.BERPlatformInformative",
	"de.mrjulsen.crn.client.ber.variants.BERDepartureBoardTable",
	"de.mrjulsen.crn.client.ber.variants.BERPassengerInfoInformative",
	"de.mrjulsen.crn.client.gui.widgets.StationDeparturesWidget",
	"de.mrjulsen.crn.client.gui.overlay.pages.WelcomePage",
	"de.mrjulsen.crn.client.gui.overlay.RouteDetailsOverlay" }, remap = false)
public abstract class BothTimesTextMixin {
	// reading a time

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/core/timing/StopTimes;arrival()J"))
	private long railwaysUnlimited$arrival(StopTimes times, Operation<Long> original) {
		long value = original.call(times);
		return NavigatorDisplay.bothTimes() ? BothTimesText.read(times, value) : value;
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/core/timing/StopTimes;departure()J"))
	private long railwaysUnlimited$departure(StopTimes times, Operation<Long> original) {
		long value = original.call(times);
		return NavigatorDisplay.bothTimes() ? BothTimesText.read(times, value) : value;
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/api/core/snapshot/BoardEntry;scheduledTime(Lde/mrjulsen/crn/api/core/CallDirection;)J"))
	private long railwaysUnlimited$scheduled(BoardEntry entry, CallDirection direction, Operation<Long> original) {
		long value = original.call(entry, direction);
		return NavigatorDisplay.bothTimes() ? BothTimesText.read(entry, false, value) : value;
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/api/core/snapshot/BoardEntry;realtimeTime(Lde/mrjulsen/crn/api/core/CallDirection;)J"))
	private long railwaysUnlimited$real(BoardEntry entry, CallDirection direction, Operation<Long> original) {
		long value = original.call(entry, direction);
		return NavigatorDisplay.bothTimes() ? BothTimesText.read(entry, true, value) : value;
	}

	// formatting it

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/util/ModUtils;formatTime(JZ)Ljava/lang/String;"))
	private String railwaysUnlimited$formatTime(long ticks, boolean asEta, Operation<String> original) {
		if (asEta || !NavigatorDisplay.bothTimes())
			return original.call(ticks, asEta);
		return BothTimesText.format(ticks, t -> original.call(t, false));
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/gui/widgets/StationDeparturesWidget;formatTime(J)Ljava/lang/String;"))
	private String railwaysUnlimited$widgetTime(long ticks, Operation<String> original) {
		return NavigatorDisplay.bothTimes() ? BothTimesText.format(ticks, original::call) : original.call(ticks);
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/gui/overlay/pages/RouteOverviewPage;clockTime(J)Ljava/lang/String;"))
	private String railwaysUnlimited$pageTime(long ticks, Operation<String> original) {
		return NavigatorDisplay.bothTimes() ? BothTimesText.format(ticks, original::call) : original.call(ticks);
	}

	@WrapOperation(method = "*", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/gui/overlay/RouteDetailsOverlay;clockTime(J)Ljava/lang/String;"))
	private String railwaysUnlimited$overlayTime(long ticks, Operation<String> original) {
		return NavigatorDisplay.bothTimes() ? BothTimesText.format(ticks, original::call) : original.call(ticks);
	}
}
