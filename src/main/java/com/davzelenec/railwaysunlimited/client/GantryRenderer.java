package com.davzelenec.railwaysunlimited.client;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity;
import com.davzelenec.railwaysunlimited.gantry.GantryShape;
import com.davzelenec.railwaysunlimited.gantry.GantryMount;
import com.davzelenec.railwaysunlimited.gantry.GantryMounts;
import com.davzelenec.railwaysunlimited.gantry.GantryStyle;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.world.inventory.InventoryMenu;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Draws a whole signal gantry from its controller: a lattice girder under a walkway of iron sheets with a railing
 * on both sides, a lattice column at each end down to its own ground, and a ladder on the outer side of each column.
 */
public class GantryRenderer implements BlockEntityRenderer<GantryBlockEntity> {
	private static final float BAR = 0.09f, CHORD = 0.12f;
	/** A column's corners from its middle, and how far its ladder is out from the middle. */
	private static final float CORNER = 0.42f, LADDER_OUT = CORNER + 0.12f;

	public GantryRenderer(BlockEntityRendererProvider.Context context) {}

	/** The textures of one style, and where the frame's texture runs across a bar. */
	private record Look(TextureAtlasSprite frame, float frameFrom, float frameTo, TextureAtlasSprite walkway,
						TextureAtlasSprite ladder, int tint, TextureAtlasSprite carrier) {
		static Look of(GantryStyle style) {
			var atlas = Minecraft.getInstance().getTextureAtlas(InventoryMenu.BLOCK_ATLAS);
			return new Look(atlas.apply(style.frame), style.frameFrom / 16f, style.frameTo / 16f,
				atlas.apply(style.walkway), atlas.apply(style.ladder), style.tint, atlas.apply(style.carrier()));
		}

		/** The look of the load-bearing beams (column posts, the girder's chords) and the uprights things hang on. */
		Look beams() {
			return carrier == frame ? this : new Look(carrier, 0, 1, walkway, ladder, -1, carrier);
		}
	}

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
		Look look = Look.of(be.style());
		ms.pushPose();
		ms.translate(shape.ax() - pos.getX(), shape.deckY() - pos.getY(), shape.az() - pos.getZ());
		ms.mulPose(new Quaternionf().rotationY((float) Math.atan2(-shape.acrossZ(), shape.acrossX())));
		VertexConsumer out = buffer.getBuffer(RenderType.solid());
		Matrix4f pose = ms.last().pose();
		float length = (float) l, half = (float) GantryShape.HALF_WIDTH;
		float plate = (float) -GantryShape.PLATE, bottom = (float) -GantryShape.GIRDER;
		float start = -0.5f, end = length + 0.5f;

		// the walkway, its texture a block a tile
		walkway(pose, out, lit, look, start, plate, -half, end, 0, half);

		// the girder: a lattice side under each edge of the walkway, cross beams between them
		int bays = Math.max(1, Mth.ceil(end - start));
		float bay = (end - start) / bays;
		for (float side : new float[] { -half + 0.1f, half - 0.1f }) {
			bar(pose, out, lit, look.beams(), start, plate - CHORD / 2, side, end, plate - CHORD / 2, side, CHORD);
			bar(pose, out, lit, look.beams(), start, bottom, side, end, bottom, side, CHORD);
			for (int i = 0; i <= bays; i++) {
				float u = start + i * bay;
				bar(pose, out, lit, look, u, bottom, side, u, plate, side, BAR);
				if (i < bays) {
					float u2 = u + bay;
					if (i % 2 == 0)
						bar(pose, out, lit, look, u, bottom, side, u2, plate, side, BAR);
					else
						bar(pose, out, lit, look, u, plate, side, u2, bottom, side, BAR);
				}
			}
		}
		for (int i = 0; i <= bays; i++) {
			float u = start + i * bay;
			bar(pose, out, lit, look, u, bottom, -half + 0.1f, u, bottom, half - 0.1f, BAR);
			if (i < bays)
				bar(pose, out, lit, look, u, bottom, -half + 0.1f, u + bay, bottom, half - 0.1f, BAR * 0.8f);
		}

		// the railing
		float rail = (float) GantryShape.RAILING;
		for (float side : new float[] { -half, half }) {
			bar(pose, out, lit, look, start, rail - 0.04f, side, end, rail - 0.04f, side, 0.08f);
			bar(pose, out, lit, look, start, rail / 2, side, end, rail / 2, side, 0.06f);
			bar(pose, out, lit, look, start, 0.08f, side, end, 0.08f, side, 0.05f);
			for (int i = 0; i <= bays; i++)
				bar(pose, out, lit, look, start + i * bay, 0, side, start + i * bay, rail, side, 0.08f);
		}

		// the carriers of what hangs on its sides
		for (BlockPos mountedPos : be.mounted()) {
			net.minecraft.world.level.block.entity.BlockEntity held = be.getLevel().getBlockEntity(mountedPos);
			GantryMount mount = GantryMount.of(held);
			if (mount != null)
				carrier(pose, out, lit, look.beams(), shape, mount, GantryMount.stackPixels(held) / 16);
		}

		// the columns and their ladders
		float groundA = (float) (shape.groundA() - shape.deckY()), groundB = (float) (shape.groundB() - shape.deckY());
		column(pose, out, lit, look, 0, groundA, plate, -1);
		column(pose, out, lit, look, length, groundB, plate, 1);
		// the ladders last: taking another buffer ends the one before
		VertexConsumer cutout = buffer.getBuffer(RenderType.cutout());
		ladder(pose, cutout, lit, look, -LADDER_OUT, groundA, 0);
		ladder(pose, cutout, lit, look, length + LADDER_OUT, groundB, 0);
		ms.popPose();
	}

	/**
	 * A thin upright just outside the railing, from the bottom of the girder up past what hangs on it, held by an arm
	 * from the bottom of the girder and one from the top of the railing.
	 */
	private static void carrier(Matrix4f pose, VertexConsumer out, int light, Look look, GantryShape shape,
								GantryMount mount, float stack) {
		double dx = mount.at().x - shape.ax(), dz = mount.at().z - shape.az();
		float u = (float) (dx * shape.acrossX() + dz * shape.acrossZ());
		float v = (float) (-dx * shape.acrossZ() + dz * shape.acrossX());
		float side = Math.signum(v), half = (float) GantryShape.HALF_WIDTH;
		float middle = side * (half + (float) GantryMounts.CARRIER_OUT);
		float size = (float) GantryMounts.CARRIER_HALF * 2;
		float bottom = (float) -GantryShape.GIRDER, rail = (float) GantryShape.RAILING;
		float top = Math.max(rail, bottom + stack + 0.05f);
		bar(pose, out, light, look, u, bottom, middle, u, top, middle, size);
		bar(pose, out, light, look, u, bottom + 0.05f, side * (half - 0.1f), u, bottom + 0.05f, middle, 0.08f);
		bar(pose, out, light, look, u, rail - 0.04f, side * half, u, rail - 0.04f, middle, 0.08f);
	}

	/** A lattice column centred at {@code u} from {@code ground} up to {@code top}, its ladder side {@code outward}. */
	private static void column(Matrix4f pose, VertexConsumer out, int light, Look look, float u, float ground,
							   float top, int outward) {
		float c = CORNER;
		float[][] corners = { { -c, -c }, { c, -c }, { c, c }, { -c, c } };
		for (float[] corner : corners)
			bar(pose, out, light, look.beams(), u + corner[0], ground, corner[1], u + corner[0], top, corner[1], CHORD);
		int steps = Math.max(1, Mth.ceil(top - ground));
		float step = (top - ground) / steps;
		for (int s = 0; s <= steps; s++) {
			float y = ground + s * step;
			for (int k = 0; k < 4; k++) {
				float[] a = corners[k], b = corners[(k + 1) % 4];
				bar(pose, out, light, look, u + a[0], y, a[1], u + b[0], y, b[1], BAR);
				if (s < steps) {
					float y2 = y + step;
					if ((s + k) % 2 == 0)
						bar(pose, out, light, look, u + a[0], y, a[1], u + b[0], y2, b[1], BAR);
					else
						bar(pose, out, light, look, u + b[0], y, b[1], u + a[0], y2, a[1], BAR);
				}
			}
		}
		// brackets holding the ladder (drawn later), on the outer face, up past the walkway to step onto it
		float x = u + outward * LADDER_OUT;
		for (float y = ground + 0.5f; y < top; y += 2)
			bar(pose, out, light, look, u + outward * c, y, -0.3f, x, y, -0.3f, 0.05f);
	}

	/** The style's ladder texture on a plane across the gantry at {@code x}, seen from both sides, a block a tile. */
	private static void ladder(Matrix4f m, VertexConsumer out, int light, Look look, float x, float y1, float y2) {
		TextureAtlasSprite sprite = look.ladder;
		int color = shade(look.tint, 0.9f);
		for (float y = y1; y < y2 - 1e-3f; y += 1) {
			float top = Math.min(y + 1, y2), v0 = sprite.getV(0), v1 = sprite.getV(top - y);
			float u0 = sprite.getU(0), u1 = sprite.getU(1);
			vertex(out, m, x, top, -0.5f, u0, v0, color, light);
			vertex(out, m, x, y, -0.5f, u0, v1, color, light);
			vertex(out, m, x, y, 0.5f, u1, v1, color, light);
			vertex(out, m, x, top, 0.5f, u1, v0, color, light);
			vertex(out, m, x, top, 0.5f, u1, v0, color, light);
			vertex(out, m, x, y, 0.5f, u1, v1, color, light);
			vertex(out, m, x, y, -0.5f, u0, v1, color, light);
			vertex(out, m, x, top, -0.5f, u0, v0, color, light);
		}
	}

	/**
	 * The walkway's plate, laid in whole plates turned with it: square ones, a block across (two on a walkway two
	 * blocks wide), as many along it as fit, all the same length, so every plate shows its whole texture.
	 */
	private static void walkway(Matrix4f m, VertexConsumer out, int light, Look look, float x1, float y1, float z1,
								float x2, float y2, float z2) {
		TextureAtlasSprite sprite = look.walkway;
		int across = Math.max(1, Math.round(z2 - z1));
		float plateWidth = (z2 - z1) / across;
		int along = Math.max(1, Math.round((x2 - x1) / plateWidth));
		float plateLength = (x2 - x1) / along;
		int top = shade(look.tint, 1f), bottom = shade(look.tint, 0.5f), side = shade(look.tint, 0.8f),
			end = shade(look.tint, 0.65f);
		float t = (y2 - y1) / plateWidth;
		for (int i = 0; i < along; i++) {
			float x = x1 + i * plateLength, xe = x + plateLength;
			for (int j = 0; j < across; j++) {
				float z = z1 + j * plateWidth, ze = z + plateWidth;
				face(out, m, light, top, sprite, 0, 1, 0, 1, x, y2, z, x, y2, ze, xe, y2, ze, xe, y2, z);
				face(out, m, light, bottom, sprite, 0, 1, 0, 1, x, y1, z, xe, y1, z, xe, y1, ze, x, y1, ze);
			}
			// the edges: a thin strip of the plate's border
			face(out, m, light, side, sprite, 0, t, 0, 1, x, y2, z2, x, y1, z2, xe, y1, z2, xe, y2, z2);
			face(out, m, light, side, sprite, 0, t, 0, 1, x, y2, z1, x, y1, z1, xe, y1, z1, xe, y2, z1);
		}
		for (int j = 0; j < across; j++) {
			float z = z1 + j * plateWidth, ze = z + plateWidth;
			face(out, m, light, end, sprite, 0, t, 0, 1, x1, y2, z, x1, y1, z, x1, y1, ze, x1, y2, ze);
			face(out, m, light, end, sprite, 0, t, 0, 1, x2, y2, z, x2, y1, z, x2, y1, ze, x2, y2, ze);
		}
	}

	/** A square bar of {@code size} from one point to another, the frame's texture along it a block a tile. */
	private static void bar(Matrix4f pose, VertexConsumer out, int light, Look look, float x1, float y1, float z1,
							float x2, float y2, float z2, float size) {
		Vector3f dir = new Vector3f(x2 - x1, y2 - y1, z2 - z1);
		float len = dir.length();
		if (len < 1e-4f)
			return;
		Matrix4f m = new Matrix4f(pose).translate(x1, y1, z1)
			.rotate(new Quaternionf().rotationTo(new Vector3f(1, 0, 0), dir.div(len)));
		float h = size / 2, a = look.frameFrom, b = look.frameTo;
		TextureAtlasSprite sprite = look.frame;
		int[] colors = { shade(look.tint, 1f), shade(look.tint, 0.55f), shade(look.tint, 0.8f), shade(look.tint, 0.7f) };
		float from = -h, to = len + h;
		for (float x = from; x < to - 1e-4f; x += 1) {
			float xe = Math.min(x + 1, to), v = xe - x;
			// the four long sides: the texture's length runs along the bar
			face(out, m, light, colors[0], sprite, a, b, 0, v, x, h, -h, x, h, h, xe, h, h, xe, h, -h);
			face(out, m, light, colors[1], sprite, a, b, 0, v, x, -h, h, x, -h, -h, xe, -h, -h, xe, -h, h);
			face(out, m, light, colors[2], sprite, a, b, 0, v, x, h, h, x, -h, h, xe, -h, h, xe, h, h);
			face(out, m, light, colors[3], sprite, a, b, 0, v, x, -h, -h, x, h, -h, xe, h, -h, xe, -h, -h);
		}
		face(out, m, light, colors[2], sprite, a, b, a, b, from, -h, -h, from, h, -h, from, h, h, from, -h, h);
		face(out, m, light, colors[2], sprite, a, b, a, b, to, -h, -h, to, -h, h, to, h, h, to, h, -h);
	}

	/**
	 * A quad, seen from both sides, with the part of the sprite from (u1, v1) to (u2, v2) (fractions of it): u runs
	 * from the first corner to the second, v from the second to the third.
	 */
	private static void face(VertexConsumer out, Matrix4f m, int light, int color, TextureAtlasSprite sprite,
							 float u1, float u2, float v1, float v2, float ax, float ay, float az, float bx, float by,
							 float bz, float cx, float cy, float cz, float dx, float dy, float dz) {
		float su1 = sprite.getU(u1), su2 = sprite.getU(u2), sv1 = sprite.getV(Math.min(v1, 1)),
			sv2 = sprite.getV(Math.min(v2, 1));
		vertex(out, m, ax, ay, az, su1, sv1, color, light);
		vertex(out, m, bx, by, bz, su2, sv1, color, light);
		vertex(out, m, cx, cy, cz, su2, sv2, color, light);
		vertex(out, m, dx, dy, dz, su1, sv2, color, light);
		vertex(out, m, dx, dy, dz, su1, sv2, color, light);
		vertex(out, m, cx, cy, cz, su2, sv2, color, light);
		vertex(out, m, bx, by, bz, su2, sv1, color, light);
		vertex(out, m, ax, ay, az, su1, sv1, color, light);
	}

	private static void vertex(VertexConsumer out, Matrix4f m, float x, float y, float z, float u, float v, int color,
							   int light) {
		out.addVertex(m, x, y, z).setColor(color).setUv(u, v).setLight(light).setNormal(0, 1, 0);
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
		return shape != null ? shape.bounds().inflate(1.5) : new AABB(be.getBlockPos());
	}

	@Override
	public int getViewDistance() {
		return RenderDistance.blocks();
	}
}
