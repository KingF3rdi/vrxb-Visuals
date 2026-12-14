package dev.itemtweaks.visual;

import java.lang.reflect.Method;
import java.util.Map;

import net.minecraft.world.entity.player.Player;

/** Pop counts from uku3lig's TotemCounter, when that mod is installed. */
public final class TotemPops {
	private static Method getPops;
	private static boolean resolved;

	private TotemPops() {
	}

	public static int count(Player player) {
		Map<?, ?> pops = map();
		if (pops == null || player == null) {
			return 0;
		}
		Object value = pops.get(player.getUUID());
		return value instanceof Number number ? number.intValue() : 0;
	}

	/** Same colors TotemCounter uses on the nametag. */
	public static int color(int pops) {
		return switch (pops) {
			case 1, 2 -> 0xFF55FF55;
			case 3, 4 -> 0xFF00AA00;
			case 5, 6 -> 0xFFFFFF55;
			case 7, 8 -> 0xFFFFAA00;
			default -> 0xFFFF5555;
		};
	}

	private static Map<?, ?> map() {
		if (!resolved) {
			resolved = true;
			try {
				Class<?> type = Class.forName("net.uku3lig.totemcounter.TotemCounter");
				getPops = type.getMethod("getPops");
			} catch (ReflectiveOperationException ignored) {
				getPops = null;
			}
		}
		if (getPops == null) {
			return null;
		}
		try {
			Object value = getPops.invoke(null);
			return value instanceof Map<?, ?> pops ? pops : null;
		} catch (ReflectiveOperationException ignored) {
			return null;
		}
	}
}
