package com.davzelenec.railwaysunlimited.client.sound;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;

import javax.sound.sampled.AudioFormat;
import javax.sound.sampled.AudioInputStream;
import javax.sound.sampled.AudioSystem;
import javax.sound.sampled.UnsupportedAudioFileException;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.BufferUtils;

import com.davzelenec.railwaysunlimited.config.RUClientConfig;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;

import net.minecraft.client.sounds.AudioStream;
import net.minecraft.client.sounds.JOrbisAudioStream;

/**
 * Opens OGG, WAV and MP3 files as Minecraft audio streams of 16-bit mono PCM. Mono matters: OpenAL only places mono
 * sound in the world, a stereo file would be heard at full volume everywhere.
 */
public final class AudioDecoders {
	private AudioDecoders() {}

	public static AudioStream open(Path file) throws IOException {
		InputStream in = new BufferedInputStream(Files.newInputStream(file), 65536);
		try {
			AudioStream stream = switch (SoundEntry.extensionOf(file.getFileName().toString())) {
				case "ogg" -> new JOrbisAudioStream(in);
				case "wav" -> wav(in);
				case "mp3" -> mp3(in);
				default -> throw new IOException("Unsupported sound file " + file.getFileName());
			};
			return new GainStream(stream.getFormat().getChannels() == 1 ? stream : new MonoStream(stream));
		} catch (IOException | RuntimeException e) {
			in.close();
			throw e;
		}
	}

	private static AudioStream wav(InputStream in) throws IOException {
		try {
			AudioInputStream source = AudioSystem.getAudioInputStream(in);
			AudioFormat format = source.getFormat();
			if (format.getChannels() < 1 || format.getChannels() > 2)
				throw new IOException("Only mono and stereo WAV files are supported");
			AudioFormat pcm = new AudioFormat(AudioFormat.Encoding.PCM_SIGNED, format.getSampleRate(), 16,
				format.getChannels(), format.getChannels() * 2, format.getSampleRate(), false);
			if (!format.matches(pcm))
				source = AudioSystem.getAudioInputStream(pcm, source);
			return new PcmStream(source, pcm, false);
		} catch (UnsupportedAudioFileException | IllegalArgumentException e) {
			throw new IOException("Unsupported WAV file: " + e.getMessage(), e);
		}
	}

	private static AudioStream mp3(InputStream in) throws IOException {
		fr.delthas.javamp3.Sound sound = new fr.delthas.javamp3.Sound(in);
		AudioFormat format = sound.getAudioFormat();
		AudioFormat pcm = new AudioFormat(format.getSampleRate(), 16, format.getChannels(), true, false);
		return new PcmStream(sound, pcm, format.isBigEndian());
	}

	/** 16-bit signed PCM from an input stream; byte-swapped when the source is big-endian. */
	private static final class PcmStream implements AudioStream {
		private final InputStream in;
		private final AudioFormat format;
		private final boolean swap;

		PcmStream(InputStream in, AudioFormat format, boolean swap) {
			this.in = in;
			this.format = format;
			this.swap = swap;
		}

		@Override
		public AudioFormat getFormat() {
			return format;
		}

		@Nullable
		@Override
		public ByteBuffer read(int size) throws IOException {
			int frame = format.getFrameSize();
			byte[] bytes = new byte[Math.max(frame, size - size % frame)];
			int filled = 0;
			while (filled < bytes.length) {
				int n = in.read(bytes, filled, bytes.length - filled);
				if (n < 0)
					break;
				filled += n;
			}
			filled -= filled % frame;
			if (filled == 0)
				return null;
			if (swap)
				for (int i = 0; i + 1 < filled; i += 2) {
					byte b = bytes[i];
					bytes[i] = bytes[i + 1];
					bytes[i + 1] = b;
				}
			ByteBuffer buffer = BufferUtils.createByteBuffer(filled);
			buffer.put(bytes, 0, filled).flip();
			return buffer;
		}

		@Override
		public void close() throws IOException {
			in.close();
		}
	}

	/** Averages the channels of 16-bit little-endian PCM into one. */
	/**
	 * Applies the player's speaker volume to 16-bit mono PCM, read anew for each chunk so changes apply while
	 * playing. Minecraft caps a sound's own volume at 100 %, so louder than recorded has to happen here.
	 */
	private static final class GainStream implements AudioStream {
		private final AudioStream inner;

		GainStream(AudioStream inner) {
			this.inner = inner;
		}

		@Override
		public AudioFormat getFormat() {
			return inner.getFormat();
		}

		@Nullable
		@Override
		public ByteBuffer read(int size) throws IOException {
			ByteBuffer in = inner.read(size);
			float gain = RUClientConfig.speakerGain();
			if (in == null || gain == 1)
				return in;
			in.order(ByteOrder.LITTLE_ENDIAN);
			ByteBuffer out = BufferUtils.createByteBuffer(in.remaining() & ~1).order(ByteOrder.LITTLE_ENDIAN);
			while (in.remaining() >= 2)
				out.putShort((short) Math.clamp(Math.round(in.getShort() * gain), Short.MIN_VALUE, Short.MAX_VALUE));
			return out.flip();
		}

		@Override
		public void close() throws IOException {
			inner.close();
		}
	}

	private static final class MonoStream implements AudioStream {
		private final AudioStream inner;
		private final int channels;
		private final AudioFormat format;

		MonoStream(AudioStream inner) {
			this.inner = inner;
			AudioFormat source = inner.getFormat();
			this.channels = source.getChannels();
			this.format = new AudioFormat(source.getSampleRate(), 16, 1, true, false);
		}

		@Override
		public AudioFormat getFormat() {
			return format;
		}

		@Nullable
		@Override
		public ByteBuffer read(int size) throws IOException {
			ByteBuffer in = inner.read(size * channels);
			if (in == null || !in.hasRemaining())
				return null;
			in.order(ByteOrder.LITTLE_ENDIAN);
			int frames = in.remaining() / (2 * channels);
			ByteBuffer out = BufferUtils.createByteBuffer(frames * 2).order(ByteOrder.LITTLE_ENDIAN);
			for (int f = 0; f < frames; f++) {
				int sum = 0;
				for (int c = 0; c < channels; c++)
					sum += in.getShort();
				out.putShort((short) (sum / channels));
			}
			return out.flip();
		}

		@Override
		public void close() throws IOException {
			inner.close();
		}
	}
}
