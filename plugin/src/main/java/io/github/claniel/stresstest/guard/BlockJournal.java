package io.github.claniel.stresstest.guard;

import java.util.ArrayDeque;
import java.util.Deque;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.data.BlockData;

/**
 * Remembers every block a bot broke or placed, so the cleanup can put the old
 * blocks back. Only blocks that still look the way the bot left them are
 * restored, so later changes by real players are kept.
 */
public final class BlockJournal {

    private record Entry(String world, int x, int y, int z, BlockData before, Material after) {
    }

    private final Deque<Entry> entries = new ArrayDeque<>();
    private final int limit;
    private boolean overflow;

    public BlockJournal(int limit) {
        this.limit = limit;
    }

    public void record(Block block, BlockData before, Material after) {
        if (entries.size() >= limit) {
            overflow = true;
            return;
        }
        entries.push(new Entry(block.getWorld().getName(), block.getX(), block.getY(), block.getZ(), before.clone(), after));
    }

    public int size() {
        return entries.size();
    }

    /** True if more blocks changed than the journal could hold. */
    public boolean overflow() {
        return overflow;
    }

    /** Puts blocks back, newest change first. Returns how many were restored. */
    public int restore() {
        int restored = 0;
        while (!entries.isEmpty()) {
            Entry e = entries.pop();
            World world = Bukkit.getWorld(e.world());
            if (world == null) {
                continue;
            }
            Block block = world.getBlockAt(e.x(), e.y(), e.z());
            if (block.getType() == e.after()) {
                block.setBlockData(e.before(), false);
                restored++;
            }
        }
        return restored;
    }
}
