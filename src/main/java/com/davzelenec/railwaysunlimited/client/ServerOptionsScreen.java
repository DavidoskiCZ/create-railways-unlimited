package com.davzelenec.railwaysunlimited.client;

import java.util.ArrayList;
import java.util.List;

import com.davzelenec.railwaysunlimited.config.ServerOptions;
import com.davzelenec.railwaysunlimited.network.ServerOptionsPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ContainerObjectSelectionList;
import net.minecraft.client.gui.components.CycleButton;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.narration.NarratableEntry;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.common.ModConfigSpec;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The server's options of this mod for operators (the mod's config screen on a server, or
 * {@code /railways_unlimited options}), shown from the values the
 * server sent. "Save" sends only what was changed; the server checks it again and applies it at once.
 */
public class ServerOptionsScreen extends Screen {
	private static final int ROW = 24;
	private static final int LABEL_WIDTH = 180;
	private static final int FIELD_WIDTH = 110;
	private static final int INVALID = 0xFF6B6B;

	private final List<Option> options = new ArrayList<>();
	private Button save;

	/** Opens the screen; a static method, so that the server never loads screen classes. */
	public static void open() {
		Minecraft.getInstance().setScreen(new ServerOptionsScreen(null));
	}

	/** From the mod's config screen, going back to it when closed. */
	public static Screen create(Screen parent) {
		return new ServerOptionsScreen(parent);
	}

	private final Screen parent;

	private ServerOptionsScreen(Screen parent) {
		super(Component.translatable("railways_unlimited.server_options.title"));
		this.parent = parent;
	}

	@Override
	public void onClose() {
		minecraft.setScreen(parent);
	}

	/** One option: its widget and how to read the value typed or picked in it. */
	private record Option(ModConfigSpec.ConfigValue<?> value, AbstractWidget widget, String original,
		java.util.function.Supplier<String> current) {
		boolean valid() {
			return ServerOptions.parse(value, current.get()) != null;
		}

		boolean changed() {
			return !current.get().trim().equals(original);
		}
	}

	@Override
	protected void init() {
		options.clear();
		OptionList list = new OptionList();
		String section = null;
		for (ModConfigSpec.ConfigValue<?> value : ServerOptions.all()) {
			String group = value.getPath().get(0);
			if (!group.equals(section)) {
				section = group;
				list.add(new Header(Component.translatable("railways_unlimited.configuration." + group)));
			}
			list.add(new Row(option(value)));
		}
		addRenderableWidget(list);
		int buttons = 100;
		save = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.server_options.save"),
			b -> save()).bounds(width / 2 - buttons - 2, height - 28, buttons, 20).build());
		addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
			.bounds(width / 2 + 2, height - 28, buttons, 20).build());
		update();
	}

	@SuppressWarnings({"unchecked", "rawtypes"})
	private Option option(ModConfigSpec.ConfigValue<?> value) {
		Object start = value.get();
		String original = ServerOptions.text(start);
		Component tooltip = Component.translatable(value.getSpec().getTranslationKey() + ".tooltip");
		Option option;
		if (start instanceof Boolean on) {
			CycleButton<Boolean> button = CycleButton.onOffBuilder(on).displayOnlyValue()
				.create(0, 0, FIELD_WIDTH, 20, Component.empty(), (b, v) -> update());
			option = new Option(value, button, original, () -> String.valueOf(button.getValue()));
		} else if (start instanceof Enum<?> e) {
			Enum[] constants = e.getDeclaringClass().getEnumConstants();
			CycleButton<Enum> button = CycleButton.<Enum>builder(c -> Component.translatable(
					"railways_unlimited.server_options.value." + c.name().toLowerCase(java.util.Locale.ROOT)))
				.withValues(constants).withInitialValue(e).displayOnlyValue()
				.create(0, 0, FIELD_WIDTH, 20, Component.empty(), (b, v) -> update());
			option = new Option(value, button, original, () -> button.getValue().name());
		} else {
			EditBox box = new EditBox(font, 0, 0, FIELD_WIDTH, 20, Component.empty());
			box.setMaxLength(12);
			box.setFilter(s -> s.chars().allMatch(Character::isDigit));
			box.setValue(original);
			box.setResponder(s -> update());
			ModConfigSpec.Range<?> range = value.getSpec().getRange();
			if (range != null)
				tooltip = tooltip.copy().append("\n").append(Component.translatable(
					"railways_unlimited.server_options.range", range.getMin(), range.getMax()));
			option = new Option(value, box, original, box::getValue);
		}
		option.widget().setTooltip(Tooltip.create(tooltip));
		options.add(option);
		return option;
	}

	private void update() {
		boolean valid = true;
		boolean changed = false;
		for (Option option : options) {
			boolean ok = option.valid();
			valid &= ok;
			changed |= option.changed();
			if (option.widget() instanceof EditBox box)
				box.setTextColor(ok ? 0xE0E0E0 : INVALID);
		}
		if (save != null)
			save.active = valid && changed;
	}

	private void save() {
		CompoundTag changes = new CompoundTag();
		for (Option option : options)
			if (option.changed())
				changes.putString(ServerOptions.key(option.value()), option.current().get().trim());
		PacketDistributor.sendToServer(new ServerOptionsPayload(changes));
		onClose();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, 10, 0xFFFFFF);
		graphics.drawCenteredString(font, Component.translatable("railways_unlimited.server_options.hint"),
			width / 2, 22, 0xA0A0A0);
	}

	private abstract static class OptionEntry extends ContainerObjectSelectionList.Entry<OptionEntry> {}

	private final class Header extends OptionEntry {
		private final Component text;

		Header(Component text) {
			this.text = text;
		}

		@Override
		public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX,
			int mouseY, boolean hovered, float partialTick) {
			graphics.drawString(font, text.copy().withStyle(net.minecraft.ChatFormatting.YELLOW), left, top + 8,
				0xFFFFFF);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of();
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of();
		}
	}

	private final class Row extends OptionEntry {
		private final Option option;
		private final Component label;

		Row(Option option) {
			this.option = option;
			this.label = Component.translatable(option.value().getSpec().getTranslationKey());
		}

		@Override
		public void render(GuiGraphics graphics, int index, int top, int left, int width, int height, int mouseX,
			int mouseY, boolean hovered, float partialTick) {
			int color = option.changed() ? 0xFFFF80 : 0xFFFFFF;
			graphics.drawString(font, font.plainSubstrByWidth(label.getString(), LABEL_WIDTH - 4), left, top + 6,
				color);
			AbstractWidget widget = option.widget();
			widget.setPosition(left + LABEL_WIDTH, top);
			widget.render(graphics, mouseX, mouseY, partialTick);
		}

		@Override
		public List<? extends GuiEventListener> children() {
			return List.of(option.widget());
		}

		@Override
		public List<? extends NarratableEntry> narratables() {
			return List.of(option.widget());
		}
	}

	private final class OptionList extends ContainerObjectSelectionList<OptionEntry> {
		OptionList() {
			super(Minecraft.getInstance(), ServerOptionsScreen.this.width, ServerOptionsScreen.this.height - 72, 36,
				ROW);
		}

		void add(OptionEntry entry) {
			addEntry(entry);
		}

		@Override
		public int getRowWidth() {
			return LABEL_WIDTH + FIELD_WIDTH;
		}
	}
}
