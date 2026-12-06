package com.davzelenec.railwaysunlimited.speaker.train;

import com.davzelenec.railwaysunlimited.speaker.SpeakerRef;
import com.davzelenec.railwaysunlimited.speaker.SpeakerTarget;
import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.simibubi.create.content.contraptions.AbstractContraptionEntity;
import com.simibubi.create.content.trains.entity.CarriageContraptionEntity;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.player.Player;

/** Clicking a speaker on an assembled train opens its screen (sent by the server, which has the settings). */
public class SpeakerInteraction extends MovingInteractionBehaviour {
	@Override
	public boolean handlePlayerInteraction(Player player, InteractionHand hand, BlockPos localPos,
		AbstractContraptionEntity entity) {
		if (!(entity instanceof CarriageContraptionEntity carriage))
			return false;
		if (player instanceof ServerPlayer serverPlayer
			&& SpeakerTarget.find(serverPlayer, new SpeakerRef(carriage.getId(), localPos)) instanceof
				SpeakerTarget.OnTrain target)
			target.sendState(serverPlayer, true);
		return true;
	}
}
