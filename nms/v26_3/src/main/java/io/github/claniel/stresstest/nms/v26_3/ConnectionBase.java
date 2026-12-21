package io.github.claniel.stresstest.nms.v26_3;

import io.netty.channel.ChannelFutureListener;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;

/** Connection methods that only exist in 26.x. */
abstract class ConnectionBase extends Connection {

    ConnectionBase() {
        super(PacketFlow.SERVERBOUND);
    }

    abstract void take(Packet<?> packet, ChannelFutureListener done);

    @Override
    public void sendPacketAndScheduleNettyTask(Packet<?> packet, boolean flush, Runnable after) {
        take(packet, null);
        if (after != null) {
            after.run();
        }
    }
}
