package com.davzelenec.railwaysunlimited.compat.mixin.trackmap;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.compat.TrackMapTrains;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;

/** Create Track Map's own script, as its server hands out its files: with our changes, see {@link TrackMapTrains}. */
@Mixin(targets = "littlechasiu.ctm.Server$module$1$2$2$1", remap = false)
public abstract class TrackMapScriptMixin {
	@WrapOperation(method = "invokeSuspend", at = @At(value = "INVOKE",
		target = "Ljava/lang/Class;getResourceAsStream(Ljava/lang/String;)Ljava/io/InputStream;"))
	private InputStream railwaysUnlimited$script(Class<?> owner, String name, Operation<InputStream> original) {
		InputStream stream = original.call(owner, name);
		if (stream == null || !name.endsWith("/assets/js/create-track-map.js"))
			return stream;
		try (stream) {
			return new ByteArrayInputStream(TrackMapTrains.patchScript(stream.readAllBytes()));
		} catch (IOException e) {
			return original.call(owner, name);
		}
	}
}
