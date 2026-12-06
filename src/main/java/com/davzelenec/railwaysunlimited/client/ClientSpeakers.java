package com.davzelenec.railwaysunlimited.client;

import java.util.HashMap;
import java.util.Map;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerPermissions;
import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;

import net.minecraft.client.Minecraft;
import net.minecraft.nbt.CompoundTag;

/**
 * The speakers screens look at: world speakers are block entities, speakers on trains are copies of the settings
 * the server sent (one object per speaker, so a screen sees updates).
 */
public final class ClientSpeakers {
	private static final Map<SpeakerRef, SpeakerBlockEntity> onTrains = new HashMap<>();

	private ClientSpeakers() {}

	@Nullable
	public static SpeakerBlockEntity get(SpeakerRef ref) {
		Minecraft mc = Minecraft.getInstance();
		if (!ref.onTrain())
			return mc.level != null && mc.level.getBlockEntity(ref.pos()) instanceof SpeakerBlockEntity speaker
				? speaker : null;
		return onTrains.get(ref);
	}

	/** May this player change speakers (the server checks again)? */
	public static boolean canEdit() {
		Minecraft mc = Minecraft.getInstance();
		return mc.player != null && SpeakerPermissions.check(mc.player, mc.hasSingleplayerServer());
	}

	public static void receive(SpeakerRef ref, CompoundTag data, boolean open, boolean editable) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level == null)
			return;
		if (open)
			onTrains.clear(); // only the speaker being opened matters
		SpeakerBlockEntity speaker = onTrains.computeIfAbsent(ref,
			r -> new SpeakerBlockEntity(r.pos(), RUBlocks.SPEAKER.get().defaultBlockState()));
		speaker.loadWithComponents(data, mc.level.registryAccess());
		if (open)
			SpeakerScreen.open(ref, editable);
	}
}
