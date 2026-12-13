package dev.itemtweaks.config;

import java.util.Locale;

import net.minecraft.util.Mth;

public final class Theme {
	public static final int DEFAULT_BACKGROUND = 0x12161D;
	public static final float DEFAULT_BACKGROUND_OPACITY = 0.72F;
	public static final int DEFAULT_ACCENT = 0x3DDCFF;
	public static final int DEFAULT_BUTTON = 0x1C2836;
	public static final float DEFAULT_BUTTON_OPACITY = 0.8F;

	public enum Background {
		SOLID,
		GRADIENT,
		GLASS;

		public static Background from(String raw) {
			if (raw == null) {
				return GLASS;
			}
			return switch (raw.toLowerCase(Locale.ROOT)) {
				case "solid" -> SOLID;
				case "gradient" -> GRADIENT;
				case "glass" -> GLASS;
				default -> GLASS;
			};
		}
	}

	public enum Buttons {
		FLAT,
		OUTLINE,
		SOFT;

		public static Buttons from(String raw) {
			if (raw == null) {
				return SOFT;
			}
			return switch (raw.toLowerCase(Locale.ROOT)) {
				case "flat" -> FLAT;
				case "outline" -> OUTLINE;
				case "soft" -> SOFT;
				default -> SOFT;
			};
		}
	}

	private Background background = Background.GLASS;
	private Buttons buttons = Buttons.SOFT;
	private int backgroundRgb = DEFAULT_BACKGROUND;
	private float backgroundOpacity = DEFAULT_BACKGROUND_OPACITY;
	private int accentRgb = DEFAULT_ACCENT;
	private int buttonRgb = DEFAULT_BUTTON;
	private float buttonOpacity = DEFAULT_BUTTON_OPACITY;

	public void reset() {
		this.background = Background.GLASS;
		this.buttons = Buttons.SOFT;
		this.backgroundRgb = DEFAULT_BACKGROUND;
		this.backgroundOpacity = DEFAULT_BACKGROUND_OPACITY;
		this.accentRgb = DEFAULT_ACCENT;
		this.buttonRgb = DEFAULT_BUTTON;
		this.buttonOpacity = DEFAULT_BUTTON_OPACITY;
	}

	public void read(String background, String buttons, String backgroundColor, String accentColor, String buttonColor) {
		if (background != null) {
			this.background = Background.from(background);
		}
		if (buttons != null) {
			this.buttons = Buttons.from(buttons);
		}
		applyColor(backgroundColor, true, false);
		applyColor(accentColor, false, false);
		applyColor(buttonColor, false, true);
	}

	private void applyColor(String raw, boolean background, boolean button) {
		if (raw == null || raw.isBlank()) {
			return;
		}
		int[] parsed = ModConfig.parseColorAndOpacity(raw);
		if (parsed == null) {
			return;
		}
		if (background) {
			this.backgroundRgb = parsed[0];
			if (parsed[1] >= 0) {
				this.backgroundOpacity = parsed[1] / 255.0F;
			}
		} else if (button) {
			this.buttonRgb = parsed[0];
			if (parsed[1] >= 0) {
				this.buttonOpacity = parsed[1] / 255.0F;
			}
		} else {
			this.accentRgb = parsed[0];
		}
	}

	public Background background() {
		return this.background;
	}

	public void setBackground(Background background) {
		this.background = background == null ? Background.GLASS : background;
	}

	public Buttons buttons() {
		return this.buttons;
	}

	public void setButtons(Buttons buttons) {
		this.buttons = buttons == null ? Buttons.SOFT : buttons;
	}

	public int backgroundRgb() {
		return this.backgroundRgb;
	}

	public void setBackgroundRgb(int rgb) {
		this.backgroundRgb = rgb & 0xFFFFFF;
	}

	public float backgroundOpacity() {
		return this.backgroundOpacity;
	}

	public void setBackgroundOpacity(float opacity) {
		this.backgroundOpacity = Mth.clamp(opacity, 0.0F, 1.0F);
	}

	public int accentRgb() {
		return this.accentRgb;
	}

	public void setAccentRgb(int rgb) {
		this.accentRgb = rgb & 0xFFFFFF;
	}

	public int buttonRgb() {
		return this.buttonRgb;
	}

	public void setButtonRgb(int rgb) {
		this.buttonRgb = rgb & 0xFFFFFF;
	}

	public float buttonOpacity() {
		return this.buttonOpacity;
	}

	public void setButtonOpacity(float opacity) {
		this.buttonOpacity = Mth.clamp(opacity, 0.0F, 1.0F);
	}

	public int backgroundArgb() {
		return argb(this.backgroundRgb, this.backgroundOpacity);
	}

	public int accentArgb() {
		return 0xFF000000 | this.accentRgb;
	}

	public int buttonArgb(float strength) {
		float scaled = this.buttonOpacity * strength;
		return argb(this.buttonRgb, scaled);
	}

	public String backgroundHex() {
		return hex(this.backgroundRgb, this.backgroundOpacity);
	}

	public String accentHex() {
		return String.format("#%06X", this.accentRgb);
	}

	public String buttonHex() {
		return hex(this.buttonRgb, this.buttonOpacity);
	}

	public String backgroundName() {
		return this.background.name().toLowerCase(Locale.ROOT);
	}

	public String buttonsName() {
		return this.buttons.name().toLowerCase(Locale.ROOT);
	}

	public static int argb(int rgb, float opacity) {
		float clamped = Mth.clamp(opacity, 0.0F, 1.0F);
		return (Math.round(clamped * 255.0F) << 24) | (rgb & 0xFFFFFF);
	}

	public static String hex(int rgb, float opacity) {
		int alpha = Math.round(Mth.clamp(opacity, 0.0F, 1.0F) * 255.0F);
		return String.format("#%06X%02X", rgb & 0xFFFFFF, alpha);
	}
}
