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
		int width = graphics.guiWidth();
		int height = graphics.guiHeight();
		int[] chat = ChatArea.rect(width, height);
		for (HudWidget widget : Widgets.ALL) {
			if (widget == Widgets.ARMOR || !widget.enabled() || !widget.visible()) {
				continue;
			}
			if (debug && (widget == Widgets.FPS || widget == Widgets.PING)) {
				continue;
			}
			widget.updateAvoid(chat, width, height);
			int[] position = widget.shown(width, height);
			widget.render(graphics, position[0], position[1], false);
			graphics.nextStratum();
		}
	}
}
