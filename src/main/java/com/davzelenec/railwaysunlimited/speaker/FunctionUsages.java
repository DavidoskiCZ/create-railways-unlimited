package com.davzelenec.railwaysunlimited.speaker;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Rule;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;
import com.davzelenec.railwaysunlimited.speaker.rules.ValueRef;
import com.davzelenec.railwaysunlimited.speaker.train.TrainSpeakers;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.station.GlobalStation;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;

/**
 * Where a shared function is called: announcements and jingles of speaker groups (kept for the whole world, loaded
 * or not), of trains whose carriages are loaded, and other functions. So a player can go through them after
 * changing or before deleting it.
 */
public final class FunctionUsages {
	private FunctionUsages() {}

	/**
	 * Every place that calls {@code function}; with {@code removed} not empty only those handing a value to one of
	 * these parameters. Each entry: "Kind" (group, train, function), "Where" (names), "Dim" and "Pos" of a group's
	 * first station, "Rule" (its number, -1 for a jingle) with "Trigger", "Jingle" (part), "Count".
	 */
	public static ListTag find(MinecraftServer server, AnnouncementFunction function, Set<Long> removed) {
		List<AnnouncementFunction> functions = FunctionLibrary.get(server).functions();
		ListTag out = new ListTag();
		Map<String, String> stationNames = stationNames();
		SpeakerGroups.get(server).forEachGroup((key, data) -> {
			String[] parts = key.split("\\|");
			List<String> names = new ArrayList<>();
			for (int i = 1; i < parts.length; i++)
				names.add(stationNames.getOrDefault(parts[0] + "|" + parts[i], "?"));
			CompoundTag where = new CompoundTag();
			where.putString("Kind", "group");
			where.putString("Where", String.join(", ", names));
			where.putString("Dim", parts[0]);
			if (parts.length > 1)
				where.putLong("Pos", Long.parseLong(parts[1]));
			add(out, where, Rule.readAll(data.getList("Rules", Tag.TAG_COMPOUND)), Jingles.readFrom(data), functions,
				function, removed);
		});
		for (Train train : Create.RAILWAYS.trains.values()) {
			List<TrainSpeakers.Speaker> speakers = TrainSpeakers.speakers(train);
			if (speakers.isEmpty())
				continue;
			CompoundTag data = speakers.getFirst().data(); // all speakers of a train share their announcements
			CompoundTag where = new CompoundTag();
			where.putString("Kind", "train");
			where.putString("Where", train.name.getString());
			add(out, where, Rule.readAll(data.getList("Rules", Tag.TAG_COMPOUND)), Jingles.readFrom(data), functions,
				function, removed);
		}
		for (AnnouncementFunction other : functions) {
			int count = count(other.body, functions, function, removed);
			if (count == 0)
				continue;
			CompoundTag entry = new CompoundTag();
			entry.putString("Kind", "function");
			entry.putString("Where", other.name);
			entry.putInt("Count", count);
			out.add(entry);
		}
		return out;
	}

	private static void add(ListTag out, CompoundTag where, List<Rule> rules, Jingles jingles,
		List<AnnouncementFunction> functions, AnnouncementFunction function, Set<Long> removed) {
		for (int i = 0; i < rules.size(); i++) {
			int count = count(rules.get(i).steps, functions, function, removed);
			if (count == 0)
				continue;
			CompoundTag entry = where.copy();
			entry.putInt("Rule", i);
			entry.put("Trigger", rules.get(i).trigger.write());
			entry.putInt("Count", count);
			out.add(entry);
		}
		for (Jingles.Part part : Jingles.Part.values()) {
			int count = count(jingles.get(part), functions, function, removed);
			if (count == 0)
				continue;
			CompoundTag entry = where.copy();
			entry.putInt("Rule", -1);
			entry.putString("Jingle", part.name());
			entry.putInt("Count", count);
			out.add(entry);
		}
	}

	/** Calls of {@code function} in the steps (with {@code removed}: only those handing a value to one of them). */
	private static int count(List<Step> steps, List<AnnouncementFunction> functions, AnnouncementFunction function,
		Set<Long> removed) {
		int[] count = { 0 };
		Step.forEachDeep(steps, step -> {
			Step.Call call = step instanceof Step.Call c ? c : step instanceof Step.Set s && s.fromCall ? s.call : null;
			if (call == null || AnnouncementFunction.find(functions, call) != function)
				return;
			if (removed.isEmpty() || removed.stream().anyMatch(id -> {
				ValueRef arg = call.arg(id);
				return arg != null && !(arg.kind() == ValueRef.Kind.LITERAL && arg.text().isEmpty());
			}))
				count[0]++;
		});
		return count[0];
	}

	/** Names of all stations, by "dimension|position" as group keys hold them. */
	private static Map<String, String> stationNames() {
		Map<String, String> names = new HashMap<>();
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values())
			for (GlobalStation station : graph.getPoints(EdgePointType.STATION)) {
				BlockPos pos = station.getBlockEntityPos();
				if (pos != null && station.getBlockEntityDimension() != null)
					names.put(station.getBlockEntityDimension().location() + "|" + pos.asLong(), station.name);
			}
		return names;
	}
}
