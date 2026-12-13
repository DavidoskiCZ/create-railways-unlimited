package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: how tall the post of a speed sign is. Building, so anyone who may build there may. */
public record SpeedSignHeightPayload(BlockPos pos, int height) implements CustomPacketPayload {
	public static final Type<SpeedSignHeightPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speed_sign_height"));
	public static final StreamCodec<ByteBuf, SpeedSignHeightPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SpeedSignHeightPayload::pos,
		ByteBufCodecs.VAR_INT, SpeedSignHeightPayload::height,
		SpeedSignHeightPayload::new);
	private static final double MAX_DISTANCE = 16;

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SpeedSignHeightPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player))
				return;
			BlockPos pos = payload.pos();
			if (player.distanceToSqr(Vec3.atCenterOf(pos)) > MAX_DISTANCE * MAX_DISTANCE
				|| !player.level().isLoaded(pos) || !player.mayBuild()
				|| !player.level().mayInteract(player, pos))
				return;
			for (int i = 1; i < payload.height(); i++)
				if (!player.level().mayInteract(player, pos.above(i)))
					return;
			SpeedSignBlock.setHeight(player.level(), pos, payload.height());
		});
	}
}
