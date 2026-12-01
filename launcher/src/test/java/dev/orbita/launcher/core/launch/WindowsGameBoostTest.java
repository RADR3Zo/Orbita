package dev.orbita.launcher.core.launch;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WindowsGameBoostTest {
    private static final String EXE = "C:\\Users\\Jhon\\OneDrive\\Desktop\\Orbita\\Orbita\\runtime\\bin\\javaw.exe";

    @Test
    void leeLaPreferenciaDeGrafica() {
        String out = "\r\nHKEY_CURRENT_USER\\Software\\Microsoft\\DirectX\\UserGpuPreferences\r\n"
                + "    " + EXE + "    REG_SZ    GpuPreference=2;\r\n\r\n";
        assertEquals(WindowsGameBoost.HIGH_PERFORMANCE, WindowsGameBoost.parseRegValue(out, EXE));
    }

    @Test
    void sinValorDevuelveNull() {
        assertNull(WindowsGameBoost.parseRegValue("ERROR: El sistema no pudo hallar la clave o el valor especificado.", EXE));
        assertNull(WindowsGameBoost.parseRegValue(null, EXE));
    }

    @Test
    void elScriptLlevaElPidDelJuego() {
        String s = WindowsGameBoost.boostScript(4242);
        assertTrue(s.contains("Get-Process -Id 4242"), s);
        assertTrue(s.contains("NoThrottling(4242)"), s);
        assertTrue(s.contains("'@\n") || s.contains("'@\r\n"), "el here-string debe cerrar al inicio de línea");
    }
}
