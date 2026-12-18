package org.enthusia.teleport.teleport;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;
import org.bukkit.World;

final class DestinationChunks {
    private DestinationChunks() {}

    // Null means every block the main-thread validation can inspect is loaded right now.
    static CompletableFuture<Void> load(Location target, int radius, Location bed) {
        if (target == null || target.getWorld() == null) return null;
        World world = target.getWorld();
        if (radius < 0 || radius > 32) throw new IllegalArgumentException("Invalid safety radius");
        int left = (target.getBlockX() - radius) >> 4;
        int right = (target.getBlockX() + radius) >> 4;
        int top = (target.getBlockZ() - radius) >> 4;
        int bottom = (target.getBlockZ() + radius) >> 4;
        var requests = new ArrayList<CompletableFuture<?>>();
        for (int x = left; x <= right; x++) {
            for (int z = top; z <= bottom; z++) {
                if (!world.isChunkLoaded(x, z)) requests.add(world.getChunkAtAsync(x, z, true));
            }
        }
        if (bed != null) {
            int x = bed.getBlockX() >> 4;
            int z = bed.getBlockZ() >> 4;
            if ((x < left || x > right || z < top || z > bottom) && !world.isChunkLoaded(x, z)) {
                requests.add(world.getChunkAtAsync(x, z, true));
            }
        }
        return requests.isEmpty() ? null : CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new));
    }
}
