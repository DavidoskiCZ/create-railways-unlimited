package com.davzelenec.railwaysunlimited.network;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.rules.TraceScreen;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;

import io.netty.buffer.ByteBuf;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/** Server to client: what trying an announcement in the editor did, step by step (see {@link Announcer#traced()}). */
public record TracePayload(CompoundTag trace) implements CustomPacketPayload {
	public static final Type<TracePayload> TYPE = new Type<>(RailwaysUnlimited.asResource("trace"));
	public static final StreamCodec<ByteBuf, TracePayload> STREAM_CODEC = StreamCodec.composite(
		ByteBufCodecs.COMPOUND_TAG, TracePayload::trace, TracePayload::new);

	public static TracePayload of(List<Announcer.TraceLine> lines) {
		CompoundTag tag = new CompoundTag();
		ListTag list = new ListTag();
		for (Announcer.TraceLine line : lines)
			list.add(line.write());
		tag.put("Lines", list);
		return new TracePayload(tag);
	}

	public List<Announcer.TraceLine> lines() {
		List<Announcer.TraceLine> lines = new ArrayList<>();
		ListTag list = trace.getList("Lines", Tag.TAG_COMPOUND);
		for (int i = 0; i < Math.min(list.size(), Announcer.MAX_TRACE); i++)
			lines.add(Announcer.TraceLine.read(list.getCompound(i)));
		return lines;
	}

	@Override
	public Type<? extends CustomPacketPayload> type() {
		return TYPE;
	}

	public static void handleOnClient(TracePayload payload, IPayloadContext context) {
		List<Announcer.TraceLine> lines = payload.lines();
		context.enqueueWork(() -> TraceScreen.show(lines));
	}
}
