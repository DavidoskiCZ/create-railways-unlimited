package com.davzelenec.railwaysunlimited.track;

import javax.annotation.Nullable;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The exact point of a track-targeting block lined up by {@link TrackAlignment}, kept with its
 * {@link TrackTargetingBehaviour} (see TrackTargetingBehaviourMixin) and, between the click on the track and the
 * placing, with the item.
 */
public interface AlignedTarget {
	/** Key of the point: in the block entity's data and in the item's custom data. World coordinates. */
	String KEY = "RailwaysUnlimitedAligned";

	@Nullable
	Vec3 railwaysUnlimited$aligned();

	void railwaysUnlimited$setAligned(@Nullable Vec3 point);

	static ListTag write(Vec3 point) {
		ListTag list = new ListTag();
		list.add(DoubleTag.valueOf(point.x));
		list.add(DoubleTag.valueOf(point.y));
		list.add(DoubleTag.valueOf(point.z));
		return list;
	}

	@Nullable
	static Vec3 read(CompoundTag tag) {
		if (!tag.contains(KEY, Tag.TAG_LIST))
			return null;
		ListTag list = tag.getList(KEY, Tag.TAG_DOUBLE);
		return list.size() == 3 ? new Vec3(list.getDouble(0), list.getDouble(1), list.getDouble(2)) : null;
	}

	/** The point the item was lined up to, or null. */
	@Nullable
	static Vec3 ofItem(ItemStack stack) {
		CustomData data = stack.get(net.minecraft.core.component.DataComponents.CUSTOM_DATA);
		return data == null ? null : read(data.copyTag());
	}

	static void setOnItem(ItemStack stack, @Nullable Vec3 point) {
		if (point == null) {
			if (ofItem(stack) != null)
				CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack, tag -> tag.remove(KEY));
			return;
		}
		CustomData.update(net.minecraft.core.component.DataComponents.CUSTOM_DATA, stack,
			tag -> tag.put(KEY, write(point)));
	}

	/**
	 * How far the exact point is from where Create draws the point's marker (the middle of the targeted block, or
	 * the step of the curve): the marker is drawn moved by this. For a point not lined up on a curve, the exact point
	 * is where Create's track graph has it, (segment + 1) / 2 blocks along the curve, which Create draws up to a
	 * quarter of a block off; elsewhere it is zero when not lined up.
	 */
	static Vec3 shift(Level level, TrackTargetingBehaviour<?> target) {
		Vec3 aligned = ((AlignedTarget) target).railwaysUnlimited$aligned();
		if (aligned == null && target.getTargetBezier() == null)
			return Vec3.ZERO;
		Vec3[] points = markerAndPoint(level, target);
		if (points == null)
			return Vec3.ZERO;
		Vec3 shift = points[1].subtract(points[0]);
		return shift.lengthSqr() > 16 * 16 ? Vec3.ZERO : shift;
	}

	/** The exact point of a track link in the world (on the track, also on curves), or null without the track. */
	@Nullable
	static Vec3 point(Level level, TrackTargetingBehaviour<?> target) {
		Vec3[] points = markerAndPoint(level, target);
		if (points == null)
			return null;
		return points[1].distanceToSqr(points[0]) > 16 * 16 ? points[0] : points[1];
	}

	/** Where Create draws the marker of a track link, and its exact point; or null. */
	@Nullable
	private static Vec3[] markerAndPoint(Level level, TrackTargetingBehaviour<?> target) {
		Vec3 aligned = ((AlignedTarget) target).railwaysUnlimited$aligned();
		BlockPos pos = target.getGlobalPosition();
		BlockState state = level.getBlockState(pos);
		if (!(state.getBlock() instanceof ITrackBlock track))
			return null;
		Vec3 marker;
		BezierTrackPointLocation bezier = target.getTargetBezier();
		if (bezier != null) {
			if (!(level.getBlockEntity(pos) instanceof TrackBlockEntity tbe))
				return null;
			BezierConnection curve = tbe.getConnections().get(bezier.curveTarget());
			if (curve == null)
				return null;
			double length = Mth.floor(curve.getLength() * 2);
			marker = curve.getPosition((bezier.segment() + 1) / length);
			if (aligned == null) {
				if (curve.getLength() <= 0)
					return null;
				aligned = curve.getPosition(Mth.clamp((bezier.segment() + 1) / 2.0 / curve.getLength(), 0, 1));
			}
		} else {
			marker = Vec3.atBottomCenterOf(pos).add(0, track.getElevationAtCenter(level, pos, state), 0);
		}
		return new Vec3[] {marker, aligned == null ? marker : aligned};
	}
}
