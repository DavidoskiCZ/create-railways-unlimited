package com.davzelenec.railwaysunlimited.compat.mixin.client;

import java.util.Arrays;
import java.util.List;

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
import de.mrjulsen.crn.block.display.properties.DepartureBoardDisplayTableSettings;
import de.mrjulsen.crn.block.display.properties.components.ITimeDisplaySetting;
import de.mrjulsen.crn.block.display.properties.components.ITrainStopTypeSetting;
import de.mrjulsen.crn.client.ber.AdvancedDisplayRenderInstance;
import de.mrjulsen.crn.client.ber.variants.AbstractAdvancedDisplayRenderer;
import de.mrjulsen.crn.block.properties.ETimeDisplay;
import de.mrjulsen.mcdragonlib.client.ber.BERGraphics;
import de.mrjulsen.mcdragonlib.client.ber.BERLabel;
import de.mrjulsen.mcdragonlib.client.util.DLGraphics;
import de.mrjulsen.mcdragonlib.util.DLColor;
import de.mrjulsen.mcdragonlib.util.TextUtils;
import net.minecraft.client.Minecraft;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;

/**
 * Departure board table: Navigator's time columns are made for hh:mm, so seconds or "arrival – departure"
 * scrolled however wide the board was. With either on, the time column is as wide as such a time, and a late
 * train's real time goes under its scheduled one (as on the platform boards) instead of into a column of its own;
 * its row takes two lines and pushes the rows after it down, rows pushed past the last line are hidden, and the
 * row stripes move with the rows. In such a row the info box uses both lines when it has more than one thing to
 * say.
 */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERDepartureBoardTable", remap = false)
public abstract class DepartureBoardRowsMixin {
	private static final float LINE_HEIGHT = 5.4f, FIRST_ROW = LINE_HEIGHT + 3, TEXT_SCALE = 0.4f;
	/** Navigator's label slots in a row: time, real time, train, destination, platform, via, info. */
	private static final int TIME = 0, REAL_TIME = 1, INFO = 6;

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
	/** A late row's second info line, or null. */
	@Unique
	private BERLabel[] railwaysUnlimited$infoBelow = new BERLabel[0];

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

	/**
	 * Each update lays out every row anew; a row's second info line from before must not outlive its train (when it
	 * leaves the board, e.g. without a schedule now, no row update clears it).
	 */
	@Inject(method = "update", at = @At("HEAD"))
	private void railwaysUnlimited$forgetRows(CallbackInfo ci) {
		Arrays.fill(railwaysUnlimited$infoBelow, null);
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
		railwaysUnlimited$infoBelow[index] = null;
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
		railwaysUnlimited$secondInfoLine(board, stop, index, row[INFO], late && !hidden, y + LINE_HEIGHT);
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
			railwaysUnlimited$infoBelow = new BERLabel[n];
		}
	}

	/**
	 * A late row has two lines: its info box shows its first announcement (e.g. "Train terminates here") on the
	 * first and the others (the delay) on the second, instead of scrolling them all in one.
	 */
	@Unique
	private void railwaysUnlimited$secondInfoLine(AdvancedDisplayBlockEntity board, BoardEntry stop, int index,
		BERLabel info, boolean twoLines, float y) {
		if (info == null || !twoLines)
			return;
		@SuppressWarnings("unchecked")
		AbstractAdvancedDisplayRenderer<DepartureBoardDisplayTableSettings> self =
			(AbstractAdvancedDisplayRenderer<DepartureBoardDisplayTableSettings>) (Object) this;
		List<Component> content = self.announcements(board, stop,
			ITrainStopTypeSetting.resolveDirection(stop, self.getDisplaySettings(board)));
		if (content.size() < 2)
			return;
		info.text.set(content.get(0));
		BERLabel below = new BERLabel();
		below.verticalScale.set(info.verticalScale.get());
		below.horizontalScale.set(info.horizontalScale.get());
		below.horizontalScrollMode.set(info.horizontalScrollMode.get());
		below.horizontalScrollingSpeed.set(info.horizontalScrollingSpeed.get());
		below.color.set(info.color.get());
		below.backgroundColor.set(info.backgroundColor.get());
		below.fullBackground.set(info.fullBackground.get());
		below.backgroundPadding.set(info.backgroundPadding.get());
		below.preferredSize.set(info.preferredSize.get());
		below.clippingArea.set(info.clippingArea.get());
		below.glowing.set(board.isGlowing());
		below.x.set(info.x.get());
		below.y.set(y);
		below.text.set(TextUtils.concat(TextUtils.text(" - "), content.subList(1, content.size())));
		railwaysUnlimited$infoBelow[index] = below;
	}

	@Inject(method = "render(Lde/mrjulsen/mcdragonlib/client/ber/BERGraphics;FLde/mrjulsen/crn/client/ber/AdvancedDisplayRenderInstance;IZ)V", at = @At("TAIL"))
	private void railwaysUnlimited$renderInfoBelow(BERGraphics<AdvancedDisplayBlockEntity> graphics, float partialTicks,
		AdvancedDisplayRenderInstance parent, int light, boolean backSide, CallbackInfo ci) {
		for (int i = 0; i < railwaysUnlimited$infoBelow.length && i < maxLines; i++) {
			BERLabel below = railwaysUnlimited$infoBelow[i];
			if (below == null)
				continue;
			graphics.poseStack().pushPose();
			graphics.poseStack().translate(0, 0, 0.05f);
			below.render(graphics);
			graphics.poseStack().popPose();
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
