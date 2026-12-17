package com.davzelenec.railwaysunlimited.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity;
import com.davzelenec.railwaysunlimited.gantry.GantryShape;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Draws a whole signal gantry from its controller: a lattice girder under a walkway of iron sheets with a railing
 * on both sides, a lattice column at each end down to its own ground, and a ladder on the outer side of each column.
 */
public class GantryRenderer implements BlockEntityRenderer<GantryBlockEntity> {
	private static final int STEEL = 0xFF4B5056, STEEL_LIGHT = 0xFF686E75, SHEET = 0xFF9DA2A8, SHEET_DARK = 0xFF7D8288,
		LADDER = 0xFF5E544A;
	private static final float BAR = 0.09f, CHORD = 0.12f;

	public GantryRenderer(BlockEntityRendererProvider.Context context) {}

	@Override
	public void render(GantryBlockEntity be, float partialTick, PoseStack ms, MultiBufferSource buffer, int light,
					   int overlay) {
		GantryShape shape = be.shape();
		if (!be.isController() || shape == null || be.getLevel() == null)
			return;
		BlockPos pos = be.getBlockPos();
		double l = shape.length();
		int lit = LevelRenderer.getLightColor(be.getLevel(), BlockPos.containing(
			(shape.ax() + shape.ax() + shape.acrossX() * l) / 2, shape.deckY() + 1,
			(shape.az() + shape.az() + shape.acrossZ() * l) / 2));
		ms.pushPose();
		ms.translate(shape.ax() - pos.getX(), shape.deckY() - pos.getY(), shape.az() - pos.getZ());
		ms.mulPose(new Quaternionf().rotationY((float) Math.atan2(-shape.acrossZ(), shape.acrossX())));
		VertexConsumer out = buffer.getBuffer(RenderType.textBackground());
		Matrix4f pose = ms.last().pose();
		float length = (float) l, half = (float) GantryShape.HALF_WIDTH;
		float plate = (float) -GantryShape.PLATE, bottom = (float) -GantryShape.GIRDER;
		float start = -0.5f, end = length + 0.5f;

		// the walkway: iron sheets with grooves across
		box(pose, out, lit, SHEET, start, plate, -half, end, 0, half);
		for (float u = start + 0.25f; u < end; u += 0.5f)
			box(pose, out, lit, SHEET_DARK, u - 0.02f, 0, -half + 0.1f, u + 0.02f, 0.004f, half - 0.1f);

		// the girder: a lattice side under each edge of the walkway, cross beams between them
		int bays = Math.max(1, Mth.ceil(end - start));
		float bay = (end - start) / bays;
		for (float side : new float[] { -half + 0.1f, half - 0.1f }) {
			bar(pose, out, lit, STEEL, start, plate - CHORD / 2, side, end, plate - CHORD / 2, side, CHORD);
			bar(pose, out, lit, STEEL, start, bottom, side, end, bottom, side, CHORD);
			for (int i = 0; i <= bays; i++) {
				float u = start + i * bay;
				bar(pose, out, lit, STEEL, u, bottom, side, u, plate, side, BAR);
				if (i < bays) {
					float u2 = u + bay;
					if (i % 2 == 0)
						bar(pose, out, lit, STEEL_LIGHT, u, bottom, side, u2, plate, side, BAR);
					else
						bar(pose, out, lit, STEEL_LIGHT, u, plate, side, u2, bottom, side, BAR);
				}
			}
		}
		for (int i = 0; i <= bays; i++) {
			float u = start + i * bay;
			bar(pose, out, lit, STEEL, u, bottom, -half + 0.1f, u, bottom, half - 0.1f, BAR);
			if (i < bays)
				bar(pose, out, lit, STEEL_LIGHT, u, bottom, -half + 0.1f, u + bay, bottom, half - 0.1f, BAR * 0.8f);
		}

		// the railing
		float rail = (float) GantryShape.RAILING;
		for (float side : new float[] { -half + 0.06f, half - 0.06f }) {
			bar(pose, out, lit, STEEL_LIGHT, start, rail - 0.04f, side, end, rail - 0.04f, side, 0.08f);
			bar(pose, out, lit, STEEL_LIGHT, start, rail / 2, side, end, rail / 2, side, 0.06f);
			bar(pose, out, lit, STEEL, start, 0.08f, side, end, 0.08f, side, 0.05f);
			for (int i = 0; i <= bays; i++)
				bar(pose, out, lit, STEEL, start + i * bay, 0, side, start + i * bay, rail, side, 0.08f);
		}

		// the columns and their ladders
		column(pose, out, lit, 0, (float) (shape.groundA() - shape.deckY()), plate, -1);
		column(pose, out, lit, length, (float) (shape.groundB() - shape.deckY()), plate, 1);
		ms.popPose();
	}

	/** A lattice column centred at {@code u} from {@code ground} up to {@code top}, its ladder on side {@code out}. */
	private static void column(Matrix4f pose, VertexConsumer out, int light, float u, float ground, float top,
							   int outward) {
		float c = 0.42f;
		float[][] corners = { { -c, -c }, { c, -c }, { c, c }, { -c, c } };
		for (float[] corner : corners)
			bar(pose, out, light, STEEL, u + corner[0], ground, corner[1], u + corner[0], top, corner[1], CHORD);
		int steps = Math.max(1, Mth.ceil(top - ground));
		float step = (top - ground) / steps;
		for (int s = 0; s <= steps; s++) {
			float y = ground + s * step;
			for (int k = 0; k < 4; k++) {
				float[] a = corners[k], b = corners[(k + 1) % 4];
				bar(pose, out, light, STEEL, u + a[0], y, a[1], u + b[0], y, b[1], BAR);
				if (s < steps) {
					float y2 = y + step;
					if ((s + k) % 2 == 0)
						bar(pose, out, light, STEEL_LIGHT, u + a[0], y, a[1], u + b[0], y2, b[1], BAR);
					else
						bar(pose, out, light, STEEL_LIGHT, u + b[0], y, b[1], u + a[0], y2, a[1], BAR);
				}
			}
		}
		// the ladder, on the outer face, up past the walkway to step onto it
		float x = u + outward * (c + 0.18f), railTop = (float) GantryShape.RAILING;
		for (float side : new float[] { -0.3f, 0.3f })
			bar(pose, out, light, LADDER, x, ground, side, x, railTop, side, 0.07f);
		for (float y = ground + 0.25f; y < railTop; y += 0.25f)
			bar(pose, out, light, LADDER, x, y, -0.3f, x, y, 0.3f, 0.05f);
		for (float y = ground + 0.25f; y < top; y += 1)
			bar(pose, out, light, STEEL, u + outward * c, y, -0.3f, x, y, -0.3f, 0.05f);
	}

	/** A square bar of {@code size} from one point to another. */
	private static void bar(Matrix4f pose, VertexConsumer out, int light, int color, float x1, float y1, float z1,
							float x2, float y2, float z2, float size) {
		Vector3f dir = new Vector3f(x2 - x1, y2 - y1, z2 - z1);
		float len = dir.length();
		if (len < 1e-4f)
			return;
		Matrix4f m = new Matrix4f(pose).translate(x1, y1, z1)
			.rotate(new Quaternionf().rotationTo(new Vector3f(1, 0, 0), dir.div(len)));
		float h = size / 2;
		box(m, out, light, color, -h, -h, -h, len + h, h, h);
	}

	/** A box in one colour, its faces shaded by the way they face, drawn both ways round. */
	private static void box(Matrix4f m, VertexConsumer out, int light, int color, float x1, float y1, float z1,
							float x2, float y2, float z2) {
		quad(m, out, light, shade(color, 1f), x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
		quad(m, out, light, shade(color, 0.5f), x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
		quad(m, out, light, shade(color, 0.8f), x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
		quad(m, out, light, shade(color, 0.8f), x1, y1, z1, x1, y2, z1, x2, y2, z1, x2, y1, z1);
		quad(m, out, light, shade(color, 0.65f), x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
		quad(m, out, light, shade(color, 0.65f), x2, y1, z1, x2, y2, z1, x2, y2, z2, x2, y1, z2);
	}

	private static void quad(Matrix4f m, VertexConsumer out, int light, int color, float ax, float ay, float az,
							 float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
		out.addVertex(m, ax, ay, az).setColor(color).setLight(light);
		out.addVertex(m, bx, by, bz).setColor(color).setLight(light);
		out.addVertex(m, cx, cy, cz).setColor(color).setLight(light);
		out.addVertex(m, dx, dy, dz).setColor(color).setLight(light);
		out.addVertex(m, dx, dy, dz).setColor(color).setLight(light);
		out.addVertex(m, cx, cy, cz).setColor(color).setLight(light);
		out.addVertex(m, bx, by, bz).setColor(color).setLight(light);
		out.addVertex(m, ax, ay, az).setColor(color).setLight(light);
	}

	private static int shade(int color, float factor) {
		int r = (int) (((color >> 16) & 0xFF) * factor), g = (int) (((color >> 8) & 0xFF) * factor),
			b = (int) ((color & 0xFF) * factor);
		return (color & 0xFF000000) | r << 16 | g << 8 | b;
	}

	@Override
	public boolean shouldRenderOffScreen(GantryBlockEntity be) {
		return true;
	}

	@Override
	public AABB getRenderBoundingBox(GantryBlockEntity be) {
		GantryShape shape = be.shape();
		return shape != null ? shape.bounds() : new AABB(be.getBlockPos());
	}

	@Override
	public int getViewDistance() {
		return RenderDistance.blocks();
	}
}
