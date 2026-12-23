package ir.aminmdp.mygame.engine;

import java.util.Arrays;

/** Builds procedural meshes with position, normal and vertex color. */
public final class MeshFactory {

    private MeshFactory() {}

    /** Small growable mesh builder backed by primitive arrays (no boxing on world build). */
    public static class Builder {
        private float[] v = new float[9 * 512];
        private int vn = 0;      // floats stored
        private short[] idx = new short[3 * 1024];
        private int in = 0;      // shorts stored

        public int vertexCount() { return vn / 9; }

        private void ensureVertices(int add) {
            if (vn + add > v.length) v = Arrays.copyOf(v, Math.max(v.length * 2, vn + add));
        }

        private void ensureIndices(int add) {
            if (in + add > idx.length) idx = Arrays.copyOf(idx, Math.max(idx.length * 2, in + add));
        }

        public int vertex(float x, float y, float z, float nx, float ny, float nz, float r, float g, float b) {
            ensureVertices(9);
            v[vn++] = x; v[vn++] = y; v[vn++] = z;
            v[vn++] = nx; v[vn++] = ny; v[vn++] = nz;
            v[vn++] = r; v[vn++] = g; v[vn++] = b;
            return vn / 9 - 1;
        }

        public void tri(int a, int b, int c) {
            ensureIndices(3);
            idx[in++] = (short) a; idx[in++] = (short) b; idx[in++] = (short) c;
        }

        public void quad(int a, int b, int c, int d) { tri(a, b, c); tri(a, c, d); }

        public Mesh build() {
            return new Mesh(Arrays.copyOf(v, vn), Arrays.copyOf(idx, in));
        }
    }

    /** Unit cube centered at origin, white. */
    public static Mesh box() {
        Builder b = new Builder();
        float[][] faces = {
                {1, 0, 0}, {-1, 0, 0}, {0, 1, 0}, {0, -1, 0}, {0, 0, 1}, {0, 0, -1}
        };
        for (float[] n : faces) {
            float nx = n[0], ny = n[1], nz = n[2];
            // tangent basis for the face
            float tx, ty, tz, bx, by, bz;
            if (Math.abs(nx) > 0.5f) { tx = 0; ty = 1; tz = 0; bx = 0; by = 0; bz = 1; }
            else if (Math.abs(ny) > 0.5f) { tx = 1; ty = 0; tz = 0; bx = 0; by = 0; bz = 1; }
            else { tx = 1; ty = 0; tz = 0; bx = 0; by = 1; bz = 0; }
            int i0 = b.vertex(nx * .5f - tx * .5f - bx * .5f, ny * .5f - ty * .5f - by * .5f, nz * .5f - tz * .5f - bz * .5f, nx, ny, nz, 1, 1, 1);
            int i1 = b.vertex(nx * .5f + tx * .5f - bx * .5f, ny * .5f + ty * .5f - by * .5f, nz * .5f + tz * .5f - bz * .5f, nx, ny, nz, 1, 1, 1);
            int i2 = b.vertex(nx * .5f + tx * .5f + bx * .5f, ny * .5f + ty * .5f + by * .5f, nz * .5f + tz * .5f + bz * .5f, nx, ny, nz, 1, 1, 1);
            int i3 = b.vertex(nx * .5f - tx * .5f + bx * .5f, ny * .5f - ty * .5f + by * .5f, nz * .5f - tz * .5f + bz * .5f, nx, ny, nz, 1, 1, 1);
            b.quad(i0, i1, i2, i3);
        }
        return b.build();
    }

    /** Unit cylinder radius 0.5, height 1 along Y, centered. White. */
    public static Mesh cylinder(int seg) {
        Builder b = new Builder();
        int[] bot = new int[seg + 1];
        int[] top = new int[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            bot[i] = b.vertex(c * .5f, -.5f, s * .5f, c, 0, s, 1, 1, 1);
            top[i] = b.vertex(c * .5f, .5f, s * .5f, c, 0, s, 1, 1, 1);
        }
        for (int i = 0; i < seg; i++) b.quad(bot[i], top[i], top[i + 1], bot[i + 1]);
        int capTop = b.vertex(0, .5f, 0, 0, 1, 0, 1, 1, 1);
        int capBot = b.vertex(0, -.5f, 0, 0, -1, 0, 1, 1, 1);
        int[] t2 = new int[seg + 1];
        int[] b2 = new int[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            t2[i] = b.vertex(c * .5f, .5f, s * .5f, 0, 1, 0, 1, 1, 1);
            b2[i] = b.vertex(c * .5f, -.5f, s * .5f, 0, -1, 0, 1, 1, 1);
        }
        for (int i = 0; i < seg; i++) {
            b.tri(capTop, t2[i], t2[i + 1]);
            b.tri(capBot, b2[i + 1], b2[i]);
        }
        return b.build();
    }

    /** Unit cone radius 0.5, height 1 along Y, base at y=-0.5. White. */
    public static Mesh cone(int seg) {
        Builder b = new Builder();
        int[] base = new int[seg + 1];
        float slope = 0.5f / 1.0f;
        for (int i = 0; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            float nl = (float) Math.sqrt(1 + slope * slope);
            base[i] = b.vertex(c * .5f, -.5f, s * .5f, c / nl, slope / nl, s / nl, 1, 1, 1);
        }
        int apex = b.vertex(0, .5f, 0, 0, 1, 0, 1, 1, 1);
        for (int i = 0; i < seg; i++) b.tri(base[i], apex, base[i + 1]);
        int bc = b.vertex(0, -.5f, 0, 0, -1, 0, 1, 1, 1);
        int[] b2 = new int[seg + 1];
        for (int i = 0; i <= seg; i++) {
            double a = Math.PI * 2 * i / seg;
            float c = (float) Math.cos(a), s = (float) Math.sin(a);
            b2[i] = b.vertex(c * .5f, -.5f, s * .5f, 0, -1, 0, 1, 1, 1);
        }
        for (int i = 0; i < seg; i++) b.tri(bc, b2[i + 1], b2[i]);
        return b.build();
    }

    /** Unit sphere radius 0.5 centered at origin. White. */
    public static Mesh sphere(int rings, int sectors) {
        Builder b = new Builder();
        int[][] grid = new int[rings + 1][sectors + 1];
        for (int r = 0; r <= rings; r++) {
            double phi = Math.PI * r / rings;
            float y = (float) Math.cos(phi) * .5f;
            float rad = (float) Math.sin(phi) * .5f;
            for (int s = 0; s <= sectors; s++) {
                double th = Math.PI * 2 * s / sectors;
                float x = (float) Math.cos(th) * rad, z = (float) Math.sin(th) * rad;
                float nx = x * 2, ny = y * 2, nz = z * 2;
                grid[r][s] = b.vertex(x, y, z, nx, ny, nz, 1, 1, 1);
            }
        }
        for (int r = 0; r < rings; r++)
            for (int s = 0; s < sectors; s++)
                b.quad(grid[r][s], grid[r][s + 1], grid[r + 1][s + 1], grid[r + 1][s]);
        return b.build();
    }

    /** Appends a copy of src transformed by m and tinted with the given color. */
    public static void append(Builder dst, Mesh src, Mat4 m, float cr, float cg, float cb) {
        java.nio.FloatBuffer fb = src.vertices;
        java.nio.ShortBuffer ib = src.indices;
        fb.position(0);
        ib.position(0);
        int base = dst.vertexCount();
        for (int i = 0; i < src.vertexCount; i++) {
            int o = i * 9;
            float x = fb.get(o), y = fb.get(o + 1), z = fb.get(o + 2);
            float nx = fb.get(o + 3), ny = fb.get(o + 4), nz = fb.get(o + 5);
            float ar = fb.get(o + 6), ag = fb.get(o + 7), ab = fb.get(o + 8);
            float vx = m.m[0] * x + m.m[4] * y + m.m[8] * z + m.m[12];
            float vy = m.m[1] * x + m.m[5] * y + m.m[9] * z + m.m[13];
            float vz = m.m[2] * x + m.m[6] * y + m.m[10] * z + m.m[14];
            float tnx = m.m[0] * nx + m.m[4] * ny + m.m[8] * nz;
            float tny = m.m[1] * nx + m.m[5] * ny + m.m[9] * nz;
            float tnz = m.m[2] * nx + m.m[6] * ny + m.m[10] * nz;
            float nl = (float) Math.sqrt(tnx * tnx + tny * tny + tnz * tnz);
            if (nl > 1e-5f) { tnx /= nl; tny /= nl; tnz /= nl; }
            dst.vertex(vx, vy, vz, tnx, tny, tnz, cr * ar, cg * ag, cb * ab);
        }
        dst.ensureIndices(src.indexCount);
        for (int i = 0; i < src.indexCount; i++) dst.idx[dst.in++] = (short) (base + ib.get(i));
    }

    /** Quad in clip space for the sky shader: x,y in [-1,1]. */
    public static float[] fullscreenQuad() {
        return new float[]{-1, -1, 1, -1, -1, 1, 1, 1};
    }

    public interface HeightFn { float height(float x, float z); }
    public interface ColorFn { void color(float x, float z, float h, float[] out3); }

    /** Terrain grid in XZ with heights and per-vertex colors. */
    public static Mesh terrain(float extent, int segs, HeightFn hf, ColorFn cf) {
        Builder b = new Builder();
        int n = segs + 1;
        int[][] id = new int[n][n];
        float step = extent * 2f / segs;
        float[] col = new float[3];
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                float x = -extent + i * step;
                float z = -extent + j * step;
                float h = hf.height(x, z);
                if (h < -6f) h = -6f;
                float hl = hf.height(x - step * 0.5f, z);
                float hr = hf.height(x + step * 0.5f, z);
                float hd = hf.height(x, z - step * 0.5f);
                float hu = hf.height(x, z + step * 0.5f);
                float nx = -(hr - hl) / step;
                float nz = -(hu - hd) / step;
                float ny = 1f;
                float nl = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                cf.color(x, z, h, col);
                id[j][i] = b.vertex(x, h, z, nx / nl, ny / nl, nz / nl, col[0], col[1], col[2]);
            }
        }
        for (int j = 0; j < segs; j++)
            for (int i = 0; i < segs; i++)
                b.quad(id[j][i], id[j][i + 1], id[j + 1][i + 1], id[j + 1][i]);
        return b.build();
    }

    /** Flat grid in XZ at y=0, white, for the animated water shader. */
    public static Mesh waterGrid(float extent, int segs) {
        Builder b = new Builder();
        int n = segs + 1;
        int[][] id = new int[n][n];
        float step = extent * 2f / segs;
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                id[j][i] = b.vertex(-extent + i * step, 0, -extent + j * step, 0, 1, 0, 1, 1, 1);
            }
        }
        for (int j = 0; j < segs; j++)
            for (int i = 0; i < segs; i++)
                b.quad(id[j][i], id[j][i + 1], id[j + 1][i + 1], id[j + 1][i]);
        return b.build();
    }

    /**
     * Low-poly fish along +X. Length 1 (head at +0.5, tail fin tip at -0.85).
     * Vertex colors encode back/belly/fin/stripe colors.
     */
    public static Mesh fish(float[] back, float[] belly, float[] fin, float[] stripe, float stripeAmt) {
        Builder b = new Builder();
        int rings = 12, sectors = 8;
        int[][] grid = new int[rings + 1][sectors + 1];
        for (int r = 0; r <= rings; r++) {
            float t = r / (float) rings;           // 0 tail base -> 1 snout
            float x = -0.5f + t;
            float body = (float) Math.pow(Math.sin(Math.PI * Math.min(1f, 0.12f + t * 0.88f)), 0.75);
            float hy = 0.21f * body * (0.35f + 0.65f * (float) Math.sin(Math.PI * Math.min(1f, 0.25f + t * 0.8f)));
            float hz = 0.105f * body;
            for (int s = 0; s <= sectors; s++) {
                double a = Math.PI * 2 * s / sectors;
                float cy = (float) Math.cos(a), cz = (float) Math.sin(a);
                float y = cy * hy, z = cz * hz;
                float nx = 0, ny = cy, nz = cz;
                // shade from back (top) to belly
                float up = Math.max(0, cy) * 0.5f + 0.5f;
                float cr = belly[0] + (back[0] - belly[0]) * up;
                float cg = belly[1] + (back[1] - belly[1]) * up;
                float cb = belly[2] + (back[2] - belly[2]) * up;
                if (stripeAmt > 0 && cy > -0.35f && Math.sin(t * Math.PI * 5f) > 0.25f) {
                    cr += (stripe[0] - cr) * stripeAmt;
                    cg += (stripe[1] - cg) * stripeAmt;
                    cb += (stripe[2] - cb) * stripeAmt;
                }
                grid[r][s] = b.vertex(x, y, z, nx, ny, nz, cr, cg, cb);
            }
        }
        for (int r = 0; r < rings; r++)
            for (int s = 0; s < sectors; s++)
                b.quad(grid[r][s], grid[r + 1][s], grid[r + 1][s + 1], grid[r][s + 1]);
        // tail fin (vertical fan)
        int t0 = b.vertex(-0.47f, 0.05f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        int t1 = b.vertex(-0.47f, -0.05f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        int t2 = b.vertex(-0.86f, 0.30f, 0, 0, 0, 1, fin[0] * .85f, fin[1] * .85f, fin[2] * .85f);
        int t3 = b.vertex(-0.86f, -0.30f, 0, 0, 0, 1, fin[0] * .85f, fin[1] * .85f, fin[2] * .85f);
        int t4 = b.vertex(-0.70f, 0f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        b.tri(t0, t2, t4); b.tri(t0, t4, t1); b.tri(t1, t4, t3);
        // dorsal fin
        int d0 = b.vertex(-0.15f, 0.19f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        int d1 = b.vertex(0.20f, 0.20f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        int d2 = b.vertex(-0.02f, 0.34f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        b.tri(d0, d1, d2);
        // anal fin
        int a0 = b.vertex(-0.25f, -0.14f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        int a1 = b.vertex(0.05f, -0.15f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        int a2 = b.vertex(-0.12f, -0.28f, 0, 0, 0, 1, fin[0], fin[1], fin[2]);
        b.tri(a0, a1, a2);
        // side fins
        for (int side = -1; side <= 1; side += 2) {
            float z = side * 0.08f;
            int p0 = b.vertex(0.12f, -0.04f, z, 0, 0, side, fin[0], fin[1], fin[2]);
            int p1 = b.vertex(0.02f, -0.16f, z + side * 0.07f, 0, 0, side, fin[0], fin[1], fin[2]);
            int p2 = b.vertex(0.05f, -0.03f, z + side * 0.20f, 0, 0, side, fin[0], fin[1], fin[2]);
            b.tri(p0, p1, p2);
        }
        return b.build();
    }
}
