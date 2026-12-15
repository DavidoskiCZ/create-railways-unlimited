package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.simibubi.create.content.trains.track.CurvedTrackSelectionPacket;
import com.simibubi.create.content.trains.track.TrackBlockEntity;

import net.minecraft.server.level.ServerPlayer;

/** A curve picked with a sign or signal the usual way: the item forgets a point it was lined up to. */
@Mixin(value = CurvedTrackSelectionPacket.class, remap = false)
public abstract class CurvedTrackSelectionAlignMixin {
	@Inject(method = "applySettings(Lnet/minecraft/server/level/ServerPlayer;Lcom/simibubi/create/content/trains/track/TrackBlockEntity;)V",
		at = @At("HEAD"))
	private void railwaysUnlimited$forgetAligned(ServerPlayer player, TrackBlockEntity be, CallbackInfo ci) {
		AlignedTarget.setOnItem(player.getMainHandItem(), null);
	}
}
