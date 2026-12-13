package com.davzelenec.railwaysunlimited.compat;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.RouteSimulation;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.TrainSpeedLimits;

import de.mrjulsen.crn.api.core.speed.ISpeedLimitProvider;
import de.mrjulsen.crn.api.core.speed.SpeedLimitKind;
import de.mrjulsen.crn.api.core.speed.SpeedLimitProviderRegistry;
import de.mrjulsen.crn.api.core.speed.SpeedLimitQuery;
import de.mrjulsen.crn.api.core.speed.SpeedLimitSegment;

/**
 * Our speed signs as limits on a train's route for Create Railways Navigator, so its travel times and real-time
 * forecasts count with them. Touches Navigator's classes: use only through {@link Navigator}, when it is installed.
 */
final class NavigatorSpeedLimits implements ISpeedLimitProvider {
	private NavigatorSpeedLimits() {}

	static void register() {
		SpeedLimitProviderRegistry.register(RailwaysUnlimited.asResource("speed_signs"), new NavigatorSpeedLimits());
	}

	@Override
	public List<SpeedLimitSegment> getSpeedLimits(SpeedLimitQuery query) {
		List<SpeedLimitSegment> segments = new ArrayList<>();
		if (query.train() == null)
			return segments;
		List<RouteSimulation.LimitChange> profile = RouteSimulation.limitProfile(query.train(), query.horizon());
		if (profile.size() == 1 && profile.getFirst().limit() == TrainSpeedLimits.NONE)
			return segments; // nothing anywhere ahead
		for (RouteSimulation.LimitChange change : profile) {
			// no limit: the train may go as fast as it goes anyway
			double speed = change.limit() == TrainSpeedLimits.NONE ? Math.max(query.cruiseSpeed(), 1e-3)
				: SignRules.blocksPerTick(change.limit());
			segments.add(SpeedLimitSegment.of(change.from(), speed, SpeedLimitKind.PERMANENT)
				.attributedTo(RailwaysUnlimited.asResource("speed_sign")));
		}
		return segments;
	}
}
