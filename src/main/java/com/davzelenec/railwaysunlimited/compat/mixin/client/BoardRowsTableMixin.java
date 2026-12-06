package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.compat.client.BoardRows;
import com.llamalad7.mixinextras.sugar.Local;

import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.block.blockentity.AdvancedDisplayBlockEntity;
import de.mrjulsen.mcdragonlib.client.ber.BERLabel;

/** Platform display "table": its rows, see {@link BoardRows}. Rows start at index 0. */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERPlatformDetailed", remap = false)
public abstract class BoardRowsTableMixin {
	private static final float LINE_HEIGHT = 5.4f, TOP = 3;

	@Shadow
	private int maxLines;
	@Shadow
	@Final
	private BERLabel timeLabel;
	@Unique
	private float railwaysUnlimited$shift;

	@Inject(method = "updateContent", at = @At("TAIL"))
	private void railwaysUnlimited$rows(AdvancedDisplayBlockEntity blockEntity, BoardEntry stop, int index,
		CallbackInfo ci, @Local(ordinal = 0) BERLabel time, @Local(ordinal = 1) BERLabel real,
		@Local(ordinal = 2) BERLabel name, @Local(ordinal = 3) BERLabel platform,
		@Local(ordinal = 4) BERLabel destination) {
		if (index <= 0)
			railwaysUnlimited$shift = 0;
		if (!NavigatorDisplay.bothTimes() && !RealClock.showSeconds())
			return;
		railwaysUnlimited$shift = BoardRows.layout(time, real, name, platform, destination, railwaysUnlimited$shift,
			LINE_HEIGHT, TOP + maxLines * LINE_HEIGHT, blockEntity.getXSizeScaled() * 16);
	}

	/** The clock line after the last row moves down with the rows. */
	@Inject(method = "update", at = @At("TAIL"))
	private void railwaysUnlimited$clock(CallbackInfo ci) {
		if (NavigatorDisplay.bothTimes() || RealClock.showSeconds())
			timeLabel.y.set(timeLabel.y.get() + railwaysUnlimited$shift);
	}
}
