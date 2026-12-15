package com.davzelenec.railwaysunlimited.sign;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.simibubi.create.content.trains.graph.DimensionPalette;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * A spot on the track graph with speed signs, like Create's signals: up to two signs, one for each way of travel.
 * Trains meet it even where the signs' chunks are not loaded, so it keeps its own copy of each sign's rules.
 * <p>
 * A side is the way the sign's track link points ({@code front}: along the track's axis). Create keeps the location
 * of a point that can hold both sides along the axis, so a train heading to a node reads the side
 * {@link #isPrimary} gives for that node.
 */
public class SpeedSignPoint extends TrackEdgePoint {
	public static final EdgePointType<SpeedSignPoint> TYPE =
		EdgePointType.register(RailwaysUnlimited.asResource("speed_sign"), SpeedSignPoint::new);

	/** Index 1: front, 0: back. */
	private final BlockPos[] signs = new BlockPos[2];
	private final SignRules[] rules = {SignRules.DEFAULT, SignRules.DEFAULT};
	@Nullable
	private ResourceKey<Level> dimension;

	/** Loads the class, which registers the type with Create. */
	public static void init() {}

	private static int index(boolean front) {
		return front ? 1 : 0;
	}

	/** Where the sign of this side stands, or null when this side has none. */
	@Nullable
	public BlockPos signPos(boolean front) {
		return signs[index(front)];
	}

	/** The dimension of its track, once known. */
	@Nullable
	public ResourceKey<Level> dimension() {
		return dimension;
	}

	public SignRules getRules(boolean front) {
		return rules[index(front)];
	}

	public void setRules(boolean front, SignRules newRules) {
		rules[index(front)] = newRules;
	}

	/** Signs stand here for both ways. */
	public boolean bothSides() {
		return signs[0] != null && signs[1] != null;
	}

	/** Whether the sign at {@code pos} is known here on its side. */
	public boolean holds(BlockPos pos, boolean front) {
		return pos.equals(signs[index(front)]);
	}

	/** Whether a sign stands here for trains travelling towards {@code to}. */
	public boolean hasSignFacing(TrackNode to) {
		return signs[index(isPrimary(to))] != null;
	}

	/**
	 * What the sign for trains travelling towards {@code to} says now to this train (null: unknown train), or null
	 * when there is no such sign or none of its rules applies.
	 */
	@Nullable
	public SignRules.Action evaluate(TrackNode to, @Nullable SignRules.TrainContext train) {
		int side = index(isPrimary(to));
		Level level = level();
		return signs[side] == null || level == null ? null : rules[side].evaluate(level, train);
	}

	/**
	 * What the sign for trains travelling towards {@code to} says to this train in any weather and at any time (for
	 * the timetable), or null.
	 */
	@Nullable
	public SignRules.Action baseline(TrackNode to, @Nullable SignRules.TrainContext train) {
		int side = index(isPrimary(to));
		return signs[side] == null ? null : rules[side].baseline(train);
	}

	/** The rule of the sign for trains travelling towards {@code to} that applies to this train now, or null. */
	@Nullable
	public SignRules.Rule decide(TrackNode to, @Nullable SignRules.TrainContext train) {
		int side = index(isPrimary(to));
		Level level = level();
		return signs[side] == null || level == null ? null : rules[side].decide(level, train, false);
	}

	/** The world the signs stand in. */
	@Nullable
	private Level level() {
		var server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
			return null;
		Level level = dimension == null ? null : server.getLevel(dimension);
		return level != null ? level : server.overworld();
	}

	/** Signs for both ways can share the spot, and it can be shared with stations, signals and observers. */
	@Override
	public boolean canMerge() {
		return true;
	}

	@Override
	public boolean canCoexistWith(EdgePointType<?> otherType, boolean front) {
		return otherType != TYPE || signs[index(front)] == null;
	}

	@Override
	public void blockEntityAdded(BlockEntity blockEntity, boolean front) {
		signs[index(front)] = blockEntity.getBlockPos();
		if (blockEntity.getLevel() != null)
			dimension = blockEntity.getLevel().dimension();
		if (blockEntity instanceof SpeedSignBlockEntity sign)
			rules[index(front)] = sign.getRules();
	}

	@Override
	public void blockEntityRemoved(BlockPos blockEntityPos, boolean front) {
		for (int i = 0; i < 2; i++)
			if (blockEntityPos.equals(signs[i])) {
				signs[i] = null;
				rules[i] = SignRules.DEFAULT;
			}
		if (signs[0] == null && signs[1] == null)
			removeFromAllGraphs();
	}

	@Override
	public void invalidate(LevelAccessor level) {
		for (BlockPos sign : signs)
			if (sign != null)
				invalidateAt(level, sign);
	}

	@Override
	public void read(CompoundTag nbt, HolderLookup.Provider registries, boolean migration, DimensionPalette dimensions) {
		super.read(nbt, registries, migration, dimensions);
		if (migration)
			return;
		for (int i = 0; i < 2; i++) {
			signs[i] = nbt.contains("Sign" + i, Tag.TAG_LONG) ? BlockPos.of(nbt.getLong("Sign" + i)) : null;
			rules[i] = nbt.contains("Rules" + i, Tag.TAG_COMPOUND) ? SignRules.read(nbt.getCompound("Rules" + i))
				: SignRules.DEFAULT;
		}
		dimension = nbt.contains("Dimension") ? dimensions.decode(nbt.getInt("Dimension")) : null;
	}

	@Override
	public void write(CompoundTag nbt, HolderLookup.Provider registries, DimensionPalette dimensions) {
		super.write(nbt, registries, dimensions);
		for (int i = 0; i < 2; i++) {
			if (signs[i] == null)
				continue;
			nbt.putLong("Sign" + i, signs[i].asLong());
			nbt.put("Rules" + i, rules[i].write());
		}
		if (dimension != null)
			nbt.putInt("Dimension", dimensions.encode(dimension));
	}
}
