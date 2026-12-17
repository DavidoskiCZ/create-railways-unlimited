package com.davzelenec.railwaysunlimited.client;

import java.util.Objects;
import java.util.Optional;

import javax.annotation.Nullable;

import org.lwjgl.glfw.GLFW;

import com.davzelenec.railwaysunlimited.network.AlignTrackTargetPayload;
import com.davzelenec.railwaysunlimited.track.TrackAlignment;
import com.mojang.blaze3d.platform.InputConstants;

import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Holding the align key with a speed sign or signal in hand: a click on track lines it up with the nearest speed sign
 * or signal of the track alongside ({@link TrackAlignment}); while aiming at track, a line shows from that one to
 * where the point goes.
 */
public final class AlignClient {
	private static final String KEY = "railways_unlimited_align";
	private static final int COLOR = 0x68C5FF;

	/** Counts only with a speed sign or signal in the main hand, in game. */
	public static final IKeyConflictContext CONTEXT = new IKeyConflictContext() {
		@Override
		public boolean isActive() {
			return holding();
		}

		@Override
		public boolean conflicts(IKeyConflictContext other) {
			// also with IN_GAME: a context that does not conflict with it is switched off by NeoForge while any
			// modifier key (Alt, Shift, Control) is held, so a binding on Left Alt itself would never count
			return other == this || other == KeyConflictContext.IN_GAME;
		}
	};

	private record Shown(ParallelTrackClient.Target target, Vec3 look) {}

	@Nullable
	private static Shown lastShown;
	@Nullable
	private static TrackAlignment.Aligned lastAligned;

	private AlignClient() {}

	private static boolean holding() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		return player != null && mc.screen == null && KeyConflictContext.IN_GAME.isActive()
			&& AlignTrackTargetPayload.lines(player.getMainHandItem());
	}

	/** The key is down (read from the keyboard: the binding can stay stuck) and it counts. */
	public static boolean held() {
		if (!holding())
			return false;
		InputConstants.Key key = RailwaysUnlimitedClient.ALIGN_TARGET.getKey();
		if (key == InputConstants.UNKNOWN)
			return false;
		long window = Minecraft.getInstance().getWindow().getWindow();
		if (key.getType() == InputConstants.Type.MOUSE)
			return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
		return InputConstants.isKeyDown(window, key.getValue())
			|| ScriptedKeys.HELD.contains(key.getValue());
	}

	private static Vec3 look(LocalPlayer player) {
		return player.getLookAngle();
	}

	/** Every client tick: the line from the neighbour's sign or signal to where the point would go. */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		ParallelTrackClient.Target target = held() ? ParallelTrackClient.target() : null;
		if (target == null || player == null || mc.level == null) {
			lastShown = null;
			lastAligned = null;
			return;
		}
		Shown shown = new Shown(target, look(player));
		if (!sameAs(shown, lastShown)) {
			lastShown = shown;
			lastAligned = TrackAlignment.find(mc.level, target.source().pos(), target.source().curveKey(),
				target.aim(), shown.look());
		}
		TrackAlignment.Aligned aligned = lastAligned;
		if (aligned == null)
			return;
		Vec3 lift = new Vec3(0, 0.2, 0);
		Outliner.getInstance().showLine(KEY + "_line", aligned.reference().at().add(lift), aligned.point().add(lift))
			.colored(COLOR)
			.lineWidth(1 / 16f);
		Outliner.getInstance().showAABB(KEY + "_point", new AABB(aligned.point(), aligned.point())
				.inflate(0.15, 0.05, 0.15).move(lift))
			.colored(COLOR)
			.lineWidth(1 / 16f);
		Outliner.getInstance().showAABB(KEY + "_reference", new AABB(aligned.reference().at(),
				aligned.reference().at()).inflate(0.15, 0.05, 0.15).move(lift))
			.colored(COLOR)
			.lineWidth(1 / 16f);
	}

	/** Worked out again only when the aim moves a bit or the look turns. */
	private static boolean sameAs(Shown a, @Nullable Shown b) {
		return b != null && Objects.equals(a.target().source(), b.target().source())
			&& a.target().aim().distanceToSqr(b.target().aim()) < 0.01 && a.look().dot(b.look()) > 0.999;
	}

	/** A click on track with the key held lines the item up there. @return true when handled here */
	public static boolean click(InputEvent.InteractionKeyMappingTriggered event) {
		if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || !held())
			return false;
		LocalPlayer player = Minecraft.getInstance().player;
		ParallelTrackClient.Target target = ParallelTrackClient.target();
		if (target == null || player == null || player.isShiftKeyDown())
			return false;
		PacketDistributor.sendToServer(new AlignTrackTargetPayload(target.source().pos(),
			Optional.ofNullable(target.source().curveKey()), target.aim(), look(player)));
		player.swing(InteractionHand.MAIN_HAND);
		event.setSwingHand(false);
		event.setCanceled(true);
		return true;
	}
}
