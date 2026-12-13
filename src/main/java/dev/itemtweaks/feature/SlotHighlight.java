package dev.itemtweaks.feature;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.world.item.ItemStack;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.HighlightStyle;
import dev.itemtweaks.config.ModConfig;

public final class SlotHighlight {
	private SlotHighlight() {
	}

	public static void paint(GuiGraphics graphics, int x, int y, ItemStack stack) {
		HighlightStyle style = ModConfig.highlight(stack);
		if (style == null || style.opacity() <= 0.0F) {
			return;
		}
		switch (style.shape()) {
			case GLOW -> paintGlow(graphics, x, y, style);
			case GLASS -> paintGlass(graphics, x, y, style);
			default -> paintSolid(graphics, x, y, style);
		}
	}

	/** A small liquid-glass tile in the item's color behind it: tinted body, bright rim, soft shadow. */
	private static void paintGlass(GuiGraphics graphics, int x, int y, HighlightStyle style) {
		Ui.chip(graphics, x - 1, y - 1, 18, 18, 4.5F, style.argb(1.6F));
		Ui.outlineRound(graphics, x - 1, y - 1, 18, 18, 4.5F, style.argb(1.2F));
	}

	private static void paintSolid(GuiGraphics graphics, int x, int y, HighlightStyle style) {
		graphics.fill(x, y, x + 16, y + 16, style.argb());
	}

	private static void paintGlow(GuiGraphics graphics, int x, int y, HighlightStyle style) {
		frame(graphics, x - 5, y - 5, 26, 2, style.argb(0.16F));
		frame(graphics, x - 3, y - 3, 22, 2, style.argb(0.34F));
		frame(graphics, x - 1, y - 1, 18, 1, style.argb(0.72F));
	}

	private static void frame(GuiGraphics graphics, int x, int y, int size, int thickness, int color) {
		graphics.fill(x, y, x + size, y + thickness, color);
		graphics.fill(x, y + size - thickness, x + size, y + size, color);
		graphics.fill(x, y, x + thickness, y + size, color);
		graphics.fill(x + size - thickness, y, x + size, y + size, color);
	}
}
