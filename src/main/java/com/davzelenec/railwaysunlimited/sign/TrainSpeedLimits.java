package com.davzelenec.railwaysunlimited.sign;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.simibubi.create.Create;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.server.ServerLifecycleHooks;

/**
 * The speed limit each train is under. A sign's limit holds from the sign to the next sign; a train is under the
 * lowest limit of all the stretches it is in: the one its rear is in, and those of the signs its front has passed
 * since. So a lower limit holds as soon as the front reaches its sign (the train braked before), a higher one or the
 * end of a limit only once the rear has passed it.
 * <p>
 * Each entry is a "source" of a limit; signs are the only source so far, signals may later end limits the same way.
 */
public class TrainSpeedLimits extends SavedData {
	private static final String NAME = "railways_unlimited_speed_limits";
	/** Signs passed by the front and not yet by the rear; more means the rear's passes were missed. */
	private static final int MAX_AHEAD = 64;
	/** No limit. */
	public static final int NONE = 0;
	/** A sign passed that said nothing to the train: it changes no limit, also when its rules apply later. */
	public static final int SILENT = -1;

	/** A sign the front passed, and the limit it set then ({@link #NONE} for "cancel all limits"). */
	record Passed(UUID sign, int speed) {}

	static final class State {
		/** The limit of the stretch the rear is in. */
		int rear = NONE;
		final Deque<Passed> ahead = new ArrayDeque<>();

		int limit() {
			int limit = rear;
			for (Passed passed : ahead)
				if (passed.speed != SILENT)
					limit = lower(limit, passed.speed);
			return limit;
		}

		boolean isEmpty() {
			return rear == NONE && ahead.isEmpty();
		}
	}

	private final Map<UUID, State> trains = new HashMap<>();

	/** The limits on the server, or null without one (on a client). */
	@Nullable
	public static TrainSpeedLimits get() {
		MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
		if (server == null)
			return null;
		return server.overworld().getDataStorage().computeIfAbsent(new Factory<>(TrainSpeedLimits::new,
			TrainSpeedLimits::load, null), NAME);
	}

	/** The lower of two limits, where {@link #NONE} is no limit at all. */
	public static int lower(int a, int b) {
		if (a == NONE)
			return b;
		if (b == NONE)
			return a;
		return Math.min(a, b);
	}

	/**
	 * The train's front passed a sign facing it, which says {@code speed} ({@link #NONE}: cancel, {@link #SILENT}:
	 * nothing). What it said then holds for the train until its rear passes the sign, whatever changes meanwhile.
	 */
	public void frontPassed(UUID train, UUID sign, int speed) {
		State state = trains.computeIfAbsent(train, id -> new State());
		state.ahead.addLast(new Passed(sign, speed));
		while (state.ahead.size() > MAX_AHEAD) {
			int dropped = state.ahead.removeFirst().speed;
			if (dropped != SILENT)
				state.rear = dropped;
		}
		setDirty();
	}

	/**
	 * The train's rear passed a sign facing it: from now on the rear is in that sign's stretch. {@code speedNow} is
	 * what the sign says now ({@link #SILENT}: nothing), used when the front's pass is not known (a train placed
	 * past the sign).
	 */
	public void rearPassed(UUID train, UUID sign, int speedNow) {
		State state = trains.computeIfAbsent(train, id -> new State());
		int speed = speedNow;
		for (Iterator<Passed> it = state.ahead.iterator(); it.hasNext();) {
			if (it.next().sign.equals(sign)) {
				// everything up to this sign is behind the rear now
				Passed passed;
				do {
					passed = state.ahead.removeFirst();
				} while (!passed.sign.equals(sign));
				speed = passed.speed;
				break;
			}
		}
		if (speed != SILENT)
			state.rear = speed;
		if (state.isEmpty())
			trains.remove(train);
		setDirty();
	}

	/**
	 * The train stopped at a station: no limit holds any more. Signs its front passed and its rear not yet say
	 * nothing when the rear passes them.
	 */
	public void stationReached(UUID train) {
		State state = trains.get(train);
		if (state == null)
			return;
		state.rear = NONE;
		int count = state.ahead.size();
		for (int i = 0; i < count; i++)
			state.ahead.addLast(new Passed(state.ahead.removeFirst().sign, SILENT));
		setDirty();
	}

	/** The limit in km/h the train is under, or {@link #NONE}. */
	public int limit(UUID train) {
		State state = trains.get(train);
		return state == null ? NONE : state.limit();
	}

	/** Forgets trains that no longer exist. */
	public void cleanUp() {
		if (trains.keySet().removeIf(id -> !Create.RAILWAYS.trains.containsKey(id)))
			setDirty();
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		ListTag list = new ListTag();
		trains.forEach((id, state) -> {
			CompoundTag entry = new CompoundTag();
			entry.putUUID("Train", id);
			entry.putInt("Rear", state.rear);
			ListTag ahead = new ListTag();
			for (Passed passed : state.ahead) {
				CompoundTag p = new CompoundTag();
				p.putUUID("Sign", passed.sign);
				p.putInt("Speed", passed.speed);
				ahead.add(p);
			}
			entry.put("Ahead", ahead);
			list.add(entry);
		});
		tag.put("Trains", list);
		return tag;
	}

	/** Damaged entries are skipped. */
	public static TrainSpeedLimits load(CompoundTag tag, HolderLookup.Provider registries) {
		TrainSpeedLimits limits = new TrainSpeedLimits();
		ListTag list = tag.getList("Trains", Tag.TAG_COMPOUND);
		for (int i = 0; i < list.size(); i++) {
			CompoundTag entry = list.getCompound(i);
			if (!entry.hasUUID("Train"))
				continue;
			State state = new State();
			state.rear = Math.max(NONE, sane(entry.getInt("Rear")));
			ListTag ahead = entry.getList("Ahead", Tag.TAG_COMPOUND);
			for (int j = 0; j < ahead.size() && state.ahead.size() < MAX_AHEAD; j++) {
				CompoundTag p = ahead.getCompound(j);
				if (p.hasUUID("Sign"))
					state.ahead.addLast(new Passed(p.getUUID("Sign"), sane(p.getInt("Speed"))));
			}
			if (!state.isEmpty())
				limits.trains.put(entry.getUUID("Train"), state);
		}
		return limits;
	}

	private static int sane(int speed) {
		return speed == SILENT ? SILENT : speed <= NONE ? NONE : SignRules.clampSpeed(speed);
	}

	/** An unsaved copy holding only this train's limits, to try out a run ahead of it. */
	public TrainSpeedLimits copyOf(UUID train) {
		TrainSpeedLimits copy = new TrainSpeedLimits();
		State state = trains.get(train);
		if (state != null) {
			State mine = new State();
			mine.rear = state.rear;
			mine.ahead.addAll(state.ahead);
			copy.trains.put(train, mine);
		}
		return copy;
	}

	/** For tests: a fresh, unsaved set of limits. */
	public static TrainSpeedLimits fresh() {
		return new TrainSpeedLimits();
	}
}
