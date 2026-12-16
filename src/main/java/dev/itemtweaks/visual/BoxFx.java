package dev.itemtweaks.visual;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;

/**
 * Boxes drawn as camera-facing ribbons instead of debug lines: the width is set in screen pixels at every
 * distance, the line gets a half-pixel soft edge (anti-aliasing), and the glow is a wide ribbon that fades to
 * nothing, so there is no hard rectangle around it.
 */
final class BoxFx {
	record Look(float linePx, float glowPx, float lineAlpha, float glowAlpha, float fillAlpha, boolean corners, int top, int bottom) {
	}

	private static final int[][] EDGES = {
		{0, 1}, {1, 3}, {3, 2}, {2, 0}, {4, 5}, {5, 7}, {7, 6}, {6, 4}, {0, 4}, {1, 5}, {2, 6}, {3, 7}
	};

	private BoxFx() {
	}

	/** Size of one screen pixel in blocks at the given distance from the camera. */
	private static float pixel(float distance) {
		Minecraft minecraft = Minecraft.getInstance();
		float fov = minecraft.options.fov().get().floatValue();
		int height = Math.max(1, minecraft.getWindow().getHeight());
		return (float) (2.0 * Math.max(distance, 0.05F) * Math.tan(Math.toRadians(fov) * 0.5) / height);
	}

	/** box is camera-relative. */
	static void draw(VertexConsumer buffer, PoseStack.Pose pose, AABB box, Look look) {
		Vector3f[] corner = new Vector3f[8];
		int[] color = new int[8];
		for (int i = 0; i < 8; i++) {
			float x = (float) ((i & 1) == 0 ? box.minX : box.maxX);
			float y = (float) ((i & 4) == 0 ? box.minY : box.maxY);
			float z = (float) ((i & 2) == 0 ? box.minZ : box.maxZ);
			corner[i] = new Vector3f(x, y, z);
			color[i] = (i & 4) == 0 ? look.bottom() : look.top();
		}
		if (look.fillAlpha() > 0.005F) {
			fill(buffer, pose, corner, color, look.fillAlpha());
		}
		for (int[] edge : EDGES) {
			Vector3f a = corner[edge[0]];
			Vector3f b = corner[edge[1]];
			int ca = color[edge[0]];
			int cb = color[edge[1]];
			if (look.corners()) {
				// a bracket at each end of the edge
				Vector3f a2 = new Vector3f(a).lerp(b, 0.24F);
				Vector3f b2 = new Vector3f(b).lerp(a, 0.24F);
				edge(buffer, pose, a, a2, ca, mix(ca, cb, 0.24F), look);
				edge(buffer, pose, b2, b, mix(ca, cb, 0.76F), cb, look);
			} else {
				edge(buffer, pose, a, b, ca, cb, look);
			}
		}
	}

	/** One glowing line from a to b (camera-relative) in the look's top color. */
	static void line(VertexConsumer buffer, PoseStack.Pose pose, Vector3f a, Vector3f b, Look look) {
		edge(buffer, pose, a, b, look.top(), look.top(), look);
	}

	private static void edge(VertexConsumer buffer, PoseStack.Pose pose, Vector3f a, Vector3f b, int ca, int cb, Look look) {
		Vector3f dir = new Vector3f(b).sub(a);
		Vector3f sa = side(dir, a);
		Vector3f sb = side(dir, b);
		float pa = pixel(a.length());
		float pb = pixel(b.length());
		if (look.glowAlpha() > 0.005F) {
			float g = look.glowPx();
			// two falloff bands per side approximate a gaussian edge
			band(buffer, pose, a, b, sa, sb, 0.0F, 0.0F, g * 0.35F * pa, g * 0.35F * pb, ca, cb, look.glowAlpha(), look.glowAlpha() * 0.4F);
			band(buffer, pose, a, b, sa, sb, g * 0.35F * pa, g * 0.35F * pb, g * pa, g * pb, ca, cb, look.glowAlpha() * 0.4F, 0.0F);
		}
		// liquid: a tube of glowing liquid, bright streak in the middle, see-through body, lighter rim, soft edge.
		// pure: a thinner solid line in the color itself, only the very core a touch hotter.
		boolean pure = dev.itemtweaks.config.ClientConfig.get().pureGlow;
		float half = look.linePx() * (pure ? 0.3F : 0.5F);
		float la = look.lineAlpha();
		float[][] profile = pure ? PURE : LIQUID;
		float edgeWhite = pure ? 0.0F : 0.25F;
		for (int i = 0; i + 1 < profile.length; i++) {
			float[] p = profile[i];
			float[] q = profile[i + 1];
			band(buffer, pose, a, b, sa, sb, p[0] * half * pa, p[0] * half * pb, q[0] * half * pa, q[0] * half * pb,
				whiten(ca, p[2]), whiten(cb, p[2]), whiten(ca, q[2]), whiten(cb, q[2]), la * p[1], la * q[1]);
		}
		band(buffer, pose, a, b, sa, sb, half * pa, half * pb, (half + 0.9F) * pa, (half + 0.9F) * pb,
			whiten(ca, edgeWhite), whiten(cb, edgeWhite), ca, cb, la * profile[profile.length - 1][1], 0.0F);
	}

	// offset (share of half), alpha (share of the line alpha), whiteness
	private static final float[][] LIQUID = {
		{0.0F, 0.95F, 0.7F},
		{0.22F, 0.7F, 0.35F},
		{0.5F, 0.42F, 0.0F},
		{0.82F, 0.5F, 0.1F},
		{1.0F, 0.78F, 0.25F}
	};
	private static final float[][] PURE = {
		{0.0F, 1.0F, 0.45F},
		{0.35F, 1.0F, 0.12F},
		{0.7F, 1.0F, 0.0F},
		{1.0F, 0.85F, 0.0F}
	};

	private static int whiten(int rgb, float amount) {
		return mix(rgb, 0xFFFFFF, amount);
	}

	private static Vector3f side(Vector3f dir, Vector3f at) {
		Vector3f s = new Vector3f(dir).cross(at); // at is camera-relative, so it also points along the view ray
		float len = s.length();
		return len < 1.0E-6F ? new Vector3f(0.0F, 1.0F, 0.0F) : s.div(len);
	}

	/** Both sides of a strip from offset inner to outer (blocks, per end); alpha goes from innerAlpha to outerAlpha. */
	private static void band(VertexConsumer buffer, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f sa, Vector3f sb, float innerA, float innerB,
			float outerA, float outerB, int ca, int cb, float innerAlpha, float outerAlpha) {
		band(buffer, pose, a, b, sa, sb, innerA, innerB, outerA, outerB, ca, cb, ca, cb, innerAlpha, outerAlpha);
	}

	/** Same, with its own colors on the inner and outer side of the strip. */
	private static void band(VertexConsumer buffer, PoseStack.Pose pose, Vector3f a, Vector3f b, Vector3f sa, Vector3f sb, float innerA, float innerB,
			float outerA, float outerB, int innerCa, int innerCb, int outerCa, int outerCb, float innerAlpha, float outerAlpha) {
		for (int sign = -1; sign <= 1; sign += 2) {
			vertex(buffer, pose, a, sa, sign * innerA, innerCa, innerAlpha);
			vertex(buffer, pose, b, sb, sign * innerB, innerCb, innerAlpha);
			vertex(buffer, pose, b, sb, sign * outerB, outerCb, outerAlpha);
			vertex(buffer, pose, a, sa, sign * outerA, outerCa, outerAlpha);
		}
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vector3f p, Vector3f side, float offset, int rgb, float alpha) {
		buffer.addVertex(pose, p.x + side.x * offset, p.y + side.y * offset, p.z + side.z * offset)
			.setColor(((int) (Mth.clamp(alpha, 0.0F, 1.0F) * 255) << 24) | (rgb & 0xFFFFFF));
	}

	private static void fill(VertexConsumer buffer, PoseStack.Pose pose, Vector3f[] c, int[] color, float alpha) {
		int[][] faces = {{0, 1, 3, 2}, {4, 6, 7, 5}, {0, 4, 5, 1}, {2, 3, 7, 6}, {0, 2, 6, 4}, {1, 5, 7, 3}};
		for (int[] face : faces) {
			for (int i : face) {
				buffer.addVertex(pose, c[i].x, c[i].y, c[i].z).setColor(((int) (alpha * 255) << 24) | (color[i] & 0xFFFFFF));
			}
		}
	}

	static int mix(int a, int b, float t) {
		int r = Math.round(Mth.lerp(t, (a >> 16) & 0xFF, (b >> 16) & 0xFF));
		int g = Math.round(Mth.lerp(t, (a >> 8) & 0xFF, (b >> 8) & 0xFF));
		int bl = Math.round(Mth.lerp(t, a & 0xFF, b & 0xFF));
		return (r << 16) | (g << 8) | bl;
	}

	/** Top and bottom color for a mode: 0 own color, 1 gradient to second, 2 rainbow moving over time. */
	static int[] colors(int mode, int primary, int secondary, float speed) {
		if (mode == 2) {
			float h = (System.currentTimeMillis() % 100000L) / 1000.0F * (0.05F + speed * 0.4F);
			return new int[] {Mth.hsvToRgb(h % 1.0F, 0.7F, 1.0F) & 0xFFFFFF, Mth.hsvToRgb((h + 0.25F) % 1.0F, 0.7F, 1.0F) & 0xFFFFFF};
		}
		if (mode == 1) {
			return new int[] {secondary, primary};
		}
		return new int[] {primary, primary};
	}
}
