package com.davzelenec.railwaysunlimited.sign;

import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.api.contraption.transformable.TransformableBlockEntity;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockEntity;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A speed sign: linked to a point on the track like Create's signals, holding the rules it shows and tells trains. */
public class SpeedSignBlockEntity extends SmartBlockEntity implements TransformableBlockEntity {
	public TrackTargetingBehaviour<SpeedSignPoint> edgePoint;
	private SignRules rules = SignRules.DEFAULT;
	/** Which way the boards of a sign on a post face (degrees, like an entity's yaw); NaN: by its facing. */
	private float yaw = Float.NaN;
	/** Another sign shares the spot on the track for the other way: the track shows a two-way mark. */
	private boolean shared;

	public SpeedSignBlockEntity(BlockEntityType<?> type, BlockPos pos, BlockState state) {
		super(type, pos, state);
	}

	public SpeedSignBlockEntity(BlockPos pos, BlockState state) {
		this(RUBlocks.SPEED_SIGN_BLOCK_ENTITY.get(), pos, state);
	}

	@Override
	public void addBehaviours(List<BlockEntityBehaviour> behaviours) {
		behaviours.add(edgePoint = new TrackTargetingBehaviour<>(this, SpeedSignPoint.TYPE));
	}

	/** The side of its spot on the track this sign is: the way its track link points. */
	private boolean front() {
		return edgePoint.getTargetDirection() == Direction.AxisDirection.POSITIVE;
	}

	public boolean isShared() {
		return shared;
	}

	public SignRules getRules() {
		return rules;
	}

	/** New rules from the editor: shown at once and passed on to the track graph, where trains read them. */
	public void setRules(SignRules rules) {
		this.rules = rules;
		SpeedSignPoint point = edgePoint.getEdgePoint();
		if (point != null && level != null && !level.isClientSide) {
			point.setRules(front(), rules);
			Create.RAILWAYS.markTracksDirty();
		}
		notifyUpdate();
	}

	/** The yaw the boards face: across the track towards the trains it is for, or by the block's facing. */
	public float boardYaw() {
		BlockState state = getBlockState();
		if (!Float.isNaN(yaw) && state.getBlock() instanceof SpeedSignBlock && !state.getValue(SpeedSignBlock.WALL))
			return yaw;
		return state.hasProperty(SpeedSignBlock.FACING) ? state.getValue(SpeedSignBlock.FACING).toYRot() : 0;
	}

	public void setYaw(float yaw) {
		this.yaw = Mth.wrapDegrees(yaw);
		notifyUpdate();
	}

	/**
	 * The yaw facing the trains the sign is for, at the exact angle of the track at its point (also on curves), or
	 * null when the track is not there.
	 */
	@Nullable
	public Float trackYaw() {
		if (level == null)
			return null;
		BlockPos trackPos = edgePoint.getGlobalPosition();
		BlockState trackState = level.getBlockState(trackPos);
		if (!(trackState.getBlock() instanceof ITrackBlock track))
			return null;
		Vec3 travel;
		BezierTrackPointLocation bezier = edgePoint.getTargetBezier();
		if (bezier != null) {
			if (!(level.getBlockEntity(trackPos) instanceof TrackBlockEntity trackBE))
				return null;
			BezierConnection curve = trackBE.getConnections().get(bezier.curveTarget());
			if (curve == null)
				return null;
			// the same point of the curve Create marks
			double length = Mth.floor(curve.getLength() * 2);
			int segment = bezier.segment() + 1;
			travel = curve.getPosition((segment + 1) / length).subtract(curve.getPosition((segment - 1) / length))
				.scale(edgePoint.getTargetDirection().getStep());
		} else {
			List<Vec3> axes = track.getTrackAxes(level, trackPos, trackState);
			if (axes.isEmpty())
				return null;
			travel = axes.get(0).scale(edgePoint.getTargetDirection().getStep());
		}
		// facing the way the track link's arrow points
		double x = travel.x, z = travel.z;
		if (x * x + z * z < 1e-8)
			return null;
		return (float) Math.toDegrees(Math.atan2(-x, z));
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null || level.isClientSide)
			return;
		// the graph's copy can come from an older save or a moved sign: the block's rules are the ones shown
		SpeedSignPoint point = edgePoint.getEdgePoint();
		boolean nowShared = point != null && point.bothSides();
		if (nowShared != shared) {
			shared = nowShared;
			notifyUpdate();
		}
		// a spot saved before signs could share it does not know this sign yet
		if (point != null && !point.holds(worldPosition, front())) {
			point.blockEntityAdded(this, front());
			Create.RAILWAYS.markTracksDirty();
		}
		if (point != null && !point.getRules(front()).equals(rules)) {
			point.setRules(front(), rules);
			Create.RAILWAYS.markTracksDirty();
		}
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.put("SignRules", rules.write());
		if (!Float.isNaN(yaw))
			tag.putFloat("Yaw", yaw);
		if (clientPacket)
			tag.putBoolean("Shared", shared);
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		rules = tag.contains("SignRules", Tag.TAG_COMPOUND) ? SignRules.read(tag.getCompound("SignRules"))
			: SignRules.DEFAULT;
		yaw = tag.contains("Yaw", Tag.TAG_FLOAT) ? Mth.wrapDegrees(tag.getFloat("Yaw")) : Float.NaN;
		if (clientPacket)
			shared = tag.getBoolean("Shared");
	}

	@Override
	protected AABB createRenderBoundingBox() {
		// the boards of a tall sign stand up to its full height, and many rules hang below the top
		return new AABB(Vec3.atLowerCornerOf(worldPosition), Vec3.atLowerCornerOf(edgePoint.getGlobalPosition()))
			.minmax(new AABB(worldPosition).expandTowards(0, SpeedSignBlock.MAX_HEIGHT, 0)).inflate(2);
	}

	@Override
	public void transform(BlockEntity be, StructureTransform transform) {
		edgePoint.transform(be, transform);
	}
}
