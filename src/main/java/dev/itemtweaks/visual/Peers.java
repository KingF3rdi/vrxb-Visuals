package dev.itemtweaks.visual;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.player.Player;

/** Players known to be running vrxb Visuals. You always count as one. */
public final class Peers {
	private static final Set<UUID> users = ConcurrentHashMap.newKeySet();

	private Peers() {
	}

	public static void reset() {
		users.clear();
	}

	public static void remember(Iterable<UUID> ids) {
		users.clear();
		ids.forEach(users::add);
	}

	public static boolean wears(Player player) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player != null && player.getUUID().equals(minecraft.player.getUUID())) {
			return true;
		}
		return users.contains(player.getUUID());
	}
}
