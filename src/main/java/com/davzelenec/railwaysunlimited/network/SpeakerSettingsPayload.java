package com.davzelenec.railwaysunlimited.network;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.network.protocol.game.ClientboundSoundPacket;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * Client to server: settings from the speaker screen (range, platform number of each linked station). With
 * {@code test} set, the speaker also plays a test sound to the players in its range.
 */
public record SpeakerSettingsPayload(BlockPos pos, int range, String testSound, List<BlockPos> stations,
	List<Integer> platforms, boolean test) implements CustomPacketPayload {
	public static final Type<SpeakerSettingsPayload> TYPE = new Type<>(RailwaysUnlimited.asResource("speaker_settings"));
	public static final StreamCodec<ByteBuf, SpeakerSettingsPayload> STREAM_CODEC = StreamCodec.composite(
		BlockPos.STREAM_CODEC, SpeakerSettingsPayload::pos,
		ByteBufCodecs.VAR_INT, SpeakerSettingsPayload::range,
		ByteBufCodecs.stringUtf8(SoundEntry.MAX_PATH_LENGTH), SpeakerSettingsPayload::testSound,
		BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list(64)), SpeakerSettingsPayload::stations,
		ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), SpeakerSettingsPayload::platforms,
		ByteBufCodecs.BOOL, SpeakerSettingsPayload::test,
		SpeakerSettingsPayload::new);

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handle(SpeakerSettingsPayload payload, IPayloadContext context) {
		context.enqueueWork(() -> {
			if (!(context.player() instanceof ServerPlayer player)
				|| !player.canInteractWithBlock(payload.pos(), 4)
				|| !(player.level().getBlockEntity(payload.pos()) instanceof SpeakerBlockEntity speaker))
				return;
			Map<BlockPos, Integer> platforms = new HashMap<>();
			for (int i = 0; i < Math.min(payload.stations().size(), payload.platforms().size()); i++)
				platforms.put(payload.stations().get(i), payload.platforms().get(i));
			speaker.applySettings(payload.range(), payload.testSound(), platforms);
			if (payload.test())
				playTestSound(player, speaker);
		});
	}

	/** The chosen test file, or a plain chime without one; heard only within the speaker's range. */
	private static void playTestSound(ServerPlayer source, SpeakerBlockEntity speaker) {
		BlockPos pos = speaker.getBlockPos();
		double range = speaker.range();
		boolean shared = ServerSoundLibrary.entries().stream().anyMatch(e -> e.path().equals(speaker.testSound()));
		float volume = (float) Math.max(1, range / 16);
		long seed = source.level().random.nextLong();
		for (ServerPlayer player : source.serverLevel().players()) {
			if (player.distanceToSqr(pos.getCenter()) > range * range)
				continue;
			if (shared)
				PacketDistributor.sendToPlayer(player, new SpeakerPlayPayload(pos, speaker.testSound(), speaker.range()));
			else
				player.connection.send(new ClientboundSoundPacket(SoundEvents.NOTE_BLOCK_BELL, SoundSource.BLOCKS,
					pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, volume, 1.0f, seed));
		}
	}
}
