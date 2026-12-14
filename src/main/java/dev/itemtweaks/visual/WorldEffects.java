package dev.itemtweaks.visual;

import net.minecraft.client.Minecraft;
import net.minecraft.core.particles.ParticleTypes;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.rendertype.RenderTypes;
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
		WorldRenderEvents.AFTER_ENTITIES.register(WorldEffects::renderTarget);
		WorldRenderEvents.AFTER_ENTITIES.register(KillFx::render);
		WorldRenderEvents.AFTER_ENTITIES.register(dev.itemtweaks.hud.FloatingLyrics::renderWorld);
	}

	private static void renderTarget(WorldRenderContext context) {
		if (boxFailed) {
			return;
		}
		try {
			ClientConfig config = ClientConfig.get();
			LivingEntity target = config.targetBox ? Combat.target() : null;
			VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugQuads());
			PoseStack.Pose pose = context.matrices().last();
			if (config.hitboxes) {
				renderHitboxes(buffer, pose, target);
			}
			if (target != null) {
				renderTargetBox(buffer, pose, target);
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

	private static void renderHitboxes(VertexConsumer buffer, PoseStack.Pose pose, LivingEntity target) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.level == null) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
		int[] colors = BoxFx.colors(config.hitboxMode, config.hitboxColor, config.hitboxSecondary, config.glowSpeed);
		float opacity = Mth.clamp(config.hitboxOpacity, 0.0F, 1.0F);
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity player) || player == target || !Outlines.visible(player)) {
				continue;
			}
			float distance = (float) Math.sqrt(player.distanceToSqr(minecraft.player));
			float fade = Mth.clamp(1.2F - distance / 64.0F, 0.35F, 1.0F);
			AABB box = lerpedBox(player).inflate(0.01).move(camera.scale(-1.0));
			float pop = player instanceof Player popper ? Combat.popFlash(popper) : 0.0F;
			int top = pop > 0.0F ? BoxFx.mix(colors[0], 0xFFD45A, pop) : colors[0];
			int bottom = pop > 0.0F ? BoxFx.mix(colors[1], 0xFFD45A, pop) : colors[1];
			BoxFx.draw(buffer, pose, box, new BoxFx.Look(4.0F + config.hitboxThickness * 8.0F, 6.0F + config.hitboxGlow * 14.0F,
				0.9F * fade * opacity, 0.3F * config.hitboxGlow * fade * opacity, config.hitboxFill * fade, config.hitboxStyle == 1, top, bottom));
		}
	}

	private static void renderTargetBox(VertexConsumer buffer, PoseStack.Pose pose, LivingEntity target) {
		long age = Combat.targetAge();
		float snap = ClientConfig.get().animations ? Mth.clamp(1.0F - age / 160.0F, 0.0F, 1.0F) : 0.0F;
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		AABB box = lerpedBox(target).inflate(0.03 + snap * 0.04).move(camera.scale(-1.0));
		float fade = age < Combat.TARGET_MILLIS - 600L ? 1.0F : (Combat.TARGET_MILLIS - age) / 600.0F;
		float hurt = target.hurtTime > 0 ? target.hurtTime / 10.0F : 0.0F;
		int rgb = ClientConfig.get().targetColor;
		int hot = Ui.mix(0xFF000000 | rgb, 0xFFFFE0A0, hurt * 0.55F) & 0xFFFFFF;
		BoxFx.draw(buffer, pose, box, new BoxFx.Look(4.0F + hurt * 1.5F, 12.0F + hurt * 4.0F, 0.95F * fade, 0.35F * fade, 0.04F * fade,
			ClientConfig.get().hitboxStyle == 1, hot, hot));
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
