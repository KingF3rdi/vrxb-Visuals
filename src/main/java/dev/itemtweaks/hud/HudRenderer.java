package dev.itemtweaks.hud;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

import dev.itemtweaks.client.ui.Ui;

/** Draws the HUD widgets in vrxb's own UI size (Ui.zoom), so they look the same at every GUI scale. */
public final class HudRenderer {
	/** Set by the menus while the HUD look settings are open. */
	public static boolean previewLook;

	private HudRenderer() {
	}

	public static void render(GuiGraphics graphics, DeltaTracker deltaTracker) {
		Minecraft minecraft = Minecraft.getInstance();
		// the see-through menus would show the HUD right through their panels
		boolean menu = minecraft.screen instanceof dev.itemtweaks.screen.HudMenuScreen || minecraft.screen instanceof dev.itemtweaks.screen.ClientScreen
				|| minecraft.screen instanceof dev.itemtweaks.screen.PreviewScreen || minecraft.screen instanceof dev.itemtweaks.screen.ItemPickerScreen
				|| minecraft.screen instanceof dev.itemtweaks.screen.ColorPickerScreen;
		// ...except while the look settings are open, so every change shows live
		if (minecraft.player == null || minecraft.options.hideGui || minecraft.screen instanceof HudEditorScreen || (menu && !previewLook)) {
			return;
		}
		boolean debug = minecraft.getDebugOverlay().showDebugScreen();
		float zoom = Ui.zoom();
		int w = Math.round(graphics.guiWidth() / zoom);
		int h = Math.round(graphics.guiHeight() / zoom);
		graphics.pose().pushMatrix();
		graphics.pose().scale(zoom, zoom);
		int[] chat = ChatArea.rect(graphics.guiWidth(), graphics.guiHeight());
		if (chat != null) {
			for (int i = 0; i < 4; i++) {
				chat[i] = Math.round(chat[i] / zoom);
			}
		}
		for (HudWidget widget : Widgets.ALL) {
			if (widget == Widgets.ARMOR || !widget.enabled() || !widget.visible()) {
				continue;
			}
			if (debug && (widget == Widgets.FPS || widget == Widgets.PING)) {
				continue;
			}
			widget.updateAvoid(chat, w, h);
			int[] position = widget.shown(w, h);
			widget.render(graphics, position[0], position[1], false);
			graphics.nextStratum();
		}
		graphics.pose().popMatrix();
	}

	/** Chat covers the music card; bring the card back on top while the mouse is over it so its controls can be used. */
	public static void musicOverChat(GuiGraphics graphics, int mouseX, int mouseY) {
		HudWidget music = Widgets.MUSIC;
		if (Minecraft.getInstance().options.hideGui || !music.enabled() || !music.visible()) {
			return;
		}
		float zoom = Ui.zoom();
		int mx = Math.round(mouseX / zoom);
		int my = Math.round(mouseY / zoom);
		int[] p = music.position(Math.round(graphics.guiWidth() / zoom), Math.round(graphics.guiHeight() / zoom), false);
		if (mx >= p[0] && mx < p[0] + music.width(false) && my >= p[1] && my < p[1] + music.height(false)) {
			graphics.nextStratum();
			graphics.pose().pushMatrix();
			graphics.pose().scale(zoom, zoom);
			music.render(graphics, p[0], p[1], false);
			graphics.pose().popMatrix();
		}
	}
}
