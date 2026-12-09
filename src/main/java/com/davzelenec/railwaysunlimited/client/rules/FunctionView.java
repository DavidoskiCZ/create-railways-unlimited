package com.davzelenec.railwaysunlimited.client.rules;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.speaker.rules.AnnouncementFunction;
import com.davzelenec.railwaysunlimited.speaker.rules.Builtin;
import com.davzelenec.railwaysunlimited.speaker.rules.Step;

import net.minecraft.network.chat.Component;

/** A shared function or a built-in one, as the editor shows it. */
record FunctionView(String key, boolean builtin, String name, String description, List<String> params,
	List<AnnouncementFunction.ParamType> paramTypes, @Nullable AnnouncementFunction.ParamType returns,
	@Nullable Builtin.Group group, String example, List<Step> body, @Nullable AnnouncementFunction user,
	List<String> signatureParams) {
	static final int USER_COLOR = 0x8FD3FF;
	static final int BUILTIN_COLOR = 0xC9A0FF;

	static FunctionView of(AnnouncementFunction f) {
		List<String> names = new ArrayList<>();
		List<AnnouncementFunction.ParamType> types = new ArrayList<>();
		for (AnnouncementFunction.Param p : f.params) {
			names.add(p.name());
			types.add(p.type());
		}
		List<String> shown = new ArrayList<>();
		for (AnnouncementFunction.Param p : f.params)
			shown.add(AnnouncementFunction.paramText(p));
		return new FunctionView(f.name, false, f.name, f.description, names, types, null, null, "", f.body, f,
			shown);
	}

	static FunctionView of(Builtin b) {
		List<String> names = new ArrayList<>();
		for (String p : b.params)
			names.add(Component.translatable("railways_unlimited.builtin.param." + p).getString());
		List<AnnouncementFunction.ParamType> types = new ArrayList<>();
		for (int i = 0; i < b.params.size(); i++)
			types.add(null);
		return new FunctionView(b.key, true, Component.translatable(b.translationKey()).getString(),
			Component.translatable(b.translationKey() + ".description").getString(), names, types, b.returns,
			b.group, Component.translatable(b.translationKey() + ".example").getString(), List.of(), null, names);
	}

	static List<FunctionView> users() {
		List<FunctionView> views = new ArrayList<>();
		for (AnnouncementFunction f : ClientFunctions.functions())
			views.add(of(f));
		return views;
	}

	static List<FunctionView> builtins() {
		List<FunctionView> views = new ArrayList<>();
		for (Builtin b : Builtin.values())
			if (!b.deprecated())
				views.add(of(b));
		return views;
	}

	/** The function a call runs, when it exists (still). */
	@Nullable
	static FunctionView forCall(Step.Call call) {
		if (call.builtin) {
			Builtin b = Builtin.byKey(call.function);
			return b == null ? null : of(b);
		}
		AnnouncementFunction f = AnnouncementFunction.find(ClientFunctions.functions(), call);
		return f == null ? null : of(f);
	}

	/**
	 * What is wrong with a call (shared or built-in), for the editor: the function is gone, or the call hands values
	 * to parameters it no longer has. Null when nothing is.
	 */
	@Nullable
	static Component problem(Step.Call call) {
		if (call.function.isEmpty() && call.functionId == 0)
			return null; // not picked yet
		if (call.builtin)
			return Builtin.byKey(call.function) == null
				? Component.translatable("railways_unlimited.rules.problem.no_function", call.function) : null;
		AnnouncementFunction f = AnnouncementFunction.find(ClientFunctions.functions(), call);
		if (f == null)
			return Component.translatable("railways_unlimited.rules.problem.no_function", call.function);
		int left = f.leftOver(call).size();
		return left == 0 ? null : Component.translatable("railways_unlimited.rules.problem.removed_params", left);
	}

	/** For a call of a deprecated built-in function: what to say about it. Null when it is not deprecated. */
	@Nullable
	static Component deprecation(Step.Call call) {
		Builtin b = call.builtin ? Builtin.byKey(call.function) : null;
		if (b == null || !b.deprecated())
			return null;
		Builtin instead = b.replacement();
		return instead == null ? Component.translatable("railways_unlimited.rules.deprecated", callName(call))
			: Component.translatable("railways_unlimited.rules.deprecated_use", callName(call),
				Component.translatable(instead.translationKey()));
	}

	/** How a call is named in the editor: the translated name of a built-in function. */
	static String callName(Step.Call call) {
		if (call.function.isEmpty())
			return "?";
		if (call.builtin) {
			Builtin b = Builtin.byKey(call.function);
			return b == null ? call.function : Component.translatable(b.translationKey()).getString();
		}
		FunctionView f = forCall(call);
		return f == null ? call.function : f.name();
	}

	int color() {
		return builtin ? BUILTIN_COLOR : USER_COLOR;
	}

	Component signature() {
		return Component.literal("ƒ " + name + "(" + String.join(", ", signatureParams) + ")"
			+ (returns == null ? "" : " → " + typeName(returns)));
	}

	/** The type of parameter {@code i}, for a built-in function none. */
	String paramLabel(int i) {
		AnnouncementFunction.ParamType type = paramTypes.get(i);
		if (type == null)
			return params.get(i);
		String fallback = user == null ? "" : user.params.get(i).fallback();
		return "{" + params.get(i) + "} (" + typeName(type) + (fallback.isEmpty() ? "" : ", "
			+ Component.translatable("railways_unlimited.rules.param_default_short", fallback).getString()) + ")";
	}

	static String typeName(AnnouncementFunction.ParamType type) {
		return Component.translatable("railways_unlimited.rules.param." + type.name().toLowerCase(Locale.ROOT))
			.getString();
	}

	boolean matches(String query) {
		return query.isEmpty() || name.toLowerCase(Locale.ROOT).contains(query)
			|| description.toLowerCase(Locale.ROOT).contains(query) || key.contains(query);
	}
}
