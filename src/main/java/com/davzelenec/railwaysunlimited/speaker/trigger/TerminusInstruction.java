package com.davzelenec.railwaysunlimited.speaker.trigger;

import java.util.Arrays;
import java.util.List;

import org.jetbrains.annotations.Nullable;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleEntry;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.destination.DestinationInstruction;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;
import com.simibubi.create.foundation.gui.ModularGuiLineBuilder;

import net.createmod.catnip.data.Pair;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.api.distmarker.OnlyIn;

/**
 * Schedule instruction "Terminus": marks the station of the "Travel to station" just before it as an end of the
 * line. Purely information for announcements and Create Railways Navigator ([destination] is the next terminus);
 * the train simply moves on to the next instruction. Its option says when the way back is shown as the
 * destination while the train is at this terminus.
 */
public class TerminusInstruction extends ScheduleInstruction {
	public static final ResourceLocation ID = RailwaysUnlimited.asResource("terminus");
	private static final String NBT_WAY_BACK = "WayBack";
	private static final String LANG = "railways_unlimited.schedule.instruction.terminus.";

	/** When the destination turns to the way back while the train is at this terminus. */
	public enum WayBack {
		/** As soon as the train stands here (it goes on along the line). */
		AFTER_ARRIVAL,
		/** Only once it has left: while it stands here, it ends here. */
		AFTER_DEPARTURE,
		/** Never: it ends here and goes to a depot; Navigator shows no departure from here. */
		DEPOT;

		private Component label() {
			return Component.translatable(LANG + "way_back." + name().toLowerCase(java.util.Locale.ROOT));
		}
	}

	/** Adds the instruction to the choices of Create's schedule editor. */
	public static void register() {
		if (Schedule.INSTRUCTION_TYPES.stream().noneMatch(type -> type.getFirst().equals(ID)))
			Schedule.INSTRUCTION_TYPES.add(Pair.of(ID, TerminusInstruction::new));
	}

	public WayBack wayBack() {
		WayBack[] values = WayBack.values();
		int i = data.getInt(NBT_WAY_BACK);
		return i >= 0 && i < values.length ? values[i] : WayBack.AFTER_ARRIVAL;
	}

	@Override
	public Pair<ItemStack, Component> getSummary() {
		return Pair.of(new ItemStack(RUBlocks.SPEAKER_ITEM.get()), Component.translatable(LANG + "summary"));
	}

	@Override
	public List<Component> getTitleAs(String type) {
		return List.of(Component.translatable(ID.getNamespace() + ".schedule." + type + "." + ID.getPath()),
			Component.translatable(LANG + "way_back").append(": ").append(wayBack().label()));
	}

	@Override
	@OnlyIn(Dist.CLIENT)
	public void initConfigurationWidgets(ModularGuiLineBuilder builder) {
		builder.addSelectionScrollInput(0, 121, (input, label) -> input
			.forOptions(Arrays.stream(WayBack.values()).map(WayBack::label).toList())
			.titled(Component.translatable(LANG + "way_back")), NBT_WAY_BACK);
	}

	@Override
	public ResourceLocation getId() {
		return ID;
	}

	@Override
	public boolean supportsConditions() {
		return false;
	}

	/** Nothing to do: go straight on, like Create's "Update schedule title". */
	@Override
	public DiscoveredPath start(ScheduleRuntime runtime, Level level) {
		runtime.state = ScheduleRuntime.State.PRE_TRANSIT;
		runtime.currentEntry++;
		return null;
	}

	/** A station marked as terminus: its "travel to" entry and the mark after it. */
	public record Found(int stationEntry, DestinationInstruction station, TerminusInstruction mark) {}

	/** The schedule marks a terminus anywhere. */
	public static boolean marks(@Nullable Schedule schedule) {
		return schedule != null && schedule.entries.stream().anyMatch(e -> e.instruction instanceof TerminusInstruction);
	}

	/**
	 * The first station marked as terminus from schedule entry {@code from} on, that entry's station included
	 * unless {@code skipFrom}. Stops when a non-cyclic schedule ends; null when none is ahead.
	 */
	@Nullable
	public static Found next(Schedule schedule, int from, boolean skipFrom) {
		List<ScheduleEntry> entries = schedule.entries;
		int size = entries.size();
		if (size == 0)
			return null;
		from = Math.clamp(from, 0, size - 1);
		int station = -1;
		for (int offset = 0; offset < size; offset++) {
			int index = from + offset;
			if (index >= size) {
				if (!schedule.cyclic)
					return null;
				index %= size;
			}
			var instruction = entries.get(index).instruction;
			if (instruction instanceof DestinationInstruction destination && TrainInfo.isStop(destination))
				station = index;
			else if (instruction instanceof TerminusInstruction mark && station >= 0
				&& !(skipFrom && station == from))
				return new Found(station, (DestinationInstruction) entries.get(station).instruction, mark);
		}
		return null;
	}
}
