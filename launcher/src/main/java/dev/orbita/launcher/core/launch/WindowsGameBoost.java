package dev.orbita.launcher.core.launch;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;

/**
 * Ajustes de Windows para que el juego rinda como un juego.
 *
 * <ul>
 *   <li><b>Tarjeta gráfica dedicada</b>: el juego corre con {@code javaw.exe} de Órbita, que Windows y los drivers
 *       no reconocen, así que en portátiles con dos gráficas suele ir en la integrada (pocos FPS). Se guarda la misma
 *       preferencia que pones a mano en <i>Configuración → Pantalla → Gráficos → Alto rendimiento</i>
 *       ({@code HKCU\Software\Microsoft\DirectX\UserGpuPreferences}). No necesita permisos de administrador.</li>
 *   <li><b>Prioridad alta</b>: Windows da menos CPU a las ventanas en segundo plano; con prioridad "por encima de lo
 *       normal" el juego no pierde FPS al cambiar de ventana o al tener el navegador/Discord abiertos.</li>
 * </ul>
 */
public final class WindowsGameBoost {
    private static final String GPU_KEY = "HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences";
    /** 2 = alto rendimiento (la dedicada), 1 = ahorro de energía, 0 = que decida Windows. */
    static final String HIGH_PERFORMANCE = "GpuPreference=2;";

    private WindowsGameBoost() {
    }

    public static boolean isWindows() {
        return System.getProperty("os.name", "").toLowerCase().contains("win");
    }

    /** Pide a Windows que {@code exe} use la gráfica dedicada (o quita la preferencia si {@code enable} es false). */
    public static void preferDedicatedGpu(String exe, boolean enable, Consumer<String> log) {
        if (!isWindows()) {
            return;
        }
        try {
            if (enable) {
                run(List.of("reg", "add", GPU_KEY, "/v", exe, "/t", "REG_SZ", "/d", HIGH_PERFORMANCE, "/f"));
                log.accept("[Órbita] Gráfica: alto rendimiento (dedicada) para el juego");
            } else if (HIGH_PERFORMANCE.equals(currentGpuPreference(exe))) {
                // Solo se quita si la puso Órbita (alto rendimiento); si elegiste otra cosa a mano, se respeta.
                run(List.of("reg", "delete", GPU_KEY, "/v", exe, "/f"));
            }
        } catch (IOException e) {
            log.accept("[Órbita] No se pudo elegir la tarjeta gráfica: " + e.getMessage());
        }
    }

    /** Valor guardado para {@code exe} en las preferencias de gráficos de Windows, o null. */
    static String currentGpuPreference(String exe) throws IOException {
        String out = run(List.of("reg", "query", GPU_KEY, "/v", exe));
        return parseRegValue(out, exe);
    }

    /** Lee la salida de {@code reg query}: "    C:\...\javaw.exe    REG_SZ    GpuPreference=2;". */
    static String parseRegValue(String regOutput, String name) {
        if (regOutput == null) {
            return null;
        }
        for (String line : regOutput.split("\\R")) {
            String t = line.trim();
            if (t.regionMatches(true, 0, name, 0, name.length())) {
                int i = t.indexOf("REG_SZ");
                if (i >= 0) {
                    return t.substring(i + "REG_SZ".length()).trim();
                }
            }
        }
        return null;
    }

    /** Sube la prioridad del proceso del juego a "por encima de lo normal". */
    public static void raisePriority(Process game, Consumer<String> log) {
        if (!isWindows()) {
            return;
        }
        Thread t = new Thread(() -> {
            try {
                Thread.sleep(3000); // que Java termine de arrancar
                if (!game.isAlive()) {
                    return;
                }
                run(List.of("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                        "(Get-Process -Id " + game.pid() + ").PriorityClass = 'AboveNormal'"));
                log.accept("[Órbita] Prioridad del juego: por encima de lo normal");
            } catch (IOException e) {
                log.accept("[Órbita] No se pudo subir la prioridad: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "orbita-priority");
        t.setDaemon(true);
        t.start();
    }

    private static String run(List<String> cmd) throws IOException {
        Process p = new ProcessBuilder(cmd).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (!p.waitFor(15, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException(cmd.get(0) + " tardó demasiado");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrumpido", e);
        }
        if (p.exitValue() != 0 && !cmd.contains("query")) {
            throw new IOException(cmd.get(0) + " terminó con código " + p.exitValue());
        }
        return out;
    }
}
