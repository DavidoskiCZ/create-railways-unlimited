package com.davzelenec.railwaysunlimited.client;

import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.SignalAspect;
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
		com.davzelenec.railwaysunlimited.gantry.GantryMount mount = be.gantryMount();
		if (mount != null) {
			onGantry(ms, be.getBlockPos(), mount);
			float scale = be.size().scale;
			ms.scale(scale, scale, scale);
			SignalHeadRenderer.metalBox(ms, buffer, light, -0.5f, -12.5f, -0.5f, 0.5f, -11.5f, 1);
			SignalHeadRenderer.metalBox(ms, buffer, light, -0.5f, -3.5f, -0.5f, 0.5f, -2.5f, 1);
			ms.translate(0, -com.davzelenec.railwaysunlimited.gantry.GantryMount.HEAD_ONLY, 0.5f + SignalHeadRenderer.DEPTH);
			SignalHeadRenderer.render(ms, buffer, light, be.getAspect(), level.getGameTime());
			ms.popPose();
			return;
		}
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
			// sized from the top of its back, at the wall
			scaleAt(ms, be.size().scale, -SignalHeadRenderer.DEPTH);
			SignalHeadRenderer.render(ms, buffer, light, be.getAspect(), level.getGameTime());
			SignalHeadRenderer.rod(ms, buffer, light, hangsUnderAnother(level, be) ? -2 : 0, SignalHeadRenderer.HEIGHT,
				-SignalHeadRenderer.DEPTH);
		} else {
			// from the middle of the top of the post (pixels, as for the head)
			ms.translate(0.5, height - 1 + 15.5 / 16d, 0.5);
			ms.mulPose(Axis.YP.rotationDegrees(180));
			ms.scale(1 / 16f, -1 / 16f, 1 / 16f);
			float scale = be.size().scale;
			ms.scale(scale, scale, scale);
			onPost(ms, buffer, light, be.getAspect(), level.getGameTime(), true, scale);
		}
		ms.popPose();
	}

	/**
	 * Goes to where a stack hangs on a gantry: the bottom middle of its back, in pixels (y down, z to the front);
	 * pushes a pose to pop.
	 */
	static void onGantry(PoseStack ms, net.minecraft.core.BlockPos pos,
						 com.davzelenec.railwaysunlimited.gantry.GantryMount mount) {
		ms.pushPose();
		ms.translate(mount.at().x - pos.getX(), mount.at().y - pos.getY(), mount.at().z - pos.getZ());
		ms.mulPose(Axis.YP.rotationDegrees(-mount.yaw()));
		ms.scale(1 / 16f, -1 / 16f, 1 / 16f);
	}

	/** Sizes what is drawn next from the point {@code z} pixels in front, at the top. */
	static void scaleAt(PoseStack ms, float scale, float z) {
		ms.translate(0, 0, z);
		ms.scale(scale, scale, scale);
		ms.translate(0, 0, -z);
	}

	/** Where the back of the head on a post is, in front of the post (pixels from the post's middle). */
	private static final float HEAD_Z = 1.6f;

	/**
	 * A head on a post, from the middle of the post at the head's top (pixels: y down, z to the front), held by
	 * brackets, and with {@code top} the post bending over to it from above (not under something on the post).
	 */
	static void onPost(PoseStack ms, MultiBufferSource buffer, int light, SignalAspect aspect, long time,
					   boolean top, float scale) {
		if (top)
			arm(ms, buffer, light, scale);
		else
			brackets(ms, buffer, light, scale);
		ms.pushPose();
		ms.translate(0, 0, HEAD_Z + SignalHeadRenderer.DEPTH);
		SignalHeadRenderer.render(ms, buffer, light, aspect, time);
		ms.popPose();
	}

	/**
	 * Like the Czech masts: the post goes on up past the head and bends over forward to it, and two brackets hold
	 * the head in front of the post.
	 */
	private static void arm(PoseStack ms, MultiBufferSource buffer, int light, float scale) {
		float middle = HEAD_Z + SignalHeadRenderer.DEPTH / 2;
		// the post goes on up from its top (half a pixel above the head's), bends over forward to above the head and
		// down into it; the parts go a little into each other, so no faces lie in one plane
		// (drawn sized with the head: the post's part is as thick as the post, starting where it ends)
		float post = 1 / scale;
		SignalHeadRenderer.metalBox(ms, buffer, light, -post, -3, -post, post, -0.5f * post, post);
		SignalHeadRenderer.metalBox(ms, buffer, light, -0.6f, -2.9f, 0.8f * post, 0.6f, -1.7f, middle + 0.6f);
		SignalHeadRenderer.metalBox(ms, buffer, light, -0.6f, -1.8f, middle - 0.6f, 0.6f, 0.3f, middle + 0.6f);
		brackets(ms, buffer, light, scale);
	}

	/** Brackets from inside the post to inside the back of the head. */
	private static void brackets(PoseStack ms, MultiBufferSource buffer, int light, float scale) {
		for (float y : new float[] {2, 12.5f})
			SignalHeadRenderer.metalBox(ms, buffer, light, -0.5f, y, 0.8f / scale, 0.5f, y + 1, HEAD_Z + 0.2f);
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
		return RenderDistance.blocks();
	}
}
