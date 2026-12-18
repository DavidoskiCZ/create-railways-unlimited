package com.davzelenec.railwaysunlimited.signal;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.gantry.GantryMount;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponentMap;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** A light signal: which Create signal it shows, and which way its head faces. */
public class LightSignalBlockEntity extends BlockEntity implements GantryMount.Holder, com.davzelenec.railwaysunlimited.sign.StackSize.Holder {
	/** The Create signal shown, or null: dark. */
	@Nullable
	private BlockPos signal;
	/** Which way the head on a post faces (degrees, like an entity's yaw); NaN: by its facing. */
	private float yaw = Float.NaN;
	/** What the head shows, worked out on the server and sent to the players. */
	private SignalAspect aspect = SignalAspect.DARK;
	/** Where it hangs on the side of a signal gantry, or null. */
	@Nullable
	private GantryMount gantryMount;

	public LightSignalBlockEntity(BlockPos pos, BlockState state) {
		super(RUBlocks.LIGHT_SIGNAL_BLOCK_ENTITY.get(), pos, state);
	}

	@Nullable
	@Override
	public GantryMount gantryMount() {
		return gantryMount;
	}

	@Override
	public void setGantryMount(@Nullable GantryMount mount) {
		// hung on a gantry it is large unless picked otherwise
		if (gantryMount == null && mount != null)
			size = com.davzelenec.railwaysunlimited.sign.StackSize.LARGE;
		gantryMount = mount;
		changed();
		BlockState state = getBlockState();
		if (level != null && !level.isClientSide && state.hasProperty(SpeedSignBlock.GANTRY)
			&& state.getValue(SpeedSignBlock.GANTRY) != (mount != null))
			level.setBlock(worldPosition, state.setValue(SpeedSignBlock.GANTRY, mount != null), Block.UPDATE_ALL);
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

	/** Shows an aspect without a signal behind it (Ponder scenes). */
	public void showAspect(SignalAspect aspect) {
		this.aspect = aspect;
	}

	public SignalAspect getAspect() {
		return aspect;
	}

	/** On the server: works out what the head shows now, and sends it when it changed. */
	public void serverTick() {
		// only in a real world (not in a Ponder scene, which shows aspects of its own)
		if (!(level instanceof net.minecraft.server.level.ServerLevel)
			|| (level.getGameTime() + worldPosition.hashCode()) % SignalHeads.UPDATE != 0)
			return;
		SignalAspect now = SignalAspects.of(level, signal);
		if (now != aspect) {
			aspect = now;
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_CLIENTS);
		}
	}

	private com.davzelenec.railwaysunlimited.sign.StackSize size = com.davzelenec.railwaysunlimited.sign.StackSize.NORMAL;

	@Override
	public com.davzelenec.railwaysunlimited.sign.StackSize size() {
		return size;
	}

	@Override
	public void setSize(com.davzelenec.railwaysunlimited.sign.StackSize size) {
		this.size = size;
		changed();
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
		GantryMount.write(tag, gantryMount, worldPosition);
		com.davzelenec.railwaysunlimited.sign.StackSize.write(tag, size);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		signal = NbtUtils.readBlockPos(tag, "Offset").map(worldPosition::offset).orElse(null);
		yaw = tag.contains("Yaw", Tag.TAG_FLOAT) ? Mth.wrapDegrees(tag.getFloat("Yaw")) : Float.NaN;
		gantryMount = GantryMount.load(tag, worldPosition);
		size = com.davzelenec.railwaysunlimited.sign.StackSize.read(tag);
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
		CompoundTag tag = saveWithoutMetadata(registries);
		tag.putInt("Aspect", aspect.ordinal());
		return tag;
	}

	@Override
	public void handleUpdateTag(CompoundTag tag, HolderLookup.Provider registries) {
		super.handleUpdateTag(tag, registries);
		aspect = SignalAspect.byId(tag.getInt("Aspect"));
	}

	@Override
	public void onDataPacket(Connection connection, ClientboundBlockEntityDataPacket packet,
		HolderLookup.Provider registries) {
		super.onDataPacket(connection, packet, registries);
		aspect = SignalAspect.byId(packet.getTag().getInt("Aspect"));
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}

	/** A head on a tall post stands up to its full height. */
	public AABB renderBox() {
		return new AABB(worldPosition).expandTowards(0, SpeedSignBlock.MAX_HEIGHT, 0).inflate(2);
	}
}
