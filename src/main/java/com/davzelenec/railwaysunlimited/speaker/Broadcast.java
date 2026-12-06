package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload.Clip;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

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

	/** An announcement with the jingles of its group or train, worked out on the server. */
	public record Announcement(List<Announcer.Item> items, List<Announcer.Item> intro, List<Announcer.Item> separator,
		List<Announcer.Item> outro) {
		/** {@code rule} with the values of its event, the jingles with the speaker's own values. */
		public static Announcement of(Announcer announcer, Rule rule, Announcer jingleAnnouncer, Jingles jingles) {
			return new Announcement(announcer.announce(rule),
				jingleAnnouncer.announce(jingles.asRule(Jingles.Part.INTRO)),
				jingleAnnouncer.announce(jingles.asRule(Jingles.Part.SEPARATOR)),
				jingleAnnouncer.announce(jingles.asRule(Jingles.Part.OUTRO)));
		}

		public static Announcement plain(List<Announcer.Item> items) {
			return new Announcement(items, List.of(), List.of(), List.of());
		}
	}

	public static void send(String channel, List<Source> sources, Announcement announcement, boolean queue) {
		List<ServerPlayer> listeners = listeners(sources);
		if (listeners.isEmpty() || announcement.items().isEmpty())
			return;
		List<Emitter> emitters = new ArrayList<>();
		for (Source source : sources)
			emitters.add(source.emitter());
		if (emitters.size() > SpeakerSequencePayload.MAX_EMITTERS)
			emitters = emitters.subList(0, SpeakerSequencePayload.MAX_EMITTERS);
		SpeakerSequencePayload payload = new SpeakerSequencePayload(channel, List.copyOf(emitters),
			Clip.of(announcement.items()), Clip.of(announcement.intro()), Clip.of(announcement.separator()),
			Clip.of(announcement.outro()), queue);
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
