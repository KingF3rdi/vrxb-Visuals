package dev.itemtweaks.config;

import java.util.Locale;

public final class ArmorHudOptions {
	public enum Layout {
		LIST,
		HOTBAR;

		public static Layout from(String raw) {
			if (raw != null && raw.equalsIgnoreCase("hotbar")) {
				return HOTBAR;
			}
			return LIST;
		}
	}

	public enum Readout {
		NUMBER,
		BAR,
		PERCENT;

		public static Readout from(String raw) {
			if (raw == null) {
				return NUMBER;
			}
			return switch (raw.toLowerCase(Locale.ROOT)) {
				case "bar" -> BAR;
				case "percent" -> PERCENT;
				default -> NUMBER;
			};
		}
	}

	private ArmorHudOptions() {
	}
}
