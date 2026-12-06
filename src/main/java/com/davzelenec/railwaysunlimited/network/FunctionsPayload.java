package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.rules.ClientFunctions;
import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Both ways: the shared announcement functions. To the client with whether this player may edit them; to the
 * server when an operator saves them.
 */
public record FunctionsPayload(CompoundTag functions, boolean canEdit) implements CustomPacketPayload {
	public static final Type<FunctionsPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("functions"));
	public static final StreamCodec<ByteBuf, FunctionsPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.COMPOUND_TAG, FunctionsPayload::functions,
		ByteBufCodecs.BOOL, FunctionsPayload::canEdit,
		FunctionsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(FunctionsPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> ClientFunctions.receive(
			AnnouncementFunction.readAll(payload.functions().getList("Functions", Tag.TAG_COMPOUND)),
			payload.canEdit()));
	}

	public static void handleOnServer(FunctionsPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player))
				return;
			if (!FunctionLibrary.canEdit(player)) {
				PacketDistributor.sendToPlayer(player,
					EditorMessagePayload.error("railways_unlimited.rules.functions_no_permission"));
				// put the player's view back to the real library
				FunctionLibrary.get(player.server).sendTo(player);
				return;
			}
			FunctionLibrary.get(player.server).replace(
				AnnouncementFunction.readAll(payload.functions().getList("Functions", Tag.TAG_COMPOUND)),
				player.server);
			PacketDistributor.sendToPlayer(player, new EditorMessagePayload("railways_unlimited.rules.functions_saved",
				"", false));
		});
	}
}
