package com.winlator.cmod.sencillo;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Compara formas de repartir el juego entre los núcleos del procesador. Se
 * turnan cada pocos segundos durante la partida, para que a todas les toquen
 * partes parecidas del juego. No usa Android.
 */
public final class Reparto {
    /** NORMAL: decide Android. RAPIDOS: todo en los núcleos rápidos. PESADOS: solo los hilos que más trabajan. */
    public enum Forma { NORMAL, RAPIDOS, PESADOS }

    /** Cada ronda tiene las tres, en distinto orden: así ninguna va siempre después de la misma. */
    private static final Forma[] TURNOS = {
            Forma.NORMAL, Forma.RAPIDOS, Forma.PESADOS, Forma.PESADOS, Forma.NORMAL, Forma.RAPIDOS,
            Forma.RAPIDOS, Forma.PESADOS, Forma.NORMAL, Forma.NORMAL, Forma.PESADOS, Forma.RAPIDOS,
            Forma.RAPIDOS, Forma.NORMAL, Forma.PESADOS, Forma.PESADOS, Forma.RAPIDOS, Forma.NORMAL};
    private static final int RONDAS = 5;
    private static final double MEJORA = 1.07;

    private final List<double[]> rondas = new ArrayList<>();
    private double[] actual = new double[3];
    private int turno;

    public Forma toca() { return TURNOS[turno % TURNOS.length]; }

    /** Los FPS del turno que acaba. En menús y cargas no se puede comparar: esa ronda se repite. */
    public void anotar(double fps) {
        if (fps < 5) { turno -= turno % 3; actual = new double[3]; return; }
        actual[toca().ordinal()] = fps;
        if (++turno % 3 == 0) { rondas.add(actual); actual = new double[3]; }
    }

    public int rondas() { return rondas.size(); }

    public boolean alcanza() { return rondas.size() >= RONDAS; }

    public double media(Forma forma) {
        double suma = 0;
        for (double[] ronda : rondas) suma += ronda[forma.ordinal()];
        return rondas.isEmpty() ? 0 : suma / rondas.size();
    }

    /** Solo gana si mejora de verdad y en la mayoría de las rondas; ante la duda, decide Android. */
    public Forma ganadora() {
        Forma mejor = Forma.NORMAL;
        if (!alcanza()) return mejor;
        for (Forma forma : Forma.values()) {
            if (forma == Forma.NORMAL || media(forma) < media(Forma.NORMAL) * MEJORA || media(forma) <= media(mejor)) continue;
            int ganadas = 0;
            for (double[] ronda : rondas) if (ronda[forma.ordinal()] > ronda[Forma.NORMAL.ordinal()]) ganadas++;
            if (ganadas * 3 >= rondas.size() * 2) mejor = forma;
        }
        return mejor;
    }

    public String resumen() {
        StringBuilder t = new StringBuilder();
        for (Forma forma : Forma.values()) t.append(String.format(Locale.US, "%s %.1f FPS; ", forma, media(forma)));
        t.append(rondas.size()).append(" rondas; gana ").append(ganadora());
        for (double[] ronda : rondas) t.append(String.format(Locale.US, "\n  %.1f  %.1f  %.1f", ronda[0], ronda[1], ronda[2]));
        return t.toString();
    }

    /** "4,5,6,7" queda "f0", como lo pide taskset. */
    public static String mascara(String nucleos) {
        long m = 0;
        for (String n : nucleos.split(",")) if (n.trim().matches("\\d{1,2}")) m |= 1L << Integer.parseInt(n.trim());
        return Long.toHexString(m);
    }
}
