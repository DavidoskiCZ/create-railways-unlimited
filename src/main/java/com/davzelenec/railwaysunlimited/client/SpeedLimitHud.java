package com.davzelenec.railwaysunlimited.client;

import java.util.UUID;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSigns;
import com.davzelenec.railwaysunlimited.sign.TrainSpeedLimits;
import com.simibubi.create.content.contraptions.actors.trainControls.ControlsHandler;
import com.simibubi.create.content.trains.entity.Carriage;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;
import com.simibubi.create.content.trains.entity.Train;
import com.simibubi.create.foundation.gui.AllGuiTextures;
import com.simibubi.create.infrastructure.config.AllConfigs;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.LayeredDraw;
import net.minecraft.world.level.GameType;

/**
 * The speed limit on Create's speed gauge of a train driven by hand: the gauge is hatched from the limit on, like
 * from the throttle, in the yellow of speed signs.
 */
public final class SpeedLimitHud {
	public static final LayeredDraw.Layer LAYER = SpeedLimitHud::render;

	@Nullable
	private static UUID train;
	private static int limit = TrainSpeedLimits.NONE;
	private static long receivedAt;

	private SpeedLimitHud() {}

	public static void receive(UUID train, int limit) {
		SpeedLimitHud.train = train;
		SpeedLimitHud.limit = limit;
		Minecraft mc = Minecraft.getInstance();
		receivedAt = mc.level == null ? 0 : mc.level.getGameTime();
	}

	private static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		Minecraft mc = Minecraft.getInstance();
		if (train == null || limit == TrainSpeedLimits.NONE || mc.level == null || mc.options.hideGui
			|| mc.gameMode == null || mc.gameMode.getPlayerMode() == GameType.SPECTATOR)
			return;
		// told while driving; an old limit is not shown
		if (mc.level.getGameTime() - receivedAt > SpeedSigns.HUD_REFRESH * 2L)
			return;
		if (!(ControlsHandler.getContraption() instanceof CarriageContraptionEntity entity)
			|| ControlsHandler.getControlsPos() == null)
			return;
		Carriage carriage = entity.getCarriage();
		if (carriage == null || !carriage.train.id.equals(train))
			return;
		Train driven = carriage.train;
		double full = driven.maxSpeed() * AllConfigs.server().trains.manualTrainSpeedModifier.getF();
		if (full <= 0)
			return;
		// where Create's gauge ends at this speed (it shows a little more, in 18 steps)
		double value = Math.min(1, SignRules.blocksPerTick(limit) / full + 0.05);
		value = (int) (value * 18) / 18.0;
		AllGuiTextures throttle = AllGuiTextures.TRAIN_HUD_THROTTLE;
		int width = throttle.getWidth();
		int from = (int) (width * value);
		if (from >= width)
			return;

		var pose = graphics.pose();
		pose.pushPose();
		pose.translate(graphics.guiWidth() / 2f - 91, graphics.guiHeight() - 29, 0);
		graphics.setColor(1f, 0.8f, 0.2f, 1f);
		graphics.blit(throttle.location, from, 0, 0, throttle.getStartX() + from, throttle.getStartY(), width - from,
			AllGuiTextures.TRAIN_HUD_SPEED.getHeight(), 256, 256);
		graphics.setColor(1f, 1f, 1f, 1f);
		pose.popPose();
	}
}
