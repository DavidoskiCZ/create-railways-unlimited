package com.davzelenec.railwaysunlimited.mixin.client;

import com.davzelenec.railwaysunlimited.client.ScriptedKeys;
import com.mojang.blaze3d.platform.InputConstants;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Keys held by a development test script count as held for anything that reads the keyboard itself. */
@Mixin(InputConstants.class)
public class ScriptedKeysMixin {
	@Inject(method = "isKeyDown", at = @At("HEAD"), cancellable = true)
	private static void railwaysUnlimited$scriptedKey(long window, int key, CallbackInfoReturnable<Boolean> cir) {
		if (!ScriptedKeys.HELD.isEmpty() && ScriptedKeys.HELD.contains(key))
			cir.setReturnValue(true);
	}
}
