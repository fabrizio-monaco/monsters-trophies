import java.awt.Color;
import java.awt.image.BufferedImage;
import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.stream.IntStream;
import javax.imageio.ImageIO;

/** Ray-traced previews. Usage: Render scene.bin out.png columns width height ambient "name x y z tx ty tz fov" ... */
public class Render {
    static final class Box { int rx, ry, axis; float[] a = new float[3], b = new float[3], org = new float[3]; double sin, cos, scale = 1; int[] tex = new int[6], rot = new int[6]; float[][] uv = new float[6][4]; boolean[] tint = new boolean[6]; boolean rotated; }
    static int NX, NY, NZ, X0, Z0; static short[] blocks; static byte[] light; static Box[][] models; static int[] emit, tints; static int[][] tex; static int[] tw; static boolean[] full; static boolean[] opaque;
    static int at(int x, int y, int z) { return (x * NY + y) * NZ + z; }

    public static void main(String[] a) throws Exception {
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(new FileInputStream(a[0]), 1 << 20))) {
            NX = in.readInt(); NY = in.readInt(); NZ = in.readInt(); X0 = in.readInt(); Z0 = in.readInt(); in.readInt();
            int n = in.readInt(); models = new Box[n][]; emit = new int[n]; tints = new int[n]; full = new boolean[n]; opaque = new boolean[n];
            for (int i = 0; i < n; i++) {
                emit[i] = in.readInt(); tints[i] = in.readInt(); models[i] = new Box[in.readInt()];
                for (int j = 0; j < models[i].length; j++) {
                    Box b = models[i][j] = new Box(); b.rx = in.readInt(); b.ry = in.readInt();
                    for (int k = 0; k < 3; k++) b.a[k] = in.readFloat() / 16; for (int k = 0; k < 3; k++) b.b[k] = in.readFloat() / 16;
                    b.axis = in.readInt(); double an = Math.toRadians(in.readFloat()); b.sin = Math.sin(an); b.cos = Math.cos(an); b.rotated = an != 0;
                    for (int k = 0; k < 3; k++) b.org[k] = in.readFloat() / 16; if (in.readBoolean()) b.scale = 1 / Math.cos(an);
                    for (int f = 0; f < 6; f++) { b.tex[f] = in.readInt(); for (int k = 0; k < 4; k++) b.uv[f][k] = in.readFloat(); b.rot[f] = in.readInt(); b.tint[f] = in.readBoolean(); }
                }
                for (Box b : models[i]) if (b.a[0] <= 0 && b.a[1] <= 0 && b.a[2] <= 0 && b.b[0] >= 1 && b.b[1] >= 1 && b.b[2] >= 1) full[i] = true;
            }
            int t = in.readInt(); tex = new int[t][]; tw = new int[t]; boolean[] solid = new boolean[t];
            for (int i = 0; i < t; i++) {
                byte[] d = new byte[in.readInt()]; in.readFully(d); BufferedImage im = ImageIO.read(new ByteArrayInputStream(d)); int w = im.getWidth(); tw[i] = w; tex[i] = im.getRGB(0, 0, w, w, null, 0, w);
                solid[i] = true; for (int p : tex[i]) if (p >>> 24 < 200) solid[i] = false;
            }
            for (int i = 0; i < n; i++) if (full[i]) { opaque[i] = true; for (Box b : models[i]) for (int f : b.tex) if (f >= 0 && !solid[f]) opaque[i] = false; }
            blocks = new short[NX * NY * NZ]; byte[] raw = new byte[blocks.length * 2]; in.readFully(raw); for (int i = 0; i < blocks.length; i++) blocks[i] = (short) ((raw[2 * i] & 255) << 8 | raw[2 * i + 1] & 255);
        }
        lights();
        int cols = Integer.parseInt(a[2]), W = Integer.parseInt(a[3]), H = Integer.parseInt(a[4]); double amb = Double.parseDouble(a[5]); int shots = a.length - 6;
        BufferedImage out = new BufferedImage(W * cols, H * ((shots + cols - 1) / cols), BufferedImage.TYPE_INT_RGB);
        for (int s = 0; s < shots; s++) {
            String[] q = a[6 + s].trim().split("\\s+"); double[] v = new double[7]; for (int i = 0; i < 7; i++) v[i] = Double.parseDouble(q[i + 1]);
            double fx = v[3] - v[0], fy = v[4] - v[1], fz = v[5] - v[2], l = Math.sqrt(fx * fx + fy * fy + fz * fz); double Fx = fx / l, Fy = fy / l, Fz = fz / l;
            double rx = -Fz, rz = Fx, rl = Math.hypot(rx, rz); if (rl < 1e-6) { rx = 1; rz = 0; rl = 1; } final double Rx = rx / rl, Rz = rz / rl; final double Ux = -Rz * Fy, Uy = Rz * Fx - Rx * Fz, Uz = Rx * Fy;
            double f = Math.tan(Math.toRadians(v[6] / 2)); int ox = s % cols * W, oy = s / cols * H; int SS = 2; final double[] V = v;
            IntStream.range(0, H).parallel().forEach(j -> { for (int i = 0; i < W; i++) { double r = 0, g = 0, b = 0; for (int k = 0; k < SS * SS; k++) {
                double u = (2 * (i + (k % SS + .5) / SS) / W - 1) * f, w = (1 - 2 * (j + (k / SS + .5) / SS) / H) * f * H / W;
                int c = trace(V[0], V[1], V[2], Fx + Rx * u + Ux * w, Fy + Uy * w, Fz + Rz * u + Uz * w, amb); r += c >> 16 & 255; g += c >> 8 & 255; b += c & 255; }
                int m = SS * SS; synchronized (out) { out.setRGB(ox + i, oy + j, (int) (r / m) << 16 | (int) (g / m) << 8 | (int) (b / m)); } } });
            var gr = out.createGraphics(); gr.setColor(Color.WHITE); gr.drawString(q[0], ox + 6, oy + 14); gr.dispose();
        }
        ImageIO.write(out, "png", new File(a[1]));
    }

    static void lights() {
        light = new byte[blocks.length]; ArrayDeque<Integer> q = new ArrayDeque<>();
        for (int i = 0; i < blocks.length; i++) { int e = emit[blocks[i] & 0xffff]; if (e > 0) { light[i] = (byte) e; q.add(i); } }
        int[] step = {1, -1, NZ, -NZ, NY * NZ, -NY * NZ};
        while (!q.isEmpty()) { int i = q.poll(); int l = light[i] - 1; if (l <= 0) continue; for (int s : step) { int n = i + s; if (n < 0 || n >= blocks.length || light[n] >= l || opaque[blocks[n] & 0xffff]) continue; light[n] = (byte) l; q.add(n); } }
    }

    static int trace(double ox, double oy, double oz, double dx, double dy, double dz, double amb) {
        double len = Math.sqrt(dx * dx + dy * dy + dz * dz); dx /= len; dy /= len; dz /= len; ox -= X0; oz -= Z0;
        int x = (int) Math.floor(ox), y = (int) Math.floor(oy), z = (int) Math.floor(oz), sx = dx > 0 ? 1 : -1, sy = dy > 0 ? 1 : -1, sz = dz > 0 ? 1 : -1;
        double tx = Math.abs(1 / dx), ty = Math.abs(1 / dy), tz = Math.abs(1 / dz), mx = ((dx > 0 ? x + 1 : x) - ox) / dx, my = ((dy > 0 ? y + 1 : y) - oy) / dy, mz = ((dz > 0 ? z + 1 : z) - oz) / dz;
        double water = 0; int film = 0; double[] hit = new double[5]; double k = 0; int sky = sky(dy);
        for (int n = 0; n < 700; n++) {
            if (x >= 0 && y >= 0 && z >= 0 && x < NX && y < NY && z < NZ) {
                int id = blocks[at(x, y, z)] & 0xffff;
                if (models[id].length > 0) {
                    int c = hit(id, ox - x, oy - y, oz - z, dx, dy, dz, hit);
                    if (c != 0 && c >>> 24 < 200) { if (water == 0) { water = .42; film = c; } }
                    else if (c != 0 && c >>> 24 >= 200) {
                        int px = (int) Math.floor(ox + dx * hit[0] - dx * 1e-3 + hit[1] * .5), py = (int) Math.floor(oy + dy * hit[0] + hit[2] * .5), pz = (int) Math.floor(oz + dz * hit[0] - dz * 1e-3 + hit[3] * .5);
                        int bl = Math.max(light[at(x, y, z)], px >= 0 && py >= 0 && pz >= 0 && px < NX && py < NY && pz < NZ ? light[at(px, py, pz)] : 0);
                        double L = bl / 15.0, B = L / (4 - 3 * L) * 1.05, shade = Math.abs(hit[2]) > .7 ? hit[2] > 0 ? 1 : .5 : Math.abs(hit[1]) > .7 ? .6 : .8;
                        double r = Math.min(1, amb * .82 + B) * shade, g = Math.min(1, amb * .88 + B * .86) * shade, b = Math.min(1, amb * 1.12 + B * .7) * shade;
                        if (emit[id] >= 10) { r = Math.max(r, .95); g = Math.max(g, .95); b = Math.max(b, .95); }
                        double fog = Math.min(1, Math.max(0, (hit[0] - 90) / 170)); int R = (int) (((c >> 16 & 255) * r) * (1 - fog) + fog * (sky >> 16 & 255)), G = (int) (((c >> 8 & 255) * g) * (1 - fog) + fog * (sky >> 8 & 255)), Bb = (int) (((c & 255) * b) * (1 - fog) + fog * (sky & 255));
                        return mix(R << 16 | G << 8 | Bb, water, film, amb);
                    }
                }
            } else if (y < 0 && dy < 0 || y >= NY && dy > 0 || x < 0 && dx < 0 || x >= NX && dx > 0 || z < 0 && dz < 0 || z >= NZ && dz > 0) break;
            if (mx < my && mx < mz) { x += sx; mx += tx; } else if (my < mz) { y += sy; my += ty; } else { z += sz; mz += tz; }
        }
        return mix(sky, water, film, amb);
    }
    static int sky(double dy) { double t = Math.max(0, Math.min(1, .5 - dy)); return (int) (14 + 26 * t) << 16 | (int) (18 + 34 * t) << 8 | (int) (40 + 48 * t); }
    static int mix(int c, double w, int f, double amb) { if (w == 0) return c; double l = .35 + amb; return (int) Math.min(255, (c >> 16 & 255) * (1 - w) + (f >> 16 & 255) * w * l) << 16 | (int) Math.min(255, (c >> 8 & 255) * (1 - w) + (f >> 8 & 255) * w * l) << 8 | (int) Math.min(255, (c & 255) * (1 - w) + (f & 255) * w * l); }

    /** Colour of the first box hit in this cell; out = distance and world normal. */
    static int hit(int id, double ox, double oy, double oz, double dx, double dy, double dz, double[] out) {
        double best = 1e9; int color = 0;
        for (Box b : models[id]) {
            double px = ox - .5, py = oy - .5, pz = oz - .5, vx = dx, vy = dy, vz = dz, t;
            for (int r = 0; r < b.ry; r += 90) { t = px; px = pz; pz = -t; t = vx; vx = vz; vz = -t; }
            for (int r = 0; r < b.rx; r += 90) { t = pz; pz = py; py = -t; t = vz; vz = vy; vy = -t; }
            px += .5; py += .5; pz += .5;
            if (b.rotated) {
                px -= b.org[0]; py -= b.org[1]; pz -= b.org[2]; double c = b.cos, s = b.sin, q;
                if (b.axis == 1) { q = px * c - pz * s; pz = px * s + pz * c; px = q; q = vx * c - vz * s; vz = vx * s + vz * c; vx = q; px /= b.scale; pz /= b.scale; vx /= b.scale; vz /= b.scale; }
                else if (b.axis == 0) { q = py * c + pz * s; pz = -py * s + pz * c; py = q; q = vy * c + vz * s; vz = -vy * s + vz * c; vy = q; }
                else { q = px * c + py * s; py = -px * s + py * c; px = q; q = vx * c + vy * s; vy = -vx * s + vy * c; vx = q; }
                px += b.org[0]; py += b.org[1]; pz += b.org[2];
            }
            double[] p = {px, py, pz}, v = {vx, vy, vz}; double lo = -1e9, hi = 1e9; int fl = -1, fh = -1;
            for (int i = 0; i < 3; i++) {
                if (Math.abs(v[i]) < 1e-9) { if (p[i] < b.a[i] || p[i] > b.b[i]) lo = 1e10; continue; }
                double t1 = (b.a[i] - p[i]) / v[i], t2 = (b.b[i] - p[i]) / v[i]; int f1 = i * 2, f2 = i * 2 + 1; if (t1 > t2) { t = t1; t1 = t2; t2 = t; int f = f1; f1 = f2; f2 = f; }
                if (t1 > lo) { lo = t1; fl = f1; } if (t2 < hi) { hi = t2; fh = f2; }
            }
            if (lo > hi + 1e-9 || hi < 1e-6) continue;
            for (int side = 0; side < 2; side++) {
                double d = side == 0 ? lo : hi; int f = side == 0 ? fl : fh; if (f < 0 || d < 1e-6 || d >= best) continue; if (b.tex[f] == -1) continue;
                if (side == 1 && full[id]) break;
                int c; if (b.tex[f] <= -2) c = (id >= 0 ? 0xFF000000 : 0) | (-2 - b.tex[f]); else c = sample(b, f, p, v, d);
                if (b.tex[f] == -2 - 0x3F76E4) c = 0x603F76E4;
                if (c >>> 24 < 40) continue;
                if (b.tint[f]) { int T = tints[id]; c = c & 0xFF000000 | ((c >> 16 & 255) * (T >> 16 & 255) / 255) << 16 | ((c >> 8 & 255) * (T >> 8 & 255) / 255) << 8 | (c & 255) * (T & 255) / 255; }
                best = d; color = c >>> 24 >= 200 || !full[id] && c >>> 24 >= 128 ? c | 0xFF000000 : c; double[] nn = new double[3]; nn[f / 2] = f % 2 == 0 ? -1 : 1; double X = nn[0], Y = nn[1], Z = nn[2];
                for (int r = 0; r < b.rx; r += 90) { t = Y; Y = Z; Z = -t; t = Y; Y = t; Y = nn[2] * 0 + Y; }
                for (int r = 0; r < b.ry; r += 90) { t = Z; Z = X; X = -t; }
                out[0] = d; out[1] = X; out[2] = Y; out[3] = Z; break;
            }
        }
        return color;
    }

    static int sample(Box b, int f, double[] p, double[] v, double d) {
        double[] q = new double[3]; for (int i = 0; i < 3; i++) { double s = b.b[i] - b.a[i]; q[i] = s < 1e-6 ? 0 : Math.max(0, Math.min(.9999, (p[i] + v[i] * d - b.a[i]) / s)); }
        double u, w; switch (f) { case 0 -> { u = q[2]; w = 1 - q[1]; } case 1 -> { u = 1 - q[2]; w = 1 - q[1]; } case 2 -> { u = q[0]; w = 1 - q[2]; } case 3 -> { u = q[0]; w = q[2]; } case 4 -> { u = 1 - q[0]; w = 1 - q[1]; } default -> { u = q[0]; w = 1 - q[1]; } }
        for (int r = 0; r < b.rot[f]; r += 90) { double t = u; u = w; w = 1 - t; }
        float[] r = b.uv[f]; int n = tw[b.tex[f]]; int X = (int) ((r[0] + (r[2] - r[0]) * u) / 16 * n), Y = (int) ((r[1] + (r[3] - r[1]) * w) / 16 * n);
        return tex[b.tex[f]][Math.max(0, Math.min(n - 1, Y)) * n + Math.max(0, Math.min(n - 1, X))];
    }
}
