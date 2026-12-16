package com.davzelenec.railwaysunlimited.client;

import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import org.joml.Matrix4f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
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
		if (wall) {
			ms.translate(0.5, 15 / 16d, 13 / 16d);
			ms.mulPose(Axis.YP.rotationDegrees(180));
			ms.scale(1 / 16f, -1 / 16f, 1 / 16f);
			SignalHeadRenderer.render(ms, buffer, light, SignalHeads.state(level, be.getSignal()), level.getGameTime());
			SignalHeadRenderer.rod(ms, buffer, light, hangsUnderAnother(level, be) ? -2 : 0, SignalHeadRenderer.HEIGHT,
				-SignalHeadRenderer.DEPTH);
		} else {
			// from the middle of the top of the post (pixels, as for the head)
			ms.translate(0.5, height - 1 + 15.5 / 16d, 0.5);
			ms.mulPose(Axis.YP.rotationDegrees(180));
			ms.scale(1 / 16f, -1 / 16f, 1 / 16f);
			arm(ms, buffer, light);
			ms.translate(HEAD_X, 0, SignalHeadRenderer.DEPTH / 2);
			SignalHeadRenderer.render(ms, buffer, light, SignalHeads.state(level, be.getSignal()), level.getGameTime());
		}
		ms.popPose();
	}

	/** How far the head on a post is beside the post (pixels, its middle from the post's). */
	private static final float HEAD_X = 1 + 0.4f + SignalHeadRenderer.WIDTH / 2;

	/**
	 * Like the Czech masts: the post goes on up past the head and bends over to it, and two brackets hold the head
	 * beside the post.
	 */
	private static void arm(PoseStack ms, MultiBufferSource buffer, int light) {
		Matrix4f pose = ms.last().pose();
		VertexConsumer flat = buffer.getBuffer(RenderType.textBackground());
		int metal = SignalHeadRenderer.MAST;
		float w = SignalHeadRenderer.WIDTH / 2;
		// the post goes on up, bends over to above the head and down to it
		SignalHeadRenderer.cuboid(pose, flat, light, metal, -1, -3, -1, 1, 0.5f, 1);
		SignalHeadRenderer.cuboid(pose, flat, light, metal, 1, -3, -0.6f, HEAD_X + 0.6f, -1.8f, 0.6f);
		SignalHeadRenderer.cuboid(pose, flat, light, metal, HEAD_X - 0.6f, -1.8f, -0.6f, HEAD_X + 0.6f, 0, 0.6f);
		// brackets from the post to the side of the head
		for (float y : new float[] {2, 12.5f})
			SignalHeadRenderer.cuboid(pose, flat, light, metal, 1, y, -0.5f, HEAD_X - w, y + 1, 0.5f);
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
