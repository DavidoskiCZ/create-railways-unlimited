package com.davzelenec.railwaysunlimited.client;

import org.jetbrains.annotations.Nullable;
import org.lwjgl.glfw.GLFW;

import com.davzelenec.railwaysunlimited.network.ParallelTrackPayload;
import com.davzelenec.railwaysunlimited.placement.ParallelTrack;
import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.trains.track.BezierTrackPointLocation;
import com.simibubi.create.content.trains.track.ITrackBlock;
import com.simibubi.create.content.trains.track.TrackBlockOutline;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.settings.IKeyConflictContext;
import net.neoforged.neoforge.client.settings.KeyConflictContext;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The client side of laying a parallel track: the key only counts while the player holds track and aims at track, so
 * other mods can use the same key everywhere else; the click with the key held sends the aimed track to the server.
 */
public final class ParallelTrackClient {
	private ParallelTrackClient() {}

	/** The aimed track and the aimed point on it. */
	public record Target(ParallelTrack.Source source, Vec3 aim) {}

	/**
	 * Active only while holding track and aiming at track. Other key bindings on the same key then do not fire (see
	 * KeyMappingLookupMixin); everywhere else they work as usual.
	 */
	public static final IKeyConflictContext CONTEXT = new IKeyConflictContext() {
		@Override
		public boolean isActive() {
			return applies();
		}

		@Override
		public boolean conflicts(IKeyConflictContext other) {
			// also with IN_GAME: a context that does not conflict with it is switched off by NeoForge while any
			// modifier key (Alt, Shift, Control) is held, so a binding on Left Alt itself would never count
			return other == this || other == KeyConflictContext.IN_GAME;
		}
	};

	/** Holding track in the main hand, in game, aiming at track. */
	public static boolean applies() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		return player != null && mc.screen == null && KeyConflictContext.IN_GAME.isActive()
			&& AllTags.AllBlockTags.TRACKS.matches(player.getMainHandItem()) && target() != null;
	}

	/** The key is down right now and it counts. */
	public static boolean held() {
		return isPhysicallyDown() && applies();
	}

	/**
	 * Read from the keyboard itself: the binding's own state can stay stuck when the key is released while it does
	 * not count (the player looked away from the track).
	 */
	private static boolean isPhysicallyDown() {
		InputConstants.Key key = RailwaysUnlimitedClient.PARALLEL_TRACK.getKey();
		if (key == InputConstants.UNKNOWN)
			return false;
		long window = Minecraft.getInstance().getWindow().getWindow();
		if (key.getType() == InputConstants.Type.MOUSE)
			return GLFW.glfwGetMouseButton(window, key.getValue()) == GLFW.GLFW_PRESS;
		return InputConstants.isKeyDown(window, key.getValue());
	}

	/** The track under the crosshair: a curve (Create keeps the one aimed at), or a track block. */
	@Nullable
	public static Target target() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null)
			return null;
		var curve = TrackBlockOutline.result;
		if (curve != null && curve.blockEntity() != null && !curve.blockEntity().isRemoved()) {
			BezierTrackPointLocation loc = curve.loc();
			return new Target(new ParallelTrack.Source(curve.blockEntity().getBlockPos(), loc.curveTarget()),
				aimedPoint(curve.vec()));
		}
		if (mc.hitResult instanceof BlockHitResult hit && hit.getType() == HitResult.Type.BLOCK
			&& mc.level.getBlockState(hit.getBlockPos()).getBlock() instanceof ITrackBlock)
			return new Target(new ParallelTrack.Source(hit.getBlockPos(), null), hit.getLocation());
		return null;
	}

	/**
	 * Create gives the point on the curve's middle line, which says nothing about the side: the aimed point is where
	 * the look meets the track's height there instead.
	 */
	private static Vec3 aimedPoint(Vec3 onCurve) {
		LocalPlayer player = Minecraft.getInstance().player;
		if (player == null)
			return onCurve;
		Vec3 eye = player.getEyePosition();
		Vec3 look = player.getLookAngle();
		if (Math.abs(look.y) < 1e-4)
			return onCurve;
		double t = (onCurve.y + 0.125 - eye.y) / look.y;
		if (t <= 0 || t > 64)
			return onCurve;
		return eye.add(look.scale(t));
	}

	/** A click with the key held lays the parallel track. @return true when the click was handled here */
	public static boolean click(InputEvent.InteractionKeyMappingTriggered event) {
		if (!event.isUseItem() || event.getHand() != InteractionHand.MAIN_HAND || !held())
			return false;
		Target target = target();
		LocalPlayer player = Minecraft.getInstance().player;
		if (target == null || player == null)
			return false;
		PacketDistributor.sendToServer(new ParallelTrackPayload(target.source().pos(),
			java.util.Optional.ofNullable(target.source().curveKey()), target.aim()));
		player.swing(InteractionHand.MAIN_HAND);
		event.setSwingHand(false);
		return true;
	}
}
