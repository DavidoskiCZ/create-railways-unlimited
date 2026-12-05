package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.List;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.ResourceLocation;

/**
 * Stations picked with a speaker item before placing it, like the targets of Create's Mechanical Arm. Kept on the
 * stack after placing, so several speakers of one group can be placed with the same stations.
 */
public record SpeakerSelection(ResourceLocation dimension, List<BlockPos> stations) {
	public static final Codec<SpeakerSelection> CODEC = RecordCodecBuilder.create(i -> i.group(
		ResourceLocation.CODEC.fieldOf("dimension").forGetter(SpeakerSelection::dimension),
		BlockPos.CODEC.listOf().fieldOf("stations").forGetter(SpeakerSelection::stations)
	).apply(i, SpeakerSelection::new));

	public static final StreamCodec<ByteBuf, SpeakerSelection> STREAM_CODEC = StreamCodec.composite(
		ResourceLocation.STREAM_CODEC, SpeakerSelection::dimension,
		BlockPos.STREAM_CODEC.apply(ByteBufCodecs.list()), SpeakerSelection::stations,
		SpeakerSelection::new);

	public SpeakerSelection {
		stations = List.copyOf(stations);
	}

	/** Adds the station, or removes it when it is already picked. */
	public SpeakerSelection toggle(BlockPos station) {
		List<BlockPos> list = new ArrayList<>(stations);
		if (!list.remove(station))
			list.add(station.immutable());
		return new SpeakerSelection(dimension, list);
	}
}
