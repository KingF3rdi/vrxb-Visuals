package dev.itemtweaks.client.ui;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.geom.RoundRectangle2D;
import java.awt.image.BufferedImage;
import java.util.function.Consumer;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.textures.FilterMode;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.util.Mth;
import org.joml.Matrix3x2f;
import net.minecraft.resources.Identifier;

import dev.itemtweaks.ItemTweaks;

/**
 * Rounded shapes as nine-slice textures: each is painted once with anti-aliasing and drawn as at most nine
 * textured quads, stretched to any size. Filling rounded shapes row by row cost hundreds of GUI elements per
 * pill, and every element is overlap-tested against the ones before it.
 *
 * FILL is a plain white rounded rect (tinted when drawn). LIGHT is the liquid-glass light on top of a body: a
 * bright rim that fades from the top edge down, a gloss over the upper part and a faint reflection along the
 * bottom. SHADOW is a soft drop shadow with room around the shape.
 */
public final class Glass {
	private static final int T = 64;
	private static final int R = 24;
	private static final int ST = 96;
	private static final int SM = 16;

	private static Identifier fill;
	private static Identifier light;
	private static Identifier shadow;

	private Glass() {
	}

	/** A rounded rect in physical pixels (the pose is already scaled by 1/guiScale). */
	public static void fill(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int argb) {
		if (pw <= 0 || ph <= 0 || (argb >>> 24) == 0) {
			return;
		}
		nine(graphics, fillTexture(), px, py, pw, ph, corner(radius, pw, ph), T, R, argb);
	}

	/** A rounded rect fading from top to bottom, in physical pixels. */
	public static void fillGradient(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int top, int bottom) {
		if (pw <= 0 || ph <= 0 || ((top | bottom) >>> 24) == 0) {
			return;
		}
		nine(graphics, fillTexture(), px, py, pw, ph, corner(radius, pw, ph), T, R, top, bottom);
	}

	/** A rounded-rect outline with an exact line thickness, as one GUI element (see RingState). */
	public static void ring(GuiGraphics graphics, float px, float py, float pw, float ph, float radius, float thickness, int argb) {
		if (pw <= 0 || ph <= 0 || (argb >>> 24) == 0) {
			return;
		}
		graphics.guiRenderState.submitGuiElement(RingState.of(new Matrix3x2f(graphics.pose()), px, py, pw, ph, radius, thickness, argb,
				graphics.scissorStack.peek()));
	}

	private static Identifier fillTexture() {
		if (fill == null) {
			fill = make("fill", T, g -> g.fill(new RoundRectangle2D.Float(0, 0, T, T, R * 2, R * 2)));
		}
		return fill;
	}

	/** Liquid-glass body: soft shadow, a see-through tinted body and the light on top. */
	public static void body(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int argb, int s) {
		body(graphics, px, py, pw, ph, radius, argb, s, true);
	}

	public static void body(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int argb, int s, boolean lit) {
		body(graphics, px, py, pw, ph, radius, argb, s, lit, 1.0F);
	}

	/** strength scales the shadow and the rim light; the body tint follows argb. */
	public static void body(GuiGraphics graphics, int px, int py, int pw, int ph, float radius, int argb, int s, boolean lit, float strength) {
		if (pw <= 0 || ph <= 0) {
			return;
		}
		int alpha = argb >>> 24;
		int shade = Math.round(Math.max(alpha, 0x60) * Mth.clamp(strength, 0.0F, 1.0F));
		int r = corner(radius, pw, ph);
		if (shadow == null) {
			shadow = make("shadow", ST, Glass::paintShadow);
		}
		if (light == null) {
			light = make("light", T, Glass::paintLight);
		}
		int m = Math.max(2, Math.round(r * SM / (float) R));
		nine(graphics, shadow, px - m, py - m + s, pw + m * 2, ph + m * 2, r + m, ST, R + SM, Math.round(0x90 * shade / 255.0F) << 24);
		fill(graphics, px, py, pw, ph, r, Ui.withAlpha(argb, Math.round(alpha * 0.62F)));
		if (lit) {
			nine(graphics, light, px, py, pw, ph, r, T, R, Ui.withAlpha(0xFFFFFF, shade));
		}
	}

	private static Identifier glow;

	/** A soft round glow: white in the middle, fading smoothly to nothing at the edge. Tinted when drawn. */
	public static Identifier glowTexture() {
		if (glow == null) {
			glow = make("glow", T, g -> {
				float[] stops = {0.0F, 0.18F, 0.45F, 0.75F, 1.0F};
				Color[] colors = {new Color(255, 255, 255, 255), new Color(255, 255, 255, 190), new Color(255, 255, 255, 70),
						new Color(255, 255, 255, 14), new Color(255, 255, 255, 0)};
				g.setPaint(new java.awt.RadialGradientPaint(T / 2.0F, T / 2.0F, T / 2.0F, stops, colors));
				g.fillRect(0, 0, T, T);
			});
		}
		return glow;
	}

	private static int corner(float radius, int pw, int ph) {
		return Math.max(1, Math.round(Math.min(radius, Math.min(pw, ph) / 2.0F)));
	}

	/** Draws a texture of size tex with corner size c as a nine-slice over the rect, corners drawn r pixels big. */
	private static void nine(GuiGraphics graphics, Identifier id, int x, int y, int w, int h, int r, int tex, int c, int color) {
		nine(graphics, id, x, y, w, h, r, tex, c, color, color);
	}

	private static void nine(GuiGraphics graphics, Identifier id, int x, int y, int w, int h, int r, int tex, int c, int color, int colorBottom) {
		float[] xs = {x, x + r, x + w - r, x + w};
		float[] ys = {y, y + r, y + h - r, y + h};
		float[] uv = {0.0F, c / (float) tex, (tex - c) / (float) tex, 1.0F};
		AbstractTexture texture = Minecraft.getInstance().getTextureManager().getTexture(id);
		graphics.guiRenderState.submitGuiElement(NineSliceState.of(RenderPipelines.GUI_TEXTURED,
				TextureSetup.singleTexture(texture.getTextureView(), texture.getSampler()), new Matrix3x2f(graphics.pose()),
				xs, ys, uv, color, colorBottom, graphics.scissorStack.peek()));
	}

	private static void paintLight(Graphics2D g) {
		float inset = 1.0F;
		RoundRectangle2D.Float shape = new RoundRectangle2D.Float(inset, inset, T - inset * 2, T - inset * 2, (R - inset) * 2, (R - inset) * 2);
		// gloss over the upper part
		g.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 70), 0, R, new Color(255, 255, 255, 0)));
		g.fill(shape);
		// faint reflection along the bottom
		g.setPaint(new GradientPaint(0, T - R * 0.7F, new Color(255, 255, 255, 0), 0, T, new Color(255, 255, 255, 34)));
		g.fill(shape);
		// rim: bright along the top, thin at the bottom
		g.setStroke(new BasicStroke(2.2F));
		g.setPaint(new GradientPaint(0, 0, new Color(255, 255, 255, 190), 0, T, new Color(255, 255, 255, 40)));
		g.draw(shape);
	}

	private static void paintShadow(Graphics2D g) {
		for (int d = SM; d >= 0; d--) {
			float f = 1.0F - d / (float) SM;
			int a = Math.round(14 * f * f);
			if (a <= 0) {
				continue;
			}
			float o = SM - d;
			g.setColor(new Color(0, 0, 0, a));
			g.fill(new RoundRectangle2D.Float(o, o, ST - o * 2, ST - o * 2, (R + d) * 2, (R + d) * 2));
		}
	}

	private static Identifier make(String name, int size, Consumer<Graphics2D> paint) {
		BufferedImage image = new BufferedImage(size, size, BufferedImage.TYPE_INT_ARGB);
		Graphics2D g = image.createGraphics();
		g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
		g.setRenderingHint(RenderingHints.KEY_STROKE_CONTROL, RenderingHints.VALUE_STROKE_PURE);
		g.setColor(Color.WHITE);
		paint.accept(g);
		g.dispose();
		NativeImage pixels = new NativeImage(size, size, true);
		for (int y = 0; y < size; y++) {
			for (int x = 0; x < size; x++) {
				pixels.setPixel(x, y, image.getRGB(x, y));
			}
		}
		Identifier id = ItemTweaks.id("glass/" + name);
		DynamicTexture texture = new DynamicTexture(() -> "vrxb glass " + name, pixels) {
			{
				sampler = RenderSystem.getSamplerCache().getClampToEdge(FilterMode.LINEAR);
			}
		};
		Minecraft.getInstance().getTextureManager().register(id, texture);
		return id;
	}
}
