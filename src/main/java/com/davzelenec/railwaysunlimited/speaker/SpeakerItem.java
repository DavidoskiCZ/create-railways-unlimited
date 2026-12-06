package com.davzelenec.railwaysunlimited.speaker;

import java.util.List;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.simibubi.create.AllBlocks;
import com.simibubi.create.content.trains.station.GlobalStation;
import com.simibubi.create.content.trains.station.StationBlockEntity;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.common.util.TriState;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;

/**
 * Click station blocks to pick the stations the speaker announces for (click again to drop one, sneak-click
 * elsewhere to clear), then place it. The pick stays on the stack for the next speakers of the same group.
 */
public class SpeakerItem extends BlockItem {
	public SpeakerItem(Block block, Properties properties) {
		super(block, properties);
	}

	/** Clicking a station with the speaker must pick it instead of opening the station's screen. */
	public static void stationClicksPickStations(PlayerInteractEvent.RightClickBlock event) {
		if (event.getItemStack().getItem() instanceof SpeakerItem
			&& AllBlocks.TRACK_STATION.has(event.getLevel().getBlockState(event.getPos())))
			event.setUseBlock(TriState.FALSE);
	}

	@Override
	public InteractionResult useOn(UseOnContext context) {
		Player player = context.getPlayer();
		Level level = context.getLevel();
		BlockPos pos = context.getClickedPos();
		ItemStack stack = context.getItemInHand();
		if (player == null)
			return super.useOn(context);

		if (AllBlocks.TRACK_STATION.has(level.getBlockState(pos))) {
			if (level.isClientSide)
				return InteractionResult.SUCCESS;
			if (player instanceof ServerPlayer serverPlayer && !SpeakerPermissions.canEdit(serverPlayer)) {
				player.displayClientMessage(Component.translatable("railways_unlimited.speaker.no_permission")
					.withStyle(ChatFormatting.RED), true);
				return InteractionResult.SUCCESS;
			}
			ResourceLocation dimension = level.dimension().location();
			SpeakerSelection selection = stack.get(RUBlocks.SPEAKER_SELECTION.get());
			if (selection == null || !selection.dimension().equals(dimension))
				selection = new SpeakerSelection(dimension, List.of());
			boolean adding = !selection.stations().contains(pos);
			selection = selection.toggle(pos);
			if (selection.stations().isEmpty())
				stack.remove(RUBlocks.SPEAKER_SELECTION.get());
			else
				stack.set(RUBlocks.SPEAKER_SELECTION.get(), selection);
			Component name = Component.literal(stationName(level, pos)).withStyle(ChatFormatting.WHITE);
			player.displayClientMessage(Component.translatable(adding
					? "railways_unlimited.speaker.station_added" : "railways_unlimited.speaker.station_removed",
				name, selection.stations().size()).withStyle(adding ? ChatFormatting.GREEN : ChatFormatting.GOLD),
				true);
			return InteractionResult.SUCCESS;
		}

		if (player.isShiftKeyDown() && stack.has(RUBlocks.SPEAKER_SELECTION.get())) {
			if (!level.isClientSide) {
				stack.remove(RUBlocks.SPEAKER_SELECTION.get());
				player.displayClientMessage(Component.translatable("railways_unlimited.speaker.selection_cleared")
					.withStyle(ChatFormatting.GOLD), true);
			}
			return InteractionResult.SUCCESS;
		}
		return super.useOn(context);
	}

	@Override
	protected boolean updateCustomBlockEntityTag(BlockPos pos, Level level, Player player, ItemStack stack,
		BlockState state) {
		boolean result = super.updateCustomBlockEntityTag(pos, level, player, stack, state);
		SpeakerSelection selection = stack.get(RUBlocks.SPEAKER_SELECTION.get());
		if (level.isClientSide || selection == null || player == null
			|| !selection.dimension().equals(level.dimension().location())
			|| !(level.getBlockEntity(pos) instanceof SpeakerBlockEntity speaker))
			return result;
		if (player instanceof ServerPlayer serverPlayer && !SpeakerPermissions.canEdit(serverPlayer)) {
			player.displayClientMessage(Component.translatable("railways_unlimited.speaker.no_permission")
				.withStyle(ChatFormatting.RED), true);
			return result;
		}
		int rejected = speaker.linkStations(selection.stations());
		int linked = selection.stations().size() - rejected;
		if (rejected > 0)
			player.displayClientMessage(Component.translatable("railways_unlimited.speaker.linked_some", linked,
				rejected, RUServerConfig.maxStationDistance()).withStyle(ChatFormatting.RED), true);
		else
			player.displayClientMessage(Component.translatable("railways_unlimited.speaker.linked", linked)
				.withStyle(ChatFormatting.GREEN), true);
		return true;
	}

	/** Drops picked stations that were broken meanwhile (only where the world is loaded). */
	@Override
	public void inventoryTick(ItemStack stack, Level level, Entity entity, int slot, boolean selected) {
		if (level.isClientSide || level.getGameTime() % 20 != slot % 20)
			return;
		SpeakerSelection selection = stack.get(RUBlocks.SPEAKER_SELECTION.get());
		if (selection == null || !selection.dimension().equals(level.dimension().location()))
			return;
		List<BlockPos> kept = selection.stations().stream()
			.filter(pos -> !level.isLoaded(pos) || AllBlocks.TRACK_STATION.has(level.getBlockState(pos)))
			.toList();
		if (kept.size() == selection.stations().size())
			return;
		if (kept.isEmpty())
			stack.remove(RUBlocks.SPEAKER_SELECTION.get());
		else
			stack.set(RUBlocks.SPEAKER_SELECTION.get(), new SpeakerSelection(selection.dimension(), kept));
	}

	static String stationName(Level level, BlockPos pos) {
		if (level.getBlockEntity(pos) instanceof StationBlockEntity sbe) {
			GlobalStation station = sbe.getStation();
			if (station != null)
				return station.name;
		}
		return "?";
	}

	@Override
	public void appendHoverText(ItemStack stack, TooltipContext context, List<Component> tooltip,
		TooltipFlag flag) {
		super.appendHoverText(stack, context, tooltip, flag);
		SpeakerSelection selection = stack.get(RUBlocks.SPEAKER_SELECTION.get());
		if (selection != null)
			tooltip.add(Component.translatable("railways_unlimited.speaker.tooltip.selected",
				selection.stations().size()).withStyle(ChatFormatting.GOLD));
	}
}
