package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Which players get an outline or a hitbox. Only players you can actually see qualify, so neither works through walls
 * or on invisible players. Only the nearest few (Max players, 10 by default) get one: in a crowd that keeps the line of
 * sight checks and the glow drawing cheap. The pick is made once per tick, every frame after that is a set lookup.
 */
public final class Outlines {
	private static final double RANGE = 64.0;
	private static final Set<Integer> chosen = new HashSet<>();
	private static long chosenTick = Long.MIN_VALUE;
	private static Object chosenLevel;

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

	/** One of the nearest players (mobs too when "Mobs too" is on) that you have a clear line of sight to. */
	public static boolean visible(LivingEntity entity) {
		refresh();
		return chosen.contains(entity.getId());
	}

	private static void refresh() {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.level == null) {
			chosen.clear();
			return;
		}
		long tick = minecraft.level.getGameTime();
		if (tick == chosenTick && chosenLevel == minecraft.level) {
			return;
		}
		chosenTick = tick;
		chosenLevel = minecraft.level;
		chosen.clear();
		List<LivingEntity> near = new ArrayList<>();
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (entity instanceof LivingEntity living && qualifies(minecraft, living)) {
				near.add(living);
			}
		}
		near.sort(Comparator.comparingDouble(living -> living.distanceToSqr(minecraft.player)));
		int limit = Mth.clamp(ClientConfig.get().glowLimit, 1, 32);
		for (LivingEntity living : near) {
			if (chosen.size() >= limit) {
				break;
			}
			if (minecraft.player.hasLineOfSight(living)) { // the expensive part, only for the nearest ones
				chosen.add(living.getId());
			}
		}
	}

	private static boolean qualifies(Minecraft minecraft, LivingEntity entity) {
		if (entity == minecraft.player || !entity.isAlive() || entity.isSpectator()) {
			return false;
		}
		if (!(entity instanceof Player) && !(ClientConfig.get().mobsToo && entity instanceof Mob)) {
			return false;
		}
		return !entity.isInvisibleTo(minecraft.player) && entity.distanceToSqr(minecraft.player) <= RANGE * RANGE;
	}
}
