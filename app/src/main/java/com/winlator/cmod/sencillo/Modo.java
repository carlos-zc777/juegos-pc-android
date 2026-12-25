package com.winlator.cmod.sencillo;

import com.winlator.cmod.R;
import com.winlator.cmod.container.Shortcut;
import com.winlator.cmod.fexcore.FEXCorePreset;

/**
 * Los tres modos que ve la persona. Cada uno son ajustes que el motor ya lee
 * por juego; lo que alguien haya cambiado en "Avanzado" fuera de estos se respeta.
 */
public enum Modo {
    AHORRO(R.string.modo_ahorro, R.string.modo_ahorro_ayuda, "960x544", FEXCorePreset.INTERMEDIATE, "30"),
    EQUILIBRADO(R.string.modo_equilibrado, R.string.modo_equilibrado_ayuda, "1280x720", FEXCorePreset.INTERMEDIATE, "60"),
    RENDIMIENTO(R.string.modo_rendimiento, R.string.modo_rendimiento_ayuda, "960x544", FEXCorePreset.PERFORMANCE, "0");

    private static final String CLAVE = "modoSencillo";
    public final int nombre;
    public final int ayuda;
    private final String pantalla;
    private final String traductor;
    private final String fps;

    Modo(int nombre, int ayuda, String pantalla, String traductor, String fps) {
        this.nombre = nombre;
        this.ayuda = ayuda;
        this.pantalla = pantalla;
        this.traductor = traductor;
        this.fps = fps;
    }

    public static Modo de(Shortcut juego) {
        String guardado = juego.getExtra(CLAVE);
        for (Modo modo : values()) if (modo.name().equals(guardado)) return modo;
        return EQUILIBRADO;
    }

    /** Solo escribe los valores; los guarda {@link Ajustes#aplicar}. */
    void poner(Shortcut juego) {
        juego.putExtra(CLAVE, name());
        juego.putExtra("screenSize", pantalla);
        juego.putExtra("fexcorePreset", traductor);
        juego.putExtra("fpsLimit", fps);
    }
}
