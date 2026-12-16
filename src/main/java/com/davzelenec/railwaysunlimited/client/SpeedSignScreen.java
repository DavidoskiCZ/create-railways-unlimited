package com.davzelenec.railwaysunlimited.client;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.davzelenec.railwaysunlimited.network.SpeedSignRulesPayload;
import com.davzelenec.railwaysunlimited.sign.SignRules;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlock;
import com.davzelenec.railwaysunlimited.sign.SpeedSignBlockEntity;

import org.jetbrains.annotations.Nullable;

import net.minecraft.ChatFormatting;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.CommonComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * The editor of a speed sign: rules "when [condition] → [action]" read from the top, the first that applies wins.
 * When none applies the sign says nothing to the train.
 */
public class SpeedSignScreen extends Screen {
	private static final int W = 370;
	/** Where the first rule starts below the title, leaving room for two lines of help. */
	private static final int FIRST_ROW = 46;
	private static final int ROW = 24;
	private static final int ACTION_X = 120;

	private final BlockPos pos;
	private final boolean editable;
	/** Lit (a box of light dots) or boards. */
	private boolean lit;
	private final List<Row> rows = new ArrayList<>();
	/** Rules copied with the Copy button, until the game is closed. */
	@Nullable
	private static SignRules clipboard;
	/** Rules were pasted and are not saved yet. */
	private boolean pasted;
	private int left;
	private int top;

	/** One rule being edited. */
	private static final class Row {
		SignRules.Condition condition;
		boolean limit;
		String speed;

		Row(SignRules.Condition condition, SignRules.Action action) {
			this.condition = condition;
			this.limit = action.limit();
			this.speed = String.valueOf(action.limit() ? action.speed() : 40);
		}

		SignRules.Action action() {
			if (!limit)
				return SignRules.Action.CANCEL;
			try {
				return SignRules.Action.limit(Integer.parseInt(speed));
			} catch (NumberFormatException e) {
				return SignRules.Action.limit(SignRules.MIN_SPEED);
			}
		}

		boolean speedValid() {
			if (!limit)
				return true;
			try {
				int value = Integer.parseInt(speed);
				return value >= SignRules.MIN_SPEED && value <= SignRules.MAX_SPEED;
			} catch (NumberFormatException e) {
				return false;
			}
		}
	}

	public static void open(BlockPos pos) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.level != null && mc.level.getBlockEntity(pos) instanceof SpeedSignBlockEntity sign)
			mc.setScreen(new SpeedSignScreen(pos, sign.getRules(), sign.isLit(), ClientSpeakers.canEdit()));
	}

	/** Right after a sign is put on a post: the player picks how tall it is by looking. */
	public static void pickHeight(BlockPos pos) {
		SignHeightPicker.start(pos);
	}

	private SpeedSignScreen(BlockPos pos, SignRules rules, boolean lit, boolean editable) {
		super(Component.translatable("block.railways_unlimited.speed_sign"));
		this.pos = pos;
		this.lit = lit;
		this.editable = editable;
		for (SignRules.Rule rule : rules.rules())
			rows.add(new Row(rule.condition(), rule.action()));
	}

	@Override
	protected void init() {
		left = width / 2 - W / 2;
		top = Math.max(8, height / 2 - (rows.size() * ROW + FIRST_ROW + 124) / 2);
		int y = top + FIRST_ROW;
		for (int i = 0; i < rows.size(); i++) {
			addRow(rows.get(i), i, y);
			y += ROW;
		}

		Button add = Button.builder(Component.translatable("railways_unlimited.speed_sign.add"), b -> {
				rows.add(new Row(rows.isEmpty() ? SignRules.Condition.ALWAYS : SignRules.Condition.RAIN,
					SignRules.Action.limit(40)));
				rebuildWidgets();
			})
			.bounds(left, y, 150, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speed_sign.add.tooltip",
				SignRules.MAX_RULES)))
			.build();
		add.active = editable && rows.size() < SignRules.MAX_RULES;
		addRenderableWidget(add);

		BlockState state = minecraft.level.getBlockState(pos);
		if (state.getBlock() instanceof SpeedSignBlock && !state.getValue(SpeedSignBlock.WALL))
			addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speed_sign.height",
					state.getValue(SpeedSignBlock.HEIGHT)), b -> {
					onClose();
					SignHeightPicker.start(pos);
				})
				.bounds(left + W - 150, y, 150, 20)
				.build());

		y += ROW;
		Button look = Button.builder(lookText(), b -> {
				lit = !lit;
				b.setMessage(lookText());
			})
			.bounds(left, y, 150, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speed_sign.look.tooltip")))
			.build();
		look.active = editable;
		addRenderableWidget(look);

		y += ROW + 28;
		addRenderableWidget(Button.builder(Component.translatable("railways_unlimited.speed_sign.copy"), b -> {
				clipboard = rules();
				pasted = false;
				rebuildWidgets();
			})
			.bounds(left, y, 70, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speed_sign.copy.tooltip")))
			.build());
		Button paste = Button.builder(Component.translatable("railways_unlimited.speed_sign.paste"), b -> paste())
			.bounds(left + 74, y, 70, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speed_sign.paste.tooltip")))
			.build();
		paste.active = editable && clipboard != null;
		addRenderableWidget(paste);
		if (editable) {
			addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> save())
				.bounds(left + W - 204, y, 100, 20).build());
			addRenderableWidget(Button.builder(CommonComponents.GUI_CANCEL, b -> onClose())
				.bounds(left + W - 100, y, 100, 20).build());
		} else
			addRenderableWidget(Button.builder(CommonComponents.GUI_DONE, b -> onClose())
				.bounds(left + W - 100, y, 100, 20).build());
	}

	private void addRow(Row row, int index, int y) {
		Button condition = Button.builder(conditionText(row.condition), b -> {
				SignRules.Condition[] all = SignRules.Condition.values();
				int step = hasShiftDown() ? all.length - 1 : 1;
				row.condition = all[(row.condition.ordinal() + step) % all.length];
				b.setMessage(conditionText(row.condition));
				b.setTooltip(conditionTooltip(row.condition));
			})
			.bounds(left + 32, y, 84, 20)
			.tooltip(conditionTooltip(row.condition))
			.build();
		condition.active = editable;
		addRenderableWidget(condition);
		addActionWidgets(row, y, left + ACTION_X);

		int x = left + W - 58;
		Button up = Button.builder(Component.literal("↑"), b -> move(index, -1)).bounds(x, y, 18, 20).build();
		up.active = editable && index > 0;
		addRenderableWidget(up);
		Button down = Button.builder(Component.literal("↓"), b -> move(index, 1)).bounds(x + 20, y, 18, 20).build();
		down.active = editable && index < rows.size() - 1;
		addRenderableWidget(down);
		Button remove = Button.builder(Component.literal("✕"), b -> {
				rows.remove(index);
				rebuildWidgets();
			})
			.bounds(x + 40, y, 18, 20)
			.tooltip(Tooltip.create(Component.translatable("railways_unlimited.speed_sign.remove")))
			.build();
		remove.active = editable;
		addRenderableWidget(remove);
	}

	/** "Limit to" / "Cancel all limits", and the speed while limiting. */
	private void addActionWidgets(Row row, int y, int x) {
		EditBox speed = new EditBox(font, x + 104, y, 36, 20, Component.translatable("railways_unlimited.speed_sign.speed"));
		speed.setMaxLength(3);
		speed.setFilter(text -> text.chars().allMatch(Character::isDigit));
		speed.setValue(row.speed);
		speed.setTooltip(Tooltip.create(Component.translatable("railways_unlimited.speed_sign.speed.tooltip",
			SignRules.MIN_SPEED, SignRules.MAX_SPEED)));
		speed.setResponder(text -> {
			row.speed = text;
			speed.setTextColor(row.speedValid() ? EditBox.DEFAULT_TEXT_COLOR : 0xFFFF0000);
		});
		speed.setTextColor(row.speedValid() ? EditBox.DEFAULT_TEXT_COLOR : 0xFFFF0000);
		speed.setEditable(editable);
		speed.visible = row.limit;

		Button action = Button.builder(actionText(row.limit), b -> {
				row.limit = !row.limit;
				b.setMessage(actionText(row.limit));
				speed.visible = row.limit;
			})
			.bounds(x, y, 100, 20)
			.build();
		action.active = editable;
		addRenderableWidget(action);
		addRenderableWidget(speed);
	}

	private void move(int index, int by) {
		int other = index + by;
		if (other < 0 || other >= rows.size())
			return;
		rows.set(index, rows.set(other, rows.get(index)));
		rebuildWidgets();
	}

	private static String key(SignRules.Condition condition) {
		return "railways_unlimited.speed_sign.condition." + condition.name().toLowerCase(Locale.ROOT);
	}

	private static Component conditionText(SignRules.Condition condition) {
		return Component.translatable(key(condition));
	}

	private static Tooltip conditionTooltip(SignRules.Condition condition) {
		return Tooltip.create(Component.translatable(key(condition) + ".tooltip").append("\n\n")
			.append(Component.translatable("railways_unlimited.speed_sign.condition.cycle")
				.withStyle(ChatFormatting.GRAY)));
	}

	private Component lookText() {
		return Component.translatable("railways_unlimited.speed_sign.look",
			Component.translatable(lit ? "railways_unlimited.speed_sign.look.lit"
				: "railways_unlimited.speed_sign.look.boards"));
	}

	private static Component actionText(boolean limit) {
		return Component.translatable(limit ? "railways_unlimited.speed_sign.limit"
			: "railways_unlimited.speed_sign.cancel");
	}

	private SignRules rules() {
		List<SignRules.Rule> list = new ArrayList<>();
		for (Row row : rows)
			list.add(new SignRules.Rule(row.condition, row.action()));
		return new SignRules(list);
	}

	/** Puts the copied rules in the editor; they are saved with Done like any other change. */
	private void paste() {
		if (clipboard == null)
			return;
		rows.clear();
		for (SignRules.Rule rule : clipboard.rules())
			rows.add(new Row(rule.condition(), rule.action()));
		pasted = true;
		rebuildWidgets();
	}

	private void save() {
		PacketDistributor.sendToServer(new SpeedSignRulesPayload(pos, rules(), lit));
		onClose();
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
		graphics.drawCenteredString(font, title, width / 2, top, 0xFFFFFF);
		drawWrapped(graphics, Component.translatable(editable ? "railways_unlimited.speed_sign.help"
			: "railways_unlimited.speed_sign.readonly"), top + 13, 0xAAAAAA);
		if (rows.isEmpty())
			graphics.drawCenteredString(font, Component.translatable("railways_unlimited.speed_sign.no_rules")
				.withStyle(ChatFormatting.ITALIC), width / 2, top + FIRST_ROW - 11, 0x888888);

		int y = top + FIRST_ROW;
		for (Row row : rows) {
			graphics.drawString(font, Component.translatable("railways_unlimited.speed_sign.when"), left, y + 6,
				0xFFFFFF);
			if (row.limit)
				graphics.drawString(font, "km/h", left + ACTION_X + 143, y + 6, 0xAAAAAA);
			y += ROW;
		}
		if (pasted)
			drawWrapped(graphics, Component.translatable("railways_unlimited.speed_sign.pasted"), y + 2 * ROW + 4,
				0x95CD41);
		else if (!rows.isEmpty())
			drawWrapped(graphics, Component.translatable("railways_unlimited.speed_sign.none_applies"), y + 2 * ROW + 4,
				0x888888);
	}

	/** Centred text broken into lines as wide as the rules, at most two. */
	private void drawWrapped(GuiGraphics graphics, Component text, int y, int color) {
		var lines = font.split(text, W);
		for (int i = 0; i < Math.min(2, lines.size()); i++)
			graphics.drawCenteredString(font, lines.get(i), width / 2, y + i * 10, color);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
