package com.davzelenec.railwaysunlimited.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mojang.blaze3d.vertex.PoseStack;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.signal.SignalRenderer;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;

import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.phys.Vec3;

/** A signal lined up with its neighbour (see AlignedTarget) shows its mark on the track at its exact point. */
@Mixin(value = SignalRenderer.class, remap = false)
public abstract class SignalRendererMixin {
	@WrapOperation(method = "renderSafe(Lcom/simibubi/create/content/trains/signal/SignalBlockEntity;FLcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;II)V",
		at = @At(value = "INVOKE",
			target = "Lcom/simibubi/create/content/trains/track/TrackTargetingBehaviour;render(Lnet/minecraft/world/level/LevelAccessor;Lnet/minecraft/core/BlockPos;Lnet/minecraft/core/Direction$AxisDirection;Lcom/simibubi/create/content/trains/track/BezierTrackPointLocation;Lcom/mojang/blaze3d/vertex/PoseStack;Lnet/minecraft/client/renderer/MultiBufferSource;IILcom/simibubi/create/content/trains/track/TrackTargetingBehaviour$RenderedTrackOverlayType;F)V"))
	private void railwaysUnlimited$atExactPoint(LevelAccessor level, BlockPos pos, AxisDirection direction,
												BezierTrackPointLocation bezier, PoseStack ms, MultiBufferSource buffer,
												int light, int overlay, RenderedTrackOverlayType type, float scale,
												Operation<Void> original, @Local(argsOnly = true) SignalBlockEntity be) {
		Vec3 shift = be.getLevel() == null ? Vec3.ZERO : AlignedTarget.shift(be.getLevel(), be.edgePoint);
		ms.pushPose();
		ms.translate(shift.x, shift.y, shift.z);
		original.call(level, pos, direction, bezier, ms, buffer, light, overlay, type, scale);
		ms.popPose();
	}
}
