package com.davzelenec.railwaysunlimited.client;

import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/** Draws a light signal's head at the top of its post, or hanging on its block. */
public class LightSignalRenderer implements BlockEntityRenderer<LightSignalBlockEntity> {
	public LightSignalRenderer(BlockEntityRendererProvider.Context context) {}

	@Override
	public void render(LightSignalBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer,
					   int light, int overlay) {
		Level level = be.getLevel();
		BlockState state = be.getBlockState();
		if (level == null || !(state.getBlock() instanceof LightSignalBlock))
			return;
		boolean wall = state.getValue(SpeedSignBlock.WALL);
		int height = wall ? 1 : state.getValue(SpeedSignBlock.HEIGHT);
		if (height > 1)
			light = LevelRenderer.getLightColor(level, be.getBlockPos().above(height - 1));

		ms.pushPose();
		ms.translate(0.5, 0, 0.5);
		ms.mulPose(Axis.YP.rotationDegrees(180 - be.headYaw()));
		ms.translate(-0.5, 0, -0.5);
		ms.translate(0.5, wall ? 15 / 16d : height - 1 + 15.5 / 16d, (wall ? 13 : 5) / 16d);
		ms.mulPose(Axis.YP.rotationDegrees(180));
		ms.scale(1 / 16f, -1 / 16f, 1 / 16f);
		SignalHeadRenderer.render(ms, buffer, light, SignalHeads.state(level, be.getSignal()), level.getGameTime());
		if (wall)
			SignalHeadRenderer.rod(ms, buffer, light, hangsUnderAnother(level, be) ? -2 : 0, SignalHeadRenderer.HEIGHT,
				-SignalHeadRenderer.DEPTH);
		ms.popPose();
	}

	/** Hanging under another speed sign or light signal, its bar goes up to it. */
	static boolean hangsUnderAnother(Level level, net.minecraft.world.level.block.entity.BlockEntity be) {
		BlockState above = level.getBlockState(be.getBlockPos().above());
		return SpeedSignBlock.isMast(above) && above.getValue(SpeedSignBlock.WALL);
	}

	@Override
	public AABB getRenderBoundingBox(LightSignalBlockEntity be) {
		return be.renderBox();
	}

	@Override
	public int getViewDistance() {
		return 128;
	}
}
