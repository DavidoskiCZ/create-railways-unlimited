package com.davzelenec.railwaysunlimited.speaker;

import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;

/**
 * Speakers linked to the same stations form a group and share their announcements. The latest rules of each group
 * are kept here with a revision number; every speaker also keeps a copy, and on loading adopts the group's rules
 * when they are newer (it may have been unloaded while another speaker of the group was edited).
 */
public class SpeakerGroups extends SavedData {
	private static final String NAME = "railways_unlimited_speaker_groups";
	private static final Factory<SpeakerGroups> FACTORY = new Factory<>(SpeakerGroups::new, SpeakerGroups::load, null);

	/** {@code data} holds "Rules" and "Jingles". */
	private record Entry(long revision, CompoundTag data) {}

	/** Loaded speakers by group, to update them right away. Server thread only. */
	private static final Map<String, Set<SpeakerBlockEntity>> loaded = new HashMap<>();
	/** Loaded speakers linked to no station: their announcements live only in themselves. Server thread only. */
	private static final Set<SpeakerBlockEntity> alone = new HashSet<>();

	private final Map<String, Entry> groups = new HashMap<>();
	private long lastRevision;

	public static SpeakerGroups get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	public static void clearLoaded() {
		loaded.clear();
		alone.clear();
	}

	/** The loaded speakers linked to no station (not removed). */
	public static List<SpeakerBlockEntity> loadedAlone() {
		List<SpeakerBlockEntity> list = new ArrayList<>();
		for (SpeakerBlockEntity speaker : alone)
			if (!speaker.isRemoved())
				list.add(speaker);
		return list;
	}

	/** Called when a speaker loads or its stations change. */
	public static void join(MinecraftServer server, SpeakerBlockEntity speaker) {
		String key = speaker.groupKey();
		if (key == null) {
			alone.add(speaker);
			return;
		}
		alone.remove(speaker);
		loaded.computeIfAbsent(key, k -> new HashSet<>()).add(speaker);
		SpeakerGroups store = get(server);
		Entry entry = store.groups.get(key);
		if (entry != null && entry.revision > speaker.rulesRevision())
			speaker.adoptRules(Rule.readAll(entry.data.getList("Rules", Tag.TAG_COMPOUND)),
				Jingles.readFrom(entry.data), entry.revision, false); // still loading: no update packet
		else if ((!speaker.rules().isEmpty() || !speaker.jingles().isEmpty())
			&& (entry == null || speaker.rulesRevision() > entry.revision))
			store.put(key, speaker.rulesRevision(), speaker.rules(), speaker.jingles());
	}

	public static void leave(SpeakerBlockEntity speaker, @Nullable String key) {
		alone.remove(speaker);
		if (key == null)
			return;
		Set<SpeakerBlockEntity> members = loaded.get(key);
		if (members != null) {
			members.remove(speaker);
			if (members.isEmpty())
				loaded.remove(key);
		}
	}

	/** A new revision number, newer than any rules saved so far (also used for trains). */
	public static long nextRevision(MinecraftServer server) {
		SpeakerGroups store = get(server);
		store.setDirty();
		return ++store.lastRevision;
	}

	/** The loaded speakers of this speaker's group (itself included), in a stable order. */
	public static List<SpeakerBlockEntity> members(SpeakerBlockEntity speaker) {
		String key = speaker.groupKey();
		List<SpeakerBlockEntity> members = new ArrayList<>();
		if (key != null)
			for (SpeakerBlockEntity member : loaded.getOrDefault(key, Set.of()))
				if (!member.isRemoved() && member.getLevel() == speaker.getLevel())
					members.add(member);
		if (!members.contains(speaker))
			members.add(speaker);
		members.sort(Comparator.comparingLong(member -> member.getBlockPos().asLong()));
		return members;
	}

	/** Where the group's announcements are heard from: each of its loaded speakers. */
	public static List<Broadcast.Source> sources(SpeakerBlockEntity speaker) {
		List<Broadcast.Source> sources = new ArrayList<>();
		for (SpeakerBlockEntity member : members(speaker))
			if (member.getLevel() instanceof ServerLevel level)
				sources.add(new Broadcast.Source(level, member.getBlockPos().getCenter(),
					Emitter.block(member.getBlockPos(), member.range())));
		return sources;
	}

	/** Channel name of a group: announcements on one channel wait for each other. */
	public static String channel(SpeakerBlockEntity speaker) {
		String key = speaker.groupKey();
		return key != null ? "group|" + key : "speaker|" + speaker.getBlockPos().asLong();
	}

	/** The platform number a loaded station speaker gives this station block; 0 when none does. */
	public static int platform(ResourceKey<Level> dimension, BlockPos station) {
		for (Set<SpeakerBlockEntity> members : loaded.values())
			for (SpeakerBlockEntity member : members)
				if (member.getLevel() != null && member.getLevel().dimension() == dimension)
					for (SpeakerBlockEntity.Link link : member.links())
						if (link.station().equals(station) && link.platform() > 0)
							return link.platform();
		return 0;
	}

	/** Saves rules edited on one speaker for its whole group. */
	public static void save(MinecraftServer server, SpeakerBlockEntity speaker, List<Rule> rules, Jingles jingles) {
		SpeakerGroups store = get(server);
		long revision = nextRevision(server);
		String key = speaker.groupKey();
		if (key == null) {
			speaker.adoptRules(Rule.copyAll(rules), jingles.copy(), revision, true);
			return;
		}
		store.put(key, revision, rules, jingles);
		Set<SpeakerBlockEntity> members = new HashSet<>(loaded.getOrDefault(key, Set.of()));
		members.add(speaker);
		for (SpeakerBlockEntity member : members)
			if (!member.isRemoved())
				member.adoptRules(Rule.copyAll(rules), jingles.copy(), revision, true);
	}

	/** Every group's key and data ("Rules", "Jingles"), loaded or not. */
	public void forEachGroup(java.util.function.BiConsumer<String, CompoundTag> action) {
		groups.forEach((key, entry) -> action.accept(key, entry.data));
	}

	private void put(String key, long revision, List<Rule> rules, Jingles jingles) {
		CompoundTag data = new CompoundTag();
		data.put("Rules", Rule.writeAll(rules));
		data.put("Jingles", jingles.write());
		groups.put(key, new Entry(revision, data));
		lastRevision = Math.max(lastRevision, revision);
		setDirty();
	}

	private static SpeakerGroups load(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.read(tag, "speaker groups");
		SpeakerGroups store = new SpeakerGroups();
		store.lastRevision = tag.getLong("LastRevision");
		CompoundTag groups = tag.getCompound("Groups");
		for (String key : groups.getAllKeys()) {
			CompoundTag g = groups.getCompound(key);
			store.groups.put(key, new Entry(g.getLong("Revision"), g));
		}
		return store;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.write(tag);
		tag.putLong("LastRevision", lastRevision);
		CompoundTag groups = new CompoundTag();
		this.groups.forEach((key, entry) -> {
			CompoundTag g = new CompoundTag();
			g.putLong("Revision", entry.revision);
			g.put("Rules", entry.data.getList("Rules", Tag.TAG_COMPOUND));
			g.put("Jingles", entry.data.getCompound("Jingles"));
			groups.put(key, g);
		});
		tag.put("Groups", groups);
		return tag;
	}
}
