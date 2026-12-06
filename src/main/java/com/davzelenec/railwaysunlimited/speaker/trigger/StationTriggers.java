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
import net.minecraft.server.level.ServerLevel;

/**
 * Watches the stations of one speaker and plays its announcements: a train approaching (seconds or blocks before
 * it arrives at this very station block), the departure of a standing train coming close, and periodic ones. Each
 * rule fires once per train and event; every matching rule plays, one after another.
 */
public final class StationTriggers {
	/** How often the speakers look, in ticks; on the same ticks for all of them, so groups stay in step. */
	public static final int INTERVAL = 5;

	private final SpeakerBlockEntity speaker;
	/** Events already announced, still going on ("rule|train|station"). */
	private Set<String> fired = new HashSet<>();
	/** Last periodic slot seen per rule; the first look only remembers it, so loading does not announce. */
	private final Map<Integer, Long> periodicSlots = new HashMap<>();

	public StationTriggers(SpeakerBlockEntity speaker) {
		this.speaker = speaker;
	}

	public void tick(ServerLevel level) {
		List<Rule> rules = speaker.rules();
		if (rules.isEmpty() || speaker.links().isEmpty()) {
			fired.clear();
			return;
		}
		List<Map<Variable, String>> due = new ArrayList<>();
		List<Rule> dueRules = new ArrayList<>();
		Set<String> stillGoing = new HashSet<>();

		for (SpeakerBlockEntity.Link link : speaker.links()) {
			if (!level.isLoaded(link.station())
				|| !(level.getBlockEntity(link.station()) instanceof StationBlockEntity sbe))
				continue;
			GlobalStation station = sbe.getStation();
			if (station == null)
				continue;
			// trains on their way to this station block
			for (Train train : Create.RAILWAYS.trains.values()) {
				if (train.invalid || train.navigation.destination != station)
					continue;
				int ticks = -2; // looked up only when a rule counts in seconds
				for (int r = 0; r < rules.size(); r++) {
					Rule rule = rules.get(r);
					if (!rule.enabled || rule.trigger.type != Trigger.Type.STATION_TRAIN_APPROACHING)
						continue;
					String key = key(r, train, link.station(), "a");
					boolean close;
					if (rule.trigger.unit == Trigger.Unit.BLOCKS)
						close = train.navigation.distanceToDestination <= rule.trigger.amount;
					else {
						if (ticks == -2)
							ticks = TrainInfo.ticksUntilArrival(train, station);
						close = ticks != TrainInfo.UNKNOWN && ticks <= rule.trigger.amount * 20;
					}
					if (fired.contains(key)) {
						stillGoing.add(key);
					} else if (close) {
						stillGoing.add(key);
						dueRules.add(rule);
						due.add(trainValues(station, link, train));
					}
				}
			}
			// trains that will run through this station block without stopping
			if (hasPassingRules(rules)) {
				long time = level.getGameTime();
				for (Train train : Create.RAILWAYS.trains.values()) {
					if (train.invalid || train.graph == null || train.navigation.destination == station)
						continue;
					TrainLookahead.Passing passing = null;
					for (TrainLookahead.Passing p : TrainLookahead.passing(train, time))
						if (p.station() == station) {
							passing = p;
							break;
						}
					if (passing == null)
						continue;
					int ticks = -2;
					for (int r = 0; r < rules.size(); r++) {
						Rule rule = rules.get(r);
						if (!rule.enabled || rule.trigger.type != Trigger.Type.STATION_TRAIN_PASSING)
							continue;
						String key = key(r, train, link.station(), "p");
						boolean close;
						if (rule.trigger.unit == Trigger.Unit.BLOCKS)
							close = passing.distance() <= rule.trigger.amount;
						else {
							if (ticks == -2)
								ticks = TrainLookahead.ticksFor(train, passing.distance());
							close = ticks != TrainInfo.UNKNOWN && ticks <= rule.trigger.amount * 20;
						}
						if (fired.contains(key)) {
							stillGoing.add(key);
						} else if (close) {
							stillGoing.add(key);
							dueRules.add(rule);
							due.add(trainValues(station, link, train));
						}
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
		fired = stillGoing;

		// periodic: once per speaker, with its first station
		long time = level.getGameTime();
		for (int r = 0; r < rules.size(); r++) {
			Rule rule = rules.get(r);
			if (!rule.enabled || rule.trigger.type != Trigger.Type.STATION_PERIODIC) {
				periodicSlots.remove(r);
				continue;
			}
			long slot = time / (rule.trigger.amount * 20L);
			Long last = periodicSlots.put(r, slot);
			if (last != null && last != slot) {
				dueRules.add(rule);
				due.add(stationValues(level, speaker.links().getFirst()));
			}
		}

		if (!dueRules.isEmpty())
			play(level, dueRules, due);
	}

	private static boolean hasPassingRules(List<Rule> rules) {
		for (Rule rule : rules)
			if (rule.enabled && rule.trigger.type == Trigger.Type.STATION_TRAIN_PASSING)
				return true;
		return false;
	}

	private static String key(int rule, Train train, BlockPos station, String event) {
		return rule + "|" + train.id + "|" + station.asLong() + "|" + event;
	}

	private Map<Variable, String> stationValues(ServerLevel level, SpeakerBlockEntity.Link link) {
		Map<Variable, String> values = new EnumMap<>(Variable.class);
		String name = speaker.stationName(link.station());
		if (name != null)
			values.put(Variable.STATION_NAME, name);
		if (link.platform() > 0)
			values.put(Variable.PLATFORM, String.valueOf(link.platform()));
		return values;
	}

	private static Map<Variable, String> trainValues(GlobalStation station, SpeakerBlockEntity.Link link,
		Train train) {
		Map<Variable, String> values = new EnumMap<>(Variable.class);
		values.put(Variable.STATION_NAME, station.name);
		if (link.platform() > 0)
			values.put(Variable.PLATFORM, String.valueOf(link.platform()));
		values.put(Variable.TRAIN_NAME, TrainInfo.name(train));
		values.put(Variable.DESTINATION, TrainInfo.destination(train));
		values.put(Variable.NEXT_STATION, TrainInfo.nextStation(train));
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
		for (int i = 0; i < rules.size(); i++) {
			Announcer announcer = new Announcer(values.get(i), functions, files, pauses);
			if (announcer.matches(rules.get(i)))
				Broadcast.send(channel, sources, announcer.announce(rules.get(i)), true);
		}
	}
}
