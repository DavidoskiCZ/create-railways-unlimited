package com.davzelenec.railwaysunlimited.compat.mixin.client;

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

/** Platform display "focus": its rows of following trains, see {@link BoardRows}. Rows start at index 1. */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERPlatformInformative", remap = false)
public abstract class BoardRowsFocusMixin {
	private static final float LINE_HEIGHT = 5.4f, TOP = 11 + 3;

	@Shadow
	private int maxLines;
	@Unique
	private float railwaysUnlimited$shift;

	@Inject(method = "updateTableContent", at = @At("TAIL"))
	private void railwaysUnlimited$rows(AdvancedDisplayBlockEntity blockEntity, BoardEntry stop, int index,
		CallbackInfo ci, @Local(ordinal = 0) BERLabel time, @Local(ordinal = 1) BERLabel real,
		@Local(ordinal = 2) BERLabel name, @Local(ordinal = 3) BERLabel platform,
		@Local(ordinal = 4) BERLabel destination) {
		if (index <= 1)
			railwaysUnlimited$shift = 0;
		if (!NavigatorDisplay.bothTimes() && !RealClock.showSeconds())
			return;
		railwaysUnlimited$shift = BoardRows.layout(time, real, name, platform, destination, railwaysUnlimited$shift,
			LINE_HEIGHT, TOP + maxLines * LINE_HEIGHT, blockEntity.getXSizeScaled() * 16);
	}
}
