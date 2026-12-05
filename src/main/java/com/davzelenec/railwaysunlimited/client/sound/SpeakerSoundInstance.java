package com.davzelenec.railwaysunlimited.client.sound;

import java.io.IOException;
import java.nio.file.Path;
import java.util.concurrent.CompletableFuture;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;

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
 * Plays one sound file from the cache, streamed and decoded on the fly. In the world it fades out linearly to
 * nothing at the speaker's range; on the Voice/Speech volume slider.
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

	/** A sound heard around a point in the world, up to {@code range} blocks away. */
	public static SpeakerSoundInstance at(Path file, double x, double y, double z, int range) {
		SpeakerSoundInstance sound = new SpeakerSoundInstance(file, range);
		sound.x = x;
		sound.y = y;
		sound.z = z;
		sound.attenuation = Attenuation.LINEAR;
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

	@Override
	public void tick() {
		// a fixed point for now; sounds on moving trains will follow their carriage
	}
}
