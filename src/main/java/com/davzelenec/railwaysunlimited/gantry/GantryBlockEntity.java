package com.davzelenec.railwaysunlimited.gantry;

import java.util.ArrayList;
import java.util.List;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.world.item.ItemStack;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * A part of a signal gantry. One of them (the controller) keeps the whole gantry: its shape, what it was made of and
 * where all its parts are, and draws it; the others only know where the controller is.
 */
public class GantryBlockEntity extends BlockEntity {
	/** Where the controller is, from here; null for the controller itself. */
	@Nullable
	private BlockPos toController;
	@Nullable
	private GantryShape shape;
	private GantryStyle style = GantryStyle.STEEL;
	/** What was paid for it, given back when it is taken down. */
	private final List<ItemStack> paid = new ArrayList<>();
	private final List<BlockPos> parts = new ArrayList<>();
	/** The light signals and speed signs standing on the walkway (their bottom blocks). */
	private final List<BlockPos> mounted = new ArrayList<>();

	@Nullable
	private VoxelShape cachedShape;
	@Nullable
	private Boolean cachedLadder;

	public GantryBlockEntity(BlockPos pos, BlockState state) {
		super(RUBlocks.SIGNAL_GANTRY_BLOCK_ENTITY.get(), pos, state);
	}

	void makeController(GantryShape shape, GantryStyle style, List<ItemStack> paid, List<BlockPos> parts) {
		this.toController = null;
		this.shape = shape;
		this.style = style;
		this.paid.clear();
		this.paid.addAll(paid);
		this.parts.clear();
		this.parts.addAll(parts);
		changed();
	}

	void setController(BlockPos controller) {
		this.toController = controller.subtract(worldPosition);
		changed();
	}

	public boolean isController() {
		return toController == null && shape != null;
	}

	public BlockPos controllerPos() {
		return toController == null ? worldPosition : worldPosition.offset(toController);
	}

	@Nullable
	public GantryBlockEntity controller() {
		if (toController == null)
			return shape != null ? this : null;
		return level != null && level.getBlockEntity(controllerPos()) instanceof GantryBlockEntity be
			&& be.isController() ? be : null;
	}

	@Nullable
	public GantryShape shape() {
		return shape;
	}

	public GantryStyle style() {
		return style;
	}

	public List<ItemStack> paid() {
		return paid;
	}

	public List<BlockPos> parts() {
		return parts;
	}

	public List<BlockPos> mounted() {
		return mounted;
	}

	public void mount(BlockPos pos) {
		if (!mounted.contains(pos)) {
			mounted.add(pos.immutable());
			changed();
		}
	}

	public void unmount(BlockPos pos) {
		if (mounted.remove(pos))
			changed();
	}

	/** The solid part of the gantry in this block (empty while the controller is not known here yet). */
	public VoxelShape blockShape() {
		if (cachedShape != null)
			return cachedShape;
		GantryBlockEntity controller = controller();
		if (controller == null || controller.shape == null)
			return Shapes.empty();
		cachedShape = controller.shape.shapeAt(worldPosition);
		return cachedShape;
	}

	public boolean ladder() {
		if (cachedLadder != null)
			return cachedLadder;
		GantryBlockEntity controller = controller();
		if (controller == null || controller.shape == null)
			return false;
		cachedLadder = controller.shape.ladderAt(worldPosition);
		return cachedLadder;
	}

	private void changed() {
		cachedShape = null;
		cachedLadder = null;
		setChanged();
		if (level != null)
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		if (toController != null)
			tag.put("Controller", NbtUtils.writeBlockPos(toController));
		if (shape != null) {
			tag.put("Shape", shape.save());
			tag.putString("Style", style.id);
			ListTag items = new ListTag();
			for (ItemStack stack : paid)
				if (!stack.isEmpty())
					items.add(stack.save(registries));
			tag.put("Paid", items);
			tag.put("Parts", new LongArrayTag(parts.stream().mapToLong(p -> p.subtract(worldPosition).asLong())
				.toArray()));
			tag.put("Mounted", new LongArrayTag(mounted.stream().mapToLong(p -> p.subtract(worldPosition).asLong())
				.toArray()));
		}
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		toController = NbtUtils.readBlockPos(tag, "Controller").orElse(null);
		shape = tag.contains("Shape", Tag.TAG_COMPOUND) ? GantryShape.load(tag.getCompound("Shape")) : null;
		style = GantryStyle.byId(tag.getString("Style"));
		paid.clear();
		for (Tag item : tag.getList("Paid", Tag.TAG_COMPOUND))
			ItemStack.parse(registries, item).ifPresent(paid::add);
		parts.clear();
		for (long offset : tag.getLongArray("Parts"))
			parts.add(worldPosition.offset(BlockPos.of(offset)));
		mounted.clear();
		for (long offset : tag.getLongArray("Mounted"))
			mounted.add(worldPosition.offset(BlockPos.of(offset)));
		cachedShape = null;
		cachedLadder = null;
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
