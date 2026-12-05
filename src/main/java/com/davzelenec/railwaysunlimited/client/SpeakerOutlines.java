package com.davzelenec.railwaysunlimited.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerSelection;

import org.joml.Matrix4f;
import org.joml.Matrix4fStack;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;

import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Outlines the stations of a speaker, like Create shows the targets of a Mechanical Arm: the ones picked with the
 * speaker in hand, and the linked ones of a placed speaker the player looks at.
 */
public final class SpeakerOutlines {
	private static final int PICKED = 0x68C586;
	private static final int LINKED = 0x5B9BD5;
	private static final int HIGHLIGHTED = 0xFFB33C;

	/** Stations asked to be shown from the speaker screen, with the ticks left. */
	private static final Map<BlockPos, Integer> highlighted = new HashMap<>();

	private SpeakerOutlines() {}

	public static void highlight(BlockPos station, int ticks) {
		highlighted.put(station, ticks);
	}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			highlighted.clear();
			return;
		}

		highlighted.replaceAll((station, ticks) -> ticks - 1);
		highlighted.values().removeIf(ticks -> ticks <= 0);

		ItemStack held = mc.player.getMainHandItem();
		SpeakerSelection selection = held.is(RUBlocks.SPEAKER_ITEM.get())
			? held.get(RUBlocks.SPEAKER_SELECTION.get()) : null;
		if (selection != null && selection.dimension().equals(mc.level.dimension().location()))
			show("picked", selection.stations(), PICKED);

		HitResult hit = mc.hitResult;
		if (hit instanceof BlockHitResult blockHit && hit.getType() == HitResult.Type.BLOCK
			&& mc.level.getBlockEntity(blockHit.getBlockPos()) instanceof SpeakerBlockEntity speaker)
			show("linked", speaker.links().stream().map(SpeakerBlockEntity.Link::station).toList(), LINKED);
	}

	private static void show(String key, List<BlockPos> stations, int color) {
		for (BlockPos station : stations)
			Outliner.getInstance().showAABB("railways_unlimited_speaker_" + key + station.asLong(), new AABB(station))
				.colored(color)
				.lineWidth(1 / 16f);
	}

	/**
	 * Highlighted stations are drawn without depth test, so they show through walls like a target hit by a spectral
	 * arrow: a pulsing see-through box with its edges.
	 */
	public static void render(RenderLevelStageEvent event) {
		if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS || highlighted.isEmpty())
			return;
		Vec3 camera = event.getCamera().getPosition();
		Matrix4f pose = new Matrix4f(event.getModelViewMatrix())
			.translate((float) -camera.x, (float) -camera.y, (float) -camera.z);
		float pulse = 0.5f + 0.5f * Mth.sin((Minecraft.getInstance().level.getGameTime()
			+ event.getPartialTick().getGameTimeDeltaPartialTick(false)) * 0.25f);
		int r = HIGHLIGHTED >> 16 & 0xFF, g = HIGHLIGHTED >> 8 & 0xFF, b = HIGHLIGHTED & 0xFF;

		Matrix4fStack modelView = RenderSystem.getModelViewStack();
		modelView.pushMatrix();
		modelView.identity();
		RenderSystem.applyModelViewMatrix();
		RenderSystem.setShader(GameRenderer::getPositionColorShader);
		RenderSystem.disableDepthTest();
		RenderSystem.depthMask(false);
		RenderSystem.enableBlend();
		RenderSystem.defaultBlendFunc();
		RenderSystem.disableCull();

		Tesselator tesselator = Tesselator.getInstance();
		BufferBuilder faces = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
		int faceAlpha = (int) (40 + 50 * pulse);
		for (BlockPos station : highlighted.keySet())
			box(faces, pose, new AABB(station).inflate(0.02), r, g, b, faceAlpha);
		BufferUploader.drawWithShader(faces.buildOrThrow());

		RenderSystem.lineWidth(3);
		BufferBuilder lines = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
		int lineAlpha = (int) (170 + 85 * pulse);
		for (BlockPos station : highlighted.keySet())
			edges(lines, pose, new AABB(station).inflate(0.02), r, g, b, lineAlpha);
		BufferUploader.drawWithShader(lines.buildOrThrow());

		RenderSystem.lineWidth(1);
		RenderSystem.enableCull();
		RenderSystem.disableBlend();
		RenderSystem.depthMask(true);
		RenderSystem.enableDepthTest();
		modelView.popMatrix();
		RenderSystem.applyModelViewMatrix();
	}

	private static void box(BufferBuilder buffer, Matrix4f pose, AABB box, int r, int g, int b, int a) {
		float x0 = (float) box.minX, y0 = (float) box.minY, z0 = (float) box.minZ;
		float x1 = (float) box.maxX, y1 = (float) box.maxY, z1 = (float) box.maxZ;
		float[][] quads = {
			{ x0, y0, z0, x1, y0, z0, x1, y0, z1, x0, y0, z1 }, { x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0 },
			{ x0, y0, z0, x0, y1, z0, x1, y1, z0, x1, y0, z0 }, { x0, y0, z1, x1, y0, z1, x1, y1, z1, x0, y1, z1 },
			{ x0, y0, z0, x0, y0, z1, x0, y1, z1, x0, y1, z0 }, { x1, y0, z0, x1, y1, z0, x1, y1, z1, x1, y0, z1 } };
		for (float[] q : quads)
			for (int i = 0; i < 12; i += 3)
				buffer.addVertex(pose, q[i], q[i + 1], q[i + 2]).setColor(r, g, b, a);
	}

	private static void edges(BufferBuilder buffer, Matrix4f pose, AABB box, int r, int g, int b, int a) {
		float[] xs = { (float) box.minX, (float) box.maxX };
		float[] ys = { (float) box.minY, (float) box.maxY };
		float[] zs = { (float) box.minZ, (float) box.maxZ };
		for (float y : ys)
			for (float z : zs)
				line(buffer, pose, xs[0], y, z, xs[1], y, z, r, g, b, a);
		for (float x : xs)
			for (float z : zs)
				line(buffer, pose, x, ys[0], z, x, ys[1], z, r, g, b, a);
		for (float x : xs)
			for (float y : ys)
				line(buffer, pose, x, y, zs[0], x, y, zs[1], r, g, b, a);
	}

	private static void line(BufferBuilder buffer, Matrix4f pose, float x0, float y0, float z0, float x1, float y1,
		float z1, int r, int g, int b, int a) {
		buffer.addVertex(pose, x0, y0, z0).setColor(r, g, b, a);
		buffer.addVertex(pose, x1, y1, z1).setColor(r, g, b, a);
	}
}
