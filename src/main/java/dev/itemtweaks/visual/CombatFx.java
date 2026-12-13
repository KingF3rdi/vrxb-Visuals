package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.Iterator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/** The hit marker around the crosshair and the damage numbers that float off whoever gets hurt. */
public final class CombatFx {
	private static final long MARKER_MILLIS = 320L;
	private static final long NUMBER_MILLIS = 1000L;
	private static final double RANGE = 24.0;
	private static final Map<Integer, Float> health = new HashMap<>();
	private static final List<Popup> popups = new ArrayList<>();

	private CombatFx() {
	}

	public static void tick(Minecraft minecraft) {
		if (minecraft.level == null || minecraft.player == null) {
			health.clear();
			popups.clear();
			return;
		}
		if (!ClientConfig.get().damageNumbers) {
			health.clear();
			return;
		}
		Map<Integer, Float> seen = new HashMap<>();
		for (Entity entity : minecraft.level.entitiesForRendering()) {
			if (!(entity instanceof LivingEntity living) || entity == minecraft.player || !living.isAlive()) {
				continue;
			}
			if (living.distanceToSqr(minecraft.player) > RANGE * RANGE) {
				continue;
			}
			if (living instanceof Player player ? !Outlines.visible(player) : living.isInvisible()) {
				continue;
			}
			float now = living.getHealth() + living.getAbsorptionAmount();
			Float before = health.get(living.getId());
			if (before != null && before - now >= 0.5F) {
				Vec3 at = living.position().add(
					(living.getRandom().nextDouble() - 0.5) * living.getBbWidth(),
					living.getBbHeight() * (0.65 + living.getRandom().nextDouble() * 0.3),
					(living.getRandom().nextDouble() - 0.5) * living.getBbWidth()
				);
				popups.add(new Popup(at, before - now, System.currentTimeMillis()));
			}
			seen.put(living.getId(), now);
		}
		health.clear();
		health.putAll(seen);
		if (popups.size() > 40) {
			popups.subList(0, popups.size() - 40).clear();
		}
	}

	public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.options.hideGui || minecraft.player == null) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		float zoom = Ui.zoom();
		graphics.pose().pushMatrix();
		graphics.pose().scale(zoom, zoom);
		if (config.damageNumbers) {
			renderNumbers(graphics);
		}
		if (config.hitMarker && minecraft.options.getCameraType().isFirstPerson()) {
			renderMarker(graphics, config);
		}
		graphics.pose().popMatrix();
	}

	private static void renderNumbers(GuiGraphics graphics) {
		long now = System.currentTimeMillis();
		int width = Math.round(graphics.guiWidth() / Ui.zoom());
		int height = Math.round(graphics.guiHeight() / Ui.zoom());
		Iterator<Popup> iterator = popups.iterator();
		while (iterator.hasNext()) {
			Popup popup = iterator.next();
			long age = now - popup.bornAt;
			if (age > NUMBER_MILLIS) {
				iterator.remove();
				continue;
			}
			float t = age / (float) NUMBER_MILLIS;
			Vec3 at = popup.at.add(0.0, t * 0.6, 0.0);
			float[] screen = Projection.toGui(at, width, height);
			if (screen == null) {
				continue;
			}
			float alpha = t < 0.7F ? 1.0F : 1.0F - (t - 0.7F) / 0.3F;
			float pop = Mth.clamp(age / 120.0F, 0.0F, 1.0F);
			float scale = Mth.clamp(6.0F / screen[2], 0.55F, 1.3F) * (1.0F + (1.0F - pop) * 0.6F);
			int color = popup.amount >= 6.0F ? 0xFFFF4040 : popup.amount >= 3.0F ? 0xFFFF8A3D : 0xFFFFD45A;
			Component text = Ui.bold(String.format(Locale.ROOT, popup.amount % 1.0F == 0.0F ? "%.0f" : "%.1f", popup.amount));
			int textW = Ui.width(text);
			graphics.pose().pushMatrix();
			graphics.pose().translate(screen[0], screen[1]);
			graphics.pose().scale(scale, scale);
			graphics.drawString(Minecraft.getInstance().font, text, -textW / 2, -4, Ui.fade(color, alpha), true);
			graphics.pose().popMatrix();
		}
	}

	private static void renderMarker(GuiGraphics graphics, ClientConfig config) {
		long age = Combat.targetAge();
		if (age < 0L || age > MARKER_MILLIS) {
			return;
		}
		float t = age / (float) MARKER_MILLIS;
		float out = 1.0F - (1.0F - t) * (1.0F - t);
		float alpha = 1.0F - t * t;
		int color = Ui.fade(0xFF000000 | config.targetColor, alpha);
		float cx = graphics.guiWidth() / Ui.zoom() / 2.0F;
		float cy = graphics.guiHeight() / Ui.zoom() / 2.0F;
		float gap = 3.0F + out * 3.0F;
		for (int i = 0; i < 4; i++) {
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, cy);
			graphics.pose().rotate((float) Math.toRadians(45 + i * 90));
			graphics.pose().translate(gap, 0.0F);
			Ui.round(graphics, 0, 0, 4, 1, 0.5F, color);
			graphics.pose().popMatrix();
		}
	}

	private record Popup(Vec3 at, float amount, long bornAt) {
	}
}
