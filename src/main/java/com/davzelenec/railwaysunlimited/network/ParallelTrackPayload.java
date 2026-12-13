package com.davzelenec.railwaysunlimited.network;

import java.util.Optional;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.placement.AngledTrackPlacement;
import com.davzelenec.railwaysunlimited.placement.ParallelTrack;
import com.davzelenec.railwaysunlimited.placement.PlacementPlan;
import com.simibubi.create.AllTags;

import io.netty.buffer.ByteBuf;
import net.createmod.catnip.codecs.stream.CatnipStreamCodecs;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: lay a track parallel to the aimed one. {@code pos} holds the aimed track, {@code curveKey} is the
 * other end of the aimed curve (empty for a track block), {@code aim} the aimed point, which picks the side.
 */
public record ParallelTrackPayload(BlockPos pos, Optional<BlockPos> curveKey, Vec3 aim)
	implements CustomPacketPayload {
	public static final Type<ParallelTrackPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("parallel_track"));
	public static final StreamCodec<ByteBuf, ParallelTrackPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, ParallelTrackPayload::pos,
		ByteBufCodecs.optional(BlockPos.STREAM_CODEC), ParallelTrackPayload::curveKey,
		CatnipStreamCodecs.VEC3, ParallelTrackPayload::aim,
		ParallelTrackPayload::new);
	/** The aimed point must be within reach (with some slack for movement since the click). */
	private static final double SLACK = 4;

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(ParallelTrackPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			Player player = context.player();
			ItemStack stack = player.getMainHandItem();
			if (!AllTags.AllBlockTags.TRACKS.matches(stack))
				return;
			double reach = player.blockInteractionRange() + SLACK;
			if (player.getEyePosition().distanceToSqr(payload.aim()) > reach * reach
				|| !player.level().isLoaded(payload.pos()))
				return;
			PlacementPlan plan = ParallelTrack.plan(player.level(), player,
				new ParallelTrack.Source(payload.pos(), payload.curveKey().orElse(null)), payload.aim(), stack);
			AngledTrackPlacement.finish(player.level(), player, stack, plan, payload.pos());
		});
	}
}
