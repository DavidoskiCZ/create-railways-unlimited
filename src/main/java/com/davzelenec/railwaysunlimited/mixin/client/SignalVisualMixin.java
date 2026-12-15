package com.davzelenec.railwaysunlimited.mixin.client;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.signal.SignalBlockEntity.OverlayState;
import com.simibubi.create.content.trains.signal.SignalVisual;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;

import dev.engine_room.flywheel.api.visualization.VisualizationContext;
import dev.engine_room.flywheel.lib.model.baked.PartialModel;
import dev.engine_room.flywheel.lib.transform.Affine;
import dev.engine_room.flywheel.lib.visual.AbstractBlockEntityVisual;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * With Flywheel (the usual case) a signal and its mark on the track are drawn by SignalVisual, not SignalRenderer: a
 * signal lined up with its neighbour (see AlignedTarget) shows its mark at its exact point here too. The mark is only
 * placed again when its look changes, so a changed shift asks for that.
 */
@Mixin(value = SignalVisual.class, remap = false)
public abstract class SignalVisualMixin extends AbstractBlockEntityVisual<SignalBlockEntity> {
	@Shadow
	private OverlayState previousOverlayState;

	@Unique
	private Vec3 railwaysUnlimited$shift = Vec3.ZERO;

	private SignalVisualMixin(VisualizationContext ctx, SignalBlockEntity blockEntity, float partialTick) {
		super(ctx, blockEntity, partialTick);
	}

	@Inject(method = "setupVisual", at = @At("HEAD"))
	private void railwaysUnlimited$checkShift(CallbackInfo ci) {
		Vec3 shift = blockEntity.getLevel() == null ? Vec3.ZERO
			: AlignedTarget.shift(blockEntity.getLevel(), blockEntity.edgePoint);
		if (!shift.equals(railwaysUnlimited$shift)) {
			railwaysUnlimited$shift = shift;
			previousOverlayState = null;
		}
	}

	@WrapOperation(method = "setupVisual", at = @At(value = "INVOKE",
		target = "Lcom/simibubi/create/content/trains/track/ITrackBlock;prepareTrackOverlay(Ldev/engine_room/flywheel/lib/transform/Affine;Lnet/minecraft/world/level/BlockGetter;Lnet/minecraft/core/BlockPos;Lnet/minecraft/world/level/block/state/BlockState;Lcom/simibubi/create/content/trains/track/BezierTrackPointLocation;Lnet/minecraft/core/Direction$AxisDirection;Lcom/simibubi/create/content/trains/track/TrackTargetingBehaviour$RenderedTrackOverlayType;)Ldev/engine_room/flywheel/lib/model/baked/PartialModel;"))
	private PartialModel railwaysUnlimited$atExactPoint(ITrackBlock track, Affine<?> affine, BlockGetter world,
														BlockPos pos, BlockState state, BezierTrackPointLocation bezier,
														AxisDirection direction, RenderedTrackOverlayType type,
														Operation<PartialModel> original) {
		Vec3 shift = railwaysUnlimited$shift;
		if (!shift.equals(Vec3.ZERO))
			affine.translate((float) shift.x, (float) shift.y, (float) shift.z);
		return original.call(track, affine, world, pos, state, bezier, direction, type);
	}
}
