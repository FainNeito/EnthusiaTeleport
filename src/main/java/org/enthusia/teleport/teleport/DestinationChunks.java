package org.enthusia.teleport.teleport;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;
import org.bukkit.World;

final class DestinationChunks {
    private static final CompletableFuture<Void> NOT_READY = new CompletableFuture<>();

    private DestinationChunks() {}

    // Null means every block the main-thread validation can inspect is loaded right now.
    static CompletableFuture<Void> load(Location target, int radius, Location bed) {
        return inspect(target, radius, bed, true, false);
    }

    static CompletableFuture<Void> urgent(Location target, int radius, Location bed) {
        return inspect(target, radius, bed, true, true);
    }

    static boolean ready(Location target, int radius, Location bed) {
        return inspect(target, radius, bed, false, false) == null;
    }

    private static CompletableFuture<Void> inspect(Location target, int radius, Location bed, boolean request, boolean urgent) {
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
                if (!world.isChunkLoaded(x, z)) {
                    if (!request) return NOT_READY;
                    requests.add(urgent ? world.getChunkAtAsync(x, z, true, true) : world.getChunkAtAsync(x, z, true));
                }
            }
        }
        if (bed != null) {
            int x = bed.getBlockX() >> 4;
            int z = bed.getBlockZ() >> 4;
            if ((x < left || x > right || z < top || z > bottom) && !world.isChunkLoaded(x, z)) {
                if (!request) return NOT_READY;
                requests.add(urgent ? world.getChunkAtAsync(x, z, true, true) : world.getChunkAtAsync(x, z, true));
            }
        }
        return requests.isEmpty() ? null : CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new));
    }
}
