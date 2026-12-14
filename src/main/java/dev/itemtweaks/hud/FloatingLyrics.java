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
	public static final String[] MODES = {"On screen", "Pinned in world", "On the sky"};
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
		int done = Widgets.accent();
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
			if (alpha < 0.04F) {
				continue;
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
			LyricText.karaoke(graphics, font, styler, floating.text, 0, -4, progress, Ui.fade(done, alpha), Ui.fade(0xFFF5F6FA, alpha * 0.92F));
			graphics.pose().popMatrix();
		}
	}

	private static void spawn(Minecraft minecraft, int mode, int index, String text, long now) {
		Camera camera = minecraft.gameRenderer.getMainCamera();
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
