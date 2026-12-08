package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.rules.EditRequests;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Server to client: how a change sent from an editor went. On {@link #CONFLICT} {@code current} holds the version
 * someone else saved in between.
 */
public record EditReplyPayload(int request, int status, CompoundTag current) implements CustomPacketPayload {
	public static final int OK = 0;
	/** Someone else saved it since the editor opened it. */
	public static final int CONFLICT = 1;
	/** Someone else deleted it since the editor opened it. */
	public static final int DELETED = 2;
	/** Not allowed or not possible; the server sent a message why. */
	public static final int FAILED = 3;

	public static final Type<EditReplyPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("edit_reply"));
	public static final StreamCodec<ByteBuf, EditReplyPayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.VAR_INT, EditReplyPayload::request,
		ByteBufCodecs.VAR_INT, EditReplyPayload::status,
		ByteBufCodecs.COMPOUND_TAG, EditReplyPayload::current,
		EditReplyPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(EditReplyPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> EditRequests.answered(payload));
	}
}
