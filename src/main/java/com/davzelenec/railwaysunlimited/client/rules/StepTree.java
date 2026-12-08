package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.RulesLimits;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.network.chat.Component;

/**
 * Steps shown as code: one row per step, blocks with their "else if", "else" and "end" rows and their steps
 * indented. A row points into the step lists, so changes go straight to them.
 */
final class StepTree {
	enum Kind {
		/** A step; for a block its first line. */
		STEP,
		/** "else if" of branch {@code branch} (from 1) of the "if" at {@code list[index]}. */
		ELSE_IF,
		/** "else" of the "if" at {@code list[index]}. */
		ELSE,
		/** "end" of the block at {@code list[index]}. */
		END,
		/** An empty block: {@code list} is its (empty) step list. */
		EMPTY
	}

	record Line(int depth, Component text, int color) {}

	static final class Row {
		final Kind kind;
		final int depth;
		final List<Step> list;
		final int index;
		final int branch;

		Row(Kind kind, int depth, List<Step> list, int index, int branch) {
			this.kind = kind;
			this.depth = depth;
			this.list = list;
			this.index = index;
			this.branch = branch;
		}

		/** The step of a STEP row, or the block of the other rows (none for EMPTY). */
		@Nullable
		Step step() {
			return kind == Kind.EMPTY ? null : list.get(index);
		}

		/** Same place in the same list (lists compared by identity). */
		boolean same(Row o) {
			return kind == o.kind && list == o.list && index == o.index && branch == o.branch;
		}

		Component text() {
			return switch (kind) {
				case STEP -> RuleText.step(list.get(index));
				case ELSE_IF -> RuleText.elseIf(((Step.If) list.get(index)).branches.get(branch));
				case ELSE -> Component.translatable("railways_unlimited.rules.code.else");
				case END -> Component.translatable("railways_unlimited.rules.code.end");
				case EMPTY -> Component.translatable("railways_unlimited.rules.code.empty");
			};
		}

		int color() {
			return switch (kind) {
				case STEP -> RuleText.color(list.get(index));
				case ELSE_IF, ELSE, END -> RuleText.FLOW;
				case EMPTY -> RuleText.MUTED;
			};
		}
	}

	/** Where a new step goes. */
	record Place(List<Step> list, int index, int depth) {}

	private StepTree() {}

	static List<Row> flatten(List<Step> steps) {
		List<Row> rows = new ArrayList<>();
		flatten(steps, 0, rows);
		return rows;
	}

	private static void flatten(List<Step> steps, int depth, List<Row> rows) {
		for (int i = 0; i < steps.size(); i++) {
			Step step = steps.get(i);
			rows.add(new Row(Kind.STEP, depth, steps, i, 0));
			if (step instanceof Step.If s) {
				for (int b = 0; b < s.branches.size(); b++) {
					if (b > 0)
						rows.add(new Row(Kind.ELSE_IF, depth, steps, i, b));
					body(s.branches.get(b).steps, depth + 1, rows);
				}
				if (s.hasElse) {
					rows.add(new Row(Kind.ELSE, depth, steps, i, 0));
					body(s.otherwise, depth + 1, rows);
				}
				rows.add(new Row(Kind.END, depth, steps, i, 0));
			} else if (!step.bodies().isEmpty()) {
				for (List<Step> body : step.bodies())
					body(body, depth + 1, rows);
				rows.add(new Row(Kind.END, depth, steps, i, 0));
			}
		}
	}

	private static void body(List<Step> body, int depth, List<Row> rows) {
		if (body.isEmpty())
			rows.add(new Row(Kind.EMPTY, depth, body, 0, 0));
		else
			flatten(body, depth, rows);
	}

	/**
	 * Where "add" puts a step: into a block when its first line (or "else if", "else", the empty row) is selected,
	 * after the step or block otherwise, at the end without a selection.
	 */
	static Place insertPlace(List<Step> root, @Nullable Row row) {
		if (row == null)
			return new Place(root, root.size(), 0);
		return switch (row.kind) {
			case STEP -> {
				Step step = row.list.get(row.index);
				yield step.bodies().isEmpty() ? new Place(row.list, row.index + 1, row.depth)
					: new Place(step.bodies().getFirst(), 0, row.depth + 1);
			}
			case ELSE_IF -> new Place(((Step.If) row.list.get(row.index)).branches.get(row.branch).steps, 0,
				row.depth + 1);
			case ELSE -> new Place(((Step.If) row.list.get(row.index)).otherwise, 0, row.depth + 1);
			case END -> new Place(row.list, row.index + 1, row.depth);
			case EMPTY -> new Place(row.list, 0, row.depth);
		};
	}

	/** Levels of blocks a step brings: 0 for a simple step, 1 for a block of simple steps... */
	static int height(Step step) {
		int h = 0;
		for (List<Step> body : step.bodies())
			for (Step s : body)
				h = Math.max(h, height(s));
		return step.bodies().isEmpty() ? 0 : h + 1;
	}

	/** Whether the step may go into a list at {@code depth} (nesting and length limits). */
	static boolean fits(Step step, List<Step> list, int depth) {
		return list.size() < RulesLimits.MAX_STEPS && depth + height(step) <= RulesLimits.MAX_DEPTH;
	}

	/** The block whose body {@code body} is, as its list and index there, with the body's position. */
	private record Owner(List<Step> list, int index, int depth, int body) {}

	@Nullable
	private static Owner owner(List<Step> steps, List<Step> body, int depth) {
		for (int i = 0; i < steps.size(); i++) {
			List<List<Step>> bodies = steps.get(i).bodies();
			for (int b = 0; b < bodies.size(); b++) {
				if (bodies.get(b) == body)
					return new Owner(steps, i, depth, b);
				Owner inner = owner(bodies.get(b), body, depth + 1);
				if (inner != null)
					return inner;
			}
		}
		return null;
	}

	/**
	 * Moves the step of a STEP row one place up or down. A neighbouring block takes it in (at its end going up, at
	 * its start going down); at the edge of a block it goes to the next branch or out of the block.
	 *
	 * @return the step's new place (list and index), or null when it cannot move
	 */
	@Nullable
	static Place move(List<Step> root, Row row, int delta) {
		if (row.kind != Kind.STEP)
			return null;
		List<Step> list = row.list;
		Step step = list.get(row.index);
		int target = row.index + delta;
		if (target >= 0 && target < list.size()) {
			Step neighbour = list.get(target);
			List<List<Step>> bodies = neighbour.bodies();
			if (!bodies.isEmpty()) {
				List<Step> into = delta < 0 ? bodies.getLast() : bodies.getFirst();
				if (!fits(step, into, row.depth + 1))
					return null;
				list.remove(row.index);
				int at = delta < 0 ? into.size() : 0;
				into.add(at, step);
				return new Place(into, at, row.depth + 1);
			}
			list.remove(row.index);
			list.add(target, step);
			return new Place(list, target, row.depth);
		}
		Owner owner = owner(root, list, 1);
		if (owner == null)
			return null;
		List<List<Step>> bodies = owner.list.get(owner.index).bodies();
		int next = owner.body + delta;
		if (next >= 0 && next < bodies.size()) {
			List<Step> into = bodies.get(next);
			if (into.size() >= RulesLimits.MAX_STEPS)
				return null;
			list.remove(row.index);
			int at = delta < 0 ? into.size() : 0;
			into.add(at, step);
			return new Place(into, at, row.depth);
		}
		if (!fits(step, owner.list, owner.depth - 1))
			return null;
		list.remove(row.index);
		int at = delta < 0 ? owner.index : owner.index + 1;
		owner.list.add(at, step);
		return new Place(owner.list, at, owner.depth - 1);
	}
}
