package com.davzelenec.railwaysunlimited.speaker.train;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.speaker.Broadcast;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlock;
import com.davzelenec.railwaysunlimited.speaker.SpeakerGroups;
import com.davzelenec.railwaysunlimited.speaker.rules.Announcer;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundEntry;
import com.davzelenec.railwaysunlimited.speaker.trigger.StationTriggers;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainInfo;
import com.simibubi.create.Create;
import com.simibubi.create.content.contraptions.Contraption;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.station.GlobalStation;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.level.levelgen.structure.templatesystem.StructureTemplate;
import net.minecraft.world.phys.Vec3;

/**
 * Speakers on trains. All speakers of one train form a group: they share their announcements (kept in each
 * speaker's block data inside its carriage, so they survive saving and disassembly), and the newest announcements
 * win when a train is assembled from speakers set up differently. Plays the train's announcements: approaching
 * its next stop, departure coming close, some time or distance after departing, and periodic ones. Only trains
 * driving by schedule announce.
 */
public final class TrainSpeakers {
	/** One speaker on a loaded carriage; {@code data} is the carriage's own copy of the block data. */
	public record Speaker(CarriageContraptionEntity carriage, BlockPos localPos, CompoundTag data) {
		public int range() {
			return Mth.clamp(data.contains("Range") ? data.getInt("Range") : RUServerConfig.DEFAULT_RANGE,
				RUServerConfig.MIN_RANGE, RUServerConfig.maxRange());
		}

		public Vec3 position() {
			return carriage.toGlobalVector(Vec3.atCenterOf(localPos), 1);
		}

		long revision() {
			return data.getLong("RulesRevision");
		}

		Broadcast.Source source() {
			return new Broadcast.Source((ServerLevel) carriage.level(), position(),
				new Emitter(carriage.getId(), localPos, range()));
		}
	}

	/** Speaker positions of each carriage, found once (a carriage's blocks do not change while assembled). */
	private static final Map<Contraption, List<BlockPos>> positions = new WeakHashMap<>();
	private static final Map<UUID, State> states = new HashMap<>();

	private TrainSpeakers() {}

	/** What each train's speakers have announced and is still going on, for saving with the world. */
	static Map<UUID, Set<String>> announced() {
		Map<UUID, Set<String>> announced = new HashMap<>();
		states.forEach((id, state) -> announced.put(id, Set.copyOf(state.fired)));
		return announced;
	}

	public static void clear() {
		positions.clear();
		states.clear();
	}

	public static void tick(MinecraftServer server) {
		if (server.overworld().getGameTime() % StationTriggers.INTERVAL != 0)
			return;
		Set<UUID> seen = new HashSet<>();
		for (Train train : Create.RAILWAYS.trains.values()) {
			if (train.invalid)
				continue;
			List<Speaker> speakers = speakers(train);
			if (speakers.isEmpty())
				continue;
			seen.add(train.id);
			unify(speakers);
			states.computeIfAbsent(train.id, id -> {
				State state = new State();
				state.fired = AnnouncedTrains.get(server).take(id); // as saved with the world
				state.restored = Set.copyOf(state.fired);
				return state;
			}).tick(server, train, speakers);
		}
		states.keySet().retainAll(seen);
	}

	/** The speakers on the loaded carriages of a train. Clears links to stations: on a train they mean nothing. */
	public static List<Speaker> speakers(Train train) {
		List<Speaker> speakers = new ArrayList<>();
		for (Carriage carriage : train.carriages) {
			CarriageContraptionEntity entity = carriage.anyAvailableEntity();
			if (entity == null || entity.getContraption() == null)
				continue;
			Contraption contraption = entity.getContraption();
			for (BlockPos pos : positions.computeIfAbsent(contraption, TrainSpeakers::find)) {
				StructureTemplate.StructureBlockInfo info = contraption.getBlocks().get(pos);
				if (info == null || info.nbt() == null)
					continue;
				if (!info.nbt().getList("Stations", Tag.TAG_COMPOUND).isEmpty())
					info.nbt().remove("Stations");
				speakers.add(new Speaker(entity, pos, info.nbt()));
			}
		}
		return speakers;
	}

	private static List<BlockPos> find(Contraption contraption) {
		List<BlockPos> found = new ArrayList<>();
		contraption.getBlocks().forEach((pos, info) -> {
			if (info.state().getBlock() instanceof SpeakerBlock)
				found.add(pos);
		});
		return found;
	}

	@Nullable
	public static Train trainOf(CarriageContraptionEntity carriage) {
		return carriage.trainId == null ? null : Create.RAILWAYS.trains.get(carriage.trainId);
	}

	@Nullable
	public static Speaker find(CarriageContraptionEntity carriage, BlockPos localPos) {
		Train train = trainOf(carriage);
		if (train == null)
			return null;
		for (Speaker speaker : speakers(train))
			if (speaker.carriage() == carriage && speaker.localPos().equals(localPos))
				return speaker;
		return null;
	}

	/** The newest announcements on the train go to all its speakers. */
	public static void unify(List<Speaker> speakers) {
		Speaker newest = speakers.getFirst();
		for (Speaker speaker : speakers)
			if (speaker.revision() > newest.revision())
				newest = speaker;
		for (Speaker speaker : speakers)
			if (speaker.revision() < newest.revision()) {
				speaker.data().put("Rules", newest.data().getList("Rules", Tag.TAG_COMPOUND).copy());
				speaker.data().put("Jingles", newest.data().getCompound("Jingles").copy());
				speaker.data().putLong("RulesRevision", newest.revision());
			}
	}

	/** Saves announcements edited on one speaker for all speakers of its train. */
	public static void saveRules(MinecraftServer server, Train train, List<Rule> rules, Jingles jingles) {
		long revision = SpeakerGroups.nextRevision(server);
		for (Speaker speaker : speakers(train)) {
			speaker.data().put("Rules", Rule.writeAll(rules));
			speaker.data().put("Jingles", jingles.write());
			speaker.data().putLong("RulesRevision", revision);
		}
	}

	public static String channel(Train train) {
		return "train|" + train.id;
	}

	public static List<Broadcast.Source> sources(List<Speaker> speakers) {
		List<Broadcast.Source> sources = new ArrayList<>();
		for (Speaker speaker : speakers)
			if (speaker.carriage().level() instanceof ServerLevel)
				sources.add(speaker.source());
		return sources;
	}

	/** Values a train knows about itself now; used by the triggers and by "Try" on a train. */
	public static Map<Variable, String> values(Train train) {
		Map<Variable, String> values = new EnumMap<>(Variable.class);
		values.put(Variable.TRAIN_NAME, TrainInfo.name(train));
		values.put(Variable.DESTINATION, TrainInfo.destination(train));
		GlobalStation current = train.getCurrentStation();
		GlobalStation next = train.navigation.destination;
		if (current != null) {
			// standing: this station, and the stop after it
			values.put(Variable.STATION_NAME, current.name);
			values.put(Variable.NEXT_STATION, TrainInfo.nextStation(train));
			putPlatform(values, current);
		} else if (next != null && TrainInfo.waypoint(train) != null) {
			// running through a waypoint: the next stop comes after it
			values.put(Variable.NEXT_STATION, TrainInfo.nextStation(train));
		} else if (next != null) {
			values.put(Variable.NEXT_STATION, next.name);
			putPlatform(values, next);
		}
		values.values().removeIf(String::isEmpty);
		TrainDelays.putValues(values, TrainDelays.seconds(train));
		// timetable times of the stop it stands in, else of the next one
		String stop = current != null ? current.name : values.get(Variable.NEXT_STATION);
		com.davzelenec.railwaysunlimited.compat.Navigator.putTimes(values, train.id, stop);
		com.davzelenec.railwaysunlimited.compat.Navigator.putLine(values, train.id, stop);
		return values;
	}

	private static void putPlatform(Map<Variable, String> values, GlobalStation station) {
		int platform = SpeakerGroups.platform(station.getBlockEntityDimension(), station.getBlockEntityPos());
		if (platform > 0)
			values.put(Variable.PLATFORM, String.valueOf(platform));
	}

	/** What one train has announced and where it has been. */
	private static final class State {
		private Set<String> fired = new HashSet<>();
		/** As loaded with the world, kept a while: see {@link StationTriggers#keepRestored}. */
		private Set<String> restored = Set.of();
		private final long[] restoredUntil = { -1 };
		private final Map<Integer, Long> periodicSlots = new HashMap<>();
		private long rulesRevision = -1;
		private List<Rule> rules = List.of();
		@Nullable
		private GlobalStation standingAt;
		@Nullable
		private GlobalStation departedFrom;
		private long departedAt;
		private double travelled;

		void tick(MinecraftServer server, Train train, List<Speaker> speakers) {
			Speaker first = speakers.getFirst();
			if (first.revision() != rulesRevision) {
				rulesRevision = first.revision();
				rules = Rule.readAll(first.data().getList("Rules", Tag.TAG_COMPOUND));
			}
			long now = server.overworld().getGameTime();
			GlobalStation current = train.getCurrentStation();
			if (current != null)
				departedFrom = null;
			else if (standingAt != null) {
				departedFrom = standingAt;
				departedAt = now;
				travelled = 0;
			} else if (departedFrom != null)
				travelled += Math.abs(train.speed) * StationTriggers.INTERVAL;
			standingAt = current;

			boolean scheduled = train.runtime.getSchedule() != null && !train.runtime.paused;
			if (rules.isEmpty() || !scheduled) {
				fired.clear();
				periodicSlots.clear();
				return;
			}

			List<Rule> due = new ArrayList<>();
			Set<String> stillGoing = new HashSet<>();
			GlobalStation destination = train.navigation.destination;
			// running through a waypoint ("Waypoint through Station"): passing, not arriving
			GlobalStation waypoint = TrainInfo.waypoint(train);
			Map<Integer, GlobalStation> passed = new HashMap<>();
			Map<Integer, Long> delays = new HashMap<>();
			long delay = -1;
			int arrival = -2;
			int departure = -2;
			for (int r = 0; r < rules.size(); r++) {
				Rule rule = rules.get(r);
				if (!rule.enabled)
					continue;
				Trigger t = rule.trigger;
				String key;
				boolean now_;
				switch (t.type) {
					case TRAIN_APPROACHING_STATION -> {
						if (current != null || destination == null || waypoint != null)
							continue;
						key = r + "|a|" + destination.id;
						if (t.unit == Trigger.Unit.BLOCKS)
							now_ = train.navigation.distanceToDestination <= t.amount;
						else {
							if (arrival == -2)
								arrival = TrainInfo.ticksUntilArrival(train, destination);
							now_ = arrival != TrainInfo.UNKNOWN && arrival <= t.amount * 20;
						}
					}
					case TRAIN_DEPARTURE_SOON -> {
						if (current == null)
							continue;
						key = r + "|d|" + current.id;
						if (departure == -2)
							departure = TrainInfo.ticksUntilDeparture(train, first.carriage().level());
						now_ = departure != TrainInfo.UNKNOWN && departure <= t.amount * 20;
					}
					case TRAIN_DEPARTED -> {
						if (departedFrom == null)
							continue;
						key = r + "|x|" + departedFrom.id;
						now_ = t.unit == Trigger.Unit.BLOCKS ? travelled >= t.amount
							: now - departedAt >= t.amount * 20L;
					}
					case TRAIN_PASSING_STATION -> {
						if (waypoint == null)
							continue;
						String k = r + "|p|" + waypoint.id;
						boolean close;
						if (t.unit == Trigger.Unit.BLOCKS)
							close = train.navigation.distanceToDestination <= t.amount;
						else {
							int ticks = TrainInfo.ticksUntilPassing(train, waypoint);
							close = ticks != TrainInfo.UNKNOWN && ticks <= t.amount * 20;
						}
						if (fired.contains(k))
							stillGoing.add(k);
						else if (close) {
							stillGoing.add(k);
							due.add(rule);
							passed.put(due.size() - 1, waypoint);
						}
						continue;
					}
					case TRAIN_DELAYED -> {
						if (delay < 0)
							delay = TrainDelays.seconds(train);
						// told only when bigger than any told on this journey (see TrainDelays.tell)
						long stepped = TrainDelays.stepped(delay, t.amount);
						if (TrainDelays.tell(server, train, TrainDelays.trainKey(rule.id), stepped)) {
							due.add(rule);
							delays.put(due.size() - 1, stepped);
						}
						continue;
					}
					case TRAIN_PERIODIC, STATION_PERIODIC -> {
						long slot = now / (t.amount * 20L);
						Long last = periodicSlots.put(r, slot);
						if (last != null && last != slot)
							due.add(rule);
						continue;
					}
					default -> {
						continue;
					}
				}
				if (fired.contains(key))
					stillGoing.add(key);
				else if (now_) {
					stillGoing.add(key);
					due.add(rule);
				}
			}
			restored = StationTriggers.keepRestored(stillGoing, restored, now, restoredUntil);
			fired = stillGoing;
			periodicSlots.keySet().removeIf(r -> r >= rules.size()
				|| !rules.get(r).trigger.type.periodic());
			if (!due.isEmpty())
				play(server, train, speakers, due, passed, delays);
		}

		/**
		 * By position in {@code due}: {@code passed}, the station of a passing announcement; {@code delays}, the delay
		 * (in whole steps) a delay announcement tells.
		 */
		private void play(MinecraftServer server, Train train, List<Speaker> speakers, List<Rule> due,
			Map<Integer, GlobalStation> passed, Map<Integer, Long> delays) {
			List<Broadcast.Source> sources = sources(speakers);
			if (!Broadcast.anyoneListening(sources))
				return;
			Set<String> files = new HashSet<>();
			for (SoundEntry entry : ServerSoundLibrary.entries())
				files.add(entry.path());
			var functions = FunctionLibrary.get(server).functions();
			Map<Variable, String> values = values(train);
			// jingles: the train's own values, not those of a passed station
			Announcer own = new Announcer(values, functions, files, RUServerConfig.pausePresets());
			Jingles jingles = Jingles.readFrom(speakers.getFirst().data());
			for (int i = 0; i < due.size(); i++) {
				Rule rule = due.get(i);
				Map<Variable, String> ruleValues = values;
				GlobalStation station = passed.get(i);
				if (station != null) {
					ruleValues = new EnumMap<>(values);
					ruleValues.put(Variable.STATION_NAME, station.name);
					ruleValues.remove(Variable.PLATFORM);
					putPlatform(ruleValues, station);
				}
				Long delay = delays.get(i);
				if (delay != null) {
					ruleValues = new EnumMap<>(ruleValues);
					TrainDelays.putValues(ruleValues, delay);
				}
				Announcer announcer = new Announcer(ruleValues, functions, files, RUServerConfig.pausePresets());
				if (announcer.matches(rule))
					Broadcast.send(channel(train), sources,
						Broadcast.Announcement.of(announcer, rule, own, jingles), true);
			}
		}
	}
}
