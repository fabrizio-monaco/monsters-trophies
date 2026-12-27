package dev.monsterstrophies;

import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.block.Block;

/** An immutable block position inside the arena world. */
public record Pos(int x, int y, int z) {

    public static Pos of(Block block) {
        return new Pos(block.getX(), block.getY(), block.getZ());
    }

    public Block block(World world) {
        return world.getBlockAt(x, y, z);
    }

    public Location center(World world, double dy) {
        return new Location(world, x + 0.5, y + dy, z + 0.5);
    }

    public Location spawn(World world, float yaw) {
        return new Location(world, x + 0.5, y, z + 0.5, yaw, 0);
    }

    public Pos up(int dy) {
        return new Pos(x, y + dy, z);
    }

    /** True if the location is inside this block column, up to {@code height} blocks above it. */
    public boolean holds(Location at, double height) {
        return at.getBlockX() == x && at.getBlockZ() == z && at.getY() >= y - 0.1 && at.getY() < y + height;
    }
}
