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
 *   <li><b>Prioridad alta</b>: Windows da menos CPU a las ventanas en segundo plano y les pone el "modo de
 *       eficiencia"; se sube la prioridad y se quita ese modo para que el juego no pierda FPS al cambiar de ventana.</li>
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

    /**
     * Script de PowerShell que sube la prioridad y apaga la "limitación de energía" (EcoQoS) de Windows para el
     * proceso: con ella Windows baja la velocidad de las apps que no están en primer plano, y por eso caían los FPS
     * al cambiar de ventana. Es lo mismo que hace el Administrador de tareas con "Modo de eficiencia: desactivado".
     */
    static String boostScript(long pid) {
        return """
                $p = Get-Process -Id %d -ErrorAction Stop
                $p.PriorityClass = 'AboveNormal'
                Add-Type -TypeDefinition @'
                using System;
                using System.Runtime.InteropServices;
                public static class OrbitaPower {
                    [StructLayout(LayoutKind.Sequential)]
                    public struct State { public uint Version; public uint ControlMask; public uint StateMask; }
                    [DllImport("kernel32.dll", SetLastError = true)]
                    static extern IntPtr OpenProcess(uint access, bool inherit, int pid);
                    [DllImport("kernel32.dll", SetLastError = true)]
                    static extern bool SetProcessInformation(IntPtr process, int infoClass, ref State info, uint size);
                    [DllImport("kernel32.dll")]
                    static extern bool CloseHandle(IntPtr handle);
                    public static bool NoThrottling(int pid) {
                        IntPtr h = OpenProcess(0x0200, false, pid); // PROCESS_SET_INFORMATION
                        if (h == IntPtr.Zero) return false;
                        // ProcessPowerThrottling = 4; EXECUTION_SPEED = 1; StateMask 0 = nunca limitar
                        State s = new State { Version = 1, ControlMask = 1, StateMask = 0 };
                        bool ok = SetProcessInformation(h, 4, ref s, (uint) Marshal.SizeOf(typeof(State)));
                        CloseHandle(h);
                        return ok;
                    }
                }
                '@
                if ([OrbitaPower]::NoThrottling(%d)) { 'ok' } else { 'sin-ecoqos' }
                """.formatted(pid, pid);
    }

    /**
     * Prioridad "por encima de lo normal" y sin modo de eficiencia de Windows, para que el juego no pierda FPS
     * al cambiar de ventana (Alt+Tab, Discord, navegador...).
     */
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
                String out = runScript(boostScript(game.pid())).trim();
                log.accept(out.endsWith("ok")
                        ? "[Órbita] Juego en prioridad alta y sin modo de eficiencia de Windows"
                        : "[Órbita] Prioridad alta aplicada (no se pudo quitar el modo de eficiencia: " + out + ")");
            } catch (IOException e) {
                log.accept("[Órbita] No se pudo subir la prioridad: " + e.getMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
            }
        }, "orbita-priority");
        t.setDaemon(true);
        t.start();
    }

    /** Ejecuta un script de PowerShell de varias líneas (va codificado con -EncodedCommand, como pide PowerShell). */
    private static String runScript(String script) throws IOException {
        String encoded = java.util.Base64.getEncoder().encodeToString(script.getBytes(StandardCharsets.UTF_16LE));
        Process p = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass",
                "-EncodedCommand", encoded).redirectErrorStream(true).start();
        String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        try {
            if (!p.waitFor(30, TimeUnit.SECONDS)) {
                p.destroyForcibly();
                throw new IOException("PowerShell tardó demasiado");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrumpido", e);
        }
        if (p.exitValue() != 0) {
            throw new IOException("PowerShell terminó con código " + p.exitValue() + ": " + out.trim());
        }
        return out;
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
