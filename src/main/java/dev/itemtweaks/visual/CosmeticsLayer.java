package dev.itemtweaks.visual;

import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.player.PlayerModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.AvatarRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.util.Mth;

import dev.itemtweaks.config.ClientConfig;

/**
 * Client-side cosmetics drawn on your own player: a knitted beanie, a scarf, a halo, wings and orbiting crystals.
 * Other players never see them. Clothes are real geometry (ribs, folds, stitches) with fabric shading, and the
 * loose parts (pom-pom, scarf ends) swing as you walk.
 */
public final class CosmeticsLayer extends RenderLayer<AvatarRenderState, PlayerModel> {
	private static final float PX = 1.0F / 16.0F;
	/** How much further back things on the back sit over a chestplate (armor is drawn a pixel outside the body). */
	private static final float ARMOR_BACK = 1.1F;
	/**
	 * Solid cosmetics write depth, unlike debug quads: otherwise armor drawn after them paints over a cape or scarf even
	 * where the cloth is in front. See-through parts (crystal glass, glow) keep the debug quads.
	 */
	private static final net.minecraft.client.renderer.rendertype.RenderType SOLID = net.minecraft.client.renderer.rendertype.RenderType.create(
		"itemtweaks_cosmetics",
		net.minecraft.client.renderer.rendertype.RenderSetup.builder(net.minecraft.client.renderer.RenderPipelines.register(
			com.mojang.blaze3d.pipeline.RenderPipeline.builder(net.minecraft.client.renderer.RenderPipelines.DEBUG_FILLED_SNIPPET)
				.withLocation(dev.itemtweaks.ItemTweaks.id("pipeline/cosmetics"))
				.withCull(false)
				.withDepthWrite(true)
				.build())).createRenderSetup());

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
		// loose cloth bounces twice per stride and drifts a little in the air when you stand still
		float stride = state.walkAnimationPos * 0.6662F;
		float speed = Math.min(1.0F, state.walkAnimationSpeed);
		float bounce = Mth.sin(stride * 2.0F) * speed * 0.6F + Mth.sin(state.ageInTicks * 0.05F) * 0.12F;
		float swing = Mth.sin(stride) * speed * 0.7F;

		if (config.hat || config.halo) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			model.head.translateAndRotate(poseStack);
			boolean helmet = !state.headEquipment.isEmpty();
			if (config.hat) {
				submitBeanie(poseStack, collector, config.hatColor, helmet, bounce, swing);
			}
			if (config.halo) {
				submitHalo(poseStack, collector, config.haloColor, state.ageInTicks, helmet || config.hat);
			}
			poseStack.popPose();
		}

		if (config.scarf) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			model.body.translateAndRotate(poseStack);
			submitScarf(poseStack, collector, config.scarfColor, !state.chestEquipment.isEmpty(), bounce, swing);
			poseStack.popPose();
		}

		if (config.cape && !state.isFallFlying && state.chestEquipment.getItem() != net.minecraft.world.item.Items.ELYTRA) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			model.body.translateAndRotate(poseStack);
			submitCape(poseStack, collector, config.capeColor, !state.chestEquipment.isEmpty(), state);
			poseStack.popPose();
		}

		if (config.wings && !state.isFallFlying && state.chestEquipment.getItem() != net.minecraft.world.item.Items.ELYTRA) {
			poseStack.pushPose();
			model.root().translateAndRotate(poseStack);
			model.body.translateAndRotate(poseStack);
			float flapSpeed = state.isCrouching ? 0.08F : 0.16F;
			float flap = Mth.sin(state.ageInTicks * flapSpeed) * 0.5F + 0.5F;
			if (!state.chestEquipment.isEmpty()) {
				poseStack.translate(0.0F, 0.0F, ARMOR_BACK * PX); // a chestplate sticks out a pixel; the roots sit on it, not in it
			}
			if (config.wingStyle == 2) {
				submitShadowWings(poseStack, collector, config.wingsColor, flap, state.ageInTicks);
			} else if (config.wingStyle == 1) {
				submitBatWings(poseStack, collector, config.wingsColor, flap);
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

	private static int darken(int rgb, float amount) {
		int r = Math.round(((rgb >> 16) & 0xFF) * amount);
		int g = Math.round(((rgb >> 8) & 0xFF) * amount);
		int b = Math.round((rgb & 0xFF) * amount);
		return (r << 16) | (g << 8) | b;
	}

	/** Model-unit transform: positions in skin pixels, output in blocks. */
	private static Matrix4f px() {
		return new Matrix4f().scale(PX);
	}

	private static float fract(float value) {
		return value - Mth.floor(value);
	}

	// ---- beanie ----

	private static final int RIBS = 22;

	/** A knitted beanie: a ribbed, folded-up cuff, a stockinette crown that slouches back, and a pom-pom. */
	private static void submitBeanie(PoseStack poseStack, SubmitNodeCollector collector, int rgb, boolean helmet, float bounce, float swing) {
		float grow = helmet ? 1.1F : 0.0F;
		float slouch = 1.7F + bounce * 0.5F;
		collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, Mesh.Material.knit(rgb));
			mesh.transform(px());
			mesh.surface(RIBS * 4, 40, (u, v, out) -> beanie(u, v, grow, slouch, out));
			Vector3f crown = new Vector3f();
			beanie(0.0F, 1.0F, grow, slouch, crown);
			crown.add(swing * 0.6F, -1.5F + Math.abs(bounce) * 0.3F, 0.4F + bounce * 0.7F);
			mesh.material(new Mesh.Material(lighten(rgb, 0.3F), 1.0F, 0.0F, 0.03F, 4.0F, 0.85F, 0.0F, 0.0F, 0.1F));
			mesh.surface(26, 16, (u, v, out) -> ball(u, v, crown, 2.0F, 0.14F, out));
		});
	}

	/** One point of the beanie: v runs from the cuff's bottom edge (0) to the top of the crown (1). */
	private static float beanie(float u, float v, float grow, float slouch, Vector3f out) {
		float a = u * Mth.TWO_PI;
		float c = Mth.cos(a);
		float s = Mth.sin(a);
		float bottom = -4.3F - grow * 0.5F; // just above the eyes
		float cuffTop = bottom - 2.4F;
		float crownTop = -10.8F - grow;
		float rib = 0.5F + 0.5F * Mth.cos(a * RIBS);
		if (v < 0.34F) {
			// a folded double layer of 2x2 rib: thick, with rounded edges and ridges you can see
			float t = v / 0.34F;
			float edge = Mth.sin(t * Mth.PI);
			float r = (4.55F + grow + 0.25F + 0.3F * (float) Math.sqrt(edge) + 0.17F * rib) * square(c, s, 10.0F);
			out.set(c * r, Mth.lerp(t, bottom, cuffTop), s * r);
			return (0.74F + 0.26F * rib) * (0.82F + 0.18F * (float) Math.sqrt(edge));
		}
		float t = (v - 0.34F) / 0.66F;
		float e = t * Mth.HALF_PI;
		float yStart = cuffTop - 0.15F;
		// the crown hugs the blocky head low down and rounds off toward the top, then flops back
		float shape = Mth.lerp((float) Math.sqrt(t), 10.0F, 2.2F);
		float folds = 0.12F * Mth.sin(a * 3.0F + t * 4.0F) * t * (1.0F - t) * 4.0F
				+ 0.3F * Math.max(0.0F, s) * Mth.sin(t * Mth.PI * 3.0F) * t;
		// stays wide past the flat top of the head, then closes in a soft dome
		float r = ((4.6F + grow) * (float) Math.pow(Math.max(0.0F, Mth.cos(e)), 0.6F) + folds) * square(c, s, shape);
		float y = yStart - (yStart - crownTop) * (float) Math.pow(Mth.sin(e), 0.8F) + 0.9F * t * t * t;
		out.set(c * r, y, s * r + slouch * t * t);
		// stockinette: rows of little V stitches, darker just under the cuff where it folds over
		float stitch = fract(fract(t * 10.0F) + Math.abs(fract(u * RIBS) - 0.5F));
		float tone = 0.86F + 0.14F * Mth.sin(stitch * Mth.PI);
		return tone * (1.0F - 0.28F * (1.0F - Mth.clamp(t / 0.12F, 0.0F, 1.0F)));
	}

	/** Radius scale of a rounded square (superellipse) in direction (c, s): 2 is a circle, higher is boxier. */
	private static float square(float c, float s, float exponent) {
		return (float) Math.pow(Math.pow(Math.abs(c), exponent) + Math.pow(Math.abs(s), exponent), -1.0 / exponent);
	}

	/** A soft ball; fluff roughens the surface and its tone like yarn ends. */
	private static float ball(float u, float v, Vector3f center, float radius, float fluff, Vector3f out) {
		float a = u * Mth.TWO_PI;
		float b = v * Mth.PI;
		float x = Mth.sin(b) * Mth.cos(a);
		float y = Mth.cos(b);
		float z = Mth.sin(b) * Mth.sin(a);
		float noise = Mth.sin(x * 9.0F + 1.3F) * Mth.sin(y * 8.0F + 0.7F) * Mth.sin(z * 10.0F + 2.1F)
				+ 0.5F * Mth.sin(x * 17.0F + y * 13.0F) * Mth.sin(z * 15.0F - y * 11.0F);
		float r = radius * (1.0F + fluff * noise);
		out.set(center).add(x * r, y * r, z * r);
		return 1.0F - fluff * 1.3F * (0.5F - 0.5F * noise);
	}

	// ---- scarf ----

	/** A chunky knit scarf: wrapped twice around the neck with two ends hanging in front, striped and fringed. */
	private static void submitScarf(PoseStack poseStack, SubmitNodeCollector collector, int rgb, boolean armor, float bounce, float swing) {
		float grow = armor ? 1.12F : 1.0F;
		collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, Mesh.Material.knit(rgb));
			mesh.transform(px().scale(grow, 1.0F, grow));
			mesh.surface(64, 12, (u, v, out) -> loop(u, v, 1.1F, 3.5F, 2.9F, 0.5F, out));
			mesh.surface(64, 12, (u, v, out) -> loop(u, v, 2.6F, 3.75F, 3.15F, 0.9F, out));
			float lift = Math.max(0.0F, bounce);
			mesh.surface(10, 28, (u, v, out) -> tail(u, v, -1.3F, 8.0F, lift, swing, out));
			mesh.surface(10, 28, (u, v, out) -> tail(u, v, 1.4F, 6.0F, lift * 1.3F, swing * 1.2F, out));
			for (int i = 0; i < 5; i++) {
				float across = (i - 2) * 0.48F;
				fringe(mesh, -1.3F, 8.0F, lift, swing, across);
				fringe(mesh, 1.4F, 6.0F, lift * 1.3F, swing * 1.2F, across);
			}
		});
	}

	/** One wrap around the neck: u goes around the neck, v around the rolled-up fabric; a little lower in front. */
	private static float loop(float u, float v, float y, float rx, float rz, float droop, Vector3f out) {
		float a = u * Mth.TWO_PI;
		float w = v * Mth.TWO_PI;
		float c = Mth.cos(a);
		float s = Mth.sin(a);
		float ribs = Mth.cos(w * 6.0F);
		float bunch = 1.0F + 0.12F * Mth.sin(a * 5.0F + 0.8F);
		float out0 = (1.15F + 0.08F * ribs) * bunch;
		float up = 1.0F * bunch;
		float cy = y + droop * (0.5F - 0.5F * s); // front is -z
		out.set(c * (rx + Mth.cos(w) * out0), cy + Mth.sin(w) * up, s * (rz + Mth.cos(w) * out0));
		return 0.84F + 0.16F * ribs;
	}

	/** A flat hanging end of the scarf, v from the knot down to the tip. */
	private static float tail(float u, float v, float x, float length, float lift, float swing, Vector3f out) {
		float a = u * Mth.TWO_PI;
		float c = Mth.cos(a);
		float s = Mth.sin(a);
		float across = Math.signum(c) * (float) Math.sqrt(Math.abs(c)) * 1.5F;
		float depth = Math.signum(s) * (float) Math.sqrt(Math.abs(s)) * 0.35F;
		float cz = -3.9F - 0.35F * v - lift * 1.6F * v * v;
		float cx = x + swing * 0.8F * v * v + 0.15F * Mth.sin(v * 5.0F);
		out.set(cx + across, 2.8F + length * v - lift * 0.6F * v * v, cz + depth);
		float ribs = 0.86F + 0.14F * Mth.cos(across * Mth.PI * 2.4F);
		boolean stripe = (v > 0.74F && v < 0.8F) || (v > 0.86F && v < 0.9F);
		return ribs * (stripe ? 0.55F : 1.0F);
	}

	/** One tassel strand under a scarf end. */
	private static void fringe(Mesh mesh, float x, float length, float lift, float swing, float across) {
		Vector3f root = new Vector3f();
		tail(0.75F, 1.0F, x, length, lift, swing, root); // u 0.75 is the middle of the front face
		root.x += across;
		root.z += 0.35F; // back to the middle of the cloth
		Vector3f tip = new Vector3f(root).add(swing * 0.5F + across * 0.15F, 1.5F - lift * 0.3F, -lift * 0.8F);
		mesh.limb(root, tip, 0.2F, 0.13F, 5);
	}

	// ---- cape ----

	private static final int CAPE_CELLS = 16;

	/**
	 * A velvet cape the size of the vanilla one with a checkered gold trim down both sides and along the hem. It
	 * leans and flaps with the same motion as the vanilla cape; the hem trails further than the top and ripples.
	 */
	private static void submitCape(PoseStack poseStack, SubmitNodeCollector collector, int rgb, boolean armor, AvatarRenderState state) {
		float lean = (6.0F + state.capeLean / 2.0F + state.capeFlap) * Mth.DEG_TO_RAD;
		float side = state.capeLean2 / 2.0F * Mth.DEG_TO_RAD;
		float age = state.ageInTicks;
		float back = 2.15F + (armor ? ARMOR_BACK : 0.0F);
		Mesh.Material velvet = new Mesh.Material(rgb, 1.0F, 0.0F, 0.12F, 9.0F, 0.5F, 0.0F, 0.0F, 0.25F);
		Mesh.Material gold = Mesh.Material.gold(0xF2C14E);
		Mesh.Material dark = new Mesh.Material(0x1C1A18, 1.0F, 0.0F, 0.1F, 10.0F, 0.3F, 0.0F, 0.0F);
		collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, velvet);
			mesh.transform(px());
			mesh.surface(10, 24, (u, v, out) -> cape(u, v, lean, side, age, back, 0.0F, out));
			float du = 1.0F / 10.0F;
			float dv = 1.0F / CAPE_CELLS;
			for (int i = 0; i < CAPE_CELLS; i++) {
				capeCell(mesh, 0.0F, i * dv, du, dv, (i & 1) == 0 ? gold : dark, lean, side, age, back);
				capeCell(mesh, 1.0F - du, i * dv, du, dv, (i & 1) == 0 ? dark : gold, lean, side, age, back);
			}
			for (int i = 1; i < 9; i++) {
				capeCell(mesh, i * du, 1.0F - dv, du, dv, (i & 1) == 0 ? dark : gold, lean, side, age, back);
			}
		});
	}

	/** One trim square, a hair behind the cloth so it never flickers into it. */
	private static void capeCell(Mesh mesh, float u0, float v0, float du, float dv, Mesh.Material material, float lean, float side, float age, float back) {
		mesh.material(material);
		mesh.surface(1, 2, (a, b, out) -> cape(u0 + a * du, v0 + b * dv, lean, side, age, back, 0.06F, out));
	}

	/** u across the cape (0 its right edge), v from the shoulders (0) to the hem (1); lift moves the point further back. */
	private static float cape(float u, float v, float lean, float side, float age, float back, float lift, Vector3f out) {
		float length = 16.0F;
		float bend = lean * (1.0F + 0.45F * v);
		float ripple = 0.35F * v * Mth.sin(u * Mth.TWO_PI * 1.5F + age * 0.12F + v * 2.0F);
		float x = -5.0F + 10.0F * u + Mth.sin(side) * length * v * 0.6F;
		float y = length * v * Mth.cos(bend);
		float z = back + length * v * Mth.sin(bend) + ripple + lift * Mth.cos(bend);
		out.set(x, y - lift * Mth.sin(bend), z);
		// soft vertical folds, a little shade right under the shoulders
		float fold = 0.88F + 0.12F * Mth.cos(u * Mth.TWO_PI * 3.0F);
		return fold * (0.82F + 0.18F * Mth.clamp(v * 4.0F, 0.0F, 1.0F));
	}

	// ---- halo, crystal wings, orbit ----

	/** A polished metal ring with a counter-turning outer band, orbiting gems and a soft emissive glow. */
	private static void submitHalo(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float age, boolean raised) {
		float y = (raised ? -15.5F : -11.5F) + Mth.sin(age * 0.08F) * 0.5F;
		float spin = age * 0.03F;
		collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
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

	// ---- bat wings ----

	private static final float[][] TIPS = {{15.0F, -7.0F}, {14.0F, 4.0F}, {10.0F, 9.0F}, {5.5F, 11.0F}, {1.5F, 10.0F}};
	private static final float[][] SAGS = {{12.5F, 1.0F}, {10.5F, 6.0F}, {7.0F, 8.0F}, {3.0F, 8.5F}};

	/** Leather bat wings: tapered finger bones with a thin, billowing membrane that glows through against the light. */
	private static void submitBatWings(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float flap) {
		float open = 0.35F + flap * 0.45F;
		Mesh.Material leather = new Mesh.Material(rgb, 0.96F, 0.0F, 0.22F, 16.0F, 0.25F, 0.0F, 0.0F, 0.6F);
		Mesh.Material bone = new Mesh.Material(darken(rgb, 0.45F), 1.0F, 0.0F, 0.35F, 22.0F, 0.2F, 0.0F, 0.0F);
		collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, leather);
			mesh.transform(px());
			for (float side = -1.0F; side <= 1.0F; side += 2.0F) {
				batWing(mesh, side, open, 0.6F + (1.0F - flap) * 0.6F, leather, bone);
			}
		});
	}

	private static void batWing(Mesh mesh, float side, float open, float billow, Mesh.Material leather, Mesh.Material bone) {
		float cos = Mth.cos(open);
		float sin = Mth.sin(open);
		Vector3f root = new Vector3f(side * 1.5F, 2.5F, 2.6F);
		Vector3f elbow = place(side, 6.0F, -4.5F, cos, sin);
		Vector3f[] tips = new Vector3f[TIPS.length];
		for (int i = 0; i < TIPS.length; i++) {
			tips[i] = place(side, TIPS[i][0], TIPS[i][1], cos, sin);
		}
		mesh.material(leather);
		for (int i = 0; i < tips.length - 1; i++) {
			membrane(mesh, elbow, tips[i], tips[i + 1], place(side, SAGS[i][0], SAGS[i][1], cos, sin), billow);
		}
		// the panel from the last finger back to the body
		Vector3f last = tips[tips.length - 1];
		Vector3f sag = new Vector3f(last).add(root).mul(0.5F).lerp(elbow, 0.2F);
		membrane(mesh, elbow, last, root, sag, billow);
		mesh.material(bone);
		mesh.limb(root, elbow, 0.6F, 0.45F, 6);
		for (Vector3f tip : tips) {
			mesh.limb(elbow, tip, 0.4F, 0.1F, 5);
		}
		mesh.surface(8, 6, (u, v, out) -> ball(u, v, elbow, 0.65F, 0.0F, out));
	}

	/** One membrane panel from the hub out to a curved trailing edge a..b that sags in toward the hub through sag. */
	private static void membrane(Mesh mesh, Vector3f hub, Vector3f a, Vector3f b, Vector3f sag, float billow) {
		Vector3f control = new Vector3f(sag).mul(2.0F).sub(new Vector3f(a).add(b).mul(0.5F));
		Vector3f normal = new Vector3f(a).sub(hub).cross(new Vector3f(b).sub(hub)).normalize();
		if (normal.z < 0.0F) {
			normal.negate(); // bulge backward, like air pushing into it
		}
		mesh.surface(10, 8, (t, s, out) -> {
			float k = 1.0F - t;
			Vector3f edge = new Vector3f(a).mul(k * k).fma(2.0F * t * k, control).fma(t * t, b);
			float puff = billow * Mth.sin(t * Mth.PI) * Mth.sin(s * Mth.PI);
			out.set(hub).lerp(edge, s).fma(puff, normal);
			// fine creases running out from the hub, a darker rim toward the edges
			return (0.9F + 0.1F * Mth.cos(t * Mth.PI * 6.0F)) * (0.82F + 0.18F * Mth.sin(t * Mth.PI));
		});
	}

	private static Vector3f place(float side, float out, float up, float cos, float sin) {
		return new Vector3f(side * 1.5F + side * out * cos, 2.5F + up, 2.6F + out * sin);
	}

	// ---- shadow wings ----

	/** Per blade: tip out, tip up, root up, half width at the root, half width at the tip (model y points down). */
	private static final float[][] BLADES = {
		{17.0F, -11.0F, -1.0F, 1.5F, 0.55F},
		{18.5F, -5.0F, 0.5F, 1.6F, 0.6F},
		{17.0F, 0.5F, 2.0F, 1.6F, 0.55F},
		{13.5F, 5.5F, 3.5F, 1.5F, 0.5F},
		{9.0F, 9.0F, 5.0F, 1.3F, 0.45F}
	};

	/**
	 * Angular wings of glossy black plates fanned out like feathers, each with a red neon line running along it and a
	 * soft glow around the lines. The lower plates open a beat later than the top ones, so the wing fans as it flaps.
	 */
	private static void submitShadowWings(PoseStack poseStack, SubmitNodeCollector collector, int rgb, float flap, float age) {
		float open = 0.3F + flap * 0.4F;
		float pulse = 0.75F + 0.25F * Mth.sin(age * 0.2F);
		Mesh.Material plate = new Mesh.Material(0x16161B, 1.0F, 0.3F, 0.7F, 45.0F, 0.3F, 0.0F, 0.0F);
		Mesh.Material edge = new Mesh.Material(0x2A2A31, 1.0F, 0.3F, 0.6F, 40.0F, 0.35F, 0.0F, 0.0F);
		Mesh.Material neon = new Mesh.Material(lighten(rgb, 0.15F), 1.0F, 0.0F, 0.0F, 1.0F, 0.0F, 1.0F, 0.0F);
		collector.submitCustomGeometry(poseStack, SOLID, (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, false, plate);
			mesh.transform(px());
			for (float side = -1.0F; side <= 1.0F; side += 2.0F) {
				for (int i = 0; i < BLADES.length; i++) {
					Vector3f[] q = blade(side, i, open);
					mesh.material(i % 2 == 0 ? plate : edge);
					slab(mesh, q[0], q[1], q[2], q[3], 0.7F);
					mesh.material(neon);
					Vector3f[] line = stripe(q, 0.2F);
					slab(mesh, line[0], line[1], line[2], line[3], 0.9F);
				}
			}
		});
		collector.submitCustomGeometry(poseStack, RenderTypes.dragonRays(), (pose, buffer) -> {
			Mesh mesh = new Mesh(pose, buffer, true, glow(rgb, 0.3F * pulse));
			mesh.transform(px());
			for (float side = -1.0F; side <= 1.0F; side += 2.0F) {
				for (int i = 0; i < BLADES.length; i++) {
					Vector3f[] line = stripe(blade(side, i, open), 0.55F);
					slab(mesh, line[0], line[1], line[2], line[3], 1.1F);
				}
			}
		});
	}

	/** Corners of blade i: root low, root high, tip high, tip low (the tip is cut at an angle). */
	private static Vector3f[] blade(float side, int i, float open) {
		float[] b = BLADES[i];
		float angle = open - i * 0.06F;
		float cos = Mth.cos(angle);
		float sin = Mth.sin(angle);
		float behind = i * 0.4F; // stacked a little apart so the plates overlap cleanly
		return new Vector3f[] {
			wingPoint(side, 1.0F, b[2] + b[3], cos, sin, behind),
			wingPoint(side, 1.0F, b[2] - b[3], cos, sin, behind),
			wingPoint(side, b[0], b[1] - b[4], cos, sin, behind),
			wingPoint(side, b[0] - 2.8F, b[1] + b[4], cos, sin, behind)
		};
	}

	/** A neon line along a blade, near its upper edge, from a fifth of the way out to just short of the tip. */
	private static Vector3f[] stripe(Vector3f[] q, float halfWidth) {
		Vector3f root = new Vector3f(q[0]).lerp(q[1], 0.75F);
		Vector3f tip = new Vector3f(q[3]).lerp(q[2], 0.7F);
		Vector3f a = new Vector3f(root).lerp(tip, 0.2F);
		Vector3f b = new Vector3f(root).lerp(tip, 0.9F);
		Vector3f across = new Vector3f(q[1]).sub(q[0]).normalize().mul(halfWidth);
		return new Vector3f[] {new Vector3f(a).sub(across), new Vector3f(a).add(across), new Vector3f(b).add(across), new Vector3f(b).sub(across)};
	}

	private static Vector3f wingPoint(float side, float out, float up, float cos, float sin, float behind) {
		return new Vector3f(side * 2.0F + side * out * cos, 2.0F + up, 2.6F + out * sin + behind);
	}

	/** A flat plate with real thickness from the quad a, b, c, d: both faces and the four edges, flat-shaded. */
	private static void slab(Mesh mesh, Vector3f a, Vector3f b, Vector3f c, Vector3f d, float thickness) {
		Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(d).sub(a));
		if (n.lengthSquared() < 1.0E-8F) {
			return;
		}
		n.normalize().mul(thickness * 0.5F);
		Vector3f[] top = {new Vector3f(a).add(n), new Vector3f(b).add(n), new Vector3f(c).add(n), new Vector3f(d).add(n)};
		Vector3f[] bottom = {new Vector3f(a).sub(n), new Vector3f(b).sub(n), new Vector3f(c).sub(n), new Vector3f(d).sub(n)};
		mesh.tri(top[0], top[1], top[2]);
		mesh.tri(top[0], top[2], top[3]);
		mesh.tri(bottom[0], bottom[2], bottom[1]);
		mesh.tri(bottom[0], bottom[3], bottom[2]);
		for (int k = 0; k < 4; k++) {
			int l = (k + 1) % 4;
			mesh.tri(top[k], bottom[k], bottom[l]);
			mesh.tri(top[k], bottom[l], top[l]);
		}
	}
}
