package com.davzelenec.railwaysunlimited.signal;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** A light signal: which Create signal it shows, and which way its head faces. */
public class LightSignalBlockEntity extends BlockEntity {
	/** The Create signal shown, or null: dark. */
	@Nullable
	private BlockPos signal;
	/** Which way the head on a post faces (degrees, like an entity's yaw); NaN: by its facing. */
	private float yaw = Float.NaN;

	public LightSignalBlockEntity(BlockPos pos, BlockState state) {
		super(RUBlocks.LIGHT_SIGNAL_BLOCK_ENTITY.get(), pos, state);
	}

	@Nullable
	public BlockPos getSignal() {
		return signal;
	}

	public void setSignal(@Nullable BlockPos signal) {
		this.signal = signal;
		changed();
	}

	/** The yaw the head faces: at the track's angle on a post, else by the block's facing. */
	public float headYaw() {
		BlockState state = getBlockState();
		if (!Float.isNaN(yaw) && state.getBlock() instanceof LightSignalBlock && !state.getValue(SpeedSignBlock.WALL))
			return yaw;
		return state.hasProperty(SpeedSignBlock.FACING) ? state.getValue(SpeedSignBlock.FACING).toYRot() : 0;
	}

	public void setYaw(float yaw) {
		this.yaw = Mth.wrapDegrees(yaw);
		changed();
	}

	private void changed() {
		setChanged();
		if (level != null)
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (signal != null)
			tag.put("Offset", NbtUtils.writeBlockPos(signal.subtract(worldPosition)));
		if (!Float.isNaN(yaw))
			tag.putFloat("Yaw", yaw);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		signal = NbtUtils.readBlockPos(tag, "Offset").map(worldPosition::offset).orElse(null);
		yaw = tag.contains("Yaw", Tag.TAG_FLOAT) ? Mth.wrapDegrees(tag.getFloat("Yaw")) : Float.NaN;
	}

	/** The signal picked with the item comes with it. */
	@Override
	protected void applyImplicitComponents(DataComponentInput input) {
		super.applyImplicitComponents(input);
		BlockPos linked = input.get(RUBlocks.LINKED_SIGNAL.get());
		if (linked != null)
			signal = linked;
	}

	@Override
	protected void collectImplicitComponents(DataComponentMap.Builder components) {
		super.collectImplicitComponents(components);
		if (signal != null)
			components.set(RUBlocks.LINKED_SIGNAL.get(), signal);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** A head on a tall post stands up to its full height. */
	public AABB renderBox() {
		return new AABB(worldPosition).expandTowards(0, SpeedSignBlock.MAX_HEIGHT, 0).inflate(1);
	}
}
