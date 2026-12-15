package com.davzelenec.railwaysunlimited.speaker.trigger;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.Broadcast;
import com.davzelenec.railwaysunlimited.speaker.SpeakerGroups;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;

/**
 * Watches the stations of one speaker and plays its announcements: a train approaching (seconds or blocks before
 * it arrives at this very station block; seconds counted over the stops before it too, so a train waiting one stop
 * earlier is told in time), the departure of a standing train coming close, and periodic ones. Each
 * rule fires once per train and event; every matching rule plays, one after another.
 */
public final class StationTriggers {
	/** How often the speakers look, in ticks; on the same ticks for all of them, so groups stay in step. */
	public static final int INTERVAL = 5;

	private final SpeakerBlockEntity speaker;
	/** Events already announced, still going on ("rule|train|station"); kept with the speaker. */
	private Set<String> fired = new HashSet<>();
	/**
	 * As loaded with the world: kept for {@link #RESTORED_TICKS} whatever is seen, as stations and trains may not be
	 * ready in the first looks, until the looks find them going on still.
	 */
	private Set<String> restored = Set.of();
	private long restoredUntil = -1;
	/** Last periodic slot seen per rule; the first look only remembers it, so loading does not announce. */
	private final Map<Integer, Long> periodicSlots = new HashMap<>();
	/** Announcements that came due so far, heard by anyone or not (the game tests count them). */
	private int cameDue;

	public StationTriggers(SpeakerBlockEntity speaker) {
		this.speaker = speaker;
	}

	/** What was announced is saved with the speaker: loading the world again, it is not told once more. */
	public void save(CompoundTag tag) {
		if (fired.isEmpty())
			return;
		ListTag list = new ListTag();
		for (String key : fired)
			list.add(StringTag.valueOf(key));
		tag.put("Announced", list);
	}

	public void load(CompoundTag tag) {
		fired = new HashSet<>();
		for (Tag t : tag.getList("Announced", Tag.TAG_STRING))
			fired.add(t.getAsString());
		restored = Set.copyOf(fired);
		restoredUntil = -1;
	}

	/** How long announcements loaded with the world are kept before they must be seen going on, in ticks. */
	public static final int RESTORED_TICKS = 100;

	/** Adds what was loaded with the world while it is new: see {@link #restored}. */
	public static Set<String> keepRestored(Set<String> stillGoing, Set<String> restored, long now, long[] until) {
		if (restored.isEmpty())
			return restored;
		if (until[0] < 0)
			until[0] = now + RESTORED_TICKS;
		if (now >= until[0])
			return Set.of();
		stillGoing.addAll(restored);
		return restored;
	}

	public void tick(ServerLevel level) {
		List<Rule> rules = speaker.rules();
		if (rules.isEmpty()) {
			if (!fired.isEmpty())
				speaker.setChanged();
			fired.clear();
			return;
		}
		// a speaker linked to no station: only periodic announcements (of either list), without station values
		List<Map<Variable, String>> due = new ArrayList<>();
		List<Rule> dueRules = new ArrayList<>();
		Set<String> stillGoing = new HashSet<>();
		boolean sender = SpeakerGroups.members(speaker).getFirst() == speaker;
		Set<String> delayStations = new HashSet<>();

		for (SpeakerBlockEntity.Link link : speaker.links()) {
			if (!level.isLoaded(link.station())
				|| !(level.getBlockEntity(link.station()) instanceof StationBlockEntity sbe))
				continue;
			GlobalStation station = sbe.getStation();
			if (station == null)
				continue;
			// trains on their way to this station block, or coming later by their schedule (stopping or waiting
			// elsewhere first): "N seconds before" counts the waits and trips between too
			boolean anySeconds = false;
			for (Rule rule : rules)
				anySeconds |= rule.enabled && rule.trigger.unit == Trigger.Unit.SECONDS
					&& (rule.trigger.type == Trigger.Type.STATION_TRAIN_APPROACHING
						|| rule.trigger.type == Trigger.Type.STATION_TRAIN_PASSING);
			TrainDelays delays = TrainDelays.get(level.getServer());
			for (Train train : Create.RAILWAYS.trains.values()) {
				if (train.invalid)
					continue;
				boolean heading = train.navigation.destination == station;
				TrainInfo.Ahead ahead = null;
				if (!heading) {
					if (!anySeconds || (ahead = TrainInfo.ahead(train, station, level, delays)) == null)
						continue;
				}
				// a waypoint ("Waypoint through Station") is passed, a normal stop is arrived at
				boolean passing = heading ? TrainInfo.waypoint(train) == station : ahead.passing();
				Trigger.Type type = passing ? Trigger.Type.STATION_TRAIN_PASSING : Trigger.Type.STATION_TRAIN_APPROACHING;
				int ticks = -2; // looked up only when a rule counts in seconds
				for (int r = 0; r < rules.size(); r++) {
					Rule rule = rules.get(r);
					if (!rule.enabled || rule.trigger.type != type)
						continue;
					String key = key(r, train, link.station(), passing ? "p" : "a");
					boolean close;
					if (rule.trigger.unit == Trigger.Unit.BLOCKS)
						close = heading && train.navigation.distanceToDestination <= rule.trigger.amount;
					else {
						if (ticks == -2)
							ticks = !heading ? ahead.ticks()
								: passing ? TrainInfo.ticksUntilPassing(train, station)
								: TrainInfo.ticksUntilArrival(train, station);
						close = ticks != TrainInfo.UNKNOWN && ticks <= rule.trigger.amount * 20;
					}
					if (fired.contains(key)) {
						stillGoing.add(key);
					} else if (close) {
						stillGoing.add(key);
						dueRules.add(rule);
						due.add(trainValues(station, link, train, ahead == null ? -1 : ahead.entry()));
					}
				}
			}
			// trains late on their way here (this or a later stop before their terminus); only the speaker that
			// sends looks, and a station is looked at once even when linked with several platforms
			boolean anyDelayRule = false;
			for (Rule rule : rules)
				anyDelayRule |= rule.enabled && rule.trigger.type == Trigger.Type.STATION_TRAIN_DELAYED;
			if (anyDelayRule && sender && delayStations.add(station.name))
				for (Train train : Create.RAILWAYS.trains.values()) {
					if (train.invalid || !TrainInfo.stopsAhead(train, station))
						continue;
					long seconds = TrainDelays.secondsAt(train, station);
					for (Rule rule : rules) {
						if (!rule.enabled || rule.trigger.type != Trigger.Type.STATION_TRAIN_DELAYED)
							continue;
						long stepped = TrainDelays.stepped(seconds, rule.trigger.amount);
						if (TrainDelays.tell(level.getServer(), train,
							TrainDelays.stationKey(station.name, SpeakerGroups.channel(speaker), rule.id), stepped)) {
							dueRules.add(rule);
							Map<Variable, String> values = trainValues(station, link, train);
							TrainDelays.putValues(values, stepped);
							due.add(values);
						}
					}
				}
			// a train standing here, waiting for its departure time
			Train present = station.getPresentTrain();
			if (present != null) {
				int ticks = -2;
				for (int r = 0; r < rules.size(); r++) {
					Rule rule = rules.get(r);
					if (!rule.enabled || rule.trigger.type != Trigger.Type.STATION_DEPARTURE_SOON)
						continue;
					String key = key(r, present, link.station(), "d");
					if (fired.contains(key)) {
						stillGoing.add(key);
						continue;
					}
					if (ticks == -2)
						ticks = TrainInfo.ticksUntilDeparture(present, level);
					if (ticks != TrainInfo.UNKNOWN && ticks <= rule.trigger.amount * 20) {
						stillGoing.add(key);
						dueRules.add(rule);
						due.add(trainValues(station, link, present));
					}
				}
			}
		}
		long[] until = { restoredUntil };
		restored = keepRestored(stillGoing, restored, level.getGameTime(), until);
		restoredUntil = until[0];
		if (!stillGoing.equals(fired))
			speaker.setChanged();
		fired = stillGoing;

		// periodic: once per speaker, with its first station
		long time = level.getGameTime();
		for (int r = 0; r < rules.size(); r++) {
			Rule rule = rules.get(r);
			if (!rule.enabled || !rule.trigger.type.periodic()) {
				periodicSlots.remove(r);
				continue;
			}
			long slot = time / (rule.trigger.amount * 20L);
			Long last = periodicSlots.put(r, slot);
			if (last != null && last != slot) {
				dueRules.add(rule);
				due.add(stationValues(level, firstLink()));
			}
		}

		cameDue += dueRules.size();
		if (!dueRules.isEmpty())
			play(level, dueRules, due);
	}

	/** How many announcements came due so far, whether anyone heard them or not. */
	public int cameDue() {
		return cameDue;
	}

	private static String key(int rule, Train train, BlockPos station, String event) {
		return rule + "|" + train.id + "|" + station.asLong() + "|" + event;
	}

	@org.jetbrains.annotations.Nullable
	private SpeakerBlockEntity.Link firstLink() {
		return speaker.links().isEmpty() ? null : speaker.links().getFirst();
	}

	/** The station and platform of a link; none without one (a speaker linked to no station). */
	private Map<Variable, String> stationValues(ServerLevel level,
		@org.jetbrains.annotations.Nullable SpeakerBlockEntity.Link link) {
		Map<Variable, String> values = new EnumMap<>(Variable.class);
		if (link == null)
			return values;
		String name = speaker.stationName(link.station());
		if (name != null)
			values.put(Variable.STATION_NAME, name);
		if (link.platform() > 0)
			values.put(Variable.PLATFORM, String.valueOf(link.platform()));
		return values;
	}

	private static Map<Variable, String> trainValues(GlobalStation station, SpeakerBlockEntity.Link link,
		Train train) {
		return trainValues(station, link, train, -1);
	}

	/** {@code entry}: the schedule entry of this station, for a train still coming from further away (else -1). */
	private static Map<Variable, String> trainValues(GlobalStation station, SpeakerBlockEntity.Link link,
		Train train, int entry) {
		Map<Variable, String> values = new EnumMap<>(Variable.class);
		values.put(Variable.STATION_NAME, station.name);
		if (link.platform() > 0)
			values.put(Variable.PLATFORM, String.valueOf(link.platform()));
		values.put(Variable.TRAIN_NAME, TrainInfo.name(train));
		values.put(Variable.DESTINATION, TrainInfo.destination(train));
		values.put(Variable.NEXT_STATION, entry < 0 ? TrainInfo.nextStation(train) : TrainInfo.nextStation(train, entry));
		TrainDelays.putValues(values, TrainDelays.secondsAt(train, station));
		com.davzelenec.railwaysunlimited.compat.Navigator.putTimes(values, train.id, station.name);
		com.davzelenec.railwaysunlimited.compat.Navigator.putLine(values, train.id, station.name);
		return values;
	}

	/**
	 * Plays every due rule whose conditions hold, queued one after another. Every speaker of a group watches (so
	 * any of them can take over), but only the first loaded one sends: heard once, from the nearest speaker.
	 */
	private void play(ServerLevel level, List<Rule> rules, List<Map<Variable, String>> values) {
		if (SpeakerGroups.members(speaker).getFirst() != speaker)
			return;
		List<Broadcast.Source> sources = SpeakerGroups.sources(speaker);
		if (!Broadcast.anyoneListening(sources))
			return;
		Set<String> files = new HashSet<>();
		for (SoundEntry entry : ServerSoundLibrary.entries())
			files.add(entry.path());
		var functions = FunctionLibrary.get(level.getServer()).functions();
		var pauses = RUServerConfig.pausePresets();
		String channel = SpeakerGroups.channel(speaker);
		// jingles know only what the speaker knows itself: its (first) station and platform
		Announcer own = new Announcer(stationValues(level, firstLink()), functions, files, pauses);
		for (int i = 0; i < rules.size(); i++) {
			Announcer announcer = new Announcer(values.get(i), functions, files, pauses);
			if (announcer.matches(rules.get(i)))
				Broadcast.send(channel, sources,
					Broadcast.Announcement.of(announcer, rules.get(i), own, speaker.jingles()), true);
		}
	}
}
