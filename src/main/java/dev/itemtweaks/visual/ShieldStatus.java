package dev.itemtweaks.visual;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;

import dev.itemtweaks.config.ClientConfig;

/**
 * Shield status on the held shield: tinted by state (ready, blocking, disabled by an axe), see-through by the
 * opacity setting, and optionally glowing in that color. The renderer draws a shield without knowing who holds it,
 * so the item-in-hand code marks the holder around the draw (push/pop).
 *
 * Your own disabled shield is known from your item cooldown. The server never sends other players' cooldowns,
 * but the shield-break sound plays for everyone nearby, so that marks the closest player for the five seconds an
 * axe disables a shield.
 */
public final class ShieldStatus {
	private static final ThreadLocal<LivingEntity> HOLDER = new ThreadLocal<>();
	private static final Map<UUID, Long> BROKEN_UNTIL = new ConcurrentHashMap<>();
	private static final long DISABLE_MS = 5000L;

	private ShieldStatus() {
	}

	public static LivingEntity push(LivingEntity holder) {
		LivingEntity previous = HOLDER.get();
		HOLDER.set(holder);
		return previous;
	}

	public static void pop(LivingEntity previous) {
		if (previous == null) {
			HOLDER.remove();
		} else {
			HOLDER.set(previous);
		}
	}

	public static void onSound(SoundInstance sound) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null || sound.getIdentifier() == null || !sound.getIdentifier().getPath().equals("item.shield.break")) {
			return;
		}
		LivingEntity nearest = null;
		double best = 4.0 * 4.0;
		for (var entity : minecraft.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity player) || !(isShield(player.getMainHandItem()) || isShield(player.getOffhandItem()))) {
				continue;
			}
			double d = player.distanceToSqr(sound.getX(), sound.getY(), sound.getZ());
			if (d < best) {
				best = d;
				nearest = player;
			}
		}
		if (nearest != null) {
			BROKEN_UNTIL.put(nearest.getUUID(), System.currentTimeMillis() + DISABLE_MS);
		}
	}

	public static boolean isShield(ItemStack stack) {
		return !stack.isEmpty() && (stack.is(Items.SHIELD) || stack.getItem() instanceof ShieldItem);
	}

	private static boolean disabled(LivingEntity holder) {
		if (holder instanceof Player player) {
			for (ItemStack stack : new ItemStack[] {player.getMainHandItem(), player.getOffhandItem()}) {
				if (isShield(stack) && player.getCooldowns().isOnCooldown(stack)) {
					return true;
				}
			}
		}
		Long until = BROKEN_UNTIL.get(holder.getUUID());
		if (until == null) {
			return false;
		}
		if (System.currentTimeMillis() < until) {
			return true;
		}
		BROKEN_UNTIL.remove(holder.getUUID());
		return false;
	}

	/** ARGB tint for the shield being drawn right now, or null to leave it vanilla. */
	public static Integer tint() {
		ClientConfig c = ClientConfig.get();
		LivingEntity holder = HOLDER.get();
		if (!c.shieldStatus || holder == null) {
			return null;
		}
		if (c.shieldOnlyMine && holder != Minecraft.getInstance().player) {
			return null;
		}
		int rgb;
		if (holder.isBlocking()) {
			// raising it again means it works: a bot that blocks right away should not stay red
			BROKEN_UNTIL.remove(holder.getUUID());
			rgb = c.shieldBlocking;
		} else {
			rgb = disabled(holder) ? c.shieldDisabled : c.shieldReady;
		}
		int alpha = Math.max(8, Math.min(255, Math.round(c.shieldOpacity * 255.0F)));
		return (alpha << 24) | (rgb & 0xFFFFFF);
	}

	public static boolean glow() {
		return ClientConfig.get().shieldGlow && tint() != null;
	}
}
