package com.rlcars.physics;

/** Quaternião imutável (x,y,z,w). Rotação "local -> mundo". */
public final class Q4 {
    public static final Q4 IDENTITY = new Q4(0, 0, 0, 1);
    public final double x, y, z, w;

    public Q4(double x, double y, double z, double w) { this.x = x; this.y = y; this.z = z; this.w = w; }

    public static Q4 axisAngle(V3 unitAxis, double angle) {
        double s = Math.sin(angle * 0.5);
        return new Q4(unitAxis.x * s, unitAxis.y * s, unitAxis.z * s, Math.cos(angle * 0.5));
    }

    /** this * b  (aplica b primeiro, depois this). */
    public Q4 mul(Q4 b) {
        return new Q4(
            w * b.x + x * b.w + y * b.z - z * b.y,
            w * b.y - x * b.z + y * b.w + z * b.x,
            w * b.z + x * b.y - y * b.x + z * b.w,
            w * b.w - x * b.x - y * b.y - z * b.z);
    }

    public Q4 normalize() {
        double l = Math.sqrt(x * x + y * y + z * z + w * w);
        return l < 1e-12 ? IDENTITY : new Q4(x / l, y / l, z / l, w / l);
    }

    public Q4 conj() { return new Q4(-x, -y, -z, w); }

    public V3 rotate(V3 v) {
        // t = 2 * (q.xyz x v);  v' = v + w*t + q.xyz x t
        double tx = 2 * (y * v.z - z * v.y);
        double ty = 2 * (z * v.x - x * v.z);
        double tz = 2 * (x * v.y - y * v.x);
        return new V3(
            v.x + w * tx + (y * tz - z * ty),
            v.y + w * ty + (z * tx - x * tz),
            v.z + w * tz + (x * ty - y * tx));
    }

    public Q4 slerp(Q4 b, double t) {
        double dot = x * b.x + y * b.y + z * b.z + w * b.w;
        double bx = b.x, by = b.y, bz = b.z, bw = b.w;
        if (dot < 0) { dot = -dot; bx = -bx; by = -by; bz = -bz; bw = -bw; }
        if (dot > 0.9995) {
            return new Q4(x + (bx - x) * t, y + (by - y) * t, z + (bz - z) * t, w + (bw - w) * t).normalize();
        }
        double th = Math.acos(dot), s = Math.sin(th);
        double a = Math.sin((1 - t) * th) / s, c = Math.sin(t * th) / s;
        return new Q4(x * a + bx * c, y * a + by * c, z * a + bz * c, w * a + bw * c);
    }

    /** Rotação de yaw (Minecraft, graus) em torno de +Y: forward = (-sin(yaw), 0, cos(yaw)). */
    public static Q4 fromMinecraftYaw(double yawDegrees) {
        return axisAngle(V3.UP, -Math.toRadians(yawDegrees));
    }
}
