package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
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
	/** Sound file (path in the sound library) played by the screen's test button; empty: a plain chime. */
	private String testSound = "";
	/** Station names, looked up on the server and sent along for the screen. */
	private final Map<BlockPos, String> names = new HashMap<>();
	private int nameCheckCooldown;

	public SpeakerBlockEntity(BlockPos pos, BlockState state) {
		super(RUBlocks.SPEAKER_BLOCK_ENTITY.get(), pos, state);
	}

	public List<Link> links() {
		return List.copyOf(links);
	}

	public int range() {
		return range;
	}

	public String testSound() {
		return testSound;
	}

	@Nullable
	public String stationName(BlockPos station) {
		return names.get(station);
	}

	/** Links the stations picked with the item; returns how many were too far away or no longer stations. */
	public int linkStations(List<BlockPos> stations) {
		int maxDistance = RUServerConfig.maxStationDistance();
		int rejected = 0;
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
		changed();
		return rejected;
	}

	/** Applies the screen's settings. Platforms are matched to the current links by position. */
	public void applySettings(int newRange, String newTestSound, Map<BlockPos, Integer> platforms) {
		range = Mth.clamp(newRange, RUServerConfig.MIN_RANGE, RUServerConfig.maxRange());
		testSound = newTestSound;
		links.replaceAll(link -> {
			Integer platform = platforms.get(link.station());
			return platform == null ? link : new Link(link.station(), Mth.clamp(platform, 0, MAX_PLATFORM));
		});
		changed();
	}

	public static void serverTick(Level level, BlockPos pos, BlockState state, SpeakerBlockEntity be) {
		if (--be.nameCheckCooldown > 0)
			return;
		be.nameCheckCooldown = 40;
		if (be.refreshNames())
			be.changed();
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
	}

	@Override
	protected void loadAdditional(CompoundTag tag, HolderLookup.Provider registries) {
		super.loadAdditional(tag, registries);
		range = tag.contains("Range") ? tag.getInt("Range") : RUServerConfig.DEFAULT_RANGE;
		testSound = tag.getString("TestSound");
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
		tag.putInt("Range", range);
		if (!testSound.isEmpty())
			tag.putString("TestSound", testSound);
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
