package dev.orbita.client.nova.module;

import dev.orbita.client.nova.core.Setting;
import org.lwjgl.glfw.GLFW;

/**
 * Macros de texto: cada tecla escribe un mensaje o un comando en el chat (por ejemplo "gg" o "/home").
 *
 * <p>Si el texto empieza con "/", se envía como comando. Solo funciona jugando (no con el chat o un menú abierto),
 * y hay una pausa mínima entre mensajes para que el servidor no te expulse por spam.
 */
public final class TextMacros extends Module {
    public static final int SLOTS = 6;
    /** Tiempo mínimo entre dos macros (los servidores expulsan si mandas muchos mensajes seguidos). */
    private static final long COOLDOWN_MS = 1000;

    private final Setting.Str[] texts = new Setting.Str[SLOTS];
    private final Setting.Key[] keys = new Setting.Key[SLOTS];
    private final boolean[] wasDown = new boolean[SLOTS];
    private long lastSent;

    public TextMacros() {
        super("Text Macros", "Keys that send a message or command", Category.UTILITY);
        enabled = true;
        for (int i = 0; i < SLOTS; i++) {
            texts[i] = add(new Setting.Str("Macro " + (i + 1) + " text", "", 256));
            keys[i] = add(new Setting.Key("Macro " + (i + 1) + " key", -1));
        }
    }

    @Override
    public String info() {
        int n = 0;
        for (int i = 0; i < SLOTS; i++) {
            if (ready(i)) {
                n++;
            }
        }
        return n == 0 ? null : n + (n == 1 ? " macro" : " macros");
    }

    private boolean ready(int i) {
        return keys[i].code >= 0 && !texts[i].value.isBlank();
    }

    @Override
    public void onTick() {
        var mc = mc();
        // La ventana con el contexto de OpenGL es la del juego (los ticks van en ese mismo hilo).
        long window = GLFW.glfwGetCurrentContext();
        boolean playing = mc.player != null && mc.getConnection() != null && mc.screen == null && window != 0;
        for (int i = 0; i < SLOTS; i++) {
            boolean down = playing && ready(i) && GLFW.glfwGetKey(window, keys[i].code) == GLFW.GLFW_PRESS;
            if (down && !wasDown[i]) {
                send(texts[i].value.trim());
            }
            wasDown[i] = down;
        }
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
