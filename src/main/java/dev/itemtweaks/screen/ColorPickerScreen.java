package dev.itemtweaks.screen;

import java.util.Locale;
import java.util.function.IntConsumer;
import java.util.function.IntSupplier;

import org.lwjgl.glfw.GLFW;

import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import dev.itemtweaks.client.ui.Ui;
import dev.itemtweaks.config.ClientConfig;

/** Any color, not just the eight swatches: a saturation/brightness square, a hue bar, HEX input and presets. Changes apply live. */
public final class ColorPickerScreen extends Screen {
	private static final int SQUARE = 110;
	private static final int STRIPS = 40;

	private final Screen parent;
	private final String name;
	private final IntSupplier getter;
	private final IntConsumer setter;
	private final int original;
	private float hue;
	private float saturation;
	private float value;
	private int dragging; // 0 none, 1 square, 2 hue bar
	private EditBox hex;

	public ColorPickerScreen(Screen parent, String name, IntSupplier getter, IntConsumer setter) {
		super(Component.literal(name));
		this.parent = parent;
		this.name = name;
		this.getter = getter;
		this.setter = setter;
		this.original = getter.getAsInt() & 0xFFFFFF;
		float[] hsv = toHsv(this.original);
		this.hue = hsv[0];
		this.saturation = hsv[1];
		this.value = hsv[2];
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	private int left() {
		return this.width / 2 - 112;
	}

	private int top() {
		return this.height / 2 - 92;
	}

	@Override
	protected void init() {
		int x = this.left() + 12;
		int y = this.top() + 30;
		this.hex = new EditBox(this.font, x + SQUARE + 12, y + 18, 64, 14, Component.literal("HEX"));
		this.hex.setMaxLength(7);
		this.hex.setValue(String.format(Locale.ROOT, "#%06X", this.current()));
		this.hex.setResponder(text -> {
			String digits = text.startsWith("#") ? text.substring(1) : text;
			if (digits.length() == 6) {
				try {
					int rgb = Integer.parseInt(digits, 16);
					float[] hsv = toHsv(rgb);
					this.hue = hsv[0];
					this.saturation = hsv[1];
					this.value = hsv[2];
					this.setter.accept(rgb);
				} catch (NumberFormatException ignored) {
				}
			}
		});
		this.addRenderableWidget(this.hex);
		int by = y + SQUARE + 40;
		this.addRenderableWidget(new ThemedButton(x, by, 96, 18, Component.literal("Undo"), b -> this.apply(this.original)));
		this.addRenderableWidget(new ThemedButton(x + 104, by, 96, 18, Component.literal("Done"), b -> this.onClose()));
	}

	private int current() {
		return Mth.hsvToRgb(this.hue, this.saturation, this.value) & 0xFFFFFF;
	}

	private void apply(int rgb) {
		float[] hsv = toHsv(rgb);
		this.hue = hsv[0];
		this.saturation = hsv[1];
		this.value = hsv[2];
		this.push();
	}

	private void push() {
		int rgb = this.current();
		this.setter.accept(rgb);
		if (this.hex != null && !this.hex.isFocused()) {
			this.hex.setValue(String.format(Locale.ROOT, "#%06X", rgb));
		}
	}

	@Override
	public void render(GuiGraphics graphics, int mouseX, int mouseY, float partialTick) {
		int left = this.left();
		int top = this.top();
		int accent = 0xFF000000 | ClientConfig.get().accent;
		Ui.surface(graphics, left, top, 224, 196, 9.0F, Ui.withAlpha(0x101116, Math.round(255 * Math.max(0.7F, HudMenuScreen.menuOpacity()))));
		Ui.text(graphics, Ui.bold(this.name), left + 12, top + 11, Ui.TEXT);
		graphics.nextStratum();

		int x = left + 12;
		int y = top + 30;
		// saturation runs left to right, brightness top to bottom
		int strip = SQUARE / STRIPS;
		for (int i = 0; i < STRIPS; i++) {
			int color = 0xFF000000 | Mth.hsvToRgb(this.hue, i / (float) (STRIPS - 1), 1.0F);
			graphics.fill(x + i * strip, y, x + (i + 1) * strip, y + SQUARE, color);
		}
		graphics.fillGradient(x, y, x + STRIPS * strip, y + SQUARE, 0x00000000, 0xFF000000);
		int sx = x + Math.round(this.saturation * (STRIPS * strip - 1));
		int sy = y + Math.round((1.0F - this.value) * (SQUARE - 1));
		Ui.outlineRound(graphics, sx - 3, sy - 3, 7, 7, 3.5F, 0xFFFFFFFF);

		int hx = x;
		int hy = y + SQUARE + 8;
		int hw = STRIPS * strip;
		for (int i = 0; i < hw; i += 2) {
			graphics.fill(hx + i, hy, hx + i + 2, hy + 8, 0xFF000000 | Mth.hsvToRgb(i / (float) hw, 1.0F, 1.0F));
		}
		int marker = hx + Math.round(this.hue * (hw - 1));
		Ui.outlineRound(graphics, marker - 2, hy - 2, 5, 12, 2.0F, 0xFFFFFFFF);

		int px = x + SQUARE + 12;
		Ui.small(graphics, this.font, "HEX", px, y + 8, 0.7F, Ui.MUTED);
		Ui.round(graphics, px, y + 40, 28, 16, 4.0F, 0xFF000000 | this.original);
		Ui.round(graphics, px + 34, y + 40, 28, 16, 4.0F, 0xFF000000 | this.current());
		Ui.small(graphics, this.font, "was     now", px + 4, y + 60, 0.65F, Ui.MUTED);

		Ui.small(graphics, this.font, "Presets", px, y + 78, 0.7F, Ui.MUTED);
		int[] swatches = ClientScreen.SWATCHES;
		for (int i = 0; i < swatches.length; i++) {
			int cx = px + (i % 4) * 16;
			int cy = y + 88 + (i / 4) * 16;
			if (swatches[i] == this.current()) {
				Ui.outlineRound(graphics, cx - 2, cy - 2, 15, 15, 7.0F, accent);
			}
			Ui.round(graphics, cx, cy, 11, 11, 5.5F, 0xFF000000 | swatches[i]);
		}
		super.render(graphics, mouseX, mouseY, partialTick);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubled) {
		if (super.mouseClicked(event, doubled)) {
			return true;
		}
		if (event.button() != GLFW.GLFW_MOUSE_BUTTON_LEFT) {
			return false;
		}
		int x = this.left() + 12;
		int y = this.top() + 30;
		int w = (SQUARE / STRIPS) * STRIPS;
		double mx = event.x();
		double my = event.y();
		if (mx >= x && mx < x + w && my >= y && my < y + SQUARE) {
			this.dragging = 1;
		} else if (mx >= x && mx < x + w && my >= y + SQUARE + 6 && my < y + SQUARE + 18) {
			this.dragging = 2;
		} else {
			int px = x + SQUARE + 12;
			int[] swatches = ClientScreen.SWATCHES;
			for (int i = 0; i < swatches.length; i++) {
				int cx = px + (i % 4) * 16;
				int cy = y + 88 + (i / 4) * 16;
				if (mx >= cx - 1 && mx < cx + 12 && my >= cy - 1 && my < cy + 12) {
					this.apply(swatches[i]);
					return true;
				}
			}
			return false;
		}
		this.drag(mx, my);
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double deltaX, double deltaY) {
		if (this.dragging != 0) {
			this.drag(event.x(), event.y());
			return true;
		}
		return super.mouseDragged(event, deltaX, deltaY);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		this.dragging = 0;
		return super.mouseReleased(event);
	}

	private void drag(double mx, double my) {
		int x = this.left() + 12;
		int y = this.top() + 30;
		int w = (SQUARE / STRIPS) * STRIPS;
		if (this.dragging == 1) {
			this.saturation = Mth.clamp((float) (mx - x) / (w - 1), 0.0F, 1.0F);
			this.value = 1.0F - Mth.clamp((float) (my - y) / (SQUARE - 1), 0.0F, 1.0F);
		} else if (this.dragging == 2) {
			this.hue = Mth.clamp((float) (mx - x) / (w - 1), 0.0F, 0.999F);
		}
		this.hex.setFocused(false);
		this.push();
	}

	@Override
	public void onClose() {
		ClientConfig.save();
		dev.itemtweaks.config.ModConfig.save();
		this.minecraft.setScreen(this.parent);
	}

	private static float[] toHsv(int rgb) {
		float r = ((rgb >> 16) & 0xFF) / 255.0F;
		float g = ((rgb >> 8) & 0xFF) / 255.0F;
		float b = (rgb & 0xFF) / 255.0F;
		float max = Math.max(r, Math.max(g, b));
		float min = Math.min(r, Math.min(g, b));
		float delta = max - min;
		float h;
		if (delta == 0.0F) {
			h = 0.0F;
		} else if (max == r) {
			h = ((g - b) / delta) / 6.0F;
		} else if (max == g) {
			h = ((b - r) / delta + 2.0F) / 6.0F;
		} else {
			h = ((r - g) / delta + 4.0F) / 6.0F;
		}
		if (h < 0.0F) {
			h += 1.0F;
		}
		return new float[] {h, max == 0.0F ? 0.0F : delta / max, max};
	}
}
