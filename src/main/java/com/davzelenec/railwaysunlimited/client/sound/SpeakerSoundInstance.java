package com.davzelenec.railwaysunlimited.client.sound;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.config.RUClientConfig;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;

import net.minecraft.Util;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.SoundBufferLibrary;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.valueproviders.ConstantFloat;

/**
 * Plays one sound file from the cache, streamed and decoded on the fly, on the Voice/Speech volume slider. In the
 * world it is heard from whichever of its speakers is loudest for the player (each speaker of a group or train),
 * following moving carriages: full volume near a speaker, fading out towards its range.
 */
public class SpeakerSoundInstance extends AbstractTickableSoundInstance {
	private static final SoundEvent EVENT = SoundEvent.createVariableRangeEvent(RailwaysUnlimited.asResource("speaker"));

	private static final AudioStream SILENCE = new AudioStream() {
		@Override
		public javax.sound.sampled.AudioFormat getFormat() {
			return new javax.sound.sampled.AudioFormat(22050, 16, 1, true, false);
		}

		@Override
		public java.nio.ByteBuffer read(int size) {
			return null;
		}

		@Override
		public void close() {}
	};

	private final Path file;
	/** The file's path in the library, for its volume. */
	private final String path;
	private final int range;
	private List<Emitter> emitters = List.of();
	private String channel = "";
	/** How much each speaker pulls the sound to itself now (shares adding up to 1), eased from tick to tick. */
	private Map<Emitter, Double> pull = new HashMap<>();
	/** Part of the way to its new share a speaker's pull goes each tick: about half a second to settle. */
	private static final double EASE = 0.25;

	/** A sound heard from the given speakers. */
	public static SpeakerSoundInstance from(String path, Path file, String channel, List<Emitter> emitters) {
		int range = 4;
		for (Emitter e : emitters)
			range = Math.max(range, e.range());
		SpeakerSoundInstance sound = new SpeakerSoundInstance(path, file, range);
		sound.emitters = List.copyOf(emitters);
		sound.channel = channel;
		sound.attenuation = Attenuation.NONE;
		sound.place();
		return sound;
	}

	/** A preview heard as if in the player's ears (the sound browser). */
	public static SpeakerSoundInstance preview(String path, Path file) {
		SpeakerSoundInstance sound = new SpeakerSoundInstance(path, file, 16);
		sound.relative = true;
		sound.attenuation = Attenuation.NONE;
		return sound;
	}

	private SpeakerSoundInstance(String path, Path file, int range) {
		super(EVENT, SoundSource.VOICE, SoundInstance.createUnseededRandom());
		this.file = file;
		this.path = path;
		this.range = range;
		this.volume = 1;
		this.pitch = 1;
		this.looping = false;
	}

	@Override
	public WeighedSoundEvents resolve(SoundManager manager) {
		sound = new Sound(getLocation(), ConstantFloat.of(1), ConstantFloat.of(1), 1, Sound.Type.FILE, true, false,
			range);
		return new WeighedSoundEvents(getLocation(), null);
	}

	@Override
	public CompletableFuture<AudioStream> getStream(SoundBufferLibrary buffers, Sound sound, boolean looping) {
		return CompletableFuture.supplyAsync(() -> {
			try {
				return AudioDecoders.open(file, () -> ClientSoundCache.volume(path) / 100.0);
			} catch (IOException | RuntimeException e) {
				// a silent stream lets the channel finish normally instead of hanging on a failed future
				RailwaysUnlimited.LOGGER.warn("Cannot play speaker sound {}: {}", file.getFileName(), e.getMessage());
				return SILENCE;
			}
		}, Util.backgroundExecutor());
	}

	/** Silent at first when out of range: it must still start, to be heard once the player comes closer. */
	@Override
	public boolean canStartSilent() {
		return true;
	}

	@Override
	public void tick() {
		if (!emitters.isEmpty())
			place();
	}

	/**
	 * Places the sound between the speakers the player hears, each pulling by how close it is (nearer pulls more),
	 * so walking from one to another moves it smoothly instead of jumping; the volume is that of the loudest one.
	 * The pull of each speaker eases towards its new value over a few ticks, so a step across never makes the
	 * sound jump, and positions are read fresh, so speakers on a moving train are followed without lag.
	 */
	private void place() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null)
			return;
		Vec3 ear = mc.player.getEyePosition();
		float best = 0;
		double total = 0;
		Map<Emitter, Double> target = new HashMap<>();
		Map<Emitter, Vec3> at = new HashMap<>();
		Emitter nearest = null;
		double nearestDistance = 0;
		for (Emitter emitter : emitters) {
			Vec3 pos = position(mc.level, emitter);
			if (pos == null)
				continue;
			at.put(emitter, pos);
			double distance = pos.distanceTo(ear);
			float gain = Emitter.gain(distance, emitter.range());
			best = Math.max(best, gain);
			if (nearest == null || distance < nearestDistance) {
				nearest = emitter;
				nearestDistance = distance;
			}
			if (gain > 0) {
				double weight = gain / Math.max(1, distance * distance);
				target.put(emitter, weight);
				total += weight;
			}
		}
		volume = best * SpeakerDucking.factor(channel);
		if (at.isEmpty())
			return;
		if (total == 0) { // out of everyone's range (silent): the nearest, ready for when the player comes closer
			target.put(nearest, 1.0);
			total = 1;
		}
		// ease every speaker's share towards its new one (all at once the first time)
		boolean first = pull.isEmpty();
		Map<Emitter, Double> eased = new HashMap<>();
		double sum = 0;
		for (Emitter emitter : at.keySet()) {
			double goal = target.getOrDefault(emitter, 0.0) / total;
			double now = first ? goal : pull.getOrDefault(emitter, 0.0);
			now += (goal - now) * EASE;
			if (now > 1e-4) {
				eased.put(emitter, now);
				sum += now;
			}
		}
		pull = eased;
		if (sum == 0)
			return;
		double px = 0, py = 0, pz = 0;
		for (Map.Entry<Emitter, Double> e : eased.entrySet()) {
			Vec3 pos = at.get(e.getKey());
			px += pos.x * e.getValue() / sum;
			py += pos.y * e.getValue() / sum;
			pz += pos.z * e.getValue() / sum;
		}
		boolean direction = RUClientConfig.SPEAKER_DIRECTION.get();
		relative = !direction;
		if (direction) {
			x = px;
			y = py;
			z = pz;
		} else {
			x = y = z = 0;
		}
	}

	@Nullable
	static Vec3 position(ClientLevel level, Emitter emitter) {
		Vec3 center = Vec3.atCenterOf(emitter.pos());
		if (emitter.entity() == Emitter.WORLD)
			return center;
		return level.getEntity(emitter.entity()) instanceof AbstractContraptionEntity carriage
			? carriage.toGlobalVector(center, 1) : null;
	}
}
