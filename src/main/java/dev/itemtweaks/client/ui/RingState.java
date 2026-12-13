package dev.itemtweaks.client.ui;

import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;
import net.minecraft.client.renderer.RenderPipelines;

/**
 * A rounded-rect outline of exact thickness as one GUI element: quads between the outer edge (corner radius r) and
 * the inner edge (radius r - t). Drawing it row by row took a fill per row and pixel, each one overlap-tested.
 */
public record RingState(
	Matrix3x2f pose,
	float x,
	float y,
	float w,
	float h,
	float r,
	float t,
	int color,
	@Nullable ScreenRectangle scissorArea,
	@Nullable ScreenRectangle bounds
) implements GuiElementRenderState {
	private static final int SEGMENTS = 6;

	public static RingState of(Matrix3x2f pose, float x, float y, float w, float h, float r, float t, int color, @Nullable ScreenRectangle scissor) {
		ScreenRectangle area = new ScreenRectangle((int) Math.floor(x), (int) Math.floor(y), (int) Math.ceil(w), (int) Math.ceil(h)).transformMaxBounds(pose);
		return new RingState(pose, x, y, w, h, r, t, color, scissor, scissor != null ? scissor.intersection(area) : area);
	}

	@Override
	public RenderPipeline pipeline() {
		return RenderPipelines.GUI;
	}

	@Override
	public TextureSetup textureSetup() {
		return TextureSetup.noTexture();
	}

	@Override
	public void buildVertices(VertexConsumer buffer) {
		float ro = Math.min(this.r, Math.min(this.w, this.h) / 2.0F);
		float inset = Math.max(ro, this.t); // inner corners keep their centers unless the line is thicker than the radius
		float ri = Math.max(0.0F, ro - this.t);
		// corner centers, outer and inner, in order top-left, top-right, bottom-right, bottom-left
		float[][] outer = {{this.x + ro, this.y + ro}, {this.x + this.w - ro, this.y + ro}, {this.x + this.w - ro, this.y + this.h - ro}, {this.x + ro, this.y + this.h - ro}};
		float[][] inner = {{this.x + inset, this.y + inset}, {this.x + this.w - inset, this.y + inset}, {this.x + this.w - inset, this.y + this.h - inset}, {this.x + inset, this.y + this.h - inset}};
		float prevOx = 0;
		float prevOy = 0;
		float prevIx = 0;
		float prevIy = 0;
		float firstOx = 0;
		float firstOy = 0;
		float firstIx = 0;
		float firstIy = 0;
		boolean first = true;
		for (int corner = 0; corner < 4; corner++) {
			double start = Math.PI * (1.0 + corner * 0.5); // 180, 270, 360, 450 degrees (y points down)
			for (int i = 0; i <= SEGMENTS; i++) {
				double a = start + Math.PI * 0.5 * i / SEGMENTS;
				float cos = (float) Math.cos(a);
				float sin = (float) Math.sin(a);
				float ox = outer[corner][0] + cos * ro;
				float oy = outer[corner][1] + sin * ro;
				float ix = inner[corner][0] + cos * ri;
				float iy = inner[corner][1] + sin * ri;
				if (first) {
					firstOx = ox;
					firstOy = oy;
					firstIx = ix;
					firstIy = iy;
					first = false;
				} else {
					this.quad(buffer, prevOx, prevOy, ox, oy, ix, iy, prevIx, prevIy);
				}
				prevOx = ox;
				prevOy = oy;
				prevIx = ix;
				prevIy = iy;
			}
		}
		this.quad(buffer, prevOx, prevOy, firstOx, firstOy, firstIx, firstIy, prevIx, prevIy);
	}

	private void quad(VertexConsumer buffer, float ax, float ay, float bx, float by, float cx, float cy, float dx, float dy) {
		buffer.addVertexWith2DPose(this.pose, ax, ay).setColor(this.color);
		buffer.addVertexWith2DPose(this.pose, dx, dy).setColor(this.color);
		buffer.addVertexWith2DPose(this.pose, cx, cy).setColor(this.color);
		buffer.addVertexWith2DPose(this.pose, bx, by).setColor(this.color);
	}
}
