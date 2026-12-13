package dev.itemtweaks.visual;

import java.util.HashMap;
import java.util.Map;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Which players get an outline or a hitbox. Only players you can actually see qualify, so neither
 * works through walls or on invisible players.
 */
public final class Outlines {
	private static final double RANGE = 64.0;
	private static final Map<Integer, Boolean> sight = new HashMap<>();
	private static long sightTick = -1L;

	private Outlines() {
	}

	public static int color(Entity entity) {
		ClientConfig config = ClientConfig.get();
		if (!config.outlines || !(entity instanceof LivingEntity living) || !visible(living)) {
			return 0;
		}
		int rgb = config.outlineColor;
		if (config.outlineHealth) {
			float ratio = Mth.clamp(living.getHealth() / Math.max(1.0F, living.getMaxHealth()), 0.0F, 1.0F);
			rgb = ratio > 0.5F ? Ui.mix(0xFFFFD45A, 0xFF7CF29A, (ratio - 0.5F) * 2.0F) : Ui.mix(0xFFFF4040, 0xFFFFD45A, ratio * 2.0F);
		}
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	/**
	 * Another living, non-invisible player within range that you have a clear line of sight to.
	 * Mobs count too when "Mobs too" is on.
	 */
	public static boolean visible(LivingEntity entity) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null || entity == minecraft.player || !entity.isAlive() || entity.isSpectator()) {
			return false;
		}
		if (!(entity instanceof Player) && !(ClientConfig.get().mobsToo && entity instanceof Mob)) {
			return false;
		}
		if (entity.isInvisibleTo(minecraft.player) || entity.distanceToSqr(minecraft.player) > RANGE * RANGE) {
			return false;
		}
		long tick = minecraft.level.getGameTime();
		if (tick != sightTick) {
			sight.clear();
			sightTick = tick;
		}
		return sight.computeIfAbsent(entity.getId(), id -> minecraft.player.hasLineOfSight(entity));
	}
}
