package dev.itemtweaks.visual;

import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.util.Mth;

/**
 * Lit geometry for cosmetics. The color-only render types have no lighting, so every vertex is shaded here:
 * two lights (key and fill), Blinn-Phong highlights, a fresnel rim, and a sky-to-ground reflection that makes
 * metal read as metal. Glass gets more opaque toward its edges, the way real glass does.
 *
 * Shading happens in camera space: the entity pose already places the model relative to the camera, so the
 * camera sits at the origin and the view direction is just the negated vertex position.
 */
final class Mesh {
	/** rgb base color; metal 0 is dielectric, 1 mirror-like; gloss is the highlight exponent; edge adds alpha at grazing angles. */
	record Material(int rgb, float alpha, float metal, float spec, float gloss, float rim, float emissive, float edge, float back) {
		/** back: light that shines through thin material (leather, cloth) when the sun is behind it. */
		Material(int rgb, float alpha, float metal, float spec, float gloss, float rim, float emissive, float edge) {
			this(rgb, alpha, metal, spec, gloss, rim, emissive, edge, 0.0F);
		}

		/** Matte fabric with a soft fuzzy sheen at the edges, the look of wool and knit. */
		static Material knit(int rgb) {
			return new Material(rgb, 1.0F, 0.0F, 0.05F, 5.0F, 0.55F, 0.0F, 0.0F, 0.15F);
		}

		static Material crystal(int rgb, float alpha) {
			return new Material(rgb, alpha, 0.25F, 1.3F, 70.0F, 0.9F, 0.18F, 0.4F);
		}

		static Material chrome(int rgb) {
			return new Material(rgb, 1.0F, 0.85F, 1.6F, 90.0F, 0.35F, 0.0F, 0.0F);
		}

		static Material gold(int rgb) {
			return new Material(rgb, 1.0F, 0.75F, 1.2F, 40.0F, 0.3F, 0.05F, 0.0F);
		}
	}

	private static final Vector3f KEY = new Vector3f(0.35F, 0.85F, 0.4F).normalize();
	private static final Vector3f FILL = new Vector3f(-0.6F, 0.15F, -0.5F).normalize();

	private final PoseStack.Pose pose;
	private final VertexConsumer buffer;
	private final boolean triangles;
	private final Matrix4f matrix;
	private final Matrix3f normalMatrix;
	private Material material;
	private final boolean ortho = com.mojang.blaze3d.systems.RenderSystem.getProjectionType() == com.mojang.blaze3d.ProjectionType.ORTHOGRAPHIC;
	private Matrix4f local;
	private Matrix3f localNormal;

	/** triangles: the buffer takes triangles (dragonRays); otherwise quads (debugQuads), and each triangle repeats a corner. */
	Mesh(PoseStack.Pose pose, VertexConsumer buffer, boolean triangles, Material material) {
		this.pose = pose;
		this.buffer = buffer;
		this.triangles = triangles;
		this.matrix = pose.pose();
		this.normalMatrix = pose.normal();
		this.material = material;
	}

	void material(Material material) {
		this.material = material;
	}

	/** Places the next shapes (position, rotation, scale) inside the pose; null goes back to the pose itself. */
	void transform(Matrix4f transform) {
		this.local = transform;
		this.localNormal = transform == null ? null : transform.normal(new Matrix3f());
	}

	/** Flat-shaded triangle: crystals keep sharp facets. */
	void tri(Vector3f a, Vector3f b, Vector3f c) {
		Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a)).normalize();
		this.tri(a, n, b, n, c, n);
	}

	void tri(Vector3f a, Vector3f na, Vector3f b, Vector3f nb, Vector3f c, Vector3f nc) {
		this.tri(a, na, 1.0F, b, nb, 1.0F, c, nc, 1.0F);
	}

	/** tone darkens the base color per corner (1 is plain): knit stitches, folds, ambient occlusion. */
	private void tri(Vector3f a, Vector3f na, float ta, Vector3f b, Vector3f nb, float tb, Vector3f c, Vector3f nc, float tc) {
		if (this.local != null) {
			a = this.local.transformPosition(new Vector3f(a));
			b = this.local.transformPosition(new Vector3f(b));
			c = this.local.transformPosition(new Vector3f(c));
			na = this.localNormal.transform(new Vector3f(na));
			nb = this.localNormal.transform(new Vector3f(nb));
			nc = this.localNormal.transform(new Vector3f(nc));
		}
		int ca = this.shade(a, na, ta);
		int cb = this.shade(b, nb, tb);
		int cc = this.shade(c, nc, tc);
		this.vertex(a, ca);
		this.vertex(b, cb);
		this.vertex(c, cc);
		if (this.triangles) {
			// additive glow is culled; the reverse winding makes it visible from both sides
			this.vertex(c, cc);
			this.vertex(b, cb);
			this.vertex(a, ca);
		} else {
			this.vertex(c, cc);
		}
	}

	private void vertex(Vector3f p, int color) {
		this.buffer.addVertex(this.pose, p.x, p.y, p.z).setColor(color);
	}

	private int shade(Vector3f local, Vector3f localNormal, float tone) {
		Material m = this.material;
		Vector3f p = this.matrix.transformPosition(new Vector3f(local));
		Vector3f n = this.normalMatrix.transform(new Vector3f(localNormal)).normalize();
		Vector3f v;
		if (this.ortho) {
			// GUI previews: flat projection looking down -z, screen y points down
			n.y = -n.y;
			v = new Vector3f(0.0F, 0.0F, 1.0F);
		} else {
			v = new Vector3f(p).negate();
		}
		if (v.lengthSquared() < 1.0E-6F) {
			v.set(0.0F, 0.0F, 1.0F);
		}
		v.normalize();
		float nv = n.dot(v);
		if (nv < 0.0F) {
			// two-sided: light the face that is turned toward us
			n.negate();
			nv = -nv;
		}
		float diffuse = 0.32F + 0.62F * Math.max(0.0F, n.dot(KEY)) + 0.22F * Math.max(0.0F, n.dot(FILL));
		Vector3f half = new Vector3f(KEY).add(v).normalize();
		float spec = m.spec() * (float) Math.pow(Math.max(0.0F, n.dot(half)), m.gloss());
		// mirror direction: looking up into the sky is bright, down at the ground is dark
		Vector3f r = new Vector3f(n).mul(2.0F * nv).sub(v);
		float sky = Mth.clamp(r.y * 0.5F + 0.5F, 0.0F, 1.0F);
		float env = 0.1F + 0.95F * sky * sky + 0.35F * (float) Math.pow(Math.max(0.0F, 1.0F - Math.abs(r.y)), 8.0); // bright horizon band
		float fresnel = (float) Math.pow(1.0F - Mth.clamp(nv, 0.0F, 1.0F), 3.0);

		float br = ((m.rgb() >> 16) & 0xFF) / 255.0F * tone;
		float bg = ((m.rgb() >> 8) & 0xFF) / 255.0F * tone;
		float bb = (m.rgb() & 0xFF) / 255.0F * tone;
		// thin material lit from behind glows in its own color, like a bat wing against the sun
		float through = m.back() * Math.max(0.0F, -n.dot(KEY));
		float lit = diffuse * (1.0F - m.metal()) + env * m.metal() + m.emissive() + through;
		float red = br * lit + spec + fresnel * m.rim() * (0.5F + br * 0.5F);
		float green = bg * lit + spec + fresnel * m.rim() * (0.5F + bg * 0.5F);
		float blue = bb * lit + spec + fresnel * m.rim() * (0.5F + bb * 0.5F);
		float alpha = Mth.clamp(m.alpha() + fresnel * m.edge() + spec * 0.3F, 0.0F, 1.0F);
		return ((int) (alpha * 255) << 24) | (channel(red) << 16) | (channel(green) << 8) | channel(blue);
	}

	private static int channel(float value) {
		// soft shoulder instead of a hard clip, so highlights stay smooth
		float mapped = value / (1.0F + Math.max(0.0F, value - 1.0F) * 0.5F);
		return Mth.clamp(Math.round(mapped * 255.0F), 0, 255);
	}

	// ---- shapes, all in model units (1/16 block = one skin pixel) ----

	/**
	 * A crystal along +Y: a {@code sides}-sided prism of the given radius and length with pointed ends.
	 * Faceted on purpose, every face catches the light on its own.
	 */
	void crystal(int sides, float radius, float length, float tipTop, float tipBottom, float twist) {
		Vector3f top = new Vector3f(0.0F, length + tipTop, 0.0F);
		Vector3f bottom = new Vector3f(0.0F, -tipBottom, 0.0F);
		for (int i = 0; i < sides; i++) {
			float a0 = twist + (float) (i * Math.PI * 2.0 / sides);
			float a1 = twist + (float) ((i + 1) * Math.PI * 2.0 / sides);
			Vector3f lo0 = new Vector3f(Mth.cos(a0) * radius, 0.0F, Mth.sin(a0) * radius);
			Vector3f lo1 = new Vector3f(Mth.cos(a1) * radius, 0.0F, Mth.sin(a1) * radius);
			Vector3f hi0 = new Vector3f(lo0).add(0.0F, length, 0.0F);
			Vector3f hi1 = new Vector3f(lo1).add(0.0F, length, 0.0F);
			this.tri(lo0, hi0, hi1);
			this.tri(lo0, hi1, lo1);
			this.tri(hi0, top, hi1);
			this.tri(lo1, bottom, lo0);
		}
	}

	/** An eight-faced gem. */
	void gem(float size) {
		Vector3f[] axis = {
			new Vector3f(size, 0, 0), new Vector3f(0, 0, size), new Vector3f(-size, 0, 0), new Vector3f(0, 0, -size)
		};
		Vector3f top = new Vector3f(0, size * 1.4F, 0);
		Vector3f bottom = new Vector3f(0, -size * 1.4F, 0);
		for (int i = 0; i < 4; i++) {
			Vector3f a = axis[i];
			Vector3f b = axis[(i + 1) % 4];
			this.tri(a, top, b);
			this.tri(b, bottom, a);
		}
	}

	/** A smooth ring around Y: major radius R, tube radius r. */
	void torus(float major, float minor, int around, int tube) {
		for (int i = 0; i < around; i++) {
			float u0 = (float) (i * Math.PI * 2.0 / around);
			float u1 = (float) ((i + 1) * Math.PI * 2.0 / around);
			for (int j = 0; j < tube; j++) {
				float w0 = (float) (j * Math.PI * 2.0 / tube);
				float w1 = (float) ((j + 1) * Math.PI * 2.0 / tube);
				Vector3f[] p = new Vector3f[4];
				Vector3f[] n = new Vector3f[4];
				float[][] uv = {{u0, w0}, {u1, w0}, {u1, w1}, {u0, w1}};
				for (int k = 0; k < 4; k++) {
					float cu = Mth.cos(uv[k][0]);
					float su = Mth.sin(uv[k][0]);
					float cw = Mth.cos(uv[k][1]);
					float sw = Mth.sin(uv[k][1]);
					n[k] = new Vector3f(cu * cw, sw, su * cw);
					p[k] = new Vector3f(cu * (major + minor * cw), minor * sw, su * (major + minor * cw));
				}
				this.tri(p[0], n[0], p[1], n[1], p[2], n[2]);
				this.tri(p[0], n[0], p[2], n[2], p[3], n[3]);
			}
		}
	}

	/** A band (short open cylinder) around Y with smooth sides, from y0 to y1. */
	void band(float radius, float y0, float y1, int around) {
		for (int i = 0; i < around; i++) {
			float a0 = (float) (i * Math.PI * 2.0 / around);
			float a1 = (float) ((i + 1) * Math.PI * 2.0 / around);
			Vector3f n0 = new Vector3f(Mth.cos(a0), 0, Mth.sin(a0));
			Vector3f n1 = new Vector3f(Mth.cos(a1), 0, Mth.sin(a1));
			Vector3f p0 = new Vector3f(n0).mul(radius).add(0, y0, 0);
			Vector3f p1 = new Vector3f(n1).mul(radius).add(0, y0, 0);
			Vector3f p2 = new Vector3f(n1).mul(radius).add(0, y1, 0);
			Vector3f p3 = new Vector3f(n0).mul(radius).add(0, y1, 0);
			this.tri(p0, n0, p1, n1, p2, n1);
			this.tri(p0, n0, p2, n1, p3, n0);
		}
	}

	/**
	 * A surface of revolution around Y. Each ring is {y, radius, z offset}; the offset lets a shape lean (a hat tip
	 * falling back). Normals follow the profile, so the surface shades smooth.
	 */
	void lathe(float[][] rings, int around) {
		for (int j = 0; j < rings.length - 1; j++) {
			float[] r0 = rings[j];
			float[] r1 = rings[j + 1];
			float nr = r1[0] - r0[0];
			float ny = -(r1[1] - r0[1]);
			float len = (float) Math.sqrt(nr * nr + ny * ny);
			if (len < 1.0E-5F) {
				continue;
			}
			nr /= len;
			ny /= len;
			if (nr < 0.0F) {
				nr = -nr;
				ny = -ny;
			}
			for (int i = 0; i < around; i++) {
				float a0 = (float) (i * Math.PI * 2.0 / around);
				float a1 = (float) ((i + 1) * Math.PI * 2.0 / around);
				float c0 = Mth.cos(a0);
				float s0 = Mth.sin(a0);
				float c1 = Mth.cos(a1);
				float s1 = Mth.sin(a1);
				Vector3f n0 = new Vector3f(c0 * nr, ny, s0 * nr);
				Vector3f n1 = new Vector3f(c1 * nr, ny, s1 * nr);
				Vector3f p00 = new Vector3f(c0 * r0[1], r0[0], s0 * r0[1] + r0[2]);
				Vector3f p01 = new Vector3f(c1 * r0[1], r0[0], s1 * r0[1] + r0[2]);
				Vector3f p10 = new Vector3f(c0 * r1[1], r1[0], s0 * r1[1] + r1[2]);
				Vector3f p11 = new Vector3f(c1 * r1[1], r1[0], s1 * r1[1] + r1[2]);
				this.tri(p00, n0, p01, n1, p11, n1);
				this.tri(p00, n0, p11, n1, p10, n0);
			}
		}
	}

	/** A point of a parametric surface at (u, v), both 0..1, written to out; returns its tone (1 is plain). */
	interface Surface {
		float at(float u, float v, Vector3f out);
	}

	/**
	 * Any curved sheet: cloth, membranes, a fluffy ball. Normals come from the neighbouring points, so a
	 * surface shades smooth whatever its shape, and folds or ribs in the geometry catch the light.
	 * A surface whose first and last column meet (a tube, a hat) gets no seam.
	 */
	void surface(int cols, int rows, Surface f) {
		Vector3f[][] p = new Vector3f[cols + 1][rows + 1];
		float[][] tone = new float[cols + 1][rows + 1];
		for (int i = 0; i <= cols; i++) {
			for (int j = 0; j <= rows; j++) {
				p[i][j] = new Vector3f();
				tone[i][j] = f.at(i / (float) cols, j / (float) rows, p[i][j]);
			}
		}
		boolean wrap = p[0][rows / 2].distanceSquared(p[cols][rows / 2]) < 1.0E-6F;
		Vector3f[][] n = new Vector3f[cols + 1][rows + 1];
		for (int i = 0; i <= cols; i++) {
			int i0 = i > 0 ? i - 1 : wrap ? cols - 1 : 0;
			int i1 = i < cols ? i + 1 : wrap ? 1 : cols;
			for (int j = 0; j <= rows; j++) {
				Vector3f du = new Vector3f(p[i1][j]).sub(p[i0][j]);
				Vector3f dv = new Vector3f(p[i][Math.min(rows, j + 1)]).sub(p[i][Math.max(0, j - 1)]);
				Vector3f normal = du.cross(dv);
				n[i][j] = normal.lengthSquared() > 1.0E-12F ? normal.normalize() : null;
			}
		}
		// poles (a whole row in one point) borrow the normal of the next row
		for (int i = 0; i <= cols; i++) {
			for (int j = 0; j <= rows; j++) {
				if (n[i][j] == null) {
					Vector3f near = j < rows && n[i][j + 1] != null ? n[i][j + 1] : j > 0 ? n[i][j - 1] : null;
					n[i][j] = near != null ? new Vector3f(near) : new Vector3f(0.0F, 1.0F, 0.0F);
				}
			}
		}
		for (int i = 0; i < cols; i++) {
			for (int j = 0; j < rows; j++) {
				this.tri(p[i][j], n[i][j], tone[i][j], p[i + 1][j], n[i + 1][j], tone[i + 1][j], p[i + 1][j + 1], n[i + 1][j + 1], tone[i + 1][j + 1]);
				this.tri(p[i][j], n[i][j], tone[i][j], p[i + 1][j + 1], n[i + 1][j + 1], tone[i + 1][j + 1], p[i][j + 1], n[i][j + 1], tone[i][j + 1]);
			}
		}
	}

	/** A round, tapering tube from a to b, like a bone or a strand of yarn. */
	void limb(Vector3f a, Vector3f b, float radiusA, float radiusB, int sides) {
		Vector3f axis = new Vector3f(b).sub(a);
		Vector3f side = new Vector3f(axis).cross(Math.abs(axis.y) < 0.9F * axis.length() ? new Vector3f(0, 1, 0) : new Vector3f(1, 0, 0)).normalize();
		Vector3f up = new Vector3f(side).cross(axis).normalize();
		this.surface(sides, 2, (u, v, out) -> {
			float angle = u * Mth.TWO_PI;
			float r = Mth.lerp(v, radiusA, radiusB);
			out.set(a).fma(v, axis).fma(Mth.cos(angle) * r, side).fma(Mth.sin(angle) * r, up);
			return 1.0F;
		});
	}
}
