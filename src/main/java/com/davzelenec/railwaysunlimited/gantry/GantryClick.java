package com.davzelenec.railwaysunlimited.gantry;

import java.util.Optional;

import javax.annotation.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.phys.Vec3;

/** A click on a track: the track block (or with {@code curveKey} a curve of the track block entity there) and where. */
public record GantryClick(BlockPos pos, Optional<BlockPos> curveKey, Vec3 aim) {
	private static final StreamCodec<FriendlyByteBuf, Vec3> VEC = StreamCodec.of(
		(buf, v) -> {
			buf.writeDouble(v.x);
			buf.writeDouble(v.y);
			buf.writeDouble(v.z);
		},
		buf -> new Vec3(buf.readDouble(), buf.readDouble(), buf.readDouble()));

	public static final StreamCodec<FriendlyByteBuf, GantryClick> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, GantryClick::pos,
		ByteBufCodecs.optional(BlockPos.STREAM_CODEC), GantryClick::curveKey,
		VEC, GantryClick::aim,
		GantryClick::new);

	@Nullable
	public BlockPos curve() {
		return curveKey.orElse(null);
	}
}
