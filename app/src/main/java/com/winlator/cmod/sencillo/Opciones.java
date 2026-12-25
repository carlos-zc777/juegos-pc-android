package com.winlator.cmod.sencillo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Lo que se compara jugando, una opción por partida. La primera es siempre lo
 * que ya había. No usa Android, así que se puede probar en cualquier lado.
 */
public final class Opciones {
    /** Una tanda de partidas. La letra es la que se guarda en el juego. */
    enum Tanda {
        /** El traductor de DirectX: vale para cualquier juego de DirectX 8 a 11. */
        PIEZAS("P"),
        /** Cómo reparte Unity su trabajo entre hilos y cómo espera a la pantalla. */
        UNITY("U");

        final String letra;
        Tanda(String letra) { this.letra = letra; }
        String[] opciones() { return this == PIEZAS ? DXVK : Opciones.UNITY; }
        static Tanda de(String guardado) { return guardado.startsWith("U") ? UNITY : PIEZAS; }
    }

    static final String DXVK_NUEVO = "2.6.2-arm64ec-gplasync";
    static final String[] DXVK = {"", DXVK_NUEVO};
    static final String[] UNITY = {"", "-force-gfx-jobs off", "-force-d3d11-bltblt-mode", "-force-gfx-jobs off -force-d3d11-bltblt-mode"};
    /** Medidas de 5 s que hacen falta para fiarse. */
    static final int MEDIDAS = 14;
    /** El primer minuto es menú, cargas y sombreadores que se preparan por primera vez. */
    static final int SOBRAN = 12;
    /** Cada partida es distinta: menos que esto puede ser casualidad. */
    private static final double MEJORA = 1.12;

    private Opciones() {}

    /** La mediana no se deja engañar por menús muy rápidos ni por tirones. 0 si faltan medidas. */
    static double mediana(List<Double> fps) {
        List<Double> buenas = new ArrayList<>();
        for (double f : fps) if (f >= 5) buenas.add(f);
        if (buenas.size() < MEDIDAS + SOBRAN) return 0;
        buenas = new ArrayList<>(buenas.subList(SOBRAN, buenas.size()));
        Collections.sort(buenas);
        int n = buenas.size();
        return n % 2 == 1 ? buenas.get(n / 2) : (buenas.get(n / 2 - 1) + buenas.get(n / 2)) / 2;
    }

    /** @param resultados los FPS de cada opción, en orden; 0 si con ella no abrió. */
    static int mejor(List<Double> resultados) {
        int mejor = 0;
        for (int i = 1; i < resultados.size(); i++)
            if (resultados.get(i) > resultados.get(mejor) && resultados.get(i) >= resultados.get(0) * MEJORA) mejor = i;
        return mejor;
    }

    /** Godot dibuja con OpenGL o Vulkan: cambiar el traductor de DirectX no le haría nada. */
    static boolean usaDirectX(Motor motor) { return motor.tipo != Motor.Tipo.GODOT3 && motor.tipo != Motor.Tipo.GODOT4; }

    static List<Double> leer(String guardado) {
        List<Double> lista = new ArrayList<>();
        for (String parte : guardado.split(";")) {
            try { if (!parte.isEmpty()) lista.add(Double.parseDouble(parte)); }
            catch (NumberFormatException error) { lista.add(0.0); }
        }
        return lista;
    }
}
