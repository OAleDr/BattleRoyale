package br.com.laboon.battleroyale.special;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** O nariz do glider (+Z do modelo) acompanha o yaw do jogador, já contando a virada de 180° do cliente. */
class GlidersTest {

    @Test
    void noseFollowsPlayerYaw() {
        for (int yaw = -180; yaw < 180; yaw += 15) {
            Vector3f nose = Gliders.noseOf(Gliders.pose(0, yaw));
            double rad = Math.toRadians(yaw);
            // direção do Minecraft para o yaw: (-sen, 0, cos)
            double dx = -Math.sin(rad), dz = Math.cos(rad);
            double horizontal = Math.hypot(nose.x, nose.z);
            assertTrue(horizontal > 0.9, "nariz quase na horizontal: " + nose);
            assertEquals(1.0, (nose.x * dx + nose.z * dz) / horizontal, 1e-3, "yaw " + yaw + ": " + nose);
            assertTrue(nose.y < 0, "nariz um pouco para baixo: " + nose);
        }
    }
}
