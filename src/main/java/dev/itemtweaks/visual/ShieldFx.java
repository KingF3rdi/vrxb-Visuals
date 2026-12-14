package dev.itemtweaks.visual;

import java.util.HashMap;
import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Colors a shield by what it is doing. Raising it again clears the disabled state, so a practice bot
 * that is already blocking shows as blocking instead of staying broken.
 */
public final class ShieldFx {
	public enum State {
		READY, BLOCKING, DISABLED
	}

	private static final Map<Integer, Long> brokenUntil = new HashMap<>();

	private ShieldFx() {
	}

	public static void markBroken(LivingEntity entity) {
		brokenUntil.put(entity.getId(), System.currentTimeMillis() + 5000L);
	}

	/** The shield-break sound has a position, not an entity. The closest shield holder is the one that broke. */
	public static void markNearest(double x, double y, double z) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}
		LivingEntity nearest = null;
		double best = 16.0;
		for (var entity : minecraft.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living)) {
				continue;
			}
			boolean holds = living.getMainHandItem().is(Items.SHIELD) || living.getOffhandItem().is(Items.SHIELD);
			if (!holds) {
				continue;
			}
			double distance = living.distanceToSqr(x, y, z);
			if (distance < best) {
				best = distance;
				nearest = living;
			}
		}
		if (nearest != null) {
			markBroken(nearest);
		}
	}

	public static State state(LivingEntity entity) {
		boolean blocking = entity.isUsingItem() && entity.getUseItem().is(Items.SHIELD);
		if (blocking) {
			brokenUntil.remove(entity.getId());
			return State.BLOCKING;
		}
		if (entity instanceof Player player && player.getCooldowns().isOnCooldown(new ItemStack(Items.SHIELD))) {
			return State.DISABLED;
		}
		Long until = brokenUntil.get(entity.getId());
		if (until != null && System.currentTimeMillis() < until) {
			return State.DISABLED;
		}
		return State.READY;
	}

	public static int color(State state) {
		ClientConfig config = ClientConfig.get();
		int rgb = switch (state) {
			case BLOCKING -> config.shieldBlocking;
			case DISABLED -> config.shieldDisabled;
			default -> config.shieldReady;
		};
		return 0xFF000000 | (rgb & 0xFFFFFF);
	}

	public static boolean show(LivingEntity entity) {
		ClientConfig config = ClientConfig.get();
		if (!config.shieldStatus) {
			return false;
		}
		Minecraft minecraft = Minecraft.getInstance();
		return !config.shieldOnlyMine || entity == minecraft.player;
	}

	/** A light tint on the face, and a bright rim with a short halo when glow is on. */
	public static void overlay(LivingEntity entity, ItemStack stack, PoseStack pose, SubmitNodeCollector collector) {
		if (!(stack.getItem() instanceof ShieldItem) || !show(entity)) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		int rgb = color(state(entity));
		int alpha = Math.round(255 * config.shieldOpacity);
		int hot = Ui.mix(0xFF000000 | (rgb & 0xFFFFFF), 0xFFFFFFFF, 0.42F);
		collector.submitCustomGeometry(pose, RenderTypes.debugQuads(), (poseStack, buffer) -> {
			plate(poseStack, buffer, 0.30F, 0.025F, Ui.withAlpha(rgb, Math.max(36, alpha / 2)));
			frame(poseStack, buffer, 0.36F, 0.05F, 0.032F, Ui.withAlpha(hot, 235));
			if (config.shieldGlow) {
				frame(poseStack, buffer, 0.52F, 0.08F, 0.022F, Ui.withAlpha(rgb, Math.max(170, alpha)));
				frame(poseStack, buffer, 0.72F, 0.11F, 0.014F, Ui.withAlpha(rgb, Math.max(110, alpha / 2)));
				frame(poseStack, buffer, 0.96F, 0.13F, 0.006F, Ui.withAlpha(rgb, Math.max(60, alpha / 4)));
			}
		});
	}

	private static void frame(PoseStack.Pose pose, VertexConsumer buffer, float half, float thickness, float z, int color) {
		float inner = Math.max(0.0F, half - thickness);
		bar(pose, buffer, -half, inner, half, half, z, color);
		bar(pose, buffer, -half, -half, half, -inner, z, color);
		bar(pose, buffer, -half, -inner, -inner, inner, z, color);
		bar(pose, buffer, inner, -inner, half, inner, z, color);
	}

	private static void bar(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float x1, float y1, float z, int color) {
		buffer.addVertex(pose, x0, y0, z).setColor(color);
		buffer.addVertex(pose, x1, y0, z).setColor(color);
		buffer.addVertex(pose, x1, y1, z).setColor(color);
		buffer.addVertex(pose, x0, y1, z).setColor(color);
	}

	private static void plate(PoseStack.Pose pose, VertexConsumer buffer, float half, float z, int color) {
		bar(pose, buffer, -half, -half, half, half, z, color);
	}
}
