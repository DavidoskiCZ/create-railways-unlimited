package com.davzelenec.railwaysunlimited.client.sound;

import java.io.BufferedInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.DoubleSupplier;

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

	/** Opens a file to play; {@code fileGain} is the file's own volume (1 = as recorded), read for each chunk. */
	public static AudioStream open(Path file, DoubleSupplier fileGain) throws IOException {
		return new GainStream(openMono(file), fileGain);
	}

	/** How loud a recording is: its loudness while sounding (silence left out) in dBFS and its peak (0-1). */
	public record Loudness(double rmsDb, double peak) {}

	/**
	 * Measures a recording, for evening out volumes: the RMS of 50 ms windows louder than -50 dBFS (pauses and
	 * silence would make a sparse recording seem quiet), and the highest sample.
	 */
	public static Loudness measure(Path file) throws IOException {
		try (AudioStream stream = openMono(file)) {
			int window = Math.max(1, (int) (stream.getFormat().getSampleRate() / 20));
			double gate = Math.pow(10, -50 / 10.0);
			double windowSum = 0;
			int windowCount = 0;
			double keptSum = 0;
			long keptWindows = 0;
			double peak = 0;
			// Minecraft's OGG stream ends with empty chunks, not null: either ends the file. A limit of an hour of
			// sound keeps a broken file from running on forever.
			long samplesLeft = (long) stream.getFormat().getSampleRate() * 3600;
			ByteBuffer chunk;
			while ((chunk = stream.read(65536)) != null && chunk.hasRemaining() && samplesLeft > 0) {
				samplesLeft -= chunk.remaining() / 2;
				chunk.order(ByteOrder.LITTLE_ENDIAN);
				while (chunk.remaining() >= 2) {
					double sample = chunk.getShort() / 32768.0;
					peak = Math.max(peak, Math.abs(sample));
					windowSum += sample * sample;
					if (++windowCount == window) {
						double power = windowSum / window;
						if (power > gate) {
							keptSum += power;
							keptWindows++;
						}
						windowSum = 0;
						windowCount = 0;
					}
				}
			}
			double rms = keptWindows == 0 ? -100 : 10 * Math.log10(keptSum / keptWindows);
			return new Loudness(rms, peak);
		}
	}

	/** How long a recording plays, in milliseconds (decodes all of it; at most an hour is counted). */
	public static long lengthMillis(Path file) throws IOException {
		try (AudioStream stream = openMono(file)) {
			float rate = stream.getFormat().getSampleRate();
			long limit = (long) rate * 3600;
			long samples = 0;
			ByteBuffer chunk;
			// Minecraft's OGG stream ends with empty chunks, not null: either ends the file
			while ((chunk = stream.read(65536)) != null && chunk.hasRemaining() && samples < limit)
				samples += chunk.remaining() / 2;
			return (long) (samples * 1000.0 / rate);
		}
	}

	private static AudioStream openMono(Path file) throws IOException {
		InputStream in = new BufferedInputStream(Files.newInputStream(file), 65536);
		try {
			AudioStream stream = switch (SoundEntry.extensionOf(file.getFileName().toString())) {
				case "ogg" -> new JOrbisAudioStream(in);
				case "wav" -> wav(in);
				case "mp3" -> mp3(in);
				default -> throw new IOException("Unsupported sound file " + file.getFileName());
			};
			return stream.getFormat().getChannels() == 1 ? stream : new MonoStream(stream);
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
	 * Applies the player's speaker volume and the file's own volume to 16-bit mono PCM, read anew for each chunk so
	 * changes apply while playing. Minecraft caps a sound's own volume at 100 %, so louder than recorded has to
	 * happen here.
	 */
	private static final class GainStream implements AudioStream {
		private final AudioStream inner;
		private final DoubleSupplier fileGain;

		GainStream(AudioStream inner, DoubleSupplier fileGain) {
			this.inner = inner;
			this.fileGain = fileGain;
		}

		@Override
		public AudioFormat getFormat() {
			return inner.getFormat();
		}

		@Nullable
		@Override
		public ByteBuffer read(int size) throws IOException {
			ByteBuffer in = inner.read(size);
			float gain = (float) (RUClientConfig.speakerGain() * fileGain.getAsDouble());
			if (in == null || gain == 1)
				return in;
			// in place: each chunk is a fresh buffer of the decoder, and a new one per chunk would pile up native
			// memory until a full garbage collection freezes the game
			in.order(ByteOrder.LITTLE_ENDIAN);
			for (int i = in.position(); i + 1 < in.limit(); i += 2)
				in.putShort(i, (short) Math.clamp(Math.round(in.getShort(i) * gain), Short.MIN_VALUE,
					Short.MAX_VALUE));
			return in;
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
