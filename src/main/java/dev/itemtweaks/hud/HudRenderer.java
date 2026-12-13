package dev.itemtweaks.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class HudRenderer {
	private HudRenderer() {
	}

	public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen instanceof HudEditorScreen) {
			return;
		}
		boolean debug = minecraft.getDebugOverlay().showDebugScreen();
		for (HudWidget widget : Widgets.ALL) {
			if (widget == Widgets.ARMOR || !widget.enabled() || !widget.visible()) {
				continue;
			}
			if (debug && (widget == Widgets.FPS || widget == Widgets.PING)) {
				continue;
			}
			int[] position = widget.position(graphics.guiWidth(), graphics.guiHeight(), false);
			widget.render(graphics, position[0], position[1], false);
			graphics.nextStratum();
		}
	}

	/** Chat covers the music card; bring the card back on top while the mouse is over it so its controls can be used. */
	public static void musicOverChat(GuiGraphics graphics, int mouseX, int mouseY) {
		HudWidget music = Widgets.MUSIC;
		if (Minecraft.getInstance().options.hideGui || !music.enabled() || !music.visible()) {
			return;
		}
		int[] p = music.position(graphics.guiWidth(), graphics.guiHeight(), false);
		if (mouseX >= p[0] && mouseX < p[0] + music.width(false) && mouseY >= p[1] && mouseY < p[1] + music.height(false)) {
			graphics.nextStratum();
			music.render(graphics, p[0], p[1], false);
		}
	}
}
