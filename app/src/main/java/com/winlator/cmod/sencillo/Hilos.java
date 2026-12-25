package com.winlator.cmod.sencillo;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileReader;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Cuánto trabaja cada hilo de un proceso entre una medida y la siguiente. No usa Android. */
public final class Hilos {
    public static final class Hilo {
        public final String id;
        public final String nombre;
        /** 100 es un núcleo entero. */
        public final int uso;
        public final int nucleo;
        Hilo(String id, String nombre, int uso, int nucleo) { this.id = id; this.nombre = nombre; this.uso = uso; this.nucleo = nucleo; }
    }

    private final Map<String, Long> antes = new HashMap<>();
    private final long tictac;
    private long cuando;

    public Hilos(long tictacPorSegundo) { tictac = tictacPorSegundo > 0 ? tictacPorSegundo : 100; }

    /** Del que más trabaja al que menos. La primera vez no hay con qué comparar y sale vacía. */
    public List<Hilo> medir(File proceso, long ahoraNanos) {
        double segundos = (ahoraNanos - cuando) / 1e9;
        boolean primera = cuando == 0 || segundos <= 0;
        cuando = ahoraNanos;
        List<Hilo> lista = new ArrayList<>();
        Map<String, Long> ahora = new HashMap<>();
        File[] tareas = new File(proceso, "task").listFiles();
        if (tareas != null) for (File tarea : tareas) {
            String linea = leer(new File(tarea, "stat"));
            int abre = linea.indexOf('('), cierra = linea.lastIndexOf(')');
            if (abre < 0 || cierra < abre) continue;
            String[] datos = linea.substring(cierra + 1).trim().split(" +");
            if (datos.length < 37) continue;
            long total;
            int nucleo;
            try {
                total = Long.parseLong(datos[11]) + Long.parseLong(datos[12]);
                nucleo = Integer.parseInt(datos[36]);
            }
            catch (NumberFormatException error) { continue; }
            ahora.put(tarea.getName(), total);
            Long previo = antes.get(tarea.getName());
            if (!primera) lista.add(new Hilo(tarea.getName(), linea.substring(abre + 1, cierra), (int) Math.round(100.0 * (total - (previo == null ? total : previo)) / tictac / segundos), nucleo));
        }
        antes.clear();
        antes.putAll(ahora);
        lista.sort((a, b) -> Integer.compare(b.uso, a.uso));
        return lista;
    }

    public static int suma(List<Hilo> hilos) {
        int total = 0;
        for (Hilo hilo : hilos) total += hilo.uso;
        return total;
    }

    private static String leer(File archivo) {
        try (BufferedReader lector = new BufferedReader(new FileReader(archivo))) {
            String linea = lector.readLine();
            return linea == null ? "" : linea;
        }
        catch (IOException error) { return ""; }
    }
}
