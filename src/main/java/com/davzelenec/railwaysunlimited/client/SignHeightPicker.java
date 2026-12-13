package com.davzelenec.railwaysunlimited.client;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.network.SpeedSignHeightPayload;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import net.createmod.catnip.outliner.Outliner;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Picking how tall a sign's post is by looking at it: the post reaches up to where the player looks, a click sets
 * it, a sneak-click or walking away leaves it as it was.
 */
public final class SignHeightPicker {
	private static final double MAX_DISTANCE = 16;
	private static final int COLOR = 0x95CD41;

	@Nullable
	private static BlockPos sign;
	private static int height = 1;
	/** Clicks count once the click that started picking is let go. */
	private static boolean armed;

	private SignHeightPicker() {}

	public static void start(BlockPos pos) {
		sign = pos.immutable();
		armed = false;
		height = 1;
	}

	public static boolean active() {
		return sign != null;
	}

	public static void tick() {
		if (sign == null)
			return;
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null || mc.level == null) {
			sign = null;
			return;
		}
		BlockState state = mc.level.getBlockState(sign);
		if (!(state.getBlock() instanceof SpeedSignBlock) || state.getValue(SpeedSignBlock.WALL)
			|| mc.player.distanceToSqr(Vec3.atCenterOf(sign)) > MAX_DISTANCE * MAX_DISTANCE) {
			stop(mc);
			return;
		}
		if (!mc.options.keyUse.isDown() && !mc.options.keyAttack.isDown())
			armed = true;

		height = aimedHeight(mc);
		Outliner.getInstance().showAABB("railways_unlimited_sign_height",
				new AABB(sign.getX() + 0.25, sign.getY(), sign.getZ() + 0.25,
					sign.getX() + 0.75, sign.getY() + height, sign.getZ() + 0.75))
			.colored(COLOR)
			.lineWidth(1 / 16f);
		mc.player.displayClientMessage(Component.translatable("railways_unlimited.speed_sign.height.picking", height)
			.withStyle(ChatFormatting.GREEN), true);
	}

	/** Up to where the player looks along the post, as far as there is room. */
	private static int aimedHeight(Minecraft mc) {
		Vec3 eye = mc.player.getEyePosition();
		Vec3 look = mc.player.getViewVector(1);
		double dx = sign.getX() + 0.5 - eye.x, dz = sign.getZ() + 0.5 - eye.z;
		double horizontal = look.x * look.x + look.z * look.z;
		double y;
		if (horizontal < 1e-6)
			y = look.y > 0 ? Double.MAX_VALUE : -Double.MAX_VALUE;
		else {
			// where the look comes closest to the post, seen from above
			double t = Math.max(0, (dx * look.x + dz * look.z) / horizontal);
			y = eye.y + look.y * t;
		}
		double above = y - sign.getY();
		int wanted = above >= SpeedSignBlock.MAX_HEIGHT ? SpeedSignBlock.MAX_HEIGHT
			: Math.max(1, (int) Math.floor(above) + 1);
		int fits = 1;
		while (fits < wanted && SpeedSignBlock.canBeTall(mc.level, sign, fits + 1))
			fits++;
		return fits;
	}

	/** While picking, clicks set the height (or with sneaking leave it) instead of using or hitting anything. */
	public static void click(InputEvent.InteractionKeyMappingTriggered event) {
		if (sign == null)
			return;
		event.setCanceled(true);
		event.setSwingHand(false);
		if (!armed)
			return;
		Minecraft mc = Minecraft.getInstance();
		if (!mc.player.isShiftKeyDown())
			PacketDistributor.sendToServer(new SpeedSignHeightPayload(sign, height));
		stop(mc);
	}

	private static void stop(Minecraft mc) {
		sign = null;
		if (mc.player != null)
			mc.player.displayClientMessage(Component.empty(), true);
	}
}
