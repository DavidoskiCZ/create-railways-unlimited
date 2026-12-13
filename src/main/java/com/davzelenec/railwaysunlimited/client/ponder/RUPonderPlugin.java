package com.davzelenec.railwaysunlimited.client.ponder;

import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.RUBlocks;
import com.simibubi.create.infrastructure.ponder.AllCreatePonderTags;

import net.createmod.ponder.api.registration.PonderPlugin;
import net.createmod.ponder.api.registration.PonderSceneRegistrationHelper;
import net.createmod.ponder.api.registration.PonderTagRegistrationHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.ItemLike;

/** The mod's Ponder scenes (hold W over the speaker or speed sign item), also listed under Create's train tag. */
public class RUPonderPlugin implements PonderPlugin {
	@Override
	public String getModId() {
		return RailwaysUnlimited.MOD_ID;
	}

	@Override
	public void registerScenes(PonderSceneRegistrationHelper<ResourceLocation> helper) {
		PonderSceneRegistrationHelper<ItemLike> items = helper.withKeyFunction(
			item -> BuiltInRegistries.ITEM.getKey(item.asItem()));
		items.forComponents(RUBlocks.SPEAKER_ITEM.get())
			.addStoryBoard("speaker/linking", SpeakerScenes::linking)
			.addStoryBoard("speaker/editor", EditorScenes::editor);
		items.forComponents(RUBlocks.SPEED_SIGN_ITEM.get())
			.addStoryBoard("speed_sign/sign", SpeedSignScenes::sign);
	}

	@Override
	public void registerTags(PonderTagRegistrationHelper<ResourceLocation> helper) {
		PonderTagRegistrationHelper<ItemLike> items = helper.withKeyFunction(
			item -> BuiltInRegistries.ITEM.getKey(item.asItem()));
		items.addToTag(AllCreatePonderTags.TRAIN_RELATED).add(RUBlocks.SPEAKER_ITEM.get()).add(RUBlocks.SPEED_SIGN_ITEM.get());
	}
}
