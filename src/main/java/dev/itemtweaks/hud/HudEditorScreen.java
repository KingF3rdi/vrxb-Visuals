package dev.itemtweaks.hud;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Renderable;
import net.minecraft.client.gui.components.events.GuiEventListener;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.screen.ZoomScreen;
import dev.itemtweaks.config.ClientConfig;
import dev.itemtweaks.config.ModConfig;
import dev.itemtweaks.screen.ThemedButton;

/** Drag every HUD widget into place. Widgets snap to the screen center lines. */
public final class HudEditorScreen extends ZoomScreen {
	private static final int SNAP = 4;

	private final Screen parent;
	private HudWidget dragging;
	private int grabX;
	private int grabY;
	private int dragX;
	private int dragY;
	private boolean snapX;
	private boolean snapY;

	public HudEditorScreen(Screen parent) {
		super(Component.literal("Edit HUD"));
		this.parent = parent;
	}

	@Override
	protected void init() {
		this.applyZoom();
		int barW = Math.min(282, this.width - 16);
		int x = (this.width - barW) / 2;
		int y = this.height - 30;
		int gap = 6;
		int buttonW = (barW - gap * 2) / 3;
		this.addRenderableWidget(new ThemedButton(x, y, buttonW, 20, Component.literal("Reset layout"), button -> this.resetAll()));
		this.addRenderableWidget(new ThemedButton(x + buttonW + gap, y, buttonW, 20, Component.literal("Client menu"), button -> this.minecraft.setScreen(new dev.itemtweaks.screen.HudMenuScreen(this.parent))));
		this.addRenderableWidget(new ThemedButton(x + (buttonW + gap) * 2, y, buttonW, 20, Component.literal("Done"), button -> this.onClose()));
	}

	@Override
	protected void renderBackgroundZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.fill(0, 0, this.width, this.height, 0x78080A10);
	}

	@Override
	protected void renderZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int accent = Widgets.accent();
		if (this.dragging != null && this.snapX) {
			graphics.fill(this.width / 2, 0, this.width / 2 + 1, this.height, Ui.withAlpha(accent, 0x90));
		}
		if (this.dragging != null && this.snapY) {
			graphics.fill(0, this.height / 2, this.width, this.height / 2 + 1, Ui.withAlpha(accent, 0x90));
		}
		HudWidget hovered = this.dragging == null ? this.widgetAt(mouseX, mouseY) : this.dragging;
		for (HudWidget widget : Widgets.ALL) {
			if (!widget.enabled()) {
				continue;
			}
			int[] p = this.positionOf(widget);
			int w = widget.width(true);
			int h = widget.height(true);
			widget.render(graphics, p[0], p[1], true);
			graphics.nextStratum();
			boolean hot = widget == hovered;
			Ui.outlineRound(graphics, p[0] - 2, p[1] - 2, w + 4, h + 4, 5.0F, hot ? Ui.withAlpha(accent, 0xFF) : 0x50FFFFFF);
			if (hot) {
				int labelW = this.font.width(widget.name()) + 8;
				int ly = p[1] - 15 >= 2 ? p[1] - 15 : p[1] + h + 4;
				Ui.round(graphics, p[0], ly, labelW, 11, 3.0F, Ui.withAlpha(accent, 0xE8));
				graphics.drawString(this.font, widget.name(), p[0] + 4, ly + 2, 0xFF0B0D12, false);
			}
			graphics.nextStratum();
		}
		String hint = "Drag widgets to move them. Turn them on or off in the client menu.";
		graphics.drawCenteredString(this.font, hint, this.width / 2, this.height - 44, 0xFFE6E8EE);
		for (GuiEventListener child : this.children()) {
			if (child instanceof Renderable renderable) {
				renderable.render(graphics, mouseX, mouseY, partialTick);
			}
		}
	}

	@Override
	protected boolean clicked(MouseButtonEvent event, boolean doubled) {
		if (super.clicked(event, doubled)) {
			return true;
		}
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		HudWidget widget = this.widgetAt(event.x(), event.y());
		if (widget == null) {
			return false;
		}
		int[] p = this.positionOf(widget);
		this.dragging = widget;
		this.grabX = (int) event.x() - p[0];
		this.grabY = (int) event.y() - p[1];
		this.dragX = p[0];
		this.dragY = p[1];
		return true;
	}

	@Override
	protected boolean dragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging == null) {
			return super.dragged(event, deltaX, deltaY);
		}
		int w = this.dragging.width(true);
		int h = this.dragging.height(true);
		int x = Mth.clamp((int) event.x() - this.grabX, 4, Math.max(4, this.width - w - 4));
		int y = Mth.clamp((int) event.y() - this.grabY, 4, Math.max(4, this.height - h - 4));
		this.snapX = Math.abs(x + w / 2 - this.width / 2) <= SNAP;
		this.snapY = Math.abs(y + h / 2 - this.height / 2) <= SNAP;
		if (this.snapX) {
			x = this.width / 2 - w / 2;
		}
		if (this.snapY) {
			y = this.height / 2 - h / 2;
		}
		this.dragX = x;
		this.dragY = y;
		return true;
	}

	@Override
	protected boolean released(MouseButtonEvent event) {
		if (this.dragging != null) {
			this.dragging.place(this.dragX, this.dragY, this.width, this.height, true);
			this.dragging = null;
			this.snapX = false;
			this.snapY = false;
			return true;
		}
		return super.released(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() == GLFW.GLFW_KEY_ESCAPE) {
			this.onClose();
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public void onClose() {
		this.minecraft.setScreen(this.parent);
	}

	@Override
	public void removed() {
		ClientConfig.save();
		ModConfig.save();
		super.removed();
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private void resetAll() {
		for (HudWidget widget : Widgets.ALL) {
			widget.reset();
		}
	}

	private int[] positionOf(HudWidget widget) {
		if (widget == this.dragging) {
			return new int[] {this.dragX, this.dragY};
		}
		return widget.position(this.width, this.height, true);
	}

	private HudWidget widgetAt(double mouseX, double mouseY) {
		for (int i = Widgets.ALL.size() - 1; i >= 0; i--) {
			HudWidget widget = Widgets.ALL.get(i);
			if (!widget.enabled()) {
				continue;
			}
			int[] p = this.positionOf(widget);
			if (mouseX >= p[0] - 2 && mouseX < p[0] + widget.width(true) + 2 && mouseY >= p[1] - 2 && mouseY < p[1] + widget.height(true) + 2) {
				return widget;
			}
		}
		return null;
	}
}
