package com.davzelenec.railwaysunlimited.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.signal.SignalBlockEntity.SignalState;
import com.simibubi.create.content.trains.signal.SignalBoundary;

/**
 * Track blocks that cross share a node, so the track behind a signal can lead over crossings round to its front, and
 * Create calls the signal invalid. Curves (and so angled tracks) only cross: Create keeps their sides apart. Here the
 * track behind the signal is followed over such crossings too, so the signal is invalid the same way.
 */
@Mixin(value = SignalBoundary.class, remap = false)
public abstract class SignalBoundaryCrossingMixin {
	/** How often the track is followed again, in ticks. */
	@Unique
	private static final int RECHECK = 40;
	@Unique
	private int railwaysUnlimited$countdown;
	@Unique
	private boolean railwaysUnlimited$loops;

	@Inject(method = "tickState", at = @At("TAIL"))
	private void railwaysUnlimited$loopOverCrossings(TrackGraph graph, CallbackInfo ci) {
		SignalBoundary self = (SignalBoundary) (Object) this;
		if (--railwaysUnlimited$countdown <= 0) {
			railwaysUnlimited$countdown = RECHECK;
			railwaysUnlimited$loops = com.davzelenec.railwaysunlimited.signal.CrossingLoops.loops(self, graph);
		}
		if (!railwaysUnlimited$loops)
			return;
		for (boolean side : new boolean[] { true, false })
			if (!self.blockEntities.get(side).isEmpty())
				self.cachedStates.set(side, SignalState.INVALID);
	}
}
