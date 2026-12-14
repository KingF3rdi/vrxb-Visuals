package dev.itemtweaks.visual;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.gizmos.GizmoStyle;
import net.minecraft.gizmos.Gizmos;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderEvents;

import dev.itemtweaks.ItemTweaks;
import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/** The glowing box around whoever you are fighting, and the sparkle trail behind you. */
public final class WorldEffects {
	private static boolean boxFailed;

	private WorldEffects() {
	}

	public static void register() {
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(WorldEffects::renderTarget);
		WorldRenderEvents.BEFORE_DEBUG_RENDER.register(KillFx::render);
	}

	private static void renderTarget(WorldRenderContext context) {
		if (boxFailed) {
			return;
		}
		try {
			ClientConfig config = ClientConfig.get();
			LivingEntity target = config.targetBox ? Combat.target() : null;
			if (config.hitboxes) {
				renderHitboxes(target);
			}
			if (target != null) {
				renderTargetBox(target);
			}
		} catch (Throwable throwable) {
			boxFailed = true;
			ItemTweaks.LOGGER.error("Hitboxes were turned off because world rendering failed", throwable);
		}
	}

	private static AABB lerpedBox(LivingEntity entity) {
		float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
		return entity.getBoundingBox().move(entity.getPosition(partial).subtract(entity.position()));
	}

	private static void renderHitboxes(LivingEntity target) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		int rgb = config.hitboxColor;
		float glow = config.hitboxGlow;
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity player) || player == target || !Outlines.visible(player)) {
				continue;
			}
			float distance = (float) Math.sqrt(player.distanceToSqr(minecraft.player));
			float fade = Mth.clamp(1.2F - distance / 64.0F, 0.35F, 1.0F);
			AABB box = lerpedBox(player).inflate(0.015);
			float pop = player instanceof Player popper ? Combat.popFlash(popper) : 0.0F;
			int color = pop > 0.0F ? Ui.mix(0xFF000000 | rgb, 0xFFFFD45A, pop) & 0xFFFFFF : rgb;
			float width = 1.05F + config.hitboxThickness * 1.15F;
			if (glow > 0.02F) {
				float halo = width + 2.2F + glow * 8.0F;
				Gizmos.cuboid(box, GizmoStyle.stroke(Ui.withAlpha(color, Math.round((28.0F + 70.0F * glow) * fade)), halo));
			}
			Gizmos.cuboid(box, GizmoStyle.stroke(Ui.withAlpha(color, Math.round(150.0F * fade)), width));
			Gizmos.cuboid(box, GizmoStyle.stroke(Ui.withAlpha(0xFFFFFF, Math.round(70.0F * fade)), Math.max(0.6F, width * 0.35F)));
		}
	}

	private static void renderTargetBox(LivingEntity target) {
		long age = Combat.targetAge();
		float snap = ClientConfig.get().animations ? Mth.clamp(1.0F - age / 160.0F, 0.0F, 1.0F) : 0.0F;
		AABB box = lerpedBox(target).inflate(0.03 + snap * 0.04);
		float fade = age < Combat.TARGET_MILLIS - 600L ? 1.0F : (Combat.TARGET_MILLIS - age) / 600.0F;
		float hurt = target.hurtTime > 0 ? target.hurtTime / 10.0F : 0.0F;
		int rgb = ClientConfig.get().targetColor;
		int hot = Ui.mix(0xFF000000 | rgb, 0xFFFFE0A0, hurt * 0.55F) & 0xFFFFFF;
		Gizmos.cuboid(box, GizmoStyle.stroke(Ui.withAlpha(hot, Math.round(55.0F * fade)), 7.0F + hurt * 2.0F));
		Gizmos.cuboid(box, GizmoStyle.stroke(Ui.withAlpha(hot, Math.round(150.0F * fade)), 1.15F + hurt * 0.4F));
		Gizmos.cuboid(box, GizmoStyle.stroke(Ui.withAlpha(0xFFFFFF, Math.round(80.0F * fade)), 0.45F));
	}

	public static void tick(Minecraft minecraft) {
		if (!ClientConfig.get().trail || minecraft.player == null || minecraft.level == null || minecraft.isPaused()) {
			return;
		}
		var player = minecraft.player;
		Vec3 motion = player.position().subtract(player.xo, player.yo, player.zo);
		if (motion.horizontalDistanceSqr() < 0.0025 && player.onGround()) {
			return;
		}
		for (int i = 0; i < 2; i++) {
			double x = player.xo + (player.getRandom().nextDouble() - 0.5) * 0.5;
			double y = player.yo + 0.1 + player.getRandom().nextDouble() * player.getBbHeight() * 0.8;
			double z = player.zo + (player.getRandom().nextDouble() - 0.5) * 0.5;
			minecraft.level.addParticle(ParticleTypes.END_ROD, x, y, z, -motion.x * 0.05, 0.01 + Mth.nextDouble(player.getRandom(), -0.01, 0.01), -motion.z * 0.05);
		}
	}
}
