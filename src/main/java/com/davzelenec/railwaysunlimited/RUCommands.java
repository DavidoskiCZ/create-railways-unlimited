package com.davzelenec.railwaysunlimited;

import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundTransfer;
import com.davzelenec.railwaysunlimited.config.ServerOptions;
import com.davzelenec.railwaysunlimited.network.ServerOptionsPayload;
import com.mojang.brigadier.CommandDispatcher;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * {@code /railways_unlimited sounds reload}: rescans the shared sounds folder and sends changes to everyone.
 * {@code /railways_unlimited options}: opens the server options screen for operators.
 */
public final class RUCommands {
	private RUCommands() {}

	public static void register(CommandDispatcher<CommandSourceStack> dispatcher) {
		dispatcher.register(Commands.literal(RailwaysUnlimited.MOD_ID)
			.then(Commands.literal("options")
				.requires(source -> source.hasPermission(ServerOptions.PERMISSION))
				.executes(context -> {
					PacketDistributor.sendToPlayer(context.getSource().getPlayerOrException(),
						new ServerOptionsPayload(new CompoundTag()));
					return 1;
				}))
			.then(Commands.literal("sounds")
				.then(Commands.literal("reload")
					.requires(source -> source.hasPermission(2))
					.executes(context -> {
						CommandSourceStack source = context.getSource();
						ServerSoundLibrary.ScanResult result = ServerSoundLibrary.scan();
						SoundTransfer.sendIndexToAll(source.getServer());
						source.sendSuccess(() -> Component.translatable("railways_unlimited.command.sounds_reloaded",
							result.files(), result.bytes() / 1024), true);
						for (String skipped : result.skipped())
							source.sendSuccess(() -> Component.translatable("railways_unlimited.command.sound_skipped",
								skipped).withStyle(ChatFormatting.GOLD), false);
						return result.files();
					}))));
	}
}
