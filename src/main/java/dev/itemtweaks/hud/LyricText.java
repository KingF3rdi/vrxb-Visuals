package dev.itemtweaks.hud;

import java.util.function.Function;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** Karaoke text: the sung part of a line in the accent color, the rest in white. */
public final class LyricText {
	private LyricText() {
	}

	/** Minecraft font, centered on {@code centerX}, drawn at {@code scale}. */
	public static void karaoke(GuiGraphics graphics, Font font, String text, float centerX, float y, float scale, float progress, int done, int todo, boolean shadow) {
		int split = splitIndex(text, progress);
		String sung = text.substring(0, split);
		String rest = text.substring(split);
		float width = font.width(text) * scale;
		graphics.pose().pushMatrix();
		graphics.pose().translate(centerX - width / 2.0F, y);
		graphics.pose().scale(scale, scale);
		graphics.drawString(font, sung, 0, 0, done, shadow);
		graphics.drawString(font, rest, font.width(sung), 0, todo, shadow);
		graphics.pose().popMatrix();
	}

	/** Any font, via a styler such as {@code Ui::lyric}, centered on {@code centerX}. */
	public static void karaoke(GuiGraphics graphics, Font font, Function<String, Component> styler, String text, int centerX, int y, float progress, int done, int todo) {
		int split = splitIndex(text, progress);
		Component sung = styler.apply(text.substring(0, split));
		Component rest = styler.apply(text.substring(split));
		int width = font.width(styler.apply(text));
		int x = centerX - width / 2;
		graphics.drawString(font, sung, x, y, done, true);
		graphics.drawString(font, rest, x + font.width(sung), y, todo, true);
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
