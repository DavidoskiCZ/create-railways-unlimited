package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;

import de.mrjulsen.crn.api.core.snapshot.BoardEntry;
import de.mrjulsen.crn.util.ModUtils;
import net.minecraft.network.chat.MutableComponent;

/**
 * The simple platform display's running text "… today approx. N minutes delayed": on the real clock in real
 * minutes and seconds, see {@link DelayTextMixin}. Its second argument is the " minutes" unit, empty when the
 * board shows time remaining (then the delay is left as it is).
 */
@Mixin(targets = "de.mrjulsen.crn.client.ber.variants.BERPlatformSimple", remap = false)
public abstract class DelayTextSimpleMixin {
	@WrapOperation(method = "buildComponent", at = @At(value = "INVOKE",
		target = "Lde/mrjulsen/crn/client/lang/CustomLanguage;translate(Ljava/lang/String;[Ljava/lang/Object;)Lnet/minecraft/network/chat/MutableComponent;"))
	private MutableComponent railwaysUnlimited$delay(String key, Object[] args, Operation<MutableComponent> original,
		@Local(argsOnly = true) BoardEntry entry) {
		if (RealClock.active() && key.endsWith(".ber.delayed2") && args.length == 2
			&& !String.valueOf(args[1]).isEmpty())
			args = new Object[] { ModUtils.formatDuration(entry.departureDeviation()), "" };
		return original.call(key, args);
	}
}
