package com.davzelenec.railwaysunlimited.speaker;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Speakers linked to the same stations form a group and share their announcements. The latest rules of each group
 * are kept here with a revision number; every speaker also keeps a copy, and on loading adopts the group's rules
 * when they are newer (it may have been unloaded while another speaker of the group was edited).
 */
public class SpeakerGroups extends SavedData {
	private static final String NAME = "railways_unlimited_speaker_groups";
	private static final Factory<SpeakerGroups> FACTORY = new Factory<>(SpeakerGroups::new, SpeakerGroups::load, null);

	private record Entry(long revision, ListTag rules) {}

	/** Loaded speakers by group, to update them right away. Server thread only. */
	private static final Map<String, Set<SpeakerBlockEntity>> loaded = new HashMap<>();

	private final Map<String, Entry> groups = new HashMap<>();
	private long lastRevision;

	public static SpeakerGroups get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	public static void clearLoaded() {
		loaded.clear();
	}

	/** Called when a speaker loads or its stations change. */
	public static void join(MinecraftServer server, SpeakerBlockEntity speaker) {
		String key = speaker.groupKey();
		if (key == null)
			return;
		loaded.computeIfAbsent(key, k -> new HashSet<>()).add(speaker);
		SpeakerGroups store = get(server);
		Entry entry = store.groups.get(key);
		if (entry != null && entry.revision > speaker.rulesRevision())
			speaker.adoptRules(Rule.readAll(entry.rules), entry.revision, false); // still loading: no update packet
		else if (!speaker.rules().isEmpty() && (entry == null || speaker.rulesRevision() > entry.revision))
			store.put(key, speaker.rulesRevision(), speaker.rules());
	}

	public static void leave(SpeakerBlockEntity speaker, @Nullable String key) {
		if (key == null)
			return;
		Set<SpeakerBlockEntity> members = loaded.get(key);
		if (members != null) {
			members.remove(speaker);
			if (members.isEmpty())
				loaded.remove(key);
		}
	}

	/** Saves rules edited on one speaker for its whole group. */
	public static void save(MinecraftServer server, SpeakerBlockEntity speaker, List<Rule> rules) {
		SpeakerGroups store = get(server);
		long revision = ++store.lastRevision;
		store.setDirty();
		String key = speaker.groupKey();
		if (key == null) {
			speaker.adoptRules(Rule.copyAll(rules), revision, true);
			return;
		}
		store.put(key, revision, rules);
		Set<SpeakerBlockEntity> members = new HashSet<>(loaded.getOrDefault(key, Set.of()));
		members.add(speaker);
		for (SpeakerBlockEntity member : members)
			if (!member.isRemoved())
				member.adoptRules(Rule.copyAll(rules), revision, true);
	}

	private void put(String key, long revision, List<Rule> rules) {
		groups.put(key, new Entry(revision, Rule.writeAll(rules)));
		lastRevision = Math.max(lastRevision, revision);
		setDirty();
	}

	private static SpeakerGroups load(CompoundTag tag, HolderLookup.Provider registries) {
		SpeakerGroups store = new SpeakerGroups();
		store.lastRevision = tag.getLong("LastRevision");
		CompoundTag groups = tag.getCompound("Groups");
		for (String key : groups.getAllKeys()) {
			CompoundTag g = groups.getCompound(key);
			store.groups.put(key, new Entry(g.getLong("Revision"), g.getList("Rules", Tag.TAG_COMPOUND)));
		}
		return store;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		tag.putLong("LastRevision", lastRevision);
		CompoundTag groups = new CompoundTag();
		this.groups.forEach((key, entry) -> {
			CompoundTag g = new CompoundTag();
			g.putLong("Revision", entry.revision);
			g.put("Rules", entry.rules);
			groups.put(key, g);
		});
		tag.put("Groups", groups);
		return tag;
	}
}
