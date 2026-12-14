package dev.itemtweaks.hud;

import java.util.function.Function;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/**
 * Karaoke text: the sung part of a line in the accent color, the rest in white. The style setting picks
 * a smooth sweep, whole words lighting up, or words appearing one by one.
 */
public final class LyricText {
	public static final int SWEEP = 0;
	public static final int WORDS = 1;
	public static final int APPEAR = 2;
	public static final String[] STYLES = {"Sweep", "Word by word", "Words appear"};
	public static final String[] FONTS = {"Clean", "Bold", "Pixel"};

	private LyricText() {
	}

	/** Minecraft font, centered on {@code centerX}, drawn at {@code scale}. */
	public static void karaoke(GuiGraphics graphics, Font font, String text, float centerX, float y, float scale, float progress, int done, int todo, boolean shadow) {
		int split = split(text, progress);
		String sung = text.substring(0, split);
		String rest = text.substring(split);
		float width = font.width(text) * scale;
		graphics.pose().pushMatrix();
		graphics.pose().translate(centerX - width / 2.0F, y);
		graphics.pose().scale(scale, scale);
		graphics.drawString(font, sung, 0, 0, done, shadow);
		if (style() != APPEAR) {
			graphics.drawString(font, rest, font.width(sung), 0, todo, shadow);
		}
		graphics.pose().popMatrix();
	}

	/** Any font, via a styler such as {@code Ui::lyric}, centered on {@code centerX}. */
	public static void karaoke(GuiGraphics graphics, Font font, Function<String, Component> styler, String text, int centerX, int y, float progress, int done, int todo) {
		int split = split(text, progress);
		Component sung = styler.apply(text.substring(0, split));
		Component rest = styler.apply(text.substring(split));
		int width = font.width(styler.apply(text));
		int x = centerX - width / 2;
		graphics.drawString(font, sung, x, y, done, true);
		if (style() != APPEAR) {
			graphics.drawString(font, rest, x + font.width(sung), y, todo, true);
		}
	}

	/** The font picked for floating lyrics. */
	public static Function<String, Component> styler() {
		return switch (ClientConfig.get().lyricFont) {
			case 1 -> Ui::lyric;
			case 2 -> Component::literal;
			default -> Ui::clean;
		};
	}

	private static int style() {
		return ClientConfig.get().lyricStyle;
	}

	private static int split(String text, float progress) {
		int split = splitIndex(text, progress);
		if (style() == SWEEP || split == 0) {
			return split;
		}
		while (split < text.length() && !Character.isWhitespace(text.charAt(split))) {
			split++;
		}
		return split;
	}

	private static int splitIndex(String text, float progress) {
		int length = text.length();
		int split = Math.round(length * Mth.clamp(progress, 0.0F, 1.0F));
		split = Mth.clamp(split, 0, length);
		if (split > 0 && split < length && Character.isLowSurrogate(text.charAt(split))) {
			split++;
		}
		return split;
	}
}
