package dev.orbita.client.nova.module;

import dev.orbita.client.config.OrbitaConfig;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Macros de texto: cada tecla escribe un mensaje o un comando en el chat (por ejemplo "gg" o "/home").
 *
 * <p>Las macros se guardan en {@code config/orbita.json} ({@link OrbitaConfig#macros}) y se agregan o quitan
 * desde su tarjeta en el menú de mods: no hay un número fijo. Si el texto empieza con "/", se envía como comando.
 * Solo funciona jugando (no con el chat o un menú abierto), y hay una pausa mínima entre mensajes para que el
 * servidor no te expulse por spam.
 */
public final class TextMacros extends Module {
    /** Tiempo mínimo entre dos macros (los servidores expulsan si mandas muchos mensajes seguidos). */
    private static final long COOLDOWN_MS = 1000;

    /** Teclas que estaban pulsadas en el tick anterior (para enviar solo al pulsar, no al mantener). */
    private final Set<Integer> wasDown = new HashSet<>();
    private long lastSent;

    public TextMacros() {
        super("Text Macros", "Keys that send a message or command", Category.UTILITY);
        enabled = true;
    }

    public static List<OrbitaConfig.Macro> macros() {
        return OrbitaConfig.get().macros;
    }

    @Override
    public String info() {
        long n = macros().stream().filter(TextMacros::ready).count();
        return n == 0 ? null : n + (n == 1 ? " macro" : " macros");
    }

    private static boolean ready(OrbitaConfig.Macro m) {
        return m.key >= 0 && m.text != null && !m.text.isBlank();
    }

    @Override
    public void onTick() {
        var mc = mc();
        // La ventana con el contexto de OpenGL es la del juego (los ticks van en ese mismo hilo).
        long window = GLFW.glfwGetCurrentContext();
        boolean playing = mc.player != null && mc.getConnection() != null && mc.screen == null && window != 0;
        Set<Integer> down = new HashSet<>();
        for (OrbitaConfig.Macro m : macros()) {
            if (!playing || !ready(m) || GLFW.glfwGetKey(window, m.key) != GLFW.GLFW_PRESS) {
                continue;
            }
            down.add(m.key);
            if (!wasDown.contains(m.key)) {
                send(m.text.trim());
            }
        }
        wasDown.clear();
        wasDown.addAll(down);
    }

    private void send(String text) {
        long now = System.currentTimeMillis();
        if (now - lastSent < COOLDOWN_MS) {
            return;
        }
        lastSent = now;
        var conn = mc().getConnection();
        if (conn == null) {
            return;
        }
        if (text.startsWith("/")) {
            conn.sendCommand(text.substring(1));
        } else {
            conn.sendChat(text);
        }
    }
}
