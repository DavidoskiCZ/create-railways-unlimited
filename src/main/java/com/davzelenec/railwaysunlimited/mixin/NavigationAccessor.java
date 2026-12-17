package com.davzelenec.railwaysunlimited.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.simibubi.create.content.trains.entity.Navigation;
import com.simibubi.create.content.trains.graph.TrackNode;

import net.createmod.catnip.data.Couple;

/** The edges a train with a schedule is still going to take, for the light signals on its way. */
@Mixin(value = Navigation.class, remap = false)
public interface NavigationAccessor {
	@Accessor("currentPath")
	List<Couple<TrackNode>> railwaysUnlimited$currentPath();
}
