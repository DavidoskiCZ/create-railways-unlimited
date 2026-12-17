package com.davzelenec.railwaysunlimited.compat.mixin.trackmap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.TrackMapSigns;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/**
 * Create Track Map's signal data as it goes to the browser (the live stream, its first message and /api/signals):
 * with our speed signs, see {@link TrackMapSigns}.
 */
@Mixin(targets = {
	"littlechasiu.ctm.Server$module$1$10$invokeSuspend$$inlined$respondSSE$1$1$2",
	"littlechasiu.ctm.Server$module$1$10$invokeSuspend$$inlined$respondSSE$1",
	"littlechasiu.ctm.Server$module$1$6" }, remap = false)
public abstract class TrackMapSignalDataMixin {
	@ModifyExpressionValue(method = { "emit", "invokeSuspend" }, at = @At(value = "INVOKE",
		target = "Lkotlinx/serialization/json/Json;encodeToString(Lkotlinx/serialization/SerializationStrategy;Ljava/lang/Object;)Ljava/lang/String;"))
	private String railwaysUnlimited$signs(String json) {
		return TrackMapSigns.addToSignalData(json);
	}
}
