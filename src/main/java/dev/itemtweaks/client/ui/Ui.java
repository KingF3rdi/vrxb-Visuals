package dev.itemtweaks.client.ui;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.Mth;

import dev.itemtweaks.ItemTweaks;
import dev.itemtweaks.config.ClientConfig;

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
	private static final FontDescription[] SMALL = new FontDescription[4];

	static {
		for (int i = 0; i < 4; i++) {
			BOLD[i] = new FontDescription.Resource(ItemTweaks.id("bold_" + (i + 1)));
			MEDIUM[i] = new FontDescription.Resource(ItemTweaks.id("medium_" + (i + 1)));
			LYRIC[i] = new FontDescription.Resource(ItemTweaks.id("lyric_" + (i + 1)));
			CLEAN[i] = new FontDescription.Resource(ItemTweaks.id("clean_" + (i + 1)));
			SMALL[i] = new FontDescription.Resource(ItemTweaks.id("small_" + (i + 1)));
		}
	}

	private Ui() {
	}

	/**
	 * vrxb's own UI size: everything vrxb draws is scaled by this inside the GUI, so it looks like Minecraft GUI
	 * scale 3 (times the UI size setting) at every GUI scale.
	 */
	public static float zoom() {
		int gui = Math.max(1, Minecraft.getInstance().getWindow().getGuiScale());
		return 3.0F * Mth.clamp(ClientConfig.get().uiScale, 0.5F, 2.0F) / gui;
	}

	/** Physical pixels per vrxb UI unit, rounded: picks the crisp font size and the pixel grid for shapes. */
	public static int scale() {
		return Mth.clamp(Math.round(3.0F * Mth.clamp(ClientConfig.get().uiScale, 0.5F, 2.0F)), 1, 4);
	}

	public static MutableComponent bold(String text) {
		FontDescription font = BOLD[Mth.clamp(scale(), 1, 4) - 1];
		return Component.literal(text).withStyle(style -> style.withFont(font));
	}

	public static MutableComponent medium(String text) {
		FontDescription font = MEDIUM[Mth.clamp(scale(), 1, 4) - 1];
		return Component.literal(text).withStyle(style -> style.withFont(font));
	}

	/** The menu font one step smaller, for setting labels and values. */
	public static MutableComponent caption(String text) {
		FontDescription font = SMALL[Mth.clamp(scale(), 1, 4) - 1];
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

	/** A rounded rectangle in GUI units fading from top to bottom, as one element. */
	public static void roundGradient(GuiGraphics graphics, int x, int y, int width, int height, float radius, int top, int bottom) {
		int s = scale();
		begin(graphics, s);
		Glass.fillGradient(graphics, x * s, y * s, width * s, height * s, corner(radius, width, height) * s, top, bottom);
		graphics.pose().popMatrix();
	}

	/**
	 * A panel. Roundness blends the corners from a small radius up to the one this call asked for,
	 * so a menu stays a rounded window and a pill can still become a pill. It never uses half the panel.
	 */
	public static void chip(GuiGraphics graphics, int x, int y, int width, int height, float radius, int argb) {
		dev.itemtweaks.config.ClientConfig config = dev.itemtweaks.config.ClientConfig.get();
		float usedRadius = corner(radius, width, height);
		int s = scale();
		if (config.hudStyle == 0 && config.glassAmount <= 0.01F) {
			physicalRound(graphics, x * s, y * s, width * s, height * s, usedRadius * s, argb, s);
			return;
		}
		// frosted: shadow and tinted body; liquid adds the rim light and gloss (textures, one element each, see Glass).
		// The Glass slider sets how strong the shadow and rim light are.
		begin(graphics, s);
		Glass.body(graphics, x * s, y * s, width * s, height * s, usedRadius * s, argb, s, config.hudStyle == 2, config.glassAmount);
		graphics.pose().popMatrix();
	}

	/**
	 * A menu surface: dark, slightly lighter at the top, a soft shadow under it and a fine border. Menus use this
	 * whatever the HUD style is, so they stay readable; glass is kept for the HUD styles and effects that ask for it.
	 */
	public static void surface(GuiGraphics graphics, int x, int y, int width, int height, float radius, int argb) {
		int alpha = argb >>> 24;
		round(graphics, x - 1, y, width + 2, height + 2, radius + 1.0F, Math.round(alpha * 0.22F) << 24);
		round(graphics, x, y + 1, width, height + 1, radius, Math.round(alpha * 0.3F) << 24);
		roundGradient(graphics, x, y, width, height, radius, mix(argb, (alpha << 24) | 0x2A2C36, 0.35F), argb);
		outlineRound(graphics, x, y, width, height, radius, withAlpha(0xFFFFFF, Math.round(0x16 * Math.max(0.5F, alpha / 255.0F))));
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

	/** A thin chevron centered on (cx, cy), pointing down or right, drawn in physical pixels. */
	public static void chevron(GuiGraphics graphics, float cx, float cy, boolean down, int color) {
		int s = scale();
		int t = Math.max(1, Math.round(s * 0.67F));
		int r = Math.max(2, Math.round(2.2F * s));
		int px = Math.round(cx * s) - t / 2;
		int py = Math.round(cy * s) - t / 2;
		begin(graphics, s);
		if (down) {
			line(graphics, px - r, py - r / 2, px, py + r / 2, t, color);
			line(graphics, px, py + r / 2, px + r, py - r / 2, t, color);
		} else {
			line(graphics, px - r / 2, py - r, px + r / 2, py, t, color);
			line(graphics, px + r / 2, py, px - r / 2, py + r, t, color);
		}
		graphics.pose().popMatrix();
	}

	/** A small on/off switch, 12 by 7 GUI units. */
	public static void toggle(GuiGraphics graphics, int x, int y, boolean on, int accent, float alpha) {
		round(graphics, x, y, 12, 7, 3.5F, fade(on ? accent : 0x38FFFFFF, alpha));
		dot(graphics, on ? x + 8.5F : x + 3.5F, y + 3.5F, 2.5F, fade(on ? 0xFF0B0D12 : 0xFFD6D9E0, alpha));
	}

	/** A straight line in GUI units at any angle. Use an opaque color: the line's pixels overlap along the way. */
	public static void stroke(GuiGraphics graphics, float x0, float y0, float x1, float y1, float width, int color) {
		int s = scale();
		begin(graphics, s);
		line(graphics, Math.round(x0 * s), Math.round(y0 * s), Math.round(x1 * s), Math.round(y1 * s), Math.max(1, Math.round(width * s)), color);
		graphics.pose().popMatrix();
	}

	/**
	 * An ellipse ring of the given width, or a filled ellipse when width is 0, drawn row by row so a see-through
	 * color stays even. half: 0 the whole ring, 1 only the upper half, 2 only the lower half (the far and near
	 * side of a ring lying flat, seen from slightly above).
	 */
	public static void ellipse(GuiGraphics graphics, float cx, float cy, float rx, float ry, float width, int half, int color) {
		if (rx <= 0.0F || ry <= 0.0F || (color >>> 24) == 0) {
			return;
		}
		int s = scale();
		float w = width / 2.0F;
		float orx = (rx + w) * s;
		float ory = (ry + w) * s;
		float irx = width > 0.0F ? (rx - w) * s : 0.0F;
		float iry = width > 0.0F ? (ry - w) * s : 0.0F;
		float pcx = cx * s;
		float pcy = cy * s;
		int top = half == 2 ? Math.round(pcy) : (int) Math.floor(pcy - ory);
		int bottom = half == 1 ? Math.round(pcy) : (int) Math.ceil(pcy + ory);
		begin(graphics, s);
		for (int py = top; py < bottom; py++) {
			float dy = py + 0.5F - pcy;
			if (Math.abs(dy) >= ory) {
				continue;
			}
			int outer = Math.round(orx * (float) Math.sqrt(1.0F - dy * dy / (ory * ory)));
			int inner = irx > 0.0F && iry > 0.0F && Math.abs(dy) < iry ? Math.round(irx * (float) Math.sqrt(1.0F - dy * dy / (iry * iry))) : -1;
			int x = Math.round(pcx);
			if (inner < 0) {
				graphics.fill(x - outer, py, x + outer, py + 1, color);
			} else if (outer > inner) {
				graphics.fill(x - outer, py, x - inner, py + 1, color);
				graphics.fill(x + inner, py, x + outer, py + 1, color);
			}
		}
		graphics.pose().popMatrix();
	}

	/** A diamond (a gem seen from the side), filled row by row. */
	public static void diamond(GuiGraphics graphics, float cx, float cy, float width, float height, int color) {
		int s = scale();
		float hw = width * s / 2.0F;
		float hh = height * s / 2.0F;
		int pcx = Math.round(cx * s);
		float pcy = cy * s;
		begin(graphics, s);
		for (int py = (int) Math.floor(pcy - hh); py < Math.ceil(pcy + hh); py++) {
			int span = Math.round(hw * (1.0F - Math.abs(py + 0.5F - pcy) / hh));
			if (span > 0) {
				graphics.fill(pcx - span, py, pcx + span, py + 1, color);
			}
		}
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
		// Opacity is the background in every style; glass styles draw the body at 62%, so make up for it
		float opacity = Mth.clamp(config.hudOpacity, 0.0F, 1.0F);
		if (config.hudStyle != 0 || config.glassAmount > 0.01F) {
			opacity = Math.min(1.0F, opacity / 0.62F);
		}
		return withAlpha(rgb, Math.round(255 * opacity));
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
		begin(graphics, s);
		if (radius < 0.5F) {
			graphics.fill(px, py, px + pw, py + ph, argb);
		} else {
			Glass.fill(graphics, px, py, pw, ph, radius, argb);
		}
		graphics.pose().popMatrix();
	}

	private static void physicalRoundRing(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int thickness, int argb, int s) {
		begin(graphics, s);
		Glass.ring(graphics, px, py, pw, ph, radius, thickness, argb);
		graphics.pose().popMatrix();
	}
}
