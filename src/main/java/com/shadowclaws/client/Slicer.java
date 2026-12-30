package com.shadowclaws.client;

import java.util.ArrayList;
import java.util.List;

/** Pure geometry: keeps the part of a polygon that lies between two parallel planes. */
public final class Slicer {
    public record Vertex(float x, float y, float z, float u, float v, float nx, float ny, float nz,
                         int r, int g, int b, int a, int light) {
        float dot(float[] n) { return x * n[0] + y * n[1] + z * n[2]; }

        Vertex lerp(Vertex o, float t) {
            return new Vertex(mix(x, o.x, t), mix(y, o.y, t), mix(z, o.z, t), mix(u, o.u, t), mix(v, o.v, t),
                    nx, ny, nz, r, g, b, a, light);
        }

        private static float mix(float p, float q, float t) { return p + (q - p) * t; }
    }

    public static List<Vertex> slab(List<Vertex> polygon, float[] normal, float low, float high) {
        return clip(clip(polygon, normal, low, 1), normal, high, -1);
    }

    private static List<Vertex> clip(List<Vertex> in, float[] n, float d, int sign) {
        List<Vertex> out = new ArrayList<>(6);
        for (int i = 0; i < in.size(); i++) {
            Vertex a = in.get(i);
            Vertex b = in.get((i + 1) % in.size());
            float da = (a.dot(n) - d) * sign;
            float db = (b.dot(n) - d) * sign;
            if (da >= 0) out.add(a);
            if ((da >= 0) != (db >= 0)) out.add(a.lerp(b, da / (da - db)));
        }
        return out;
    }
}
