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
		WorldRenderEvents.AFTER_ENTITIES.register(ShatterFx::render);
		WorldRenderEvents.AFTER_ENTITIES.register(SlashFx::render);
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
			if (!(entity instanceof LivingEntity player) || player == target || !Outlines.visible(player) || ShatterFx.hides(player.getId())) {
				continue;
			}
			float distance = (float) Math.sqrt(player.distanceToSqr(minecraft.player));
			float fade = Mth.clamp(1.2F - distance / 64.0F, 0.35F, 1.0F);
			AABB box = lerpedBox(player).inflate(0.01).move(camera.scale(-1.0));
			float pop = player instanceof Player popper ? Combat.popFlash(popper) : 0.0F;
			float hurt = hurt(player) * 0.3F; // a light flash: a tint, not a red box
			int top = BoxFx.mix(pop > 0.0F ? BoxFx.mix(colors[0], 0xFFD45A, pop) : colors[0], 0xFF5050, hurt);
			int bottom = BoxFx.mix(pop > 0.0F ? BoxFx.mix(colors[1], 0xFFD45A, pop) : colors[1], 0xFF5050, hurt);
			BoxFx.Look look = new BoxFx.Look(4.0F + config.hitboxThickness * 8.0F, 6.0F + config.hitboxGlow * 14.0F,
				0.9F * fade * opacity, 0.3F * config.hitboxGlow * fade * opacity * (1.0F + hurt), (config.hitboxFill + hurt * 0.12F) * fade,
				config.hitboxStyle == 1, top, bottom);
			BoxFx.draw(buffer, pose, box, look);
			vanillaLines(buffer, pose, player, box, look);
		}
	}

	/** 0..1 for the half second after an entity takes damage, when "Damage flash" is on. */
	private static float hurt(LivingEntity entity) {
		return ClientConfig.get().hitboxHurtFlash && entity.hurtTime > 0 ? entity.hurtTime / 10.0F : 0.0F;
	}

	/** What F3+B shows: a red ring at eye height and a blue line where the entity is looking. */
	private static void vanillaLines(VertexConsumer buffer, PoseStack.Pose pose, LivingEntity entity, AABB box, BoxFx.Look look) {
		ClientConfig config = ClientConfig.get();
		if (!config.hitboxEyeLine && !config.hitboxLookLine) {
			return;
		}
		float eye = (float) (box.minY + 0.01 + entity.getEyeHeight());
		BoxFx.Look red = new BoxFx.Look(look.linePx() * 0.55F, look.glowPx() * 0.6F, look.lineAlpha(), look.glowAlpha() * 0.7F, 0.0F, false, 0xFF4A4A, 0xFF4A4A);
		if (config.hitboxEyeLine) {
			org.joml.Vector3f[] ring = {
				new org.joml.Vector3f((float) box.minX, eye, (float) box.minZ), new org.joml.Vector3f((float) box.maxX, eye, (float) box.minZ),
				new org.joml.Vector3f((float) box.maxX, eye, (float) box.maxZ), new org.joml.Vector3f((float) box.minX, eye, (float) box.maxZ)
			};
			for (int i = 0; i < 4; i++) {
				BoxFx.line(buffer, pose, ring[i], ring[(i + 1) % 4], red);
			}
		}
		if (config.hitboxLookLine) {
			float partial = Minecraft.getInstance().getDeltaTracker().getGameTimeDeltaPartialTick(false);
			Vec3 view = entity.getViewVector(partial);
			org.joml.Vector3f from = new org.joml.Vector3f((float) ((box.minX + box.maxX) / 2), eye, (float) ((box.minZ + box.maxZ) / 2));
			org.joml.Vector3f to = new org.joml.Vector3f(from).add((float) view.x * 2.0F, (float) view.y * 2.0F, (float) view.z * 2.0F);
			BoxFx.line(buffer, pose, from, to, new BoxFx.Look(red.linePx(), red.glowPx(), red.lineAlpha(), red.glowAlpha(), 0.0F, false, 0x4A7BFF, 0x4A7BFF));
		}
	}

	private static void renderTargetBox(VertexConsumer buffer, PoseStack.Pose pose, LivingEntity target) {
		long age = Combat.targetAge();
		float snap = ClientConfig.get().animations ? Mth.clamp(1.0F - age / 160.0F, 0.0F, 1.0F) : 0.0F;
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		AABB box = lerpedBox(target).inflate(0.03 + snap * 0.04).move(camera.scale(-1.0));
		float fade = age < Combat.TARGET_MILLIS - 600L ? 1.0F : (Combat.TARGET_MILLIS - age) / 600.0F;
		float hurt = hurt(target);
		int rgb = ClientConfig.get().targetColor;
		int hot = Ui.mix(0xFF000000 | rgb, 0xFFFF6060, hurt * 0.3F) & 0xFFFFFF;
		BoxFx.Look look = new BoxFx.Look(4.0F + hurt * 1.0F, 12.0F + hurt * 3.0F, 0.95F * fade, 0.35F * fade, (0.04F + hurt * 0.08F) * fade,
			ClientConfig.get().hitboxStyle == 1, hot, hot);
		BoxFx.draw(buffer, pose, box, look);
		vanillaLines(buffer, pose, target, box, look);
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
