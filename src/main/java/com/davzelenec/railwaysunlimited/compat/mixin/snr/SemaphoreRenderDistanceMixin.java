package com.davzelenec.railwaysunlimited.compat.mixin.snr;

import org.spongepowered.asm.mixin.Mixin;

import com.davzelenec.railwaysunlimited.client.RenderDistance;

/** Steam 'n' Rails' semaphore arms drawn as far as the world is, not only within 64 blocks. */
@Mixin(targets = "com.railwayteam.railways.content.semaphore.SemaphoreRenderer", remap = false)
public abstract class SemaphoreRenderDistanceMixin {
	public int getViewDistance() {
		return RenderDistance.blocks();
	}
}
