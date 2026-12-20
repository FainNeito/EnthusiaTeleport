package org.enthusia.teleport.teleport;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.data.Waterlogged;

public class SafeLocationFinder {

    private final int radius;

    int radius() { return radius; }

    public SafeLocationFinder(int radius) {
        this.radius = radius;
    }

    /**
     * Used for live teleports (tpa, spawn, rtp, etc.).
     * Water is allowed, lava is not, need solid ground or water at feet.
     */
    public Location findSafeTeleportLocation(Location target) {
        if (target == null || target.getWorld() == null) return null;
        World world = target.getWorld();

        int baseX = target.getBlockX();
        int baseY = target.getBlockY();
        int baseZ = target.getBlockZ();

        Location best = null;
        double bestDistSq = Double.MAX_VALUE;

        for (int dx = -radius; dx <= radius; dx++) {
            for (int dz = -radius; dz <= radius; dz++) {
                for (int dy = -radius; dy <= radius; dy++) {
                    int x = baseX + dx;
                    int y = baseY + dy;
                    int z = baseZ + dz;

                    Block feet = world.getBlockAt(x, y, z);
                    Block head = feet.getRelative(BlockFace.UP);
                    Block below = feet.getRelative(BlockFace.DOWN);

                    if (!isPassableForTeleport(feet.getType())) continue;
                    if (!isPassableForTeleport(head.getType())) continue;
                    if (!isSupportedForTeleport(feet.getType(), below.getType())) continue;

                    Location candidate = new Location(
                            world,
                            x + 0.5,
                            y,
                            z + 0.5,
                            target.getYaw(),
                            target.getPitch()
                    );

                    double distSq = candidate.distanceSquared(target);
                    if (distSq < bestDistSq) {
                        bestDistSq = distSq;
                        best = candidate;
                    }
                }
            }
        }

        if (best != null) {
            return best;
        }

        return findGroundStraightBelow(target);
    }

    private Location findGroundStraightBelow(Location target) {
        World world = target.getWorld();
        int x = target.getBlockX();
        int z = target.getBlockZ();
        int startY = Math.min(target.getBlockY(), world.getMaxHeight() - 2);

        for (int y = startY; y >= world.getMinHeight() + 1; y--) {
            Block feet = world.getBlockAt(x, y, z);
            Block head = feet.getRelative(BlockFace.UP);
            Block below = feet.getRelative(BlockFace.DOWN);

            if (!isPassableForTeleport(feet.getType())) continue;
            if (!isPassableForTeleport(head.getType())) continue;
            if (!isSupportedForTeleport(feet.getType(), below.getType())) continue;

            return new Location(
                    world,
                    x + 0.5,
                    y,
                    z + 0.5,
                    target.getYaw(),
                    target.getPitch()
            );
        }

        return null;
    }

    public boolean isSafeTeleportLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        World world = loc.getWorld();
        int x = loc.getBlockX();
        int y = loc.getBlockY();
        int z = loc.getBlockZ();

        Block feet = world.getBlockAt(x, y, z);
        Block head = feet.getRelative(BlockFace.UP);
        Block below = feet.getRelative(BlockFace.DOWN);

        return isPassableForTeleport(feet.getType())
                && isPassableForTeleport(head.getType())
                && isSupportedForTeleport(feet.getType(), below.getType());
    }

    private boolean isPassableForTeleport(Material mat) {
        if (mat == Material.LAVA) return false;
        if (mat.isAir()) return true;

        // allow water-y stuff for teleports
        if (isWaterSafeForTeleport(mat)) {
            return true;
        }

        return !mat.isSolid();
    }

    private boolean isSupportedForTeleport(Material feet, Material below) {
        return isSolidGroundForTeleport(below) || isWaterSafeForTeleport(feet);
    }

    private boolean isSolidGroundForTeleport(Material mat) {
        if (mat == Material.LAVA || mat == Material.WATER) return false;
        return mat.isSolid();
    }

    private boolean isWaterSafeForTeleport(Material mat) {
        return mat == Material.WATER
                || mat == Material.KELP
                || mat == Material.KELP_PLANT
                || mat == Material.SEAGRASS
                || mat == Material.TALL_SEAGRASS;
    }

    static final double HOME_HALF_WIDTH = 0.3 - 1.0e-6;

    // Homes preserve fractional positions. Test the standing player's actual footprint,
    // including support from slabs, stairs and carpets and headroom in the third block.
    public boolean isSafeHomeLocation(Location loc) {
        if (loc == null || loc.getWorld() == null) return false;
        World world = loc.getWorld();
        double epsilon = 1.0e-6;
        double left = loc.getX() - HOME_HALF_WIDTH, right = loc.getX() + HOME_HALF_WIDTH;
        double front = loc.getZ() - HOME_HALF_WIDTH, back = loc.getZ() + HOME_HALF_WIDTH;
        double feet = loc.getY(), top = feet + 1.8 - epsilon;
        boolean supported = false;
        for (int x = (int) Math.floor(left); x <= Math.floor(right); x++) {
            for (int z = (int) Math.floor(front); z <= Math.floor(back); z++) {
                for (int y = loc.getBlockY() - 1; y <= Math.floor(top); y++) {
                    Block block = world.getBlockAt(x, y, z);
                    Material type = block.getType();
                    if (y + 1 > feet + epsilon && (block.isLiquid() || type == Material.WATER
                            || type == Material.LAVA || type == Material.POWDER_SNOW
                            || type == Material.FIRE || type == Material.SOUL_FIRE
                            || (block.getBlockData() instanceof Waterlogged wet && wet.isWaterlogged()))) return false;
                    for (var box : block.getCollisionShape().getBoundingBoxes()) {
                        if (x + box.getMaxX() <= left || x + box.getMinX() >= right
                                || z + box.getMaxZ() <= front || z + box.getMinZ() >= back) continue;
                        double surface = y + box.getMaxY();
                        if (surface > feet + epsilon && y + box.getMinY() < top) return false;
                        if (Math.abs(surface - feet) <= epsilon) {
                            if (type == Material.MAGMA_BLOCK || type == Material.CACTUS
                                    || type == Material.CAMPFIRE || type == Material.SOUL_CAMPFIRE) return false;
                            supported = true;
                        }
                    }
                }
            }
        }
        return supported;
    }
}
