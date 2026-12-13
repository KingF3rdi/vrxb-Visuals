package dev.itemtweaks.visual;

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
			submitWings(poseStack, collector, config.wingsColor, flap);
			poseStack.popPose();
		}
	}

	private static void submitHat(PoseStack poseStack, SubmitNodeCollector collector, int rgb, boolean helmet) {
		float grow = helmet ? 1.1F : 0.0F;
		float base = -8.0F - grow;
		int red = 0xFF000000 | rgb;
		int white = 0xFFF2F2F2;
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			box(pose, buffer, -4.6F - grow, base - 1.6F, -4.6F - grow, 4.6F + grow, base + 0.2F, 4.6F + grow, white);
			float y = base - 1.6F;
			float[] half = {4.0F, 3.2F, 2.4F, 1.6F};
			float back = 0.0F;
			for (float size : half) {
				float s = size + grow * 0.8F;
				box(pose, buffer, -s, y - 1.6F, -s + back, s, y, s + back, red);
				y -= 1.6F;
				back += 0.55F;
			}
			box(pose, buffer, -1.0F, y - 1.8F, -1.0F + back, 1.0F, y, 1.0F + back, white);
		});
	}

	private static void submitHalo(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float age, boolean raised) {
		float y = (raised ? -14.5F : -11.0F) + Mth.sin(age * 0.08F) * 0.5F;
		float spin = age * 0.02F;
		collector.submitCustomGeometry(poseStack, RenderTypes.debugQuads(), (pose, buffer) -> {
			ring(pose, buffer, y, 4.2F, 5.2F, spin, 0xF0000000 | rgb);
			ring(pose, buffer, y + 0.05F, 3.4F, 6.4F, spin, 0x38000000 | rgb);
		});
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
