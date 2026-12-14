package dev.itemtweaks.visual;

import org.joml.Matrix4f;
import org.joml.Vector4f;

import net.minecraft.world.phys.Vec3;

/** The camera matrices from the last world frame, so HUD elements can sit on top of things in the world. */
public final class Projection {
	private static final Matrix4f viewProjection = new Matrix4f();
	private static Vec3 camera = Vec3.ZERO;
	private static boolean ready;
	private static float focal = 1.0F;

	private Projection() {
	}

	public static void capture(Vec3 cameraPos, Matrix4f view, Matrix4f projection) {
		camera = cameraPos;
		viewProjection.set(projection).mul(view);
		focal = projection.m11();
		ready = true;
	}

	/** Returns {x, y, depth} in GUI pixels, or null when the point is behind the camera. */
	public static float[] toGui(Vec3 world, int guiWidth, int guiHeight) {
		if (!ready) {
			return null;
		}
		Vector4f clip = new Vector4f((float) (world.x - camera.x), (float) (world.y - camera.y), (float) (world.z - camera.z), 1.0F);
		viewProjection.transform(clip);
		if (clip.w <= 0.05F) {
			return null;
		}
		float ndcX = clip.x / clip.w;
		float ndcY = clip.y / clip.w;
		return new float[] {(ndcX * 0.5F + 0.5F) * guiWidth, (1.0F - (ndcY * 0.5F + 0.5F)) * guiHeight, clip.w};
	}

	/** GUI pixels one block covers at this depth (toGui()[2]), like the world camera sees it. */
	public static float pixelsPerBlock(float depth, int guiHeight) {
		return focal * guiHeight * 0.5F / Math.max(depth, 0.05F);
	}

	/** Rounds a GUI coordinate onto a physical pixel so a tag's pieces stay locked together. */
	public static float snap(float gui) {
		int s = dev.itemtweaks.client.ui.Ui.scale();
		return Math.round(gui * s) / (float) s;
	}
}
