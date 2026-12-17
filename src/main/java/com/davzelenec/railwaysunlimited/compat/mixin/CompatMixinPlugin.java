package com.davzelenec.railwaysunlimited.compat.mixin;

import java.util.List;
import java.util.Set;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import net.neoforged.fml.loading.LoadingModList;

/** Applies the mixins into optional mods only when the mod is installed. */
public class CompatMixinPlugin implements IMixinConfigPlugin {
	@Override
	public void onLoad(String mixinPackage) {}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		// into Create Railways Navigator itself
		if (mixinClassName.startsWith("com.davzelenec.railwaysunlimited.compat.mixin.client.")
			|| mixinClassName.startsWith("com.davzelenec.railwaysunlimited.compat.mixin.navigator."))
			return LoadingModList.get().getModFileById("createrailwaysnavigator") != null;
		// into Steam 'n' Rails (client)
		if (mixinClassName.startsWith("com.davzelenec.railwaysunlimited.compat.mixin.snr."))
			return LoadingModList.get().getModFileById("railways") != null;
		// into Create Track Map's web server
		if (mixinClassName.startsWith("com.davzelenec.railwaysunlimited.compat.mixin.trackmap."))
			return LoadingModList.get().getModFileById("createtrackmap") != null;
		// the others go into DragonLib (Navigator's library)
		if (mixinClassName.startsWith("com.davzelenec.railwaysunlimited.compat.mixin."))
			return LoadingModList.get().getModFileById("dragonlib") != null;
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {}

	@Override
	public List<String> getMixins() {
		return null;
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {}
}
