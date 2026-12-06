package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.client.BothTimesText;

import de.mrjulsen.crn.client.gui.widgets.StationDeparturesWidget;
import net.minecraft.client.Minecraft;

/** The station's departures in the navigator: the real times move right, past the longer "arrival – departure". */
@Mixin(value = StationDeparturesWidget.class, remap = false)
public abstract class StationDeparturesBothTimesMixin {
	@ModifyArg(method = "renderMainLayer", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/mcdragonlib/client/util/GuiUtils;drawString(Lde/mrjulsen/mcdragonlib/client/util/DLGuiGraphics;"
			+ "Lnet/minecraft/client/gui/Font;IILjava/lang/String;Lde/mrjulsen/mcdragonlib/util/DLColor;"
			+ "Lde/mrjulsen/mcdragonlib/data/ETextAlignment;Z)V", ordinal = 1), index = 2)
	private int railwaysUnlimited$realX(int x) {
		if (!NavigatorDisplay.bothTimes())
			return x;
		// the scheduled text starts at (int) (30 * 0.75)
		return Math.max(x, 22 + Minecraft.getInstance().font.width(BothTimesText.lastText()) + 6);
	}
}
