package com.davzelenec.railwaysunlimited.client;

import java.util.Optional;

import javax.annotation.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.config.RUClientConfig;
import com.davzelenec.railwaysunlimited.gantry.GantryClick;
import com.davzelenec.railwaysunlimited.gantry.GantryLayout;
import com.davzelenec.railwaysunlimited.gantry.GantryPayment;
import com.davzelenec.railwaysunlimited.gantry.GantryStyle;
import com.davzelenec.railwaysunlimited.track.TrackAlignment.OnTrack;

import net.createmod.catnip.outliner.Outliner;
import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;

/**
 * Placing a signal gantry: a click on the first outer track, a click on the second (until then the gantry is shown
 * from the first to the track aimed at), then Ctrl + mouse wheel sets the height and Shift + mouse wheel the column
 * distance, while it is shown in the world with what it costs; another click builds it, a sneaking click forgets it.
 */
public final class GantryClient {
	private static final String KEY = "railways_unlimited_gantry_";
	private static final int COLOR = 0x68C5FF, BAD = 0xFF5555;

	@Nullable
	private static GantryClick first;
	@Nullable
	private static GantryClick second;
	private static int height, distance;
	private static GantryStyle style = GantryStyle.STEEL;
	@Nullable
	private static GantryLayout.Planned shown;
	@Nullable
	private static GantryClick shownFor;
	private static int lastHeight, lastDistance;

	private GantryClient() {}

	private static boolean holding() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && mc.screen == null && mc.player.getMainHandItem().is(RUBlocks.SIGNAL_GANTRY_ITEM.get());
	}

	@Nullable
	private static GantryClick aimed() {
		ParallelTrackClient.Target target = ParallelTrackClient.target();
		return target == null ? null : new GantryClick(target.source().pos(),
			Optional.ofNullable(target.source().curveKey()), target.aim());
	}

	private static void tell(LocalPlayer player, Component message) {
		player.displayClientMessage(message, true);
	}

	private static Component problem(GantryLayout.Problem problem) {
		return Component.translatable(problem.key).withStyle(ChatFormatting.RED);
	}

	private static void forget() {
		first = null;
		second = null;
		shown = null;
		shownFor = null;
		shownCost = null;
		costFor = null;
	}

	/** A use click with the gantry in hand. @return true when handled here */
	public static boolean click(InputEvent.InteractionKeyMappingTriggered event) {
		if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || !holding())
			return false;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		event.setCanceled(true);
		event.setSwingHand(false);
		if (player == null || mc.level == null)
			return true;
		if (player.isShiftKeyDown()) {
			if (first != null)
				tell(player, Component.translatable("railways_unlimited.signal_gantry.cleared")
					.withStyle(ChatFormatting.GOLD));
			forget();
			return true;
		}
		if (second != null) {
			GantryLayout.Planned planned = GantryLayout.plan(mc.level, first, second, height, distance);
			if (planned.layout() == null) {
				tell(player, problem(planned.problem()));
				return true;
			}
			confirm(player, planned.layout());
			return true;
		}
		GantryClick click = aimed();
		if (click == null) {
			tell(player, Component.translatable(first == null ? "railways_unlimited.signal_gantry.pick_first"
				: "railways_unlimited.signal_gantry.pick_second").withStyle(ChatFormatting.GOLD));
			return true;
		}
		if (first == null) {
			if (GantryLayout.firstPoint(mc.level, click) == null) {
				tell(player, problem(GantryLayout.Problem.NOT_TRACK));
				return true;
			}
			first = click;
			height = RUClientConfig.GANTRY_HEIGHT.get();
			style = GantryStyle.byId(RUClientConfig.GANTRY_STYLE.get());
			distance = RUClientConfig.GANTRY_DISTANCE.get();
			player.swing(InteractionHand.MAIN_HAND);
			tell(player, Component.translatable("railways_unlimited.signal_gantry.first_picked")
				.withStyle(ChatFormatting.GREEN));
			return true;
		}
		GantryLayout.Planned planned = GantryLayout.plan(mc.level, first, click, height, distance);
		if (planned.layout() == null) {
			tell(player, problem(planned.problem()));
			return true;
		}
		second = click;
		player.swing(InteractionHand.MAIN_HAND);
		return true;
	}

	/** Builds the gantry shown. */
	private static void confirm(LocalPlayer player, GantryLayout layout) {
		if (com.davzelenec.railwaysunlimited.gantry.GantryBuilder.groundTooHigh(
			com.davzelenec.railwaysunlimited.gantry.GantryShape.of(player.level(), layout))) {
			tell(player, Component.translatable("railways_unlimited.signal_gantry.ground_high")
				.withStyle(ChatFormatting.RED));
			return;
		}
		if (!player.isCreative() && !GantryPayment.canPay(player, style.needs(layout.cost(player.level())))) {
			{
				tell(player, Component.translatable("railways_unlimited.signal_gantry.missing")
					.withStyle(ChatFormatting.RED));
				return;
			}
		}
		net.neoforged.neoforge.network.PacketDistributor.sendToServer(
			new com.davzelenec.railwaysunlimited.network.GantryBuildPayload(first, second, height, distance,
				style.id));
		player.swing(InteractionHand.MAIN_HAND);
		forget();
	}

	/** Ctrl, Shift or Alt + mouse wheel while both tracks are picked: height, column distance or style. */
	public static void scroll(InputEvent.MouseScrollingEvent event) {
		if (second == null || !holding() || event.getScrollDeltaY() == 0)
			return;
		int step = event.getScrollDeltaY() > 0 ? 1 : -1;
		if (Screen.hasControlDown())
			height = Mth.clamp(height + step, GantryLayout.MIN_HEIGHT, GantryLayout.MAX_HEIGHT);
		else if (Screen.hasShiftDown())
			distance = Mth.clamp(distance + step, GantryLayout.MIN_DISTANCE, GantryLayout.MAX_DISTANCE);
		else if (Screen.hasAltDown()) {
			style = style.next(-step);
			RUClientConfig.GANTRY_STYLE.set(style.id);
		} else
			return;
		event.setCanceled(true);
	}

	/** Every client tick: the gantry shown where it would go, with what it costs. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (first == null || player == null || mc.level == null || !holding())
			return;
		GantryClick to = second != null ? second : aimed();
		OnTrack start = GantryLayout.firstPoint(mc.level, first);
		if (start == null) {
			forget();
			return;
		}
		marker(start.at(), COLOR, "first");
		if (to == null)
			return;
		if (shown == null || !to.equals(shownFor) || height != lastHeight || distance != lastDistance
			|| mc.level.getGameTime() % 10 == 0) {
			shown = GantryLayout.plan(mc.level, first, to, height, distance);
			shownFor = to;
			lastHeight = height;
			lastDistance = distance;
		}
		GantryLayout layout = shown.layout();
		if (layout == null) {
			if (second == null)
				marker(to.aim(), BAD, "second");
			return;
		}
		boolean tooHigh = com.davzelenec.railwaysunlimited.gantry.GantryBuilder.groundTooHigh(
			com.davzelenec.railwaysunlimited.gantry.GantryShape.of(mc.level, layout));
		draw(mc, layout, tooHigh ? BAD : second != null ? COLOR : 0xA0D8FF);
		if (shownCost == null || mc.level.getGameTime() % 5 == 0 || !layout.equals(costFor)) {
			shownCost = layout.cost(mc.level);
			costFor = layout;
		}
	}

	@Nullable
	private static GantryLayout.Cost shownCost;
	@Nullable
	private static GantryLayout costFor;

	/** The gantry shown now (for the HUD), or null. */
	@Nullable
	public static GantryLayout shownLayout() {
		if (first == null || shown == null || !holding())
			return null;
		return shown.layout();
	}

	/** The style picked for the gantry shown. */
	public static GantryStyle shownStyle() {
		return style;
	}

	/** What the gantry shown costs, or null. */
	@Nullable
	public static GantryLayout.Cost shownCost() {
		GantryLayout layout = shownLayout();
		return layout != null && layout.equals(costFor) ? shownCost : null;
	}

	private static void marker(Vec3 at, int color, String name) {
		Outliner.getInstance().showAABB(KEY + name, new net.minecraft.world.phys.AABB(at, at).inflate(0.2, 0.05, 0.2)
			.move(0, 0.2, 0)).colored(color).lineWidth(1 / 16f);
	}

	/** The deck (with the girder under it) and both columns down to the ground, as outlines turned with the gantry. */
	private static void draw(Minecraft mc, GantryLayout layout, int color) {
		Vec3 across = layout.across();
		Vec3 way = new Vec3(-across.z, 0, across.x);
		Vec3 a = layout.columnA(), b = layout.columnB();
		double deck = layout.deckY();
		Vec3 half = way.scale(GantryLayout.DECK_WIDTH / 2);
		Vec3 along = b.subtract(a);
		// half a column beyond each column's middle
		Vec3 start = a.subtract(across.scale(0.5)).subtract(half).with(net.minecraft.core.Direction.Axis.Y, deck - 1.5);
		box("deck", start, along.add(across), way.scale(GantryLayout.DECK_WIDTH), new Vec3(0, 1.5, 0), color);
		int i = 0;
		for (Vec3 column : new Vec3[] { a, b }) {
			double ground = GantryLayout.groundBelow(mc.level, column);
			Vec3 corner = new Vec3(column.x, ground, column.z).subtract(across.scale(0.5)).subtract(way.scale(0.5));
			box("column" + i++, corner, across, way, new Vec3(0, deck - 1.5 - ground, 0), color);
		}
	}

	/** The 12 edges of the box from {@code o} spanned by {@code x}, {@code y} (across) and {@code z} (up). */
	private static void box(String name, Vec3 o, Vec3 x, Vec3 y, Vec3 z, int color) {
		Vec3[] c = new Vec3[8];
		for (int i = 0; i < 8; i++)
			c[i] = o.add((i & 1) != 0 ? x : Vec3.ZERO).add((i & 2) != 0 ? y : Vec3.ZERO).add((i & 4) != 0 ? z : Vec3.ZERO);
		int[][] edges = { { 0, 1 }, { 2, 3 }, { 4, 5 }, { 6, 7 }, { 0, 2 }, { 1, 3 }, { 4, 6 }, { 5, 7 }, { 0, 4 },
			{ 1, 5 }, { 2, 6 }, { 3, 7 } };
		for (int e = 0; e < edges.length; e++)
			Outliner.getInstance().showLine(KEY + name + e, c[edges[e][0]], c[edges[e][1]]).colored(color)
				.lineWidth(1 / 16f);
	}
}
