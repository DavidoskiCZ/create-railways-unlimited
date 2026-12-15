package com.davzelenec.railwaysunlimited.mixin;

import javax.annotation.Nullable;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.davzelenec.railwaysunlimited.track.TrackAlignment;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.graph.TrackGraphLocation;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.Vec3;

/**
 * A track-targeting block (speed sign, signal) lined up with its neighbour keeps its exact point and puts its point
 * on the graph there, see {@link TrackAlignment}.
 */
@Mixin(value = TrackTargetingBehaviour.class, remap = false)
public abstract class TrackTargetingBehaviourMixin implements AlignedTarget {
	@Unique
	@Nullable
	private Vec3 railwaysUnlimited$aligned;

	@Override
	@Nullable
	public Vec3 railwaysUnlimited$aligned() {
		return railwaysUnlimited$aligned;
	}

	@Override
	public void railwaysUnlimited$setAligned(@Nullable Vec3 point) {
		railwaysUnlimited$aligned = point;
	}

	@Inject(method = "write", at = @At("HEAD"))
	private void railwaysUnlimited$write(CompoundTag nbt, HolderLookup.Provider registries, boolean clientPacket,
										 CallbackInfo ci) {
		if (railwaysUnlimited$aligned != null)
			nbt.put(KEY, AlignedTarget.write(railwaysUnlimited$aligned));
	}

	@Inject(method = "read", at = @At("HEAD"))
	private void railwaysUnlimited$read(CompoundTag nbt, HolderLookup.Provider registries, boolean clientPacket,
										CallbackInfo ci) {
		railwaysUnlimited$aligned = AlignedTarget.read(nbt);
	}

	@Inject(method = "determineGraphLocation", at = @At("RETURN"), cancellable = true)
	private void railwaysUnlimited$moveToAligned(CallbackInfoReturnable<TrackGraphLocation> cir) {
		TrackGraphLocation loc = cir.getReturnValue();
		if (loc != null && railwaysUnlimited$aligned != null)
			cir.setReturnValue(TrackAlignment.moved(loc, railwaysUnlimited$aligned));
	}

	/** Moved or turned with a contraption or schematic: the exact point no longer fits. */
	@Inject(method = "transform", at = @At("HEAD"))
	private void railwaysUnlimited$forget(BlockEntity be, StructureTransform transform, CallbackInfo ci) {
		railwaysUnlimited$aligned = null;
	}
}
