package com.davzelenec.railwaysunlimited.gantry;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Where a light signal or speed sign hangs on the side of a signal gantry: on a carrier standing on the outside of
 * the girder, at the exact angle of the gantry. Its block is just a handle; the stack is drawn at {@code at}.
 *
 * @param at         the outer face of the carrier at the bottom of the girder: the bottom middle of the back of the
 *                   stack
 * @param yaw        the way the stack faces (out from the gantry, towards the trains it is for)
 * @param controller the gantry's controller block
 */
public record GantryMount(Vec3 at, float yaw, BlockPos controller) {
	/** A head and the gap to the boards next to it, in pixels. */
	public static final float HEAD = 16;
	/** A head on its own, in pixels. */
	public static final float HEAD_ONLY = 15;

	/** A block entity that can hang on a gantry. */
	public interface Holder {
		@Nullable
		GantryMount gantryMount();

		void setGantryMount(@Nullable GantryMount mount);
	}

	@Nullable
	public static GantryMount of(@Nullable BlockEntity be) {
		return be instanceof Holder holder ? holder.gantryMount() : null;
	}

	@Nullable
	public static GantryMount of(BlockGetter level, BlockPos pos) {
		return of(level.getBlockEntity(pos));
	}

	/** The way the stack faces, as a unit vector. */
	public Vec3 facing() {
		float rad = yaw * Mth.DEG_TO_RAD;
		return new Vec3(-Mth.sin(rad), 0, Mth.cos(rad));
	}

	/** How tall what hangs there is, in pixels from the bottom of the girder. */
	public static float stackPixels(BlockEntity be) {
		float scale = com.davzelenec.railwaysunlimited.sign.StackSize.scale(be);
		if (be instanceof SpeedSignBlockEntity sign) {
			float pixels = sign.boardsPixels();
			for (SignalHeads.Mounted head : sign.getHeads())
				pixels += HEAD;
			return pixels * scale;
		}
		return HEAD_ONLY * scale;
	}

	/** The outline of the stack, around the block at {@code pos} (it may reach out of the block). */
	public VoxelShape outline(BlockPos pos, float pixels) {
		Vec3 out = facing();
		double x = at.x - pos.getX() + out.x * 0.2, z = at.z - pos.getZ() + out.z * 0.2;
		double y = at.y - pos.getY();
		return Shapes.create(new AABB(x - 0.3, y, z - 0.3, x + 0.3, y + pixels / 16, z + 0.3));
	}

	/** What the gantry is solid with in the block at {@code pos} (the block of the stack takes a gantry part's place). */
	public VoxelShape collision(BlockGetter level, BlockPos pos) {
		return level.getBlockEntity(controller) instanceof GantryBlockEntity gantry && gantry.shape() != null
			? gantry.shape().shapeAt(pos) : Shapes.empty();
	}

	public CompoundTag save(BlockPos pos) {
		CompoundTag tag = new CompoundTag();
		tag.putDouble("X", at.x - pos.getX());
		tag.putDouble("Y", at.y - pos.getY());
		tag.putDouble("Z", at.z - pos.getZ());
		tag.putFloat("Yaw", yaw);
		tag.put("Controller", NbtUtils.writeBlockPos(controller.subtract(pos)));
		return tag;
	}

	@Nullable
	public static GantryMount load(CompoundTag tag, BlockPos pos) {
		if (!tag.contains("GantryMount", Tag.TAG_COMPOUND))
			return null;
		CompoundTag mount = tag.getCompound("GantryMount");
		BlockPos controller = NbtUtils.readBlockPos(mount, "Controller").map(pos::offset).orElse(null);
		if (controller == null)
			return null;
		return new GantryMount(new Vec3(pos.getX() + mount.getDouble("X"), pos.getY() + mount.getDouble("Y"),
			pos.getZ() + mount.getDouble("Z")), mount.getFloat("Yaw"), controller);
	}

	/** Saves {@code mount} into {@code tag} (as "GantryMount"), if there is one. */
	public static void write(CompoundTag tag, @Nullable GantryMount mount, BlockPos pos) {
		if (mount != null)
			tag.put("GantryMount", mount.save(pos));
	}
}
