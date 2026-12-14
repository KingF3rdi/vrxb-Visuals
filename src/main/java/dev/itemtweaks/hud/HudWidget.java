package dev.itemtweaks.hud;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

import dev.itemtweaks.config.ClientConfig;

/** A draggable HUD element. Positions are saved as fractions of the free screen space, so they survive resizes. */
public abstract class HudWidget {
	private static final int MARGIN = 4;

	private final String id;
	private final String name;

	protected HudWidget(String id, String name) {
		this.id = id;
		this.name = name;
	}

	public String id() {
		return this.id;
	}

	public String name() {
		return this.name;
	}

	public abstract boolean enabled();

	public abstract void setEnabled(boolean enabled);

	/** Whether there is anything to draw in game right now. The editor always draws a preview. */
	public boolean visible() {
		return true;
	}

	public abstract int width(boolean preview);

	public abstract int height(boolean preview);

	public abstract void render(GuiGraphics graphics, int x, int y, boolean preview);

	protected abstract int[] defaultPosition(int guiWidth, int guiHeight, int width, int height);

	public int[] position(int guiWidth, int guiHeight, boolean preview) {
		int width = this.width(preview);
		int height = this.height(preview);
		float[] anchor = this.anchor();
		if (anchor == null) {
			int[] fallback = this.defaultPosition(guiWidth, guiHeight, width, height);
			return new int[] {
				Mth.clamp(fallback[0], MARGIN, Math.max(MARGIN, guiWidth - width - MARGIN)),
				Mth.clamp(fallback[1], MARGIN, Math.max(MARGIN, guiHeight - height - MARGIN))
			};
		}
		return new int[] {toPixel(anchor[0], guiWidth, width), toPixel(anchor[1], guiHeight, height)};
	}

	private float avoid;

	/** The in-game position, moved up out of the chat when chat would cover it. */
	public int[] shown(int guiWidth, int guiHeight) {
		int[] p = this.position(guiWidth, guiHeight, false);
		return new int[] {p[0], p[1] + Math.round(this.avoid)};
	}

	void updateAvoid(int[] chat, int guiWidth, int guiHeight) {
		int[] p = this.position(guiWidth, guiHeight, false);
		int target = ClientConfig.get().chatAvoid ? ChatArea.push(chat, p[0], p[1], this.width(false), this.height(false), guiWidth, guiHeight) : 0;
		this.avoid = target;
	}

	public void place(int x, int y, int guiWidth, int guiHeight, boolean preview) {
		this.saveAnchor(toAnchor(x, guiWidth, this.width(preview)), toAnchor(y, guiHeight, this.height(preview)));
	}

	public void reset() {
		ClientConfig.get().anchors.remove(this.id);
	}

	protected float[] anchor() {
		return ClientConfig.get().anchors.get(this.id);
	}

	protected void saveAnchor(float x, float y) {
		ClientConfig.get().setAnchor(this.id, x, y);
	}

	protected static int toPixel(float anchor, int guiSpan, int span) {
		int free = Math.max(0, guiSpan - span - MARGIN * 2);
		return MARGIN + Math.round(Mth.clamp(anchor, 0.0F, 1.0F) * free);
	}

	protected static float toAnchor(int pixel, int guiSpan, int span) {
		int free = Math.max(1, guiSpan - span - MARGIN * 2);
		return Mth.clamp((pixel - MARGIN) / (float) free, 0.0F, 1.0F);
	}
}
