package com.davzelenec.railwaysunlimited.client.sound;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.SpeakerQueueData;
import com.davzelenec.railwaysunlimited.speaker.sound.PausableClock;
import com.davzelenec.railwaysunlimited.speaker.sound.SavedQueue;
import com.davzelenec.railwaysunlimited.speaker.sound.SpeakerChannel;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.entity.Entity;

/**
 * Plays announcements per channel (speaker group or train), see {@link SpeakerChannel} for the order and timing of
 * the files. The editor's "Try" replaces everything on the channel. While a single player game is paused nothing
 * moves on (see {@link PausableClock}). What is left to play in a single player world is kept with it
 * ({@link SpeakerQueueData}) and goes on when the world is played again.
 */
public final class SpeakerSequencer {
	/** Told about each announcement that arrives (the dev test bridge writes them down); null in a normal game. */
	@Nullable
	public static Consumer<SpeakerSequencePayload> listener;
	/** Told about each file as it starts playing (the dev test bridge checks the timing); null in a normal game. */
	@Nullable
	public static Consumer<String> startListener;

	private static final Map<String, SpeakerChannel<SpeakerSoundInstance>> channels = new HashMap<>();
	/** What the channels count in: stands still while the game is paused. */
	private static final PausableClock clock = new PausableClock();

	/** Longest wait for the sound files and trains of a saved queue after joining, in client ticks. */
	private static final int RESTORE_TICKS = 30 * 20;
	/** Channels saved with the world, waiting for their files and trains to be here. */
	private static final Map<String, CompoundTag> toRestore = new LinkedHashMap<>();
	private static int restoreTicks;
	/**
	 * What is left to play, as the world keeps it (by channel): taken each tick, frozen once the world is left (it is
	 * saved after that), null while joining (what the world has saved stays).
	 */
	@Nullable
	private static volatile CompoundTag saved;
	private static boolean frozen = true;

	static {
		SpeakerQueueData.source = () -> saved;
	}

	private SpeakerSequencer() {}

	/** Plays the files of one channel with the client's sound engine. */
	private static SpeakerChannel.Sounds<SpeakerSoundInstance> sounds(String channel) {
		return new SpeakerChannel.Sounds<>() {
			@Override
			@Nullable
			public SpeakerSoundInstance start(String path, List<Emitter> emitters) {
				SpeakerSoundInstance sound = SpeakerPlayback.play(path, channel, emitters);
				if (sound != null && startListener != null)
					startListener.accept(path);
				return sound;
			}

			@Override
			public boolean playing(SpeakerSoundInstance sound) {
				return Minecraft.getInstance().getSoundManager().isActive(sound);
			}

			@Override
			public void stop(SpeakerSoundInstance sound) {
				Minecraft.getInstance().getSoundManager().stop(sound);
			}

			@Override
			public long lengthMillis(String path) {
				return SoundLengths.millis(path);
			}
		};
	}

	public static void play(SpeakerSequencePayload p) {
		if (listener != null)
			listener.accept(p);
		String channel = p.channel();
		if (!p.queue())
			stop(channel);
		SoundLengths.prepare(SpeakerChannel.paths(p.intro(), p.announcement(), p.separator(), p.outro()));
		// tried in the editor (not queued): not kept with the world
		channels.computeIfAbsent(channel, c -> new SpeakerChannel<>(sounds(c)))
			.add(p.emitters(), p.announcement(), p.intro(), p.separator(), p.outro(), p.queue());
		tick();
	}

	/** Channels with an announcement going on (playing or between two files), with its speakers. */
	static Map<String, List<Emitter>> active() {
		Map<String, List<Emitter>> active = new HashMap<>();
		channels.forEach((channel, line) -> active.put(channel, line.emitters()));
		return active;
	}

	public static void stop(String channel) {
		SpeakerChannel<SpeakerSoundInstance> line = channels.remove(channel);
		if (line != null)
			line.stop();
	}

	/** The world is left: what was left to play stays as it was last taken, for the world to save it. */
	public static void reset() {
		frozen = true;
		toRestore.clear();
		for (String channel : List.copyOf(channels.keySet()))
			stop(channel);
	}

	/** A world is joined: a single player one goes on with what it kept. */
	public static void joined() {
		frozen = false;
		toRestore.clear();
		Minecraft mc = Minecraft.getInstance();
		MinecraftServer server = mc.getSingleplayerServer();
		if (server == null) {
			saved = new CompoundTag();
			return;
		}
		saved = null; // until what the world kept is back in the channels
		server.execute(() -> {
			CompoundTag queue = SpeakerQueueData.get(server).queue();
			mc.execute(() -> {
				if (frozen)
					return;
				for (String channel : queue.getAllKeys())
					toRestore.put(channel, queue.getCompound(channel));
				restoreTicks = 0;
				saved = snapshot();
			});
		});
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		boolean paused = mc.isPaused();
		long now = clock.now(System.currentTimeMillis(), paused);
		if (!toRestore.isEmpty())
			restore(mc);
		// a paused single player game holds the announcements too: nothing starts until it goes on
		if (!channels.isEmpty() && !paused)
			channels.values().removeIf(line -> !line.tick(now));
		if (!frozen && saved != null)
			saved = snapshot();
	}

	/** What is left to play, by channel, as the world keeps it. */
	private static CompoundTag snapshot() {
		CompoundTag tag = new CompoundTag();
		Minecraft mc = Minecraft.getInstance();
		channels.forEach((channel, line) -> {
			SpeakerChannel.Snapshot snapshot = line.snapshot();
			CompoundTag t = snapshot == null ? null : SavedQueue.write(snapshot, e -> writeEmitter(mc, e));
			if (t != null)
				tag.put(channel, t);
		});
		// still waiting to be restored: kept as they were
		toRestore.forEach((channel, t) -> {
			if (!tag.contains(channel))
				tag.put(channel, t);
		});
		return tag;
	}

	/** A speaker on a train is kept by its train and carriage: the carriage gets a new entity when the world loads. */
	@Nullable
	private static CompoundTag writeEmitter(Minecraft mc, Emitter emitter) {
		CompoundTag tag = SavedQueue.writeEmitter(emitter);
		if (emitter.entity() == Emitter.WORLD)
			return tag;
		if (mc.level == null || !(mc.level.getEntity(emitter.entity()) instanceof CarriageContraptionEntity carriage)
			|| carriage.trainId == null)
			return null;
		tag.putUUID("Train", carriage.trainId);
		tag.putInt("Carriage", carriage.carriageIndex);
		return tag;
	}

	@Nullable
	private static Emitter readEmitter(Minecraft mc, CompoundTag tag) {
		if (!tag.hasUUID("Train"))
			return SavedQueue.readEmitter(tag, Emitter.WORLD);
		if (mc.level == null)
			return null;
		UUID train = tag.getUUID("Train");
		int index = tag.getInt("Carriage");
		for (Entity entity : mc.level.entitiesForRendering())
			if (entity instanceof CarriageContraptionEntity carriage && train.equals(carriage.trainId)
				&& carriage.carriageIndex == index)
				return SavedQueue.readEmitter(tag, carriage.getId());
		return null; // its train is not here yet
	}

	/**
	 * Goes on with the channels the world kept once their sound files are here and their trains too (or after
	 * {@link #RESTORE_TICKS}: what can't be found by then is left out).
	 */
	private static void restore(Minecraft mc) {
		boolean late = ++restoreTicks >= RESTORE_TICKS;
		var it = toRestore.entrySet().iterator();
		while (it.hasNext()) {
			var entry = it.next();
			SpeakerChannel.Snapshot snapshot = SavedQueue.read(entry.getValue(), tag -> readEmitter(mc, tag));
			if (snapshot == null) {
				if (late)
					it.remove();
				continue;
			}
			List<String> paths = new java.util.ArrayList<>();
			for (SpeakerChannel.SavedPart part : snapshot.parts())
				paths.addAll(SpeakerChannel.paths(part.clip()));
			if (!late && !filesHere(paths))
				continue;
			it.remove();
			if (channels.containsKey(entry.getKey()))
				continue; // a new announcement came first
			SoundLengths.prepare(paths);
			channels.put(entry.getKey(), SpeakerChannel.restore(sounds(entry.getKey()), snapshot));
		}
	}

	/** The server's list of files has come and those of it the queue plays are downloaded. */
	private static boolean filesHere(List<String> paths) {
		if (ClientSoundCache.index().isEmpty())
			return false;
		for (String path : paths) {
			SoundEntry entry = ClientSoundCache.byPath(path);
			if (entry != null && ClientSoundCache.file(entry) == null)
				return false; // still downloading (one no longer on the server is left out)
		}
		return true;
	}
}
