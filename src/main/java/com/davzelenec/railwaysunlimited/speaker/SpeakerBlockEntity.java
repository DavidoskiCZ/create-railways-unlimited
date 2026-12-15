package com.davzelenec.railwaysunlimited.speaker;

import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.trigger.StationTriggers;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Settings of one speaker: the stations it announces for (with a platform number each) and how far it is heard.
 * Station positions are saved relative to the speaker, so schematics keep the links.
 */
public class SpeakerBlockEntity extends BlockEntity {
	/** One linked station block. Platform 0 means "no number". */
	public record Link(BlockPos station, int platform) {}

	public static final int MAX_PLATFORM = 99;

	private final List<Link> links = new ArrayList<>();
	private int range = RUServerConfig.DEFAULT_RANGE;
	/** Station names, looked up on the server and sent along for the screen. */
	private final Map<BlockPos, String> names = new HashMap<>();
	private int nameCheckCooldown;
	/** Server only: watches the linked stations for announcements. */
	private final StationTriggers triggers = new StationTriggers(this);
	private int clientVersion;
	/** Announcements of this speaker's group (a copy; see {@link SpeakerGroups}). */
	private List<Rule> rules = new ArrayList<>();
	private Jingles jingles = new Jingles();
	private long rulesRevision;
	/** The group this speaker is registered in, to leave it when the stations change. */
	@Nullable
	private String joinedGroup;

	public SpeakerBlockEntity(BlockPos pos, BlockState state) {
		super(RUBlocks.SPEAKER_BLOCK_ENTITY.get(), pos, state);
	}

	public List<Link> links() {
		return List.copyOf(links);
	}

	public int range() {
		return range;
	}

	/** Counts data updates received on the client, so an open screen can notice the server applied a change. */
	public int clientVersion() {
		return clientVersion;
	}

	public StationTriggers triggers() {
		return triggers;
	}

	public List<Rule> rules() {
		return rules;
	}

	public Jingles jingles() {
		return jingles;
	}

	public long rulesRevision() {
		return rulesRevision;
	}

	/** Takes over rules saved for the group (already copied for this speaker). */
	void adoptRules(List<Rule> newRules, Jingles newJingles, long revision, boolean notify) {
		rules = newRules;
		jingles = newJingles;
		rulesRevision = revision;
		if (notify)
			changed();
		else
			setChanged();
	}

	/**
	 * Speakers linked to the same set of stations share announcements; null for speakers without stations (on trains
	 * they will be grouped by train).
	 */
	@Nullable
	public String groupKey() {
		if (links.isEmpty() || level == null)
			return null;
		// asked several times per tick by every speaker of a group: kept until the links change
		if (groupKey != null)
			return groupKey;
		long[] stations = links.stream().mapToLong(link -> link.station().asLong()).sorted().toArray();
		StringBuilder key = new StringBuilder(level.dimension().location().toString());
		for (long station : stations)
			key.append('|').append(station);
		groupKey = key.toString();
		return groupKey;
	}

	/** {@link #groupKey()} as last worked out; null after the links changed. */
	private String groupKey;

	@Override
	public void onLoad() {
		super.onLoad();
		joinGroup();
	}

	@Override
	public void setRemoved() {
		super.setRemoved();
		SpeakerGroups.leave(this, joinedGroup);
		joinedGroup = null;
	}

	@Override
	public void onChunkUnloaded() {
		super.onChunkUnloaded();
		SpeakerGroups.leave(this, joinedGroup);
		joinedGroup = null;
	}

	private void joinGroup() {
		if (!(level instanceof ServerLevel serverLevel))
			return;
		SpeakerGroups.leave(this, joinedGroup);
		joinedGroup = groupKey();
		SpeakerGroups.join(serverLevel.getServer(), this);
	}

	@Nullable
	public String stationName(BlockPos station) {
		return names.get(station);
	}

	/** Links the stations picked with the item; returns how many were too far away or no longer stations. */
	public int linkStations(List<BlockPos> stations) {
		int maxDistance = RUServerConfig.maxStationDistance();
		int rejected = 0;
		groupKey = null;
		links.clear();
		for (BlockPos station : stations) {
			if (!station.closerThan(worldPosition, maxDistance)
				|| !(level != null && level.getBlockEntity(station) instanceof StationBlockEntity)) {
				rejected++;
				continue;
			}
			links.add(new Link(station.immutable(), 0));
		}
		refreshNames();
		joinGroup();
		changed();
		return rejected;
	}

	/** Applies copied settings; null parts are left as they are. Returns how many stations could not be linked. */
	public int paste(@Nullable Integer newRange, @Nullable List<BlockPos> stations,
		@Nullable Map<BlockPos, Integer> platforms) {
		int rejected = 0;
		if (stations != null) {
			rejected = linkStations(stations);
			if (platforms != null)
				links.replaceAll(link -> new Link(link.station(),
					Mth.clamp(platforms.getOrDefault(link.station(), 0), 0, MAX_PLATFORM)));
		}
		if (newRange != null)
			range = Mth.clamp(newRange, RUServerConfig.MIN_RANGE, RUServerConfig.maxRange());
		changed();
		return rejected;
	}

	/** Applies the screen's settings. Platforms are matched to the current links by position. */
	public void applySettings(int newRange, Map<BlockPos, Integer> platforms) {
		range = Mth.clamp(newRange, RUServerConfig.MIN_RANGE, RUServerConfig.maxRange());
		links.replaceAll(link -> {
			Integer platform = platforms.get(link.station());
			return platform == null ? link : new Link(link.station(), Mth.clamp(platform, 0, MAX_PLATFORM));
		});
		changed();
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, SpeakerBlockEntity be) {
		if (level instanceof ServerLevel serverLevel && level.getGameTime() % StationTriggers.INTERVAL == 0)
			be.triggers.tick(serverLevel);
		if (--be.nameCheckCooldown > 0)
			return;
		be.nameCheckCooldown = 40;
		boolean unlinked = be.unlinkMissingStations();
		if (be.refreshNames() || unlinked)
			be.changed();
	}

	/**
	 * Drops links to stations that were broken. Only checks loaded places: an unloaded station may still be there.
	 * The rules stay; without any station left the speaker keeps them on its own, outside any group.
	 */
	private boolean unlinkMissingStations() {
		if (level == null || level.isClientSide)
			return false;
		groupKey = null;
		boolean removed = links.removeIf(link -> level.isLoaded(link.station())
			&& !(level.getBlockEntity(link.station()) instanceof StationBlockEntity));
		if (removed)
			joinGroup();
		return removed;
	}

	/** Looks up the names of linked stations; true when any changed (a station was renamed or removed). */
	private boolean refreshNames() {
		if (level == null || level.isClientSide)
			return false;
		Map<BlockPos, String> fresh = new HashMap<>();
		for (Link link : links) {
			if (!level.isLoaded(link.station())) {
				String known = names.get(link.station());
				if (known != null)
					fresh.put(link.station(), known);
				continue;
			}
			if (level.getBlockEntity(link.station()) instanceof StationBlockEntity sbe) {
				GlobalStation station = sbe.getStation();
				if (station != null)
					fresh.put(link.station(), station.name);
			}
		}
		if (Objects.equals(fresh, names))
			return false;
		names.clear();
		names.putAll(fresh);
		return true;
	}

	private void changed() {
		setChanged();
		if (level != null && !level.isClientSide)
			level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), 3);
	}

	@Override
	protected void saveAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.saveAdditional(tag, registries);
		writeSettings(tag);
		triggers.save(tag);
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		DataVersion.read(tag, "speakers");
		// damaged data must not make a speaker heard across the world (or nowhere)
		range = tag.contains("Range")
			? Mth.clamp(tag.getInt("Range"), RUServerConfig.MIN_RANGE, RUServerConfig.ABSOLUTE_MAX_RANGE)
			: RUServerConfig.DEFAULT_RANGE;
		clientVersion++;
		rules = Rule.readAll(tag.getList("Rules", Tag.TAG_COMPOUND));
		jingles = Jingles.readFrom(tag);
		rulesRevision = tag.getLong("RulesRevision");
		triggers.load(tag);
		groupKey = null;
		links.clear();
		names.clear();
		for (Tag t : tag.getList("Stations", Tag.TAG_COMPOUND)) {
			CompoundTag entry = (CompoundTag) t;
			BlockPos station = NbtUtils.readBlockPos(entry, "Offset").map(worldPosition::offset).orElse(null);
			if (station == null)
				continue;
			links.add(new Link(station, entry.getInt("Platform")));
			if (entry.contains("Name"))
				names.put(station, entry.getString("Name"));
		}
	}

	private void writeSettings(CompoundTag tag) {
		DataVersion.write(tag);
		tag.putInt("Range", range);
		tag.put("Rules", Rule.writeAll(rules));
		tag.put("Jingles", jingles.write());
		tag.putLong("RulesRevision", rulesRevision);
		ListTag list = new ListTag();
		for (Link link : links) {
			CompoundTag entry = new CompoundTag();
			entry.put("Offset", NbtUtils.writeBlockPos(link.station().subtract(worldPosition)));
			entry.putInt("Platform", link.platform());
			String name = names.get(link.station());
			if (name != null)
				entry.putString("Name", name);
			list.add(entry);
		}
		tag.put("Stations", list);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		CompoundTag tag = super.getUpdateTag(registries);
		writeSettings(tag);
		return tag;
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
