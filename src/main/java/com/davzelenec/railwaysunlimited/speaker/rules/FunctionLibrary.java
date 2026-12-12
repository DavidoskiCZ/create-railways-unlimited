package com.davzelenec.railwaysunlimited.speaker.rules;

import com.davzelenec.railwaysunlimited.DataVersion;
import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.network.FunctionsPayload;

import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.saveddata.SavedData;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Announcement functions shared by every speaker of the world (or server). Everyone can use them, only operators
 * (and the owner of a single player world) can change them.
 */
public class FunctionLibrary extends SavedData {
	private static final String NAME = "railways_unlimited_functions";
	private static final Factory<FunctionLibrary> FACTORY = new Factory<>(FunctionLibrary::new, FunctionLibrary::load,
		null);

	private List<AnnouncementFunction> functions = new ArrayList<>();

	public static FunctionLibrary get(MinecraftServer server) {
		return server.overworld().getDataStorage().computeIfAbsent(FACTORY, NAME);
	}

	public List<AnnouncementFunction> functions() {
		return functions;
	}

	public static boolean canEdit(ServerPlayer player) {
		return player.hasPermissions(2) || player.server.isSingleplayerOwner(player.getGameProfile());
	}

	public void replace(List<AnnouncementFunction> newFunctions, MinecraftServer server) {
		functions = new ArrayList<>(newFunctions);
		setDirty();
		for (ServerPlayer player : server.getPlayerList().getPlayers())
			sendTo(player);
	}

	public void sendTo(ServerPlayer player) {
		CompoundTag tag = new CompoundTag();
		tag.put("Functions", AnnouncementFunction.writeAll(functions));
		PacketDistributor.sendToPlayer(player, new FunctionsPayload(tag, canEdit(player)));
	}

	private static FunctionLibrary load(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.read(tag, "shared functions");
		FunctionLibrary library = new FunctionLibrary();
		library.functions = AnnouncementFunction.readAll(tag.getList("Functions", Tag.TAG_COMPOUND));
		return library;
	}

	@Override
	public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
		DataVersion.write(tag);
		tag.put("Functions", AnnouncementFunction.writeAll(functions));
		return tag;
	}
}
