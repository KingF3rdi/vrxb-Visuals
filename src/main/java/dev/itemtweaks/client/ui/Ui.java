package dev.itemtweaks.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

import dev.itemtweaks.ItemTweaks;

/**
 * Draws in physical pixels so rounded edges stay smooth at every GUI scale.
 */
public final class Ui {
	public static final int SURFACE = 0xE0141218;
	public static final int SURFACE_SOFT = 0xC8141218;
	public static final int TEXT = 0xFFF5F6FA;
	public static final int MUTED = 0xFFA4A8B4;
	public static final int GOOD = 0xFF7CF29A;
	public static final int WARN = 0xFFFFD45A;
	public static final int BAD = 0xFFFF5D5D;

	private static final FontDescription[] BOLD = new FontDescription[4];
	private static final FontDescription[] MEDIUM = new FontDescription[4];
	private static final FontDescription[] LYRIC = new FontDescription[4];
	private static final FontDescription[] CLEAN = new FontDescription[4];

	static {
		for (int i = 0; i < 4; i++) {
			BOLD[i] = new FontDescription.Resource(ItemTweaks.id("bold_" + (i + 1)));
			MEDIUM[i] = new FontDescription.Resource(ItemTweaks.id("medium_" + (i + 1)));
			LYRIC[i] = new FontDescription.Resource(ItemTweaks.id("lyric_" + (i + 1)));
			CLEAN[i] = new FontDescription.Resource(ItemTweaks.id("clean_" + (i + 1)));
		}
	}

	private Ui() {
	}

	public static int scale() {
		return Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
	}

	public static MutableComponent bold(String text) {
		FontDescription font = BOLD[Mth.clamp(scale(), 1, 4) - 1];
		return Component.literal(text).withStyle(style -> style.withFont(font));
	}

	public static MutableComponent medium(String text) {
		FontDescription font = MEDIUM[Mth.clamp(scale(), 1, 4) - 1];
		return Component.literal(text).withStyle(style -> style.withFont(font));
	}

	public static MutableComponent clean(String text) {
		FontDescription font = CLEAN[Mth.clamp(scale(), 1, 4) - 1];
		return Component.literal(text).withStyle(style -> style.withFont(font));
	}

	public static MutableComponent lyric(String text) {
		FontDescription font = LYRIC[Mth.clamp(scale(), 1, 4) - 1];
		return Component.literal(text).withStyle(style -> style.withFont(font));
	}

	/** Draws text in a small scale, for captions under the main font size. */
	public static void small(GuiGraphics graphics, Font font, String text, float x, float y, float scale, int color) {
		graphics.pose().pushMatrix();
		graphics.pose().translate(x, y);
		graphics.pose().scale(scale, scale);
		graphics.drawString(font, text, 0, 0, color, false);
		graphics.pose().popMatrix();
	}

	public static String fit(Font font, String text, int maxWidth) {
		if (text == null) {
			return "";
		}
		if (font.width(text) <= maxWidth) {
			return text;
		}
		String dots = "...";
		int room = Math.max(0, maxWidth - font.width(dots));
		return font.plainSubstrByWidth(text, room).stripTrailing() + dots;
	}

	public static Component fit(java.util.function.Function<String, MutableComponent> style, String text, int maxWidth) {
		String value = text == null ? "" : text;
		if (width(style.apply(value)) <= maxWidth) {
			return style.apply(value);
		}
		int low = 0;
		int high = value.length();
		while (low < high) {
			int mid = (low + high + 1) / 2;
			if (width(style.apply(value.substring(0, mid).stripTrailing() + "...")) <= maxWidth) {
				low = mid;
			} else {
				high = mid - 1;
			}
		}
		return style.apply(value.substring(0, low).stripTrailing() + "...");
	}

	public static int width(Component text) {
		return Minecraft.getInstance().font.width(text);
	}

	public static void text(GuiGraphics graphics, Component text, int x, int y, int color) {
		graphics.drawString(Minecraft.getInstance().font, text, x, y, color, false);
	}

	public static void text(GuiGraphics graphics, Font font, String text, int x, int y, int color, boolean shadow) {
		graphics.drawString(font, text, x, y, color, shadow);
	}

	/** A rounded rectangle in GUI units with an anti-aliased edge. Roundness runs from square to this radius. */
	public static void round(GuiGraphics graphics, int x, int y, int width, int height, float radius, int argb) {
		if (width <= 0 || height <= 0 || (argb >>> 24) == 0) {
			return;
		}
		int s = scale();
		physicalRound(graphics, x * s, y * s, width * s, height * s, corner(radius, width, height) * s, argb, s);
	}

	/**
	 * A panel. Roundness blends the corners from a small radius up to the one this call asked for,
	 * so a menu stays a rounded window and a pill can still become a pill. It never uses half the panel.
	 */
	public static void chip(GuiGraphics graphics, int x, int y, int width, int height, float radius, int argb) {
		dev.itemtweaks.config.ClientConfig config = dev.itemtweaks.config.ClientConfig.get();
		float usedRadius = corner(radius, width, height);
		float glass = config.hudStyle == 0 ? 0.0F : glassAmount();
		int s = scale();
		int alpha = argb >>> 24;
		if (glass > 0.02F) {
			int[] layers = {0x0E, 0x16, 0x22};
			for (int i = 0; i < layers.length; i++) {
				int grow = (layers.length - i) * Math.max(1, s / 2 + 1);
				int shadow = withAlpha(0x000000, Math.round(layers[i] * alpha / 255.0F * glass));
				physicalRound(graphics, x * s - grow, y * s - grow + s, width * s + grow * 2, height * s + grow * 2, usedRadius * s + grow, shadow, s);
			}
		}
		physicalRound(graphics, x * s, y * s, width * s, height * s, usedRadius * s, argb, s);
		if (config.hudStyle == 2 && height > 6 && width > 8) {
			int sheenH = Math.max(2, height / 3);
			int sheen = withAlpha(0xFFFFFF, Math.round(36.0F * alpha / 255.0F));
			physicalRound(graphics, x * s, y * s, width * s, sheenH * s, Math.min(usedRadius, sheenH) * s, sheen, s);
			physicalRound(graphics, x * s + s, y * s, width * s - 2 * s, Math.max(1, s), 0.0F, withAlpha(0xFFFFFF, Math.round(70.0F * alpha / 255.0F)), s);
		} else if (glass > 0.02F) {
			physicalRound(graphics, x * s + s, y * s, width * s - 2 * s, Math.max(1, s / 2), 0.0F, withAlpha(0xFFFFFF, Math.round(0x16 * alpha / 255.0F * glass)), s);
		}
	}

	public static void outlineRound(GuiGraphics graphics, int x, int y, int width, int height, float radius, int argb) {
		int s = scale();
		int t = Math.max(1, s / 2);
		physicalRoundRing(graphics, x * s, y * s, width * s, height * s, corner(radius, width, height) * s, t, argb, s);
	}

	/** 0 on the roundness slider is square. 1 is the radius this shape was drawn with, capped so a panel stays a panel. */
	private static float corner(float designed, int width, int height) {
		float amount = Mth.clamp(dev.itemtweaks.config.ClientConfig.get().hudRoundness, 0.0F, 1.0F);
		float room = Math.min(width, height) / 2.0F;
		if (room <= 2.0F) {
			return Math.min(designed, room);
		}
		float full = Math.min(room, Math.max(designed, Math.min(16.0F, room)));
		return Mth.lerp(amount, 0.0F, full);
	}

	public static void bar(GuiGraphics graphics, int x, int y, int width, float ratio, int track, int fill) {
		round(graphics, x, y, width, 2, 1.0F, track);
		int filled = Math.round(width * Mth.clamp(ratio, 0.0F, 1.0F));
		if (filled > 0) {
			round(graphics, x, y, filled, 2, 1.0F, fill);
		}
	}

	/** Physical-pixel dot, for the bar knob. */
	public static void dot(GuiGraphics graphics, float cx, float cy, float radius, int argb) {
		int s = scale();
		int r = Math.max(1, Math.round(radius * s));
		physicalRound(graphics, Math.round(cx * s) - r, Math.round(cy * s) - r, r * 2, r * 2, r, argb, s);
	}

	public static void heartbeat(GuiGraphics graphics, int x, int y, int color) {
		int s = scale();
		int[][] points = {{0, 4}, {2, 4}, {3, 2}, {5, 7}, {6, 1}, {7, 5}, {8, 4}, {10, 4}};
		begin(graphics, s);
		for (int i = 0; i + 1 < points.length; i++) {
			line(graphics, (x + points[i][0]) * s, (y + points[i][1]) * s, (x + points[i + 1][0]) * s, (y + points[i + 1][1]) * s, Math.max(1, s * 2 / 3), color);
		}
		graphics.pose().popMatrix();
	}

	public static void signal(GuiGraphics graphics, int x, int y, int bars, int on, int off) {
		for (int i = 0; i < 4; i++) {
			int h = 2 + i * 2;
			round(graphics, x + i * 2, y + 8 - h, 1, h, 0.0F, i < bars ? on : off);
		}
	}

	public static void clockIcon(GuiGraphics graphics, int x, int y, int color) {
		int s = scale();
		int size = 8 * s;
		int t = Math.max(1, s * 2 / 3);
		physicalRoundRing(graphics, x * s, y * s, size, size, size / 2.0F, t, color, s);
		begin(graphics, s);
		int cx = x * s + size / 2;
		int cy = y * s + size / 2;
		line(graphics, cx, cy, cx, cy - size / 2 + t * 2, t, color);
		line(graphics, cx, cy, cx + size / 4, cy, t, color);
		graphics.pose().popMatrix();
	}

	/** A triangle pointing right (or left), drawn row by row in physical pixels. */
	public static void triangle(GuiGraphics graphics, float x, float y, float height, boolean left, int color) {
		int s = scale();
		int px = Math.round(x * s);
		int py = Math.round(y * s);
		int ph = Math.max(2, Math.round(height * s));
		float half = ph / 2.0F;
		int full = Math.max(1, Math.round(half * 1.7F));
		begin(graphics, s);
		for (int row = 0; row < ph; row++) {
			int w = Math.max(1, Math.round((half - Math.abs(row + 0.5F - half)) * 1.7F));
			int start = left ? px + full - w : px;
			graphics.fill(start, py + row, start + w, py + row + 1, color);
		}
		graphics.pose().popMatrix();
	}

	/** 0 is the solid default, 1 is fully glassy. */
	public static float glassAmount() {
		dev.itemtweaks.config.ClientConfig config = dev.itemtweaks.config.ClientConfig.get();
		return config.hudGlass ? config.glassAmount : 0.0F;
	}

	/** The HUD background. The slider fades it from solid to see-through. */
	public static int glass() {
		return glass(0x101016);
	}

	public static int glass(int rgb) {
		dev.itemtweaks.config.ClientConfig config = dev.itemtweaks.config.ClientConfig.get();
		if (!config.hudGlass) {
			return 0;
		}
		int solid = config.hudStyle == 2 ? 168 : 242;
		int glassy = Math.round(255 * (config.hudStyle == 2 ? Math.min(config.hudOpacity, 0.46F) : config.hudOpacity));
		float amount = config.hudStyle == 0 ? 0.0F : config.glassAmount;
		int alpha = Math.round(Mth.lerp(amount, solid, glassy));
		return withAlpha(rgb, alpha);
	}

	public static int withAlpha(int rgb, int alpha) {
		return (Mth.clamp(alpha, 0, 255) << 24) | (rgb & 0xFFFFFF);
	}

	public static int fade(int argb, float amount) {
		int alpha = Math.round((argb >>> 24) * Mth.clamp(amount, 0.0F, 1.0F));
		return (alpha << 24) | (argb & 0xFFFFFF);
	}

	public static int mix(int from, int to, float amount) {
		float t = Mth.clamp(amount, 0.0F, 1.0F);
		int a = Math.round(((from >>> 24) & 0xFF) + ((((to >>> 24) & 0xFF) - ((from >>> 24) & 0xFF)) * t));
		int r = Math.round(((from >> 16) & 0xFF) + ((((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * t));
		int g = Math.round(((from >> 8) & 0xFF) + ((((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * t));
		int b = Math.round((from & 0xFF) + (((to & 0xFF) - (from & 0xFF)) * t));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	private static void begin(GuiGraphics graphics, int s) {
		graphics.pose().pushMatrix();
		graphics.pose().scale(1.0F / s, 1.0F / s);
	}

	private static void line(GuiGraphics graphics, int x0, int y0, int x1, int y1, int thickness, int color) {
		int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
		if (steps == 0) {
			graphics.fill(x0, y0, x0 + thickness, y0 + thickness, color);
			return;
		}
		int half = thickness / 2;
		int lastX = Integer.MIN_VALUE;
		int lastY = Integer.MIN_VALUE;
		for (int i = 0; i <= steps; i++) {
			int px = x0 + Math.round((x1 - x0) * (i / (float) steps)) - half;
			int py = y0 + Math.round((y1 - y0) * (i / (float) steps)) - half;
			if (px == lastX && py == lastY) {
				continue;
			}
			graphics.fill(px, py, px + thickness, py + thickness, color);
			lastX = px;
			lastY = py;
		}
	}

	private static void physicalRound(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int argb, int s) {
		if (pw <= 0 || ph <= 0 || (argb >>> 24) == 0) {
			return;
		}
		float r = Math.max(0.0F, Math.min(radius, Math.min(pw, ph) / 2.0F));
		int alpha = argb >>> 24;
		int rgb = argb & 0xFFFFFF;
		begin(graphics, s);
		int row = 0;
		while (row < ph) {
			float inset = insetAt(row, ph, r);
			if (inset <= 0.0F) {
				int end = row;
				while (end < ph && insetAt(end, ph, r) <= 0.0F) {
					end++;
				}
				graphics.fill(px, py + row, px + pw, py + end, argb);
				row = end;
				continue;
			}
			float left = px + inset;
			float right = px + pw - inset;
			int solidLeft = (int) Math.ceil(left);
			int solidRight = (int) Math.floor(right);
			if (solidRight > solidLeft) {
				graphics.fill(solidLeft, py + row, solidRight, py + row + 1, argb);
			}
			float leftCover = solidLeft - left;
			if (leftCover > 0.02F && solidLeft - 1 >= px) {
				graphics.fill(solidLeft - 1, py + row, solidLeft, py + row + 1, withAlpha(rgb, Math.round(alpha * leftCover)));
			}
			float rightCover = right - solidRight;
			if (rightCover > 0.02F && solidRight < px + pw) {
				graphics.fill(solidRight, py + row, solidRight + 1, py + row + 1, withAlpha(rgb, Math.round(alpha * rightCover)));
			}
			row++;
		}
		graphics.pose().popMatrix();
	}

	private static void physicalRoundRing(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int thickness, int argb, int s) {
		float r = Math.max(0.0F, Math.min(radius, Math.min(pw, ph) / 2.0F));
		float inner = Math.max(0.0F, r - thickness);
		begin(graphics, s);
		for (int row = 0; row < ph; row++) {
			float outerInset = insetAt(row, ph, r);
			int left = px + Math.round(outerInset);
			int right = px + pw - Math.round(outerInset);
			if (row < thickness || row >= ph - thickness) {
				graphics.fill(left, py + row, right, py + row + 1, argb);
				continue;
			}
			float innerInset = insetAt(row - thickness, ph - thickness * 2, inner);
			int innerLeft = px + thickness + Math.round(innerInset);
			int innerRight = px + pw - thickness - Math.round(innerInset);
			if (innerRight <= innerLeft) {
				graphics.fill(left, py + row, right, py + row + 1, argb);
				continue;
			}
			graphics.fill(left, py + row, innerLeft, py + row + 1, argb);
			graphics.fill(innerRight, py + row, right, py + row + 1, argb);
		}
		graphics.pose().popMatrix();
	}

	private static float insetAt(int row, int height, float radius) {
		if (radius <= 0.0F) {
			return 0.0F;
		}
		float center = row + 0.5F;
		float d;
		if (center < radius) {
			d = radius - center;
		} else if (center > height - radius) {
			d = center - (height - radius);
		} else {
			return 0.0F;
		}
		float inside = radius * radius - d * d;
		return inside <= 0.0F ? radius : radius - (float) Math.sqrt(inside);
	}
}
