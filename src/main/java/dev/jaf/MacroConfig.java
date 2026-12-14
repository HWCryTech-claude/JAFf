package dev.jaf;

import java.io.IOException;
import java.io.Reader;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.annotations.SerializedName;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Loads, saves and compiles config/jaf.json.
 */
public final class MacroConfig {
	private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
	private static final int MAX_OPS = 20_000;

	public enum Mode {
		/** Run the sequence {@code repeat} times, then stop. */
		ONCE,
		/** Repeat the sequence while the key is held down. */
		HOLD,
		/** First press starts an endless loop, next press stops it. */
		TOGGLE
	}

	public static final class Step {
		/** SLOT, LMB, RMB or WAIT. */
		public String type = "LMB";
		/** SLOT: hotbar slot 1-9. LMB/RMB: ticks to hold the button (0 = single click). WAIT: ticks to wait. */
		public int value = 0;
		/** How many times to repeat this step (LMB/RMB only). */
		public int count = 1;
		/** Ticks to wait after this step. Empty = defaultDelayTicks. */
		public Integer delay = null;

		public Step() {
		}

		public Step(String type, int value, int count, Integer delay) {
			this.type = type;
			this.value = value;
			this.count = count;
			this.delay = delay;
		}
	}

	public static final class Macro {
		public String name = "Macro";
		public boolean enabled = true;
		/** GLFW key code that starts this JAF, -1 = not set. Change it in the JAF menu (Shift + \). */
		public int key = -1;
		/** ONCE, HOLD or TOGGLE. */
		public String mode = "ONCE";
		/** ONCE only: how many times the whole sequence is run. */
		public int repeat = 1;
		/** Ticks to wait between two runs of the sequence. */
		public int repeatDelayTicks = 0;
		public List<Step> steps = new ArrayList<>();

		public transient List<Op> ops = List.of();
		public transient Mode parsedMode = Mode.ONCE;
	}

	public static final class Data {
		/** 20 ticks = 1 second. */
		public int defaultDelayTicks = 1;
		/** Chat message when a TOGGLE macro is switched on or off. */
		public boolean notify = true;
		/** Up to 10 entries. Set the key of each one in the JAF menu (Shift + \\). */
		@SerializedName("jaf")
		public List<Macro> macros = new ArrayList<>();
	}

	private static Data data = new Data();

	private MacroConfig() {
	}

	public static List<Macro> macros() {
		return data.macros;
	}

	public static boolean notifyEnabled() {
		return data.notify;
	}

	public static Path path() {
		return FabricLoader.getInstance().getConfigDir().resolve("jaf.json");
	}

	/** Reads the config file (creating an example one if missing). Returns the number of macros. */
	public static synchronized int load() {
		Path file = path();
		Data loaded = null;

		if (Files.exists(file)) {
			try (Reader reader = Files.newBufferedReader(file, StandardCharsets.UTF_8)) {
				loaded = GSON.fromJson(reader, Data.class);
			} catch (Exception e) {
				JafMod.LOGGER.error("Could not read {}, keeping the previous config", file, e);
				return data.macros.size();
			}
		}

		if (loaded == null) {
			loaded = createExample();
			save(loaded);
		}

		compileAll(loaded);
		data = loaded;
		return data.macros.size();
	}

	/** Writes the current state (keys, modes, repeats changed in the menu) to disk. */
	public static synchronized void saveCurrent() {
		save(data);
	}

	/** Re-parses mode/repeat after the menu changed them. */
	public static synchronized void recompile() {
		compileAll(data);
	}

	private static void save(Data toSave) {
		Path file = path();

		try {
			Files.createDirectories(file.getParent());

			try (Writer writer = Files.newBufferedWriter(file, StandardCharsets.UTF_8)) {
				GSON.toJson(toSave, writer);
			}
		} catch (IOException e) {
			JafMod.LOGGER.error("Could not write {}", file, e);
		}
	}

	private static Data createExample() {
		Data d = new Data();

		// Macro 1 (default key V): slot 4, right click, slot 7, left click
		Macro combo = new Macro();
		combo.name = "Slot 4 + RMB, slot 7 + LMB";
		combo.key = 86; // V
		combo.mode = "ONCE";
		combo.repeat = 1;
		combo.steps.add(new Step("SLOT", 4, 1, null));
		combo.steps.add(new Step("RMB", 0, 1, null));
		combo.steps.add(new Step("SLOT", 7, 1, null));
		combo.steps.add(new Step("LMB", 0, 1, null));
		d.macros.add(combo);

		// Macro 2: autoclicker on the left mouse button while the key is held
		Macro clicker = new Macro();
		clicker.name = "Autoclicker (hold)";
		clicker.mode = "HOLD";
		clicker.steps.add(new Step("LMB", 0, 1, 3));
		d.macros.add(clicker);

		// Macro 3: 5 right clicks in a row, repeated 3 times
		Macro burst = new Macro();
		burst.name = "5x RMB, x3";
		burst.mode = "ONCE";
		burst.repeat = 3;
		burst.repeatDelayTicks = 10;
		burst.steps.add(new Step("RMB", 0, 5, 2));
		d.macros.add(burst);

		return d;
	}

	private static void compileAll(Data d) {
		if (d.macros == null) {
			d.macros = new ArrayList<>();
		}

		d.defaultDelayTicks = Math.max(0, d.defaultDelayTicks);

		if (d.macros.size() > JafMod.MAX_MACROS) {
			JafMod.LOGGER.warn("Only the first {} macros are used", JafMod.MAX_MACROS);
			d.macros = new ArrayList<>(d.macros.subList(0, JafMod.MAX_MACROS));
		}

		for (int i = 0; i < d.macros.size(); i++) {
			Macro m = d.macros.get(i);

			if (m == null) {
				m = new Macro();
				d.macros.set(i, m);
			}

			compile(m, d, i + 1);
		}
	}

	private static void compile(Macro m, Data d, int number) {
		m.parsedMode = parseMode(m.mode, number);
		m.repeat = clamp(m.repeat, 1, 100_000);
		m.repeatDelayTicks = Math.max(0, m.repeatDelayTicks);

		List<Op> ops = new ArrayList<>();

		if (m.steps != null) {
			for (Step s : m.steps) {
				if (s == null || s.type == null) {
					continue;
				}

				String type = s.type.trim().toUpperCase(Locale.ROOT);
				int delay = Math.max(0, s.delay != null ? s.delay : d.defaultDelayTicks);
				int count = clamp(s.count, 1, 1000);

				switch (type) {
					case "SLOT" -> {
						if (s.value < 1 || s.value > 9) {
							JafMod.LOGGER.warn("Macro {}: slot must be 1-9, got {}", number, s.value);
						} else {
							ops.add(new Op(Op.Kind.SLOT, s.value, delay));
						}
					}
					case "WAIT" -> ops.add(new Op(Op.Kind.WAIT, 0, Math.max(0, s.value)));
					case "LMB", "RMB" -> {
						boolean left = type.equals("LMB");
						int hold = Math.max(0, s.value);

						for (int c = 0; c < count; c++) {
							if (hold == 0) {
								ops.add(new Op(left ? Op.Kind.LMB_CLICK : Op.Kind.RMB_CLICK, 0, delay));
							} else {
								ops.add(new Op(left ? Op.Kind.LMB_DOWN : Op.Kind.RMB_DOWN, 0, hold));
								ops.add(new Op(left ? Op.Kind.LMB_UP : Op.Kind.RMB_UP, 0, delay));
							}
						}
					}
					default -> JafMod.LOGGER.warn("Macro {}: unknown step type '{}'", number, s.type);
				}

				if (ops.size() > MAX_OPS) {
					JafMod.LOGGER.warn("Macro {} is too long, cut at {} actions", number, MAX_OPS);
					break;
				}
			}
		}

		m.ops = List.copyOf(ops);
	}

	private static Mode parseMode(String raw, int number) {
		if (raw != null) {
			try {
				return Mode.valueOf(raw.trim().toUpperCase(Locale.ROOT));
			} catch (IllegalArgumentException ignored) {
				// fall through
			}
		}

		JafMod.LOGGER.warn("Macro {}: unknown mode '{}', using ONCE", number, raw);
		return Mode.ONCE;
	}

	private static int clamp(int v, int min, int max) {
		return Math.max(min, Math.min(max, v));
	}
}
