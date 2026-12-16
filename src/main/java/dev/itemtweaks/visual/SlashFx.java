package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

/**
 * Slash hit effect: three blade swooshes cut across the target toward you, each a crescent with a white-hot core,
 * a colored body and a soft glow. The head of the arc races ahead and the tail catches up, so it reads as a swing.
 */
public final class SlashFx {
	private static final long DURATION = 430L;
	private static final RandomSource RANDOM = RandomSource.create();

	private record Slash(Vec3 center, Vector3f u, Vector3f v, float radius, float width, long born, int color) {
	}

	private static final List<Slash> SLASHES = new ArrayList<>();

	private SlashFx() {
	}

	public static void play(Vec3 target, int rgb) {
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
		Vector3f n = new Vector3f((float) (camera.x - target.x), (float) (camera.y - target.y), (float) (camera.z - target.z));
		if (n.lengthSquared() < 1.0E-4F) {
			n.set(0.0F, 0.0F, 1.0F);
		}
		n.normalize();
		Vector3f u = new Vector3f(n).cross(0.0F, 1.0F, 0.0F);
		if (u.lengthSquared() < 1.0E-4F) {
			u.set(1.0F, 0.0F, 0.0F);
		}
		u.normalize();
		Vector3f v = new Vector3f(u).cross(n).normalize();
		// between the target and you, so the swing passes "through your face"
		Vec3 center = target.add(n.x * 0.45, n.y * 0.45, n.z * 0.45);
		int[] colors = {rgb & 0xFFFFFF, 0x6BE4FF, BoxFx.mix(rgb, 0xFFB040, 0.55F)};
		long now = System.currentTimeMillis();
		for (int i = 0; i < 3; i++) {
			float roll = (RANDOM.nextFloat() - 0.5F) * 1.6F + i * 2.1F;
			Vector3f ru = new Vector3f(u).mul(Mth.cos(roll)).add(new Vector3f(v).mul(Mth.sin(roll)));
			Vector3f rv = new Vector3f(v).mul(Mth.cos(roll)).sub(new Vector3f(u).mul(Mth.sin(roll)));
			Vec3 jitter = new Vec3((RANDOM.nextFloat() - 0.5F) * 0.3F, (RANDOM.nextFloat() - 0.5F) * 0.3F, (RANDOM.nextFloat() - 0.5F) * 0.3F);
			SLASHES.add(new Slash(center.add(jitter), ru, rv, 0.85F + RANDOM.nextFloat() * 0.45F, 0.16F + RANDOM.nextFloat() * 0.06F,
					now + i * 65L, colors[i]));
		}
		while (SLASHES.size() > 18) {
			SLASHES.remove(0);
		}
	}

	public static void render(WorldRenderContext context) {
		if (SLASHES.isEmpty()) {
			return;
		}
		Vec3 camera = Minecraft.getInstance().gameRenderer.getMainCamera().position();
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.debugQuads());
		PoseStack.Pose pose = context.matrices().last();
		long now = System.currentTimeMillis();
		Iterator<Slash> iterator = SLASHES.iterator();
		while (iterator.hasNext()) {
			Slash slash = iterator.next();
			float t = (now - slash.born) / (float) DURATION;
			if (t >= 1.0F) {
				iterator.remove();
				continue;
			}
			if (t > 0.0F) {
				arc(buffer, pose, slash, slash.center.subtract(camera), t);
			}
		}
	}

	private static void arc(VertexConsumer buffer, PoseStack.Pose pose, Slash slash, Vec3 c, float t) {
		float sweep = 2.5F;
		float start = -1.25F;
		float head = ease(Math.min(1.0F, t * 1.9F));
		float tail = ease(Math.max(0.0F, (t - 0.2F) / 0.8F));
		if (head - tail < 0.01F) {
			return;
		}
		float fade = 1.0F - t * t;
		int segments = 20;
		// offset (share of width), alpha, whiteness
		float[][] profile = {{0.0F, 0.95F, 0.85F}, {0.3F, 0.85F, 0.3F}, {0.65F, 0.55F, 0.0F}, {1.0F, 0.2F, 0.0F}, {2.2F, 0.0F, 0.0F}};
		for (int s = 0; s < segments; s++) {
			float s0 = s / (float) segments;
			float s1 = (s + 1) / (float) segments;
			float a0 = start + sweep * Mth.lerp(s0, tail, head);
			float a1 = start + sweep * Mth.lerp(s1, tail, head);
			// thick in the middle, a sharp point at the leading edge
			float w0 = slash.width * (float) Math.pow(Mth.sin(Mth.PI * s0), 0.7);
			float w1 = slash.width * (float) Math.pow(Mth.sin(Mth.PI * s1), 0.7);
			Vector3f r0 = radial(slash, a0);
			Vector3f r1 = radial(slash, a1);
			Vector3f p0 = new Vector3f(r0).mul(slash.radius).add((float) c.x, (float) c.y, (float) c.z);
			Vector3f p1 = new Vector3f(r1).mul(slash.radius).add((float) c.x, (float) c.y, (float) c.z);
			for (int i = 0; i + 1 < profile.length; i++) {
				for (int sign = -1; sign <= 1; sign += 2) {
					float in = profile[i][0] * sign;
					float out = profile[i + 1][0] * sign;
					int cin = BoxFx.mix(slash.color, 0xFFFFFF, profile[i][2]);
					int cout = BoxFx.mix(slash.color, 0xFFFFFF, profile[i + 1][2]);
					vertex(buffer, pose, p0, r0, in * w0, cin, profile[i][1] * fade);
					vertex(buffer, pose, p1, r1, in * w1, cin, profile[i][1] * fade);
					vertex(buffer, pose, p1, r1, out * w1, cout, profile[i + 1][1] * fade);
					vertex(buffer, pose, p0, r0, out * w0, cout, profile[i + 1][1] * fade);
				}
			}
		}
	}

	private static Vector3f radial(Slash slash, float angle) {
		return new Vector3f(slash.u).mul(Mth.cos(angle)).add(new Vector3f(slash.v).mul(Mth.sin(angle)));
	}

	private static void vertex(VertexConsumer buffer, PoseStack.Pose pose, Vector3f p, Vector3f dir, float offset, int rgb, float alpha) {
		buffer.addVertex(pose, p.x + dir.x * offset, p.y + dir.y * offset, p.z + dir.z * offset)
			.setColor((Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255) << 24) | (rgb & 0xFFFFFF));
	}

	private static float ease(float x) {
		return 1.0F - (1.0F - x) * (1.0F - x) * (1.0F - x);
	}
}
