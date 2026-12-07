package com.davzelenec.railwaysunlimited.compat.mixin.trackmap;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.TrackMapTrains;
import com.llamalad7.mixinextras.injector.ModifyExpressionValue;

/**
 * Create Track Map's train data as it goes to the browser (the live stream, its first message and /api/trains):
 * with our line, destination and delay of each train, see {@link TrackMapTrains}.
 */
@Mixin(targets = {
	"littlechasiu.ctm.Server$module$1$12$invokeSuspend$$inlined$respondSSE$1$1$2",
	"littlechasiu.ctm.Server$module$1$12$invokeSuspend$$inlined$respondSSE$1",
	"littlechasiu.ctm.Server$module$1$8" }, remap = false)
public abstract class TrackMapTrainDataMixin {
	@ModifyExpressionValue(method = { "emit", "invokeSuspend" }, at = @At(value = "INVOKE",
		target = "Lkotlinx/serialization/json/Json;encodeToString(Lkotlinx/serialization/SerializationStrategy;Ljava/lang/Object;)Ljava/lang/String;"))
	private String railwaysUnlimited$ours(String json) {
		return TrackMapTrains.addToTrainData(json);
	}
}
