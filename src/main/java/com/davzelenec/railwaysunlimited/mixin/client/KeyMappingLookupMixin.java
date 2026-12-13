package com.davzelenec.railwaysunlimited.mixin.client;

import java.util.ArrayList;
import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.client.RailwaysUnlimitedClient;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.neoforged.neoforge.client.settings.KeyMappingLookup;

/**
 * While the parallel track key counts (holding track, aiming at track), a press of its key goes to it alone, so a
 * binding of another mod on the same key does not fire as well. Elsewhere the key is not active and the lookup does
 * not list it, so the other bindings work as usual. Releases go to all, so nothing pressed before stays held.
 */
@Mixin(value = KeyMappingLookup.class, remap = false)
public abstract class KeyMappingLookupMixin {
	@Inject(method = "getAll(Lcom/mojang/blaze3d/platform/InputConstants$Key;Z)Ljava/util/List;", at = @At("RETURN"),
		cancellable = true)
	private void railwaysUnlimited$parallelKeyAlone(InputConstants.Key key, boolean releasing,
													CallbackInfoReturnable<List<KeyMapping>> cir) {
		if (releasing)
			return;
		List<KeyMapping> found = cir.getReturnValue();
		if (found.size() > 1 && found.contains(RailwaysUnlimitedClient.PARALLEL_TRACK))
			cir.setReturnValue(new ArrayList<>(List.of(RailwaysUnlimitedClient.PARALLEL_TRACK)));
	}
}
