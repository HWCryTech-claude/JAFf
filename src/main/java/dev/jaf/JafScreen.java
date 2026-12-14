package dev.jaf;

import java.util.List;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;

/**
 * The JAF menu (Shift + \): pick the key, mode, repeat count and on/off for every JAF.
 * Steps (slots, LMB, RMB, delays) are edited in config/jaf.json.
 */
public final class JafScreen extends Screen {
	private static final int[] REPEATS = {1, 2, 3, 4, 5, 10, 20, 50, 100, 1000};
	private static final int KEY_ESCAPE = 256;
	private static final int KEY_BACKSPACE = 259;
	private static final int KEY_DELETE = 261;

	private int waitingForKey = -1;

	public JafScreen() {
		super(Component.literal("JAF"));
	}

	@Override
	protected void init() {
		int left = this.width / 2 - 168;
		int top = 36;

		Button title = Button.builder(Component.literal("JAF  (Shift + \\)"), button -> { })
				.pos(left, 8).size(336, 20).build();
		title.active = false;
		this.addRenderableWidget(title);

		List<MacroConfig.Macro> list = MacroConfig.macros();

		for (int i = 0; i < list.size(); i++) {
			final int index = i;
			MacroConfig.Macro m = list.get(i);
			int y = top + i * 24;

			String keyText = waitingForKey == i ? "> press a key <" : "JAF " + (i + 1) + ": " + KeyNames.of(m.key);
			this.addRenderableWidget(Button.builder(Component.literal(keyText), button -> {
				waitingForKey = index;
				this.rebuildWidgets();
			}).pos(left, y).size(120, 20).build());

			this.addRenderableWidget(Button.builder(Component.literal(m.parsedMode.name()), button -> {
				MacroConfig.Mode[] modes = MacroConfig.Mode.values();
				m.mode = modes[(m.parsedMode.ordinal() + 1) % modes.length].name();
				changed();
			}).pos(left + 124, y).size(70, 20).build());

			Button repeat = Button.builder(Component.literal("x" + m.repeat), button -> {
				int next = REPEATS[0];

				for (int r : REPEATS) {
					if (r > m.repeat) {
						next = r;
						break;
					}
				}

				m.repeat = next;
				changed();
			}).pos(left + 198, y).size(60, 20).build();
			repeat.active = m.parsedMode == MacroConfig.Mode.ONCE;
			this.addRenderableWidget(repeat);

			this.addRenderableWidget(Button.builder(Component.literal(m.enabled ? "ON" : "OFF"), button -> {
				m.enabled = !m.enabled;
				changed();
			}).pos(left + 262, y).size(74, 20).build());
		}

		int bottom = this.height - 28;
		this.addRenderableWidget(Button.builder(Component.literal("Reload jaf.json"), button -> {
			MacroConfig.load();
			this.rebuildWidgets();
		}).pos(left, bottom).size(166, 20).build());
		this.addRenderableWidget(Button.builder(Component.literal("Done"), button -> this.onClose())
				.pos(left + 170, bottom).size(166, 20).build());
	}

	private void changed() {
		MacroConfig.recompile();
		MacroConfig.saveCurrent();
		this.rebuildWidgets();
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (waitingForKey >= 0) {
			int code = event.key();
			List<MacroConfig.Macro> list = MacroConfig.macros();

			if (waitingForKey < list.size() && code != KEY_ESCAPE) {
				list.get(waitingForKey).key = (code == KEY_BACKSPACE || code == KEY_DELETE) ? -1 : code;
				MacroConfig.saveCurrent();
			}

			waitingForKey = -1;
			this.rebuildWidgets();
			return true;
		}

		return super.keyPressed(event);
	}
}
