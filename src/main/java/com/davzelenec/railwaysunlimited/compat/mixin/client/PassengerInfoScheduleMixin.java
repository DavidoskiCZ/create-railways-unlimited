package com.davzelenec.railwaysunlimited.compat.mixin.client;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.RealClock;

import de.mrjulsen.crn.Constants;
import de.mrjulsen.crn.api.core.snapshot.StopSnapshot;
import de.mrjulsen.crn.block.blockentity.AdvancedDisplayBlockEntity;
import de.mrjulsen.crn.util.ModUtils;
import de.mrjulsen.mcdragonlib.client.ber.BERLabel;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/**
 * Passenger information "detailed with schedule", its stop list: with seconds or "arrival – departure" the
 * time is as wide as its text, and instead of a second, real time beside it the delay alone, e.g. "(+1m 30s)",
 * only when the train is late. Where the board is too narrow (two blocks), both are squeezed to leave the station
 * names room; the route line stays in front of the names.
 */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERPassengerInfoInformative", remap = false)
public abstract class PassengerInfoScheduleMixin {
	private static final int TIME = 0, REAL_TIME = 1, DESTINATION = 3;
	/** Room kept for the station names, and for Navigator's route line in front of them. */
	private static final float STATION_ROOM = 8, LINE_ART = 3;
	/** Navigator's smallest text in the list is 0.1 of the largest 0.15. */
	private static final float MIN_SQUEEZE = 0.1f / 0.15f;

	@Shadow
	private BERLabel[][] scheduleLines;
	@Shadow
	private float listDestinationLabelX;

	@Shadow
	private boolean shouldRenderNextConnections() {
		throw new AssertionError();
	}

	@Inject(method = "updateContent", at = @At("TAIL"))
	private void railwaysUnlimited$schedule(AdvancedDisplayBlockEntity board, CallbackInfo ci) {
		if (!NavigatorDisplay.bothTimes() && !RealClock.showSeconds())
			return;
		if (shouldRenderNextConnections() || scheduleLines == null)
			return;
		List<StopSnapshot> remaining = board.getRemainingStops();
		int lines = Math.min(scheduleLines.length, remaining.size());
		// natural widths first: the time, the delay (if late)
		float timeWidth = 0, delayWidth = 0;
		for (int i = 0; i < lines; i++) {
			BERLabel[] line = scheduleLines[i];
			if (line == null)
				continue;
			StopSnapshot stop = remaining.get(i >= lines - 1 ? remaining.size() - 1 : i);
			BERLabel real = line[REAL_TIME];
			if (real != null) {
				boolean departure = board.isWaitingAtStation() && i == 0;
				long late = departure ? stop.departureDeviation() : stop.arrivalDeviation();
				real.text.set(stop.isDelayed() && late > 0
					? Component.literal("(+" + ModUtils.formatDuration(late) + ")")
					: Component.empty());
				real.color.set(Constants.COLOR_DELAYED);
				if (!real.text.get().getString().isEmpty())
					delayWidth = Math.max(delayWidth, width(real));
			}
			timeWidth = Math.max(timeWidth, width(line[TIME]));
		}
		// squeezed (down to Navigator's smallest text) when the board is too narrow for them and the stations
		float left = 3, boardWidth = board.getXSizeScaled() * 16;
		float room = boardWidth - left - 3 - STATION_ROOM - LINE_ART;
		float wanted = timeWidth + (delayWidth > 0 ? delayWidth + 1 : 0);
		float squeeze = wanted > room ? Math.max(MIN_SQUEEZE, room / wanted) : 1;
		timeWidth *= squeeze;
		delayWidth *= squeeze;
		float destinationX = left + timeWidth + (delayWidth > 0 ? 1 + delayWidth : 0) + LINE_ART;
		listDestinationLabelX = destinationX;
		for (int i = 0; i < lines; i++) {
			BERLabel[] line = scheduleLines[i];
			if (line == null)
				continue;
			line[TIME].preferredWidth.set(timeWidth);
			if (line[REAL_TIME] != null) {
				line[REAL_TIME].x.set(left + timeWidth + 1);
				line[REAL_TIME].preferredWidth.set(Math.max(0.5f, delayWidth));
			}
			if (line[DESTINATION] != null) {
				line[DESTINATION].x.set(destinationX);
				line[DESTINATION].preferredWidth.set(Math.max(1, boardWidth - 3 - destinationX));
			}
		}
	}

	private static float width(BERLabel label) {
		return Math.max(0.5f, Minecraft.getInstance().font.width(label.text.get()) * label.horizontalMaxScale.get()
			+ 0.5f);
	}
}
