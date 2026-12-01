package dev.orbita.client.nova.module;

import dev.orbita.client.nova.NovaClient;

/**
 * FPS en segundo plano: Minecraft baja los FPS a 10 cuando minimizas la ventana y a 30/10 cuando llevas
 * un rato sin tocar nada (opción "Límite de FPS por inactividad"). Con este módulo los FPS se quedan en tu
 * límite normal, así al volver al juego no hay tirones y en streams o grabaciones se ve fluido.
 *
 * <p>Gasta más energía mientras está minimizado; apágalo si juegas con la batería del portátil.
 */
public final class BackgroundFps extends Module {

    public BackgroundFps() {
        super("Background FPS", "Keeps your FPS when minimized or AFK", Category.UTILITY);
        enabled = true;
    }

    public static boolean on() {
        if (NovaClient.modules == null) {
            return false;
        }
        BackgroundFps m = NovaClient.modules.get(BackgroundFps.class);
        return m != null && m.enabled;
    }
}
