package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.client.NavigatorTimesDrawing;
import com.llamalad7.mixinextras.injector.v2.WrapWithCondition;

import de.mrjulsen.crn.client.gui.overlay.pages.RouteOverviewPage;
import de.mrjulsen.crn.core.navigator.route.RouteCall;
import de.mrjulsen.mcdragonlib.client.util.DLGuiGraphics;
import de.mrjulsen.mcdragonlib.data.ETextAlignment;
import de.mrjulsen.mcdragonlib.util.DLColor;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.FormattedText;

/**
 * Travel Companion (and its welcome and transfer pages): a stop shows its arrival above its departure instead of
 * one of them, when the player chose so. Navigator's two time texts are left out and ours drawn instead.
 */
@Mixin(value = RouteOverviewPage.class, remap = false)
public abstract class RouteOverviewBothTimesMixin {
	private static final String DRAW = "Lde/mrjulsen/mcdragonlib/client/util/GuiUtils;drawString("
		+ "Lde/mrjulsen/mcdragonlib/client/util/DLGuiGraphics;Lnet/minecraft/client/gui/Font;II"
		+ "Lnet/minecraft/network/chat/FormattedText;Lde/mrjulsen/mcdragonlib/util/DLColor;"
		+ "Lde/mrjulsen/mcdragonlib/data/ETextAlignment;Z)V";

	@WrapWithCondition(method = "renderStation", at = @At(value = "INVOKE", target = DRAW, ordinal = 0))
	private static boolean railwaysUnlimited$scheduled(DLGuiGraphics graphics, Font font, int x, int y,
		FormattedText text, DLColor color, ETextAlignment alignment, boolean shadow) {
		return !NavigatorDisplay.bothTimes();
	}

	@WrapWithCondition(method = "renderStation", at = @At(value = "INVOKE", target = DRAW, ordinal = 1))
	private static boolean railwaysUnlimited$real(DLGuiGraphics graphics, Font font, int x, int y,
		FormattedText text, DLColor color, ETextAlignment alignment, boolean shadow) {
		return !NavigatorDisplay.bothTimes();
	}

	@Inject(method = "renderStation", at = @At("TAIL"))
	private static void railwaysUnlimited$bothTimes(DLGuiGraphics graphics, int y, int width, Font font,
		RouteCall call, RouteOverviewPage.RoutePathIcons icon, boolean boarding, boolean isMissed,
		CallbackInfo ci) {
		if (NavigatorDisplay.bothTimes())
			NavigatorTimesDrawing.stationRow(graphics, font, 7,
				y + RouteOverviewPage.ENTRY_HEIGHT - 2 - font.lineHeight / 2, call, isMissed);
	}
}
