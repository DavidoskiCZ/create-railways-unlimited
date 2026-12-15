package com.davzelenec.railwaysunlimited.speaker;

import java.util.function.Supplier;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.DataVersion;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * The speaker announcements still to play in a single player world, kept with it: leaving the world in the middle
 * of one, it goes on when the world is played again. The queue lives in the client; each time the world is saved
 * (autosave too) this takes what the client has left to play from {@link #source}.
 */
public class SpeakerQueueData extends SavedData {
	private static final String NAME = "railways_unlimited_speaker_queue";
	private static final Factory<SpeakerQueueData> FACTORY = new Factory<>(SpeakerQueueData::new,
		SpeakerQueueData::load, null);

	/**
	 * What the client has left to play, by channel; null while it is not known (the world is still being joined:
	 * what was saved stays).
	 */
	@Nullable
	public static volatile Supplier<CompoundTag> source;

	private CompoundTag queue = new CompoundTag();

	public static SpeakerQueueData get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	/** What was saved, by channel. */
	public CompoundTag queue() {
		return queue.copy();
	}

	@Override
	public boolean isDirty() {
		return source != null; // asked from the client each time the world is saved
	}

	private static SpeakerQueueData load(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.read(tag, "speaker queue");
		SpeakerQueueData data = new SpeakerQueueData();
		data.queue = tag.getCompound("Queue");
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		Supplier<CompoundTag> from = source;
		CompoundTag now = from == null ? null : from.get();
		if (now != null)
			queue = now;
		DataVersion.write(tag);
		tag.put("Queue", queue);
		return tag;
	}
}
