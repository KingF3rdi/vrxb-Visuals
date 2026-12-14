package dev.itemtweaks.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.config.Theme;

public final class ThemePaint {
	private ThemePaint() {
	}

	public static void backdrop(GuiGraphics graphics, int width, int height) {
		graphics.fill(0, 0, width, height, 0x99060A12);
	}

	public static void card(GuiGraphics graphics, int x, int y, int width, int height) {
		Theme theme = ModConfig.theme();
		int radius = 12;
		shadow(graphics, x, y, width, height, radius);
		switch (theme.background()) {
			case SOLID -> {
				plate(graphics, x, y, width, height, radius, theme.backgroundArgb(), Theme.argb(0xF4F7FB, 0.22F));
				sheen(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(0, radius - 1), 20);
			}
			case GRADIENT -> {
				fillVertical(graphics, x, y, width, height, radius, theme.backgroundRgb(), theme.accentRgb(), theme.backgroundOpacity());
				sheen(graphics, x, y, width, height, radius, 18);
			}
			case GLASS -> {
				int alpha = Math.round(Mth.clamp(theme.backgroundOpacity(), 0.0F, 1.0F) * 118.0F);
				plate(graphics, x, y, width, height, radius, (alpha << 24) | theme.backgroundRgb(), Theme.argb(0xF7FBFF, 0.55F));
				sheen(graphics, x + 1, y + 1, width - 2, Math.max(8, height / 3), Math.max(0, radius - 1), 52);
			}
		}
	}

	public static void panel(GuiGraphics graphics, int x, int y, int width, int height) {
		int radius = Math.min(8, Math.min(width, height) / 2);
		shadow(graphics, x, y, width, height, radius);
		plate(graphics, x, y, width, height, radius, 0x8C141C28, Theme.argb(0xF7FBFF, 0.34F));
		sheen(graphics, x + 1, y + 1, Math.max(0, width - 2), Math.max(0, Math.min(height - 2, height / 3)), Math.max(0, radius - 1), 40);
	}

	public static void button(GuiGraphics graphics, int x, int y, int width, int height, boolean hot, boolean active) {
		Theme theme = ModConfig.theme();
		int radius = Math.min(8, Math.min(width, height) / 2);
		fill(graphics, x, y + 1, width, height, radius, 0x38000000);
		int rgb = theme.buttonRgb();
		float presence = active ? (hot ? 1.0F : 0.78F) : 0.34F;
		switch (theme.buttons()) {
			case FLAT -> {
				fill(graphics, x, y, width, height, radius, theme.buttonArgb(presence));
				if (hot && active) {
					sheen(graphics, x, y, width, height, radius, 40);
				}
			}
			case OUTLINE -> plate(
				graphics,
				x,
				y,
				width,
				height,
				radius,
				Theme.argb(rgb, theme.buttonOpacity() * (hot && active ? 0.28F : 0.08F)),
				Theme.argb(rgb, active ? theme.buttonOpacity() : theme.buttonOpacity() * 0.35F)
			);
			case SOFT -> {
				float alpha = theme.buttonOpacity() * (hot && active ? 0.72F : 0.4F) * (active ? 1.0F : 0.45F);
				fill(graphics, x, y, width, height, radius, Theme.argb(rgb, alpha));
				sheen(graphics, x, y, width, Math.max(1, height / 2), radius, hot ? 32 : 16);
			}
		}
	}

	public static int labelColor(boolean active, boolean hot) {
		Theme theme = ModConfig.theme();
		if (!active) {
			return 0xFF6E7886;
		}
		if (theme.buttons() == Theme.Buttons.OUTLINE) {
			return hot ? 0xFFFFFFFF : (0xFF000000 | theme.buttonRgb());
		}
		return light(theme.buttonRgb()) ? 0xFF12161D : 0xFFF4F7FB;
	}

	public static int ink() {
		return light(ModConfig.theme().backgroundRgb()) ? 0xFF12161D : 0xFFF4F7FB;
	}

	public static int muted() {
		return light(ModConfig.theme().backgroundRgb()) ? 0xFF3E4A5A : 0xFF9AA6B5;
	}

	public static void fill(GuiGraphics graphics, int x, int y, int width, int height, int radius, int color) {
		if (width <= 0 || height <= 0 || (color >>> 24) == 0) {
			return;
		}
		radius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
		for (int row = 0; row < height; row++) {
			int edge = Math.min(row, height - 1 - row);
			int inset = edge < radius ? inset(radius, edge) : 0;
			if (inset * 2 >= width) {
				continue;
			}
			graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, color);
		}
	}

	private static void plate(GuiGraphics graphics, int x, int y, int width, int height, int radius, int fill, int edge) {
		fill(graphics, x, y, width, height, radius, edge);
		if (width > 2 && height > 2) {
			fill(graphics, x + 1, y + 1, width - 2, height - 2, Math.max(0, radius - 1), fill);
		}
	}

	private static void fillVertical(GuiGraphics graphics, int x, int y, int width, int height, int radius, int top, int bottom, float opacity) {
		if (width <= 0 || height <= 0) {
			return;
		}
		radius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
		for (int row = 0; row < height; row++) {
			float amount = height <= 1 ? 0.0F : row / (float) (height - 1);
			int edge = Math.min(row, height - 1 - row);
			int inset = edge < radius ? inset(radius, edge) : 0;
			if (inset * 2 >= width) {
				continue;
			}
			graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, lerp(top, bottom, opacity, amount));
		}
	}

	private static void sheen(GuiGraphics graphics, int x, int y, int width, int height, int radius, int peakAlpha) {
		if (width <= 0 || height <= 0 || peakAlpha <= 0) {
			return;
		}
		int band = Math.max(1, Math.min(height, Math.max(6, height / 3)));
		radius = Math.max(0, Math.min(radius, Math.min(width, height) / 2));
		for (int row = 0; row < band; row++) {
			int alpha = Math.round(peakAlpha * (1.0F - row / (float) band));
			if (alpha <= 0) {
				continue;
			}
			int edge = Math.min(row, height - 1 - row);
			int inset = edge < radius ? inset(radius, edge) : 0;
			if (inset * 2 >= width) {
				continue;
			}
			graphics.fill(x + inset, y + row, x + width - inset, y + row + 1, (alpha << 24) | 0xFFFFFF);
		}
	}

	private static void shadow(GuiGraphics graphics, int x, int y, int width, int height, int radius) {
		int[] alpha = { 0x10, 0x14, 0x1C, 0x28 };
		for (int layer = alpha.length; layer >= 1; layer--) {
			int grow = layer;
			fill(graphics, x - grow, y - grow + 2, width + grow * 2, height + grow * 2, radius + grow, alpha[layer - 1] << 24);
		}
	}

	private static int inset(int radius, int rowFromEdge) {
		double dy = (rowFromEdge + 0.5) - radius;
		double inside = radius * (double) radius - dy * dy;
		if (inside <= 0.0) {
			return radius;
		}
		return (int) Math.floor(radius - Math.sqrt(inside));
	}

	private static int lerp(int from, int to, float opacity, float amount) {
		int red = Math.round((((from >> 16) & 0xFF) + (((to >> 16) & 0xFF) - ((from >> 16) & 0xFF)) * amount));
		int green = Math.round((((from >> 8) & 0xFF) + (((to >> 8) & 0xFF) - ((from >> 8) & 0xFF)) * amount));
		int blue = Math.round(((from & 0xFF) + ((to & 0xFF) - (from & 0xFF)) * amount));
		int rgb = (Mth.clamp(red, 0, 255) << 16) | (Mth.clamp(green, 0, 255) << 8) | Mth.clamp(blue, 0, 255);
		return Theme.argb(rgb, opacity);
	}

	private static boolean light(int rgb) {
		int red = (rgb >> 16) & 0xFF;
		int green = (rgb >> 8) & 0xFF;
		int blue = rgb & 0xFF;
		float luminance = (0.299F * red + 0.587F * green + 0.114F * blue) / 255.0F;
		return luminance > 0.62F;
	}
}
