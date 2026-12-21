package io.github.claniel.stresstest.nms.v26_3;

import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The few places where Minecraft 26.3 differs from 1.21.11. */
final class Compat {
    static final String TARGET = "26.3";

    private Compat() {
    }

    static int motionEntity(ClientboundSetEntityMotionPacket packet) {
        return packet.id();
    }

    static Vec3 motion(ClientboundSetEntityMotionPacket packet) {
        return packet.movement();
    }

    /** Since 26.1 the client sends back the position it was teleported to. */
    static ServerboundAcceptTeleportationPacket acceptTeleport(int id, ServerPlayer player) {
        return new ServerboundAcceptTeleportationPacket(id, player.getX(), player.getY(), player.getZ(),
                player.getYRot(), player.getXRot());
    }
}
