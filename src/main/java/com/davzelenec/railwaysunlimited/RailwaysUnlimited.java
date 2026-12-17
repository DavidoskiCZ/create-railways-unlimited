package com.davzelenec.railwaysunlimited;

import org.slf4j.Logger;

import com.davzelenec.railwaysunlimited.compat.TrackGraphCleanup;
import com.davzelenec.railwaysunlimited.config.RUClientConfig;
import com.davzelenec.railwaysunlimited.config.RUServerConfig;
import com.davzelenec.railwaysunlimited.network.ConnectToLinePayload;
import com.davzelenec.railwaysunlimited.network.PlayerSettingsPayload;
import com.davzelenec.railwaysunlimited.network.EditorMessagePayload;
import com.davzelenec.railwaysunlimited.network.TracePayload;
import com.davzelenec.railwaysunlimited.network.FunctionsPayload;
import com.davzelenec.railwaysunlimited.network.FunctionEditPayload;
import com.davzelenec.railwaysunlimited.network.RulesEditPayload;
import com.davzelenec.railwaysunlimited.network.RulesStatePayload;
import com.davzelenec.railwaysunlimited.network.EditReplyPayload;
import com.davzelenec.railwaysunlimited.speaker.RulesEditing;
import com.davzelenec.railwaysunlimited.network.SoundChunkPayload;
import com.davzelenec.railwaysunlimited.network.SpeakerPastePayload;
import com.davzelenec.railwaysunlimited.network.SpeakerRulesPayload;
import com.davzelenec.railwaysunlimited.network.SpeakerSequencePayload;
import com.davzelenec.railwaysunlimited.speaker.SpeakerGroups;
import com.davzelenec.railwaysunlimited.speaker.rules.FunctionLibrary;
import com.davzelenec.railwaysunlimited.network.TrainSpeakerPayload;
import com.davzelenec.railwaysunlimited.speaker.train.SpeakerInteraction;
import com.davzelenec.railwaysunlimited.speaker.train.TrainSpeakers;
import com.davzelenec.railwaysunlimited.speaker.trigger.TrainDelays;
import com.davzelenec.railwaysunlimited.compat.RealClock;
import com.davzelenec.railwaysunlimited.network.RealClockPayload;
import com.davzelenec.railwaysunlimited.network.ServerConfigSyncPayload;
import com.davzelenec.railwaysunlimited.network.ServerOptionsPayload;
import com.davzelenec.railwaysunlimited.config.ServerOptions;
import net.neoforged.fml.event.config.ModConfigEvent;
import com.davzelenec.railwaysunlimited.speaker.trigger.StationTriggers;
import com.davzelenec.railwaysunlimited.speaker.trigger.TerminusInstruction;
import com.simibubi.create.api.behaviour.interaction.MovingInteractionBehaviour;
import com.davzelenec.railwaysunlimited.network.SoundIndexPayload;
import com.davzelenec.railwaysunlimited.network.SoundRequestPayload;
import com.davzelenec.railwaysunlimited.network.SoundVolumesPayload;
import com.davzelenec.railwaysunlimited.network.SpeakerSettingsPayload;
import com.davzelenec.railwaysunlimited.speaker.sound.ServerSoundLibrary;
import com.davzelenec.railwaysunlimited.speaker.sound.SoundTransfer;
import com.davzelenec.railwaysunlimited.network.StraightModePayload;
import com.davzelenec.railwaysunlimited.snap.SnapSettings;
import com.davzelenec.railwaysunlimited.snap.WorldSettings;
import com.mojang.logging.LogUtils;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.DirectionalPayloadHandler;

@Mod(RailwaysUnlimited.MOD_ID)
public class RailwaysUnlimited {
	public static final String MOD_ID = "railways_unlimited";
	public static final Logger LOGGER = LogUtils.getLogger();
	/**
	 * Version of the network messages between server and players. Players can only join a server with the same
	 * one (NeoForge tells them it does not match), so raise it whenever a message is added, removed or changes.
	 * <ul>
	 * <li>1: up to 0.2.0-beta.1.</li>
	 * <li>2: 0.2.0 (server options in game, sound volumes).</li>
	 * <li>3: parallel track (a new message, the gap in the player settings), speed signs, their limit on the speed
	 * gauge of a train driven by hand.</li>
	 * </ul>
	 */
	public static final String PROTOCOL = "3";

	public RailwaysUnlimited(IEventBus modBus, ModContainer container) {
		RUBlocks.register(modBus);
		container.registerConfig(ModConfig.Type.CLIENT, RUClientConfig.SPEC);
		container.registerConfig(ModConfig.Type.SERVER, RUServerConfig.SPEC);
		modBus.addListener(RegisterPayloadHandlersEvent.class, RailwaysUnlimited::registerPayloads);
		modBus.addListener(ModConfigEvent.Loading.class, event -> ServerOptions.loaded(event.getConfig()));
		modBus.addListener(ModConfigEvent.Reloading.class, event -> ServerOptions.loaded(event.getConfig()));
		modBus.addListener(FMLCommonSetupEvent.class, event -> event.enqueueWork(() -> {
			TerminusInstruction.register();
			MovingInteractionBehaviour.REGISTRY.register(RUBlocks.SPEAKER.get(), new SpeakerInteraction());
			com.davzelenec.railwaysunlimited.compat.Navigator.registerSpeedLimits();
		}));
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedInEvent.class, event -> {
			// settings live in the save: tell the joining player what they chose in this world
			if (event.getEntity() instanceof ServerPlayer player) {
				PacketDistributor.sendToPlayer(player,
					new PlayerSettingsPayload(WorldSettings.get(player.server).get(player.getUUID())));
				SoundTransfer.sendIndex(player);
				FunctionLibrary.get(player.server).sendTo(player);
				RealClock.sendTo(player);
			}
		});
		NeoForge.EVENT_BUS.addListener(PlayerEvent.PlayerLoggedOutEvent.class, event -> {
			SnapSettings.forget(event.getEntity());
			SoundTransfer.forget(event.getEntity().getUUID());
			com.davzelenec.railwaysunlimited.network.SpeakerRulesPayload.forget(event.getEntity().getUUID());
			RulesEditing.forget(event.getEntity().getUUID());
		});
		// speaker sounds: scan the shared folder when a world starts, send files a few chunks per tick
		NeoForge.EVENT_BUS.addListener(ServerStartingEvent.class, event -> {
			ServerSoundLibrary.scan();
			// before Navigator starts reading the time (on "server started"), not on the first tick
			RealClock.start(event.getServer());
		});
		NeoForge.EVENT_BUS.addListener(ServerStoppedEvent.class, event -> {
			RealClock.worldStopped();
			com.davzelenec.railwaysunlimited.compat.TrackMapTrains.clear();
			com.davzelenec.railwaysunlimited.compat.TrackMapSigns.clear();
			SpeakerGroups.clearLoaded();
			TrainSpeakers.clear();
			com.davzelenec.railwaysunlimited.sign.SpeedSigns.clear();
			RulesEditing.clear();
			com.davzelenec.railwaysunlimited.speaker.trigger.TrainInfo.forgetEstimates();
		});
		NeoForge.EVENT_BUS.addListener(ServerTickEvent.Post.class, event -> {
			SoundTransfer.tick(event.getServer());
			RealClock.tick(event.getServer());
			if (event.getServer().getTickCount() % 20 == 0)
				com.davzelenec.railwaysunlimited.compat.TrackMapTrains.tick(event.getServer());
			if (event.getServer().getTickCount() % 10 == 0)
				com.davzelenec.railwaysunlimited.compat.TrackMapSigns.tick(event.getServer());
			if (event.getServer().overworld().getGameTime() % StationTriggers.INTERVAL == 0)
				TrainDelays.get(event.getServer()).tick(event.getServer());
			TrainSpeakers.tick(event.getServer());
			if (event.getServer().getTickCount() % 600 == 0) {
				var limits = com.davzelenec.railwaysunlimited.sign.TrainSpeedLimits.get();
				if (limits != null)
					limits.cleanUp();
				com.davzelenec.railwaysunlimited.sign.SpeedSigns.cleanUp();
			}
		});
		NeoForge.EVENT_BUS.addListener(RegisterCommandsEvent.class, event -> RUCommands.register(event.getDispatcher()));
		NeoForge.EVENT_BUS.addListener(PlayerTickEvent.Post.class, event -> {
			// debug setting: keep the track graph around this player free of nodes without track
			if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 0)
				return;
			if (!WorldSettings.get(player.server).get(player.getUUID()).clearGhosts())
				return;
			int removed = TrackGraphCleanup.clearGhostsAround(player.level(), player.position(), 32);
			if (removed > 0)
				LOGGER.info("Removed {} track graph nodes without track near {}", removed, player.getScoreboardName());
		});
	}

	private static void registerPayloads(RegisterPayloadHandlersEvent event) {
		event.registrar(PROTOCOL)
			.playBidirectional(PlayerSettingsPayload.TYPE, PlayerSettingsPayload.STREAM_CODEC,
				new DirectionalPayloadHandler<>(PlayerSettingsPayload::handleOnClient,
					PlayerSettingsPayload::handleOnServer))
			.playToServer(StraightModePayload.TYPE, StraightModePayload.STREAM_CODEC, StraightModePayload::handle)
			.playToServer(ConnectToLinePayload.TYPE, ConnectToLinePayload.STREAM_CODEC, ConnectToLinePayload::handle)
			.playToServer(com.davzelenec.railwaysunlimited.network.ParallelTrackPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.ParallelTrackPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.ParallelTrackPayload::handle)
			.playToServer(com.davzelenec.railwaysunlimited.network.SpeedSignRulesPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.SpeedSignRulesPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.SpeedSignRulesPayload::handle)
			.playToServer(com.davzelenec.railwaysunlimited.network.SpeedSignHeightPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.SpeedSignHeightPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.SpeedSignHeightPayload::handle)
			.playToServer(com.davzelenec.railwaysunlimited.network.AlignTrackTargetPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.AlignTrackTargetPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.AlignTrackTargetPayload::handle)
			.playToClient(com.davzelenec.railwaysunlimited.network.SpeedSignPickHeightPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.SpeedSignPickHeightPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.SpeedSignPickHeightPayload::handleOnClient)
			.playToClient(com.davzelenec.railwaysunlimited.network.SpeedLimitHudPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.SpeedLimitHudPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.SpeedLimitHudPayload::handleOnClient)
			.playToServer(com.davzelenec.railwaysunlimited.network.GantryBuildPayload.TYPE,
				com.davzelenec.railwaysunlimited.network.GantryBuildPayload.STREAM_CODEC,
				com.davzelenec.railwaysunlimited.network.GantryBuildPayload::handle)
			.playToServer(SpeakerSettingsPayload.TYPE, SpeakerSettingsPayload.STREAM_CODEC,
				SpeakerSettingsPayload::handle)
			.playToClient(SoundIndexPayload.TYPE, SoundIndexPayload.STREAM_CODEC, SoundIndexPayload::handleOnClient)
			.playToServer(SoundRequestPayload.TYPE, SoundRequestPayload.STREAM_CODEC, SoundRequestPayload::handle)
			.playToServer(SoundVolumesPayload.TYPE, SoundVolumesPayload.STREAM_CODEC, SoundVolumesPayload::handle)
			.playToClient(SoundChunkPayload.TYPE, SoundChunkPayload.STREAM_CODEC, SoundChunkPayload::handleOnClient)
			.playToClient(FunctionsPayload.TYPE, FunctionsPayload.STREAM_CODEC, FunctionsPayload::handleOnClient)
			.playToServer(FunctionEditPayload.TYPE, FunctionEditPayload.STREAM_CODEC, FunctionEditPayload::handle)
			.playToServer(RulesEditPayload.TYPE, RulesEditPayload.STREAM_CODEC, RulesEditPayload::handle)
			.playToClient(RulesStatePayload.TYPE, RulesStatePayload.STREAM_CODEC, RulesStatePayload::handleOnClient)
			.playToClient(EditReplyPayload.TYPE, EditReplyPayload.STREAM_CODEC, EditReplyPayload::handleOnClient)
			.playToClient(RealClockPayload.TYPE, RealClockPayload.STREAM_CODEC, RealClockPayload::handleOnClient)
			.playToClient(EditorMessagePayload.TYPE, EditorMessagePayload.STREAM_CODEC,
				EditorMessagePayload::handleOnClient)
			.playToClient(TracePayload.TYPE, TracePayload.STREAM_CODEC, TracePayload::handleOnClient)
			.playToServer(SpeakerPastePayload.TYPE, SpeakerPastePayload.STREAM_CODEC, SpeakerPastePayload::handle)
			.playToServer(SpeakerRulesPayload.TYPE, SpeakerRulesPayload.STREAM_CODEC, SpeakerRulesPayload::handle)
			.playToClient(SpeakerSequencePayload.TYPE, SpeakerSequencePayload.STREAM_CODEC,
				SpeakerSequencePayload::handleOnClient)
			.playToClient(TrainSpeakerPayload.TYPE, TrainSpeakerPayload.STREAM_CODEC,
				TrainSpeakerPayload::handleOnClient)
			.playBidirectional(ServerOptionsPayload.TYPE, ServerOptionsPayload.STREAM_CODEC,
				new DirectionalPayloadHandler<>(ServerOptionsPayload::handleOnClient,
					ServerOptionsPayload::handleOnServer))
			.playToClient(ServerConfigSyncPayload.TYPE, ServerConfigSyncPayload.STREAM_CODEC,
				ServerConfigSyncPayload::handleOnClient);
	}

	public static ResourceLocation asResource(String path) {
		return ResourceLocation.fromNamespaceAndPath(MOD_ID, path);
	}
}
