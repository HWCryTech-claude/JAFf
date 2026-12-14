package dev.jaf;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;

/**
 * Runs one macro at a time, one step per tick at most as the delays dictate.
 * Clicks are sent through the normal key mapping system, so block breaking,
 * placing and attacking behave like a real button press.
 */
public final class MacroRunner {
	/** Safety net: never execute more than this many actions in one tick. */
	private static final int MAX_OPS_PER_TICK = 256;

	private MacroConfig.Macro active;
	private int activeIndex = -1;

	private int pc;
	private int wait;
	private int cyclesDone;
	private boolean lmbHeld;
	private boolean rmbHeld;

	public boolean isRunning() {
		return active != null;
	}

	/** Called when the key of JAF {@code index} is pressed. */
	public void trigger(Minecraft mc, int index, MacroConfig.Macro macro) {
		if (!macro.enabled || macro.ops.isEmpty()) {
			return;
		}

		if (active != null && activeIndex == index) {
			// Pressing the same key again stops the macro (HOLD stops by itself on release).
			if (macro.parsedMode != MacroConfig.Mode.HOLD) {
				cancel(mc);
				notifyState(mc, macro, false);
			}

			return;
		}

		cancel(mc);

		active = macro;
		activeIndex = index;
		pc = 0;
		wait = 0;
		cyclesDone = 0;

		if (macro.parsedMode == MacroConfig.Mode.TOGGLE) {
			notifyState(mc, macro, true);
		}
	}

	/** Stops the running macro and releases any mouse button it is holding. */
	public void cancel(Minecraft mc) {
		if (lmbHeld) {
			KeyMapping.set(boundKey(mc.options.keyAttack), false);
			lmbHeld = false;
		}

		if (rmbHeld) {
			KeyMapping.set(boundKey(mc.options.keyUse), false);
			rmbHeld = false;
		}

		active = null;
		activeIndex = -1;
	}

	public void tick(Minecraft mc) {
		if (active == null) {
			return;
		}

		if (wait > 0) {
			wait--;

			if (wait > 0) {
				return;
			}
		}

		List<Op> ops = active.ops;
		int guard = 0;

		while (active != null) {
			if (guard++ >= MAX_OPS_PER_TICK) {
				return;
			}

			if (pc >= ops.size()) {
				cyclesDone++;

				if (!shouldContinue()) {
					cancel(mc);
					return;
				}

				pc = 0;

				if (active.repeatDelayTicks > 0) {
					wait = active.repeatDelayTicks;
					return;
				}

				continue;
			}

			Op op = ops.get(pc++);
			execute(mc, op);

			if (op.delay() > 0) {
				wait = op.delay();
				return;
			}
		}
	}

	private boolean shouldContinue() {
		return switch (active.parsedMode) {
			case ONCE -> cyclesDone < active.repeat;
			case HOLD -> active.key >= 0 && InputConstants.isKeyDown(active.key);
			case TOGGLE -> true;
		};
	}

	private void execute(Minecraft mc, Op op) {
		switch (op.kind()) {
			case SLOT -> {
				if (mc.player != null) {
					mc.player.getInventory().setSelectedSlot(op.value() - 1);
				}
			}
			case LMB_CLICK -> KeyMapping.click(boundKey(mc.options.keyAttack));
			case LMB_DOWN -> {
				InputConstants.Key key = boundKey(mc.options.keyAttack);
				KeyMapping.set(key, true);
				KeyMapping.click(key);
				lmbHeld = true;
			}
			case LMB_UP -> {
				KeyMapping.set(boundKey(mc.options.keyAttack), false);
				lmbHeld = false;
			}
			case RMB_CLICK -> KeyMapping.click(boundKey(mc.options.keyUse));
			case RMB_DOWN -> {
				InputConstants.Key key = boundKey(mc.options.keyUse);
				KeyMapping.set(key, true);
				KeyMapping.click(key);
				rmbHeld = true;
			}
			case RMB_UP -> {
				KeyMapping.set(boundKey(mc.options.keyUse), false);
				rmbHeld = false;
			}
			case WAIT -> {
				// only the delay matters
			}
		}
	}

	private static InputConstants.Key boundKey(KeyMapping mapping) {
		return KeyMappingHelper.getBoundKeyOf(mapping);
	}

	private static void notifyState(Minecraft mc, MacroConfig.Macro macro, boolean on) {
		if (MacroConfig.notifyEnabled() && mc.player != null) {
			mc.player.sendSystemMessage(Component.literal("[JAF] " + macro.name + ": " + (on ? "ON" : "OFF")));
		}
	}
}
