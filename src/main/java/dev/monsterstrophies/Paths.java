package dev.monsterstrophies;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.function.Predicate;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.util.BoundingBox;
import org.bukkit.util.Vector;

/** Finds ways through the arena for computer players: walking, stepping, jumping, climbing, dropping and the jump pad. */
final class Paths {

    private static final int X = 920, Y = 44, Z = -790, NX = 280, NY = 136, NZ = 300;
    private static final byte UNKNOWN = 0, CLIMB = 100, HAZARD = 101;
    private static final int[][] JUMPS;

    static {
        List<int[]> list = new ArrayList<>();
        for (int x = -3; x <= 3; x++) for (int z = -3; z <= 3; z++) if (x * x + z * z > 0 && x * x + z * z <= 9) list.add(new int[] {x, z});
        JUMPS = list.toArray(int[][]::new);
    }

    private final World world;
    /** Per block: 1 + height of its collision box in sixteenths, or one of the special values. */
    private final byte[] cells = new byte[NX * NY * NZ];

    private record Node(Pos pos, Node from, double cost, double rank) {}

    Paths(World world) {
        this.world = world;
    }

    void clear() {
        Arrays.fill(cells, UNKNOWN);
    }

    void forget(Pos p) {
        int i = index(p.x(), p.y(), p.z());
        if (i >= 0) cells[i] = UNKNOWN;
    }

    private static int index(int x, int y, int z) {
        x -= X;
        y -= Y;
        z -= Z;
        return x < 0 || y < 0 || z < 0 || x >= NX || y >= NY || z >= NZ ? -1 : (x * NZ + z) * NY + y;
    }

    private byte cell(int x, int y, int z) {
        int i = index(x, y, z);
        if (i < 0) return HAZARD;
        if (cells[i] == UNKNOWN) cells[i] = read(world.getBlockAt(x, y, z));
        return cells[i];
    }

    private static byte read(Block b) {
        Material type = b.getType();
        if (type.isAir()) return 1;
        if (type == Material.WATER || Tag.CLIMBABLE.isTagged(type)) return CLIMB;
        if (type == Material.LAVA || Tag.FIRE.isTagged(type) || type == Material.COBWEB || type == Material.SWEET_BERRY_BUSH || type == Material.POWDER_SNOW) return HAZARD;
        if (b.isPassable()) return 1;
        double top = 0;
        for (BoundingBox box : b.getCollisionShape().getBoundingBoxes()) top = Math.max(top, box.getMaxY());
        return (byte) (1 + Math.round(top * 16));
    }

    /** Enough room above to jump. */
    boolean roomy(Pos p) {
        return free(p.x(), p.y() + 2, p.z());
    }

    private boolean free(int x, int y, int z) {
        byte c = cell(x, y, z);
        return c == 1 || c == CLIMB;
    }

    /** Height of the floor inside this block, up to a slab. */
    private double low(int x, int y, int z) {
        byte c = cell(x, y, z);
        return c >= CLIMB ? 0 : (c - 1) / 16.0;
    }

    private boolean open(int x, int y, int z) {
        byte c = cell(x, y, z);
        return (c <= 10 || c == CLIMB) && free(x, y + 1, z) && (c <= 4 || c == CLIMB || free(x, y + 2, z));
    }

    private boolean floor(int x, int y, int z) {
        byte below = cell(x, y - 1, z);
        return cell(x, y, z) == CLIMB || low(x, y, z) > 0 || below > 10 && below < CLIMB;
    }

    boolean standable(Pos p) {
        return open(p.x(), p.y(), p.z()) && floor(p.x(), p.y(), p.z());
    }

    private double height(int x, int y, int z) {
        double low = low(x, y, z);
        if (low > 0) return y + low;
        byte below = cell(x, y - 1, z);
        return below > 10 && below < CLIMB ? y - 1 + (below - 1) / 16.0 : y;
    }

    Vector point(Pos p) {
        return new Vector(p.x() + 0.5, height(p.x(), p.y(), p.z()), p.z() + 0.5);
    }

    /** Where someone at this place would stand, or null above the void. */
    private Pos land(int x, int y, int z) {
        for (; y > Y + 4; y--) {
            if (!open(x, y, z)) return null;
            if (floor(x, y, z)) return new Pos(x, y, z);
        }
        return null;
    }

    Pos ground(Vector at) {
        int x = at.getBlockX(), z = at.getBlockZ(), y = (int) Math.floor(at.getY() + 0.3);
        for (int dy : new int[] {0, 1, -1}) if (standable(new Pos(x, y + dy, z))) return new Pos(x, y + dy, z);
        // Standing on the edge of a neighbouring block
        for (int[] d : JUMPS) if (Math.abs(d[0]) + Math.abs(d[1]) <= 2) for (int dy : new int[] {0, 1, -1}) {
            Pos p = new Pos(x + d[0], y + dy, z + d[1]);
            if (Math.abs(p.x() + 0.5 - at.getX()) < 0.95 && Math.abs(p.z() + 0.5 - at.getZ()) < 0.95 && standable(p)) return p;
        }
        return null;
    }

    /** Shortest way to a place that satisfies the goal, or null. */
    List<Pos> find(Pos from, Pos to, Predicate<Pos> goal, int limit) {
        PriorityQueue<Node> queue = new PriorityQueue<>(java.util.Comparator.comparingDouble(Node::rank));
        Map<Pos, Double> best = new HashMap<>();
        queue.add(new Node(from, null, 0, 0));
        best.put(from, 0.0);
        while (!queue.isEmpty() && limit-- > 0) {
            Node n = queue.poll();
            if (n.cost > best.get(n.pos)) continue;
            if (goal.test(n.pos)) return way(n);
            expand(n, to, queue, best);
        }
        return null;
    }

    /** A short random walk that stays on roughly the same level. */
    List<Pos> wander(Pos from, java.util.Random random) {
        int steps = 40 + random.nextInt(160);
        int[] left = {steps};
        List<Pos> way = find(from, from, p -> left[0]-- <= 0 && Math.abs(p.y() - from.y()) <= 3, 400);
        return way == null ? List.of() : way;
    }

    private static List<Pos> way(Node n) {
        List<Pos> list = new ArrayList<>();
        for (; n != null; n = n.from) list.add(n.pos);
        return list.reversed();
    }

    private void expand(Node n, Pos to, PriorityQueue<Node> queue, Map<Pos, Double> best) {
        int x = n.pos.x(), y = n.pos.y(), z = n.pos.z();
        if (cell(x, y, z) == CLIMB) for (int d : new int[] {1, -1}) if (open(x, y + d, z) && (d < 0 || floor(x, y + d, z) || cell(x, y, z) == CLIMB)) {
            Pos p = d > 0 && !floor(x, y + 1, z) ? null : new Pos(x, y + d, z);
            if (p != null) add(n, p, 1.6, to, queue, best);
        }
        boolean up = free(x, y + 2, z);
        double here = height(x, y, z);
        for (int[] j : JUMPS) {
            int nx = x + j[0], nz = z + j[1], ax = Math.abs(j[0]), az = Math.abs(j[1]);
            boolean diagonal = ax == 1 && az == 1, far = ax + az > 1 && !diagonal;
            if (diagonal && !(open(nx, y, z) && open(x, y, nz))) continue;
            if (far && (!up || !clear(x, y + 1, z, j))) continue;
            for (int dy = up ? 1 : 0; dy >= 0; dy--) {
                if (!open(nx, y + dy, nz)) continue;
                Pos p = land(nx, y + dy, nz);
                if (p == null) continue;
                double there = height(p.x(), p.y(), p.z());
                if (there - here > 1.25) continue;
                double drop = Math.max(0, here - there);
                add(n, p, Math.sqrt(ax * ax + az * az) + (far ? 2 : 0) + (there > here + 0.6 ? 0.5 : 0) + drop * 0.3 + (drop > 4 ? 8 : 0), to, queue, best);
                break;
            }
        }
        if (Layout.PADS.get(n.pos) == Layout.PadType.SUPER_LEAP) launch(n, to, queue, best);
    }

    /** The jump pad throws players about 13 blocks high; they steer to any ledge around it. */
    private void launch(Node n, Pos to, PriorityQueue<Node> queue, Map<Pos, Double> best) {
        int x = n.pos.x(), y = n.pos.y(), z = n.pos.z();
        for (int top = y + 1; top <= y + 12 && free(x, top + 1, z); top++) {
            if (top < y + 3) continue;
            for (int dx = -9; dx <= 9; dx++) for (int dz = -9; dz <= 9; dz++) {
                if (dx * dx + dz * dz < 4 || dx * dx + dz * dz > 81 || !open(x + dx, top, z + dz) || !floor(x + dx, top, z + dz)) continue;
                if (clear(x, top, z, new int[] {dx, dz})) add(n, new Pos(x + dx, top, z + dz), 15, to, queue, best);
            }
        }
    }

    private boolean clear(int x, int y, int z, int[] j) {
        int n = 2 * Math.max(Math.abs(j[0]), Math.abs(j[1]));
        for (int i = 1; i < n; i++) {
            int ax = (int) Math.floor(x + 0.5 + j[0] * (double) i / n), az = (int) Math.floor(z + 0.5 + j[1] * (double) i / n);
            if (!free(ax, y, az) || !free(ax, y + 1, az)) return false;
        }
        return true;
    }

    private static void add(Node from, Pos p, double step, Pos to, PriorityQueue<Node> queue, Map<Pos, Double> best) {
        double cost = from.cost + step;
        if (cost >= best.getOrDefault(p, Double.MAX_VALUE)) return;
        best.put(p, cost);
        double dx = p.x() - to.x(), dy = p.y() - to.y(), dz = p.z() - to.z();
        queue.add(new Node(p, from, cost, cost + Math.sqrt(dx * dx + dy * dy + dz * dz)));
    }
}
