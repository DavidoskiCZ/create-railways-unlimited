package com.davzelenec.railwaysunlimited.sign;

import java.util.List;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.simibubi.create.Create;
import com.simibubi.create.api.contraption.transformable.TransformableBlockEntity;
import com.simibubi.create.content.contraptions.StructureTransform;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.foundation.blockEntity.SmartBlockEntity;
import com.simibubi.create.foundation.blockEntity.behaviour.BlockEntityBehaviour;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/** A speed sign: linked to a point on the track like Create's signals, holding the rules it shows and tells trains. */
public class SpeedSignBlockEntity extends SmartBlockEntity implements TransformableBlockEntity {
	public TrackTargetingBehaviour<SpeedSignPoint> edgePoint;
	private SignRules rules = SignRules.DEFAULT;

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

	public SignRules getRules() {
		return rules;
	}

	/** New rules from the editor: shown at once and passed on to the track graph, where trains read them. */
	public void setRules(SignRules rules) {
		this.rules = rules;
		SpeedSignPoint point = edgePoint.getEdgePoint();
		if (point != null && level != null && !level.isClientSide) {
			point.setRules(rules);
			Create.RAILWAYS.markTracksDirty();
		}
		notifyUpdate();
	}

	@Override
	public void tick() {
		super.tick();
		if (level == null || level.isClientSide)
			return;
		// the graph's copy can come from an older save or a moved sign: the block's rules are the ones shown
		SpeedSignPoint point = edgePoint.getEdgePoint();
		if (point != null && !point.getRules().equals(rules)) {
			point.setRules(rules);
			Create.RAILWAYS.markTracksDirty();
		}
	}

	@Override
	protected void write(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.write(tag, registries, clientPacket);
		tag.put("SignRules", rules.write());
	}

	@Override
	protected void read(CompoundTag tag, HolderLookup.Provider registries, boolean clientPacket) {
		super.read(tag, registries, clientPacket);
		rules = tag.contains("SignRules", Tag.TAG_COMPOUND) ? SignRules.read(tag.getCompound("SignRules"))
			: SignRules.DEFAULT;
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
