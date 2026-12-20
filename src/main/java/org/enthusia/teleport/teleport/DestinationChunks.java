package org.enthusia.teleport.teleport;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import org.bukkit.Bukkit;
import org.bukkit.plugin.Plugin;
import java.util.concurrent.CompletableFuture;
import org.bukkit.Location;
import org.bukkit.World;

final class DestinationChunks {
    private static final CompletableFuture<Void> NOT_READY = new CompletableFuture<>();

    private DestinationChunks() {}

    private record Key(World world, int x, int z) {}

    // Bukkit owns one ticket per plugin and chunk. Share it across concurrent warmups.
    static final class Tickets {
        private final Map<Key, Integer> users = new HashMap<>();
        private final Plugin plugin;

        Tickets(Plugin plugin) { this.plugin = plugin; }

        final class Lease implements AutoCloseable {
            private final Set<Key> held = new HashSet<>();
            private boolean closed;

            private void retain(Key key) {
                if (closed || held.contains(key)) return;
                int count = users.getOrDefault(key, 0);
                if (count == 0 && !key.world.addPluginChunkTicket(key.x, key.z, plugin)) return;
                users.put(key, count + 1);
                held.add(key);
            }

            private void completed(Key key) {
                if (!closed && key.world.isChunkLoaded(key.x, key.z)) retain(key);
            }

            private void loaded(Key key) {
                if (Bukkit.isPrimaryThread()) completed(key);
                else if (plugin.isEnabled()) Bukkit.getScheduler().runTask(plugin, () -> completed(key));
            }

            @Override public void close() {
                closed = true;
                for (Key key : held) {
                    int count = users.get(key);
                    if (count > 1) users.put(key, count - 1);
                    else {
                        users.remove(key);
                        key.world.removePluginChunkTicket(key.x, key.z, plugin);
                    }
                }
                held.clear();
            }
        }
    }

    // Null means every block the main-thread validation can inspect is loaded right now.
    static CompletableFuture<Void> load(Location target, double radius, Location bed) {
        return inspect(target, radius, bed, true, false, null);
    }

    static CompletableFuture<Void> prepare(Location target, double radius, Location bed, Tickets.Lease lease, boolean urgent) {
        return inspect(target, radius, bed, true, urgent, lease);
    }

    static boolean ready(Location target, double radius, Location bed) {
        return inspect(target, radius, bed, false, false, null) == null;
    }

    private static CompletableFuture<?> request(World world, int x, int z, boolean urgent, Tickets.Lease lease) {
        var load = urgent ? world.getChunkAtAsync(x, z, true, true) : world.getChunkAtAsync(x, z, true);
        if (lease == null) return load;
        return load.thenAccept(chunk -> {
            if (chunk != null) lease.loaded(new Key(world, x, z));
        });
    }

    private static CompletableFuture<Void> inspect(Location target, double radius, Location bed, boolean request, boolean urgent, Tickets.Lease lease) {
        if (target == null || target.getWorld() == null) return null;
        World world = target.getWorld();
        if (radius < 0 || radius > 32) throw new IllegalArgumentException("Invalid safety radius");
        int left = ((int) Math.floor(target.getX() - radius)) >> 4;
        int right = ((int) Math.floor(target.getX() + radius)) >> 4;
        int top = ((int) Math.floor(target.getZ() - radius)) >> 4;
        int bottom = ((int) Math.floor(target.getZ() + radius)) >> 4;
        var requests = new ArrayList<CompletableFuture<?>>();
        for (int x = left; x <= right; x++) {
            for (int z = top; z <= bottom; z++) {
                if (!world.isChunkLoaded(x, z)) {
                    if (!request) return NOT_READY;
                    requests.add(request(world, x, z, urgent, lease));
                } else if (lease != null) lease.retain(new Key(world, x, z));
            }
        }
        if (bed != null) {
            int x = bed.getBlockX() >> 4;
            int z = bed.getBlockZ() >> 4;
            if (x < left || x > right || z < top || z > bottom) {
                if (!world.isChunkLoaded(x, z)) {
                    if (!request) return NOT_READY;
                    requests.add(request(world, x, z, urgent, lease));
                } else if (lease != null) lease.retain(new Key(world, x, z));
            }
        }
        return requests.isEmpty() ? null : CompletableFuture.allOf(requests.toArray(CompletableFuture[]::new));
    }
}
