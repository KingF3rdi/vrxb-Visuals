package dev.itemtweaks.client.ui;

import org.joml.Matrix3x2f;
import org.jspecify.annotations.Nullable;

import com.mojang.blaze3d.pipeline.RenderPipeline;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.gui.navigation.ScreenRectangle;
import net.minecraft.client.gui.render.TextureSetup;
import net.minecraft.client.gui.render.state.GuiElementRenderState;

/**
 * A whole nine-slice shape as one GUI element. Every GUI element is overlap-tested against the ones before it, so
 * nine separate blits per glass tile were what still cost FPS with the menu open; this emits the nine quads itself.
 * xs/ys are the four edges on each axis in the pose's units, uv the matching four texture coordinates (0..1).
 */
public record NineSliceState(
	RenderPipeline pipeline,
	TextureSetup textureSetup,
	Matrix3x2f pose,
	float[] xs,
	float[] ys,
	float[] uv,
	int color,
	int colorBottom,
	@Nullable ScreenRectangle scissorArea,
	@Nullable ScreenRectangle bounds
) implements GuiElementRenderState {
	public static NineSliceState of(RenderPipeline pipeline, TextureSetup texture, Matrix3x2f pose, float[] xs, float[] ys, float[] uv,
			int color, int colorBottom, @Nullable ScreenRectangle scissor) {
		ScreenRectangle area = new ScreenRectangle((int) Math.floor(xs[0]), (int) Math.floor(ys[0]),
				(int) Math.ceil(xs[3] - xs[0]), (int) Math.ceil(ys[3] - ys[0])).transformMaxBounds(pose);
		return new NineSliceState(pipeline, texture, pose, xs, ys, uv, color, colorBottom, scissor, scissor != null ? scissor.intersection(area) : area);
	}

	/** The vertical gradient at height y (color at the top edge, colorBottom at the bottom edge). */
	private int colorAt(float y) {
		if (this.color == this.colorBottom) {
			return this.color;
		}
		float t = (y - this.ys[0]) / Math.max(1.0F, this.ys[3] - this.ys[0]);
		int a = Math.round(((this.color >>> 24) & 0xFF) + ((((this.colorBottom >>> 24) & 0xFF) - ((this.color >>> 24) & 0xFF)) * t));
		int r = Math.round(((this.color >> 16) & 0xFF) + ((((this.colorBottom >> 16) & 0xFF) - ((this.color >> 16) & 0xFF)) * t));
		int g = Math.round(((this.color >> 8) & 0xFF) + ((((this.colorBottom >> 8) & 0xFF) - ((this.color >> 8) & 0xFF)) * t));
		int b = Math.round((this.color & 0xFF) + (((this.colorBottom & 0xFF) - (this.color & 0xFF)) * t));
		return (a << 24) | (r << 16) | (g << 8) | b;
	}

	@Override
	public void buildVertices(VertexConsumer buffer) {
		for (int row = 0; row < 3; row++) {
			if (this.ys[row + 1] <= this.ys[row]) {
				continue;
			}
			for (int col = 0; col < 3; col++) {
				if (this.xs[col + 1] <= this.xs[col]) {
					continue;
				}
				float x0 = this.xs[col];
				float x1 = this.xs[col + 1];
				float y0 = this.ys[row];
				float y1 = this.ys[row + 1];
				float u0 = this.uv[col];
				float u1 = this.uv[col + 1];
				float v0 = this.uv[row];
				float v1 = this.uv[row + 1];
				int top = this.colorAt(y0);
				int bottom = this.colorAt(y1);
				buffer.addVertexWith2DPose(this.pose, x0, y0).setUv(u0, v0).setColor(top);
				buffer.addVertexWith2DPose(this.pose, x0, y1).setUv(u0, v1).setColor(bottom);
				buffer.addVertexWith2DPose(this.pose, x1, y1).setUv(u1, v1).setColor(bottom);
				buffer.addVertexWith2DPose(this.pose, x1, y0).setUv(u1, v0).setColor(top);
			}
		}
	}
}
