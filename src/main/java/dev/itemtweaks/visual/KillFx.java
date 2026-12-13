package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Kill effect in liquid glass, no particles: where someone you hit dies, a clear glass bubble swells up (bright at
 * its rim, almost invisible in the middle, like a soap bubble) and a thin glass ring ripples out over the ground.
 */
public final class KillFx {
	private static final long DURATION = 800L;
	private static final int LAT = 12;
	private static final int LON = 24;

	private record Burst(Vec3 center, float ground, long born) {
	}

	private static final List<Burst> BURSTS = new ArrayList<>();
	private static int watchId = -1;
	private static Vec3 watchPos = Vec3.ZERO;
	private static float watchHeight;
	private static float watchHealth;

	private KillFx() {
	}

	/** Watches your current target; when it dies (or vanishes nearly dead), a burst starts where it stood. */
	public static void tick(Minecraft minecraft) {
		if (!ClientConfig.get().killEffect || minecraft.level == null) {
			watchId = -1;
			return;
		}
		LivingEntity target = Combat.target();
		if (target != null) {
			watchId = target.getId();
			watchPos = target.position();
			watchHeight = target.getBbHeight();
			watchHealth = target.getHealth();
			return;
		}
		if (watchId < 0) {
			return;
		}
		Entity entity = minecraft.level.getEntity(watchId);
		boolean died = entity instanceof LivingEntity living ? living.isDeadOrDying() : watchHealth <= 4.0F;
		if (died) {
			BURSTS.add(new Burst(watchPos.add(0.0, watchHeight / 2.0, 0.0), (float) watchPos.y, System.currentTimeMillis()));
		}
		watchId = -1;
	}

	public static void render(WorldRenderContext context) {
		if (BURSTS.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
		int rgb = ClientConfig.get().killEffectColor;
		long now = System.currentTimeMillis();
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugQuads());
		PoseStack.Pose pose = context.matrices().last();
		Iterator<Burst> iterator = BURSTS.iterator();
		while (iterator.hasNext()) {
			Burst burst = iterator.next();
			float t = (now - burst.born) / (float) DURATION;
			if (t >= 1.0F) {
				iterator.remove();
				continue;
			}
			float ease = 1.0F - (1.0F - t) * (1.0F - t) * (1.0F - t);
			float fade = (float) Math.pow(1.0F - t, 1.5);
			bubble(buffer, pose, burst.center.subtract(camera), 0.35F + ease * 1.9F, fade, rgb);
			ring(buffer, pose, new Vec3(burst.center.x, burst.ground + 0.04, burst.center.z).subtract(camera),
					0.4F + ease * 3.0F, 0.08F + (1.0F - t) * 0.1F, fade, rgb);
		}
	}

	/** Sphere whose vertices get more opaque and whiter toward the silhouette (fresnel), so it reads as glass. */
	private static void bubble(VertexConsumer buffer, PoseStack.Pose pose, Vec3 c, float r, float fade, int rgb) {
		Vec3 eye = c.scale(-1.0).normalize(); // from the bubble toward the camera
		for (int i = 0; i < LAT; i++) {
			float a0 = (float) (Math.PI * i / LAT);
			float a1 = (float) (Math.PI * (i + 1) / LAT);
			for (int j = 0; j < LON; j++) {
				float b0 = (float) (Math.PI * 2 * j / LON);
				float b1 = (float) (Math.PI * 2 * (j + 1) / LON);
				vertex(buffer, pose, c, r, a0, b0, eye, fade, rgb);
				vertex(buffer, pose, c, r, a1, b0, eye, fade, rgb);
				vertex(buffer, pose, c, r, a1, b1, eye, fade, rgb);
				vertex(buffer, pose, c, r, a0, b1, eye, fade, rgb);
			}
		}
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vec3 c, float r, float lat, float lon, Vec3 eye, float fade, int rgb) {
		float nx = Mth.sin(lat) * Mth.cos(lon);
		float ny = Mth.cos(lat);
		float nz = Mth.sin(lat) * Mth.sin(lon);
		float facing = Math.abs((float) (nx * eye.x + ny * eye.y + nz * eye.z));
		float rim = 1.0F - facing;
		float glint = Math.max(0.0F, ny) * Math.max(0.0F, 1.0F - Math.abs(nx + 0.5F)) * 0.25F; // soft highlight near the top
		int alpha = Math.round(255 * fade * Mth.clamp(0.04F + 0.75F * rim * rim * rim + glint, 0.0F, 1.0F));
		int color = Ui.withAlpha(Ui.mix(0xFF000000 | rgb, 0xFFFFFFFF, Math.min(1.0F, rim * 0.8F + 0.2F)), alpha);
		buffer.addVertex(pose, (float) c.x + nx * r, (float) c.y + ny * r, (float) c.z + nz * r).setColor(color);
	}

	/** Flat glass ring on the ground, brightest at its outer edge. */
	private static void ring(VertexConsumer buffer, PoseStack.Pose pose, Vec3 c, float outer, float width, float fade, int rgb) {
		float inner = Math.max(0.0F, outer - width);
		int edge = Ui.withAlpha(Ui.mix(0xFF000000 | rgb, 0xFFFFFFFF, 0.6F), Math.round(200 * fade));
		int in = Ui.withAlpha(rgb, Math.round(40 * fade));
		for (int j = 0; j < LON * 2; j++) {
			float b0 = (float) (Math.PI * 2 * j / (LON * 2));
			float b1 = (float) (Math.PI * 2 * (j + 1) / (LON * 2));
			buffer.addVertex(pose, (float) c.x + Mth.cos(b0) * inner, (float) c.y, (float) c.z + Mth.sin(b0) * inner).setColor(in);
			buffer.addVertex(pose, (float) c.x + Mth.cos(b0) * outer, (float) c.y, (float) c.z + Mth.sin(b0) * outer).setColor(edge);
			buffer.addVertex(pose, (float) c.x + Mth.cos(b1) * outer, (float) c.y, (float) c.z + Mth.sin(b1) * outer).setColor(edge);
			buffer.addVertex(pose, (float) c.x + Mth.cos(b1) * inner, (float) c.y, (float) c.z + Mth.sin(b1) * inner).setColor(in);
		}
	}

	/** Dev only: start a burst right in front of the player, so the test harness can capture it. */
	public static void testBurst(Vec3 feet) {
		BURSTS.add(new Burst(feet.add(0.0, 0.9, 0.0), (float) feet.y, System.currentTimeMillis() - DURATION / 8));
	}
}
