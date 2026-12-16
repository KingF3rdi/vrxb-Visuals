package dev.itemtweaks.visual;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.fabricmc.fabric.api.client.rendering.v1.world.WorldRenderContext;
import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import dev.itemtweaks.config.ClientConfig;

/**
 * Shatter kill effect: the body breaks into its parts (head, torso, arms, legs, with their real skin), which fly
 * apart, tumble and fade out, together with a few glass shards with glowing edges, a short beam of light and a puff
 * of smoke. The vanilla corpse is hidden while it plays.
 */
public final class ShatterFx {
	private static final long DURATION = 1500L;
	private static final String[] PARTS = {"head", "body", "right_arm", "left_arm", "right_leg", "left_leg"};

	private record Piece(ModelPart part, PartPose pose, Vector3f velocity, Vector3f spin) {
	}

	private record Shard(Vector3f a, Vector3f b, Vector3f c, Vector3f velocity, Vector3f spin, int edge) {
	}

	private record Burst(int hideId, Identifier texture, List<Piece> pieces, List<Shard> shards, Vec3 feet, float bodyYaw, float scale,
			float height, long born, int color) {
	}

	private static final List<Burst> BURSTS = new ArrayList<>();

	private ShatterFx() {
	}

	/** True while the body of this entity is being shown in pieces instead. */
	public static boolean hides(int entityId) {
		for (Burst burst : BURSTS) {
			if (burst.hideId == entityId && System.currentTimeMillis() - burst.born < DURATION) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Breaks victim apart at feet. hide is whether the real body should disappear meanwhile (not for previews, which
	 * borrow your own model).
	 */
	@SuppressWarnings({"unchecked", "rawtypes"})
	public static void burst(LivingEntity victim, Vec3 feet, boolean hide) {
		Minecraft minecraft = Minecraft.getInstance();
		RandomSource random = RandomSource.create();
		List<Piece> pieces = new ArrayList<>();
		Identifier texture = null;
		float yaw = 0.0F;
		float scale = 1.0F;
		float height = 1.8F;
		if (victim != null) {
			height = victim.getBbHeight();
			EntityRenderer<? super LivingEntity, ?> renderer = minecraft.getEntityRenderDispatcher().getRenderer(victim);
			EntityRenderState state = renderer.createRenderState(victim, 1.0F);
			if (renderer instanceof LivingEntityRenderer living && state instanceof LivingEntityRenderState pose) {
				EntityModel model = living.getModel();
				model.setupAnim(pose); // the pose it died in
				texture = living.getTextureLocation(pose);
				yaw = pose.bodyRot;
				scale = pose.scale;
				ModelPart root = model.root();
				for (String name : PARTS) {
					if (root.hasChild(name)) {
						ModelPart part = root.getChild(name);
						pieces.add(new Piece(part, part.storePose(), fling(random, 2.6F), tumble(random)));
					}
				}
				if (pieces.isEmpty()) {
					pieces.add(new Piece(root, root.storePose(), fling(random, 0.6F), tumble(random).mul(0.3F)));
				}
			}
		}
		List<Shard> shards = new ArrayList<>();
		for (int i = 0; i < 7; i++) {
			float size = 0.25F + random.nextFloat() * 0.35F;
			Vector3f a = new Vector3f(0.0F, size, 0.0F);
			Vector3f b = new Vector3f(-size * (0.5F + random.nextFloat() * 0.5F), -size * 0.6F, 0.0F);
			Vector3f c = new Vector3f(size * (0.4F + random.nextFloat() * 0.6F), -size * (0.3F + random.nextFloat() * 0.5F), 0.0F);
			Vector3f velocity = fling(random, 3.2F);
			velocity.y = Math.abs(velocity.y) * 0.5F + 0.8F; // world space: up
			shards.add(new Shard(a, b, c, velocity, tumble(random), i % 2 == 0 ? 0x6BE4FF : -1));
		}
		BURSTS.add(new Burst(hide && victim != null ? victim.getId() : Integer.MIN_VALUE, texture, pieces, shards, feet, yaw, scale, height,
				System.currentTimeMillis(), ClientConfig.get().effectColor & 0xFFFFFF));
		if (BURSTS.size() > 6) {
			BURSTS.remove(0);
		}
		if (minecraft.level != null) {
			for (int i = 0; i < 22; i++) {
				double x = feet.x + (random.nextDouble() - 0.5) * 0.8;
				double y = feet.y + random.nextDouble() * height;
				double z = feet.z + (random.nextDouble() - 0.5) * 0.8;
				minecraft.level.addParticle(i % 3 == 0 ? ParticleTypes.CLOUD : ParticleTypes.POOF, x, y, z,
						(random.nextDouble() - 0.5) * 0.12, random.nextDouble() * 0.08, (random.nextDouble() - 0.5) * 0.12);
			}
		}
	}

	/** Outward and up in model space (y points down there), blocks per second. */
	private static Vector3f fling(RandomSource random, float speed) {
		float angle = random.nextFloat() * Mth.TWO_PI;
		float out = speed * (0.45F + random.nextFloat() * 0.55F);
		return new Vector3f(Mth.cos(angle) * out, -(1.2F + random.nextFloat() * 1.8F), Mth.sin(angle) * out);
	}

	private static Vector3f tumble(RandomSource random) {
		return new Vector3f(random.nextFloat() - 0.5F, random.nextFloat() - 0.5F, random.nextFloat() - 0.5F).mul(14.0F);
	}

	public static void render(WorldRenderContext context) {
		if (BURSTS.isEmpty()) {
			return;
		}
		Minecraft minecraft = Minecraft.getInstance();
		Vec3 camera = minecraft.gameRenderer.getMainCamera().position();
		long now = System.currentTimeMillis();
		PoseStack stack = context.matrices();
		Iterator<Burst> iterator = BURSTS.iterator();
		while (iterator.hasNext()) {
			Burst burst = iterator.next();
			float t = (now - burst.born) / (float) DURATION;
			if (t >= 1.0F) {
				iterator.remove();
				continue;
			}
			float secs = (now - burst.born) / 1000.0F;
			float alpha = 1.0F - smooth(0.3F, 1.0F, t);
			Vec3 at = burst.feet.subtract(camera);
			if (burst.texture != null) {
				pieces(stack, context, burst, at, secs, t, alpha, minecraft);
			}
			VertexConsumer quads = context.consumers().getBuffer(RenderTypes.debugQuads());
			PoseStack.Pose pose = stack.last();
			beam(quads, pose, at, burst.height, t, burst.color);
			shards(quads, pose, at.add(0.0, burst.height * 0.6, 0.0), burst, secs, alpha);
		}
	}

	private static void pieces(PoseStack stack, WorldRenderContext context, Burst burst, Vec3 at, float secs, float t, float alpha, Minecraft minecraft) {
		VertexConsumer buffer = context.consumers().getBuffer(RenderTypes.entityTranslucent(burst.texture));
		int light = minecraft.level == null ? 0xF000F0 : LevelRenderer.getLightColor(minecraft.level, BlockPos.containing(burst.feet.add(0.0, 1.0, 0.0)));
		int color = (Math.round(alpha * 255) << 24) | 0xFFFFFF;
		stack.pushPose();
		stack.translate(at.x, at.y, at.z);
		stack.mulPose(Axis.YP.rotationDegrees(180.0F - burst.bodyYaw));
		stack.scale(-burst.scale, -burst.scale, burst.scale); // the same flip LivingEntityRenderer applies
		stack.translate(0.0F, -1.501F, 0.0F);
		float drag = 1.0F - (float) Math.exp(-secs * 2.2F); // pieces slow down as they fly, like through air
		for (Piece piece : burst.pieces) {
			PartPose rest = piece.pose;
			float px = rest.x() / 16.0F;
			float py = rest.y() / 16.0F;
			float pz = rest.z() / 16.0F;
			stack.pushPose();
			stack.translate(piece.velocity.x * drag * 0.45F, piece.velocity.y * drag * 0.45F + 2.2F * secs * secs, piece.velocity.z * drag * 0.45F);
			stack.translate(px, py, pz);
			stack.mulPose(new Quaternionf().rotateXYZ(piece.spin.x * drag * 0.3F, piece.spin.y * drag * 0.3F, piece.spin.z * drag * 0.3F));
			float shrink = 1.0F - 0.35F * t;
			stack.scale(shrink, shrink, shrink);
			stack.translate(-px, -py, -pz);
			PartPose current = piece.part.storePose();
			piece.part.loadPose(rest);
			piece.part.render(stack, buffer, light, OverlayTexture.NO_OVERLAY, color);
			piece.part.loadPose(current);
			stack.popPose();
		}
		stack.popPose();
	}

	/** A short pillar of white light that shoots up and thins out. */
	private static void beam(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, float height, float t, int rgb) {
		float life = Mth.clamp(t / 0.45F, 0.0F, 1.0F);
		if (life >= 1.0F) {
			return;
		}
		float fade = (1.0F - life) * (1.0F - life);
		float top = height + 6.0F * (1.0F - (1.0F - life) * (1.0F - life) * (1.0F - life));
		Vector3f toCamera = new Vector3f((float) -at.x, 0.0F, (float) -at.z);
		Vector3f side = toCamera.lengthSquared() < 1.0E-4F ? new Vector3f(1.0F, 0.0F, 0.0F) : new Vector3f(toCamera.z, 0.0F, -toCamera.x).normalize();
		float width = 0.55F * (1.0F - life * 0.6F);
		float[][] bands = {{0.0F, 0.95F, 1.0F}, {0.25F, 0.6F, 0.85F}, {0.55F, 0.25F, 0.3F}, {1.0F, 0.0F, 0.0F}};
		for (int i = 0; i + 1 < bands.length; i++) {
			for (int sign = -1; sign <= 1; sign += 2) {
				float o0 = sign * bands[i][0] * width;
				float o1 = sign * bands[i + 1][0] * width;
				int c0 = argb(BoxFx.mix(rgb, 0xFFFFFF, bands[i][2]), bands[i][1] * fade);
				int c1 = argb(BoxFx.mix(rgb, 0xFFFFFF, bands[i + 1][2]), bands[i + 1][1] * fade);
				quad(buffer, pose, at, side, o0, o1, -0.2F, top, c0, c1);
			}
		}
	}

	private static void quad(VertexConsumer buffer, PoseStack.Pose pose, Vec3 at, Vector3f side, float o0, float o1, float y0, float y1, int c0, int c1) {
		float x = (float) at.x;
		float y = (float) at.y;
		float z = (float) at.z;
		int t0 = c0 & 0x00FFFFFF; // the top fades out
		int t1 = c1 & 0x00FFFFFF;
		buffer.addVertex(pose, x + side.x * o0, y + y0, z + side.z * o0).setColor(c0);
		buffer.addVertex(pose, x + side.x * o1, y + y0, z + side.z * o1).setColor(c1);
		buffer.addVertex(pose, x + side.x * o1, y + y1, z + side.z * o1).setColor(t1);
		buffer.addVertex(pose, x + side.x * o0, y + y1, z + side.z * o0).setColor(t0);
	}

	/** Flat triangles of glass, almost clear in the middle with bright colored edges, tumbling outward. */
	private static void shards(VertexConsumer buffer, PoseStack.Pose pose, Vec3 center, Burst burst, float secs, float alpha) {
		float drag = 1.0F - (float) Math.exp(-secs * 2.0F);
		for (Shard shard : burst.shards) {
			Vector3f offset = new Vector3f(shard.velocity).mul(drag * 0.5F).add(0.0F, -1.6F * secs * secs, 0.0F);
			Quaternionf turn = new Quaternionf().rotateXYZ(shard.spin.x * secs * 0.25F, shard.spin.y * secs * 0.25F, shard.spin.z * secs * 0.25F);
			Vector3f base = new Vector3f((float) center.x, (float) center.y, (float) center.z).add(offset);
			Vector3f a = turn.transform(new Vector3f(shard.a)).add(base);
			Vector3f b = turn.transform(new Vector3f(shard.b)).add(base);
			Vector3f c = turn.transform(new Vector3f(shard.c)).add(base);
			int fill = argb(0xDDEBFF, 0.22F * alpha);
			buffer.addVertex(pose, a.x, a.y, a.z).setColor(fill);
			buffer.addVertex(pose, b.x, b.y, b.z).setColor(fill);
			buffer.addVertex(pose, c.x, c.y, c.z).setColor(fill);
			buffer.addVertex(pose, c.x, c.y, c.z).setColor(fill);
			int edge = shard.edge < 0 ? burst.color : shard.edge;
			BoxFx.Look look = new BoxFx.Look(2.5F, 9.0F, 0.95F * alpha, 0.3F * alpha, 0.0F, false, edge, edge);
			BoxFx.line(buffer, pose, a, b, look);
			BoxFx.line(buffer, pose, b, c, look);
			BoxFx.line(buffer, pose, c, a, look);
		}
	}

	private static int argb(int rgb, float alpha) {
		return (Math.round(Mth.clamp(alpha, 0.0F, 1.0F) * 255) << 24) | (rgb & 0xFFFFFF);
	}

	private static float smooth(float from, float to, float x) {
		float t = Mth.clamp((x - from) / (to - from), 0.0F, 1.0F);
		return t * t * (3.0F - 2.0F * t);
	}
}
