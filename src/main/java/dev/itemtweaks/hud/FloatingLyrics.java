package dev.itemtweaks.hud;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;
import java.util.function.Function;

import net.minecraft.client.Camera;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.music.Lyrics;
import dev.itemtweaks.music.Music;
import dev.itemtweaks.music.Track;
import dev.itemtweaks.visual.Projection;

/**
 * Each new lyric line pops up and fades out when the next one starts. It either floats on the screen,
 * stays pinned in the world where it started, or hangs in the sky in the direction you were looking.
 */
public final class FloatingLyrics {
	public static final int SCREEN = 0;
	public static final int WORLD = 1;
	public static final int SKY = 2;
	public static final int FLOOR = 3;
	public static final String[] MODES = {"On screen", "Pinned in world", "On the sky", "On the floor"};
	private static final long FADE_IN = 260L;
	private static final long FADE_OUT = 520L;
	private static final double SKY_DISTANCE = 400.0;
	private static final Random RANDOM = new Random();
	private static final List<Floating> lines = new ArrayList<>();
	private static String trackKey = "";
	private static int lastIndex = Integer.MIN_VALUE;
	private static float lastX = -1.0F;
	private static float lastY = -1.0F;
	private static float lastYaw = Float.NaN;

	private FloatingLyrics() {
	}

	/** Draws in vrxb's own UI size (Ui.zoom), so it looks the same at every GUI scale. */
	public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		float zoom = dev.itemtweaks.client.ui.Ui.zoom();
		graphics.pose().pushMatrix();
		graphics.pose().scale(zoom, zoom);
		try {
			renderZoomed(graphics, deltaTracker, Math.round(graphics.guiWidth() / zoom), Math.round(graphics.guiHeight() / zoom));
		} finally {
			graphics.pose().popMatrix();
		}
	}

	private static void renderZoomed(GuiGraphics graphics, DeltaTracker deltaTracker, int zoomW, int zoomH) {
		Minecraft minecraft = Minecraft.getInstance();
		ClientConfig config = ClientConfig.get();
		long now = System.currentTimeMillis();
		Track track = Music.track();
		Lyrics lyrics = Music.lyrics();
		boolean menuOpen = minecraft.screen != null && !(minecraft.screen instanceof net.minecraft.client.gui.screens.ChatScreen);
		boolean active = config.music && config.floatingLyrics && track.hasSong() && !lyrics.isEmpty() && !minecraft.options.hideGui && !menuOpen;

		if (!track.key().equals(trackKey)) {
			trackKey = track.key();
			lastIndex = Integer.MIN_VALUE;
			fadeAll(now);
		}
		if (!active || !track.playing()) {
			fadeAll(now);
		} else {
			long position = track.positionNow();
			int index = lyrics.indexAt(position);
			if (index != lastIndex) {
				lastIndex = index;
				fadeAll(now);
				Lyrics.Line line = lyrics.line(index);
				if (line != null && !line.text().isBlank()) {
					spawn(minecraft, config.lyricMode, index, line.text(), now);
				}
			}
		}

		Font font = minecraft.font;
		Function<String, Component> styler = LyricText.styler();
		float baseScale = (config.lyricFont == 2 ? 2.0F : 1.0F) * config.lyricSize;
		int w = zoomW;
		int h = zoomH;
		// sung part white, the rest a pale tint of the accent (no saturated color on the text)
		int done = 0xFFFFFFFF;
		int todo = Ui.mix(Widgets.accent(), 0xFFFFFFFF, 0.6F);
		Iterator<Floating> iterator = lines.iterator();
		while (iterator.hasNext()) {
			Floating floating = iterator.next();
			float in = Mth.clamp((now - floating.bornAt) / (float) FADE_IN, 0.0F, 1.0F);
			float out = floating.diesAt < 0 ? 1.0F : 1.0F - Mth.clamp((now - floating.diesAt) / (float) FADE_OUT, 0.0F, 1.0F);
			if (out <= 0.0F) {
				iterator.remove();
				continue;
			}
			float alpha = Math.min(in, out);
			if (alpha < 0.04F || floating.floor) {
				continue; // floor lines are drawn in the world pass (renderWorld)
			}
			float progress = floating.diesAt >= 0 ? 1.0F : lyrics.progress(floating.index, track.positionNow(), track.durationMs());
			int textW = font.width(styler.apply(floating.text));
			float rise = (1.0F - in) * 6.0F + (1.0F - out) * -8.0F;
			float cx;
			float cy;
			float scale = baseScale;
			if (floating.world != null) {
				Camera camera = minecraft.gameRenderer.getMainCamera();
				Vec3 at = floating.sky ? camera.position().add(floating.world.scale(SKY_DISTANCE)) : floating.world;
				float[] screen = Projection.toGui(at, w, h);
				if (screen == null) {
					continue;
				}
				if (!floating.sky) {
					scale *= Mth.clamp(7.0F / screen[2], 0.35F, 1.6F);
				}
				cx = screen[0];
				cy = screen[1] + rise;
			} else {
				float half = textW * scale / 2.0F + 8.0F;
				cx = Mth.clamp(floating.x * w, half, Math.max(half, w - half));
				cy = floating.y * h + rise;
			}
			graphics.pose().pushMatrix();
			graphics.pose().translate(cx, cy);
			graphics.pose().scale(scale, scale);
			LyricText.karaoke(graphics, font, styler, floating.text, 0, -4, progress, Ui.fade(done, alpha), Ui.fade(todo, alpha * 0.92F));
			graphics.pose().popMatrix();
		}
	}

	private static void spawn(Minecraft minecraft, int mode, int index, String text, long now) {
		Camera camera = minecraft.gameRenderer.getMainCamera();
		if (mode == FLOOR && minecraft.level != null) {
			float yaw = camera.yRot() + (RANDOM.nextFloat() - 0.5F) * 24.0F;
			Vec3 ahead = camera.position().add(Vec3.directionFromRotation(0.0F, yaw).scale(3.5 + RANDOM.nextDouble() * 1.5));
			// lies on the first surface under that spot, so it stays put on the ground while you look around
			net.minecraft.world.phys.BlockHitResult ground = minecraft.level.clip(new net.minecraft.world.level.ClipContext(ahead, ahead.add(0.0, -8.0, 0.0),
					net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.ANY, minecraft.player));
			Vec3 at = ground.getType() == net.minecraft.world.phys.HitResult.Type.MISS ? ahead.add(0.0, -1.6, 0.0) : ground.getLocation();
			Floating floating = new Floating(index, text, at.add(0.0, 0.03, 0.0), false, now);
			floating.floor = true;
			floating.yaw = camera.yRot();
			lines.add(floating);
			return;
		}
		if (mode == WORLD || mode == SKY) {
			float yaw = camera.yRot();
			float offset = 0.0F;
			for (int attempt = 0; attempt < 6; attempt++) {
				offset = (RANDOM.nextFloat() - 0.5F) * 60.0F;
				if (Float.isNaN(lastYaw) || Math.abs(Mth.wrapDegrees(yaw + offset - lastYaw)) > 14.0F) {
					break;
				}
			}
			lastYaw = yaw + offset;
			if (mode == SKY) {
				float pitch = -(18.0F + RANDOM.nextFloat() * 20.0F);
				lines.add(new Floating(index, text, Vec3.directionFromRotation(pitch, yaw + offset), true, now));
			} else {
				Vec3 flat = Vec3.directionFromRotation(0.0F, yaw + offset);
				double distance = 6.0 + RANDOM.nextDouble() * 3.0;
				Vec3 at = camera.position().add(flat.scale(distance)).add(0.0, 1.2 + RANDOM.nextDouble() * 1.4, 0.0);
				lines.add(new Floating(index, text, at, false, now));
			}
			return;
		}
		float x = 0.5F;
		float y = 0.3F;
		for (int attempt = 0; attempt < 8; attempt++) {
			x = 0.2F + RANDOM.nextFloat() * 0.6F;
			y = 0.13F + RANDOM.nextFloat() * 0.3F;
			boolean nearCrosshair = Math.abs(x - 0.5F) < 0.14F && y > 0.36F;
			boolean nearLast = lastX >= 0.0F && Math.abs(x - lastX) < 0.22F && Math.abs(y - lastY) < 0.1F;
			if (!nearCrosshair && !nearLast) {
				break;
			}
		}
		lastX = x;
		lastY = y;
		lines.add(new Floating(index, text, x, y, now));
	}

	/** Floor lines: real text in the world, flat on the ground, the sung part white. */
	public static void renderWorld(net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext context) {
		if (lines.isEmpty() || context.consumers() == null) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		ClientConfig config = ClientConfig.get();
		Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
		long now = System.currentTimeMillis();
		Track track = Music.track();
		Lyrics lyrics = Music.lyrics();
		Font font = minecraft.font;
		float size = 0.05F * config.lyricSize;
		for (Floating floating : lines) {
			if (!floating.floor) {
				continue;
			}
			float in = Mth.clamp((now - floating.bornAt) / (float) FADE_IN, 0.0F, 1.0F);
			float out = floating.diesAt < 0 ? 1.0F : 1.0F - Mth.clamp((now - floating.diesAt) / (float) FADE_OUT, 0.0F, 1.0F);
			float alpha = Math.min(in, out);
			if (alpha < 0.1F) {
				continue;
			}
			float progress = floating.diesAt >= 0 ? 1.0F : lyrics.progress(floating.index, track.positionNow(), track.durationMs());
			float yaw = (float) Math.toRadians(floating.yaw);
			// x runs to your right, text "down" runs back toward you, the text face looks up
			float rx = -Mth.cos(yaw);
			float rz = -Mth.sin(yaw);
			float fx = -Mth.sin(yaw);
			float fz = Mth.cos(yaw);
			Vec3 d = floating.world.subtract(camera);
			org.joml.Matrix4f matrix = new org.joml.Matrix4f(context.matrices().last().pose()).mul(new org.joml.Matrix4f(
				rx * size, 0.0F, rz * size, 0.0F,
				-fx * size, 0.0F, -fz * size, 0.0F,
				0.0F, size, 0.0F, 0.0F,
				(float) d.x, (float) d.y, (float) d.z, 1.0F));
			int sung = Math.round(floating.text.length() * Mth.clamp(progress, 0.0F, 1.0F));
			String done = floating.text.substring(0, sung);
			String rest = floating.text.substring(sung);
			float x = -font.width(floating.text) / 2.0F;
			float y = -4.0F - (1.0F - in) * 4.0F;
			int a = Math.round(alpha * 255) << 24;
			font.drawInBatch(done, x, y, a | 0xFFFFFF, true, matrix, context.consumers(), Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
			font.drawInBatch(rest, x + font.width(done), y, a | (Ui.mix(Widgets.accent(), 0xFFFFFFFF, 0.6F) & 0xFFFFFF), true, matrix, context.consumers(), Font.DisplayMode.POLYGON_OFFSET, 0, 0xF000F0);
		}
	}

	private static void fadeAll(long now) {
		for (Floating floating : lines) {
			if (floating.diesAt < 0) {
				floating.diesAt = now;
			}
		}
	}

	private static final class Floating {
		final int index;
		final String text;
		final float x;
		final float y;
		/** A world position, or a direction from the camera when {@link #sky} is set. */
		final Vec3 world;
		final boolean sky;
		final long bornAt;
		long diesAt = -1L;
		/** Lies flat on the ground at {@link #world}, facing the way you looked (yaw) when it appeared. */
		boolean floor;
		float yaw;

		Floating(int index, String text, float x, float y, long bornAt) {
			this.index = index;
			this.text = text;
			this.x = x;
			this.y = y;
			this.world = null;
			this.sky = false;
			this.bornAt = bornAt;
		}

		Floating(int index, String text, Vec3 world, boolean sky, long bornAt) {
			this.index = index;
			this.text = text;
			this.x = 0.5F;
			this.y = 0.3F;
			this.world = world;
			this.sky = sky;
			this.bornAt = bornAt;
		}
	}
}
