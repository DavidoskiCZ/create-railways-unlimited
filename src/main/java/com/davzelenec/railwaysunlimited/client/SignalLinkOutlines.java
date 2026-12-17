package com.davzelenec.railwaysunlimited.client;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.LightSignalItem;
import com.davzelenec.railwaysunlimited.signal.SharedTrackPoint;
import com.davzelenec.railwaysunlimited.signal.SignalHeads;
import com.davzelenec.railwaysunlimited.track.AlignedTarget;
import com.simibubi.create.content.equipment.goggles.GogglesItem;
import com.simibubi.create.content.trains.track.TrackTargetingBehaviour;

import net.createmod.catnip.outliner.Outliner;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;

/**
 * The signal picked with a light signal in hand is outlined, like the stations picked with a speaker. With
 * Engineer's Goggles on, looking at a light signal shows the Create signal it shows (and that signal's point on
 * the track), and looking at a speed sign shows its point on the track and the signals of its mounted heads.
 */
public final class SignalLinkOutlines {
	private static final String KEY = "railways_unlimited_signal_link";
	private static final int SIGNAL_COLOR = 0x6FE06F;
	private static final int POINT_COLOR = 0xFFD24A;
	/** As the stations picked with a speaker. */
	private static final int PICKED_COLOR = 0x68C586;

	private SignalLinkOutlines() {}

	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		ClientLevel level = mc.level;
		if (level == null || mc.player == null)
			return;
		// the signal picked with the light signal in hand, like the stations picked with a speaker
		ItemStack held = mc.player.getMainHandItem();
		BlockPos picked = held.getItem() instanceof LightSignalItem ? held.get(RUBlocks.LINKED_SIGNAL.get()) : null;
		if (picked != null)
			Outliner.getInstance().showAABB(KEY + "_picked", new AABB(picked)).colored(PICKED_COLOR)
				.lineWidth(1 / 16f);

		if (!GogglesItem.isWearingGoggles(mc.player) || !(mc.hitResult instanceof BlockHitResult hit)
			|| hit.getType() != HitResult.Type.BLOCK)
			return;
		BlockPos pos = hit.getBlockPos();
		BlockState state = level.getBlockState(pos);
		BlockPos base = SpeedSignBlock.isMast(state) ? pos
			: state.getBlock() instanceof SpeedSignPostBlock ? SpeedSignPostBlock.signBelow(level, pos) : null;
		if (base == null)
			return;
		BlockState baseState = level.getBlockState(base);
		Vec3 from = Vec3.atCenterOf(baseState.getValue(SpeedSignBlock.WALL) ? base
			: base.above(baseState.getValue(SpeedSignBlock.HEIGHT) - 1));

		List<BlockPos> signals = new ArrayList<>();
		if (level.getBlockEntity(base) instanceof LightSignalBlockEntity head && head.getSignal() != null)
			signals.add(head.getSignal());
		if (level.getBlockEntity(base) instanceof SpeedSignBlockEntity sign) {
			for (SignalHeads.Mounted mounted : sign.getHeads())
				if (!signals.contains(mounted.signal()))
					signals.add(mounted.signal());
			point(level, "sign", from, sign.edgePoint, POINT_COLOR);
		}
		for (int i = 0; i < signals.size(); i++) {
			BlockPos signal = signals.get(i);
			Outliner.getInstance().showAABB(KEY + "_signal" + i, new AABB(signal).inflate(1 / 32d))
				.colored(SIGNAL_COLOR).lineWidth(1 / 16f);
			Outliner.getInstance().showLine(KEY + "_signal_line" + i, from, Vec3.atCenterOf(signal))
				.colored(SIGNAL_COLOR).lineWidth(1 / 32f);
			TrackTargetingBehaviour<?> link = SharedTrackPoint.ofSignal(level, signal);
			if (link != null)
				point(level, "signal" + i, Vec3.atCenterOf(signal), link, SIGNAL_COLOR);
		}
	}

	/** A box at a track link's exact point and a line to it from {@code from}. */
	private static void point(ClientLevel level, String name, Vec3 from, TrackTargetingBehaviour<?> link, int color) {
		@Nullable Vec3 point = AlignedTarget.point(level, link);
		if (point == null)
			return;
		Vec3 at = point.add(0, 0.15, 0);
		Outliner.getInstance().showAABB(KEY + "_" + name + "_point", new AABB(at, at).inflate(0.3, 0.1, 0.3))
			.colored(color).lineWidth(1 / 16f);
		Outliner.getInstance().showLine(KEY + "_" + name + "_point_line", from, at).colored(color)
			.lineWidth(1 / 32f);
	}
}
