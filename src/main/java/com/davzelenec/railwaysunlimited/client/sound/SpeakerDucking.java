package com.davzelenec.railwaysunlimited.client.sound;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.config.RUClientConfig;
import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.phys.Vec3;

/**
 * Which announcements play at full volume and which are turned down when several can be heard. On a train (seated
 * or standing on it) its own announcements win and everything else is quiet; elsewhere train announcements are
 * quiet and of the station groups playing, the nearest one wins.
 */
public final class SpeakerDucking {
	private static final String TRAIN = "train|";

	private static long lastTick = Long.MIN_VALUE;
	@Nullable
	private static String myTrain;
	@Nullable
	private static String nearestStation;

	private SpeakerDucking() {}

	/** Volume factor for announcements on this channel. */
	public static float factor(String channel) {
		refresh();
		float duck = RUClientConfig.duckGain();
		if (myTrain != null)
			return channel.equals(myTrain) ? 1 : duck;
		if (channel.startsWith(TRAIN))
			return duck;
		return nearestStation == null || channel.equals(nearestStation) ? 1 : duck;
	}

	private static void refresh() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			myTrain = nearestStation = null;
			return;
		}
		long tick = mc.level.getGameTime();
		if (tick == lastTick)
			return;
		lastTick = tick;
		UUID train = trainOf(mc.player);
		myTrain = train == null ? null : TRAIN + train;

		nearestStation = null;
		double best = Double.MAX_VALUE;
		Vec3 ear = mc.player.getEyePosition();
		for (Map.Entry<String, List<Emitter>> active : SpeakerSequencer.active().entrySet()) {
			if (active.getKey().startsWith(TRAIN))
				continue;
			for (Emitter emitter : active.getValue()) {
				Vec3 at = SpeakerSoundInstance.position(mc.level, emitter);
				if (at == null)
					continue;
				double distance = at.distanceTo(ear);
				if (distance < best) {
					best = distance;
					nearestStation = active.getKey();
				}
			}
		}
	}

	/** The train the player sits in or stands on. */
	@Nullable
	private static UUID trainOf(LocalPlayer player) {
		if (player.getVehicle() instanceof CarriageContraptionEntity carriage)
			return carriage.trainId;
		for (CarriageContraptionEntity carriage : player.level().getEntitiesOfClass(CarriageContraptionEntity.class,
			player.getBoundingBox().inflate(4)))
			if (carriage.collidingEntities.containsKey(player))
				return carriage.trainId;
		return null;
	}
}
