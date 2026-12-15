package com.davzelenec.railwaysunlimited.speaker.train;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.davzelenec.railwaysunlimited.DataVersion;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * What the speakers on each train have announced and is still going on, kept with the world: loading it again, a
 * train is not announced once more for the same event. Taken from {@link TrainSpeakers} each time the world is saved.
 */
public class AnnouncedTrains extends SavedData {
	private static final String NAME = "railways_unlimited_announced_trains";
	private static final Factory<AnnouncedTrains> FACTORY = new Factory<>(AnnouncedTrains::new, AnnouncedTrains::load,
		null);

	/** As loaded: each train's announcements, taken by its speakers when they first look. */
	private final Map<UUID, Set<String>> loaded = new HashMap<>();

	public static AnnouncedTrains get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	/** What the train had announced when the world was saved (once; empty after). */
	Set<String> take(UUID train) {
		Set<String> fired = loaded.remove(train);
		return fired == null ? new HashSet<>() : fired;
	}

	@Override
	public boolean isDirty() {
		return true; // the trains' state lives in TrainSpeakers: written each time the world is saved
	}

	private static AnnouncedTrains load(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.read(tag, "announced trains");
		AnnouncedTrains data = new AnnouncedTrains();
		CompoundTag trains = tag.getCompound("Trains");
		for (String key : trains.getAllKeys()) {
			Set<String> fired = new HashSet<>();
			for (Tag t : trains.getList(key, Tag.TAG_STRING))
				fired.add(t.getAsString());
			try {
				data.loaded.put(UUID.fromString(key), fired);
			} catch (IllegalArgumentException ignored) {
				// not a train id
			}
		}
		return data;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.write(tag);
		Map<UUID, Set<String>> all = new HashMap<>(loaded); // trains not looked at yet keep theirs
		all.putAll(TrainSpeakers.announced());
		CompoundTag trains = new CompoundTag();
		all.forEach((id, fired) -> {
			if (fired.isEmpty() || !com.simibubi.create.Create.RAILWAYS.trains.containsKey(id))
				return; // nothing going on, or the train is gone
			ListTag list = new ListTag();
			for (String key : fired)
				list.add(StringTag.valueOf(key));
			trains.put(id.toString(), list);
		});
		tag.put("Trains", trains);
		return tag;
	}
}
