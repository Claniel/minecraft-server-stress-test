package io.github.claniel.stresstest.behave;

import io.github.claniel.stresstest.run.Bot;
import java.util.EnumSet;
import java.util.Set;
import org.bukkit.Material;
import org.bukkit.Tag;
import org.bukkit.World;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.PlayerInventory;

/**
 * Mines and builds: digs a straight tunnel through natural blocks, bridges
 * gaps with cobblestone and builds a low wall along the way. Blocks are broken
 * and placed through the normal player code, so break and place events,
 * drops, lighting and protection plugins all get their work.
 */
final class Build implements Behaviour {

    private static final BlockFace[] SIDES = {BlockFace.SOUTH, BlockFace.WEST, BlockFace.NORTH, BlockFace.EAST};
    private static final Set<Material> EXTRA = EnumSet.of(Material.GRAVEL, Material.COBBLESTONE, Material.MOSSY_COBBLESTONE,
            Material.SANDSTONE, Material.RED_SANDSTONE, Material.SNOW_BLOCK, Material.CLAY, Material.END_STONE,
            Material.COARSE_DIRT, Material.PODZOL, Material.MYCELIUM, Material.MUD);

    private int side;
    private Block digging;
    private int digTicks;
    private int walkTicks;
    private double goalX;
    private double goalZ;
    private int cooldown;
    private int steps;
    private int rowLength;

    static boolean natural(Block block) {
        Material m = block.getType();
        return Tag.BASE_STONE_OVERWORLD.isTagged(m) || Tag.BASE_STONE_NETHER.isTagged(m) || Tag.DIRT.isTagged(m)
                || Tag.SAND.isTagged(m) || Tag.TERRACOTTA.isTagged(m) || EXTRA.contains(m);
    }

    @Override
    public void start(Bot bot, RunContext run) {
        side = bot.index % SIDES.length;
        rowLength = bot.random.nextInt(6, 15);
        PlayerInventory inv = bot.player.getInventory();
        inv.setItem(0, new ItemStack(Material.IRON_PICKAXE));
        inv.setItem(1, new ItemStack(Material.COBBLESTONE, 64));
        inv.setHeldItemSlot(0);
    }

    @Override
    public void tick(Bot bot, RunContext run) {
        bot.stop();
        if (bot.player.isInWater()) {
            bot.jump = true;
        }
        if (digTicks > 0) {
            bot.lookAt(digging.getX() + 0.5, digging.getY() + 0.5, digging.getZ() + 0.5);
            digTicks--;
            if (digTicks % 4 == 0) {
                bot.player.swingMainHand();
            }
            if (digTicks == 0) {
                if (natural(digging)) {
                    hold(bot, 0);
                    bot.player.breakBlock(digging);
                }
                digging = null;
                cooldown = 2;
            }
            return;
        }
        if (walkTicks > 0) {
            walkTicks--;
            if (bot.distanceTo(goalX, goalZ) < 0.25) {
                walkTicks = 0;
            } else {
                bot.walkTo(goalX, goalZ, false);
                bot.forward = Math.min(1, bot.distanceTo(goalX, goalZ) * 2);
            }
            return;
        }
        if (cooldown > 0) {
            cooldown--;
            return;
        }
        World world = bot.player.getWorld();
        BlockFace face = SIDES[side];
        Block feet = world.getBlockAt((int) Math.floor(bot.motor.x), (int) Math.floor(bot.motor.y + 0.01), (int) Math.floor(bot.motor.z));
        Block front = feet.getRelative(face);
        if (!world.isChunkLoaded(front.getX() >> 4, front.getZ() >> 4)) {
            turn(bot);
            return;
        }
        Block head = front.getRelative(BlockFace.UP);
        Block floor = front.getRelative(BlockFace.DOWN);
        if (natural(head)) {
            dig(bot, head);
        } else if (natural(front)) {
            dig(bot, front);
        } else if (!front.isPassable() || !head.isPassable() || front.isLiquid() && floor.isLiquid()) {
            turn(bot);
        } else if (floor.isEmpty() || floor.isLiquid()) {
            Block below = floor.getRelative(BlockFace.DOWN);
            place(bot, run, below.isSolid() ? below : feet.getRelative(BlockFace.DOWN), below.isSolid() ? BlockFace.UP : face);
            cooldown = 4;
        } else {
            goalX = front.getX() + 0.5;
            goalZ = front.getZ() + 0.5;
            walkTicks = 20;
            steps++;
            if (bot.random.nextInt(3) == 0) {
                // A low wall on the left of the path.
                Block wall = feet.getRelative(SIDES[(side + 1) % 4]);
                if (wall.isEmpty() && wall.getRelative(BlockFace.DOWN).isSolid()) {
                    place(bot, run, wall.getRelative(BlockFace.DOWN), BlockFace.UP);
                }
            }
            if (steps >= rowLength) {
                turn(bot);
            }
        }
    }

    private void dig(Bot bot, Block block) {
        hold(bot, 0);
        digging = block;
        float speed = block.getBreakSpeed(bot.player);
        digTicks = speed <= 0 ? 40 : Math.max(1, Math.min(60, (int) Math.ceil(1 / speed)));
    }

    private void place(Bot bot, RunContext run, Block against, BlockFace face) {
        PlayerInventory inv = bot.player.getInventory();
        ItemStack stack = inv.getItem(1);
        if (stack == null || stack.getType() != Material.COBBLESTONE || stack.getAmount() < 16) {
            inv.setItem(1, new ItemStack(Material.COBBLESTONE, 64));
        }
        hold(bot, 1);
        bot.lookAt(against.getX() + 0.5 + face.getModX() * 0.5, against.getY() + 0.5 + face.getModY() * 0.5,
                against.getZ() + 0.5 + face.getModZ() * 0.5);
        bot.player.swingMainHand();
        run.bridge().useItemOn(bot.player, against, face);
    }

    private void turn(Bot bot) {
        side = (side + (bot.random.nextBoolean() ? 1 : 3)) % SIDES.length;
        steps = 0;
        rowLength = bot.random.nextInt(6, 15);
        cooldown = 5;
    }

    private static void hold(Bot bot, int slot) {
        if (bot.player.getInventory().getHeldItemSlot() != slot) {
            bot.player.getInventory().setHeldItemSlot(slot);
        }
    }
}
