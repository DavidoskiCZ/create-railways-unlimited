package com.davzelenec.railwaysunlimited.compat.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.compat.NavigatorTerminus;

import de.mrjulsen.crn.api.core.ref.StationRef;
import net.minecraft.network.chat.Component;

/** A destination that says the train terminates here reads in the player's language. */
@Mixin(value = StationRef.class, remap = false)
public abstract class TerminatesHereMixin {
	@Inject(method = "displayName", at = @At("RETURN"), cancellable = true)
	private void railwaysUnlimited$translate(CallbackInfoReturnable<String> cir) {
		if (NavigatorTerminus.TERMINATES_HERE.equals(cir.getReturnValue()))
			cir.setReturnValue(Component.translatable("railways_unlimited.navigator.terminates_here").getString());
	}
}
