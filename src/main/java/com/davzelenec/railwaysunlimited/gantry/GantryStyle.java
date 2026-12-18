package com.davzelenec.railwaysunlimited.gantry;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.simibubi.create.AllBlocks;
import com.simibubi.create.AllItems;

import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * How a signal gantry looks and what it is made of: the frame (girder, columns, railing) and the walkway each cost a
 * material, one of it a block of their length.
 */
public enum GantryStyle {
	STEEL("steel", "create:block/girder_pole_side", 4, 12, "create:block/industrial_iron_block",
		"create:block/ladder_andesite", 0xFFFFFFFF,
		Material.of("girder", () -> new ItemStack(AllBlocks.METAL_GIRDER.get())),
		Material.of("iron_sheet", () -> new ItemStack(AllItems.IRON_SHEET.get()))),
	DARK_STEEL("dark_steel", "create:block/girder_pole_side", 4, 12, "create:block/industrial_iron_block",
		"create:block/ladder_andesite", 0xFF7E808A,
		Material.of("girder", () -> new ItemStack(AllBlocks.METAL_GIRDER.get())),
		Material.of("iron_sheet", () -> new ItemStack(AllItems.IRON_SHEET.get()))),
	WOOD("wood", "minecraft:block/stripped_spruce_log", 0, 16, "minecraft:block/spruce_planks",
		"minecraft:block/ladder", 0xFFFFFFFF,
		new Material("logs", () -> new ItemStack(Items.SPRUCE_LOG), stack -> stack.is(ItemTags.LOGS)),
		new Material("planks", () -> new ItemStack(Items.SPRUCE_PLANKS), stack -> stack.is(ItemTags.PLANKS))),
	BRASS("brass", "create:block/brass_block", 0, 16, "create:block/brass_casing", "create:block/ladder_brass",
		0xFFFFFFFF,
		Material.of("brass_sheet", () -> new ItemStack(AllItems.BRASS_SHEET.get())),
		Material.of("brass_sheet", () -> new ItemStack(AllItems.BRASS_SHEET.get()))),
	COPPER("copper", "minecraft:block/cut_copper", 0, 16, "create:block/copper_casing", "create:block/ladder_copper",
		0xFFFFFFFF,
		Material.of("copper_sheet", () -> new ItemStack(AllItems.COPPER_SHEET.get())),
		Material.of("copper_sheet", () -> new ItemStack(AllItems.COPPER_SHEET.get())));

	public final String id;
	/**
	 * The texture of the load-bearing beams and of the uprights light signals and speed signs hang on: the frame's,
	 * but a log with its bark for wood.
	 */
	public ResourceLocation carrier() {
		return this == WOOD ? ResourceLocation.withDefaultNamespace("block/spruce_log") : frame;
	}

	/** The frame's texture, and the part of it across a bar (in pixels). */
	public final ResourceLocation frame;
	public final int frameFrom, frameTo;
	public final ResourceLocation walkway, ladder;
	/** Multiplied into every colour. */
	public final int tint;
	private final Material frameMaterial, walkwayMaterial;

	GantryStyle(String id, String frame, int frameFrom, int frameTo, String walkway, String ladder, int tint,
				Material frameMaterial, Material walkwayMaterial) {
		this.id = id;
		this.frame = ResourceLocation.parse(frame);
		this.frameFrom = frameFrom;
		this.frameTo = frameTo;
		this.walkway = ResourceLocation.parse(walkway);
		this.ladder = ResourceLocation.parse(ladder);
		this.tint = tint;
		this.frameMaterial = frameMaterial;
		this.walkwayMaterial = walkwayMaterial;
	}

	public Component displayName() {
		return Component.translatable("railways_unlimited.signal_gantry.style." + id);
	}

	public GantryStyle next(int by) {
		GantryStyle[] all = values();
		return all[Math.floorMod(ordinal() + by, all.length)];
	}

	public static GantryStyle byId(String id) {
		for (GantryStyle style : values())
			if (style.id.equals(id))
				return style;
		return STEEL;
	}

	/** What a gantry of this style costs: a material and how much of it (one entry per material). */
	public List<Need> needs(GantryLayout.Cost cost) {
		List<Need> needs = new ArrayList<>();
		if (frameMaterial.id.equals(walkwayMaterial.id))
			needs.add(new Need(frameMaterial, cost.frame() + cost.walkway()));
		else {
			needs.add(new Need(frameMaterial, cost.frame()));
			needs.add(new Need(walkwayMaterial, cost.walkway()));
		}
		needs.removeIf(need -> need.count() <= 0);
		return needs;
	}

	/** A material: what is shown for it and which items pay for it. */
	public record Material(String id, Supplier<ItemStack> shown, Predicate<ItemStack> accepts) {
		static Material of(String id, Supplier<ItemStack> item) {
			return new Material(id, item, stack -> !stack.isEmpty() && stack.is(item.get().getItem()));
		}
	}

	public record Need(Material material, int count) {}
}
