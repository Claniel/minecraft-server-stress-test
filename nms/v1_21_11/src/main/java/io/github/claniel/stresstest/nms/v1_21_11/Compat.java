package io.github.claniel.stresstest.nms.v1_21_11;

import net.minecraft.network.protocol.game.ClientboundSetEntityMotionPacket;
import net.minecraft.network.protocol.game.ServerboundAcceptTeleportationPacket;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

/** The few places where Minecraft 1.21.11 differs from 26.3. */
final class Compat {
    static final String TARGET = "1.21.11";

    private Compat() {
    }

    static int motionEntity(ClientboundSetEntityMotionPacket packet) {
        return packet.getId();
    }

    static Vec3 motion(ClientboundSetEntityMotionPacket packet) {
        return packet.getMovement();
    }

    static ServerboundAcceptTeleportationPacket acceptTeleport(int id, ServerPlayer player) {
        return new ServerboundAcceptTeleportationPacket(id);
    }
}
