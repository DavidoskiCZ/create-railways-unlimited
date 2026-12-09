package com.davzelenec.railwaysunlimited.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.davzelenec.railwaysunlimited.speaker.Emitter;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * Shows where a speaker group is heard, turned on from the speaker screen: bands lying on the ground around each of
 * the group's loaded speakers, at the edge of its range (outer) and of full volume (inner). A speaker is heard in
 * all directions, so the circle is the cut of its range at the ear height of a player standing on the ground below
 * it; the band then follows the terrain near that height. Parts inside another speaker's area are left out, as
 * more speakers only widen it. Worked out every half second, drawn as is in between.
 */
public final class SpeakerRanges {
	private static final int OUTER = 0x5B9BD5;
	private static final int INNER = 0x68C586;
	/** Width of a band, in blocks. */
	private static final float WIDTH = 0.25f;
	private static final double EAR = 1.62;
	/** How far up and down from the ground below its speaker a band looks for the ground. */
	private static final int SEARCH = 12;

	/** The group shown: its key, or for a speaker linked to no station its position; null when nothing is. */
	@Nullable
	private static String group;
	@Nullable
	private static BlockPos alone;
	/** The speaker whose screen is open, with the range its slider shows (not saved yet); -1 for none. */
	@Nullable
	private static BlockPos previewPos;
	private static int previewRange = -1;
	/** Quads to draw: x, y, z of four corners and the color, each. */
	private static List<float[]> bands = List.of();
	private static int refresh;

	private record Circle(Vec3 center, int range, double ground) {}

	private SpeakerRanges() {}

	public static boolean showing(SpeakerBlockEntity speaker) {
		String key = speaker.groupKey();
		return key != null ? key.equals(group) : speaker.getBlockPos().equals(alone);
	}

	/** Shows the group of {@code speaker}, or hides it when it is shown. */
	public static void toggle(SpeakerBlockEntity speaker) {
		if (showing(speaker)) {
			group = null;
			alone = null;
		} else {
			group = speaker.groupKey();
			alone = group == null ? speaker.getBlockPos().immutable() : null;
		}
		refresh = 0;
	}

	/** The range the open speaker screen shows for {@code pos}; -1 when it closes. */
	public static void preview(@Nullable BlockPos pos, int range) {
		if (range != previewRange || !Objects.equals(pos, previewPos))
			refresh = 0;
		previewPos = pos;
		previewRange = range;
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null || mc.player == null) {
			group = null;
			alone = null;
			bands = List.of();
			return;
		}
		if (group == null && alone == null) {
			bands = List.of();
			return;
		}
		if (refresh-- > 0)
			return;
		refresh = 10;
		List<Circle> found = new ArrayList<>();
		if (alone != null) {
			if (mc.level.getBlockEntity(alone) instanceof SpeakerBlockEntity speaker)
				found.add(circle(mc.level, speaker));
			else
				alone = null; // broken
		} else {
			ChunkPos center = mc.player.chunkPosition();
			int radius = mc.options.getEffectiveRenderDistance();
			for (int x = -radius; x <= radius; x++)
				for (int z = -radius; z <= radius; z++) {
					LevelChunk chunk = mc.level.getChunkSource().getChunk(center.x + x, center.z + z, false);
					if (chunk == null)
						continue;
					for (BlockEntity be : chunk.getBlockEntities().values())
						if (be instanceof SpeakerBlockEntity speaker && Objects.equals(speaker.groupKey(), group))
							found.add(circle(mc.level, speaker));
				}
		}
		bands = bands(mc.level, found);
	}

	private static Circle circle(Level level, SpeakerBlockEntity speaker) {
		BlockPos pos = speaker.getBlockPos();
		int range = previewRange >= 0 && pos.equals(previewPos) ? previewRange : speaker.range();
		double ground = pos.getY();
		for (int dy = 0; dy <= 32; dy++) { // the ground below the speaker (or where it stands)
			Double top = top(level, pos.getX(), pos.getY() - dy, pos.getZ());
			if (top != null) {
				ground = top;
				break;
			}
		}
		return new Circle(pos.getCenter(), range, ground);
	}

	/** The top of the block at this height when it can be stood on and the block above is free; else null. */
	@Nullable
	private static Double top(Level level, int x, int y, int z) {
		BlockPos below = new BlockPos(x, y - 1, z);
		VoxelShape shape = level.getBlockState(below).getCollisionShape(level, below);
		if (shape.isEmpty())
			return null;
		BlockPos at = new BlockPos(x, y, z);
		if (level.getBlockState(at).isCollisionShapeFullBlock(level, at))
			return null;
		return y - 1 + shape.max(Direction.Axis.Y);
	}

	private static List<float[]> bands(Level level, List<Circle> circles) {
		int n = circles.size();
		double[] cx = new double[n], cz = new double[n], outer = new double[n], inner = new double[n];
		for (int i = 0; i < n; i++) {
			Circle c = circles.get(i);
			double dy = c.ground() + EAR - c.center().y;
			cx[i] = c.center().x;
			cz[i] = c.center().z;
			outer[i] = cut(c.range(), dy);
			inner[i] = cut(c.range() * Emitter.FULL_SHARE, dy);
		}
		List<float[]> quads = new ArrayList<>();
		for (int i = 0; i < n; i++) {
			band(quads, level, i, circles.get(i).ground(), cx, cz, outer, OUTER);
			band(quads, level, i, circles.get(i).ground(), cx, cz, inner, INNER);
		}
		return quads;
	}

	/** Band {@code i} of {@code radii} on the ground, without the parts inside another circle of the same kind. */
	private static void band(List<float[]> quads, Level level, int i, double ground, double[] cx, double[] cz,
		double[] radii, int color) {
		double r = radii[i];
		if (r <= 0)
			return;
		int segments = Math.clamp((int) (2 * Math.PI * r / 0.5), 32, 2048);
		double half = WIDTH / 2;
		for (int s = 0; s < segments; s++) {
			double a0 = 2 * Math.PI * s / segments, a1 = 2 * Math.PI * (s + 1) / segments;
			double mid = (a0 + a1) / 2;
			double mx = cx[i] + r * Math.cos(mid), mz = cz[i] + r * Math.sin(mid);
			if (!outside(mx, mz, i, cx, cz, radii))
				continue;
			float y = (float) (ground(level, mx, mz, ground) + 0.03);
			float[] q = new float[13];
			double[][] corners = { { a0, r - half }, { a0, r + half }, { a1, r + half }, { a1, r - half } };
			for (int k = 0; k < 4; k++) {
				q[k * 3] = (float) (cx[i] + corners[k][1] * Math.cos(corners[k][0]));
				q[k * 3 + 1] = y;
				q[k * 3 + 2] = (float) (cz[i] + corners[k][1] * Math.sin(corners[k][0]));
			}
			q[12] = Float.intBitsToFloat(color);
			quads.add(q);
		}
	}

	/** The ground at this spot near {@code near}: the nearest height that can be stood on, else {@code near}. */
	private static double ground(Level level, double x, double z, double near) {
		int bx = (int) Math.floor(x), bz = (int) Math.floor(z), by = (int) Math.floor(near + 0.01);
		for (int d = 0; d <= SEARCH; d++) {
			Double top = top(level, bx, by + d, bz);
			if (top != null)
				return top;
			if (d > 0 && (top = top(level, bx, by - d, bz)) != null)
				return top;
		}
		return near;
	}

	public static void render(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || bands.isEmpty())
			return;
		Vec3 camera = event.getCamera().getPosition();
		Matrix4f pose = new Matrix4f(event.getModelViewMatrix())
			.translate((float) -camera.x, (float) -camera.y, (float) -camera.z);
		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		modelView.identity();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.setShader(GameRenderer::getPositionColorShader);
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableCull();
		BufferBuilder buffer = Tesselator.getInstance().begin(VertexFormat.Mode.QUADS,
			DefaultVertexFormat.POSITION_COLOR);
		for (float[] q : bands) {
			int color = Float.floatToRawIntBits(q[12]);
			int red = color >> 16 & 0xFF, green = color >> 8 & 0xFF, blue = color & 0xFF;
			for (int k = 0; k < 4; k++)
				buffer.addVertex(pose, q[k * 3], q[k * 3 + 1], q[k * 3 + 2]).setColor(red, green, blue, 200);
		}
		BufferUploader.drawWithShader(buffer.buildOrThrow());
		RenderSystem.enableCull();
		RenderSystem.disableBlend();
		RenderSystem.depthMask(true);
		modelView.popMatrix();
		RenderSystem.applyModelViewMatrix();
	}

	/** The radius of a sphere of {@code radius} cut at {@code dy} above or below its center; 0 when it misses. */
	private static double cut(double radius, double dy) {
		double squared = radius * radius - dy * dy;
		return squared > 0 ? Math.sqrt(squared) : 0;
	}

	private static boolean outside(double x, double z, int self, double[] cx, double[] cz, double[] radii) {
		for (int j = 0; j < cx.length; j++) {
			if (j == self || radii[j] <= 0)
				continue;
			double dx = x - cx[j], dz = z - cz[j];
			if (dx * dx + dz * dz < radii[j] * radii[j] - 1e-6)
				return false;
		}
		return true;
	}
}
