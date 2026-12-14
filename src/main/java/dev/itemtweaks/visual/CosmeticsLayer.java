package dev.itemtweaks.visual;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

import dev.itemtweaks.config.ClientConfig;

/** Client-side cosmetics drawn on your own player: a voxel hat, a halo, and bat wings. Other players never see them. */
public final class CosmeticsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final float PX = 1.0F / 16.0F;

	public CosmeticsLayer(RenderLayerParent<AvatarRenderState, PlayerModel> parent) {
		super(parent);
	}

	@Override
	public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, AvatarRenderState state, float yaw, float pitch) {
		Minecraft minecraft = Minecraft.getInstance();
		if (minecraft.player == null || state.id != minecraft.player.getId() || state.isInvisible || state.isSpectator) {
			return;
		}
		ClientConfig config = ClientConfig.get();
		PlayerModel model = this.getParentModel();

		if (config.hat || config.halo) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			model.head.translateAndRotate(poseStack);
			boolean helmet = !state.headEquipment.isEmpty();
			if (config.hat) {
				submitHat(poseStack, collector, config.hatColor, helmet);
			}
			if (config.halo) {
				submitHalo(poseStack, collector, config.haloColor, state.ageInTicks, helmet || config.hat);
			}
			poseStack.popPose();
		}

		if (config.wings && !state.isFallFlying && state.chestEquipment.getItem() != net.minecraft.world.item.Items.ELYTRA) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			model.body.translateAndRotate(poseStack);
			float speed = state.isCrouching ? 0.08F : 0.16F;
			float flap = Mth.sin(state.ageInTicks * speed) * 0.5F + 0.5F;
			if (config.wingStyle == 1) {
				submitWings(poseStack, collector, config.wingsColor, flap);
			} else {
				submitCrystalWings(poseStack, collector, config.wingsColor, 0.4F + flap * 0.3F, state.ageInTicks);
			}
			poseStack.popPose();
		}

		if (config.crystals) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			submitOrbit(poseStack, collector, config.crystalsColor, state.ageInTicks);
			poseStack.popPose();
		}
	}

	private static final Mesh.Material FUR = new Mesh.Material(0xF4F4F4, 1.0F, 0.0F, 0.08F, 6.0F, 0.55F, 0.05F, 0.0F);

	private static Mesh.Material fabric(int rgb) {
		return new Mesh.Material(rgb, 1.0F, 0.0F, 0.35F, 18.0F, 0.3F, 0.0F, 0.0F);
	}

	/** Additive glow: emissive only, its alpha sets the strength. */
	private static Mesh.Material glow(int rgb, float strength) {
		return new Mesh.Material(rgb, Mth.clamp(strength, 0.0F, 1.0F), 0.0F, 0.0F, 1.0F, 0.0F, 0.9F, 0.0F);
	}

	private static int lighten(int rgb, float amount) {
		int r = (rgb >> 16) & 0xFF;
		int g = (rgb >> 8) & 0xFF;
		int b = rgb & 0xFF;
		return (Math.round(r + (255 - r) * amount) << 16) | (Math.round(g + (255 - g) * amount) << 8) | Math.round(b + (255 - b) * amount);
	}

	/** Model-unit transform: positions in skin pixels, output in blocks. */
	private static Matrix4f px() {
		return new Matrix4f().scale(PX);
	}

	/** A soft cap: smooth cone leaning back, a fur brim and a pom-pom. */
	private static void submitHat(PoseStack poseStack, SubmitNodeCollector collector, int rgb, boolean helmet) {
		float grow = helmet ? 1.1F : 0.0F;
		float base = -8.0F - grow;
		float r = 4.4F + grow;
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, fabric(rgb));
			mesh.transform(px().translate(0.0F, base - 0.6F, 0.0F));
			mesh.lathe(new float[][] {
				{0.0F, r, 0.0F}, {-2.0F, r * 0.86F, 0.3F}, {-4.0F, r * 0.66F, 1.0F}, {-5.6F, r * 0.46F, 2.0F},
				{-6.8F, r * 0.28F, 3.2F}, {-7.6F, r * 0.12F, 4.4F}, {-7.9F, 0.0F, 5.0F}
			}, 24);
			mesh.material(FUR);
			mesh.transform(px().translate(0.0F, base, 0.0F));
			mesh.torus(r, 1.05F, 24, 8);
			mesh.transform(px().translate(0.0F, base - 8.4F, 5.2F));
			mesh.lathe(new float[][] {
				{1.3F, 0.0F, 0.0F}, {0.9F, 0.95F, 0.0F}, {0.0F, 1.35F, 0.0F}, {-0.9F, 0.95F, 0.0F}, {-1.3F, 0.0F, 0.0F}
			}, 14);
		});
	}

	/** A polished metal ring with a counter-turning outer band, orbiting gems and a soft emissive glow. */
	private static void submitHalo(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float age, boolean raised) {
		float y = (raised ? -14.5F : -11.5F) + Mth.sin(age * 0.08F) * 0.5F;
		float spin = age * 0.03F;
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, Mesh.Material.gold(rgb));
			mesh.transform(px().translate(0.0F, y, 0.0F).rotateY(spin));
			mesh.torus(4.4F, 0.55F, 32, 8);
			mesh.material(Mesh.Material.chrome(lighten(rgb, 0.55F)));
			mesh.transform(px().translate(0.0F, y, 0.0F).rotateX(0.12F).rotateY(-spin * 1.6F));
			mesh.torus(5.7F, 0.16F, 40, 5);
			mesh.material(Mesh.Material.crystal(lighten(rgb, 0.3F), 0.7F));
			for (int i = 0; i < 4; i++) {
				float a = -spin * 1.6F + i * Mth.HALF_PI;
				mesh.transform(px().translate(Mth.cos(a) * 5.7F, y + Mth.sin(age * 0.12F + i) * 0.3F, Mth.sin(a) * 5.7F).rotateY(age * 0.1F));
				mesh.gem(0.6F);
			}
		});
		collector.submitCustomGeometry(poseStack, RenderTypes.dragonRays(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, true, glow(lighten(rgb, 0.2F), 0.28F + 0.08F * Mth.sin(age * 0.15F)));
			mesh.transform(px().translate(0.0F, y, 0.0F));
			mesh.torus(4.4F, 1.25F, 24, 6);
		});
	}

	/** Wings of faceted crystal shards in two layers, each with a glowing core; energy pulses run out along them. */
	private static void submitCrystalWings(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float open, float age) {
		float[] lift = {0.75F, 0.42F, 0.12F, -0.2F, -0.52F, -0.82F};
		float[] length = {13.0F, 15.5F, 14.0F, 11.5F, 9.0F, 6.5F};
		Mesh.Material glass = Mesh.Material.crystal(rgb, 0.32F);
		Mesh.Material inner = Mesh.Material.crystal(lighten(rgb, 0.25F), 0.45F);
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, glass);
			for (float side = -1.0F; side <= 1.0F; side += 2.0F) {
				for (int i = 0; i < lift.length; i++) {
					mesh.material(glass);
					mesh.transform(shard(side, 1.8F, 3.0F, 2.6F, open, lift[i], 0.0F).scale(1.0F, length[i] / 10.0F, 1.0F));
					mesh.crystal(6, 1.05F - i * 0.06F, 10.0F, 2.2F, 1.0F, i * 0.4F);
					mesh.material(inner);
					mesh.transform(shard(side, 1.8F, 3.4F, 3.6F, open + 0.18F, lift[i] - 0.13F, 0.3F).scale(1.0F, length[i] * 0.6F / 10.0F, 1.0F));
					mesh.crystal(5, 0.7F, 10.0F, 1.8F, 0.8F, i * 0.7F);
				}
				mesh.material(Mesh.Material.chrome(lighten(rgb, 0.6F)));
				mesh.transform(px().translate(side * 1.8F, 3.0F, 2.8F).rotateY(age * 0.05F));
				mesh.gem(1.2F);
			}
		});
		collector.submitCustomGeometry(poseStack, RenderTypes.dragonRays(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, true, glow(rgb, 0.4F));
			for (float side = -1.0F; side <= 1.0F; side += 2.0F) {
				for (int i = 0; i < lift.length; i++) {
					float pulse = 0.5F + 0.5F * Mth.sin(age * 0.18F - i * 0.9F);
					mesh.material(glow(lighten(rgb, 0.35F), 0.3F + 0.6F * pulse * pulse));
					mesh.transform(shard(side, 1.8F, 3.0F, 2.6F, open, lift[i], 0.0F).scale(1.0F, length[i] * 0.85F / 10.0F, 1.0F));
					mesh.crystal(4, 0.32F, 10.0F, 1.2F, 0.4F, 0.0F);
				}
			}
		});
	}

	/** Places a shard at the wing root, pointing out to the side, swung back by open and tilted up by lift. */
	private static Matrix4f shard(float side, float x, float y, float z, float open, float lift, float roll) {
		float h = Mth.cos(lift);
		Vector3f dir = new Vector3f(side * h * Mth.cos(open), -Mth.sin(lift), h * Mth.sin(open)).normalize();
		return px().translate(side * x, y, z).rotate(new Quaternionf().rotationTo(0.0F, 1.0F, 0.0F, dir.x, dir.y, dir.z)).rotateY(roll);
	}

	/** Three crystals orbiting the body, bobbing and spinning, with glowing cores. */
	private static void submitOrbit(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float age) {
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, Mesh.Material.crystal(rgb, 0.4F));
			for (int k = 0; k < 3; k++) {
				mesh.transform(orbit(k, age));
				mesh.crystal(6, 1.1F, 3.6F, 1.6F, 1.6F, 0.0F);
			}
		});
		collector.submitCustomGeometry(poseStack, RenderTypes.dragonRays(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, true, glow(lighten(rgb, 0.3F), 0.5F));
			for (int k = 0; k < 3; k++) {
				mesh.material(glow(lighten(rgb, 0.3F), 0.35F + 0.25F * Mth.sin(age * 0.2F + k * 2.0F)));
				mesh.transform(orbit(k, age).scale(0.5F, 0.8F, 0.5F));
				mesh.crystal(4, 1.1F, 3.6F, 1.2F, 1.2F, 0.0F);
			}
		});
	}

	private static Matrix4f orbit(int k, float age) {
		float a = age * 0.045F + k * (Mth.TWO_PI / 3.0F);
		float y = 5.0F + Mth.sin(age * 0.09F + k * 2.1F) * 1.5F;
		return px().translate(Mth.cos(a) * 10.0F, y, Mth.sin(a) * 10.0F).rotateY(age * 0.07F + k).rotateZ(0.25F).translate(0.0F, -1.8F, 0.0F);
	}

	private static void submitWings(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float flap) {
		int membrane = 0xE6000000 | rgb;
		int bone = 0xFF000000 | darken(rgb, 0.45F);
		float open = 0.35F + flap * 0.45F;
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			wing(pose, buffer, 1.0F, open, membrane, bone);
			wing(pose, buffer, -1.0F, open, membrane, bone);
		});
	}

	/** One bat wing: a fan of membrane panels between finger bones, swung back by {@code open} radians. */
	private static void wing(PoseStack.Pose pose, VertexConsumer buffer, float side, float open, int membrane, int bone) {
		float rootX = side * 1.5F * PX;
		float rootY = 2.5F * PX;
		float rootZ = 2.6F * PX;
		float[][] tips = {
			{15.0F, -7.0F},
			{14.0F, 4.0F},
			{10.0F, 9.0F},
			{5.5F, 11.0F},
			{1.5F, 10.0F}
		};
		float[][] sags = {
			{12.5F, 1.0F},
			{10.5F, 6.0F},
			{7.0F, 8.0F},
			{3.0F, 8.5F}
		};
		float cos = Mth.cos(open);
		float sin = Mth.sin(open);
		Vector3f root = new Vector3f(rootX, rootY, rootZ);
		Vector3f elbow = place(side, 6.0F, -4.5F, rootX, rootY, rootZ, cos, sin);
		for (int i = 0; i < tips.length - 1; i++) {
			Vector3f a = place(side, tips[i][0], tips[i][1], rootX, rootY, rootZ, cos, sin);
			Vector3f sag = place(side, sags[i][0], sags[i][1], rootX, rootY, rootZ, cos, sin);
			Vector3f b = place(side, tips[i + 1][0], tips[i + 1][1], rootX, rootY, rootZ, cos, sin);
			Vector3f hub = i == 0 ? elbow : root;
			quad(pose, buffer, hub, a, sag, b, membrane);
			if (i == 0) {
				quad(pose, buffer, root, elbow, b, b, membrane);
			}
		}
		strut(pose, buffer, root, elbow, bone);
		strut(pose, buffer, elbow, place(side, tips[0][0], tips[0][1], rootX, rootY, rootZ, cos, sin), bone);
		for (int i = 1; i < tips.length; i++) {
			strut(pose, buffer, elbow, place(side, tips[i][0], tips[i][1], rootX, rootY, rootZ, cos, sin), bone);
		}
	}

	private static Vector3f place(float side, float out, float up, float rootX, float rootY, float rootZ, float cos, float sin) {
		float x = out * PX;
		return new Vector3f(rootX + side * x * cos, rootY + up * PX, rootZ + x * sin);
	}

	private static void strut(PoseStack.Pose pose, VertexConsumer buffer, Vector3f from, Vector3f to, int color) {
		float w = 0.45F * PX;
		Vector3f up = new Vector3f(0.0F, w, 0.0F);
		quad(pose, buffer, new Vector3f(from).sub(up), new Vector3f(to).sub(up), new Vector3f(to).add(up), new Vector3f(from).add(up), color);
		Vector3f depth = new Vector3f(0.0F, 0.0F, w);
		quad(pose, buffer, new Vector3f(from).sub(depth), new Vector3f(to).sub(depth), new Vector3f(to).add(depth), new Vector3f(from).add(depth), color);
	}

	private static void ring(PoseStack.Pose pose, VertexConsumer buffer, float y, float inner, float outer, float spin, int color) {
		int segments = 28;
		for (int i = 0; i < segments; i++) {
			float a0 = spin + (float) (i * Math.PI * 2.0 / segments);
			float a1 = spin + (float) ((i + 1) * Math.PI * 2.0 / segments);
			Vector3f p0 = new Vector3f(Mth.cos(a0) * inner * PX, y * PX, Mth.sin(a0) * inner * PX);
			Vector3f p1 = new Vector3f(Mth.cos(a0) * outer * PX, y * PX, Mth.sin(a0) * outer * PX);
			Vector3f p2 = new Vector3f(Mth.cos(a1) * outer * PX, y * PX, Mth.sin(a1) * outer * PX);
			Vector3f p3 = new Vector3f(Mth.cos(a1) * inner * PX, y * PX, Mth.sin(a1) * inner * PX);
			quad(pose, buffer, p0, p1, p2, p3, color);
		}
	}

	/** An axis-aligned box in model pixels with simple face shading, since the debug pipeline has no lighting. */
	private static void box(PoseStack.Pose pose, VertexConsumer buffer, float x0, float y0, float z0, float x1, float y1, float z1, int color) {
		float ax = x0 * PX;
		float ay = y0 * PX;
		float az = z0 * PX;
		float bx = x1 * PX;
		float by = y1 * PX;
		float bz = z1 * PX;
		int top = color;
		int side = shade(color, 0.82F);
		int front = shade(color, 0.7F);
		int bottom = shade(color, 0.55F);
		quad(pose, buffer, v(ax, ay, az), v(bx, ay, az), v(bx, ay, bz), v(ax, ay, bz), top);
		quad(pose, buffer, v(ax, by, az), v(ax, by, bz), v(bx, by, bz), v(bx, by, az), bottom);
		quad(pose, buffer, v(ax, ay, az), v(ax, by, az), v(bx, by, az), v(bx, ay, az), front);
		quad(pose, buffer, v(ax, ay, bz), v(bx, ay, bz), v(bx, by, bz), v(ax, by, bz), front);
		quad(pose, buffer, v(ax, ay, az), v(ax, ay, bz), v(ax, by, bz), v(ax, by, az), side);
		quad(pose, buffer, v(bx, ay, az), v(bx, by, az), v(bx, by, bz), v(bx, ay, bz), side);
	}

	private static Vector3f v(float x, float y, float z) {
		return new Vector3f(x, y, z);
	}

	private static void quad(PoseStack.Pose pose, VertexConsumer buffer, Vector3f a, Vector3f b, Vector3f c, Vector3f d, int color) {
		buffer.addVertex(pose, a.x, a.y, a.z).setColor(color);
		buffer.addVertex(pose, b.x, b.y, b.z).setColor(color);
		buffer.addVertex(pose, c.x, c.y, c.z).setColor(color);
		buffer.addVertex(pose, d.x, d.y, d.z).setColor(color);
	}

	private static int shade(int argb, float amount) {
		return (argb & 0xFF000000) | darken(argb & 0xFFFFFF, amount);
	}

	private static int darken(int rgb, float amount) {
		int r = Math.round(((rgb >> 16) & 0xFF) * amount);
		int g = Math.round(((rgb >> 8) & 0xFF) * amount);
		int b = Math.round((rgb & 0xFF) * amount);
		return (r << 16) | (g << 8) | b;
	}
}
