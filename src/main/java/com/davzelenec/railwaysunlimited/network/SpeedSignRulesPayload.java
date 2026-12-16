package com.davzelenec.railwaysunlimited.network;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;

import io.netty.buffer.ByteBuf;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Client to server: new rules for a speed sign and whether it is lit, from its editor. Who may change them is set like for speakers. */
public record SpeedSignRulesPayload(BlockPos pos, SignRules rules, boolean lit) implements CustomPacketPayload {
	public static final Type<SpeedSignRulesPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speed_sign_rules"));
	public static final StreamCodec<ByteBuf, SpeedSignRulesPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SpeedSignRulesPayload::pos,
		SignRules.STREAM_CODEC, SpeedSignRulesPayload::rules,
		ByteBufCodecs.BOOL, SpeedSignRulesPayload::lit,
		SpeedSignRulesPayload::new);
	private static final double MAX_DISTANCE = 16;

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SpeedSignRulesPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player))
				return;
			if (player.distanceToSqr(Vec3.atCenterOf(payload.pos())) > MAX_DISTANCE * MAX_DISTANCE
				|| !player.level().isLoaded(payload.pos())
				|| !(player.level().getBlockEntity(payload.pos()) instanceof SpeedSignBlockEntity sign))
				return;
			if (!SpeakerPermissions.canEdit(player)) {
				player.displayClientMessage(Component.translatable("railways_unlimited.speed_sign.no_permission")
					.withStyle(ChatFormatting.RED), true);
				return;
			}
			sign.setRules(payload.rules());
			sign.setLit(payload.lit());
		});
	}
}
