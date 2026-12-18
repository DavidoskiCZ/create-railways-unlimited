package com.davzelenec.railwaysunlimited.client;

import java.util.EnumMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import org.joml.Matrix4f;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.sign.LitSpeedSigns;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour.RenderedTrackOverlayType;
import com.simibubi.create.foundation.blockEntity.renderer.SmartBlockEntityRenderer;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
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
	private static final float BOARD_W = 12, BOARD_H = 10, PLATE_W = 12, PLATE_H = 7, GAP = 1, DEPTH = 1;

	/** The lit box and its light dots, in pixels. */
	private static final float LIT_W = 13, LIT_H = 7, PITCH = 0.7f, DOT = 0.55f;
	/** Half a blink, in ticks. */
	private static final int BLINK = 8;
	/** Digits and the dash in 5x7 dots. */
	private static final Map<Character, String[]> GLYPHS = Map.ofEntries(
		Map.entry('0', new String[] {".###.", "#...#", "#..##", "#.#.#", "##..#", "#...#", ".###."}),
		Map.entry('1', new String[] {"..#..", ".##..", "..#..", "..#..", "..#..", "..#..", ".###."}),
		Map.entry('2', new String[] {".###.", "#...#", "....#", "...#.", "..#..", ".#...", "#####"}),
		Map.entry('3', new String[] {"#####", "...#.", "..#..", "...#.", "....#", "#...#", ".###."}),
		Map.entry('4', new String[] {"...#.", "..##.", ".#.#.", "#..#.", "#####", "...#.", "...#."}),
		Map.entry('5', new String[] {"#####", "#....", "####.", "....#", "....#", "#...#", ".###."}),
		Map.entry('6', new String[] {"..##.", ".#...", "#....", "####.", "#...#", "#...#", ".###."}),
		Map.entry('7', new String[] {"#####", "....#", "...#.", "..#..", ".#...", ".#...", ".#..."}),
		Map.entry('8', new String[] {".###.", "#...#", "#...#", ".###.", "#...#", "#...#", ".###."}),
		Map.entry('9', new String[] {".###.", "#...#", "#...#", ".####", "....#", "...#.", ".##.."}),
		Map.entry('-', new String[] {".....", ".....", ".....", "#####", ".....", ".....", "....."}));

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
		// at a signal's point the signal's arrow is drawn there (also the two-way one): not the sign's over it
		if (be.isAtSignal() || !(level.getBlockState(targetPosition).getBlock() instanceof ITrackBlock))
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
		com.davzelenec.railwaysunlimited.gantry.GantryMount mount = be.gantryMount();
		if (mount != null) {
			LightSignalRenderer.onGantry(ms, be.getBlockPos(), mount);
			float scale = be.size().scale;
			ms.scale(scale, scale, scale);
			onGantry(be, level, ms, buffer, light);
			ms.popPose();
			return;
		}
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
		// sized from the top of the back, at the wall, or of the middle of the post
		LightSignalRenderer.scaleAt(ms, be.size().scale, wall ? -DEPTH : -TO_POST);

		if (wall) {
			float bottom = drawBoards(be, level, ms, buffer, light);
			heads(be, level, ms, buffer, light, true, bottom);
		} else
			onPost(be, level, ms, buffer, light);
		ms.popPose();
	}

	private float drawBoards(SpeedSignBlockEntity be, Level level, PoseStack ms, MultiBufferSource buffer,
							 int light) {
		if (be.isLit()) {
			litBox(be, level, ms, buffer, light);
			return LIT_H;
		}
		return boards(be, ms, buffer, light);
	}

	/** How tall the boards (or the lit box) are, in pixels. */
	private static float boardsHeight(SpeedSignBlockEntity be) {
		return be.boardsPixels();
	}

	/** From the front of the post's middle (the boards' plane) back to the middle of the post, in pixels. */
	private static final float TO_POST = 2;

	/**
	 * On a post, from the top of the post: a light signal head mounted above the boards is in the top block, where it
	 * is on a post of its own, and the boards come under it; else the boards are at the top (a tall stack reaching up
	 * past it, not down) and a head below them is in the block under them.
	 */
	private void onPost(SpeedSignBlockEntity be, Level level, PoseStack ms, MultiBufferSource buffer, int light) {
		boolean upper = false, lower = false;
		for (SignalHeads.Mounted head : be.getHeads()) {
			upper |= head.above();
			lower |= !head.above();
		}
		long time = level.getGameTime();
		float height = boardsHeight(be);
		float boardsTop = upper ? 16 : lower ? Math.min(0, 15 - height) : 0;
		if (upper) {
			ms.pushPose();
			ms.translate(0, 0, -TO_POST);
			LightSignalRenderer.onPost(ms, buffer, light, be.headAspect(true), time, true, be.size().scale);
			ms.popPose();
		}
		ms.pushPose();
		ms.translate(0, boardsTop, 0);
		drawBoards(be, level, ms, buffer, light);
		ms.popPose();
		if (lower) {
			// a block under the boards' block (lower still under a tall stack below a head)
			float top = boardsTop + 16 * Math.max(1, (float) Math.ceil((height + 1) / 16));
			if (!upper)
				top = 16;
			ms.pushPose();
			ms.translate(0, top, -TO_POST);
			LightSignalRenderer.onPost(ms, buffer, light, be.headAspect(false), time, false, be.size().scale);
			ms.popPose();
		}
	}

	/**
	 * Hanging on a gantry, from the bottom middle of the back of the stack (pixels: y down, z to the front): from
	 * the bottom up a head below the boards, the boards, a head above them; each held to the carrier behind.
	 */
	private void onGantry(SpeedSignBlockEntity be, Level level, PoseStack ms, MultiBufferSource buffer, int light) {
		boolean upper = false, lower = false;
		for (SignalHeads.Mounted head : be.getHeads()) {
			upper |= head.above();
			lower |= !head.above();
		}
		long time = level.getGameTime();
		float head = com.davzelenec.railwaysunlimited.gantry.GantryMount.HEAD;
		float boards = boardsHeight(be);
		float boardsBottom = lower ? head : 0;
		if (lower)
			gantryHead(ms, buffer, light, be.headAspect(false), time, 0);
		ms.pushPose();
		ms.translate(0, -(boardsBottom + boards), 0.5f + DEPTH);
		drawBoards(be, level, ms, buffer, light);
		ms.popPose();
		// held to the carrier at the top and the bottom of the boards
		for (float y : new float[] { boardsBottom + 1.5f, boardsBottom + boards - 1.5f })
			SignalHeadRenderer.metalBox(ms, buffer, light, -0.5f, -y - 0.5f, -0.5f, 0.5f, -y + 0.5f, 1);
		if (upper)
			gantryHead(ms, buffer, light, be.headAspect(true), time, boardsBottom + boards + 1);
	}

	/** A head on a gantry's carrier, its bottom {@code bottom} pixels up. */
	private static void gantryHead(PoseStack ms, MultiBufferSource buffer, int light, com.davzelenec.railwaysunlimited.signal.SignalAspect aspect, long time,
								   float bottom) {
		float top = bottom + com.davzelenec.railwaysunlimited.gantry.GantryMount.HEAD_ONLY;
		SignalHeadRenderer.metalBox(ms, buffer, light, -0.5f, -top + 2.5f, -0.5f, 0.5f, -top + 3.5f, 1);
		SignalHeadRenderer.metalBox(ms, buffer, light, -0.5f, -bottom - 3.5f, -0.5f, 0.5f, -bottom - 2.5f, 1);
		ms.pushPose();
		ms.translate(0, -top, 0.5f + SignalHeadRenderer.DEPTH);
		SignalHeadRenderer.render(ms, buffer, light, aspect, time);
		ms.popPose();
	}

	/** The boards and plates for the rules. @return where the last one ends (pixels down) */
	private float boards(SpeedSignBlockEntity be, PoseStack ms, MultiBufferSource buffer, int light) {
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
		return Math.max(BOARD_H, y - GAP);
	}

	/** How far a mounted head's front is in front of the boards' front (pixels). */
	private static final float HEAD_FORWARD = SignalHeadRenderer.DEPTH - DEPTH;

	/**
	 * Light signal heads mounted on the sign: one above the boards (the post goes on up behind it) and one below
	 * them; and for a sign hanging on a block the bar behind, down to the last thing hanging, up to what it hangs
	 * under.
	 */
	private static void heads(SpeedSignBlockEntity be, Level level, PoseStack ms, MultiBufferSource buffer,
							  int light, boolean wall, float bottom) {
		float rodBottom = bottom;
		for (SignalHeads.Mounted head : be.getHeads()) {
			float top = head.above() ? -1 - SignalHeadRenderer.HEIGHT : bottom + 1;
			// out in front, so the head's housing stops at the post (or the wall) behind the boards
			ms.pushPose();
			ms.translate(0, top, HEAD_FORWARD);
			SignalHeadRenderer.render(ms, buffer, light, be.headAspect(head.above()), level.getGameTime());
			ms.popPose();
			if (head.above()) {
				// the post goes on up behind it
				// from the top of the post block on up, so no faces lie in the post's
				SignalHeadRenderer.metalBox(ms, buffer, light, -1, top, -3, 1, -0.5f, -1);
			} else
				rodBottom = top + SignalHeadRenderer.HEIGHT;
		}
		if (wall)
			SignalHeadRenderer.rod(ms, buffer, light, LightSignalRenderer.hangsUnderAnother(level, be) ? -2 : 0,
				rodBottom, -DEPTH);
	}

	/**
	 * A lit sign: a black box with three digits of 5x7 light dots, showing what the sign says to the train coming
	 * ("---" for no limit), blinking while the train is too fast, dark without a train.
	 */
	private static void litBox(SpeedSignBlockEntity be, Level level, PoseStack ms, MultiBufferSource buffer,
							   int light) {
		box(ms, buffer, light, METAL, -LIT_W / 2, 0, LIT_W / 2, LIT_H);
		Matrix4f pose = ms.last().pose();
		VertexConsumer consumer = buffer.getBuffer(RenderType.textBackground());
		// a dark grey bezel round the black face, and a visor above against the sun
		rect(pose, consumer, light, 0xFF3A3D40, -LIT_W / 2 + 0.2f, 0.2f, LIT_W / 2 - 0.2f, LIT_H - 0.2f, 0.01f);
		rect(pose, consumer, light, 0xFF0C0C0C, -LIT_W / 2 + 0.6f, 0.6f, LIT_W / 2 - 0.6f, LIT_H - 0.6f, 0.02f);
		SignalHeadRenderer.cuboid(pose, consumer, light, 0xFF2E3033, -LIT_W / 2, -0.4f, 0, LIT_W / 2, 0, 1.6f);

		LitSpeedSigns.Shown shown = be.getShown();
		String text = shown.value() == LitSpeedSigns.DARK ? ""
			: shown.value() == LitSpeedSigns.DASHES ? "---" : String.valueOf(Math.min(999, shown.value()));
		boolean on = !text.isEmpty() && !(shown.blinking() && level.getGameTime() / BLINK % 2 == 1);
		int color = 0xFF000000 | be.getColor().getTextureDiffuseColor();

		// 3 digits of 5 columns with a column between them, centred in the box; shorter numbers in the middle
		float gridW = (3 * 6 - 2) * PITCH + DOT;
		float gridH = 6 * PITCH + DOT;
		float left = -gridW / 2;
		float top = (LIT_H - gridH) / 2;
		int offset = (3 - text.length()) * 3;
		boolean[][] dots = new boolean[7][17];
		for (int i = 0; i < text.length() && on; i++) {
			String[] glyph = GLYPHS.get(text.charAt(i));
			if (glyph == null)
				continue;
			for (int row = 0; row < 7; row++)
				for (int col = 0; col < 5; col++)
					if (glyph[row].charAt(col) == '#')
						dots[row][offset + i * 6 + col] = true;
		}
		for (int row = 0; row < 7; row++)
			for (int col = 0; col < 17; col++) {
				float x = left + col * PITCH, y = top + row * PITCH;
				if (dots[row][col])
					rect(pose, consumer, LightTexture.FULL_BRIGHT, color, x, y, x + DOT, y + DOT, 0.05f);
				else
					rect(pose, consumer, light, 0xFF242424, x, y, x + DOT, y + DOT, 0.04f);
			}
	}

	/** A flat rectangle in one colour, drawn both ways round so it shows whichever way it is culled. */
	private static void rect(Matrix4f pose, VertexConsumer consumer, int light, int color, float x1, float y1,
							 float x2, float y2, float z) {
		float[][] corners = {{x1, y1}, {x2, y1}, {x2, y2}, {x1, y2}};
		for (int i = 0; i < 4; i++)
			consumer.addVertex(pose, corners[i][0], corners[i][1], z).setColor(color).setLight(light);
		for (int i = 3; i >= 0; i--)
			consumer.addVertex(pose, corners[i][0], corners[i][1], z).setColor(color).setLight(light);
	}

	private static void board(PoseStack ms, MultiBufferSource buffer, int light, float y) {
		box(ms, buffer, light, BOARD, -BOARD_W / 2, y, BOARD_W / 2, y + BOARD_H);
	}

	/** The speed in black, as large as fits the board. */
	private void number(PoseStack ms, MultiBufferSource buffer, int light, float y, String text) {
		// bold, like the heavy digits of real signs
		FormattedCharSequence bold = Component.literal(text).withStyle(ChatFormatting.BOLD).getVisualOrderText();
		int width = font.width(bold);
		float scale = Math.min(0.95f, (BOARD_W - 2.5f) / width);
		ms.pushPose();
		ms.translate(0, y + BOARD_H / 2, 0.05f);
		ms.scale(scale, scale * 1.15f, scale);
		font.drawInBatch(bold, -width / 2f + 0.5f, -3.5f, 0xFF111111, false, ms.last().pose(), buffer,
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

	@Override
	public int getViewDistance() {
		return RenderDistance.blocks();
	}
}
