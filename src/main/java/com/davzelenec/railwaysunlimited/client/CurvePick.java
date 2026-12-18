package com.davzelenec.railwaysunlimited.client;

import com.simibubi.create.content.trains.track.BezierConnection;
import com.simibubi.create.content.trains.track.TrackBlockOutline;
import com.simibubi.create.content.trains.track.TrackBlockOutline.BezierPointSelection;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.event.InputEvent;

/**
 * Pick block (the middle mouse button) on a track curve, which Create leaves to vanilla, which sees no block there:
 * angled tracks are all curves. It picks the curve's track, as on a straight track.
 */
public final class CurvePick {
	private CurvePick() {}

	/** Aimed at a block behind the curve: the curve is picked instead. */
	public static void click(InputEvent.InteractionKeyMappingTriggered event) {
		if (event.isPickBlock() && pickCurve()) {
			event.setCanceled(true);
			event.setSwingHand(false);
		}
	}

	/**
	 * Before the keys are handled each tick: aimed at nothing but the curve, vanilla does not even ask (no event), so
	 * the click is taken here.
	 */
	public static void tick() {
		Minecraft mc = Minecraft.getInstance();
		if (mc.screen != null || TrackBlockOutline.result == null
			|| mc.hitResult != null && mc.hitResult.getType() != net.minecraft.world.phys.HitResult.Type.MISS)
			return;
		while (mc.options.keyPickItem.consumeClick())
			pickCurve();
	}

	/** Picks the track of the curve under the crosshair. @return whether there is one */
	private static boolean pickCurve() {
		BezierPointSelection selection = TrackBlockOutline.result;
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		if (selection == null || player == null || mc.gameMode == null)
			return false;
		BezierConnection curve = selection.blockEntity().getConnections().get(selection.loc().curveTarget());
		if (curve == null)
			return false;
		pick(mc, player, curve.getMaterial().asStack());
		return true;
	}

	/** What vanilla does with a picked block's item: from the hotbar or inventory, or out of thin air in creative. */
	static void pick(Minecraft mc, LocalPlayer player, ItemStack stack) {
		if (stack.isEmpty())
			return;
		Inventory inventory = player.getInventory();
		int slot = inventory.findSlotMatchingItem(stack);
		if (player.getAbilities().instabuild) {
			inventory.setPickedItem(stack);
			mc.gameMode.handleCreativeModeItemAdd(player.getItemInHand(InteractionHand.MAIN_HAND),
				36 + inventory.selected);
		} else if (slot != -1) {
			if (Inventory.isHotbarSlot(slot))
				inventory.selected = slot;
			else
				mc.gameMode.handlePickItem(slot);
		}
	}
}
