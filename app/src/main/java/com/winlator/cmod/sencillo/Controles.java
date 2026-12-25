package com.winlator.cmod.sencillo;

import com.winlator.cmod.R;
import com.winlator.cmod.container.Shortcut;

/** Botones en pantalla: distribuciones que ya trae la app, elegidas según el juego. */
public enum Controles {
    TECLADO_Y_RATON(R.string.controles_teclado, "1002", false),
    MANDO(R.string.controles_mando, "3", false),
    FLECHAS(R.string.controles_flechas, "1003", false),
    TOCAR(R.string.controles_tocar, "", true),
    NOVELA(R.string.controles_novela, "1001", true),
    NINGUNO(R.string.controles_ninguno, "", false);

    private static final String CLAVE = "controlesSencillos";
    public final int nombre;
    private final String perfil;
    private final boolean toqueDirecto;

    Controles(int nombre, String perfil, boolean toqueDirecto) {
        this.nombre = nombre;
        this.perfil = perfil;
        this.toqueDirecto = toqueDirecto;
    }

    static Controles para(Motor motor) {
        switch (motor.tipo) {
            case RENPY: return NOVELA;
            case RPGMAKER: case GAMEMAKER: return FLECHAS;
            case UNREAL: return MANDO;
            default: return motor.usa("xinput") ? MANDO : TECLADO_Y_RATON;
        }
    }

    public static Controles de(Shortcut juego) {
        String guardado = juego.getExtra(CLAVE);
        for (Controles c : values()) if (c.name().equals(guardado)) return c;
        return NINGUNO;
    }

    public boolean aplicar(Shortcut juego) {
        juego.putExtra(CLAVE, name());
        juego.putExtra("controlsProfile", perfil.isEmpty() ? null : perfil);
        juego.putExtra("simTouchScreen", toqueDirecto ? "1" : "0");
        return juego.saveData();
    }
}
