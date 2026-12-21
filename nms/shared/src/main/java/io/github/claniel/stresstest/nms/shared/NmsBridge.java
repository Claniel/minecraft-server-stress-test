package io.github.claniel.stresstest.nms.shared;

import com.mojang.authlib.GameProfile;
import io.github.claniel.stresstest.bridge.BotBridge;
import io.github.claniel.stresstest.bridge.ClientUpdate;
import java.lang.reflect.Field;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.common.ServerboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ServerboundClientCommandPacket;
import net.minecraft.network.protocol.game.ServerboundClientTickEndPacket;
import net.minecraft.network.protocol.game.ServerboundMovePlayerPacket;
import net.minecraft.network.protocol.game.ServerboundPlayerLoadedPacket;
import net.minecraft.network.protocol.game.ServerboundUseItemOnPacket;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ParticleStatus;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.server.players.CachedUserNameToIdResolver;
import net.minecraft.server.players.UserNameToIdResolver;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.ChatVisiblity;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.craftbukkit.CraftServer;
import org.bukkit.craftbukkit.CraftWorld;
import org.bukkit.craftbukkit.entity.CraftPlayer;
import org.bukkit.entity.Player;

/**
 * Bots as real {@link ServerPlayer}s. The server runs the same code for them as
 * for a player that logged in: the join, the per tick work of the connection,
 * movement packets, block placing, the quit and the save.
 */
public final class NmsBridge implements BotBridge {

    private final MinecraftServer server;
    private final Map<UUID, BotConnection> connections = new HashMap<>();
    private int sequence;

    public NmsBridge() {
        this.server = ((CraftServer) Bukkit.getServer()).getServer();
    }

    @Override
    public String target() {
        return Compat.TARGET;
    }

    private static ServerPlayer handle(Player bot) {
        return ((CraftPlayer) bot).getHandle();
    }

    @Override
    public Player spawn(String name, UUID id, Location at, int viewDistance) {
        ServerLevel level = ((CraftWorld) at.getWorld()).getHandle();
        GameProfile profile = new GameProfile(id, name);
        ClientInformation info = new ClientInformation("en_us", viewDistance, ChatVisiblity.FULL, true,
                0x7F, HumanoidArm.RIGHT, false, true, ParticleStatus.MINIMAL);
        ServerPlayer player = new ServerPlayer(server, level, profile, info);
        player.snapTo(at.getX(), at.getY(), at.getZ(), at.getYaw(), at.getPitch());
        // Not persistent: the server skips saving player data, stats and advancements for this player.
        player.persist = false;

        BotConnection connection = new BotConnection();
        CommonListenerCookie initial = CommonListenerCookie.createInitial(profile, false);
        CommonListenerCookie cookie = new CommonListenerCookie(profile, 0, info, false, null,
                initial.channels(), initial.keepAlive());
        connections.put(id, connection);
        try {
            server.getPlayerList().placeNewPlayer(connection, player, cookie);
        } catch (RuntimeException e) {
            connections.remove(id);
            throw e;
        }
        connection.entityId = player.getId();
        // A real client answers the first teleport only after the server has ticked the
        // player at least once, which sets the "last good" position. Set it now, or the
        // first answer (since 26.1 it carries a position) looks like a jump from 0, 0, 0.
        player.connection.resetPosition();
        // What the client sends once the world has loaded on screen.
        player.connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
        return player.getBukkitEntity();
    }

    @Override
    public void remove(Player bot, String reason) {
        BotConnection connection = connections.get(bot.getUniqueId());
        ServerPlayer player = handle(bot);
        if (server.getPlayerList().getPlayer(player.getUUID()) == player) {
            player.connection.onDisconnect(new DisconnectionDetails(Component.literal(reason)));
        }
        if (connection != null) {
            connection.open = false;
        }
        connections.remove(bot.getUniqueId());
    }

    @Override
    public boolean isBot(Player player) {
        return connections.containsKey(player.getUniqueId());
    }

    @Override
    public ClientUpdate clientTick(Player bot) {
        BotConnection connection = connections.get(bot.getUniqueId());
        if (connection == null) {
            return new ClientUpdate(false, false, 0, 0, 0, true);
        }
        ServerPlayer player = handle(bot);
        ServerGamePacketListenerImpl listener = player.connection;
        DisconnectionDetails closed = connection.closedWith;
        if (closed != null) {
            // The server or a plugin kicked the bot. Finish the quit like the network thread would.
            if (server.getPlayerList().getPlayer(player.getUUID()) == player) {
                listener.onDisconnect(closed);
            }
            connection.open = false;
            connections.remove(bot.getUniqueId());
            return new ClientUpdate(false, false, 0, 0, 0, true);
        }
        boolean teleported = false;
        // Only the teleports that were waiting when this tick started. A teleport that
        // the server sends while handling an answer is answered next tick, like a client would.
        for (int waiting = connection.teleports.size(); waiting > 0; waiting--) {
            Integer id = connection.teleports.poll();
            if (id == null) {
                break;
            }
            listener.handleAcceptTeleportPacket(Compat.acceptTeleport(id, player));
            teleported = true;
        }
        for (Long id = connection.keepAlives.poll(); id != null; id = connection.keepAlives.poll()) {
            listener.handleKeepAlive(new ServerboundKeepAlivePacket(id));
        }
        Vec3 push = connection.push.getAndSet(null);
        if (!teleported && push == null) {
            return ClientUpdate.NOTHING;
        }
        return push == null
                ? new ClientUpdate(teleported, false, 0, 0, 0, false)
                : new ClientUpdate(teleported, true, push.x, push.y, push.z, false);
    }

    @Override
    public void move(Player bot, double x, double y, double z, float yaw, float pitch, boolean onGround, boolean horizontalCollision) {
        handle(bot).connection.handleMovePlayer(
                new ServerboundMovePlayerPacket.PosRot(x, y, z, yaw, pitch, onGround, horizontalCollision));
    }

    @Override
    public void endClientTick(Player bot) {
        handle(bot).connection.handleClientTickEnd(ServerboundClientTickEndPacket.INSTANCE);
    }

    @Override
    public void serverTick(Player bot) {
        handle(bot).connection.tick();
    }

    @Override
    public void useItemOn(Player bot, Block block, BlockFace face) {
        Direction direction = switch (face) {
            case UP -> Direction.UP;
            case DOWN -> Direction.DOWN;
            case NORTH -> Direction.NORTH;
            case SOUTH -> Direction.SOUTH;
            case EAST -> Direction.EAST;
            case WEST -> Direction.WEST;
            default -> throw new IllegalArgumentException("not a block side: " + face);
        };
        BlockPos pos = new BlockPos(block.getX(), block.getY(), block.getZ());
        Vec3 hit = new Vec3(pos.getX() + 0.5 + direction.getStepX() * 0.5,
                pos.getY() + 0.5 + direction.getStepY() * 0.5,
                pos.getZ() + 0.5 + direction.getStepZ() * 0.5);
        handle(bot).connection.handleUseItemOn(new ServerboundUseItemOnPacket(
                InteractionHand.MAIN_HAND, new BlockHitResult(hit, direction, pos, false), ++sequence));
    }

    @Override
    public void respawn(Player bot) {
        ServerGamePacketListenerImpl listener = handle(bot).connection;
        listener.handleClientCommand(new ServerboundClientCommandPacket(ServerboundClientCommandPacket.Action.PERFORM_RESPAWN));
        handle(bot).connection.handleAcceptPlayerLoad(new ServerboundPlayerLoadedPacket());
    }

    @Override
    public long packetsSent(Player bot) {
        BotConnection connection = connections.get(bot.getUniqueId());
        return connection == null ? 0 : connection.sent.sum();
    }

    @Override
    public List<Path> playerFiles(UUID id) {
        String name = id.toString();
        Path data = server.getPlayerList().playerIo.getPlayerDir().toPath();
        Path stats = server.getWorldPath(LevelResource.PLAYER_STATS_DIR);
        Path advancements = server.getWorldPath(LevelResource.PLAYER_ADVANCEMENTS_DIR);
        return List.of(data.resolve(name + ".dat"), data.resolve(name + ".dat_old"),
                stats.resolve(name + ".json"), advancements.resolve(name + ".json"));
    }

    @Override
    public boolean forget(UUID id, String name) {
        UserNameToIdResolver cache = server.services().nameToIdCache();
        if (!(cache instanceof CachedUserNameToIdResolver cached)) {
            return false;
        }
        boolean removed = false;
        try {
            removed |= removeKey(cached, "profilesByName", name.toLowerCase(Locale.ROOT));
            removed |= removeKey(cached, "profilesByUUID", id);
        } catch (ReflectiveOperationException e) {
            return false;
        }
        if (removed) {
            cached.save();
        }
        return removed;
    }

    private static boolean removeKey(CachedUserNameToIdResolver cache, String field, Object key) throws ReflectiveOperationException {
        Field f = CachedUserNameToIdResolver.class.getDeclaredField(field);
        f.setAccessible(true);
        Map<?, ?> map = (Map<?, ?>) f.get(cache);
        synchronized (cache) {
            return map.remove(key) != null;
        }
    }
}
