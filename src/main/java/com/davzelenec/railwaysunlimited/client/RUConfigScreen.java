package com.davzelenec.railwaysunlimited.client;

import java.util.Locale;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.gui.screens.options.OptionsSubScreen;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.StringWidget;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.config.ModConfigs;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.common.ModConfigSpec;

/**
 * The mod's config screen: like NeoForge's (which cannot be extended), except that the server settings of a server
 * the player is connected to, or of a world open to LAN, which NeoForge's screen cannot edit, open
 * {@link ServerOptionsScreen} for operators.
 */
public class RUConfigScreen extends OptionsSubScreen {
	private static final String LANG_PREFIX = "neoforge.configuration.uitext.";
	private static final int BIG_BUTTON_WIDTH = ConfigurationScreen.BIG_BUTTON_WIDTH;

	private final ModContainer mod;

	public RUConfigScreen(ModContainer mod, Screen parent) {
		super(parent, Minecraft.getInstance().options,
			Component.translatable(mod.getModId() + ".configuration.title"));
		this.mod = mod;
	}

	/** The name of a config file's section, as NeoForge's screen names it. */
	private Component translatableConfig(ModConfig modConfig, String suffix, String fallback) {
		String file = modConfig.getFileName().replaceAll("[^a-zA-Z0-9]+", ".").replaceFirst("^\\.", "")
			.replaceFirst("\\.$", "").toLowerCase(Locale.ENGLISH);
		String key = mod.getModId() + ".configuration.section." + file + suffix;
		return Component.translatable(I18n.exists(key) ? key : fallback, mod.getModInfo().getDisplayName());
	}

	@Override
	protected void addOptions() {
		for (ModConfig.Type type : ModConfig.Type.values()) {
			boolean headerAdded = false;
			for (ModConfig modConfig : ModConfigs.getConfigSet(type)) {
				if (!modConfig.getModId().equals(mod.getModId()))
					continue;
				if (!headerAdded) {
					list.addSmall(new StringWidget(BIG_BUTTON_WIDTH, Button.DEFAULT_HEIGHT,
						Component.translatable(LANG_PREFIX + type.name().toLowerCase(Locale.ENGLISH))
							.withStyle(ChatFormatting.UNDERLINE), font).alignLeft(), null);
					headerAdded = true;
				}
				list.addSmall(sectionButton(type, modConfig), null);
			}
		}
	}

	private Button sectionButton(ModConfig.Type type, ModConfig modConfig) {
		Component name = Component.translatable(LANG_PREFIX + "section", translatableConfig(modConfig, "",
			LANG_PREFIX + "type." + type.name().toLowerCase(Locale.ROOT)));
		Component title = translatableConfig(modConfig, ".title",
			LANG_PREFIX + "title." + type.name().toLowerCase(Locale.ROOT));
		boolean remote = type == ModConfig.Type.SERVER && (minecraft.getCurrentServer() != null
			&& !minecraft.isSingleplayer()
			|| minecraft.hasSingleplayerServer() && minecraft.getSingleplayerServer().isPublished());
		Button button = Button.builder(name, b -> minecraft.setScreen(remote
			? ServerOptionsScreen.create(this)
			: new ConfigurationScreen.ConfigurationSectionScreen(this, type, modConfig, title)))
			.width(BIG_BUTTON_WIDTH).build();
		MutableComponent tooltip = Component.empty();
		if (!((ModConfigSpec) modConfig.getSpec()).isLoaded()) {
			tooltip.append(Component.translatable(LANG_PREFIX + "notloaded")).append("\n\n");
			button.active = false;
		} else if (remote && (minecraft.player == null || !minecraft.player.hasPermissions(2))) {
			tooltip.append(Component.translatable("railways_unlimited.server_options.no_permission"))
				.append("\n\n");
			button.active = false;
		}
		tooltip.append(Component.translatable(LANG_PREFIX + "filenametooltip", modConfig.getFileName())
			.withStyle(ChatFormatting.GRAY));
		button.setTooltip(Tooltip.create(tooltip));
		return button;
	}
}
