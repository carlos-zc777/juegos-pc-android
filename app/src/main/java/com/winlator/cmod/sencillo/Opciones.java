package com.winlator.cmod.sencillo;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Opciones de arranque que se comparan, una por partida, para juegos de Unity.
 * En algunos el hilo principal y el de imágenes se turnan en vez de trabajar a
 * la vez; estas cambian cómo se reparten y cómo esperan a la pantalla.
 */
public final class Opciones {
    static final String[] UNITY = {"", "-force-gfx-jobs off", "-force-d3d11-bltblt-mode", "-force-gfx-jobs off -force-d3d11-bltblt-mode"};
    /** Medidas de 5 s que hacen falta para fiarse. */
    static final int MEDIDAS = 14;
    /** Las primeras suelen ser el menú y las cargas. */
    private static final int SOBRAN = 3;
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

    static List<Double> leer(String guardado) {
        List<Double> lista = new ArrayList<>();
        for (String parte : guardado.split(";")) {
            try { if (!parte.isEmpty()) lista.add(Double.parseDouble(parte)); }
            catch (NumberFormatException error) { lista.add(0.0); }
        }
        return lista;
    }
}
