package dev.itemtweaks.screen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.network.chat.Component;

public final class ThemedButton extends Button {
	public ThemedButton(int x, int y, int width, int height, Component message, OnPress onPress) {
		super(x, y, width, height, message, onPress, DEFAULT_NARRATION);
	}

	@Override
	protected void renderContents(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		boolean hot = this.isHoveredOrFocused();
		ThemePaint.button(graphics, this.getX(), this.getY(), this.getWidth(), this.getHeight(), hot, this.active);
		Font font = Minecraft.getInstance().font;
		String label = this.getMessage().getString();
		boolean rail = this.getWidth() >= 96;
		int budget = Math.max(1, this.getWidth() - (rail ? 36 : 8));
		if (font.width(label) > budget) {
			label = font.plainSubstrByWidth(label, budget);
		}
		int textX = rail ? this.getX() + 12 : this.getX() + (this.getWidth() - font.width(label)) / 2;
		int textY = this.getY() + (this.getHeight() - 8) / 2;
		graphics.drawString(font, label, textX, textY, ThemePaint.labelColor(this.active, hot), false);
	}
}
