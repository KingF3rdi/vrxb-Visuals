package dev.itemtweaks.screen;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import dev.itemtweaks.client.ui.Ui;

/**
 * A screen in vrxb's own UI units (see Ui.zoom): it looks the same at every Minecraft GUI scale. width and height
 * are in those units after applyZoom(), drawing happens in a scaled pose, and mouse positions are converted before
 * they reach the subclass, which overrides the *Zoomed / clicked / dragged / released / scrolled methods.
 */
public abstract class ZoomScreen extends Screen {
	private float zoom = 1.0F;
	private int zoomedWidth = -1;

	protected ZoomScreen(Component title) {
		super(title);
	}

	/** Call first in init(): turns the real GUI size into vrxb units (once per real resize). */
	protected void applyZoom() {
		if (this.width == this.zoomedWidth) {
			return;
		}
		this.zoom = Ui.zoom();
		this.width = Math.max(1, Math.round(this.width / this.zoom));
		this.height = Math.max(1, Math.round(this.height / this.zoom));
		this.zoomedWidth = this.width;
	}

	@Override
	public final void renderBackground(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		if (Math.abs(Ui.zoom() - this.zoom) > 0.001F) {
			// the size setting changed while open: lay the screen out again at the new size
			this.zoomedWidth = -1;
			this.resize(this.minecraft.getWindow().getGuiScaledWidth(), this.minecraft.getWindow().getGuiScaledHeight());
		}
		graphics.pose().pushMatrix();
		graphics.pose().scale(this.zoom, this.zoom);
		this.renderBackgroundZoomed(graphics, (int) (mouseX / this.zoom), (int) (mouseY / this.zoom), partialTick);
		graphics.pose().popMatrix();
	}

	@Override
	public final void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		graphics.pose().pushMatrix();
		graphics.pose().scale(this.zoom, this.zoom);
		this.renderZoomed(graphics, (int) (mouseX / this.zoom), (int) (mouseY / this.zoom), partialTick);
		graphics.pose().popMatrix();
	}

	protected void renderBackgroundZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.renderBackground(graphics, mouseX, mouseY, partialTick);
	}

	protected void renderZoomed(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	private MouseButtonEvent unzoom(MouseButtonEvent event) {
		return new MouseButtonEvent(event.x() / this.zoom, event.y() / this.zoom, event.buttonInfo());
	}

	@Override
	public final boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		return this.clicked(this.unzoom(event), doubled);
	}

	@Override
	public final boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		return this.dragged(this.unzoom(event), deltaX / this.zoom, deltaY / this.zoom);
	}

	@Override
	public final boolean mouseReleased(MouseButtonEvent event) {
		return this.released(this.unzoom(event));
	}

	@Override
	public final boolean mouseScrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return this.scrolled(mouseX / this.zoom, mouseY / this.zoom, scrollX, scrollY);
	}

	@Override
	public final void mouseMoved(double mouseX, double mouseY) {
		super.mouseMoved(mouseX / this.zoom, mouseY / this.zoom);
	}

	protected boolean clicked(MouseButtonEvent event, boolean doubled) {
		return super.mouseClicked(event, doubled);
	}

	protected boolean dragged(MouseButtonEvent event, double deltaX, double deltaY) {
		return super.mouseDragged(event, deltaX, deltaY);
	}

	protected boolean released(MouseButtonEvent event) {
		return super.mouseReleased(event);
	}

	protected boolean scrolled(double mouseX, double mouseY, double scrollX, double scrollY) {
		return super.mouseScrolled(mouseX, mouseY, scrollX, scrollY);
	}
}
