package dev.jaf;

/**
 * One primitive action of a compiled macro.
 *
 * @param kind  what to do
 * @param value slot number (1-9) for SLOT, unused otherwise
 * @param delay ticks to wait after this action before the next one (0 = same tick)
 */
public record Op(Kind kind, int value, int delay) {
	public enum Kind {
		SLOT,
		LMB_CLICK,
		LMB_DOWN,
		LMB_UP,
		RMB_CLICK,
		RMB_DOWN,
		RMB_UP,
		WAIT
	}
}
