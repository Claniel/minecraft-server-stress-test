package io.github.claniel.stresstest.nms.shared;

import io.netty.channel.ChannelFutureListener;
import java.net.SocketAddress;
import java.util.Queue;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.atomic.AtomicReference;
import java.util.concurrent.atomic.LongAdder;
import net.minecraft.network.DisconnectionDetails;
import net.minecraft.network.PacketListener;
import net.minecraft.network.ProtocolInfo;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.common.ClientboundKeepAlivePacket;
import net.minecraft.network.protocol.game.ClientboundStartConfigurationPacket;
import net.minecraft.network.protocol.game.ClientboundPlayerPositionPacket;
import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.world.phys.Vec3;

/**
 * The connection of a bot. Packets for the bot are counted and dropped. The few
 * a client must answer (teleport, keep alive) and knockback are queued for the
 * next tick, where the plugin answers them like a client would.
 */
final class BotConnection extends ConnectionBase {

    final Queue<Integer> teleports = new ConcurrentLinkedQueue<>();
    final Queue<Long> keepAlives = new ConcurrentLinkedQueue<>();
    final AtomicReference<Vec3> push = new AtomicReference<>();
    final LongAdder sent = new LongAdder();
    volatile int entityId = Integer.MIN_VALUE;
    volatile boolean open = true;
    volatile DisconnectionDetails closedWith;

    BotConnection() {
        this.channel = new BotChannel();
        this.address = BotChannel.ADDRESS;
    }

    @Override
    void take(Packet<?> packet, ChannelFutureListener done) {
        sent.increment();
        if (packet instanceof ClientboundPlayerPositionPacket position) {
            teleports.add(position.id());
        } else if (packet instanceof ClientboundKeepAlivePacket keepAlive) {
            keepAlives.add(keepAlive.getId());
        } else if (packet instanceof ClientboundSetEntityMotionPacket motion && Compat.motionEntity(motion) == entityId) {
            push.set(Compat.motion(motion));
        } else if (packet instanceof ClientboundStartConfigurationPacket) {
            // A bot cannot go back to the configuration phase. Leave cleanly instead of hanging.
            closedWith = new DisconnectionDetails(Component.literal("Bots do not support the configuration phase"));
        }
        if (done != null) {
            try {
                done.operationComplete(channel.newSucceededFuture());
            } catch (Exception ignored) {
                // Same as a real channel: a failing listener does not stop the server.
            }
        }
    }

    @Override
    public void send(Packet<?> packet) {
        take(packet, null);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener) {
        take(packet, listener);
    }

    @Override
    public void send(Packet<?> packet, ChannelFutureListener listener, boolean flush) {
        take(packet, listener);
    }

    // setupInboundProtocol is not overridden: it records the packet listener, which the server
    // looks up through the connection. The codec change it sends down the channel is dropped by
    // BotChannel, because a bot never sends bytes: its packets go to the listener directly.

    @Override
    public void setupOutboundProtocol(ProtocolInfo<?> protocol) {
    }

    @Override
    public void setListenerForServerboundHandshake(PacketListener listener) {
    }

    @Override
    public void setupCompression(int threshold, boolean validateDecompressed) {
    }

    @Override
    public boolean isConnected() {
        return open;
    }

    @Override
    public boolean isConnecting() {
        return false;
    }

    @Override
    public void disconnect(Component reason) {
        disconnect(new DisconnectionDetails(reason));
    }

    @Override
    public void disconnect(DisconnectionDetails details) {
        if (open && closedWith == null) {
            closedWith = details;
        }
    }

    @Override
    public void handleDisconnection() {
        // The plugin calls onDisconnect itself, see NmsBridge.clientTick and remove.
    }

    @Override
    public void setReadOnly() {
    }

    @Override
    public void enableAutoRead() {
    }

    @Override
    public void flushChannel() {
    }

    @Override
    public void tick() {
    }

    @Override
    public SocketAddress getRemoteAddress() {
        return BotChannel.ADDRESS;
    }

    @Override
    public String getLoggableAddress(boolean logIps) {
        return "stress test bot";
    }
}
