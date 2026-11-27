package com.rlcars.physics;

/** Vetor 3D imutável (sem dependências do Minecraft). Eixos como no Minecraft: +X este, +Y cima, +Z sul. */
public final class V3 {
    public static final V3 ZERO = new V3(0, 0, 0);
    public static final V3 UP = new V3(0, 1, 0);
    /** Frente local do carro (yaw 0 do Minecraft olha para +Z). */
    public static final V3 FWD = new V3(0, 0, 1);

    public final double x, y, z;

    public V3(double x, double y, double z) { this.x = x; this.y = y; this.z = z; }

    public V3 add(V3 o) { return new V3(x + o.x, y + o.y, z + o.z); }
    public V3 sub(V3 o) { return new V3(x - o.x, y - o.y, z - o.z); }
    public V3 mul(double s) { return new V3(x * s, y * s, z * s); }
    public V3 neg() { return new V3(-x, -y, -z); }
    public double dot(V3 o) { return x * o.x + y * o.y + z * o.z; }
    public V3 cross(V3 o) { return new V3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x); }
    public double lengthSq() { return x * x + y * y + z * z; }
    public double length() { return Math.sqrt(lengthSq()); }

    public V3 normalizedOr(V3 fallback) {
        double l = length();
        return l < 1e-12 ? fallback : mul(1.0 / l);
    }

    public double get(int axis) { return axis == 0 ? x : axis == 1 ? y : z; }

    @Override public String toString() { return String.format("(%.3f, %.3f, %.3f)", x, y, z); }
}
