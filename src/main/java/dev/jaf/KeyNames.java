package dev.jaf;

/** Readable names for GLFW key codes (the codes are the same on every keyboard layout). */
public final class KeyNames {
	private KeyNames() {
	}

	public static String of(int code) {
		if (code < 0) {
			return "-";
		}

		if (code >= 65 && code <= 90) {
			return String.valueOf((char) code); // A-Z
		}

		if (code >= 48 && code <= 57) {
			return String.valueOf((char) code); // 0-9
		}

		if (code >= 290 && code <= 301) {
			return "F" + (code - 289);
		}

		if (code >= 320 && code <= 329) {
			return "Num " + (code - 320);
		}

		return switch (code) {
			case 32 -> "Space";
			case 39 -> "'";
			case 44 -> ",";
			case 45 -> "-";
			case 46 -> ".";
			case 47 -> "/";
			case 59 -> ";";
			case 61 -> "=";
			case 91 -> "[";
			case 92 -> "\\";
			case 93 -> "]";
			case 96 -> "`";
			case 258 -> "Tab";
			case 257 -> "Enter";
			case 260 -> "Insert";
			case 262 -> "Right";
			case 263 -> "Left";
			case 264 -> "Down";
			case 265 -> "Up";
			case 266 -> "Page Up";
			case 267 -> "Page Down";
			case 268 -> "Home";
			case 269 -> "End";
			case 280 -> "Caps Lock";
			case 340 -> "L Shift";
			case 341 -> "L Ctrl";
			case 342 -> "L Alt";
			case 344 -> "R Shift";
			case 345 -> "R Ctrl";
			case 346 -> "R Alt";
			default -> "Key " + code;
		};
	}
}
