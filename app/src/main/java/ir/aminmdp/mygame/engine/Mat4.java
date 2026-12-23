package ir.aminmdp.mygame.engine;

/** Column-major 4x4 matrix helpers. */
public final class Mat4 {
    public final float[] m = new float[16];

    public Mat4() { identity(); }

    public Mat4 identity() {
        for (int i = 0; i < 16; i++) m[i] = 0;
        m[0] = m[5] = m[10] = m[15] = 1;
        return this;
    }

    public Mat4 copyFrom(float[] src) { System.arraycopy(src, 0, m, 0, 16); return this; }

    public Mat4 copyFrom(Mat4 o) { System.arraycopy(o.m, 0, m, 0, 16); return this; }

    public Mat4 mul(Mat4 b) {
        float[] r = new float[16];
        float[] a = m;
        for (int c = 0; c < 4; c++) {
            for (int row = 0; row < 4; row++) {
                r[c * 4 + row] = a[0 * 4 + row] * b.m[c * 4 + 0] + a[1 * 4 + row] * b.m[c * 4 + 1]
                        + a[2 * 4 + row] * b.m[c * 4 + 2] + a[3 * 4 + row] * b.m[c * 4 + 3];
            }
        }
        System.arraycopy(r, 0, m, 0, 16);
        return this;
    }

    public static Mat4 multiply(Mat4 a, Mat4 b) { return new Mat4().copyFrom(a).mul(b); }

    public static Mat4 perspective(float fovYRad, float aspect, float near, float far) {
        Mat4 r = new Mat4();
        float f = 1f / (float) Math.tan(fovYRad / 2f);
        for (int i = 0; i < 16; i++) r.m[i] = 0;
        r.m[0] = f / aspect;
        r.m[5] = f;
        r.m[10] = (far + near) / (near - far);
        r.m[11] = -1f;
        r.m[14] = (2f * far * near) / (near - far);
        return r;
    }

    public static Mat4 lookAt(float ex, float ey, float ez, float cx, float cy, float cz, float ux, float uy, float uz) {
        float fx = cx - ex, fy = cy - ey, fz = cz - ez;
        float fl = (float) Math.sqrt(fx * fx + fy * fy + fz * fz);
        fx /= fl; fy /= fl; fz /= fl;
        float sx = fy * uz - fz * uy, sy = fz * ux - fx * uz, sz = fx * uy - fy * ux;
        float sl = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sx /= sl; sy /= sl; sz /= sl;
        float ux2 = sy * fz - sz * fy, uy2 = sz * fx - sx * fz, uz2 = sx * fy - sy * fx;
        Mat4 r = new Mat4();
        r.m[0] = sx; r.m[1] = ux2; r.m[2] = -fx; r.m[3] = 0;
        r.m[4] = sy; r.m[5] = uy2; r.m[6] = -fy; r.m[7] = 0;
        r.m[8] = sz; r.m[9] = uz2; r.m[10] = -fz; r.m[11] = 0;
        r.m[12] = -(sx * ex + sy * ey + sz * ez);
        r.m[13] = -(ux2 * ex + uy2 * ey + uz2 * ez);
        r.m[14] = (fx * ex + fy * ey + fz * ez);
        r.m[15] = 1;
        return r;
    }

    public static Mat4 translation(float x, float y, float z) {
        Mat4 r = new Mat4();
        r.m[12] = x; r.m[13] = y; r.m[14] = z;
        return r;
    }

    public static Mat4 scale(float x, float y, float z) {
        Mat4 r = new Mat4();
        r.m[0] = x; r.m[5] = y; r.m[10] = z;
        return r;
    }

    public static Mat4 rotX(float a) {
        Mat4 r = new Mat4();
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        r.m[5] = c; r.m[6] = s; r.m[9] = -s; r.m[10] = c;
        return r;
    }

    public static Mat4 rotY(float a) {
        Mat4 r = new Mat4();
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        r.m[0] = c; r.m[2] = -s; r.m[8] = s; r.m[10] = c;
        return r;
    }

    public static Mat4 rotZ(float a) {
        Mat4 r = new Mat4();
        float c = (float) Math.cos(a), s = (float) Math.sin(a);
        r.m[0] = c; r.m[1] = s; r.m[4] = -s; r.m[5] = c;
        return r;
    }

    /** Rotation that maps the +Y axis onto the given direction. */
    public static Mat4 alignYTo(float dx, float dy, float dz) {
        float len = (float) Math.sqrt(dx * dx + dy * dy + dz * dz);
        if (len < 1e-6f) return new Mat4();
        dx /= len; dy /= len; dz /= len;
        float dot = dy;
        if (dot > 0.9999f) return new Mat4();
        if (dot < -0.9999f) return rotX((float) Math.PI);
        // axis = up x dir = (dz, 0, -dx)
        float ax = dz, ay = 0, az = -dx;
        float al = (float) Math.sqrt(ax * ax + az * az);
        ax /= al; az /= al;
        float ang = (float) Math.acos(Math.max(-1, Math.min(1, dot)));
        float c = (float) Math.cos(ang), s = (float) Math.sin(ang), t = 1 - c;
        Mat4 r = new Mat4();
        r.m[0] = t * ax * ax + c;
        r.m[1] = t * ax * ay + s * az;
        r.m[2] = t * ax * az - s * ay;
        r.m[4] = t * ax * ay - s * az;
        r.m[5] = t * ay * ay + c;
        r.m[6] = t * ay * az + s * ax;
        r.m[8] = t * ax * az + s * ay;
        r.m[9] = t * ay * az - s * ax;
        r.m[10] = t * az * az + c;
        return r;
    }

    public static float[] transformPoint(float[] m, float x, float y, float z) {
        return new float[]{
                m[0] * x + m[4] * y + m[8] * z + m[12],
                m[1] * x + m[5] * y + m[9] * z + m[13],
                m[2] * x + m[6] * y + m[10] * z + m[14]
        };
    }
}
