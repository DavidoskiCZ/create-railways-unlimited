package com.davzelenec.railwaysunlimited;

import com.davzelenec.railwaysunlimited.signal.LightSignalBlock;
import com.davzelenec.railwaysunlimited.signal.LightSignalBlockEntity;
import com.davzelenec.railwaysunlimited.signal.LightSignalItem;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;
import com.davzelenec.railwaysunlimited.sign.SpeedSignItem;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPoint;
import com.davzelenec.railwaysunlimited.sign.SpeedSignPostBlock;
import com.davzelenec.railwaysunlimited.block.AngledTrackBlock;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlock;
import com.davzelenec.railwaysunlimited.speaker.SpeakerBlockEntity;
import com.davzelenec.railwaysunlimited.speaker.SpeakerItem;
import com.davzelenec.railwaysunlimited.speaker.SpeakerSelection;
import com.simibubi.create.AllBlockEntityTypes;
import com.simibubi.create.AllCreativeModeTabs;

import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;

import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.event.BuildCreativeModeTabContentsEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

public final class RUBlocks {
	private static final DeferredRegister.Blocks BLOCKS = DeferredRegister.createBlocks(RailwaysUnlimited.MOD_ID);
	private static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(RailwaysUnlimited.MOD_ID);
	private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES =
		DeferredRegister.create(Registries.BLOCK_ENTITY_TYPE, RailwaysUnlimited.MOD_ID);
	private static final DeferredRegister.DataComponents COMPONENTS =
		DeferredRegister.createDataComponents(Registries.DATA_COMPONENT_TYPE, RailwaysUnlimited.MOD_ID);

	public static final DeferredBlock<AngledTrackBlock> ANGLED_TRACK = BLOCKS.register("angled_track",
		() -> new AngledTrackBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.METAL)
			.strength(0.8f)
			.sound(SoundType.METAL)
			.noOcclusion()
			.noLootTable()
			.pushReaction(PushReaction.BLOCK)
			.forceSolidOn()));

	public static final DeferredBlock<SpeakerBlock> SPEAKER = BLOCKS.register("speaker",
		() -> new SpeakerBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_GRAY)
			.strength(1.5f)
			.sound(SoundType.NETHERITE_BLOCK)
			.noOcclusion()));

	public static final DeferredItem<SpeakerItem> SPEAKER_ITEM = ITEMS.register("speaker",
		() -> new SpeakerItem(SPEAKER.get(), new Item.Properties()));

	@SuppressWarnings("DataFlowIssue")
	public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpeakerBlockEntity>> SPEAKER_BLOCK_ENTITY =
		BLOCK_ENTITIES.register("speaker",
			() -> BlockEntityType.Builder.of(SpeakerBlockEntity::new, SPEAKER.get()).build(null));

	public static final DeferredBlock<SpeedSignBlock> SPEED_SIGN = BLOCKS.register("speed_sign",
		() -> new SpeedSignBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_YELLOW)
			.strength(1f)
			.sound(SoundType.METAL)
			.noOcclusion()
			.dynamicShape()
			.pushReaction(PushReaction.BLOCK)));

	/** The upper part of a tall speed sign's post. */
	public static final DeferredBlock<SpeedSignPostBlock> SPEED_SIGN_POST = BLOCKS.register("speed_sign_post",
		() -> new SpeedSignPostBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.METAL)
			.strength(1f)
			.sound(SoundType.METAL)
			.noOcclusion()
			.noLootTable()
			.pushReaction(PushReaction.BLOCK)));

	/** Picks a point on the track like Create's signals, then places the sign. */
	public static final DeferredItem<SpeedSignItem> SPEED_SIGN_ITEM = ITEMS.register("speed_sign",
		() -> new SpeedSignItem(SPEED_SIGN.get(), new Item.Properties()));

	@SuppressWarnings("DataFlowIssue")
	public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<SpeedSignBlockEntity>>
		SPEED_SIGN_BLOCK_ENTITY = BLOCK_ENTITIES.register("speed_sign",
			() -> BlockEntityType.Builder.of(SpeedSignBlockEntity::new, SPEED_SIGN.get()).build(null));

	/** A light signal: three lamps showing a Create signal's state, on a post or hanging. */
	public static final DeferredBlock<LightSignalBlock> LIGHT_SIGNAL = BLOCKS.register("light_signal",
		() -> new LightSignalBlock(BlockBehaviour.Properties.of()
			.mapColor(MapColor.COLOR_BLACK)
			.strength(1f)
			.sound(SoundType.METAL)
			.noOcclusion()
			.dynamicShape()
			.pushReaction(PushReaction.BLOCK)));

	public static final DeferredItem<LightSignalItem> LIGHT_SIGNAL_ITEM = ITEMS.register("light_signal",
		() -> new LightSignalItem(LIGHT_SIGNAL.get(), new Item.Properties()));

	@SuppressWarnings("DataFlowIssue")
	public static final DeferredHolder<BlockEntityType<?>, BlockEntityType<LightSignalBlockEntity>>
		LIGHT_SIGNAL_BLOCK_ENTITY = BLOCK_ENTITIES.register("light_signal",
			() -> BlockEntityType.Builder.of(LightSignalBlockEntity::new, LIGHT_SIGNAL.get()).build(null));

	public static final DeferredBlock<com.davzelenec.railwaysunlimited.gantry.GantryBlock> SIGNAL_GANTRY =
		BLOCKS.register("signal_gantry", () -> new com.davzelenec.railwaysunlimited.gantry.GantryBlock(
			BlockBehaviour.Properties.of()
				.mapColor(MapColor.METAL)
				.strength(3f, 6f)
				.sound(SoundType.NETHERITE_BLOCK)
				.noOcclusion()
				.noLootTable()
				.dynamicShape()
				.pushReaction(PushReaction.BLOCK)));

	public static final java.util.function.Supplier<BlockEntityType<com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity>>
		SIGNAL_GANTRY_BLOCK_ENTITY = BLOCK_ENTITIES.register("signal_gantry",
			() -> BlockEntityType.Builder.of(com.davzelenec.railwaysunlimited.gantry.GantryBlockEntity::new,
				SIGNAL_GANTRY.get()).build(null));

	public static final DeferredItem<com.davzelenec.railwaysunlimited.gantry.GantryItem> SIGNAL_GANTRY_ITEM =
		ITEMS.register("signal_gantry",
			() -> new com.davzelenec.railwaysunlimited.gantry.GantryItem(new Item.Properties().stacksTo(1)));

	/** The Create signal a light signal item is linked to, applied when it is placed. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<BlockPos>> LINKED_SIGNAL =
		COMPONENTS.registerComponentType("linked_signal", builder -> builder
			.persistent(BlockPos.CODEC)
			.networkSynchronized(BlockPos.STREAM_CODEC));

	/** Stations picked with a speaker item, applied when it is placed. */
	public static final DeferredHolder<DataComponentType<?>, DataComponentType<SpeakerSelection>> SPEAKER_SELECTION =
		COMPONENTS.registerComponentType("speaker_selection", builder -> builder
			.persistent(SpeakerSelection.CODEC)
			.networkSynchronized(SpeakerSelection.STREAM_CODEC));

	private RUBlocks() {}

	public static void register(IEventBus modBus) {
		SpeedSignPoint.init();
		BLOCKS.register(modBus);
		ITEMS.register(modBus);
		BLOCK_ENTITIES.register(modBus);
		COMPONENTS.register(modBus);
		modBus.addListener(RUBlocks::addToCreateTrackBlockEntity);
		modBus.addListener(RUBlocks::addToCreateTab);
		NeoForge.EVENT_BUS.addListener(SpeakerItem::stationClicksPickStations);
	}

	private static void addToCreateTab(BuildCreativeModeTabContentsEvent event) {
		if (event.getTabKey().equals(AllCreativeModeTabs.BASE_CREATIVE_TAB.getKey())) {
			event.accept(SPEAKER_ITEM.get());
			event.accept(SPEED_SIGN_ITEM.get());
			event.accept(LIGHT_SIGNAL_ITEM.get());
			event.accept(SIGNAL_GANTRY_ITEM.get());
		}
	}

	/** Anchors store their curves in Create's own track block entity, so Create's renderers and logic apply. */
	private static void addToCreateTrackBlockEntity(BlockEntityTypeAddBlocksEvent event) {
		event.modify(AllBlockEntityTypes.TRACK.get(), ANGLED_TRACK.get());
	}
}
