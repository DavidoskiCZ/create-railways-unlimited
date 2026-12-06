package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

/** Sends an announcement of a speaker group or train to everyone in range of any of its speakers. */
public final class Broadcast {
	/** One speaker: where it is now on the server, and how clients find it. */
	public record Source(ServerLevel level, Vec3 position, Emitter emitter) {}

	private Broadcast() {}

	public static boolean anyoneListening(List<Source> sources) {
		return !listeners(sources).isEmpty();
	}

	public static void send(String channel, List<Source> sources, List<Announcer.Item> items, boolean queue) {
		List<ServerPlayer> listeners = listeners(sources);
		if (listeners.isEmpty() || items.isEmpty())
			return;
		List<Emitter> emitters = new ArrayList<>();
		for (Source source : sources)
			emitters.add(source.emitter());
		SpeakerSequencePayload payload = SpeakerSequencePayload.of(channel, emitters, items, queue);
		for (ServerPlayer player : listeners)
			PacketDistributor.sendToPlayer(player, payload);
	}

	private static List<ServerPlayer> listeners(List<Source> sources) {
		Set<ServerPlayer> found = new HashSet<>();
		for (Source source : sources) {
			double range = source.emitter().range();
			for (ServerPlayer player : source.level().players())
				if (player.distanceToSqr(source.position()) <= range * range)
					found.add(player);
		}
		return List.copyOf(found);
	}
}
