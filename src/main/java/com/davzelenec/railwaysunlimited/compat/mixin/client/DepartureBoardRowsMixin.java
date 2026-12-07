package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.joml.Vector3f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.compat.client.BothTimesText;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.block.blockentity.AdvancedDisplayBlockEntity;
import de.mrjulsen.crn.block.display.properties.components.ITimeDisplaySetting;
import de.mrjulsen.crn.block.properties.ETimeDisplay;
import de.mrjulsen.mcdragonlib.client.ber.BERLabel;
import de.mrjulsen.mcdragonlib.client.util.DLGraphics;
import de.mrjulsen.mcdragonlib.util.DLColor;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * Departure board table: Navigator's time columns are made for hh:mm, so seconds or "arrival – departure"
 * scrolled however wide the board was. With either on, the time column is as wide as such a time, and a late
 * train's real time goes under its scheduled one (as on the platform boards) instead of into a column of its own;
 * its row takes two lines and pushes the rows after it down, rows pushed past the last line are hidden, and the
 * row stripes move with the rows.
 */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERDepartureBoardTable", remap = false)
public abstract class DepartureBoardRowsMixin {
	private static final float LINE_HEIGHT = 5.4f, FIRST_ROW = LINE_HEIGHT + 3, TEXT_SCALE = 0.4f;
	/** Navigator's label slots in a row: time, real time, train, destination, platform, via, info. */
	private static final int TIME = 0, REAL_TIME = 1;

	@Shadow
	private int maxLines;
	@Shadow
	private BERLabel[][] lines;
	@Unique
	private float railwaysUnlimited$shift;
	@Unique
	private float[] railwaysUnlimited$rowShift = new float[0];
	@Unique
	private boolean[] railwaysUnlimited$rowLate = new boolean[0];
	@Unique
	private boolean[] railwaysUnlimited$rowHidden = new boolean[0];

	@Unique
	private static boolean railwaysUnlimited$on(AdvancedDisplayBlockEntity board) {
		if (!NavigatorDisplay.bothTimes() && !RealClock.showSeconds())
			return false;
		if (board.getXSizeScaled() <= 4) // Navigator's small board: one time column only
			return false;
		return !board.getSettingsAs(ITimeDisplaySetting.class).map(s -> s.getTimeDisplay() == ETimeDisplay.ETA)
			.orElse(false);
	}

	/** As wide as the longest time the board shows. */
	@Unique
	private static float railwaysUnlimited$timeWidth() {
		String one = RealClock.showSeconds() ? "00:00:00" : "00:00";
		String text = NavigatorDisplay.bothTimes() ? one + BothTimesText.SEPARATOR + one : one;
		return Minecraft.getInstance().font.width(text) * TEXT_SCALE + 1;
	}

	// headline: time column = the time, no room beside it for a real time
	@ModifyExpressionValue(method = "updateLayout", at = @At(value = "CONSTANT", args = "floatValue=12.0", ordinal = 0))
	private float railwaysUnlimited$headTime(float width, @Local(argsOnly = true) AdvancedDisplayBlockEntity board) {
		return railwaysUnlimited$on(board) ? Math.max(width, railwaysUnlimited$timeWidth()) : width;
	}

	@ModifyExpressionValue(method = "updateLayout", at = @At(value = "CONSTANT", args = "floatValue=12.0", ordinal = 1))
	private float railwaysUnlimited$headRealTime(float width,
		@Local(argsOnly = true) AdvancedDisplayBlockEntity board) {
		return railwaysUnlimited$on(board) ? 0 : width;
	}

	// row labels: time and real time as wide as the time (the other 12s there are scrolling speeds)
	@ModifyExpressionValue(method = "createLine", at = {
		@At(value = "CONSTANT", args = "floatValue=12.0", ordinal = 0),
		@At(value = "CONSTANT", args = "floatValue=12.0", ordinal = 2) })
	private float railwaysUnlimited$rowTime(float width, @Local(argsOnly = true) AdvancedDisplayBlockEntity board) {
		return railwaysUnlimited$on(board) ? Math.max(width, railwaysUnlimited$timeWidth()) : width;
	}

	@Inject(method = "updateContent", at = @At("TAIL"))
	private void railwaysUnlimited$rows(AdvancedDisplayBlockEntity board, BoardEntry stop, int index,
		boolean layoutUpdate, CallbackInfo ci) {
		if (index <= 0)
			railwaysUnlimited$shift = 0;
		railwaysUnlimited$fitArrays();
		if (index < 0 || index >= lines.length || lines[index] == null)
			return;
		railwaysUnlimited$rowShift[index] = 0;
		railwaysUnlimited$rowLate[index] = false;
		railwaysUnlimited$rowHidden[index] = false;
		if (!railwaysUnlimited$on(board))
			return;
		BERLabel[] row = lines[index];
		BERLabel time = row[TIME], real = row[REAL_TIME];
		boolean late = !real.text.get().getString().isEmpty();
		float y = FIRST_ROW + index * LINE_HEIGHT + railwaysUnlimited$shift;
		for (int k = 0; k < row.length; k++)
			if (row[k] != null)
				row[k].y.set(y);
		real.x.set(time.x.get());
		real.y.set(late ? y + LINE_HEIGHT : y);
		boolean hidden = y + LINE_HEIGHT * (late ? 2 : 1) > FIRST_ROW + maxLines * LINE_HEIGHT + 0.01f;
		if (hidden)
			for (BERLabel label : row)
				if (label != null)
					label.text.set(Component.empty());
		railwaysUnlimited$rowShift[index] = railwaysUnlimited$shift;
		railwaysUnlimited$rowLate[index] = late;
		railwaysUnlimited$rowHidden[index] = hidden;
		railwaysUnlimited$shift += late ? LINE_HEIGHT : 0;
	}

	@Unique
	private void railwaysUnlimited$fitArrays() {
		int n = lines == null ? 0 : lines.length;
		if (railwaysUnlimited$rowShift.length != n) {
			railwaysUnlimited$rowShift = new float[n];
			railwaysUnlimited$rowLate = new boolean[n];
			railwaysUnlimited$rowHidden = new boolean[n];
		}
	}

	/** The stripe behind every other row follows its row, two lines high for a late train. */
	@WrapOperation(method = "render", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/mcdragonlib/client/util/RenderUtils;fillColor(Lde/mrjulsen/mcdragonlib/client/util/DLGraphics;Lorg/joml/Vector3f;FFLde/mrjulsen/mcdragonlib/util/DLColor;Lnet/minecraft/core/Direction;IZ)V"))
	private void railwaysUnlimited$stripe(DLGraphics graphics, Vector3f pos, float width, float height, DLColor color,
		Direction facing, int light, boolean flag, Operation<Void> original, @Local(ordinal = 1) int i) {
		if (i >= 0 && i < railwaysUnlimited$rowShift.length) {
			if (railwaysUnlimited$rowHidden[i])
				return;
			pos = new Vector3f(pos.x, pos.y + railwaysUnlimited$rowShift[i], pos.z);
			if (railwaysUnlimited$rowLate[i])
				height *= 2;
		}
		original.call(graphics, pos, width, height, color, facing, light, flag);
	}
}
