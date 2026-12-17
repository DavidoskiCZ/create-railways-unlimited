package com.davzelenec.railwaysunlimited.signal;

import java.util.Objects;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.simibubi.create.AllDataComponents;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackEdge;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.signal.SignalBoundary;
import com.simibubi.create.content.trains.signal.TrackEdgePoint;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;

import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction.AxisDirection;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * A speed sign and a light signal together (on one post, or hanging under each other) are for the same point on the
 * track: the sign takes the point of the Create signal the light signal shows, as if it had been linked there.
 */
public final class SharedTrackPoint {
	private SharedTrackPoint() {}

	/** The track link of the Create signal at {@code pos}, or null. */
	@Nullable
	public static TrackTargetingBehaviour<?> ofSignal(Level level, @Nullable BlockPos pos) {
		return pos != null && level.getBlockEntity(pos) instanceof SignalBlockEntity signal ? signal.edgePoint : null;
	}

	/** A speed sign item picks the point of a track link, as if that track had been clicked with it. */
	public static void pickWithItem(TrackTargetingBehaviour<?> from, ItemStack stack) {
		stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_POS, from.getGlobalPosition());
		stack.set(AllDataComponents.TRACK_TARGETING_ITEM_SELECTED_DIRECTION,
			from.getTargetDirection() == AxisDirection.POSITIVE);
		BezierTrackPointLocation bezier = from.getTargetBezier();
		if (bezier != null)
			stack.set(AllDataComponents.TRACK_TARGETING_ITEM_BEZIER, bezier);
		else
			stack.remove(AllDataComponents.TRACK_TARGETING_ITEM_BEZIER);
		AlignedTarget.setOnItem(stack, ((AlignedTarget) from).railwaysUnlimited$aligned());
	}

	/** The data of a track link at the point of {@code from}, for a block at {@code pos} (a new point id). */
	public static CompoundTag linkData(TrackTargetingBehaviour<?> from, BlockPos pos) {
		CompoundTag tag = new CompoundTag();
		tag.putUUID("Id", UUID.randomUUID());
		tag.put("TargetTrack", NbtUtils.writeBlockPos(from.getGlobalPosition().subtract(pos)));
		tag.putBoolean("TargetDirection", from.getTargetDirection() == AxisDirection.POSITIVE);
		BezierTrackPointLocation bezier = from.getTargetBezier();
		if (bezier != null) {
			CompoundTag bezierTag = new CompoundTag();
			bezierTag.putInt("Segment", bezier.segment());
			bezierTag.put("Key", NbtUtils.writeBlockPos(bezier.curveTarget().subtract(pos)));
			tag.put("Bezier", bezierTag);
		}
		Vec3 aligned = ((AlignedTarget) from).railwaysUnlimited$aligned();
		if (aligned != null)
			tag.put(AlignedTarget.KEY, AlignedTarget.write(aligned));
		return tag;
	}

	/** Whether two track links are for the same point, the same way. */
	/** Whether a Create signal is at the very point of the track where {@code point} is (either way). */
	public static boolean signalAt(TrackEdgePoint point) {
		if (point.edgeLocation == null)
			return false;
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values()) {
			if (graph.getPoint(point.getType(), point.getId()) != point)
				continue;
			TrackNode first = graph.locateNode(point.edgeLocation.getFirst());
			TrackNode second = graph.locateNode(point.edgeLocation.getSecond());
			TrackEdge edge = first == null || second == null ? null : graph.getConnection(Couple.create(first, second));
			if (edge == null)
				return false;
			double at = point.getLocationOn(edge);
			for (SignalBoundary signal : graph.getPoints(EdgePointType.SIGNAL)) {
				if (signal.edgeLocation == null || !(signal.edgeLocation.equals(point.edgeLocation)
					|| signal.edgeLocation.equals(point.edgeLocation.swap())))
					continue;
				if (Math.abs(signal.getLocationOn(edge) - at) < 1 / 64d)
					return true;
			}
			return false;
		}
		return false;
	}

	public static boolean samePoint(TrackTargetingBehaviour<?> a, TrackTargetingBehaviour<?> b) {
		return a.getGlobalPosition().equals(b.getGlobalPosition()) && a.getTargetDirection() == b.getTargetDirection()
			&& Objects.equals(a.getTargetBezier(), b.getTargetBezier())
			&& Objects.equals(((AlignedTarget) a).railwaysUnlimited$aligned(),
			((AlignedTarget) b).railwaysUnlimited$aligned());
	}

	/**
	 * Links a placed speed sign to the point of the Create signal at {@code signalPos} instead of its own (its boards
	 * on a post turned to the track there). @return whether it was linked elsewhere before
	 */
	public static boolean linkSign(SpeedSignBlockEntity sign, @Nullable BlockPos signalPos) {
		Level level = sign.getLevel();
		if (level == null || level.isClientSide)
			return false;
		TrackTargetingBehaviour<?> from = ofSignal(level, signalPos);
		TrackTargetingBehaviour<SpeedSignPoint> link = sign.edgePoint;
		if (from == null || samePoint(from, link))
			return false;
		SpeedSignPoint old = link.getEdgePoint();
		if (old != null)
			old.blockEntityRemoved(sign.getBlockPos(), link.getTargetDirection() == AxisDirection.POSITIVE);
		CompoundTag tag = new CompoundTag();
		link.write(tag, level.registryAccess(), false);
		for (String key : new String[] {"Bezier", "PrevAxis", "RotatedAxis", "Migrate", AlignedTarget.KEY})
			tag.remove(key);
		tag.merge(linkData(from, sign.getBlockPos()));
		link.read(tag, level.registryAccess(), false);
		link.invalidateEdgePoint(null);
		Create.RAILWAYS.markTracksDirty();
		if (!sign.getBlockState().getValue(SpeedSignBlock.WALL)) {
			Float yaw = LightSignalBlock.trackYaw(level, from);
			if (yaw != null)
				sign.setYaw(yaw);
		}
		sign.notifyUpdate();
		return true;
	}
}
