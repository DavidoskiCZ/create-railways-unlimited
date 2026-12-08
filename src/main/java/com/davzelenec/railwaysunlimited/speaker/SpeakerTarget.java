package com.davzelenec.railwaysunlimited.speaker;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.network.TrainSpeakerPayload;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Variable;
import com.davzelenec.railwaysunlimited.speaker.train.TrainSpeakers;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.network.PacketDistributor;

/** A speaker a player's screen talks to, on the server: a block in the world or a speaker on a train. */
public sealed interface SpeakerTarget {
	/** How far from a speaker a player may still change it. */
	double REACH = 10;

	/** The speaker, when the player is close enough to it. */
	@Nullable
	static SpeakerTarget find(ServerPlayer player, SpeakerRef ref) {
		if (!ref.onTrain())
			return player.canInteractWithBlock(ref.pos(), REACH - 4)
				&& player.level().getBlockEntity(ref.pos()) instanceof SpeakerBlockEntity speaker
				? new Block(speaker) : null;
		if (!(player.level().getEntity(ref.entity()) instanceof CarriageContraptionEntity carriage))
			return null;
		Train train = TrainSpeakers.trainOf(carriage);
		TrainSpeakers.Speaker speaker = TrainSpeakers.find(carriage, ref.pos());
		if (train == null || speaker == null || player.distanceToSqr(speaker.position()) > REACH * REACH)
			return null;
		return new OnTrain(ref, train, speaker);
	}

	List<Rule> rules();

	Jingles jingles();

	void applySettings(int range, Map<BlockPos, Integer> platforms);

	/** Returns how many stations could not be linked. */
	int paste(@Nullable Integer range, @Nullable List<BlockPos> stations, @Nullable Map<BlockPos, Integer> platforms);

	void saveRules(ServerPlayer player, List<Rule> rules, Jingles jingles);

	/** Values known without a train, for "Try". */
	Map<Variable, String> values();

	String channel();

	List<Broadcast.Source> sources();

	record Block(SpeakerBlockEntity speaker) implements SpeakerTarget {
		@Override
		public List<Rule> rules() {
			return speaker.rules();
		}

		@Override
		public Jingles jingles() {
			return speaker.jingles();
		}

		@Override
		public void applySettings(int range, Map<BlockPos, Integer> platforms) {
			speaker.applySettings(range, platforms);
		}

		@Override
		public int paste(@Nullable Integer range, @Nullable List<BlockPos> stations,
			@Nullable Map<BlockPos, Integer> platforms) {
			return speaker.paste(range, stations, platforms);
		}

		@Override
		public void saveRules(ServerPlayer player, List<Rule> rules, Jingles jingles) {
			SpeakerGroups.save(player.server, speaker, rules, jingles);
		}

		@Override
		public Map<Variable, String> values() {
			Map<Variable, String> values = new EnumMap<>(Variable.class);
			if (!speaker.links().isEmpty()) {
				SpeakerBlockEntity.Link first = speaker.links().getFirst();
				String name = speaker.stationName(first.station());
				if (name != null)
					values.put(Variable.STATION_NAME, name);
				if (first.platform() > 0)
					values.put(Variable.PLATFORM, String.valueOf(first.platform()));
			}
			return values;
		}

		@Override
		public String channel() {
			return SpeakerGroups.channel(speaker);
		}

		@Override
		public List<Broadcast.Source> sources() {
			return SpeakerGroups.sources(speaker);
		}
	}

	record OnTrain(SpeakerRef ref, Train train, TrainSpeakers.Speaker speaker) implements SpeakerTarget {
		@Override
		public List<Rule> rules() {
			return Rule.readAll(speaker.data().getList("Rules", Tag.TAG_COMPOUND));
		}

		@Override
		public Jingles jingles() {
			return Jingles.readFrom(speaker.data());
		}

		@Override
		public void applySettings(int range, Map<BlockPos, Integer> platforms) {
			speaker.data().putInt("Range", Mth.clamp(range, RUServerConfig.MIN_RANGE, RUServerConfig.maxRange()));
		}

		/** Stations cannot be linked on a train: only the range and the announcements are taken. */
		@Override
		public int paste(@Nullable Integer range, @Nullable List<BlockPos> stations,
			@Nullable Map<BlockPos, Integer> platforms) {
			if (range != null)
				applySettings(range, Map.of());
			return 0;
		}

		@Override
		public void saveRules(ServerPlayer player, List<Rule> rules, Jingles jingles) {
			TrainSpeakers.saveRules(player.server, train, rules, jingles);
		}

		@Override
		public Map<Variable, String> values() {
			return TrainSpeakers.values(train);
		}

		@Override
		public String channel() {
			return TrainSpeakers.channel(train);
		}

		@Override
		public List<Broadcast.Source> sources() {
			return TrainSpeakers.sources(TrainSpeakers.speakers(train));
		}

		/** The player's screen shows a copy of the data: send it the new state. */
		public void sendState(ServerPlayer player, boolean open) {
			PacketDistributor.sendToPlayer(player, new TrainSpeakerPayload(ref, speaker.data().copy(), open,
				SpeakerPermissions.canEdit(player)));
		}
	}

	/** After a change: a player looking at a train speaker gets its new state. */
	static void changed(ServerPlayer player, SpeakerTarget target) {
		if (target instanceof OnTrain train)
			train.sendState(player, false);
	}
}
