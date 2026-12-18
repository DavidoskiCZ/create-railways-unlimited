package com.davzelenec.railwaysunlimited.client;

import org.lwjgl.glfw.GLFW;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.davzelenec.railwaysunlimited.client.sound.ClientSoundCache;
import com.davzelenec.railwaysunlimited.client.rules.ClientFunctions;
import com.davzelenec.railwaysunlimited.client.rules.EditorMessages;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerPlayback;
import com.davzelenec.railwaysunlimited.client.sound.SpeakerSequencer;
import com.simibubi.create.foundation.item.ItemDescription;
import com.simibubi.create.foundation.item.TooltipModifier;
import net.createmod.catnip.lang.FontHelper;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import com.davzelenec.railwaysunlimited.network.StraightModePayload;
import com.davzelenec.railwaysunlimited.snap.SnapSettings;
import net.neoforged.neoforge.network.PacketDistributor;
import com.mojang.blaze3d.platform.InputConstants;
import com.simibubi.create.AllTags;
import com.simibubi.create.content.equipment.goggles.GogglesItem;

import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.common.NeoForge;

@Mod(value = RailwaysUnlimited.MOD_ID, dist = Dist.CLIENT)
public class RailwaysUnlimitedClient {
	public static final KeyMapping SNAP_MENU = new KeyMapping("key.railways_unlimited.snap_menu",
		InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_G, "key.categories.railways_unlimited");

	/** Counts only with track in the main hand, so the align key may share Left Alt. */
	private static final net.neoforged.neoforge.client.settings.IKeyConflictContext HOLDING_TRACK =
		new net.neoforged.neoforge.client.settings.IKeyConflictContext() {
			@Override
			public boolean isActive() {
				Minecraft mc = Minecraft.getInstance();
				return mc.player != null && net.neoforged.neoforge.client.settings.KeyConflictContext.IN_GAME.isActive()
					&& com.simibubi.create.AllTags.AllBlockTags.TRACKS.matches(mc.player.getMainHandItem());
			}

			@Override
			public boolean conflicts(net.neoforged.neoforge.client.settings.IKeyConflictContext other) {
				// also with IN_GAME: a context that does not conflict with it is switched off by NeoForge while any
				// modifier key (Alt, Shift, Control) is held, so a binding on Left Alt itself would never count
				return other == this || other == net.neoforged.neoforge.client.settings.KeyConflictContext.IN_GAME;
			}
		};

	public static final KeyMapping STRAIGHT_TRACK = new KeyMapping("key.railways_unlimited.straight_track",
		HOLDING_TRACK, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.railways_unlimited");

	/** Held while clicking track with a speed sign or signal: line it up with the track alongside. */
	public static final KeyMapping ALIGN_TARGET = new KeyMapping("key.railways_unlimited.align_target",
		AlignClient.CONTEXT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_LEFT_ALT, "key.categories.railways_unlimited");

	/** Held while placing: end at the start's height. GLFW names keys by their US position; on a Czech (QWERTZ)
	 * keyboard this is the key labelled Y, right above Alt. */
	public static final KeyMapping KEEP_HEIGHT = new KeyMapping("key.railways_unlimited.keep_height",
		InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_Z, "key.categories.railways_unlimited");
	/** Held while placing: continue at the start's grade. */
	public static final KeyMapping KEEP_GRADE = new KeyMapping("key.railways_unlimited.keep_grade",
		InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_X, "key.categories.railways_unlimited");

	/** Held while aiming at track with track in hand: lay a parallel track. Counts only then (see its context). */
	public static final KeyMapping PARALLEL_TRACK = new KeyMapping("key.railways_unlimited.parallel_track",
		ParallelTrackClient.CONTEXT, InputConstants.Type.KEYSYM, GLFW.GLFW_KEY_B, "key.categories.railways_unlimited");

	private static boolean straightHeld = false;
	private static boolean keepHeightHeld = false;
	private static boolean keepGradeHeld = false;

	public RailwaysUnlimitedClient(IEventBus modBus, ModContainer container) {
		container.registerExtensionPoint(IConfigScreenFactory.class, RUConfigScreen::new);
		// Create-style item description (hold Shift), read from the *.tooltip.* lang keys
		modBus.addListener(FMLClientSetupEvent.class, event -> net.createmod.ponder.foundation.PonderIndex.addPlugin(
			new com.davzelenec.railwaysunlimited.client.ponder.RUPonderPlugin()));
		modBus.addListener(FMLClientSetupEvent.class, event -> TooltipModifier.REGISTRY.register(
			RUBlocks.SPEAKER_ITEM.get(),
			new ItemDescription.Modifier(RUBlocks.SPEAKER_ITEM.get(), FontHelper.Palette.STANDARD_CREATE)));

		modBus.addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class,
			event -> event.registerBlockEntityRenderer(com.davzelenec.railwaysunlimited.RUBlocks.SPEED_SIGN_BLOCK_ENTITY.get(),
				SpeedSignRenderer::new));
		modBus.addListener(net.neoforged.neoforge.client.event.EntityRenderersEvent.RegisterRenderers.class,
			event -> {
				event.registerBlockEntityRenderer(RUBlocks.LIGHT_SIGNAL_BLOCK_ENTITY.get(), LightSignalRenderer::new);
				event.registerBlockEntityRenderer(RUBlocks.SIGNAL_GANTRY_BLOCK_ENTITY.get(), GantryRenderer::new);
			});
		modBus.addListener(RegisterKeyMappingsEvent.class, event -> {
			event.register(SNAP_MENU);
			event.register(STRAIGHT_TRACK);
			event.register(ALIGN_TARGET);
			event.register(KEEP_HEIGHT);
			event.register(KEEP_GRADE);
			event.register(PARALLEL_TRACK);
		});
		modBus.addListener(RegisterGuiLayersEvent.class, event -> {
			event.registerAbove(VanillaGuiLayers.HOTBAR, RailwaysUnlimited.asResource("placement_angle"),
				AngleOverlay.LAYER);
			event.registerAbove(VanillaGuiLayers.HOTBAR, RailwaysUnlimited.asResource("signal_gantry"),
				GantryHud.LAYER);
			event.registerAbove(VanillaGuiLayers.HOTBAR, RailwaysUnlimited.asResource("turn_hint"),
				TurnHintOverlay.LAYER);
			// over Create's train speed gauge
			event.registerAbove(net.minecraft.resources.ResourceLocation.fromNamespaceAndPath("create", "train_hud"),
				RailwaysUnlimited.asResource("speed_limit_gauge"), SpeedLimitHud.LAYER);
		});
		NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
			net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, SignHeightPicker::click);
		NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
			net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, AlignClient::click);
		NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
			net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, GantryClient::click);
		NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
			net.neoforged.neoforge.client.event.InputEvent.MouseScrollingEvent.class, GantryClient::scroll);
		NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
			net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, AnchorClicks::syncLook);
		NeoForge.EVENT_BUS.addListener(net.neoforged.bus.api.EventPriority.HIGHEST, false,
			net.neoforged.neoforge.client.event.InputEvent.InteractionKeyMappingTriggered.class, CurvePick::click);
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Pre.class, event -> CurvePick.tick());
		NeoForge.EVENT_BUS.addListener(ClientTickEvent.Post.class, event -> onClientTick());
		NeoForge.EVENT_BUS.addListener(SpeakerOutlines::render);
		NeoForge.EVENT_BUS.addListener(SpeakerRanges::render);
		// per-save settings: forget the last world's values; the server sends this world's on join
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingIn.class, event -> SpeakerSequencer.joined());
		NeoForge.EVENT_BUS.addListener(ClientPlayerNetworkEvent.LoggingOut.class, event -> {
			ClientSnap.reset();
			SpeakerPlayback.stopPreview();
			SpeakerSequencer.reset();
			ClientSoundCache.reset();
			ClientFunctions.reset();
			com.davzelenec.railwaysunlimited.client.rules.EditRequests.reset();
			com.davzelenec.railwaysunlimited.compat.RealClock.leaveServer();
			EditorMessages.reset();
			straightHeld = false;
			keepHeightHeld = false;
			keepGradeHeld = false;
		});
	}

	private static void onClientTick() {
		Minecraft mc = Minecraft.getInstance();
		LocalPlayer player = mc.player;
		JointDebugView.tick();
		SignHeightPicker.tick();
		AlignClient.tick();
		GantryClient.tick();
		SignalLinkOutlines.tick();
		SpeakerOutlines.tick();
		SpeakerRanges.tick();
		SpeakerSequencer.tick();

		// the server needs to know the placement keys (straight, keep height, keep grade) when it handles the click
		boolean straight = player != null && mc.screen == null && STRAIGHT_TRACK.isDown();
		boolean inGame = player != null && mc.screen == null;
		// keep height and keep grade exclude each other: the one held first stays on while both are down
		boolean heightDown = inGame && KEEP_HEIGHT.isDown();
		boolean gradeDown = inGame && KEEP_GRADE.isDown();
		boolean keepHeight = heightDown && !(gradeDown && keepGradeHeld);
		boolean keepGrade = gradeDown && !keepHeight;
		if (straight != straightHeld || keepHeight != keepHeightHeld || keepGrade != keepGradeHeld) {
			straightHeld = straight;
			keepHeightHeld = keepHeight;
			keepGradeHeld = keepGrade;
			SnapSettings.setClientStraight(straight);
			SnapSettings.setClientKeys(keepHeight, keepGrade);
			if (mc.getConnection() != null)
				PacketDistributor.sendToServer(new StraightModePayload(straight, keepHeight, keepGrade));
		}

		while (SNAP_MENU.consumeClick()) {
			if (player == null || mc.screen != null)
				continue;
			boolean holdingTrack = AllTags.AllBlockTags.TRACKS.matches(player.getMainHandItem())
				|| AllTags.AllBlockTags.TRACKS.matches(player.getOffhandItem());
			if (!holdingTrack)
				continue;
			if (!GogglesItem.isWearingGoggles(player)) {
				player.displayClientMessage(Component.translatable("railways_unlimited.message.need_goggles")
					.withStyle(ChatFormatting.GOLD), true);
				continue;
			}
			mc.setScreen(new SnapScreen());
		}
	}
}
