package dev.itemtweaks.visual;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/** Totem pops per player and the entity you last hit. */
public final class Combat {
	public static final long TARGET_MILLIS = 4000L;
	private static final Map<UUID, Integer> pops = new HashMap<>();
	private static final Map<UUID, Long> lastPop = new HashMap<>();
	private static int targetId = -1;
	private static long targetHitAt;

	private Combat() {
	}

	public static void onEntityEvent(Entity entity, byte event) {
		if (!(entity instanceof Player player)) {
			return;
		}
		if (event == 35) {
			pops.merge(player.getUUID(), 1, Integer::sum);
			lastPop.put(player.getUUID(), System.currentTimeMillis());
		} else if (event == 3) {
			pops.remove(player.getUUID());
			lastPop.remove(player.getUUID());
		}
	}

	public static int pops(Player player) {
		return pops.getOrDefault(player.getUUID(), 0);
	}

	/** 1 right after a pop, fading to 0 over a second, for a flash on the nametag. */
	public static float popFlash(Player player) {
		Long at = lastPop.get(player.getUUID());
		if (at == null) {
			return 0.0F;
		}
		return Math.max(0.0F, 1.0F - (System.currentTimeMillis() - at) / 1000.0F);
	}

	public static void onAttack(Entity entity) {
		if (entity instanceof LivingEntity living) {
			targetId = entity.getId();
			targetHitAt = System.currentTimeMillis();
			Fx.onAttack(living);
		}
	}

	public static LivingEntity target() {
		Minecraft minecraft = Minecraft.getInstance();
		if (targetId < 0 || minecraft.level == null || System.currentTimeMillis() - targetHitAt > TARGET_MILLIS) {
			return null;
		}
		Entity entity = minecraft.level.getEntity(targetId);
		if (!(entity instanceof LivingEntity living) || !living.isAlive() || living.isRemoved()) {
			return null;
		}
		return living;
	}

	public static long targetAge() {
		return System.currentTimeMillis() - targetHitAt;
	}

	public static void reset() {
		pops.clear();
		lastPop.clear();
		targetId = -1;
	}
}
