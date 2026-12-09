package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.davzelenec.railwaysunlimited.speaker.rules.Jingles;
import com.davzelenec.railwaysunlimited.speaker.rules.Trigger;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.ObjectSelectionList;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

/**
 * Where a shared function is called, as the server found it: speaker groups and trains with the announcement or
 * jingle, and other functions. "Copy" puts the list on the clipboard, to go through the places one by one.
 */
class UsagesScreen extends EditorScreen {
	private final String functionName;
	private final Component subtitle;
	private final List<Component> lines = new ArrayList<>();

	UsagesScreen(Screen parent, String functionName, ListTag usages) {
		super(Component.translatable("railways_unlimited.rules.usages.title"), parent);
		this.functionName = functionName;
		this.subtitle = Component.literal("ƒ " + functionName);
		for (int i = 0; i < usages.size(); i++)
			lines.add(line(usages.getCompound(i)));
	}

	/**
	 * Asks the server where function {@code id} is called; with {@code from} at least 0 only calls handing a value
	 * to the parameter at that place or a later one.
	 */
	static void request(long id, int from, Consumer<ListTag> onUsages) {
		CompoundTag op = EditRequests.op("usages");
		op.putLong("Id", id);
		op.putInt("From", from);
		EditRequests.function(op, reply -> onUsages.accept(reply.current().getList("Usages", Tag.TAG_COMPOUND)));
	}

	/** How many calls the usages hold in total. */
	static int calls(ListTag usages) {
		int count = 0;
		for (int i = 0; i < usages.size(); i++)
			count += usages.getCompound(i).getInt("Count");
		return count;
	}

	static Component line(CompoundTag usage) {
		String kind = usage.getString("Kind");
		MutableComponent text = Component.translatable("railways_unlimited.rules.usages." + kind,
			usage.getString("Where"));
		if (usage.contains("Pos")) {
			BlockPos pos = BlockPos.of(usage.getLong("Pos"));
			text.append(" (" + usage.getString("Dim") + " " + pos.getX() + " " + pos.getY() + " " + pos.getZ() + ")");
		}
		if (usage.contains("Jingle")) {
			try {
				Jingles.Part part = Jingles.Part.valueOf(usage.getString("Jingle"));
				text.append(" – ").append(Component.translatable(part.translationKey()));
			} catch (IllegalArgumentException ignored) {
				// a part this version does not know
			}
		} else if (usage.contains("Rule"))
			text.append(" – ").append(Component.translatable("railways_unlimited.rules.usages.rule",
				usage.getInt("Rule") + 1, RuleText.trigger(Trigger.read(usage.getCompound("Trigger")))));
		return text.append(Component.translatable("railways_unlimited.rules.usages.count", usage.getInt("Count")));
	}

	@Override
	protected void init() {
		super.init();
		addRenderableWidget(new UsageList(minecraft, W, height - 60 - (top + 40), top + 40));
		addRenderableWidget(Button.builder(back(), b -> onClose()).bounds(width / 2 - 183, height - 30, 120, 20)
			.build());
		Button copy = addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.rules.usages.copy"),
			b -> {
				StringBuilder sb = new StringBuilder(subtitle.getString()).append('\n');
				for (Component line : lines)
					sb.append(line.getString()).append('\n');
				minecraft.keyboardHandler.setClipboard(sb.toString());
				EditorMessages.show(Component.translatable("railways_unlimited.rules.usages.copied"), false);
			}).bounds(width / 2 - 60, height - 30, 120, 20).build());
		copy.active = !lines.isEmpty();
		Button write = addRenderableWidget(Button.builder(
			Component.translatable("railways_unlimited.rules.usages.write_clipboard"), b -> writeClipboard())
			.bounds(width / 2 + 63, height - 30, 120, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.rules.usages.write_clipboard_help")))
			.build());
		write.active = !lines.isEmpty();
	}

	/** Has the server write the list into an empty Create clipboard in the inventory, named after the function. */
	private void writeClipboard() {
		CompoundTag op = EditRequests.op("usages_clipboard");
		op.putString("Title", Component.translatable("railways_unlimited.rules.usages.clipboard_title", functionName)
			.getString());
		ListTag list = new ListTag();
		for (Component line : lines)
			list.add(StringTag.valueOf(line.getString()));
		op.put("Lines", list);
		EditRequests.function(op, null);
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, subtitle, width / 2, top + 14, 0xAAAAAA);
		graphics.drawCenteredString(font, Component.translatable("railways_unlimited.rules.usages.help"), width / 2,
			top + 26, 0x777777);
		if (lines.isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.rules.usages.none"),
				width / 2, top + 60, 0x888888);
	}

	private final class UsageList extends ObjectSelectionList<UsageList.Row> {
		UsageList(Minecraft mc, int width, int height, int y) {
			super(mc, width, height, y, 12);
			setX(left);
			for (Component line : lines)
				addEntry(new Row(line));
		}

		@Override
		public int getRowWidth() {
			return width - 12;
		}

		@Override
		protected int getScrollbarPosition() {
			return getX() + width - 6;
		}

		final class Row extends ObjectSelectionList.Entry<Row> {
			private final Component line;

			Row(Component line) {
				this.line = line;
			}

			@Override
			public void render(GuiGraphics graphics, int i, int y, int x, int rowWidth, int rowHeight, int mouseX,
				int mouseY, boolean hovered, float partialTick) {
				graphics.drawString(font, font.plainSubstrByWidth(line.getString(), rowWidth - 6), x + 3, y + 1,
					0xFFFFFF);
				if (hovered && font.width(line) > rowWidth - 6)
					setTooltipForNextRenderPass(line);
			}

			@Override
			public boolean mouseClicked(double mouseX, double mouseY, int button) {
				setSelected(this);
				return true;
			}

			@Override
			public Component getNarration() {
				return line;
			}
		}
	}
}
