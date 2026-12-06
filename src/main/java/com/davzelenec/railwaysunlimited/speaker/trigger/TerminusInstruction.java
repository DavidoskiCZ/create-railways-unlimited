package com.davzelenec.railwaysunlimited.speaker.trigger;

import com.davzelenec.railwaysunlimited.RUBlocks;
import com.davzelenec.railwaysunlimited.RailwaysUnlimited;
import com.simibubi.create.content.trains.graph.DiscoveredPath;
import com.simibubi.create.content.trains.schedule.Schedule;
import com.simibubi.create.content.trains.schedule.ScheduleRuntime;
import com.simibubi.create.content.trains.schedule.destination.ScheduleInstruction;

import net.createmod.catnip.data.Pair;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Schedule instruction "Terminus": marks the station of the "Travel to station" just before it as an end of the
 * line. Purely information for announcements ([destination] is the next terminus); the train simply moves on to
 * the next instruction.
 */
public class TerminusInstruction extends ScheduleInstruction {
	public static final ResourceLocation ID = RailwaysUnlimited.asResource("terminus");

	/** Adds the instruction to the choices of Create's schedule editor. */
	public static void register() {
		if (Schedule.INSTRUCTION_TYPES.stream().noneMatch(type -> type.getFirst().equals(ID)))
			Schedule.INSTRUCTION_TYPES.add(Pair.of(ID, TerminusInstruction::new));
	}

	@Override
	public Pair<ItemStack, Component> getSummary() {
		return Pair.of(new ItemStack(RUBlocks.SPEAKER_ITEM.get()),
			Component.translatable("railways_unlimited.schedule.instruction.terminus.summary"));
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
}
