package com.davzelenec.railwaysunlimited.client;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.joml.Matrix4f;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;
import com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer;

import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Draws a speed sign's boards, one for each rule from the top down: the speed in km/h, or a black stripe for "no
 * limit", and under a board whose rule has a condition a white plate showing it. Also its point on the track, like
 * Create's signals.
 */
public class SpeedSignRenderer extends SmartBlockEntityRenderer<SpeedSignBlockEntity> {
	private static final ResourceLocation BOARD = RailwaysUnlimited.asResource("textures/block/speed_sign_front.png");
	private static final ResourceLocation METAL = RailwaysUnlimited.asResource("textures/block/speed_sign_metal.png");
	private static final Map<SignRules.Condition, ResourceLocation> PLATES = new EnumMap<>(SignRules.Condition.class);

	static {
		for (SignRules.Condition condition : SignRules.Condition.values())
			if (condition != SignRules.Condition.ALWAYS)
				PLATES.put(condition, RailwaysUnlimited.asResource(
					"textures/block/speed_sign_plate_" + condition.name().toLowerCase(Locale.ROOT) + ".png"));
	}

	/** Sizes in pixels (sixteenths of a block). */
	private static final float BOARD_W = 12, BOARD_H = 10, PLATE_W = 12, PLATE_H = 7, GAP = 1, DEPTH = 1, ROD_W = 2;

	private final Font font;

	public SpeedSignRenderer(BlockEntityRendererProvider.Context context) {
		super(context);
		font = context.getFont();
	}

	@Override
	protected void renderSafe(SpeedSignBlockEntity be, float partialTicks, PoseStack ms, MultiBufferSource buffer,
							  int light, int overlay) {
		super.renderSafe(be, partialTicks, ms, buffer, light, overlay);
		Level level = be.getLevel();
		if (level == null)
			return;
		renderBoards(be, level, ms, buffer, light);

		TrackTargetingBehaviour<?> target = be.edgePoint;
		BlockPos targetPosition = target.getGlobalPosition();
		if (!(level.getBlockState(targetPosition).getBlock() instanceof ITrackBlock))
			return;
		ms.pushPose();
		// lined up with the track alongside: at its exact point
		Vec3 shift = com.davzelenec.railwaysunlimited.track.AlignedTarget.shift(level, target);
		ms.translate(targetPosition.getX() - be.getBlockPos().getX() + shift.x,
			targetPosition.getY() - be.getBlockPos().getY() + shift.y,
			targetPosition.getZ() - be.getBlockPos().getZ() + shift.z);
		TrackTargetingBehaviour.render(level, targetPosition, target.getTargetDirection(), target.getTargetBezier(), ms,
			buffer, light, overlay,
			be.isShared() ? RenderedTrackOverlayType.DUAL_SIGNAL : RenderedTrackOverlayType.SIGNAL, 1);
		ms.popPose();
	}

	private void renderBoards(SpeedSignBlockEntity be, Level level, PoseStack ms, MultiBufferSource buffer,
							  int light) {
		BlockState state = be.getBlockState();
		if (!(state.getBlock() instanceof SpeedSignBlock))
			return;
		boolean wall = state.getValue(SpeedSignBlock.WALL);
		int height = wall ? 1 : state.getValue(SpeedSignBlock.HEIGHT);
		if (height > 1)
			light = LevelRenderer.getLightColor(level, be.getBlockPos().above(height - 1));

		ms.pushPose();
		// the boards are made facing north; turn them, then go to the top middle of the front of the stack
		ms.translate(0.5, 0, 0.5);
		ms.mulPose(Axis.YP.rotationDegrees(180 - be.boardYaw()));
		ms.translate(-0.5, 0, -0.5);
		double topY = wall ? 15 / 16d : height - 1 + 15.5 / 16d;
		double frontZ = (wall ? 14 : 6) / 16d;
		ms.translate(0.5, topY, frontZ);
		// pixels: x to the right and y down as seen from the front, z towards the viewer
		ms.mulPose(Axis.YP.rotationDegrees(180));
		ms.scale(1 / 16f, -1 / 16f, 1 / 16f);

		List<SignRules.Rule> rules = be.getRules().rules();
		if (rules.isEmpty())
			board(ms, buffer, light, 0);
		float y = 0;
		for (SignRules.Rule rule : rules) {
			board(ms, buffer, light, y);
			SignRules.Action action = rule.action();
			if (action.limit())
				number(ms, buffer, light, y, String.valueOf(action.speed()));
			else
				stripe(ms.last().pose(), buffer.getBuffer(RenderType.textBackground()), light, y);
			y += BOARD_H;
			ResourceLocation plate = PLATES.get(rule.condition());
			if (plate != null) {
				y += 0.5f;
				box(ms, buffer, light, plate, -PLATE_W / 2, y, PLATE_W / 2, y + PLATE_H);
				y += PLATE_H;
			}
			y += GAP;
		}
		if (wall)
			rod(ms, buffer, light, Math.max(BOARD_H, y - GAP));
		ms.popPose();
	}

	/**
	 * Behind the boards of a sign hanging on a block, between them and the block: a bar they are fixed to, from the
	 * top down to the bottom of the last one, so boards below the block do not float.
	 */
	private static void rod(PoseStack ms, MultiBufferSource buffer, int light, float bottom) {
		ms.pushPose();
		ms.translate(0, 0, -DEPTH);
		box(ms, buffer, light, METAL, -ROD_W / 2, 0, ROD_W / 2, bottom);
		ms.popPose();
	}

	private static void board(PoseStack ms, MultiBufferSource buffer, int light, float y) {
		box(ms, buffer, light, BOARD, -BOARD_W / 2, y, BOARD_W / 2, y + BOARD_H);
	}

	/** The speed in black, as large as fits the board. */
	private void number(PoseStack ms, MultiBufferSource buffer, int light, float y, String text) {
		int width = font.width(text);
		float scale = Math.min(0.9f, (BOARD_W - 3) / width);
		ms.pushPose();
		ms.translate(0, y + BOARD_H / 2, 0.05f);
		ms.scale(scale, scale, scale);
		font.drawInBatch(text, -width / 2f + 0.5f, -3.5f, 0xFF111111, false, ms.last().pose(), buffer,
			Font.DisplayMode.POLYGON_OFFSET, 0, light);
		ms.popPose();
	}

	/** A board or plate: {@code front} on the front, metal behind and around, one pixel thick. */
	private static void box(PoseStack ms, MultiBufferSource buffer, int light, ResourceLocation front, float x1,
							float y1, float x2, float y2) {
		PoseStack.Pose pose = ms.last();
		VertexConsumer face = buffer.getBuffer(RenderType.entityCutoutNoCull(front));
		quad(pose, face, light, x1, y1, 0, x2, y1, 0, x2, y2, 0, x1, y2, 0, 0, 0, 1, 1, 0, 0, 1);
		VertexConsumer metal = buffer.getBuffer(RenderType.entityCutoutNoCull(METAL));
		float z = -DEPTH;
		quad(pose, metal, light, x2, y1, z, x1, y1, z, x1, y2, z, x2, y2, z, 0, 0, 1, 1, 0, 0, -1);
		quad(pose, metal, light, x1, y1, z, x2, y1, z, x2, y1, 0, x1, y1, 0, 0, 0, 1, 1 / 16f, 0, -1, 0);
		quad(pose, metal, light, x1, y2, 0, x2, y2, 0, x2, y2, z, x1, y2, z, 0, 0, 1, 1 / 16f, 0, 1, 0);
		quad(pose, metal, light, x1, y1, z, x1, y1, 0, x1, y2, 0, x1, y2, z, 0, 0, 1 / 16f, 1, -1, 0, 0);
		quad(pose, metal, light, x2, y1, 0, x2, y1, z, x2, y2, z, x2, y2, 0, 0, 0, 1 / 16f, 1, 1, 0, 0);
	}

	/** Four corners, textured from (u1, v1) at the first to (u2, v2) at the third. */
	private static void quad(PoseStack.Pose pose, VertexConsumer consumer, int light,
							 float ax, float ay, float az, float bx, float by, float bz,
							 float cx, float cy, float cz, float dx, float dy, float dz,
							 float u1, float v1, float u2, float v2, float nx, float ny, float nz) {
		Matrix4f matrix = pose.pose();
		vertex(pose, matrix, consumer, light, ax, ay, az, u1, v1, nx, ny, nz);
		vertex(pose, matrix, consumer, light, bx, by, bz, u2, v1, nx, ny, nz);
		vertex(pose, matrix, consumer, light, cx, cy, cz, u2, v2, nx, ny, nz);
		vertex(pose, matrix, consumer, light, dx, dy, dz, u1, v2, nx, ny, nz);
	}

	private static void vertex(PoseStack.Pose pose, Matrix4f matrix, VertexConsumer consumer, int light, float x,
							   float y, float z, float u, float v, float nx, float ny, float nz) {
		consumer.addVertex(matrix, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY)
			.setLight(light).setNormal(pose, nx, ny, nz);
	}

	/** A black stripe from the bottom left to the top right of the board at {@code top} (pixels, y down). */
	private static void stripe(Matrix4f pose, VertexConsumer consumer, int light, float top) {
		float half = 0.9f;
		float bottom = top + BOARD_H - 1.5f;
		float upper = top + 1.5f;
		float[][] corners = {{-4.5f - half, bottom}, {-4.5f + half, bottom}, {4.5f + half, upper},
			{4.5f - half, upper}};
		int color = 0xFF111111;
		// both windings, so it shows whichever way the quad is culled
		for (int i = 0; i < 4; i++)
			consumer.addVertex(pose, corners[i][0], corners[i][1], 0.05f).setColor(color).setLight(light);
		for (int i = 3; i >= 0; i--)
			consumer.addVertex(pose, corners[i][0], corners[i][1], 0.05f).setColor(color).setLight(light);
	}

	@Override
	public boolean shouldRenderOffScreen(SpeedSignBlockEntity be) {
		return true;
	}
}
