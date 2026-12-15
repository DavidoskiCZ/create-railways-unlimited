package com.davzelenec.railwaysunlimited.speaker.sound;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload.Clip;
import com.davzelenec.railwaysunlimited.speaker.Emitter;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

/**
 * A channel's {@link SpeakerChannel.Snapshot} as NBT, kept with a single player world. Speakers are written and read
 * by the caller: a speaker on a train is found again by its train, which gets a new entity when the world loads.
 */
public final class SavedQueue {
	private SavedQueue() {}

	/** Null when a speaker can't be written ({@code emitter} returns null): the channel is not kept. */
	@Nullable
	public static CompoundTag write(SpeakerChannel.Snapshot snapshot, Function<Emitter, CompoundTag> emitter) {
		CompoundTag tag = new CompoundTag();
		tag.putLong("Pending", snapshot.pending());
		ListTag parts = new ListTag();
		for (SpeakerChannel.SavedPart part : snapshot.parts()) {
			CompoundTag p = new CompoundTag();
			p.putString("Kind", part.kind());
			p.putInt("Next", part.next());
			ListTag emitters = new ListTag();
			for (Emitter e : part.emitters()) {
				CompoundTag t = emitter.apply(e);
				if (t == null)
					return null;
				emitters.add(t);
			}
			p.put("Emitters", emitters);
			ListTag paths = new ListTag();
			for (String path : part.clip().paths())
				paths.add(StringTag.valueOf(path));
			p.put("Paths", paths);
			p.putIntArray("Pauses", part.clip().pauses());
			parts.add(p);
		}
		tag.put("Parts", parts);
		return tag;
	}

	/** Null when a speaker can't be read (yet: {@code emitter} returns null). */
	@Nullable
	public static SpeakerChannel.Snapshot read(CompoundTag tag, Function<CompoundTag, Emitter> emitter) {
		List<SpeakerChannel.SavedPart> parts = new ArrayList<>();
		for (Tag t : tag.getList("Parts", Tag.TAG_COMPOUND)) {
			CompoundTag p = (CompoundTag) t;
			List<Emitter> emitters = new ArrayList<>();
			for (Tag e : p.getList("Emitters", Tag.TAG_COMPOUND)) {
				Emitter read = emitter.apply((CompoundTag) e);
				if (read == null)
					return null;
				emitters.add(read);
			}
			List<String> paths = new ArrayList<>();
			for (Tag path : p.getList("Paths", Tag.TAG_STRING))
				paths.add(path.getAsString());
			List<Integer> pauses = new ArrayList<>();
			for (int pause : p.getIntArray("Pauses"))
				pauses.add(pause);
			parts.add(new SpeakerChannel.SavedPart(p.getString("Kind"), List.copyOf(emitters),
				new Clip(List.copyOf(paths), List.copyOf(pauses)), p.getInt("Next")));
		}
		return new SpeakerChannel.Snapshot(parts, tag.getLong("Pending"));
	}

	/** A speaker's place and range; where it is (a block, or the block of a train's carriage) is up to the caller. */
	public static CompoundTag writeEmitter(Emitter emitter) {
		CompoundTag tag = new CompoundTag();
		tag.putLong("Pos", emitter.pos().asLong());
		tag.putInt("Range", emitter.range());
		return tag;
	}

	/** A speaker on a block, or on the carriage of entity {@code entity}. */
	public static Emitter readEmitter(CompoundTag tag, int entity) {
		return new Emitter(entity, BlockPos.of(tag.getLong("Pos")), tag.getInt("Range"));
	}
}
