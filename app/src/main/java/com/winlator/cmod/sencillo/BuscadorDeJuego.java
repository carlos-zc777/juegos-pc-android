package com.winlator.cmod.sencillo;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;

/**
 * Encuentra, dentro de la carpeta de un juego, qué .exe lo abre. Solo mira
 * nombres, tamaños y lugares: no ejecuta nada ni depende de Android.
 */
public final class BuscadorDeJuego {
    private static final int PROFUNDIDAD = 5;
    private static final int MAX_ARCHIVOS = 40000;

    /** Programas que acompañan a los juegos y nunca son el juego. */
    private static final String[] NUNCA = {
            "unins", "uninstall", "setup", "install", "vcredist", "vc_redist", "dxsetup", "dxwebsetup",
            "directx", "dotnet", "ndp4", "oalinst", "physx", "crashhandler", "crashreport", "crashpad",
            "crashsender", "bugsplat", "errorreport", "redist", "touchup", "cleanup", "activation",
            "easyanticheat", "battleye", "beservice", "cefprocess", "cefsharp", "subprocess", "webhelper",
            "dedicated", "benchmark", "ffmpeg", "winrar", "quicksfv"
    };
    private static final String[] NUNCA_EXACTOS = {"7z.exe", "7za.exe", "python.exe", "pythonw.exe", "node.exe"};
    private static final String[] CARPETAS_NUNCA = {
            "redist", "_commonredist", "commonredist", "_redist", "directx", "dotnet", "support", "__installer",
            "easyanticheat", "battleye", "crashreportclient", "prerequisites", "installers"
    };
    /** Podrían ser el juego, pero suele haber uno mejor. */
    private static final String[] DUDOSOS = {"launcher", "config", "settings", "editor", "server", "tool", "updater", "update", "patcher", "helper"};

    public static final class Candidato {
        public final File exe;
        public final int puntos;
        Candidato(File exe, int puntos) { this.exe = exe; this.puntos = puntos; }
    }

    private BuscadorDeJuego() {}

    /** Del más probable al menos probable; vacío si no hay ninguno. */
    public static List<Candidato> buscar(File carpeta) {
        List<File> exes = new ArrayList<>();
        recorrer(carpeta, 0, new int[1], exes);
        long mayor = 1;
        for (File exe : exes) mayor = Math.max(mayor, exe.length());
        List<Candidato> lista = new ArrayList<>();
        for (File exe : exes) lista.add(new Candidato(exe, puntuar(carpeta, exe, mayor)));
        Collections.sort(lista, (a, b) -> a.puntos != b.puntos ? Integer.compare(b.puntos, a.puntos)
                : a.exe.getPath().compareToIgnoreCase(b.exe.getPath()));
        return lista;
    }

    /** Si el primero gana con claridad no hace falta preguntarle nada a la persona. */
    public static boolean esClaro(List<Candidato> lista) {
        return lista.size() == 1 || (lista.size() > 1 && lista.get(0).puntos - lista.get(1).puntos >= 15);
    }

    private static void recorrer(File carpeta, int nivel, int[] vistos, List<File> exes) {
        File[] hijos = carpeta.listFiles();
        if (hijos == null) return;
        for (File hijo : hijos) {
            if (++vistos[0] > MAX_ARCHIVOS) return;
            String nombre = hijo.getName().toLowerCase(Locale.ROOT);
            if (hijo.isDirectory()) {
                if (nivel < PROFUNDIDAD && !esUna(nombre, CARPETAS_NUNCA)) recorrer(hijo, nivel + 1, vistos, exes);
            }
            else if (nombre.endsWith(".exe") && !contiene(nombre, NUNCA) && !esUna(nombre, NUNCA_EXACTOS)) exes.add(hijo);
        }
    }

    private static int puntuar(File carpeta, File exe, long mayor) {
        String nombre = exe.getName().substring(0, exe.getName().length() - 4);
        int puntos = 0;
        // Un juego de Unity trae "Nombre_Data" al lado de "Nombre.exe".
        if (new File(exe.getParentFile(), nombre + "_Data").isDirectory()) puntos += 60;
        // En Unreal, el juego de verdad está en Binaries/Win64 y termina en "-Shipping".
        if (nombre.toLowerCase(Locale.ROOT).endsWith("-shipping")) puntos += 45;
        puntos += parecido(carpeta.getName(), nombre);
        puntos += (int) (20 * exe.length() / mayor);
        int nivel = 0;
        for (File f = exe.getParentFile(); f != null && !f.equals(carpeta); f = f.getParentFile()) nivel++;
        puntos -= 4 * nivel;
        if (contiene(nombre.toLowerCase(Locale.ROOT), DUDOSOS)) puntos -= 35;
        return puntos;
    }

    private static int parecido(String carpeta, String nombre) {
        String a = simple(carpeta), b = simple(nombre);
        if (a.isEmpty() || b.isEmpty()) return 0;
        if (a.equals(b)) return 40;
        if (b.length() >= 3 && a.contains(b) || a.length() >= 3 && b.contains(a)) return 28;
        StringBuilder siglas = new StringBuilder();
        for (String palabra : carpeta.split("[^A-Za-z0-9]+")) {
            if (palabra.isEmpty()) continue;
            if (Character.isDigit(palabra.charAt(0))) siglas.append(palabra); else siglas.append(palabra.charAt(0));
        }
        return siglas.length() >= 3 && b.startsWith(simple(siglas.toString())) ? 28 : 0;
    }

    private static String simple(String texto) {
        return texto.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    private static boolean contiene(String nombre, String[] partes) {
        for (String parte : partes) if (nombre.contains(parte)) return true;
        return false;
    }

    private static boolean esUna(String nombre, String[] nombres) {
        for (String otro : nombres) if (nombre.equals(otro)) return true;
        return false;
    }

    /** "Hollow.Knight_v1.5" queda "Hollow Knight": sirve de título y para buscar la portada. */
    public static String titulo(File carpeta, File exe) {
        String base = carpeta.getName();
        if (simple(base).matches("(game|games|juego|juegos|bin|gamedata|build|builds|release|win|windows|win64|win32|windows64|windows32|x64|x86|x8664|pc|download|downloads)?")) {
            base = exe.getName().substring(0, exe.getName().length() - 4);
        }
        String limpio = base.replaceAll("[\\[(].*?[\\])]", " ")
                .replaceAll("(?i)[ ._-]+v?\\d+([._]\\d+)+.*$", " ")
                .replaceAll("(?i)[ ._-]+(win(dows)?|win32|win64|x64|x86|pc)$", " ")
                .replaceAll("[_.]+", " ").replaceAll("[\\\\/:*?\"<>|]", " ").replaceAll("\\s+", " ").trim();
        return limpio.isEmpty() ? base : limpio;
    }
}
