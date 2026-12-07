package com.davzelenec.railwaysunlimited.compat.mixin.client;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.compat.client.BoardStatusLine;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import de.mrjulsen.crn.api.core.CallDirection;
import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.util.ModUtils;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * On the real clock, the boards' "Delay approx. N minutes" reads in real minutes and seconds ("Delay approx.
 * 1m 30s", "02h 05m 10s") like Navigator's other durations; Navigator counted whole minutes, so a short delay
 * showed as 0 minutes. Only where the board shows clock times (with "time remaining" it already shows seconds).
 */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.AbstractAdvancedDisplayRenderer", remap = false)
public interface DelayTextMixin {
	/** "Delay approx. %s": the first translation with arguments in the announcements. */
	@WrapOperation(method = "announcements", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/lang/CustomLanguage;translate(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;",
		ordinal = 0))
	private MutableComponent railwaysUnlimited$delay(String key, Object[] args, Operation<MutableComponent> original,
		@Local(argsOnly = true) BoardEntry entry, @Local(argsOnly = true) CallDirection direction,
		@Local(ordinal = 0) boolean eta) {
		if (RealClock.active() && !eta && key.endsWith(".ber.delayed"))
			args = new Object[] { ModUtils.formatDuration(entry.deviation(direction)) };
		return original.call(key, args);
	}

	/**
	 * The "minutes" after it: the duration names its own units. "Train terminates here!" without the exclamation
	 * mark: a board states it, it does not shout.
	 */
	@WrapOperation(method = "announcements", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/lang/CustomLanguage;translate(Ljava/lang/String;)Lnet/minecraft/network/chat/MutableComponent;"))
	private MutableComponent railwaysUnlimited$unit(String key, Operation<MutableComponent> original) {
		if (RealClock.active() && key.endsWith(".ber.delay_abs_suffix"))
			return Component.empty();
		MutableComponent text = original.call(key);
		if (key.endsWith(".ber.train_terminates")) {
			String plain = text.getString().strip();
			if (plain.endsWith("!"))
				return Component.literal(plain.substring(0, plain.length() - 1).stripTrailing()).withStyle(text.getStyle());
		}
		return text;
	}

	/** "Train terminates here" is left out of the departure board's info line, see DepartureBoardStatusMixin. */
	@WrapOperation(method = "announcements", at = @At(value = "INVOKE", target = "Ljava/util/List;add(Ljava/lang/Object;)Z",
		ordinal = 1))
	private boolean railwaysUnlimited$terminatesInRow(List<Object> content, Object text, Operation<Boolean> original) {
		return !BoardStatusLine.building() && original.call(content, text);
	}
}
