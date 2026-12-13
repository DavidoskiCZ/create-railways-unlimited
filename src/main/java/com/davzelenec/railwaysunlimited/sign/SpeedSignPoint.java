package com.davzelenec.railwaysunlimited.sign;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.signal.SingleBlockEntityEdgePoint;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * A speed sign's point on the track graph. Trains meet it even where the sign's chunk is not loaded, so it keeps its
 * own copy of the sign's rules. It applies to trains travelling one way, like Create's stations.
 */
public class SpeedSignPoint extends SingleBlockEntityEdgePoint {
	public static final EdgePointType<SpeedSignPoint> TYPE =
		EdgePointType.register(RailwaysUnlimited.asResource("speed_sign"), SpeedSignPoint::new);

	private SignRules rules = SignRules.DEFAULT;

	/** Loads the class, which registers the type with Create. */
	public static void init() {}

	public SignRules getRules() {
		return rules;
	}

	public void setRules(SignRules rules) {
		this.rules = rules;
	}

	/** Whether a train travelling towards {@code to} reads this sign. */
	public boolean facesTrainsTowards(TrackNode to) {
		return isPrimary(to);
	}

	/** What the sign says now to this train (null: unknown train), or null when none of its rules applies. */
	@Nullable
	public SignRules.Action evaluate(@Nullable SignRules.TrainContext train) {
		Level level = level();
		return level == null ? null : rules.evaluate(level, train);
	}

	/** The world the sign stands in. */
	@Nullable
	private Level level() {
		var server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
			return null;
		Level level = blockEntityDimension == null ? null : server.getLevel(blockEntityDimension);
		return level != null ? level : server.overworld();
	}

	@Override
	public void blockEntityAdded(BlockEntity blockEntity, boolean front) {
		super.blockEntityAdded(blockEntity, front);
		if (blockEntity instanceof SpeedSignBlockEntity sign)
			rules = sign.getRules();
	}

	/** Signs share the track with stations, signals and observers. */
	@Override
	public boolean canCoexistWith(EdgePointType<?> otherType, boolean front) {
		return otherType != TYPE;
	}

	@Override
	public void read(CompoundTag nbt, HolderLookup.Provider registries, boolean migration, DimensionPalette dimensions) {
		super.read(nbt, registries, migration, dimensions);
		rules = nbt.contains("SignRules", Tag.TAG_COMPOUND) ? SignRules.read(nbt.getCompound("SignRules"))
			: SignRules.DEFAULT;
	}

	@Override
	public void write(CompoundTag nbt, HolderLookup.Provider registries, DimensionPalette dimensions) {
		super.write(nbt, registries, dimensions);
		nbt.put("SignRules", rules.write());
	}
}
