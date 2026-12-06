package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.compat.NavigatorDisplay;
import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.llamalad7.mixinextras.sugar.Local;

import de.mrjulsen.mcdragonlib.client.ber.BERLabel;
import net.minecraft.client.Minecraft;

/**
 * Station boards (platform table and focus): Navigator's time column is made for hh:mm and squeezes or scrolls
 * anything longer. With seconds or "arrival – departure" the column is made as wide as its text, so the train
 * name and destination move right instead. The first two labels of each method are the time and the real time.
 */
@Mixin(targets = {
	"de.mrjulsen.crn.client.ber.variants.BERPlatformInformative",
	"de.mrjulsen.crn.client.ber.variants.BERPlatformDetailed" }, remap = false)
public abstract class BoardTimeWidthMixin {
	@Inject(method = {
		"updateTableContent(Lde/mrjulsen/crn/block/blockentity/AdvancedDisplayBlockEntity;Lde/mrjulsen/crn/api/core/snapshot/BoardEntry;I)V",
		"updateFocusContent(Lde/mrjulsen/crn/block/blockentity/AdvancedDisplayBlockEntity;Lde/mrjulsen/crn/api/core/snapshot/BoardEntry;Lde/mrjulsen/crn/api/core/CallDirection;)V",
		"updateContent(Lde/mrjulsen/crn/block/blockentity/AdvancedDisplayBlockEntity;Lde/mrjulsen/crn/api/core/snapshot/BoardEntry;I)V" },
		at = @At(value = "INVOKE", target = "Lde/mrjulsen/mcdragonlib/client/ber/BERLabel;getRenderedWidth()F", ordinal = 0))
	private void railwaysUnlimited$widenTimes(CallbackInfo ci, @Local(ordinal = 0) BERLabel time,
		@Local(ordinal = 1) BERLabel real) {
		if (!NavigatorDisplay.bothTimes() && !RealClock.showSeconds())
			return;
		fit(time);
		fit(real);
	}

	private static void fit(BERLabel label) {
		String text = label.text.get().getString();
		if (text.isBlank())
			return;
		float needed = Minecraft.getInstance().font.width(label.text.get()) * label.horizontalMaxScale.get() + 0.5f;
		if (needed > label.preferredWidth.get())
			label.preferredWidth.set(needed);
	}
}
