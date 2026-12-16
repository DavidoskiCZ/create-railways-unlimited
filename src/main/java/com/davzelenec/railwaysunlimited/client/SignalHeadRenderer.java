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
 * Draws a light signal head: a black housing with three lamps, yellow, green and red from the top, the one for the
 * signal's state lit (red blinking while the signal is invalid), all dark without a signal. Sizes in pixels, from
 * the top middle of its front; x to the right and y down as seen from the front, z towards the viewer.
 */
public final class SignalHeadRenderer {
	private static final ResourceLocation METAL = RailwaysUnlimited.asResource("textures/block/speed_sign_metal.png");
	/** The housing. */
	public static final float WIDTH = 6, HEIGHT = 15, DEPTH = 2;
	/** Lamp centres from the top, and the lamp size. */
	private static final float[] LAMPS = {3, 7.5f, 12};
	private static final float LAMP = 3.4f;
	private static final int[] ON = {0xFFFFC21A, 0xFF35F06A, 0xFFFF2A1A};
	private static final int[] OFF = {0xFF3A3010, 0xFF10331A, 0xFF3A1010};

	private SignalHeadRenderer() {}

	public static void render(PoseStack ms, MultiBufferSource buffer, int light, @Nullable SignalState state,
							  long gameTime) {
		housing(ms, buffer, light);
		Matrix4f pose = ms.last().pose();
		VertexConsumer flat = buffer.getBuffer(RenderType.textBackground());
		rect(pose, flat, light, 0xFF0A0A0A, -WIDTH / 2 + 0.4f, 0.4f, WIDTH / 2 - 0.4f, HEIGHT - 0.4f, 0.02f);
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
			// a hood over it
			hood(pose, flat, light, cy - h - 0.3f, h + 0.3f);
		}
	}

	/** The metal box of the housing, behind its black front. */
	private static void housing(PoseStack ms, MultiBufferSource buffer, int light) {
		PoseStack.Pose pose = ms.last();
		VertexConsumer metal = buffer.getBuffer(RenderType.entityCutoutNoCull(METAL));
		float x1 = -WIDTH / 2, x2 = WIDTH / 2, y1 = 0, y2 = HEIGHT, z = -DEPTH;
		quad(pose, metal, light, x1, y1, 0, x2, y1, 0, x2, y2, 0, x1, y2, 0, 0, 0, 1, 1, 0, 0, 1);
		quad(pose, metal, light, x2, y1, z, x1, y1, z, x1, y2, z, x2, y2, z, 0, 0, 1, 1, 0, 0, -1);
		quad(pose, metal, light, x1, y1, z, x2, y1, z, x2, y1, 0, x1, y1, 0, 0, 0, 1, 2 / 16f, 0, -1, 0);
		quad(pose, metal, light, x1, y2, 0, x2, y2, 0, x2, y2, z, x1, y2, z, 0, 0, 1, 2 / 16f, 0, 1, 0);
		quad(pose, metal, light, x1, y1, z, x1, y1, 0, x1, y2, 0, x1, y2, z, 0, 0, 2 / 16f, 1, -1, 0, 0);
		quad(pose, metal, light, x2, y1, 0, x2, y1, z, x2, y2, z, x2, y2, 0, 0, 0, 2 / 16f, 1, 1, 0, 0);
	}

	/** A small roof sticking out above a lamp, at {@code y}, {@code half} wide each way. */
	private static void hood(Matrix4f pose, VertexConsumer consumer, int light, float y, float half) {
		float depth = 1.2f;
		int color = 0xFF141414;
		float[][] corners = {{-half, y, 0}, {half, y, 0}, {half, y, depth}, {-half, y, depth}};
		for (int i = 0; i < 4; i++)
			consumer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(color).setLight(light);
		for (int i = 3; i >= 0; i--)
			consumer.addVertex(pose, corners[i][0], corners[i][1], corners[i][2]).setColor(color).setLight(light);
	}

	/** A metal bar behind the head (or anything hanging), from {@code top} to {@code bottom}, two pixels wide. */
	public static void rod(PoseStack ms, MultiBufferSource buffer, int light, float top, float bottom, float back) {
		PoseStack.Pose pose = ms.last();
		VertexConsumer metal = buffer.getBuffer(RenderType.entityCutoutNoCull(METAL));
		float x1 = -1, x2 = 1, z1 = back - 1, z2 = back;
		quad(pose, metal, light, x1, top, z2, x2, top, z2, x2, bottom, z2, x1, bottom, z2, 0, 0, 1 / 8f, 1, 0, 0, 1);
		quad(pose, metal, light, x2, top, z1, x1, top, z1, x1, bottom, z1, x2, bottom, z1, 0, 0, 1 / 8f, 1, 0, 0, -1);
		quad(pose, metal, light, x1, top, z1, x1, top, z2, x1, bottom, z2, x1, bottom, z1, 0, 0, 1 / 16f, 1, -1, 0, 0);
		quad(pose, metal, light, x2, top, z2, x2, top, z1, x2, bottom, z1, x2, bottom, z2, 0, 0, 1 / 16f, 1, 1, 0, 0);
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
