package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.gantry.GantryBuilder;
import com.davzelenec.railwaysunlimited.gantry.GantryClick;

import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: build the signal gantry between the two tracks clicked. */
public record GantryBuildPayload(GantryClick first, GantryClick second, int height, int distance, String style)
	implements CustomPacketPayload {
	public static final Type<GantryBuildPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("build_gantry"));
	public static final StreamCodec<FriendlyByteBuf, GantryBuildPayload> STREAM_CODEC = StreamCodec.composite(
		GantryClick.STREAM_CODEC, GantryBuildPayload::first,
		GantryClick.STREAM_CODEC, GantryBuildPayload::second,
		ByteBufCodecs.VAR_INT, GantryBuildPayload::height,
		ByteBufCodecs.VAR_INT, GantryBuildPayload::distance,
		ByteBufCodecs.STRING_UTF8, GantryBuildPayload::style,
		GantryBuildPayload::new);
	private static final double MAX_DISTANCE = 96;

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(GantryBuildPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player) || !player.mayBuild()
				|| !player.getMainHandItem().is(RUBlocks.SIGNAL_GANTRY_ITEM.get()))
				return;
			for (GantryClick click : new GantryClick[] { payload.first(), payload.second() })
				if (player.distanceToSqr(click.aim()) > MAX_DISTANCE * MAX_DISTANCE || !player.level().isLoaded(click.pos()))
					return;
			GantryBuilder.build(player, payload.first(), payload.second(), payload.height(), payload.distance(),
				com.davzelenec.railwaysunlimited.gantry.GantryStyle.byId(payload.style()));
		});
	}
}
