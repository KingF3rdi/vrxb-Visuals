package dev.itemtweaks.config;

public final class HighlightStyle {
	public static final int DEFAULT_RGB = 0x3DDCFF;
	public static final float DEFAULT_OPACITY = 0.55F;

	private int rgb;
	private float opacity;
	private Shape shape = Shape.GLASS;

	public HighlightStyle(int rgb, float opacity) {
		this.rgb = rgb & 0xFFFFFF;
		this.opacity = clamp(opacity);
	}

	public int rgb() {
		return this.rgb;
	}

	public float opacity() {
		return this.opacity;
	}

	public void setRgb(int rgb) {
		this.rgb = rgb & 0xFFFFFF;
	}

	public void setOpacity(float opacity) {
		this.opacity = clamp(opacity);
	}

	public Shape shape() {
		return this.shape;
	}

	public void setShape(Shape shape) {
		this.shape = shape == null ? Shape.SOLID : shape;
	}

	public boolean glow() {
		return this.shape == Shape.GLOW;
	}

	public int argb(float strength) {
		float scaled = this.opacity * strength;
		if (scaled < 0.0F) {
			scaled = 0.0F;
		}
		if (scaled > 1.0F) {
			scaled = 1.0F;
		}
		return (Math.round(scaled * 255.0F) << 24) | this.rgb;
	}

	public int redByte() {
		return (this.rgb >> 16) & 0xFF;
	}

	public int greenByte() {
		return (this.rgb >> 8) & 0xFF;
	}

	public int blueByte() {
		return this.rgb & 0xFF;
	}

	public float red() {
		return this.redByte() / 255.0F;
	}

	public float green() {
		return this.greenByte() / 255.0F;
	}

	public float blue() {
		return this.blueByte() / 255.0F;
	}

	public int argb() {
		return (alphaByte() << 24) | this.rgb;
	}

	public int edgeArgb() {
		int alpha = Math.min(255, this.alphaByte() + 110);
		return (alpha << 24) | this.rgb;
	}

	public String hex() {
		return String.format("#%06X%02X", this.rgb, this.alphaByte());
	}

	private int alphaByte() {
		return Math.round(this.opacity * 255.0F);
	}

	public enum Shape {
		SOLID,
		GLOW,
		GLASS;

		public static Shape from(String raw) {
			if (raw != null && raw.equalsIgnoreCase("glow")) {
				return GLOW;
			}
			if (raw != null && raw.equalsIgnoreCase("glass")) {
				return GLASS;
			}
			return SOLID;
		}
	}

	private static float clamp(float opacity) {
		if (opacity < 0.0F) {
			return 0.0F;
		}
		if (opacity > 1.0F) {
			return 1.0F;
		}
		return opacity;
	}
}
