package io.github.claniel.stresstest.nms.v1_21_11;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/** Base connection for 1.21.11. */
abstract class ConnectionBase extends Connection {

    ConnectionBase() {
        super(PacketFlow.SERVERBOUND);
    }

    abstract void take(Packet<?> packet, ChannelFutureListener done);
}
