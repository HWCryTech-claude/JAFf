package dev.jaf;

import java.util.List;

import com.mojang.blaze3d.platform.InputConstants;
import com.mojang.brigadier.arguments.IntegerArgumentType;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.command.v2.ClientCommandRegistrationCallback;
import net.fabricmc.fabric.api.client.command.v2.ClientCommands;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;

public final class JafMod implements ClientModInitializer {
	public static final String MOD_ID = "jaf";
	public static final Logger LOGGER = LoggerFactory.getLogger("JAF");
	public static final int MAX_MACROS = 10;

	private static final int KEY_BACKSLASH = 92; // GLFW_KEY_BACKSLASH

	private static final MacroRunner RUNNER = new MacroRunner();
	private static final boolean[] WAS_DOWN = new boolean[MAX_MACROS];
	private static boolean menuComboWasDown;

	@Override
	public void onInitializeClient() {
		MacroConfig.load();

		ClientTickEvents.END_CLIENT_TICK.register(JafMod::onTick);
		ClientCommandRegistrationCallback.EVENT.register((dispatcher, buildContext) -> dispatcher.register(
				ClientCommands.literal("jaf")
						.then(ClientCommands.literal("reload").executes(context -> {
							int count = MacroConfig.load();
							RUNNER.cancel(context.getSource().getClient());
							context.getSource().sendFeedback(Component.literal("[JAF] Loaded " + count + " from " + MacroConfig.path().getFileName()));
							return count;
						}))
						.then(ClientCommands.literal("stop").executes(context -> {
							RUNNER.cancel(context.getSource().getClient());
							context.getSource().sendFeedback(Component.literal("[JAF] Stopped"));
							return 1;
						}))
						.then(ClientCommands.literal("list").executes(context -> {
							List<MacroConfig.Macro> list = MacroConfig.macros();

							for (int i = 0; i < list.size(); i++) {
								MacroConfig.Macro m = list.get(i);
								context.getSource().sendFeedback(Component.literal("[JAF] " + (i + 1) + ". " + m.name
										+ " [" + KeyNames.of(m.key) + ", " + m.parsedMode + (m.enabled ? "" : ", off") + "]"));
							}

							return list.size();
						}))
						.then(ClientCommands.literal("run")
								.then(ClientCommands.argument("number", IntegerArgumentType.integer(1, MAX_MACROS)).executes(context -> {
									int index = IntegerArgumentType.getInteger(context, "number") - 1;
									List<MacroConfig.Macro> list = MacroConfig.macros();

									if (index >= list.size()) {
										context.getSource().sendError(Component.literal("[JAF] JAF " + (index + 1) + " does not exist"));
										return 0;
									}

									RUNNER.trigger(context.getSource().getClient(), index, list.get(index));
									return 1;
								})))));
	}

	// In 26.3 the current screen lives in mc.gui (field "screen"), not in Minecraft itself.
	private static java.lang.reflect.Field screenField;
	private static boolean screenFieldSearched;

	private static boolean hasScreen(Minecraft mc) {
		Object gui = mc.gui;
		if (gui == null) {
			return false;
		}
		if (!screenFieldSearched) {
			screenFieldSearched = true;
			for (Class<?> c = gui.getClass(); c != null && screenField == null; c = c.getSuperclass()) {
				try {
					java.lang.reflect.Field f = c.getDeclaredField("screen");
					f.setAccessible(true);
					screenField = f;
				} catch (ReflectiveOperationException | RuntimeException ignored) {
					// try the superclass
				}
			}
			if (screenField == null) {
				LOGGER.error("Could not find Gui.screen, menus will not be detected");
			}
		}
		try {
			return screenField != null && screenField.get(gui) != null;
		} catch (ReflectiveOperationException | RuntimeException e) {
			return false;
		}
	}

	private static boolean down(int keyCode) {
		return keyCode >= 0 && InputConstants.isKeyDown(keyCode);
	}

	private static void onTick(Minecraft mc) {
		// Shift + \ opens the JAF menu.
		boolean combo = (down(InputConstants.KEY_LSHIFT) || down(InputConstants.KEY_RSHIFT)) && down(KEY_BACKSLASH);

		if (combo && !menuComboWasDown && !hasScreen(mc) && mc.player != null) {
			RUNNER.cancel(mc);
			mc.gui.setScreen(new JafScreen());
		}

		menuComboWasDown = combo;

		List<MacroConfig.Macro> list = MacroConfig.macros();
		boolean inGame = mc.player != null && mc.level != null && !hasScreen(mc);

		if (!inGame) {
			// Never click or switch slots while a menu / chat is open or when not in a world.
			if (RUNNER.isRunning()) {
				RUNNER.cancel(mc);
			}

			// Remember the key states so that closing a menu does not fire a JAF by accident.
			for (int i = 0; i < MAX_MACROS; i++) {
				WAS_DOWN[i] = i < list.size() && down(list.get(i).key);
			}

			return;
		}

		for (int i = 0; i < MAX_MACROS; i++) {
			if (i >= list.size()) {
				WAS_DOWN[i] = false;
				continue;
			}

			MacroConfig.Macro m = list.get(i);
			boolean isDown = m.key != KEY_BACKSLASH && down(m.key);

			if (isDown && !WAS_DOWN[i]) {
				RUNNER.trigger(mc, i, m);
			}

			WAS_DOWN[i] = isDown;
		}

		RUNNER.tick(mc);
	}
}
