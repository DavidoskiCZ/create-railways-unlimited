package com.davzelenec.railwaysunlimited.signal;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.WeakHashMap;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.mixin.NavigationAccessor;
import com.simibubi.create.Create;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.content.trains.graph.EdgePointType;
import com.simibubi.create.content.trains.graph.TrackGraph;
import com.simibubi.create.content.trains.graph.TrackNode;
import com.simibubi.create.content.trains.graph.TrackNodeLocation;
import com.simibubi.create.content.trains.signal.SignalBlock.SignalType;
import com.simibubi.create.content.trains.signal.SignalBlockEntity;
import com.simibubi.create.content.trains.signal.SignalBlockEntity.SignalState;
import com.simibubi.create.content.trains.signal.SignalBoundary;
import com.simibubi.create.content.trains.signal.SignalEdgeGroup;
import com.simibubi.create.content.trains.signal.SignalPropagator;

import net.createmod.catnip.data.Couple;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;

/**
 * What the light signals of a Create signal show, on the server, with the Czech meaning of yellow:
 * <ul>
 * <li>red when Create says stop (blinking when the signal is invalid);</li>
 * <li>a train with a schedule coming to the signal: by its way, past the next signal on it ("exit": a signal at the
 * end of the section behind this one). That signal shows stop: yellow, or red behind a chain signal (the train
 * waits there). Else green;</li>
 * <li>a manual train or none: over all the exits, like Create's chain signal: all free green, only some showing
 * stop blinking yellow; all showing stop: yellow, or red behind a chain signal.</li>
 * </ul>
 * Only the look: Create's own state, which the trains obey, is not changed.
 */
public final class SignalAspects {
	private SignalAspects() {}

	/** An aspect worked out this tick, so heads sharing a signal do not walk the track again. */
	private record Cached(long time, SignalAspect aspect) {}

	private static final Map<Level, Map<BlockPos, Cached>> CACHE = new WeakHashMap<>();

	/** What heads linked to the signal at {@code pos} show now. */
	public static SignalAspect of(Level level, @Nullable BlockPos pos) {
		if (pos == null)
			return SignalAspect.DARK;
		long time = level.getGameTime();
		Map<BlockPos, Cached> cache = CACHE.computeIfAbsent(level, l -> new java.util.HashMap<>());
		Cached cached = cache.get(pos);
		if (cached != null && cached.time() == time)
			return cached.aspect();
		if (cache.size() > 4096)
			cache.clear();
		SignalAspect aspect = compute(level, pos);
		cache.put(pos.immutable(), new Cached(time, aspect));
		return aspect;
	}

	/** One signal at the end of the section behind the signal, for trains going on, and whether it shows stop. */
	record Exit(SignalBoundary signal, boolean stop) {}

	private static SignalAspect compute(Level level, BlockPos pos) {
		if (!(level.getBlockEntity(pos) instanceof SignalBlockEntity be) || be.getState() == null)
			return SignalAspect.DARK;
		SignalState state = be.getState();
		if (state == SignalState.RED)
			return SignalAspect.RED;
		if (state == SignalState.INVALID)
			return SignalAspect.RED_BLINK;
		SignalBoundary boundary = be.getSignal();
		TrackGraph graph = boundary == null ? null : graphOf(boundary);
		Boolean side = boundary == null ? null
			: boundary.blockEntities.getFirst().containsKey(pos) ? Boolean.TRUE
			: boundary.blockEntities.getSecond().containsKey(pos) ? Boolean.FALSE : null;
		if (graph == null || side == null)
			return state == SignalState.GREEN ? SignalAspect.GREEN : SignalAspect.YELLOW_BLINK;

		boolean chain = boundary.types.get(side) == SignalType.CROSS_SIGNAL;
		List<Exit> exits = exits(graph, boundary, side);
		Exit taken = exitOfComingTrain(boundary, side, exits);
		if (taken != null)
			return !taken.stop() ? SignalAspect.GREEN : chain ? SignalAspect.RED : SignalAspect.YELLOW;
		return byAllExits(chain, exits);
	}

	/** A manual train or none: by all the exits, like Create's chain signal. */
	static SignalAspect byAllExits(boolean chain, List<Exit> exits) {
		return byExits(chain, (int) exits.stream().filter(Exit::stop).count(), exits.size());
	}

	/** By all the exits: {@code stop} of the {@code total} show stop. */
	public static SignalAspect byExits(boolean chain, int stop, int total) {
		if (stop == 0)
			return SignalAspect.GREEN;
		if (stop < total)
			return SignalAspect.YELLOW_BLINK;
		return chain ? SignalAspect.RED : SignalAspect.YELLOW;
	}

	/** The signals at the end of the section behind the signal, facing the trains that go on (as Create collects). */
	private static List<Exit> exits(TrackGraph graph, SignalBoundary boundary, boolean side) {
		List<Exit> exits = new ArrayList<>();
		for (Map.Entry<UUID, Boolean> entry : SignalPropagator.collectChainedSignals(graph, boundary, side)
			.entrySet()) {
			SignalBoundary other = graph.getPoint(EdgePointType.SIGNAL, entry.getKey());
			boolean otherSide = entry.getValue();
			// a boundary with no signal facing this way does not stop anyone
			if (other == null || other == boundary || other.blockEntities.get(otherSide).isEmpty())
				continue;
			exits.add(new Exit(other, other.cachedStates.get(otherSide) == SignalState.RED));
		}
		return exits;
	}

	/**
	 * The exit a train with a schedule, in the section in front of the signal, is going to take, or null: no such
	 * train, or its way does not lead through an exit.
	 */
	@Nullable
	private static Exit exitOfComingTrain(SignalBoundary boundary, boolean side, List<Exit> exits) {
		if (exits.isEmpty())
			return null;
		UUID before = boundary.groups.get(!side);
		SignalEdgeGroup group = before == null ? null : Create.RAILWAYS.signalEdgeGroups.get(before);
		if (group == null)
			return null;
		for (Train train : group.trains) {
			if (train.navigation == null || train.navigation.destination == null || train.manualTick)
				continue;
			List<Couple<TrackNode>> path = ((NavigationAccessor) train.navigation).railwaysUnlimited$currentPath();
			for (Couple<TrackNode> edge : path) {
				if (edge == null || edge.getFirst() == null || edge.getSecond() == null)
					continue;
				for (Exit exit : exits)
					if (onEdge(exit.signal(), edge.getFirst().getLocation(), edge.getSecond().getLocation()))
						return exit;
			}
		}
		return null;
	}

	private static boolean onEdge(SignalBoundary signal, TrackNodeLocation a, TrackNodeLocation b) {
		Couple<TrackNodeLocation> at = signal.edgeLocation;
		return at.getFirst().equals(a) && at.getSecond().equals(b) || at.getFirst().equals(b) && at.getSecond().equals(a);
	}

	@Nullable
	private static TrackGraph graphOf(SignalBoundary boundary) {
		for (TrackGraph graph : Create.RAILWAYS.trackNetworks.values())
			if (graph.getPoint(EdgePointType.SIGNAL, boundary.getId()) == boundary)
				return graph;
		return null;
	}
}
