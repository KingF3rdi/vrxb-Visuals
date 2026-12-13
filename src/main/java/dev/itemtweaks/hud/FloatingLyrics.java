package dev.itemtweaks.hud;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Random;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.music.Lyrics;
import dev.itemtweaks.music.Music;
import dev.itemtweaks.music.Track;

/** Each new lyric line pops up somewhere in the upper half of the screen and fades out when the next one starts. */
public final class FloatingLyrics {
	private static final long FADE_IN = 260L;
	private static final long FADE_OUT = 520L;
	private static final Random RANDOM = new Random();
	private static final List<Floating> lines = new ArrayList<>();
	private static String trackKey = "";
	private static int lastIndex = Integer.MIN_VALUE;
	private static float lastX = -1.0F;
	private static float lastY = -1.0F;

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
		boolean active = config.music && config.floatingLyrics && track.hasSong() && !lyrics.isEmpty() && !minecraft.options.hideGui && !(minecraft.screen instanceof dev.itemtweaks.screen.HudMenuScreen);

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
					spawn(index, line.text(), now);
				}
			}
		}

		Font font = minecraft.font;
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
			int textW = font.width(Ui.lyric(floating.text));
			int cx = Mth.clamp(Math.round(floating.x * w), textW / 2 + 8, Math.max(textW / 2 + 8, w - textW / 2 - 8));
			float rise = (1.0F - in) * 6.0F + (1.0F - out) * -8.0F;
			int cy = Math.round(floating.y * h + rise);
			LyricText.karaoke(graphics, font, Ui::lyric, floating.text, cx, cy, progress, Ui.fade(done, alpha), Ui.fade(0xFFF5F6FA, alpha * 0.92F));
		}
	}

	private static void spawn(int index, String text, long now) {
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
		final long bornAt;
		long diesAt = -1L;

		Floating(int index, String text, float x, float y, long bornAt) {
			this.index = index;
			this.text = text;
			this.x = x;
			this.y = y;
			this.bornAt = bornAt;
		}
	}
}
