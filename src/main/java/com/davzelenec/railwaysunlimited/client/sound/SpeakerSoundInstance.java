package com.davzelenec.railwaysunlimited.client.sound;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import java.util.List;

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
	private final int range;
	private List<Emitter> emitters = List.of();
	private String channel = "";

	/** A sound heard from the given speakers. */
	public static SpeakerSoundInstance from(Path file, String channel, List<Emitter> emitters) {
		int range = 4;
		for (Emitter e : emitters)
			range = Math.max(range, e.range());
		SpeakerSoundInstance sound = new SpeakerSoundInstance(file, range);
		sound.emitters = List.copyOf(emitters);
		sound.channel = channel;
		sound.attenuation = Attenuation.NONE;
		sound.place();
		return sound;
	}

	/** A preview heard as if in the player's ears (the sound browser). */
	public static SpeakerSoundInstance preview(Path file) {
		SpeakerSoundInstance sound = new SpeakerSoundInstance(file, 16);
		sound.relative = true;
		sound.attenuation = Attenuation.NONE;
		return sound;
	}

	private SpeakerSoundInstance(Path file, int range) {
		super(EVENT, SoundSource.VOICE, SoundInstance.createUnseededRandom());
		this.file = file;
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
				return AudioDecoders.open(file);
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

	/** Moves the sound to the loudest speaker for the player and sets the volume from the distance. */
	private void place() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null)
			return;
		Vec3 ear = mc.player.getEyePosition();
		float best = 0;
		Vec3 where = null;
		for (Emitter emitter : emitters) {
			Vec3 at = position(mc.level, emitter);
			if (at == null)
				continue;
			float gain = Emitter.gain(at.distanceTo(ear), emitter.range());
			if (where == null || gain > best) {
				best = gain;
				where = at;
			}
		}
		volume = best * SpeakerDucking.factor(channel);
		if (where == null)
			return;
		boolean direction = RUClientConfig.SPEAKER_DIRECTION.get();
		relative = !direction;
		if (direction) {
			x = where.x;
			y = where.y;
			z = where.z;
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
