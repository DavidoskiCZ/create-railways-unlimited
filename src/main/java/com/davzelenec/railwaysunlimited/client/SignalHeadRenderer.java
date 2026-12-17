package com.davzelenec.railwaysunlimited.client;

import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.simibubi.create.content.trains.signal.SignalBlockEntity.SignalState;

import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws a light signal head like the Czech ones: a narrow black housing with a rounded top and three lamps, yellow,
 * green and red from the top, each under a tube-like hood; the one for the signal's state lit (red blinking while
 * the signal is invalid), all dark without a signal. Sizes in pixels, from the top middle of its front; x to the
 * right and y down as seen from the front, z towards the viewer.
 */
public final class SignalHeadRenderer {
	private static final ResourceLocation METAL = RailwaysUnlimited.asResource("textures/block/speed_sign_metal.png");
	/** The housing. */
	public static final float WIDTH = 5.6f, HEIGHT = 15, DEPTH = 3;
	/** Lamp centres from the top, and the lamp size. */
	private static final float[] LAMPS = {3.6f, 7.8f, 12};
	private static final float LAMP = 3.2f;
	private static final int[] ON = {0xFFFFC21A, 0xFF35F06A, 0xFFFF2A1A};
	private static final int[] OFF = {0xFF3A3010, 0xFF10331A, 0xFF3A1010};
	private static final int HOUSING = 0xFF262626, HOOD = 0xFF1C1C1C, FACE = 0xFF0A0A0A;
	/** The metal of masts, arms and brackets. */
	public static final int MAST = 0xFF8C9196;

	private SignalHeadRenderer() {}

	public static void render(PoseStack ms, MultiBufferSource buffer, int light, @Nullable SignalState state,
							  long gameTime) {
		Matrix4f pose = ms.last().pose();
		VertexConsumer flat = buffer.getBuffer(RenderType.textBackground());
		float w = WIDTH / 2;
		// the housing, its top rounded off in steps
		cuboid(pose, flat, light, HOUSING, -w, 1.2f, -DEPTH, w, HEIGHT, 0);
		cuboid(pose, flat, light, HOUSING, -w + 0.6f, 0.4f, -DEPTH, w - 0.6f, 1.2f, 0);
		cuboid(pose, flat, light, HOUSING, -w + 1.6f, 0, -DEPTH, w - 1.6f, 0.4f, 0);
		rect(pose, flat, light, FACE, -w + 0.4f, 1.4f, w - 0.4f, HEIGHT - 0.4f, 0.02f);
		int lit = SignalHeads.litLamp(state, gameTime);
		for (int i = 0; i < LAMPS.length; i++) {
			float cy = LAMPS[i];
			boolean on = i == lit;
			int color = on ? ON[i] : OFF[i];
			int lampLight = on ? LightTexture.FULL_BRIGHT : light;
			float h = LAMP / 2;
			// a round lamp, built of rectangles: narrow and tall, wide and low, and the middle
			rect(pose, flat, lampLight, color, -h * 0.55f, cy - h, h * 0.55f, cy + h, 0.05f);
			rect(pose, flat, lampLight, color, -h, cy - h * 0.55f, h, cy + h * 0.55f, 0.05f);
			rect(pose, flat, lampLight, color, -h * 0.85f, cy - h * 0.85f, h * 0.85f, cy + h * 0.85f, 0.05f);
			hood(pose, flat, light, cy, h);
		}
	}

	/** A tube-like hood over a lamp centred at {@code cy}: a roof and two sides, shorter towards the front. */
	private static void hood(Matrix4f pose, VertexConsumer consumer, int light, float cy, float h) {
		float t = 0.35f, x = h + t, top = cy - h - t;
		cuboid(pose, consumer, light, HOOD, -x, top, 0, x, top + t, 2.4f);
		cuboid(pose, consumer, light, HOOD, -x, top + t, 0, -x + t, cy + h * 0.2f, 1.9f);
		cuboid(pose, consumer, light, HOOD, x - t, top + t, 0, x, cy + h * 0.2f, 1.9f);
		cuboid(pose, consumer, light, HOOD, -x, top + t, 1.9f, -x + t, cy - h * 0.4f, 2.4f);
		cuboid(pose, consumer, light, HOOD, x - t, top + t, 1.9f, x, cy - h * 0.4f, 2.4f);
	}

	/**
	 * A box in one colour, its faces shaded a little by the way they face (lit from above), drawn both ways round
	 * so it shows whichever way it is culled.
	 */
	public static void cuboid(Matrix4f pose, VertexConsumer consumer, int light, int color, float x1, float y1,
							  float z1, float x2, float y2, float z2) {
		// y goes down here: y1 is the top
		face(pose, consumer, light, shade(color, 1f), x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2);
		face(pose, consumer, light, shade(color, 0.55f), x1, y2, z1, x1, y2, z2, x2, y2, z2, x2, y2, z1);
		face(pose, consumer, light, shade(color, 0.85f), x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2);
		face(pose, consumer, light, shade(color, 0.85f), x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1);
		face(pose, consumer, light, shade(color, 0.7f), x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1);
		face(pose, consumer, light, shade(color, 0.7f), x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2);
	}

	private static int shade(int color, float factor) {
		int r = (int) (((color >> 16) & 0xFF) * factor), g = (int) (((color >> 8) & 0xFF) * factor),
			b = (int) ((color & 0xFF) * factor);
		return (color & 0xFF000000) | r << 16 | g << 8 | b;
	}

	private static void face(Matrix4f pose, VertexConsumer consumer, int light, int color, float ax, float ay,
							 float az, float bx, float by, float bz, float cx, float cy, float cz, float dx, float dy,
							 float dz) {
		float[][] corners = {{ax, ay, az}, {bx, by, bz}, {cx, cy, cz}, {dx, dy, dz}};
		for (int i = 0; i < 4; i++)
			consumer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(color).setLight(light);
		for (int i = 3; i >= 0; i--)
			consumer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(color).setLight(light);
	}

	/**
	 * A metal bar behind the head (or anything hanging), from {@code top} to {@code bottom}, two pixels wide and one
	 * deep, ending at {@code back}; closed at both ends.
	 */
	public static void rod(PoseStack ms, MultiBufferSource buffer, int light, float top, float bottom, float back) {
		metalBox(ms, buffer, light, -1, top, back - 1, 1, bottom, back);
	}

	/** A box of the metal of posts, closed on all sides (pixels; y down). */
	public static void metalBox(PoseStack ms, MultiBufferSource buffer, int light, float x1, float y1, float z1,
								float x2, float y2, float z2) {
		PoseStack.Pose pose = ms.last();
		VertexConsumer metal = buffer.getBuffer(RenderType.entityCutoutNoCull(METAL));
		// the post's strip of the texture, as long as the box (a block at most)
		float u1 = 7 / 16f, w = Math.min(1 - u1, (x2 - x1) / 16), d = Math.min(1 - u1, (z2 - z1) / 16);
		float h = Math.min(1, (y2 - y1) / 16);
		quad(pose, metal, light, x1, y1, z2, x2, y1, z2, x2, y2, z2, x1, y2, z2, u1, 0, u1 + w, h, 0, 0, 1);
		quad(pose, metal, light, x2, y1, z1, x1, y1, z1, x1, y2, z1, x2, y2, z1, u1, 0, u1 + w, h, 0, 0, -1);
		quad(pose, metal, light, x1, y1, z1, x1, y1, z2, x1, y2, z2, x1, y2, z1, u1, 0, u1 + d, h, -1, 0, 0);
		quad(pose, metal, light, x2, y1, z2, x2, y1, z1, x2, y2, z1, x2, y2, z2, u1, 0, u1 + d, h, 1, 0, 0);
		quad(pose, metal, light, x1, y1, z1, x2, y1, z1, x2, y1, z2, x1, y1, z2, u1, 0, u1 + w, d, 0, 1, 0);
		quad(pose, metal, light, x1, y2, z2, x2, y2, z2, x2, y2, z1, x1, y2, z1, u1, 0, u1 + w, d, 0, -1, 0);
	}

	private static void rect(Matrix4f pose, VertexConsumer consumer, int light, int color, float x1, float y1,
							 float x2, float y2, float z) {
		float[][] corners = {{x1, y1}, {x2, y1}, {x2, y2}, {x1, y2}};
		for (int i = 0; i < 4; i++)
			consumer.addVertex(pose, corners[i][0], corners[i][1], z).setColor(color).setLight(light);
		for (int i = 3; i >= 0; i--)
			consumer.addVertex(pose, corners[i][0], corners[i][1], z).setColor(color).setLight(light);
	}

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
}
